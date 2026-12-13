package app.trombito.rallycopilot.debug

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import app.trombito.rallycopilot.data.detalle.FuenteTeselas
import app.trombito.rallycopilot.data.repeticion.DatosRender
import app.trombito.rallycopilot.data.repeticion.RenderVideoGl
import app.trombito.rallycopilot.data.repeticion.ViajeParaVideo
import app.trombito.rallycopilot.data.repeticion.corredor.DescargadorCorredor
import app.trombito.rallycopilot.data.repeticion.corredor.RedAndroid
import app.trombito.rallycopilot.data.repeticion.render.AmbienteSolar
import app.trombito.rallycopilot.data.repeticion.render.DecodificadorBitmap
import app.trombito.rallycopilot.data.repeticion.render.OpcionesRender
import app.trombito.rallycopilot.data.repeticion.render.PerfilRutaVia
import app.trombito.rallycopilot.data.repeticion.render.RenderizadorVideo
import app.trombito.rallycopilot.data.repeticion.render.SolViaje
import app.trombito.rallycopilot.domain.repeticion.GeneradorRepeticion
import app.trombito.rallycopilot.domain.repeticion.ProgresoRepeticion
import app.trombito.rallycopilot.motor.geo.FuenteAltura
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.geo.Sol
import app.trombito.rallycopilot.motor.repeticion.Camara
import app.trombito.rallycopilot.motor.repeticion.DatosViaje
import app.trombito.rallycopilot.motor.repeticion.DuracionVideo
import app.trombito.rallycopilot.motor.repeticion.FormatoVideo
import app.trombito.rallycopilot.motor.repeticion.GeneradorGuion
import app.trombito.rallycopilot.motor.repeticion.GuionRepeticion
import app.trombito.rallycopilot.motor.repeticion.MuestraDelta
import app.trombito.rallycopilot.motor.repeticion.MuestraFantasma
import app.trombito.rallycopilot.motor.repeticion.OpcionesRepeticion
import app.trombito.rallycopilot.motor.repeticion.PuntoViaje
import app.trombito.rallycopilot.motor.repeticion.TramoViaje
import app.trombito.rallycopilot.motor.repeticion.Vec3
import app.trombito.rallycopilot.motor.teselas.FuenteBytesArchivo
import app.trombito.rallycopilot.motor.teselas.LectorPmtiles
import app.trombito.rallycopilot.motor.teselas.MuestreadorTerrarium
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.runBlocking
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Solo debug: hace los renders del spike H48/H49 como servicio en primer plano (ver [RepeticionDebugReceiver]). El
 * motor de render ([RenderizadorVideo]) y el corredor ([DescargadorCorredor]) son API reutilizable y no dependen de
 * este servicio: en producción los llamará una pantalla con la app abierta.
 */
