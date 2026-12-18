package app.trombito.rallycopilot.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/**
 * Solo debug (spike H48 de la repetición 3D). Renderiza un clip MP4 con relieve 3D de una traza GPX y lo escribe en
 * `<carpeta externa de la app>/files/repeticion/` (en el emulador `/sdcard/Android/data/<paquete>/files/repeticion/`):
 *
 * `adb -s emulator-5554 shell am broadcast -n app.trombito.rallycopilot.dev/app.trombito.rallycopilot.debug.RepeticionDebugReceiver
 *  -a app.trombito.rallycopilot.dev.DEBUG_REPETICION [--es formato vertical|horizontal|ambos] [--ei desde 0]
 *  [--ei segundos 10] [--ei png_cada 30] [--ei km 6] [--ei kmh 60] [--es gpx ma-10-soller-lluc.gpx]
 *  [--ei elev 12] [--ei dist 900]   (cámara rasante de prueba: elevación y distancia fijas sobre el mismo guion)`
 *
 * Con `--el recorrido <id>` en lugar del GPX genera el vídeo de un viaje de Room con el generador real
 * (`GeneradorRepeticionGl`): `[--es formato vertical|horizontal|ambos] [--es duracion 30|60|120|auto] [--es musica <id>]
 * [--ez datos true]`; el vídeo queda en `files/repeticion/<id>/` y el progreso en logcat (`RepeticionSpike`, «GL: …»).
 *
 * El sistema congela los procesos sin componentes en primer plano (y no deja arrancar un servicio en primer plano
 * desde un receptor lanzado por `am broadcast`: `ForegroundServiceStartNotAllowedException`). Por eso el trabajo lo
 * hace [RepeticionDebugService] y **el disparador fiable es** `adb shell am start-foreground-service -n
 * app.trombito.rallycopilot.dev/app.trombito.rallycopilot.debug.RepeticionDebugService -a ...DEBUG_REPETICION <mismos
 * extras>`; este receptor lo intenta y deja el error en logcat.
 */
class RepeticionDebugReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (intent.action != RepeticionDebugService.ACCION) return
        val servicio = Intent(context, RepeticionDebugService::class.java).putExtras(intent)
        runCatching { context.startForegroundService(servicio) }
            .onFailure { Log.e(RepeticionDebugService.TAG, "No se pudo arrancar el servicio: ${it.message}", it) }
    }
}
