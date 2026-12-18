package app.trombito.rallycopilot.data.navegacion

import app.trombito.rallycopilot.data.diagnostico.ETIQUETA_DIAGNOSTICO
import app.trombito.rallycopilot.data.ruta.SelectorPerfiles
import app.trombito.rallycopilot.data.ruta.TiempoRuta
import app.trombito.rallycopilot.data.ruta.ValoradorRuta
import app.trombito.rallycopilot.data.ruta.ViaPorDelante
import app.trombito.rallycopilot.domain.diagnostico.RegistroDiagnostico
import app.trombito.rallycopilot.domain.navegacion.Destino
import app.trombito.rallycopilot.domain.ruta.Enrutador
import app.trombito.rallycopilot.domain.ruta.PerfilRuta
import app.trombito.rallycopilot.domain.ruta.ResultadoRuta
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.ruta.PerfilRitmo
import app.trombito.rallycopilot.motor.ruta.Ruta
import kotlinx.coroutines.CancellationException

/**
 * Lo que pide un recálculo: desde [origen] (con el [rumbo] del coche si va en marcha) hasta [destino] pasando por las
 * [paradas], con el [perfil] elegido en la vista previa. [vias] son los puntos de paso de «Tu camino» que quedan por
 * delante (vacío si no va por él) y [ritmo] el perfil con que se mide el tiempo personal de cada candidata.
 */
@Suppress("LongParameterList") // la petición entera de un recálculo: el estado del coche y lo que se quiere
internal class PeticionRecalculo(
    val origen: PuntoGeo,
    val rumbo: Double?,
    val destino: Destino,
    val paradas: List<Destino>,
    val perfil: PerfilRuta,
    val vias: List<PuntoGeo>,
    val ritmo: PerfilRitmo,
)

/**
 * La ruta de un recálculo. Con el rumbo del coche la ruta nueva sale hacia delante en vez de mandar una media vuelta.
 * Candidatas:
 *
 * - **La de siempre**: «Tu camino» (o su aproximación al destino) por los puntos de paso que queden por delante, si los
 *   hay y no hay paradas; si no, la ruta del perfil elegido, con las paradas pendientes.
 * - **La que sigue la vía actual**: pasa por un punto [DISTANCIA_VIA_M] metros por delante en la misma vía
 *   ([ViaPorDelante]). Solo en marcha y sin paradas.
 *
 * Gana la de menor tiempo personal total ([ValoradorRuta]: ritmo histórico por vía, factor personal, esperas de las
 * paradas e incidencias de la DGT: la que Valhalla da por más rápida puede no serlo para él), la misma cifra que la
 * vista previa. La de la vía actual es la de referencia (el coche ya va por ella) y las demás solo la sustituyen si
 * la ganan por más de [SelectorPerfiles.MEJORA_PERSONAL_MIN] (un 2 %, para no alternar de ruta en cada recálculo) y no
 * pasan de [SelectorPerfiles.FACTOR_CORDURA] veces su duración de Valhalla (descarta rutas absurdas). Una con carretera
 * cortada se descarta salvo que no haya otra. Null si ninguna dio ruta. Anota en el registro de diagnóstico cuál ganó
 * y cuánto aporta cada parte (sin coordenadas).
 */