class RepeticionDebugService : Service() {
    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Acceso {
        fun fuenteTeselas(): FuenteTeselas

        fun generadorRepeticion(): GeneradorRepeticion
    }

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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(ID_NOTIFICACION, notificacion, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING)
        } else {
            startForeground(ID_NOTIFICACION, notificacion)
        }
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

    @Suppress("LongMethod", "CyclomaticComplexMethod")
    private fun ejecutar(
        context: Context,
        intent: Intent,
    ) {
        val recorrido = intent.getLongExtra("recorrido", 0L)
        if (recorrido > 0L) {
            generarReal(context, intent, recorrido)
            return
        }
        val carpeta = File(context.getExternalFilesDir(null), "repeticion").apply { mkdirs() }
        val medidas = File(carpeta, "medidas.txt")
        try {
            val formato = intent.getStringExtra("formato") ?: "ambos"
            val desdeS = intent.getIntExtra("desde", 0)
            val segundos = intent.getIntExtra("segundos", SEGUNDOS_POR_DEFECTO)
            val pngCada = intent.getIntExtra("png_cada", PNG_CADA_POR_DEFECTO)
            val km = intent.getIntExtra("km", KM_POR_DEFECTO)
            val elev = intent.getIntExtra("elev", 0)
            val sufijo = intent.getStringExtra("sufijo")?.let { "-$it" }.orEmpty()
            val dist = intent.getIntExtra("dist", DIST_POR_DEFECTO)
            val gpx = File(carpeta, intent.getStringExtra("gpx") ?: "ma-10-soller-lluc.gpx")
            val exag = intent.getFloatExtra("exag", OpcionesRepeticion.EXAGERACION_POR_DEFECTO.toFloat()).toDouble()
            val auto = intent.getStringExtra("duracion") == "auto"
            val puntos = leerGpx(gpx)
            val largoM = largo(puntos)
            val tramos = if (intent.getBooleanExtra("sin_tramos", false)) emptyList() else tramosSinteticos(puntos)
            Log.i(TAG, "GPX ${gpx.name}: ${puntos.size} puntos, ${largoM.toInt()} m, ${tramos.size} tramos")
            val mapa = File(context.filesDir, "mapa")
            val fuenteDem = FuenteBytesArchivo.abrir(File(mapa, "relieve-mallorca.pmtiles"))
            val relieve =
                MuestreadorTerrarium(LectorPmtiles(fuenteDem).descomprimido(), ZOOM_DEM, DecodificadorBitmap())
            val opciones =
                OpcionesRepeticion(
                    formato =
                        when (formato) {
                            "vertical" -> FormatoVideo.VERTICAL_9_16
                            "horizontal" -> FormatoVideo.HORIZONTAL_16_9
                            else -> FormatoVideo.LOS_DOS
                        },
                    duracion = if (auto) DuracionVideo.AUTOMATICA else DuracionVideo.CORTA_30,
                    recorteFinM = (largoM - km * METROS_POR_KM).coerceAtLeast(0.0),
                    exageracionVertical =
                        exag.coerceIn(
                            OpcionesRepeticion.EXAGERACION_MIN,
                            OpcionesRepeticion.EXAGERACION_MAX,
                        ),
                )
            val t0 = System.nanoTime()
            val generados =
                GeneradorGuion.generar(
                    DatosViaje(id = 1L, puntos = puntos, tramos = tramos),
                    opciones,
                    relieve,
                )
            Log.i(TAG, "Guion: ${generados.size} formatos en ${(System.nanoTime() - t0) / NS_POR_MS} ms")
            val guiones =
                if (elev >
                    0
                ) {
                    generados.map { rasante(it, elev.toDouble(), dist.toDouble(), relieve, exag) }
                } else {
                    generados
                }
            guiones.forEach { verificarCamara(it, relieve, exag) }

            val origen = guiones.first().proyeccion.origen
            if (intent.getBooleanExtra("descargar", false)) descargarCorredor(context, mapa, guiones.first())
            val sol = solDelViaje(intent, origen)
            val perfil = cargarPerfil(mapa, guiones.first())

            val extras =
                carpeta
                    .listFiles { f ->
                        f.name.startsWith(
                            "satelite-",
                        ) && f.name.endsWith(".mbtiles")
                    }?.toList()
                    .orEmpty()
            if (intent.getBooleanExtra("produccion", false)) {
                // Mismo render que la pantalla (rótulos, delta, fantasma) sobre el guion del GPX y sus tramos de prueba.
                val datosViaje = DatosViaje(id = 1L, puntos = puntos, tramos = tramos)
                val viaje = ViajeParaVideo(datosViaje, System.currentTimeMillis())
                for (guion in guiones) {
                    val nombre = if (guion.formato.ancho > guion.formato.alto) "horizontal" else "vertical"
                    val salida = File(carpeta, "repeticion-$nombre$sufijo.mp4")
                    RenderVideoGl(context).renderizar(guion, DatosRender(opciones, viaje), salida, 1f, {}, { false })
                    Log.i(TAG, "Render de producción $nombre: ${salida.length()} bytes")
                }
                fuenteDem.close()
                Log.i(TAG, "FIN")
                return
            }
            val renderizador = RenderizadorVideo(mapa, extras)
            for (guion in guiones) {
                val nombre = if (guion.formato.ancho > guion.formato.alto) "horizontal" else "vertical"
                val desde = desdeS * guion.fps
                val cuantos = minOf(segundos * guion.fps, guion.fotogramas.size - desde)
                val salida = File(carpeta, "repeticion-$nombre$sufijo.mp4")
                val dirPng = File(carpeta, "png-$nombre$sufijo")
                Log.i(TAG, "Render $nombre: $cuantos fotogramas desde $desde (${guion.fotogramas.size} en el guion)")
                val m =
                    renderizador.renderizar(
                        guion,
                        salida,
                        desde,
                        cuantos,
                        OpcionesRender(exag, sol, perfil, tramos, dirPng, pngCada),
                        alProgreso = { hechos, total ->
                            if (hechos % PROGRESO_CADA ==
                                0
                            ) {
                                Log.i(TAG, "  $hechos/$total")
                            }
                        },
                    )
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
     * Genera el vídeo de un viaje real de Room con el generador de producción (`GeneradorRepeticionGl`): extras
     * `recorrido` (id), `formato` (vertical|horizontal|ambos), `duracion` (30|60|120|auto), `musica` (id de pista) y
     * `datos` (true: permite descargar con datos móviles). Los MP4 quedan en `files/repeticion/<id>/` como los de la
     * pantalla; el resultado y los tiempos salen en logcat con la etiqueta [TAG].
     */
    private fun generarReal(
        context: Context,
        intent: Intent,
        recorrido: Long,
    ) {
        try {
            val generador = EntryPointAccessors.fromApplication(context, Acceso::class.java).generadorRepeticion()
            val opciones =
                OpcionesRepeticion(
                    formato =
                        when (intent.getStringExtra("formato")) {
                            "horizontal" -> FormatoVideo.HORIZONTAL_16_9
                            "ambos" -> FormatoVideo.LOS_DOS
                            else -> FormatoVideo.VERTICAL_9_16
                        },
                    duracion =
                        when (intent.getStringExtra("duracion")) {
                            "60" -> DuracionVideo.NORMAL_60
                            "120" -> DuracionVideo.LARGA_120
                            "auto" -> DuracionVideo.AUTOMATICA
                            else -> DuracionVideo.CORTA_30
                        },
                    musicaId = intent.getStringExtra("musica"),
                )
            val t0 = System.nanoTime()
            runBlocking {
                generador.generar(recorrido, opciones, intent.getBooleanExtra("datos", false)).collect {
                    val calla = it is ProgresoRepeticion.Renderizando && it.porcentaje % PROGRESO_PCT != 0
                    if (!calla) Log.i(TAG, "GL: $it")
                }
            }
            Log.i(TAG, "GL: FIN en ${(System.nanoTime() - t0) / NS_POR_MS / MS_POR_S} s")
        } catch (e: Throwable) {
            Log.e(TAG, "Fallo del generador real: ${e.message}", e)
        }
    }

    private fun solDelViaje(
        intent: Intent,
        origen: PuntoGeo,
    ): SolViaje {
        val hora = LocalTime.parse(intent.getStringExtra("hora") ?: "12:00")
        val fecha = intent.getStringExtra("fecha")?.let(LocalDate::parse) ?: LocalDate.now()
        val instante = fecha.atTime(hora).atZone(Sol.zonaDe(origen)).toInstant()
        val sol = AmbienteSolar.de(origen, instante)
        Log.i(
            TAG,
            "Sol $fecha $hora: dir=${sol.direccion.joinToString {
                "%.2f".format(
                    it,
                )
            }} calidez=${sol.calidez} brillo=${sol.brillo}",
        )
        return sol
    }

    private fun cargarPerfil(
        mapa: File,
        guion: GuionRepeticion,
    ): PerfilRutaVia? {
        val t0 = System.nanoTime()
        val geo = guion.ruta.map { guion.proyeccion.aPunto(it.x, it.y) }
        val perfil = PerfilRutaVia.cargar(mapa, geo)
        val puentes = perfil?.tipos?.count { it == 1f } ?: 0
        val tuneles = perfil?.tipos?.count { it == 2f } ?: 0
        Log.i(
            TAG,
            "Perfil de vía: ${perfil != null} (${puentes * 5} m de puente, ${tuneles * 5} m de túnel) en ${(System.nanoTime() - t0) / NS_POR_MS} ms",
        )
        return perfil
    }

    /** Calcula y baja lo que falta del corredor (z18 ±400 m y, sin paquete, la pirámide) con la fuente real del IGN. */
    private fun descargarCorredor(
        context: Context,
        mapa: File,
        guion: GuionRepeticion,
    ) {
        val fuente = EntryPointAccessors.fromApplication(context, Acceso::class.java).fuenteTeselas()
        val descargador = DescargadorCorredor(mapa, fuente, RedAndroid(context))
        val geo =
            guion.ruta
                .filterIndexed {
                    i,
                    _,
                    ->
                    i % MUESTREO_CORREDOR == 0
                }.map { guion.proyeccion.aPunto(it.x, it.y) }
        val plan = descargador.planificar(geo)
        Log.i(
            TAG,
            "Corredor: faltan ${plan.faltantes.size} teselas (${plan.resumen()}), ~${plan.bytesEstimados / BYTES_MB} MB; paquete=${descargador.hayPaqueteSatelite()}",
        )
        val t0 = System.nanoTime()
        val r =
            runBlocking {
                descargador.descargar(
                    plan,
                    confirmarTamano = { true },
                    limiteBytes = { LIMITE_DEBUG_BYTES },
                    alProgreso = { h, t -> if (h % PROGRESO_TESELAS == 0) Log.i(TAG, "  corredor $h/$t") },
                )
            }
        Log.i(TAG, "Corredor: $r en ${(System.nanoTime() - t0) / NS_POR_MS / MS_POR_S} s")
    }

    /** Comprueba cámara y terreno: holgura mínima sobre el suelo y fotogramas con el coche tapado por una montaña. */
    private fun verificarCamara(
        g: GuionRepeticion,
        relieve: FuenteAltura,
        exag: Double,
    ) {
        fun terreno(
            x: Double,
            y: Double,
        ): Double {
            val p = g.proyeccion.aPunto(x, y)
            return (relieve.altura(p.lat, p.lon) ?: 0.0) * exag
        }
        var holguraMin = Double.MAX_VALUE
        var tapados = 0
        var racha = 0
        var rachaMax = 0
        for (f in g.fotogramas) {
            val c = f.camara.posicion
            holguraMin = minOf(holguraMin, c.z - terreno(c.x, c.y))
            var tapado = false
            for (k in 1 until MUESTRAS_VISTA) {
                val t = k.toDouble() / MUESTRAS_VISTA
                val x = c.x + (f.coche.x - c.x) * t
                val y = c.y + (f.coche.y - c.y) * t
                val z = c.z + (f.coche.z - c.z) * t
                if (terreno(x, y) > z + HOLGURA_VISTA_M) {
                    tapado = true
                    break
                }
            }
            if (tapado) {
                tapados++
                racha++
                rachaMax = maxOf(rachaMax, racha)
            } else {
                racha = 0
            }
        }
        Log.i(
            TAG,
            "Cámara ${g.formato}: holgura mínima sobre el suelo %.1f m; coche tapado en %d de %d fotogramas (racha máx %.2f s)"
                .format(holguraMin, tapados, g.fotogramas.size, rachaMax.toDouble() / g.fps),
        )
    }

    /**
     * Prueba de cámara rasante: mantiene el objetivo, el acimut y el resto del guion, pero fija la elevación y la
     * distancia para que el horizonte entre en cuadro (el guion de `main` aún baja a 22° con un campo de visión de 40°).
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

    /** Lee los puntos del GPX y les da una velocidad según la curvatura (rápido en recta, lento en horquilla). */
    private fun leerGpx(archivo: File): List<PuntoViaje> {
        val patron = Regex("""<trkpt\s+lat="([-\d.]+)"\s+lon="([-\d.]+)"""")
        val crudos =
            patron
                .findAll(archivo.readText())
                .map {
                    it.groupValues[1].toDouble() to
                        it.groupValues[2].toDouble()
                }.toList()
        val rumbos =
            DoubleArray(crudos.size) { i ->
                val a = crudos[maxOf(i - 1, 0)]
                val b = crudos[minOf(i + 1, crudos.lastIndex)]
                Math.toDegrees(atan2((b.second - a.second) * cos(Math.toRadians(a.first)), b.first - a.first))
            }
        val velocidad =
            DoubleArray(crudos.size) { i ->
                var giro = 0.0
                for (k in maxOf(i - VENTANA_CURVA, 1)..minOf(i + VENTANA_CURVA, crudos.lastIndex)) {
                    giro +=
                        abs(
                            ((rumbos[k] - rumbos[k - 1] + GRADOS_MEDIA_VUELTA + GRADOS_VUELTA) % GRADOS_VUELTA) -
                                GRADOS_MEDIA_VUELTA,
                        )
                }
                (VEL_MAX_MS - giro * VEL_POR_GRADO_MS).coerceIn(VEL_MIN_MS, VEL_MAX_MS)
            }
        var acumuladoMs = 0.0
        return crudos.mapIndexed { i, (lat, lon) ->
            if (i > 0) acumuladoMs += distancia(crudos[i - 1], lat, lon) / velocidad[i] * MS_POR_S
            PuntoViaje(lat, lon, acumuladoMs.toLong(), velocidad[i])
        }
    }

    /** Dos tramos de prueba, ambos con récord y con el fantasma de una pasada previa un 50 % más lenta. */
    private fun tramosSinteticos(puntos: List<PuntoViaje>): List<TramoViaje> {
        val total = puntos.last().tiempoMs

        fun tramo(
            nombre: String,
            desde: Double,
            hasta: Double,
        ): TramoViaje {
            val d = (total * desde).toLong()
            val h = (total * hasta).toLong()
            val dur = h - d
            return TramoViaje(
                nombre,
                d,
                h,
                esRecord = true,
                deltas =
                    (0..MUESTRAS_PRUEBA).map {
                        MuestraDelta(d + dur * it / MUESTRAS_PRUEBA, -(dur * 0.5 * it / MUESTRAS_PRUEBA).toLong())
                    },
                fantasma =
                    (0..MUESTRAS_PRUEBA).map {
                        MuestraFantasma((dur * 1.5 * it / MUESTRAS_PRUEBA).toLong(), it.toDouble() / MUESTRAS_PRUEBA)
                    },
            )
        }
        return listOf(tramo("TRAMO 1", 0.15, 0.45), tramo("TRAMO 2", 0.60, 0.90))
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
        private const val MUESTRAS_PRUEBA = 20
        private const val SEGUNDOS_POR_DEFECTO = 10
        private const val PNG_CADA_POR_DEFECTO = 30
        private const val KM_POR_DEFECTO = 6
        private const val DIST_POR_DEFECTO = 900
        private const val SUELO_MIN_M = 60.0
        private const val METROS_POR_KM = 1_000.0
        private const val MS_POR_S = 1_000.0
        private const val RADIO_TIERRA_M = 6_371_008.8
        private const val NS_POR_MS = 1_000_000.0
        private const val MAX_TRAZA = 1500
        private const val MUESTRAS_VISTA = 24
        private const val HOLGURA_VISTA_M = 2.0
        private const val VENTANA_CURVA = 3
        private const val GRADOS_VUELTA = 360.0
        private const val GRADOS_MEDIA_VUELTA = 180.0
        private const val VEL_MAX_MS = 32.0
        private const val VEL_MIN_MS = 8.0
        private const val VEL_POR_GRADO_MS = 0.12
        private const val PROGRESO_CADA = 150
        private const val PROGRESO_PCT = 10
        private const val PROGRESO_TESELAS = 500
        private const val MUESTREO_CORREDOR = 4
        private const val BYTES_MB = 1_000_000L
        private const val LIMITE_DEBUG_BYTES = 1_000_000_000L
    }
}
