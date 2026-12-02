package app.trombito.rallycopilot.data.rejilla

import app.trombito.rallycopilot.domain.comunidad.CeldaEnCurso
import app.trombito.rallycopilot.domain.comunidad.ProveedorCeldaEnCurso
import app.trombito.rallycopilot.motor.rejilla.SeguidorCeldas
import app.trombito.rallycopilot.motor.velocidad.Fijacion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Lo que la SesionCrono necesita del seguimiento de celdas de su conducción. */
interface SeguimientoCeldas {
    /** Carga la rejilla (sin bloquear las fijaciones); hasta entonces [alFijar] no hace nada. */
    suspend fun preparar()

    /** Una fijación válida de una conducción con salida dada; nunca lanza. */
    fun alFijar(f: Fijacion)

    /** Fin de la conducción: retira la celda en curso. */
    fun cerrar()
}

/**
 * Celda de la rejilla en curso de la conducción actual (H41): la publica el seguimiento de la sesión de cronometraje
 * ([nuevaSesion]) y la leen quienes la necesiten (el puesto provisional del HUD y la sesión en vivo del grupo). Solo
 * la sesión vigente publica: el cierre tardío de la anterior no borra la de la nueva.
 */
@Singleton
class CeldasEnVivo
    @Inject
    constructor(
        private val rejilla: FuenteRejilla,
    ) : ProveedorCeldaEnCurso {
        private val actual = MutableStateFlow<CeldaEnCurso?>(null)

        override val celda: StateFlow<CeldaEnCurso?> = actual.asStateFlow()

        /** Quién publica ahora: solo él puede retirar la celda. */
        private var propietario: Any? = null

        /** El seguimiento de una conducción nueva; publica en [celda] mientras sea la vigente. */
        fun nuevaSesion(alFallar: (Throwable) -> Unit = {}): SeguimientoCeldas {
            val duenio = Any()
            return SeguimientoCeldasEnVivo(rejilla, { publicarDe(duenio, it) }, alFallar)
        }

        @Synchronized
        private fun publicarDe(
            duenio: Any,
            celda: CeldaEnCurso?,
        ) {
            if (celda != null) {
                propietario = duenio
                actual.value = celda
            } else if (propietario === duenio) {
                propietario = null
                actual.value = null
            }
        }
    }

/**
 * El seguimiento de celdas de una conducción: alimenta un [SeguidorCeldas] con la rejilla y publica la celda en curso.
 * Una rejilla sin descargar o ilegible deja el seguimiento inerte; un fallo del motor lo apaga y se registra (sin
 * datos de posición). No es concurrente: se usa desde la corrutina de la sesión.
 */
internal class SeguimientoCeldasEnVivo(
    private val rejilla: FuenteRejilla,
    private val publicar: (CeldaEnCurso?) -> Unit,
    private val alFallar: (Throwable) -> Unit = {},
) : SeguimientoCeldas {
    @Volatile private var seguidor: SeguidorCeldas? = null
    private var publicada: CeldaEnCurso? = null

    override suspend fun preparar() {
        val celdas = rejilla.datos()?.celdas.orEmpty()
        seguidor = if (celdas.isEmpty()) null else SeguidorCeldas(celdas)
    }

    override fun alFijar(f: Fijacion) {
        val activo = seguidor ?: return
        val enCurso =
            try {
                activo.alFijar(f)
            } catch (e: IllegalArgumentException) {
                apagar(e)
            } catch (e: IllegalStateException) {
                apagar(e)
            }
        val nueva =
            enCurso?.let {
                CeldaEnCurso(it.celda.id, it.celda.nombre, it.progresoM, it.celda.longitudM, it.parcialMs)
            }
        if (nueva != publicada) {
            publicada = nueva
            publicar(nueva)
        }
    }

    /** Un fallo del motor apaga el seguimiento de esta conducción (el cronómetro sigue). */
    private fun apagar(causa: Throwable): Nothing? {
        alFallar(causa)
        seguidor = null
        return null
    }

    override fun cerrar() {
        seguidor = null
        if (publicada != null) {
            publicada = null
            publicar(null)
        }
    }
}
