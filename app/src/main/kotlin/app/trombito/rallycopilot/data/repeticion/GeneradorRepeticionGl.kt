package app.trombito.rallycopilot.data.repeticion

import android.annotation.SuppressLint
import app.trombito.rallycopilot.data.repeticion.audio.FraseVoz
import app.trombito.rallycopilot.data.repeticion.audio.PlanVoz
import app.trombito.rallycopilot.data.repeticion.corredor.PlanCorredor
import app.trombito.rallycopilot.di.DispatcherDefault
import app.trombito.rallycopilot.domain.repeticion.AlmacenVideosRepeticion
import app.trombito.rallycopilot.domain.repeticion.GeneradorRepeticion
import app.trombito.rallycopilot.domain.repeticion.MotivoFalloRepeticion
import app.trombito.rallycopilot.domain.repeticion.PistaMusica
import app.trombito.rallycopilot.domain.repeticion.Preparacion
import app.trombito.rallycopilot.domain.repeticion.ProgresoRepeticion
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.repeticion.FormatoRender
import app.trombito.rallycopilot.motor.repeticion.GeneradorGuion
import app.trombito.rallycopilot.motor.repeticion.GuionRepeticion
import app.trombito.rallycopilot.motor.repeticion.OpcionesRepeticion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import kotlin.coroutines.coroutineContext
import kotlin.math.ceil

/**
 * El generador real de la repetición: del viaje de Room a un MP4 con terreno 3D, rótulos y música (ver
 * `docs/investigacion/repeticion-3d.md`). Lo ejecuta `TrabajoRepeticionVideo` (WorkManager en primer plano, con la
 * pantalla apagada o cerrada): la descarga del corredor, el render GL y la mezcla de la música corren en
 * [dispositivo] y el flujo emite el progreso. Todo lo que toca disco, red o GPU entra por los colaboradores de
 * [ColaboradoresGeneracion.kt], para probar el orden, los estados y la cancelación con falsos.
 *
 * Cancelar (el flujo o [cancelar]) detiene el render entre fotogramas y borra los temporales; un fallo esperable sale
 * como [ProgresoRepeticion.Fallo]. Si el codificador falla a resolución completa se reintenta a 720p y, si la música
 * no se puede mezclar, el vídeo sale sin ella. Los colaboradores son el límite de pruebas: cada uno es un falso.
 */
