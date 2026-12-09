package app.trombito.rallycopilot.data.ruta

import app.trombito.rallycopilot.data.region.SeguimientoRegiones
import app.trombito.rallycopilot.domain.ruta.Enrutador
import app.trombito.rallycopilot.domain.ruta.PerfilRuta
import app.trombito.rallycopilot.domain.ruta.ResultadoRuta
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import javax.inject.Inject
import javax.inject.Singleton

/**
 * El [Enrutador] de la app: cada ruta calculada con éxito (también las de la vista previa) se da al seguimiento de
 * regiones ([SeguimientoRegiones.alRuta]) para que avise si pasa por una región sin descargar. El cálculo es el del
 * [EnrutadorPorRegiones]; esto solo observa el resultado. [SeguimientoRegiones.sinRuta] lo llama el control de
 * navegación al terminar.
 */
@Singleton
class EnrutadorConAvisoDeRegiones internal constructor(
    private val delegado: Enrutador,
    private val alRuta: (List<PuntoGeo>) -> Unit,
) : Enrutador {
    @Inject
    constructor(
        delegado: EnrutadorPorRegiones,
        seguimiento: SeguimientoRegiones,
    ) : this(delegado, seguimiento::alRuta)

    override suspend fun ruta(
        origen: PuntoGeo,
        destino: PuntoGeo,
        perfil: PerfilRuta,
    ): ResultadoRuta = avisar(delegado.ruta(origen, destino, perfil))

    override suspend fun rutaConParadas(
        origen: PuntoGeo,
        paradas: List<PuntoGeo>,
        destino: PuntoGeo,
        perfil: PerfilRuta,
    ): ResultadoRuta = avisar(delegado.rutaConParadas(origen, paradas, destino, perfil))

    override suspend fun rutaConParadas(
        origen: PuntoGeo,
        paradas: List<PuntoGeo>,
        destino: PuntoGeo,
        perfil: PerfilRuta,
        rumboOrigenGrados: Double?,
    ): ResultadoRuta = avisar(delegado.rutaConParadas(origen, paradas, destino, perfil, rumboOrigenGrados))

    override suspend fun rutaMedida(
        origen: PuntoGeo,
        paradas: List<PuntoGeo>,
        destino: PuntoGeo,
        perfil: PerfilRuta,
    ): ResultadoRuta = avisar(delegado.rutaMedida(origen, paradas, destino, perfil))

    override suspend fun rutaPorCamino(
        origen: PuntoGeo,
        pasoPor: List<PuntoGeo>,
        destino: PuntoGeo,
        rumboOrigenGrados: Double?,
    ): ResultadoRuta = avisar(delegado.rutaPorCamino(origen, pasoPor, destino, rumboOrigenGrados))

    private fun avisar(resultado: ResultadoRuta): ResultadoRuta {
        if (resultado is ResultadoRuta.Ok) alRuta(resultado.ruta.puntos)
        return resultado
    }
}
