package app.trombito.rallycopilot.di

import app.trombito.rallycopilot.data.ajustes.RepositorioZonasPrivadasPreferencias
import app.trombito.rallycopilot.data.repeticion.AlmacenVideosArchivos
import app.trombito.rallycopilot.data.repeticion.CargadorViaje
import app.trombito.rallycopilot.data.repeticion.CargadorViajeRoom
import app.trombito.rallycopilot.data.repeticion.CorredorSatelite
import app.trombito.rallycopilot.data.repeticion.CorredorSateliteAndroid
import app.trombito.rallycopilot.data.repeticion.GaleriaVideosMediaStore
import app.trombito.rallycopilot.data.repeticion.GeneradorRepeticionGl
import app.trombito.rallycopilot.data.repeticion.GolpesPistasRaw
import app.trombito.rallycopilot.data.repeticion.MezcladorMusica
import app.trombito.rallycopilot.data.repeticion.ProveedorGolpes
import app.trombito.rallycopilot.data.repeticion.RelieveArchivo
import app.trombito.rallycopilot.data.repeticion.RelieveViaje
import app.trombito.rallycopilot.data.repeticion.RenderVideo
import app.trombito.rallycopilot.data.repeticion.RenderVideoGl
import app.trombito.rallycopilot.data.repeticion.SegundoPlanoRepeticionWork
import app.trombito.rallycopilot.data.repeticion.audio.MezcladorMusicaAndroid
import app.trombito.rallycopilot.data.repeticion.audio.PreviaMusicaAndroid
import app.trombito.rallycopilot.domain.repeticion.AlmacenVideosRepeticion
import app.trombito.rallycopilot.domain.repeticion.GaleriaVideos
import app.trombito.rallycopilot.domain.repeticion.GeneradorRepeticion
import app.trombito.rallycopilot.domain.repeticion.PreviaMusica
import app.trombito.rallycopilot.domain.repeticion.RepositorioZonasPrivadas
import app.trombito.rallycopilot.domain.repeticion.SegundoPlanoRepeticion
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * Repetición en vídeo: el generador (render GL con rótulos y música) y sus colaboradores, el almacén de vídeos, la
 * galería y las zonas privadas.
 */
@Suppress("TooManyFunctions") // un @Binds por colaborador del generador
@Module
@InstallIn(SingletonComponent::class)
abstract class RepeticionModule {
    @Binds
    abstract fun generadorRepeticion(implementacion: GeneradorRepeticionGl): GeneradorRepeticion

    @Binds
    abstract fun cargadorViaje(implementacion: CargadorViajeRoom): CargadorViaje

    @Binds
    abstract fun relieveViaje(implementacion: RelieveArchivo): RelieveViaje

    @Binds
    abstract fun corredorSatelite(implementacion: CorredorSateliteAndroid): CorredorSatelite

    @Binds
    abstract fun renderVideo(implementacion: RenderVideoGl): RenderVideo

    @Binds
    abstract fun proveedorGolpes(implementacion: GolpesPistasRaw): ProveedorGolpes

    @Binds
    abstract fun mezcladorMusica(implementacion: MezcladorMusicaAndroid): MezcladorMusica

    @Binds
    abstract fun previaMusica(implementacion: PreviaMusicaAndroid): PreviaMusica

    @Binds
    abstract fun almacenVideosRepeticion(implementacion: AlmacenVideosArchivos): AlmacenVideosRepeticion

    @Binds
    abstract fun galeriaVideos(implementacion: GaleriaVideosMediaStore): GaleriaVideos

    @Binds
    abstract fun segundoPlanoRepeticion(implementacion: SegundoPlanoRepeticionWork): SegundoPlanoRepeticion

    @Binds
    abstract fun repositorioZonasPrivadas(
        implementacion: RepositorioZonasPrivadasPreferencias,
    ): RepositorioZonasPrivadas
}
