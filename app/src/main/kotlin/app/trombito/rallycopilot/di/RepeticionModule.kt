package app.trombito.rallycopilot.di

import app.trombito.rallycopilot.data.ajustes.RepositorioZonasPrivadasPreferencias
import app.trombito.rallycopilot.data.repeticion.AlmacenVideosArchivos
import app.trombito.rallycopilot.data.repeticion.GaleriaVideosMediaStore
import app.trombito.rallycopilot.data.repeticion.GeneradorRepeticionNoDisponible
import app.trombito.rallycopilot.domain.repeticion.AlmacenVideosRepeticion
import app.trombito.rallycopilot.domain.repeticion.GaleriaVideos
import app.trombito.rallycopilot.domain.repeticion.GeneradorRepeticion
import app.trombito.rallycopilot.domain.repeticion.RepositorioZonasPrivadas
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * Repetición en vídeo: el generador, el almacén de vídeos, la galería y las zonas privadas.
 *
 * El render real es `GeneradorRepeticionGl` (en `data/repeticion/render`, de otro frente) y aún no existe. Mientras
 * tanto se enlaza [GeneradorRepeticionNoDisponible], que responde «no disponible» y deja compilar y probar la
 * pantalla. Para activar el real: cambiar el tipo de [generadorRepeticion] por `GeneradorRepeticionGl` (con su
 * `@Inject constructor`) y borrar la línea de [GeneradorRepeticionNoDisponible]:
 * ```
 * abstract fun generadorRepeticion(implementacion: GeneradorRepeticionGl): GeneradorRepeticion
 * ```
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class RepeticionModule {
    @Binds
    abstract fun generadorRepeticion(implementacion: GeneradorRepeticionNoDisponible): GeneradorRepeticion

    @Binds
    abstract fun almacenVideosRepeticion(implementacion: AlmacenVideosArchivos): AlmacenVideosRepeticion

    @Binds
    abstract fun galeriaVideos(implementacion: GaleriaVideosMediaStore): GaleriaVideos

    @Binds
    abstract fun repositorioZonasPrivadas(
        implementacion: RepositorioZonasPrivadasPreferencias,
    ): RepositorioZonasPrivadas
}
