package app.trombito.rallycopilot.data.alertas

import android.util.Log
import app.trombito.rallycopilot.data.datosmapa.ClienteHttp
import app.trombito.rallycopilot.data.datosmapa.RespuestaHttpException
import app.trombito.rallycopilot.data.datosmapa.TopeExcedidoException
import app.trombito.rallycopilot.domain.alertas.ErrorIncidencias
import app.trombito.rallycopilot.domain.alertas.IncidenciasVigentes
import app.trombito.rallycopilot.domain.alertas.RepositorioIncidencias
import app.trombito.rallycopilot.motor.alertas.CajaGeo
import app.trombito.rallycopilot.motor.alertas.LectorDatex
import app.trombito.rallycopilot.motor.alertas.ResultadoDatex
import app.trombito.rallycopilot.motor.vias.LocalizadorPk
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.Instant
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * Incidencias de una fuente ([fuente]: DGT, SCT o Trafikoa; las tres salen del NAP): descarga [url] con [http] (solo
 * https a `nap.dgt.es`, gzip, tope de [TOPE_BYTES]), la lee en streaming en [dispatcher] y guarda la última copia buena
 * en [directorio] (`incidencias-<clave>.xml.gz` más el instante en `incidencias-<clave>.instante`). Si la descarga o la
 * lectura fallan, la copia anterior sigue siendo la vigente y el error queda en [IncidenciasVigentes.errorUltimo]; sin
 * red se usa la copia con su antigüedad. Las caducadas se descartan al cargar. Son las únicas llamadas de red de las
 * alertas y nunca registran coordenadas. Cada incidencia sale con su [Incidencia.fuente] y, salvo las de la DGT, con
 * el id prefijado ([FuenteIncidencias.prefijoId]) para que los ids de fuentes distintas no choquen.
 *
 * [reloj] da ms epoch. Tras un intento terminado no se vuelve a pedir hasta pasados
 * [INTERVALO_MS] (o [INTERVALO_TRAS_ERROR_MS] si falló); un intento cancelado no cuenta.
 */
