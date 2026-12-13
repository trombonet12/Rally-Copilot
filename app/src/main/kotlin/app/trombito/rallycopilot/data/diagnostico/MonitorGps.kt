package app.trombito.rallycopilot.data.diagnostico

import app.trombito.rallycopilot.domain.diagnostico.RegistroDiagnostico
import app.trombito.rallycopilot.motor.velocidad.DetectorSenalGps
import app.trombito.rallycopilot.motor.velocidad.Fijacion
import app.trombito.rallycopilot.motor.velocidad.PrecisionGps
import java.util.Locale

/**
 * Resume en el registro lo que hace el GPS durante una conducción: cambios «sin señal» / «recuperado» (con el mismo
 * [DetectorSenalGps] que la banda del mapa) y, cada [resumenCadaMs], las fijaciones por minuto y la precisión media.
 * Todo con el reloj monótono de las fijaciones; no escribe nunca coordenadas. Una instancia por conducción; se toca
 * desde una sola corrutina.
 */
class MonitorGps(
    private val registro: RegistroDiagnostico,
    private val resumenCadaMs: Long = RESUMEN_MS,
    private val alMapa: EdadPosicion = EdadPosicion(),
    private val memoria: () -> String = ::memoriaYRecolecciones,
) {
    private val alegada = EdadPosicion()
    private val detector = DetectorSenalGps()
    private var sinSenal = false
    private var inicioVentanaMs: Long? = null
    private var fijaciones = 0
    private var utiles = 0
    private var sumaPrecisionM = 0.0
    private var conPrecision = 0

    fun fijacion(
        fijacion: Fijacion,
        ahoraMs: Long,
    ) {
        if (inicioVentanaMs == null) inicioVentanaMs = ahoraMs
        alegada.anotar(ahoraMs - fijacion.tiempoMs)
        detector.fijacion(fijacion, ahoraMs)
        fijaciones++
        if (PrecisionGps.esUtil(fijacion.precisionM)) utiles++
        fijacion.precisionM?.let {
            sumaPrecisionM += it
            conPrecision++
        }
        tick(ahoraMs)
    }

    /** Llamar ~1 vez por segundo aunque no lleguen fijaciones (la pérdida de señal se nota por el silencio). */
    fun tick(ahoraMs: Long) {
        val inicio = inicioVentanaMs ?: ahoraMs.also { inicioVentanaMs = it }
        val nueva = detector.sinSenal(ahoraMs)
        if (nueva != sinSenal) {
            sinSenal = nueva
            if (nueva) {
                val hace = detector.ultimaUtilMs?.let { (ahoraMs - it) / MS_POR_S }
                registro.aviso(ETIQUETA, "gps sin senal ultima_fijacion_util_hace_s=${hace ?: -1}")
            } else {
                registro.info(ETIQUETA, "gps recuperado")
            }
        }
        val transcurrido = ahoraMs - inicio
        if (transcurrido >= resumenCadaMs) {
            resumir(transcurrido)
            inicioVentanaMs = ahoraMs
        }
    }

    private fun resumir(transcurridoMs: Long) {
        val porMinuto = fijaciones * MS_POR_MIN.toDouble() / transcurridoMs
        val media = if (conPrecision > 0) sumaPrecisionM / conPrecision else null
        registro.info(
            ETIQUETA,
            "gps resumen fijaciones_min=${formato(porMinuto)} utiles=$utiles total=$fijaciones " +
                "precision_media_m=${media?.let(::formato) ?: "n/d"} sin_senal=$sinSenal " +
                "edad_llegada_ms=${alegada.volcar()} edad_mapa_ms=${alMapa.volcar()} ${memoria()}",
        )
        fijaciones = 0
        utiles = 0
        sumaPrecisionM = 0.0
        conPrecision = 0
    }

    private fun formato(valor: Double): String = String.format(Locale.ROOT, "%.1f", valor)

    private companion object {
        const val ETIQUETA = "Gps"
        const val RESUMEN_MS = 60_000L
        const val MS_POR_S = 1_000L
        const val MS_POR_MIN = 60_000L
    }
}

/**
 * Heap usada y tope en MB y recolecciones del GC de ART desde el arranque (`art.gc.gc-count`; «n/d» si el sistema no
 * lo da): con el heap cerca del tope y el GC subiendo deprisa el hilo principal va a tirones. Los `@Suppress` son
 * porque Debug.getRuntimeStat no existe fuera de Android: solo falta el dato.
 */
@Suppress("TooGenericExceptionCaught", "SwallowedException")
internal fun memoriaYRecolecciones(): String {
    val ejecucion = Runtime.getRuntime()
    val usadaMb = (ejecucion.totalMemory() - ejecucion.freeMemory()) / BYTES_MB
    val maxMb = ejecucion.maxMemory() / BYTES_MB
    val gc =
        try {
            android.os.Debug.getRuntimeStat("art.gc.gc-count") ?: "n/d"
        } catch (e: RuntimeException) {
            "n/d"
        }
    return "heap_mb=$usadaMb heap_max_mb=$maxMb gc=$gc"
}

private const val BYTES_MB = 1_048_576L
