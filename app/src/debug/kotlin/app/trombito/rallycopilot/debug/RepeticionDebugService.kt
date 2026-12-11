package app.trombito.rallycopilot.debug

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.util.Log
import app.trombito.rallycopilot.data.repeticion.render.DecodificadorBitmap
import app.trombito.rallycopilot.data.repeticion.render.RenderizadorVideo
import app.trombito.rallycopilot.motor.geo.FuenteAltura
import app.trombito.rallycopilot.motor.repeticion.Camara
import app.trombito.rallycopilot.motor.repeticion.DatosViaje
import app.trombito.rallycopilot.motor.repeticion.DuracionVideo
import app.trombito.rallycopilot.motor.repeticion.FormatoVideo
import app.trombito.rallycopilot.motor.repeticion.GeneradorGuion
import app.trombito.rallycopilot.motor.repeticion.GuionRepeticion
import app.trombito.rallycopilot.motor.repeticion.OpcionesRepeticion
import app.trombito.rallycopilot.motor.repeticion.PuntoViaje
import app.trombito.rallycopilot.motor.repeticion.Vec3
import app.trombito.rallycopilot.motor.teselas.FuenteBytesArchivo
import app.trombito.rallycopilot.motor.teselas.LectorPmtiles
import app.trombito.rallycopilot.motor.teselas.MuestreadorTerrarium
import java.io.File
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** Solo debug: hace el render del spike H48 como servicio en primer plano (ver [RepeticionDebugReceiver]). */
class RepeticionDebugService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        val canal = NotificationChannel(CANAL, "Repetición (debug)", NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(canal)
        val notificacion =
            Notification
                .Builder(this, CANAL)
                .setContentTitle("Spike repetición 3D")
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .build()
        startForeground(ID_NOTIFICACION, notificacion, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING)
        val extras = intent
        Thread({
            try {
                if (extras != null) ejecutar(applicationContext, extras)
            } finally {
                stopSelf(startId)
            }
        }, "repeticion-spike").start()
        return START_NOT_STICKY
    }

    private fun ejecutar(
        context: Context,
        intent: Intent,
    ) {
        val carpeta = File(context.getExternalFilesDir(null), "repeticion").apply { mkdirs() }
        val medidas = File(carpeta, "medidas.txt")
        try {
            val formato = intent.getStringExtra("formato") ?: "ambos"
            val desdeS = intent.getIntExtra("desde", 0)
            val segundos = intent.getIntExtra("segundos", SEGUNDOS_POR_DEFECTO)
            val pngCada = intent.getIntExtra("png_cada", PNG_CADA_POR_DEFECTO)
            val km = intent.getIntExtra("km", KM_POR_DEFECTO)
            val kmh = intent.getIntExtra("kmh", KMH_POR_DEFECTO)
            val elev = intent.getIntExtra("elev", 0)
            val sufijo = intent.getStringExtra("sufijo")?.let { "-$it" }.orEmpty()
            val dist = intent.getIntExtra("dist", DIST_POR_DEFECTO)
            val gpx = File(carpeta, intent.getStringExtra("gpx") ?: "ma-10-soller-lluc.gpx")
            val exag = intent.getFloatExtra("exag", OpcionesRepeticion.EXAGERACION_POR_DEFECTO.toFloat()).toDouble()
            val puntos = leerGpx(gpx, kmh)
            val largoM = largo(puntos)
            Log.i(TAG, "GPX ${gpx.name}: ${puntos.size} puntos, ${largoM.toInt()} m")
            val mapa = File(context.filesDir, "mapa")
            val fuenteDem = FuenteBytesArchivo.abrir(File(mapa, "relieve-mallorca.pmtiles"))
            val relieve = MuestreadorTerrarium(LectorPmtiles(fuenteDem).descomprimido(), ZOOM_DEM, DecodificadorBitmap())
            val opciones =
                OpcionesRepeticion(
                    formato =
                        when (formato) {
                            "vertical" -> FormatoVideo.VERTICAL_9_16
                            "horizontal" -> FormatoVideo.HORIZONTAL_16_9
                            else -> FormatoVideo.LOS_DOS
                        },
                    duracion = DuracionVideo.CORTA_30,
                    recorteFinM = (largoM - km * METROS_POR_KM).coerceAtLeast(0.0),
                    exageracionVertical = exag.coerceIn(OpcionesRepeticion.EXAGERACION_MIN, OpcionesRepeticion.EXAGERACION_MAX),
                )
            val t0 = System.nanoTime()
            val generados = GeneradorGuion.generar(DatosViaje(id = 1L, puntos = puntos), opciones, relieve)
            Log.i(TAG, "Guion: ${generados.size} formatos en ${(System.nanoTime() - t0) / NS_POR_MS} ms")
            val guiones = if (elev > 0) generados.map { rasante(it, elev.toDouble(), dist.toDouble(), relieve, exag) } else generados
            for (g in guiones) {
                val ctl = g.fotogramas.filterIndexed { i, _ -> i % g.fps == 0 && i / g.fps in 0..(desdeS + segundos) }
                ctl.forEach {
                    val c = it.camara
                    Log.i(
                        TAG,
                        "  t=%.0fs plano=%s elev=%.0f dist=%.0f fov=%.0f".format(
                            it.tiempoS, it.plano, c.elevacionGrados, c.distanciaM, c.campoVisionGrados,
                        ),
                    )
                }
            }
            val extras = carpeta.listFiles { f -> f.name.startsWith("satelite-") && f.name.endsWith(".mbtiles") }?.toList().orEmpty()
            val renderizador = RenderizadorVideo(mapa, extras)
            for (guion in guiones) {
                val nombre = if (guion.formato.ancho > guion.formato.alto) "horizontal" else "vertical"
                val desde = desdeS * guion.fps
                val cuantos = segundos * guion.fps
                val salida = File(carpeta, "repeticion-$nombre$sufijo.mp4")
                val dirPng = File(carpeta, "png-$nombre$sufijo")
                Log.i(TAG, "Render $nombre: $cuantos fotogramas desde $desde (${guion.fotogramas.size} en el guion)")
                val m = renderizador.renderizar(guion, salida, desde, cuantos, exag, dirPng, pngCada)
                val linea = m.copy(bytesArchivo = salida.length()).resumen()
                Log.i(TAG, linea)
                medidas.appendText(linea + "\n")
            }
            fuenteDem.close()
            Log.i(TAG, "FIN")
        } catch (e: Throwable) {
            Log.e(TAG, "Fallo del spike: ${e.message}", e)
            medidas.appendText("FALLO: ${e.stackTraceToString().take(MAX_TRAZA)}\n")
        }
    }

    /**
     * Prueba de cámara rasante: mantiene el objetivo, el acimut y el resto del guion, pero fija la elevación y la
     * distancia para que el horizonte entre en cuadro (los planos del guion bajan a 22° con un campo de visión de 40°).
     */
    private fun rasante(
        g: GuionRepeticion,
        elevGrados: Double,
        distM: Double,
        relieve: FuenteAltura,
        exag: Double,
    ): GuionRepeticion {
        val nuevos =
            g.fotogramas.map { f ->
                val c = f.camara
                val az = Math.toRadians(c.acimutGrados)
                val el = Math.toRadians(elevGrados)
                val x = c.objetivo.x + distM * cos(el) * sin(az)
                val y = c.objetivo.y + distM * cos(el) * cos(az)
                val z0 = c.objetivo.z + distM * sin(el)
                val p = g.proyeccion.aPunto(x, y)
                val suelo = (relieve.altura(p.lat, p.lon) ?: 0.0) * exag
                val camara: Camara = c.copy(posicion = Vec3(x, y, maxOf(z0, suelo + SUELO_MIN_M)))
                f.copy(camara = camara)
            }
        return GuionRepeticion(g.especificacion, g.proyeccion, g.ruta, nuevos, g.omitidoPorZonasM)
    }

    private fun leerGpx(
        archivo: File,
        kmh: Int,
    ): List<PuntoViaje> {
        val patron = Regex("""<trkpt\s+lat="([-\d.]+)"\s+lon="([-\d.]+)"""")
        val crudos = patron.findAll(archivo.readText()).map { it.groupValues[1].toDouble() to it.groupValues[2].toDouble() }.toList()
        val v = kmh / KMH_A_MS
        var acumulado = 0.0
        return crudos.mapIndexed { i, (lat, lon) ->
            if (i > 0) acumulado += distancia(crudos[i - 1], lat, lon)
            PuntoViaje(lat, lon, (acumulado / v * MS_POR_S).toLong(), v)
        }
    }

    private fun distancia(
        a: Pair<Double, Double>,
        lat: Double,
        lon: Double,
    ): Double =
        hypot(
            Math.toRadians(lat - a.first) * RADIO_TIERRA_M,
            Math.toRadians(lon - a.second) * RADIO_TIERRA_M * cos(Math.toRadians(lat)),
        )

    private fun largo(puntos: List<PuntoViaje>): Double =
        puntos.zipWithNext().sumOf { (a, b) -> distancia(a.lat to a.lon, b.lat, b.lon) }

    companion object {
        const val ACCION = "app.trombito.rallycopilot.dev.DEBUG_REPETICION"
        const val TAG = "RepeticionSpike"
        private const val CANAL = "repeticion_debug"
        private const val ID_NOTIFICACION = 4801
        private const val ZOOM_DEM = 13
        private const val SEGUNDOS_POR_DEFECTO = 10
        private const val PNG_CADA_POR_DEFECTO = 30
        private const val KM_POR_DEFECTO = 6
        private const val KMH_POR_DEFECTO = 60
        private const val DIST_POR_DEFECTO = 900
        private const val SUELO_MIN_M = 60.0
        private const val METROS_POR_KM = 1_000.0
        private const val KMH_A_MS = 3.6
        private const val MS_POR_S = 1_000.0
        private const val RADIO_TIERRA_M = 6_371_008.8
        private const val NS_POR_MS = 1_000_000.0
        private const val MAX_TRAZA = 1500
    }
}