@Suppress("LongParameterList", "TooManyFunctions") // piezas inyectadas para las pruebas; un paso por función
class RepositorioIncidenciasFuente internal constructor(
    private val http: ClienteHttp,
    private val url: String,
    private val directorio: File,
    private val reloj: () -> Long,
    private val dispatcher: CoroutineDispatcher,
    private val topeBytes: Long = TOPE_BYTES,
    /** Cajas en las que se aceptan incidencias: las de las regiones que sirve la fuente (Mallorca por defecto). */
    private val zonas: () -> List<CajaGeo> = { listOf(LectorDatex.MALLORCA) },
    private val fuente: FuenteIncidencias = FuenteIncidencias.DGT,
    /**
     * Situa por carretera y PK los registros sin coordenadas (SCT y Trafikoa). Null o sin datos: esos registros se
     * descartan y se anotan como sin ubicar.
     */
    private val localizador: suspend () -> LocalizadorPk? = { null },
) : RepositorioIncidencias {
    private val estado = MutableStateFlow(IncidenciasVigentes())
    override val incidencias: StateFlow<IncidenciasVigentes> = estado.asStateFlow()

    private val ocupado = Mutex()
    private var copiaCargada = false
    private var ultimoIntentoMs: Long? = null
    private var ultimoFallo = false

    private val nombreCopia = "incidencias-${fuente.clave}.xml.gz"
    private val copia get() = File(directorio, nombreCopia)
    private val instante get() = File(directorio, "incidencias-${fuente.clave}.instante")
    private val temporal get() = File(directorio, "$nombreCopia.tmp")

    override suspend fun refrescar() {
        if (!ocupado.tryLock()) return
        try {
            withContext(dispatcher) {
                if (!copiaCargada) cargarCopia()
                if (tocaDescargar()) descargar()
            }
        } finally {
            ocupado.unlock()
        }
    }

    private fun tocaDescargar(): Boolean {
        val ultimo = ultimoIntentoMs ?: return true
        val pasado = reloj() - ultimo
        val minimo = if (ultimoFallo) INTERVALO_TRAS_ERROR_MS else INTERVALO_MS
        // Un reloj que retrocede no debe bloquear el refresco.
        return pasado < 0 || pasado >= minimo
    }

    /** Lee la copia de disco (si hay) como estado inicial; una copia ilegible se ignora y se borra. */
    private suspend fun cargarCopia() {
        copiaCargada = true
        val vigentes = leerCopia() ?: return
        estado.value = vigentes
    }

    private suspend fun leerCopia(): IncidenciasVigentes? {
        val obtenidas = leerInstante()
        val situador = if (copia.isFile) situador() else null
        val resultado =
            if (!copia.isFile) {
                null
            } else {
                try {
                    abrirCopia(copia).use { LectorDatex.leer(LectorXmlAndroid(it), zonas(), situador) }
                } catch (e: IOException) {
                    Log.w(ETIQUETA, "Copia de incidencias ilegible: ${e.javaClass.simpleName}")
                    null
                } catch (e: OutOfMemoryError) {
                    Log.w(ETIQUETA, "Copia de incidencias: sin memoria al leerla", e)
                    null
                }
            }
        val vigentes =
            if (resultado is ResultadoDatex.Ok && obtenidas != null) {
                registrarSinUbicar(resultado)
                IncidenciasVigentes(sinCaducadas(resultado), obtenidas, null)
            } else {
                null
            }
        if (vigentes == null) {
            copia.delete()
            instante.delete()
        }
        return vigentes
    }

    private fun abrirCopia(archivo: File) = GZIPInputStream(archivo.inputStream().buffered())

    private fun leerInstante(): Instant? =
        try {
            instante
                .takeIf { it.isFile }
                ?.readText()
                ?.trim()
                ?.toLongOrNull()
                ?.let(Instant::ofEpochMilli)
        } catch (e: IOException) {
            Log.w(ETIQUETA, "Instante de las incidencias ilegible: ${e.javaClass.simpleName}")
            null
        }

    private fun sinCaducadas(resultado: ResultadoDatex.Ok) =
        Instant.ofEpochMilli(reloj()).let { ahora ->
            resultado.incidencias
                .filterNot { it.caducadaEn(ahora) }
                .map { it.copy(id = fuente.prefijoId + it.id, fuente = fuente.nombre) }
        }

    private suspend fun descargar() {
        val error =
            try {
                if (descargarYGuardar()) null else ErrorIncidencias.DATOS
            } catch (e: TopeExcedidoException) {
                Log.w(ETIQUETA, "Incidencias ${fuente.nombre}: ${e.javaClass.simpleName}")
                ErrorIncidencias.DEMASIADO_GRANDE
            } catch (e: RespuestaHttpException) {
                Log.w(ETIQUETA, "Incidencias ${fuente.nombre}: HTTP ${e.codigo}")
                ErrorIncidencias.SERVIDOR
            } catch (e: IOException) {
                Log.w(ETIQUETA, "No se pudieron descargar las incidencias ${fuente.nombre}: ${e.javaClass.simpleName}")
                ErrorIncidencias.SIN_RED
            } catch (e: OutOfMemoryError) {
                // Un Error no capturado cierra la app; un feed hostil o enorme es un fallo de descarga más.
                Log.w(ETIQUETA, "Incidencias ${fuente.nombre}: sin memoria al leer el feed", e)
                ErrorIncidencias.DEMASIADO_GRANDE
            } finally {
                temporal.delete()
            }
        // Aquí solo se llega si el intento terminó (con éxito o error): uno cancelado no cuenta.
        ultimoIntentoMs = reloj()
        ultimoFallo = error != null
        if (error != null) estado.value = estado.value.copy(errorUltimo = error)
    }

    /** Descarga a un temporal, lo valida leyéndolo y, si es bueno, lo deja como copia y publica el estado. */
    private suspend fun descargarYGuardar(): Boolean {
        directorio.mkdirs()
        http.flujo(url, topeBytes).use { entrada ->
            GZIPOutputStream(temporal.outputStream().buffered()).use { entrada.copyTo(it) }
        }
        val situador = situador()
        val resultado = abrirCopia(temporal).use { LectorDatex.leer(LectorXmlAndroid(it), zonas(), situador) }
        if (resultado !is ResultadoDatex.Ok) {
            Log.w(ETIQUETA, "Incidencias ${fuente.nombre} no válidas: ${(resultado as ResultadoDatex.Error).motivo}")
            return false
        }
        val obtenidas = Instant.ofEpochMilli(reloj())
        Files.move(temporal.toPath(), copia.toPath(), StandardCopyOption.REPLACE_EXISTING)
        instante.writeText(obtenidas.toEpochMilli().toString())
        estado.value = IncidenciasVigentes(sinCaducadas(resultado), obtenidas, null)
        registrarSinUbicar(resultado)
        Log.i(ETIQUETA, "Incidencias ${fuente.nombre}: ${resultado.incidencias.size} de ${resultado.situacionesLeidas}")
        return true
    }

    /**
     * El localizador por carretera y PK de la fuente. Si cargar los ejes falla (archivo ilegible, sin memoria) se sigue
     * sin él: las incidencias con coordenadas salen igual y las demás quedan como sin ubicar.
     */
    private suspend fun situador(): LocalizadorPk? =
        try {
            localizador()
        } catch (e: IOException) {
            Log.w(ETIQUETA, "Incidencias ${fuente.nombre}: sin ejes de carretera: ${e.javaClass.simpleName}")
            null
        } catch (e: OutOfMemoryError) {
            Log.w(ETIQUETA, "Incidencias ${fuente.nombre}: sin memoria para los ejes de carretera", e)
            null
        }

    /**
     * Anota las situaciones vigentes que no se pudieron situar: una línea con el recuento por motivo y, en depuración,
     * cada una (id, carretera, PK y motivo; nunca coordenadas). La DGT no usa localizador: no se anota nada.
     */
    private fun registrarSinUbicar(resultado: ResultadoDatex.Ok) {
        if (fuente.idRegion == null || resultado.sinUbicar.isEmpty()) return
        val porMotivo = resultado.sinUbicar.groupingBy { it.motivo }.eachCount()
        Log.i(ETIQUETA, "Incidencias ${fuente.nombre}: ${resultado.sinUbicar.size} sin ubicar $porMotivo")
        resultado.sinUbicar.forEach {
            Log.d(
                ETIQUETA,
                "Sin ubicar ${fuente.nombre}: id=${it.id} carretera=${it.carretera} pk=${it.pkKm} ${it.motivo}",
            )
        }
    }

    companion object {
        /** Tope de bytes (descomprimidos) que se admiten del feed; el real ronda los 6 MB. */
        const val TOPE_BYTES = 20L * 1024 * 1024
        const val INTERVALO_MS = 5 * 60_000L
        const val INTERVALO_TRAS_ERROR_MS = 60_000L
        private const val ETIQUETA = "RepositorioIncidencias"
    }
}
