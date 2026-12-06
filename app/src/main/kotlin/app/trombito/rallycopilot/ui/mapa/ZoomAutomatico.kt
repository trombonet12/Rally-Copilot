package app.trombito.rallycopilot.ui.mapa

import app.trombito.rallycopilot.motor.mapa.ContextoZoom
import app.trombito.rallycopilot.motor.mapa.SuavizadorZoom
import app.trombito.rallycopilot.motor.mapa.ZoomContextual

/** Pausa del zoom automático tras un pellizco del usuario. */
internal const val PAUSA_ZOOM_MS = 8_000L

/**
 * Zoom automático del mapa: la curva por velocidad del motor con el ajuste de Joan, suavizada. Sin velocidad conocida
 * mantiene el último zoom (null si aún no hubo ninguno). Un pellizco ([pausar]) lo congela [PAUSA_ZOOM_MS]. Con
 * [contexto] (lo que viene por delante: maniobra, curva cerrada) la cámara se acerca a ellas y se aleja si no hay
 * nada (ver [ZoomContextual]); sin contexto no cambia nada.
 */
internal class ZoomAutomatico(
    private val suavizador: SuavizadorZoom = SuavizadorZoom(),
    private val contextual: ZoomContextual = ZoomContextual(),
) {
    /** [ahoraMs] es el reloj monótono de las fijaciones; [velocidadKmh] o [ahoraMs] null = no hay fijación. */
    fun actualizar(
        velocidadKmh: Int?,
        ahoraMs: Long?,
        nivel: Int,
        contexto: ContextoZoom? = null,
    ): Double? =
        if (velocidadKmh == null || ahoraMs == null) {
            suavizador.zoomActual
        } else {
            val kmh = velocidadKmh.toDouble()
            suavizador.actualizar(kmh, nivel, ahoraMs, contextual.ajuste(kmh, contexto))
        }

    fun pausar(
        zoomManual: Double,
        ahoraMs: Long,
    ) = suavizador.pausar(ahoraMs + PAUSA_ZOOM_MS, zoomManual)
}
