package app.trombito.rallycopilot.ui.comunidad

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject

/**
 * PROVISIONAL: mientras la capa de datos no implemente [CeldasCubiertas] (qué celdas de la rejilla cubre un tramo o un
 * viaje), la ficha del tramo avisa de «rejilla sin descargar» y el resumen del viaje no enseña el puesto del grupo.
 * Cuando exista la implementación real, se borra este archivo y se enlaza la real con `@Binds` en `di/`.
 */
class CeldasCubiertasProvisional
    @Inject
    constructor() : CeldasCubiertas {
        override suspend fun deTramo(tramoId: String): List<String>? = null

        override suspend fun deViaje(recorridoId: Long): List<String>? = null
    }

@Module
@InstallIn(SingletonComponent::class)
abstract class CeldasCubiertasProvisionalModule {
    @Binds
    abstract fun celdasCubiertas(implementacion: CeldasCubiertasProvisional): CeldasCubiertas
}
