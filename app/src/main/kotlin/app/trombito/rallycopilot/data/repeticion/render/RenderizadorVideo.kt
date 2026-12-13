package app.trombito.rallycopilot.data.repeticion.render

import android.graphics.Bitmap
import android.opengl.GLES30
import android.os.Debug
import android.os.SystemClock
import app.trombito.rallycopilot.comun.marcador.bitmapMarcador
import app.trombito.rallycopilot.data.repeticion.rotulos.BalizasPantalla
import app.trombito.rallycopilot.data.repeticion.rotulos.RotulosVideo
import app.trombito.rallycopilot.data.repeticion.rotulos.TipoBaliza
import app.trombito.rallycopilot.domain.ajustes.ColorMarcador
import app.trombito.rallycopilot.domain.ajustes.ContornoMarcador
import app.trombito.rallycopilot.domain.ajustes.IconoPosicion
import app.trombito.rallycopilot.domain.ajustes.OpcionesMarcador
import app.trombito.rallycopilot.motor.repeticion.GuionRepeticion
import app.trombito.rallycopilot.motor.repeticion.TramoViaje
import app.trombito.rallycopilot.motor.teselas.FuenteBytesArchivo
import app.trombito.rallycopilot.motor.teselas.LectorPmtiles
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

/** Medidas de un render (spike H48). */
data class MedidasRender(
    val archivo: String,
    val ancho: Int,
    val alto: Int,
    val fotogramas: Int,
    val codec: String,
    val muestras: Int,
    val msTotal: Long,
    val msFotogramaMedio: Double,
    val msFotogramaP95: Double,
    val msEscenaMedio: Double,
    val msEscenaP95: Double,
    val msPrimerFotograma: Double,
    val teselasMedias: Double,
    val triangulosMedios: Double,
    val teselasDemCache: Int,
    val teselasSatCache: Int,
    val picoPssMb: Double,
    val bytesArchivo: Long,
) {
    fun resumen(): String {
        val medidas =
            "ms/fot=%.1f (p95 %.1f) escena=%.1f (p95 %.1f) primero=%.0f teselas=%.0f tri=%.0f dem=%d sat=%d " +
                "pss=%.0fMB mp4=%dKB"
        return "$archivo ${ancho}x$alto fot=$fotogramas codec=$codec msTotal=$msTotal " +
            medidas.format(
                msFotogramaMedio,
                msFotogramaP95,
                msEscenaMedio,
                msEscenaP95,
                msPrimerFotograma,
                teselasMedias,
                triangulosMedios,
                teselasDemCache,
                teselasSatCache,
                picoPssMb,
                bytesArchivo / 1024,
            )
    }
}

/** Una baliza del mundo (salida, meta o pico G) en metros locales del guion; el render la proyecta a 2D. */
class BalizaMundo(
    val tipo: TipoBaliza,
    val x: Double,
    val y: Double,
    val z: Double,
    val numero: Int = 0,
    val g: Double = 0.0,
)

/**
 * Lo que personaliza un render: [exageracion] vertical (la del guion), [sol] del viaje, [perfilVia] para puentes y
 * túneles, [tramos] cuyos arcos se pintan y, si se quieren fotogramas de referencia, [dirPng] cada [pngCada].
 */
@Suppress("LongParameterList")
class OpcionesRender(
    val exageracion: Double,
    val sol: SolViaje = SolViaje.MEDIODIA,
    val perfilVia: PerfilRutaVia? = null,
    val tramos: List<TramoViaje> = emptyList(),
    val dirPng: File? = null,
    val pngCada: Int = 30,
    val escalaPng: Float = 0.5f,
    val bitrate: Int = 14_000_000,
    /** Resolución respecto a la del formato (1 = completa); el reintento del codificador baja a 2/3 (720p). */
    val escala: Float = 1f,
    /** Rótulos que se pintan encima de cada fotograma (creados con la misma [escala]); el llamador los libera. */
    val rotulos: RotulosVideo? = null,
    /** Balizas del mundo cuyas etiquetas dibujan los [rotulos]; solo las que están a menos de [alcanceBalizasM]. */
    val balizas: List<BalizaMundo> = emptyList(),
    val alcanceBalizasM: Double = 3_000.0,
    /** PMTiles de relieve (Terrarium z13); null = el de Mallorca instalado en la carpeta de mapas. */
    val relieve: File? = null,
    /** El icono de posición elegido en la app con sus colores (null: la flecha de fábrica). */
    val marcador: MarcadorRender? = null,
)