@Suppress("LongParameterList", "TooGenericExceptionCaught", "TooManyFunctions")
class GeneradorRepeticionGl internal constructor(
    private val cargador: CargadorViaje,
    private val relieve: RelieveViaje,
    private val corredor: CorredorSatelite,
    private val render: RenderVideo,
    private val mezclador: MezcladorMusica,
    private val almacen: AlmacenVideosRepeticion,
    private val dispositivo: CoroutineDispatcher,
    private val golpes: ProveedorGolpes = ProveedorGolpes { null },
    private val reloj: () -> Long,
) : GeneradorRepeticion {
    @Inject
    constructor(
        cargador: CargadorViaje,
        relieve: RelieveViaje,
        corredor: CorredorSatelite,
        render: RenderVideo,
        mezclador: MezcladorMusica,
        almacen: AlmacenVideosRepeticion,
        @DispatcherDefault dispositivo: CoroutineDispatcher,
        golpes: ProveedorGolpes,
    ) : this(cargador, relieve, corredor, render, mezclador, almacen, dispositivo, golpes, System::currentTimeMillis)

    private val cancelada = AtomicBoolean(false)

    override suspend fun preparar(
        idRecorrido: Long,
        opciones: OpcionesRepeticion,
    ): Preparacion =
        withContext(dispositivo) {
            val puntos = cargador.puntos(idRecorrido)
            val geo = puntos?.map { PuntoGeo(it.lat, it.lon) }.orEmpty()
            val completa = RutaAproximada.longitudM(geo)
            val ruta = RutaAproximada.recortada(geo, opciones)
            val largo = RutaAproximada.longitudM(ruta)
            val muestreada = RutaAproximada.muestreada(ruta)
            val duracionS = opciones.duracion.segundos ?: GeneradorGuion.duracionAutomaticaS(largo)
            val destacados = destacadosEstimados(muestreada, duracionS, opciones)
            val plan = if (ruta.size >= 2) corredor.planificar(muestreada, destacados) else VACIO
            val bytesRelieve = if (ruta.size >= 2) relieve.bytesFaltantes(muestreada) else 0L
            Preparacion(
                megabytesFaltantes = ceil((plan.bytesEstimados + bytesRelieve) / BYTES_POR_MB).toInt(),
                red = corredor.red(),
                calidadSinRed = corredor.calidadSinDescargar(plan),
                duracionVideoS =
                    puntos?.let { opciones.duracion.segundos ?: GeneradorGuion.duracionAutomaticaS(largo) },
                longitudViajeM = puntos?.let { completa },
            )
        }

    /**
     * Dónde caerán, más o menos, los momentos destacados (hasta uno cada 8 s de vídeo por la intensidad): repartidos a
     * partes iguales por la ruta. Sirve para contar los MB del z19 antes de tener el guion; la descarga real usa los
     * puntos exactos de los destacados.
     */
    private fun destacadosEstimados(
        ruta: List<PuntoGeo>,
        duracionS: Int,
        opciones: OpcionesRepeticion,
    ): List<PuntoGeo> {
        val cuantos = (duracionS / SEGUNDOS_POR_DESTACADO * opciones.intensidadDestacados).toInt()
        if (ruta.size < 2 || cuantos < 1) return emptyList()
        return List(cuantos) { ruta[((it + 0.5) / cuantos * ruta.size).toInt().coerceIn(0, ruta.lastIndex)] }
    }

    override fun generar(
        idRecorrido: Long,
        opciones: OpcionesRepeticion,
        permitirDatosMoviles: Boolean,
    ): Flow<ProgresoRepeticion> =
        channelFlow {
            cancelada.set(false)
            val job = coroutineContext.job
            val cancelado = { cancelada.get() || !job.isActive }
            val temporales = ArrayList<File>()
            try {
                send(ProgresoRepeticion.Preparando)
                val fin = producir(idRecorrido, opciones, permitirDatosMoviles, temporales, cancelado)
                if (!cancelada.get()) send(fin)
            } catch (e: CancellationException) {
                if (job.isActive) {
                    // Cancelado con cancelar(): se acaba el flujo sin más, sin Fallo.
                    cancelada.set(true)
                } else {
                    throw e
                }
            } catch (e: Exception) {
                send(ProgresoRepeticion.Fallo(motivoDe(e)))
            } finally {
                withContext(NonCancellable) { temporales.forEach { it.delete() } }
            }
        }

    override fun cancelar() {
        cancelada.set(true)
    }

    @SuppressLint("UsableSpace") // la carpeta es la de vídeos de la app: basta el espacio libre del volumen
    @Suppress("LongMethod", "ReturnCount", "ThrowsCount")
    private suspend fun ProducerScope<ProgresoRepeticion>.producir(
        idRecorrido: Long,
        opciones: OpcionesRepeticion,
        permitirDatosMoviles: Boolean,
        temporales: MutableList<File>,
        cancelado: () -> Boolean,
    ): ProgresoRepeticion {
        val viaje = cargador.cargar(idRecorrido) ?: return fallo(MotivoFalloRepeticion.VIAJE_NO_ENCONTRADO)
        val carpeta = File(almacen.directorioDe(idRecorrido))
        val formatos = opciones.formato.formatos()
        if (carpeta.usableSpace < ESPACIO_MIN_POR_VIDEO_BYTES * formatos.size) {
            return fallo(MotivoFalloRepeticion.SIN_ESPACIO)
        }
        val rutaRelieve = rutaRelieve(viaje, opciones)
        descargarRelieve(rutaRelieve, permitirDatosMoviles)
        if (cancelado()) throw CancellationException("Cancelado")
        var archivoRelieve: File? = null
        val guiones =
            guiones(viaje, opciones, rutaRelieve) { archivoRelieve = it }
                ?: return fallo(MotivoFalloRepeticion.DESCARGA)
        if (guiones.isEmpty()) return fallo(MotivoFalloRepeticion.VIAJE_NO_ENCONTRADO)
        if (cancelado()) throw CancellationException("Cancelado")

        descargarCorredor(guiones.first(), permitirDatosMoviles)
        if (cancelado()) throw CancellationException("Cancelado")

        val rutas = ArrayList<String>()
        for ((i, guion) in guiones.withIndex()) {
            val nombre = if (guion.formato == FormatoRender.HORIZONTAL_16_9) "horizontal" else "vertical"
            val base = "repeticion_${nombre}_${reloj()}"
            val final = File(carpeta, "$base.mp4")
            val video = File(carpeta, "$base.video.tmp")
            val mezcla = File(carpeta, "$base.mezcla.tmp")
            temporales += listOf(video, mezcla)
            val indice = i + 1
            val total = guiones.size
            val avisar = avisadorDeProgreso(guion.formato, indice, total)
            withContext(dispositivo) {
                renderizarConReintento(guion, DatosRender(opciones, viaje, archivoRelieve), video, avisar, cancelado)
            }
            val pista = PistaMusica.deId(opciones.musicaId)
            val voces = if (opciones.vozCopiloto) PlanVoz.frases(guion, viaje.viaje.notas) else emptyList()
            val conAudio = pista != null || voces.isNotEmpty()
            val listo = if (conAudio) musica(pista, voces, guion, video, mezcla, cancelado) else video
            avisar(PORCENTAJE_FIN)
            if (!listo.renameTo(final)) return fallo(MotivoFalloRepeticion.DESCONOCIDO)
            rutas += final.absolutePath
        }
        return ProgresoRepeticion.Terminado(rutas)
    }

    private fun fallo(motivo: MotivoFalloRepeticion) = ProgresoRepeticion.Fallo(motivo)

    /** La ruta del viaje (recortada y muestreada, como la de `preparar`) con la que se pide el relieve. */
    private fun rutaRelieve(
        viaje: ViajeParaVideo,
        opciones: OpcionesRepeticion,
    ): List<PuntoGeo> {
        val geo = viaje.viaje.puntos.map { PuntoGeo(it.lat, it.lon) }
        return RutaAproximada.muestreada(RutaAproximada.recortada(geo, opciones))
    }

    /** Baja el corredor de relieve si la ruta no está en lo instalado; si no se puede, `guiones` dará `null`. */
    private suspend fun ProducerScope<ProgresoRepeticion>.descargarRelieve(
        ruta: List<PuntoGeo>,
        permitirDatosMoviles: Boolean,
    ) {
        if (ruta.size < 2) return
        val bytes = relieve.bytesFaltantes(ruta)
        if (bytes <= 0L) return
        val mb = ceil(bytes / BYTES_POR_MB).toInt()
        send(ProgresoRepeticion.Descargando(0, mb))
        var ultimo = -1
        relieve.descargar(ruta, permitirDatosMoviles) { hechas, totales ->
            val pct = if (totales > 0) hechas * PORCENTAJE_FIN / totales else PORCENTAJE_FIN
            if (pct != ultimo) {
                ultimo = pct
                val restantes = ceil(bytes * (1.0 - pct / PORCENTAJE_FIN.toDouble()) / BYTES_POR_MB).toInt()
                trySend(ProgresoRepeticion.Descargando(pct, restantes))
            }
        }
    }

    private suspend fun guiones(
        viaje: ViajeParaVideo,
        opciones: OpcionesRepeticion,
        ruta: List<PuntoGeo>,
        alAbrirRelieve: (File?) -> Unit,
    ): List<GuionRepeticion>? {
        val abierto = relieve.abrir(ruta) ?: return null
        alAbrirRelieve(abierto.archivo)
        val golpes = golpesDeLaMusica(viaje, opciones)
        return abierto.use { dem ->
            withContext(dispositivo) { GeneradorGuion.generar(viaje.viaje, opciones, dem.altura, golpes) }
        }
    }

    /** Los golpes de la música elegida en el tiempo del vídeo (con el bucle); vacío sin música o sin datos. */
    private fun golpesDeLaMusica(
        viaje: ViajeParaVideo,
        opciones: OpcionesRepeticion,
    ): List<Double> {
        val pista = PistaMusica.deId(opciones.musicaId) ?: return emptyList()
        val ruta = RutaAproximada.recortada(viaje.viaje.puntos.map { PuntoGeo(it.lat, it.lon) }, opciones)
        val duracion = opciones.duracion.segundos ?: GeneradorGuion.duracionAutomaticaS(RutaAproximada.longitudM(ruta))
        return golpes.de(pista)?.enVideo(duracion.toDouble()).orEmpty()
    }

    private suspend fun ProducerScope<ProgresoRepeticion>.descargarCorredor(
        guion: GuionRepeticion,
        permitirDatosMoviles: Boolean,
    ) {
        val ruta =
            guion.ruta
                .filterIndexed { i, _ -> i % MUESTREO_CORREDOR == 0 }
                .map { guion.proyeccion.aPunto(it.x, it.y) }
        val destacados = guion.puntosDestacados().map { guion.proyeccion.aPunto(it.x, it.y) }
        val plan = withContext(dispositivo) { corredor.planificar(ruta, destacados) }
        if (plan.vacio) return
        val mb = ceil(plan.bytesEstimados / BYTES_POR_MB).toInt()
        send(ProgresoRepeticion.Descargando(0, mb))
        var ultimo = -1
        corredor.descargar(plan, permitirDatosMoviles) { hechas, totales ->
            val pct = if (totales > 0) hechas * PORCENTAJE_FIN / totales else PORCENTAJE_FIN
            if (pct != ultimo) {
                ultimo = pct
                val faltan = plan.bytesEstimados * (1.0 - pct / PORCENTAJE_FIN.toDouble())
                val restantes = ceil(faltan / BYTES_POR_MB).toInt()
                trySend(ProgresoRepeticion.Descargando(pct, restantes))
            }
        }
    }

    /** Emite `Renderizando` solo cuando cambia el porcentaje (a lo sumo 101 mensajes por vídeo). */
    private fun ProducerScope<ProgresoRepeticion>.avisadorDeProgreso(
        formato: FormatoRender,
        indice: Int,
        total: Int,
    ): (Int) -> Unit {
        var ultimo = -1
        return { pct ->
            if (pct != ultimo) {
                ultimo = pct
                trySend(ProgresoRepeticion.Renderizando(pct, formato, indice, total))
            }
        }
    }

    /** Renderiza a resolución completa y, si el codificador falla, una vez más a 720p. */
    @Suppress("ThrowsCount")
    private fun renderizarConReintento(
        guion: GuionRepeticion,
        datos: DatosRender,
        salida: File,
        avisar: (Int) -> Unit,
        cancelado: () -> Boolean,
    ) {
        val pintado = { pct: Int -> avisar(pct * PORCENTAJE_RENDER / PORCENTAJE_FIN) }
        try {
            render.renderizar(guion, datos, salida, ESCALA_COMPLETA, pintado, cancelado)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (cancelado()) throw CancellationException("Cancelado")
            salida.delete()
            if (motivoDe(e) == MotivoFalloRepeticion.SIN_ESPACIO) throw e
            render.renderizar(guion, datos, salida, ESCALA_REINTENTO, pintado, cancelado)
        }
    }

    /**
     * Pone la música y la voz del copiloto; si no se puede, lo intenta solo con la música y, si tampoco, el vídeo
     * sale sin audio (devuelve el archivo que hay que renombrar).
     */
    private suspend fun musica(
        pista: PistaMusica?,
        voces: List<FraseVoz>,
        guion: GuionRepeticion,
        video: File,
        mezcla: File,
        cancelado: () -> Boolean,
    ): File {
        val intentos = if (voces.isNotEmpty() && pista != null) listOf(voces, emptyList()) else listOf(voces)
        for (frases in intentos) {
            try {
                withContext(dispositivo) {
                    mezclador.mezclar(video, pista, frases, guion.duracionS.toDouble(), mezcla, cancelado)
                }
                return mezcla
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                mezcla.delete()
            }
        }
        return video
    }

    private fun motivoDe(e: Throwable): MotivoFalloRepeticion =
        when {
            e is IOException && e.message?.contains("ENOSPC", ignoreCase = true) == true -> {
                MotivoFalloRepeticion.SIN_ESPACIO
            }

            e is IllegalStateException || e is IllegalArgumentException -> {
                MotivoFalloRepeticion.CODIFICADOR
            }

            e.javaClass.name.startsWith("android.media.") -> {
                MotivoFalloRepeticion.CODIFICADOR
            }

            else -> {
                MotivoFalloRepeticion.DESCONOCIDO
            }
        }

    private companion object {
        val VACIO = PlanCorredor(emptyList(), 0L, emptyMap())
        const val BYTES_POR_MB = 1_000_000.0
        const val ESPACIO_MIN_POR_VIDEO_BYTES = 120_000_000L
        const val MUESTREO_CORREDOR = 4
        const val PORCENTAJE_FIN = 100
        const val PORCENTAJE_RENDER = 95
        const val ESCALA_COMPLETA = 1f
        const val SEGUNDOS_POR_DESTACADO = 8.0
        const val ESCALA_REINTENTO = 2f / 3f
    }
}
