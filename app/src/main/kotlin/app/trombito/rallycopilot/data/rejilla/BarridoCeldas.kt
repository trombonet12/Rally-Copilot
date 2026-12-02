package app.trombito.rallycopilot.data.rejilla

import android.database.sqlite.SQLiteException
import android.util.Log
import app.trombito.rallycopilot.data.db.RecorridosDao
import app.trombito.rallycopilot.data.recorridos.PuntoRecorrido
import app.trombito.rallycopilot.di.DispatcherIo
import app.trombito.rallycopilot.domain.diagnostico.RegistroDiagnostico
import app.trombito.rallycopilot.domain.navegacion.ControlNavegacion
import app.trombito.rallycopilot.domain.navegacion.EstadoNavegacion
import dagger.Lazy
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import javax.inject.Inject
import javax.inject.Singleton

/** Lo que hizo un [BarridoCeldas]: viajes recorridos y pasadas de celda nuevas guardadas. */
data class ResumenBarridoCeldas(
    val viajes: Int,
    val pasadas: Int,
)

/**
 * Hace que los viajes ANTIGUOS también aporten sus pasadas por celda de la rejilla compartida (las celdas solo se
 * calculan al cerrar un viaje nuevo): con la rejilla disponible y una versión de archivo ([DatosRejilla.version]) que
 * aún no se ha barrido, recorre todos los viajes terminados y llama a [GuardadorCeldas.guardar]. Es idempotente (el
 * guardador no duplica una pasada de la misma celda con el mismo inicio), así que una rejilla nueva vuelve a barrer sin
 * repetir lo ya guardado. Va por lotes, es cancelable y se pone en pausa mientras hay una sesión de navegación libre o
 * guiada. La versión barrida se recuerda en [MarcaBarridoCeldas] solo si el barrido terminó entero; si la base falla
 * queda pendiente para el próximo arranque. Sin rejilla no hace nada. Registra «Diagnostico rejilla barrido
 * viajes=N pasadas=M» al acabar, sin datos personales.
 */
@Singleton
@Suppress("LongParameterList") // colaboradores del barrido, inyectables para las pruebas
class BarridoCeldas internal constructor(
    private val rejilla: FuenteRejilla,
    private val guardador: GuardadorCeldas,
    private val recorridos: RecorridosDao,
    private val marca: MarcaBarridoCeldas,
    private val registro: RegistroDiagnostico,
    private val dispatcher: CoroutineDispatcher,
    private val navegando: () -> Boolean,
    private val esperaMs: Long,
    private val tamanoLote: Int,
) {
    @Suppress("LongParameterList") // el constructor de Hilt: fuentes, guardador, DAO, marca y navegación
    @Inject
    constructor(
        rejilla: FuenteRejilla,
        guardador: GuardadorCeldas,
        recorridos: RecorridosDao,
        marca: MarcaBarridoCeldas,
        registro: RegistroDiagnostico,
        @DispatcherIo dispatcher: CoroutineDispatcher,
        control: Lazy<ControlNavegacion>,
    ) : this(
        rejilla,
        guardador,
        recorridos,
        marca,
        registro,
        dispatcher,
        {
            control
                .get()
                .estado.value
                .let { it is EstadoNavegacion.Libre || it is EstadoNavegacion.Guiando }
        },
        ESPERA_MS,
        TAMANO_LOTE,
    )

    private val mutex = Mutex()

    /**
     * Un barrido; devuelve lo hecho, o null si no tocaba (sin rejilla, ya barrida con esta versión) o si la base
     * falló y quedó pendiente.
     */
    suspend fun barrer(): ResumenBarridoCeldas? {
        val datos = rejilla.datos()?.takeIf { it.celdas.isNotEmpty() } ?: return null
        val version = datos.version
        return mutex.withLock {
            if (marca.leer() == version) {
                null
            } else {
                barrerViajes(version)
            }
        }
    }

    private suspend fun barrerViajes(version: String): ResumenBarridoCeldas? =
        try {
            var viajes = 0
            var pasadas = 0
            val ids = withContext(dispatcher) { recorridos.idsTerminadosRecientes(Int.MAX_VALUE) }
            for (lote in ids.chunked(tamanoLote)) {
                // Sin molestar a la conducción: espera a que acabe la sesión de navegación y cede el hilo entre lotes.
                while (navegando()) delay(esperaMs)
                for (id in lote) {
                    pasadas += guardador.guardar(id, puntosDe(id))
                    viajes++
                }
                yield()
            }
            marca.guardar(version)
            registro.info(ETIQUETA, "Diagnostico rejilla barrido viajes=$viajes pasadas=$pasadas")
            ResumenBarridoCeldas(viajes, pasadas)
        } catch (e: SQLiteException) {
            Log.w(ETIQUETA, "Barrido de celdas interrumpido: ${e.javaClass.simpleName}")
            null
        } catch (e: IllegalStateException) {
            Log.w(ETIQUETA, "Barrido de celdas interrumpido: ${e.javaClass.simpleName}")
            null
        }

    private suspend fun puntosDe(id: Long): List<PuntoRecorrido> =
        withContext(dispatcher) {
            recorridos.puntos(id).map { PuntoRecorrido(it.lat, it.lon, it.tiempoMs, it.velocidadMs) }
        }

    private companion object {
        const val ETIQUETA = "BarridoCeldas"
        const val ESPERA_MS = 30_000L
        const val TAMANO_LOTE = 10
    }
}
