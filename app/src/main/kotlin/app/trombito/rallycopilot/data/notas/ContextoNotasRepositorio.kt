package app.trombito.rallycopilot.data.notas

import android.util.Log
import app.trombito.rallycopilot.data.datosmapa.EsperaDatosSembrados
import app.trombito.rallycopilot.data.region.RegionActiva
import app.trombito.rallycopilot.data.vias.CargadorVias
import app.trombito.rallycopilot.data.vias.DatosVias
import app.trombito.rallycopilot.data.vias.FuenteVias
import app.trombito.rallycopilot.data.vias.ViasDeRegion
import app.trombito.rallycopilot.di.DispatcherIo
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.notas.ContextoVias
import app.trombito.rallycopilot.motor.vias.DatosNotasVias
import app.trombito.rallycopilot.motor.vias.GrafoVias
import app.trombito.rallycopilot.motor.vias.IndiceVias
import app.trombito.rallycopilot.motor.vias.LectorViasNotas
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.zip.GZIPInputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Datos de las vías para generar notas: [indice] y [grafo] siempre; [contextoVias] solo si `vias-notas` está instalado
 * (sin él la hoja sale solo con curvas). Con varias regiones instaladas el contexto cubre solo una zona: [centro] es el
 * punto de una carga «cerca de» (null en las demás) y [radioM] su radio.
 */
class ContextoNotas(
    val indice: IndiceVias,
    val grafo: GrafoVias,
    val contextoVias: ContextoVias?,
    val centro: PuntoGeo? = null,
    val radioM: Double = 0.0,
)

/** Da el [ContextoNotas] de los datos instalados, o null si no hay vías. */
interface FuenteContextoNotas {
    /** Todas las vías de las regiones instaladas (la carga de siempre). */
    suspend fun contexto(): ContextoNotas?

    /** True si hay más de una región instalada: entonces conviene [contextoParaRuta] y [contextoCerca]. */
    fun variasRegiones(): Boolean = false

    /** El contexto de las vías a menos de [MARGEN_RUTA_M] de la traza [puntos]. Con una sola región, [contexto]. */
    suspend fun contextoParaRuta(puntos: List<PuntoGeo>): ContextoNotas? = contexto()

    /** El contexto de las vías alrededor de [punto] (conducción libre). Con una sola región, [contexto]. */
    suspend fun contextoCerca(punto: PuntoGeo): ContextoNotas? = contexto()

    companion object {
        /** Margen alrededor de una ruta con el que se piden las vías cuando hay varias regiones. */
        const val MARGEN_RUTA_M = 200.0
    }
}

/**
 * Contexto de notas sobre las vías que da [fuente] (una única lectura compartida con el seguimiento de la vía actual)
 * y, si existe, `vias-notas-<región>.tsv.gz` (`vias-notas-mallorca.tsv.gz` en las releases anteriores), cargado
 * perezosamente en [dispatcher]. Si cambian las vías o los archivos de notas (fecha o tamaño; p. ej. al actualizar los
 * datos) se rehace en la siguiente petición. Un archivo de notas ilegible se trata como ausente y no se reintenta
 * hasta que cambie. Antes de abrir el archivo espera a que termine la siembra de los datos del APK.
 *
 * Con varias regiones, [contextoParaRuta] y [contextoCerca] cargan solo las vías de la zona y los `vias-notas` de las
 * regiones cuyo recuadro la toca; [contexto] las junta todas.
 */