internal class EleccionRutaRecalculo(
    private val enrutador: Enrutador,
    private val viaPorDelante: ViaPorDelante,
    private val registro: RegistroDiagnostico,
    private val valorador: ValoradorRuta = ValoradorRuta.SOLO_RITMO,
) {
    private class Candidata(
        val origen: String,
        val ruta: Ruta,
    )

    suspend fun elegir(p: PeticionRecalculo): Ruta? {
        val sinParadas = p.paradas.isEmpty()
        val deSiempre = deSiempre(p)
        val porLaVia = if (sinParadas && p.rumbo != null) porLaVia(p, p.rumbo) else null
        val candidatas = listOfNotNull(porLaVia, deSiempre)
        val valoradas = candidatas.map { it to valorador.valorar(it.ruta, p.ritmo) }
        val elegida = mejorValorada(valoradas.filterNot { it.second.cortada }.ifEmpty { valoradas })
        val usadas = candidatas.joinToString(",") { it.origen }
        val nombre = elegida?.first?.origen
        registro.info(
            ETIQUETA_DIAGNOSTICO,
            "navegacion recalculo elegida=${nombre ?: "ninguna"} vias=${p.vias.size} candidatas=$usadas",
        )
        if (elegida != null) {
            registro.info(ETIQUETA_DIAGNOSTICO, lineaEleccion(valoradas.size, elegida.first.origen, elegida.second))
        }
        return elegida?.first?.ruta
    }

    /** La primera (la de la vía actual, si la hay) salvo que otra dentro de la cordura la gane por el margen mínimo. */
    private fun mejorValorada(valoradas: List<Pair<Candidata, TiempoRuta>>): Pair<Candidata, TiempoRuta>? {
        val referencia = valoradas.firstOrNull() ?: return null
        val tope = SelectorPerfiles.FACTOR_CORDURA * referencia.first.ruta.tiempoS
        val retadora =
            valoradas.drop(1).filter { it.first.ruta.tiempoS <= tope }.minByOrNull { it.second.totalS }
        val gana = referencia.second.totalS * (1.0 - SelectorPerfiles.MEJORA_PERSONAL_MIN)
        return if (retadora != null && retadora.second.totalS < gana) retadora else referencia
    }

    private fun lineaEleccion(
        candidatas: Int,
        origen: String,
        tiempo: TiempoRuta,
    ) = "eleccion candidatas=$candidatas elegida=$origen ${tiempo.enRegistro()}"

    /** «Tu camino» por los puntos de paso que quedan o, sin ellos (o si falla), la ruta del perfil. */
    private suspend fun deSiempre(p: PeticionRecalculo): Candidata? {
        val habitual =
            if (p.vias.isEmpty() || p.paradas.isNotEmpty()) {
                null
            } else {
                ruta(enrutador.rutaPorCamino(p.origen, p.vias, p.destino.punto, p.rumbo))
            }
        val paradas = p.paradas.map { it.punto }
        val ruta =
            habitual ?: ruta(enrutador.rutaConParadas(p.origen, paradas, p.destino.punto, p.perfil, p.rumbo))
        return ruta?.let { Candidata(if (habitual != null) HABITUAL else PERFIL, it) }
    }

    /** La ruta que no abandona la vía por la que va el coche: pasa por un punto de ella más adelante. */
    private suspend fun porLaVia(
        p: PeticionRecalculo,
        rumbo: Double,
    ): Candidata? {
        val punto = puntoPorDelante(p.origen, rumbo) ?: return null
        val ruta = ruta(enrutador.rutaPorCamino(p.origen, listOf(punto), p.destino.punto, rumbo))
        return ruta?.let { Candidata(VIA_ACTUAL, it) }
    }

    /** El punto de la vía actual por delante; un fallo leyendo las vías solo quita esta candidata. */
    @Suppress("TooGenericExceptionCaught")
    private suspend fun puntoPorDelante(
        origen: PuntoGeo,
        rumbo: Double,
    ): PuntoGeo? =
        try {
            viaPorDelante.puntoPorDelante(origen, rumbo, DISTANCIA_VIA_M)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            registro.aviso(ETIQUETA_DIAGNOSTICO, "navegacion via actual error=${e.javaClass.simpleName}")
            null
        }

    private fun ruta(resultado: ResultadoRuta): Ruta? =
        (resultado as? ResultadoRuta.Ok)?.ruta?.takeIf { it.puntos.size >= 2 }

    companion object {
        /** Distancia (m) por delante, en la vía actual, del punto por el que se prueba la ruta que la sigue. */
        const val DISTANCIA_VIA_M = 1_500.0

        private const val HABITUAL = "habitual"
        private const val PERFIL = "perfil"
        private const val VIA_ACTUAL = "via_actual"
    }
}
