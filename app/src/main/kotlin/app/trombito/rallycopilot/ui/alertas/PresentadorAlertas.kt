@file:Suppress("TooManyFunctions") // un criterio de presentación por función: el principal y sus auxiliares privados

package app.trombito.rallycopilot.ui.alertas

import app.trombito.rallycopilot.domain.alertas.AlertasEnCurso
import app.trombito.rallycopilot.domain.alertas.IncidenciasVigentes
import app.trombito.rallycopilot.domain.alertas.RadarProximo
import app.trombito.rallycopilot.domain.alertas.TramoActivo
import app.trombito.rallycopilot.motor.alertas.Incidencia
import app.trombito.rallycopilot.motor.alertas.IncidenciaCercana
import app.trombito.rallycopilot.motor.alertas.TipoRadar
import java.time.Instant
import kotlin.math.roundToInt

/** Los datos de incidencias se declaran antiguos pasados 30 minutos. */
internal const val UMBRAL_ANTIGUEDAD_MS = 30L * 60_000L

/** El banner avisa de una incidencia de la ruta desde esta distancia (la ventana máxima del aviso por voz). */
internal const val DISTANCIA_AVISO_INCIDENCIA_M = 800.0

private const val PASO_DISTANCIA_M = 10

/**
 * Convierte lo que publica el dominio en lo que pinta la UI. Sin conducción en curso ([alertas] null) se enseñan las
 * incidencias vigentes de [vigentes] (sin las caducadas a [ahoraMs]); conduciendo, las que ya filtró la sesión (las de
 * la ruta y las del radio de 3 km). Prioridad del banner: radar antes que incidencia. [seleccion] es lo tocado en el
 * mapa: su bocadillo (con todo el detalle) manda sobre el de aproximación; si el elemento ya no existe entre los de
 * [elementos] (y los marcadores y radares de ahora), no hay bocadillo ni selección.
 */
@Suppress("LongParameterList") // los datos del dominio, el reloj, lo tocado y lo que hay en el mapa
internal fun presentarAlertas(
    alertas: AlertasEnCurso?,
    vigentes: IncidenciasVigentes,
    ahoraMs: Long,
    seleccion: SeleccionMapa? = null,
    radares: RadaresUi = RadaresUi(),
    elementos: ElementosTocables = ElementosTocables(),
): AlertasUiState {
    val cercanas = alertas?.incidencias ?: incidenciasFueraDeConduccion(vigentes, ahoraMs)
    val marcadores = marcadoresDe(cercanas, Instant.ofEpochMilli(ahoraMs))
    val antiguedadMs =
        if (alertas != null) alertas.antiguedadIncidenciasMs else antiguedadDe(vigentes, ahoraMs)
    val hayError = if (alertas != null) alertas.errorIncidencias != null else vigentes.errorUltimo != null
    val tocables =
        elementos.copy(
            incidencias = marcadores,
            radares = radares,
            antiguedadIncidenciasMs = antiguedadMs,
            antiguedadPorFuenteMs = antiguedadPorFuente(vigentes, ahoraMs),
        )
    val bocadilloTocado = seleccion?.let { bocadilloDeSeleccion(it, tocables) }
    return AlertasUiState(
        aviso = alertas?.let { avisoDe(it, cercanas) },
        panel = alertas?.let(::panelDe) ?: AlertasPanel(),
        marcadores = marcadores,
        frescura = frescuraDe(antiguedadMs, hayError),
        radares = radares,
        bocadillo = bocadilloTocado ?: alertas?.let { bocadilloDe(it, cercanas, marcadores, radares) },
        seleccionada = seleccion.takeIf { bocadilloTocado != null },
    )
}

private fun incidenciasFueraDeConduccion(
    vigentes: IncidenciasVigentes,
    ahoraMs: Long,
): List<IncidenciaCercana> {
    val ahora = Instant.ofEpochMilli(ahoraMs)
    return vigentes.incidencias
        .filterNot { it.caducadaEn(ahora) }
        .map { IncidenciaCercana(it, enRuta = false, distanciaM = 0.0) }
}

private fun antiguedadDe(
    vigentes: IncidenciasVigentes,
    ahoraMs: Long,
): Long? = vigentes.obtenidasEn?.let { (ahoraMs - it.toEpochMilli()).coerceAtLeast(0L) }

/** Cuánto hace que se descargó la copia de cada fuente que tiene una. */
private fun antiguedadPorFuente(
    vigentes: IncidenciasVigentes,
    ahoraMs: Long,
): Map<String, Long> =
    vigentes.fuentes
        .mapNotNull { f -> f.obtenidasEn?.let { f.fuente to (ahoraMs - it.toEpochMilli()).coerceAtLeast(0L) } }
        .toMap()

/**
 * Sin copia ([antiguedadMs] null) no hay nada que decir (ni incidencias): ni siquiera un error. Con copia, el
 * indicador sale si es vieja o si el último refresco falló.
 */
internal fun frescuraDe(
    antiguedadMs: Long?,
    hayError: Boolean,
): FrescuraIncidencias? =
    antiguedadMs
        ?.takeIf { hayError || it > UMBRAL_ANTIGUEDAD_MS }
        ?.let { FrescuraIncidencias(it, hayError) }

/** Radar próximo antes que incidencia de la ruta (a ≤ 800 m, la más cercana). */
private fun avisoDe(
    alertas: AlertasEnCurso,
    cercanas: List<IncidenciaCercana>,
): AvisoAlerta? =
    alertas.radarProximo?.let(::avisoDeRadar)
        ?: cercanas
            .filter { it.enRuta && it.distanciaM <= DISTANCIA_AVISO_INCIDENCIA_M }
            .minByOrNull { it.distanciaM }
            ?.let(::avisoDeIncidencia)

private fun avisoDeIncidencia(cercana: IncidenciaCercana) =
    AvisoAlerta.Incidencia(
        cercana.incidencia.tipo,
        cercana.incidencia.carretera,
        redondear(cercana.distanciaM),
        cercana.incidencia.subtipo,
    )

private fun avisoDeRadar(radar: RadarProximo): AvisoAlerta.Radar {
    // Un fijo del otro sentido no enseña su límite: no es el de este coche.
    val limite = radar.limiteKmh.takeUnless { radar.sentidoContrario }
    return AvisoAlerta.Radar(claseDe(radar.tipo), redondear(radar.distanciaM), limite, radar.sentidoContrario)
}

private fun redondear(metros: Double): Int =
    (metros.coerceAtLeast(0.0) / PASO_DISTANCIA_M).roundToInt() * PASO_DISTANCIA_M

private fun panelDe(alertas: AlertasEnCurso) =
    AlertasPanel(
        rojo = alertas.exceso.rojo,
        // El parpadeo siempre va con el rojo: si el dominio dijera exceso sin rojo, no se contradice la cifra.
        exceso = alertas.exceso.rojo && alertas.exceso.exceso,
        tramo = alertas.tramo?.let(::mediaDe),
    )

private fun mediaDe(tramo: TramoActivo) =
    MediaTramoUi(tramo.mediaKmh?.roundToInt(), tramo.superaLimite, tramo.terminado)