@Singleton
class ContextoNotasRepositorio internal constructor(
    private val fuente: FuenteVias,
    private val ubicaciones: () -> List<ViasDeRegion>,
    private val dispatcher: CoroutineDispatcher,
    private val siembra: EsperaDatosSembrados = EsperaDatosSembrados.Ninguna,
) : FuenteContextoNotas {
    internal constructor(
        fuente: FuenteVias,
        archivoNotas: File,
        dispatcher: CoroutineDispatcher,
        siembra: EsperaDatosSembrados = EsperaDatosSembrados.Ninguna,
    ) : this(fuente, { listOf(ViasDeRegion(archivoNotas, null)) }, dispatcher, siembra)

    @Inject
    constructor(
        fuente: FuenteVias,
        region: RegionActiva,
        @DispatcherIo dispatcher: CoroutineDispatcher,
        siembra: EsperaDatosSembrados,
    ) : this(fuente, { notasInstaladas(region) }, dispatcher, siembra)

    /** Qué zona se pide: todo, una ruta o los alrededores de un punto. */
    private sealed interface Zona {
        data object Todo : Zona

        class Ruta(
            val puntos: List<PuntoGeo>,
        ) : Zona

        class Cerca(
            val centro: PuntoGeo,
        ) : Zona
    }

    private class Cargado(
        val vias: DatosVias,
        val notas: List<Triple<String, Long, Long>>,
        val contexto: ContextoNotas,
    )

    private val mutex = Mutex()
    private var cargado: Cargado? = null

    override fun variasRegiones(): Boolean = fuente.variasRegiones()

    override suspend fun contexto(): ContextoNotas? = leerContexto(Zona.Todo)

    override suspend fun contextoParaRuta(puntos: List<PuntoGeo>): ContextoNotas? =
        if (fuente.variasRegiones()) leerContexto(Zona.Ruta(puntos)) else contexto()

    override suspend fun contextoCerca(punto: PuntoGeo): ContextoNotas? =
        if (fuente.variasRegiones()) leerContexto(Zona.Cerca(punto)) else contexto()

    private suspend fun leerContexto(zona: Zona): ContextoNotas? {
        // La siembra puede traer el archivo de notas: se espera antes de mirarlo (suspende, no bloquea el hilo).
        siembra.esperar()
        return mutex.withLock {
            val vias =
                when (zona) {
                    Zona.Todo -> fuente.datos()
                    is Zona.Ruta -> fuente.datosRuta(zona.puntos, FuenteContextoNotas.MARGEN_RUTA_M)
                    is Zona.Cerca -> fuente.datosCerca(zona.centro, CargadorVias.RADIO_SEGUIR_M)
                }
            if (vias == null) {
                cargado = null
                return@withLock null
            }
            withContext(dispatcher) { contextoDe(vias, zona) }
        }
    }

    /** Con el cerrojo y en el hilo de [dispatcher]: el contexto de [vias], de la caché si nada cambió. */
    private fun contextoDe(
        vias: DatosVias,
        zona: Zona,
    ): ContextoNotas {
        val archivos = archivosDe(zona)
        val notas = archivos.map { Triple(it.path, it.lastModified(), it.length()) }
        val actual = cargado
        val base =
            if (actual != null && actual.vias === vias && actual.notas == notas) {
                actual.contexto
            } else {
                cargar(vias, archivos).also { cargado = Cargado(vias, notas, it) }
            }
        return if (zona is Zona.Cerca) {
            ContextoNotas(base.indice, base.grafo, base.contextoVias, zona.centro, CargadorVias.RADIO_SEGUIR_M)
        } else {
            base
        }
    }

    /** Los `vias-notas` que existen de las regiones que toca la [zona] (todos los instalados si es [Zona.Todo]). */
    private fun archivosDe(zona: Zona): List<File> {
        val existentes = ubicaciones().filter { it.archivo.isFile }
        val elegidas =
            when (zona) {
                Zona.Todo -> existentes
                is Zona.Ruta -> existentes.filter { it.toca(zona.puntos, FuenteContextoNotas.MARGEN_RUTA_M) }
                is Zona.Cerca -> existentes.filter { it.toca(listOf(zona.centro), CargadorVias.RADIO_SEGUIR_M) }
            }
        return elegidas.map { it.archivo }
    }

    private fun cargar(
        vias: DatosVias,
        archivos: List<File>,
    ): ContextoNotas {
        val grafo = vias.grafo
        val leidas = archivos.mapNotNull { archivo -> leer(archivo) { LectorViasNotas.leer(it) } }
        val datosNotas = juntar(leidas)
        Log.i(ETIQUETA, "Contexto de notas: ${vias.vias.size} vías, datos de notas: ${datosNotas != null}")
        return ContextoNotas(vias.indice, grafo, datosNotas?.let { ContextoVias(vias.indice, grafo, it) })
    }

    /** Los datos de notas de varias regiones como uno solo (los ids de vía no se repiten entre regiones). */
    private fun juntar(lista: List<DatosNotasVias>): DatosNotasVias? =
        when (lista.size) {
            0 -> {
                null
            }

            1 -> {
                lista.first()
            }

            else -> {
                DatosNotasVias(
                    etiquetas = lista.fold(HashMap()) { m, d -> m.apply { putAll(d.etiquetas) } },
                    nodos = lista.flatMap { it.nodos },
                    perfiles = lista.fold(HashMap()) { m, d -> m.apply { putAll(d.perfiles) } },
                    descartadas = lista.sumOf { it.descartadas },
                )
            }
        }

    private fun <T> leer(
        archivo: File,
        lector: (Sequence<String>) -> T,
    ): T? =
        try {
            GZIPInputStream(archivo.inputStream().buffered()).bufferedReader(Charsets.UTF_8).use {
                lector(it.lineSequence())
            }
        } catch (e: IOException) {
            Log.w(ETIQUETA, "Archivo ilegible (${archivo.name}): ${e.javaClass.simpleName}")
            null
        } catch (e: IllegalArgumentException) {
            Log.w(ETIQUETA, "Archivo no válido (${archivo.name}): ${e.message}")
            null
        }

    private companion object {
        const val ETIQUETA = "ContextoNotas"

        /**
         * Los `vias-notas` de las regiones instaladas: con una sola (o ninguna) el de siempre, sin recuadro; con
         * varias, uno por región con su recuadro para abrir solo los que tocan la zona.
         */
        fun notasInstaladas(region: RegionActiva): List<ViasDeRegion> {
            val instaladas = region.instaladas()
            return if (instaladas.size <= 1) {
                listOf(ViasDeRegion(region.archivo("vias-notas", "tsv.gz"), null))
            } else {
                instaladas.map { ViasDeRegion(region.archivo(it, "vias-notas", "tsv.gz"), it.cajaGeo()) }
            }
        }
    }
}
