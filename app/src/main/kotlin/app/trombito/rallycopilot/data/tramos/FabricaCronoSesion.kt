package app.trombito.rallycopilot.data.tramos

import android.util.Log
import app.trombito.rallycopilot.data.rejilla.CeldasEnVivo
import app.trombito.rallycopilot.data.rejilla.GuardadorCeldas
import app.trombito.rallycopilot.domain.comunidad.RepositorioComunidad
import app.trombito.rallycopilot.domain.escucha.RepositorioEdiciones
import app.trombito.rallycopilot.domain.tramos.RepositorioTramos
import javax.inject.Inject
import javax.inject.Singleton

/** Crea la [SesionCrono] de cada conducción; el cronómetro se publica en [CronoEnVivoImpl]. */
@Singleton
@Suppress("LongParameterList") // colaboradores del cronómetro de sesión, inyectables
class FabricaCronoSesion
    @Inject
    constructor(
        private val repositorio: RepositorioTramos,
        private val salida: CronoEnVivoImpl,
        private val nombrador: NombradorTramos,
        private val ediciones: RepositorioEdiciones,
        private val tramosVia: GuardadorTramosVia,
        private val celdas: GuardadorCeldas,
        private val comunidad: RepositorioComunidad,
        private val celdasEnVivo: CeldasEnVivo,
    ) {
        fun crear(): SesionCrono =
            salida.enlazar { publicar ->
                SesionCrono(
                    repositorio,
                    publicar,
                    System::currentTimeMillis,
                    nombrar = nombrador::nombrar,
                    anclarEdiciones = ediciones::anclarPendientes,
                    alFallar = { Log.w("SesionCrono", "Fallo en el cronometraje: ${it.javaClass.simpleName}") },
                    trocear = { id, puntos ->
                        // Las celdas de la rejilla (H37) se cronometran por debajo y no dependen de las vías.
                        celdas.guardar(id, puntos)
                        // Los récords nuevos de las celdas se firman y se guardan en cada grupo (H38; no falla).
                        comunidad.publicarRecords()
                        tramosVia.trocearYMarcar(id, puntos)
                    },
                    celdas =
                        celdasEnVivo.nuevaSesion {
                            Log.w("SesionCrono", "Fallo al seguir las celdas: ${it.javaClass.simpleName}")
                        },
                )
            }
    }