/** El icono de posición del usuario ([icono] con sus [opciones]) que hace de marcador del coche en el vídeo. */
class MarcadorRender(
    val icono: IconoPosicion,
    val opciones: OpcionesMarcador,
)

/**
 * Spike H48: de un [GuionRepeticion] a un MP4 H.264. EGL grabable → escena a un FBO multimuestra → resolución →
 * superficie del `MediaCodec`, con `eglPresentationTimeANDROID(n / fps)`. Todo en el hilo que lo llama.
 */
class RenderizadorVideo(
    private val carpetaMapa: File,
    private val satelitesExtra: List<File> = emptyList(),
    private val msaa: Int = 4,
) {
    /**
     * Renderiza [cuantos] fotogramas de [guion] a partir de [desde] en [salida]. API reutilizable por una pantalla:
     * [alProgreso] recibe (hechos, total) tras cada fotograma y [cancelado] se consulta antes de cada uno; si da
     * `true` se lanza [java.util.concurrent.CancellationException] y se borra el archivo a medias. Ejecutar en un hilo
     * propio (el contexto EGL y el codificador viven en él); no necesita ningún servicio.
     */
    @Suppress("LongMethod", "CyclomaticComplexMethod", "LongParameterList")
    fun renderizar(
        guion: GuionRepeticion,
        salida: File,
        desde: Int,
        cuantos: Int,
        opciones: OpcionesRender,
        alProgreso: (Int, Int) -> Unit = { _, _ -> },
        cancelado: () -> Boolean = { false },
    ): MedidasRender {
        val exageracion = opciones.exageracion
        val dirPng = opciones.dirPng
        val pngCada = opciones.pngCada
        val escalaPng = opciones.escalaPng
        val bitrate = opciones.bitrate
        val ancho = (guion.formato.ancho * opciones.escala).roundToInt() and 1.inv()
        val alto = (guion.formato.alto * opciones.escala).roundToInt() and 1.inv()
        val rotulos = opciones.rotulos
        val capa = if (rotulos != null) CapaRotulos() else null
        val balizas = BalizasPantalla()
        val punto = FloatArray(2)
        val fuenteDem = FuenteBytesArchivo.abrir(opciones.relieve ?: File(carpetaMapa, "relieve-mallorca.pmtiles"))
        val lector = LectorPmtiles(fuenteDem)
        val satelite = ProveedorConjunto.satelite(carpetaMapa, satelitesExtra)
        val marcador = opciones.marcador ?: MarcadorRender(IconoPosicion.FLECHA, OpcionesMarcador())
        val densidadMarcador = DENSIDAD_MARCADOR * min(ancho, alto) / REF_LADO_CORTO
        val bitmapCoche = bitmapMarcador(marcador.icono, marcador.opciones, densidadMarcador)
        val bitmapFantasma =
            bitmapMarcador(
                marcador.icono,
                marcador.opciones.copy(principal = ColorMarcador.LATON, contorno = ContornoMarcador.CLARO, halo = true),
                densidadMarcador,
            )
        val codificador = CodificadorMp4(ancho, alto, guion.fps, bitrate, salida)
        val egl = ContextoEgl(codificador.superficie)
        var escena: EscenaGl? = null
        var cacheDem: CacheDem? = null
        var cacheSat: CacheSatelite? = null
        var cancelando = false
        val fbos = IntArray(2)
        val rbs = IntArray(2)
        val texResuelta = IntArray(1)
        try {
            egl.activar()
            cacheDem = CacheDem(lector, DecodificadorBitmap())
            cacheSat = CacheSatelite(satelite)
            val visual = RutaVisual.de(guion, exageracion, opciones.perfilVia)
            val hitos = HitosTramo.de(visual, guion, opciones.tramos)
            escena =
                EscenaGl(
                    guion,
                    AjustesEscena(ancho, alto, exageracion, sol = opciones.sol),
                    cacheDem,
                    cacheSat,
                    satelite.indiceDetalle(),
                    visual,
                    hitos,
                    CapaMarcadores(bitmapCoche, bitmapFantasma, ancho.toFloat(), alto.toFloat()),
                )
            escena.inicializar()
            capa?.inicializar()
            crearFbos(ancho, alto, fbos, rbs, texResuelta)
            val msFot = DoubleArray(cuantos)
            val msEscena = DoubleArray(cuantos)
            var teselas = 0.0
            var triangulos = 0.0
            var pico = 0.0
            val inicio = SystemClock.elapsedRealtime()
            dirPng?.mkdirs()
            for (i in 0 until cuantos) {
                if (cancelado()) throw java.util.concurrent.CancellationException("Render cancelado")
                val t0 = System.nanoTime()
                val f = guion.fotogramas[(desde + i).coerceAtMost(guion.fotogramas.size - 1)]
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbos[0])
                GLES30.glViewport(0, 0, ancho, alto)
                escena.dibujar(f, i)
                // Resolver MSAA y copiar a la superficie del codificador.
                GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, fbos[0])
                GLES30.glBindFramebuffer(GLES30.GL_DRAW_FRAMEBUFFER, fbos[1])
                GLES30.glBlitFramebuffer(
                    0,
                    0,
                    ancho,
                    alto,
                    0,
                    0,
                    ancho,
                    alto,
                    GLES30.GL_COLOR_BUFFER_BIT,
                    GLES30.GL_NEAREST,
                )
                if (capa != null && rotulos != null) {
                    proyectarBalizas(opciones, escena, f, punto, balizas)
                    GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbos[1])
                    GLES30.glViewport(0, 0, ancho, alto)
                    capa.dibujar(rotulos.dibujar(f, balizas))
                }
                GLES30.glFinish()
                val t1 = System.nanoTime()
                if (dirPng != null &&
                    i % pngCada == 0
                ) {
                    guardarPng(
                        fbos[1],
                        ancho,
                        alto,
                        escalaPng,
                        File(
                            dirPng,
                            "f_%04d.png".format(desde + i),
                        ),
                    )
                }
                GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, fbos[1])
                GLES30.glBindFramebuffer(GLES30.GL_DRAW_FRAMEBUFFER, 0)
                GLES30.glBlitFramebuffer(
                    0,
                    0,
                    ancho,
                    alto,
                    0,
                    0,
                    ancho,
                    alto,
                    GLES30.GL_COLOR_BUFFER_BIT,
                    GLES30.GL_NEAREST,
                )
                egl.fijarInstante(i * NANOS_POR_S / guion.fps)
                egl.intercambiar()
                codificador.vaciar(esperarFin = false)
                val t2 = System.nanoTime()
                alProgreso(i + 1, cuantos)
                msEscena[i] = (t1 - t0) / NS_POR_MS
                msFot[i] = (t2 - t0) / NS_POR_MS
                teselas += escena.estadisticas.teselas
                triangulos += escena.estadisticas.triangulos
                if (i % 15 ==
                    0
                ) {
                    pico = maxOf(pico, Debug.MemoryInfo().also { Debug.getMemoryInfo(it) }.totalPss / KB_POR_MB)
                }
            }
            codificador.terminar()
            val total = SystemClock.elapsedRealtime() - inicio
            val m =
                MedidasRender(
                    archivo = salida.name,
                    ancho = ancho,
                    alto = alto,
                    fotogramas = cuantos,
                    codec = codificador.nombreCodec,
                    muestras = cuantos,
                    msTotal = total,
                    msFotogramaMedio = msFot.average(),
                    msFotogramaP95 = percentil(msFot, P95),
                    msEscenaMedio = msEscena.average(),
                    msEscenaP95 = percentil(msEscena, P95),
                    msPrimerFotograma = msFot[0],
                    teselasMedias = teselas / cuantos,
                    triangulosMedios = triangulos / cuantos,
                    teselasDemCache = cacheDem.enCache,
                    teselasSatCache = cacheSat.enCache,
                    picoPssMb = pico,
                    bytesArchivo = 0,
                )
            return m
        } catch (e: java.util.concurrent.CancellationException) {
            cancelando = true
            throw e
        } finally {
            runCatching { escena?.liberar() }
            runCatching { bitmapCoche.recycle() }
            runCatching { bitmapFantasma.recycle() }
            runCatching { capa?.liberar() }
            runCatching { cacheDem?.liberar() }
            runCatching { cacheSat?.liberar() }
            runCatching { GLES30.glDeleteFramebuffers(2, fbos, 0) }
            runCatching { GLES30.glDeleteRenderbuffers(2, rbs, 0) }
            runCatching { GLES30.glDeleteTextures(1, texResuelta, 0) }
            runCatching { codificador.liberar() }
            runCatching { egl.liberar() }
            runCatching { fuenteDem.close() }
            runCatching { satelite.close() }
            if (cancelando) salida.delete()
        }
    }

    /** Pone en [balizas] las del mundo que la cámara de [f] ve de frente y a menos de `alcanceBalizasM`. */
    private fun proyectarBalizas(
        opciones: OpcionesRender,
        escena: EscenaGl,
        f: app.trombito.rallycopilot.motor.repeticion.Fotograma,
        punto: FloatArray,
        balizas: BalizasPantalla,
    ) {
        balizas.limpiar()
        val cam = f.camara.posicion
        val alcance = opciones.alcanceBalizasM
        val cercanas = opciones.balizas.filter { hypot(hypot(it.x - cam.x, it.y - cam.y), it.z - cam.z) <= alcance }
        for (b in cercanas) {
            val proyectada = escena.proyectar(b.x, b.y, b.z, punto)
            val cabe = !proyectada || balizas.anadir(b.tipo, punto[0], punto[1], b.numero, b.g)
            if (!cabe) break
        }
        val fantasma = f.fantasma
        val delta =
            f.rotulos.tramo
                ?.takeIf { !it.terminado }
                ?.deltaMs
        if (fantasma != null && delta != null &&
            escena.proyectar(fantasma.x, fantasma.y, fantasma.z, punto)
        ) {
            balizas.anadir(TipoBaliza.FANTASMA, punto[0], punto[1], delta.toInt())
        }
    }

    private fun percentil(
        v: DoubleArray,
        p: Double,
    ): Double = v.sorted().let { it[((it.size - 1) * p).toInt()] }

    @Suppress("LongMethod", "LoopWithTooManyJumpStatements") // arranque GL: framebuffers MSAA con reintento de muestras
    private fun crearFbos(
        ancho: Int,
        alto: Int,
        fbos: IntArray,
        rbs: IntArray,
        tex: IntArray,
    ) {
        GLES30.glGenFramebuffers(2, fbos, 0)
        GLES30.glGenRenderbuffers(2, rbs, 0)
        var muestras = msaa
        while (true) {
            GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, rbs[0])
            GLES30.glRenderbufferStorageMultisample(GLES30.GL_RENDERBUFFER, muestras, GLES30.GL_RGBA8, ancho, alto)
            GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, rbs[1])
            GLES30.glRenderbufferStorageMultisample(
                GLES30.GL_RENDERBUFFER,
                muestras,
                GLES30.GL_DEPTH_COMPONENT24,
                ancho,
                alto,
            )
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbos[0])
            GLES30.glFramebufferRenderbuffer(
                GLES30.GL_FRAMEBUFFER,
                GLES30.GL_COLOR_ATTACHMENT0,
                GLES30.GL_RENDERBUFFER,
                rbs[0],
            )
            GLES30.glFramebufferRenderbuffer(
                GLES30.GL_FRAMEBUFFER,
                GLES30.GL_DEPTH_ATTACHMENT,
                GLES30.GL_RENDERBUFFER,
                rbs[1],
            )
            if (GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) == GLES30.GL_FRAMEBUFFER_COMPLETE &&
                GLES30.glGetError() == GLES30.GL_NO_ERROR
            ) {
                break
            }
            check(muestras > 0) { "FBO de escena incompleto" }
            android.util.Log.w("RepeticionSpike", "MSAA x$muestras no disponible; se baja")
            muestras = if (muestras > 2) 2 else 0
            if (muestras == 0) {
                GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, rbs[0])
                GLES30.glRenderbufferStorage(GLES30.GL_RENDERBUFFER, GLES30.GL_RGBA8, ancho, alto)
                GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, rbs[1])
                GLES30.glRenderbufferStorage(GLES30.GL_RENDERBUFFER, GLES30.GL_DEPTH_COMPONENT24, ancho, alto)
                GLES30.glFramebufferRenderbuffer(
                    GLES30.GL_FRAMEBUFFER,
                    GLES30.GL_COLOR_ATTACHMENT0,
                    GLES30.GL_RENDERBUFFER,
                    rbs[0],
                )
                GLES30.glFramebufferRenderbuffer(
                    GLES30.GL_FRAMEBUFFER,
                    GLES30.GL_DEPTH_ATTACHMENT,
                    GLES30.GL_RENDERBUFFER,
                    rbs[1],
                )
                check(GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) == GLES30.GL_FRAMEBUFFER_COMPLETE) {
                    "FBO sin MSAA incompleto"
                }
                break
            }
        }
        GLES30.glGenTextures(1, tex, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex[0])
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D,
            0,
            GLES30.GL_RGBA8,
            ancho,
            alto,
            0,
            GLES30.GL_RGBA,
            GLES30.GL_UNSIGNED_BYTE,
            null,
        )
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbos[1])
        GLES30.glFramebufferTexture2D(
            GLES30.GL_FRAMEBUFFER,
            GLES30.GL_COLOR_ATTACHMENT0,
            GLES30.GL_TEXTURE_2D,
            tex[0],
            0,
        )
        check(GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) == GLES30.GL_FRAMEBUFFER_COMPLETE) {
            "FBO de resolución incompleto"
        }
        android.util.Log.i("RepeticionSpike", "FBO ${ancho}x$alto MSAA x$muestras")
    }

    private fun guardarPng(
        fbo: Int,
        ancho: Int,
        alto: Int,
        escala: Float,
        archivo: File,
    ) {
        GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, fbo)
        val buf = ByteBuffer.allocateDirect(ancho * alto * 4).order(ByteOrder.nativeOrder())
        GLES30.glReadPixels(0, 0, ancho, alto, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, buf)
        buf.rewind()
        val crudo = Bitmap.createBitmap(ancho, alto, Bitmap.Config.ARGB_8888)
        crudo.copyPixelsFromBuffer(buf)
        val volteado =
            Bitmap.createBitmap(
                crudo,
                0,
                0,
                ancho,
                alto,
                android.graphics.Matrix().apply {
                    preScale(1f, -1f)
                },
                false,
            )
        val final =
            if (escala !=
                1f
            ) {
                Bitmap.createScaledBitmap(volteado, (ancho * escala).toInt(), (alto * escala).toInt(), true)
            } else {
                volteado
            }
        FileOutputStream(archivo).use { final.compress(Bitmap.CompressFormat.PNG, 100, it) }
        crudo.recycle()
    }

    private companion object {
        const val NANOS_POR_S = 1_000_000_000L
        const val NS_POR_MS = 1_000_000.0
        const val KB_POR_MB = 1024.0
        const val P95 = 0.95

        /** Densidad con la que se pinta el marcador en un vídeo de 1080 px de lado corto (el icono mide ~150 px). */
        const val DENSIDAD_MARCADOR = 2.5f
        const val REF_LADO_CORTO = 1080f
    }
}
