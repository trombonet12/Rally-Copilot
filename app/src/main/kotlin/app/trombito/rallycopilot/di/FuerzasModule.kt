package app.trombito.rallycopilot.di

import app.trombito.rallycopilot.data.db.EstiloDao
import app.trombito.rallycopilot.data.db.RallyDatabase
import app.trombito.rallycopilot.data.fuerzas.RepositorioEstiloRoom
import app.trombito.rallycopilot.data.fuerzas.SeguidorFuerzas
import app.trombito.rallycopilot.domain.alertas.ProveedorAlertas
import app.trombito.rallycopilot.domain.fuerzas.FuerzasEnVivo
import app.trombito.rallycopilot.domain.fuerzas.RepositorioEstilo
import app.trombito.rallycopilot.domain.navegacion.ControlNavegacion
import app.trombito.rallycopilot.domain.ubicacion.FuenteUbicacion
import dagger.Binds
import dagger.Lazy
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import javax.inject.Singleton

/** Fuerzas G y estilo de conducción (el seguidor se engancha al recorrido en `AjustesModule.repositorioRecorridos`). */
@Module
@InstallIn(SingletonComponent::class)
abstract class FuerzasModule {
    @Binds
    abstract fun fuerzasEnVivo(implementacion: SeguidorFuerzas): FuerzasEnVivo

    @Binds
    abstract fun repositorioEstilo(implementacion: RepositorioEstiloRoom): RepositorioEstilo

    companion object {
        @Provides
        fun estiloDao(base: RallyDatabase): EstiloDao = base.estiloDao()

        /** Las dependencias entran con `Lazy` dentro de flujos: nada se crea hasta que arranca la conducción. */
        @Provides
        @Singleton
        fun seguidorFuerzas(
            navegacion: Lazy<ControlNavegacion>,
            ubicacion: Lazy<FuenteUbicacion>,
            alertas: ProveedorAlertas,
            @ApplicationScope alcance: CoroutineScope,
        ): SeguidorFuerzas =
            SeguidorFuerzas(
                estado = flow { emitAll(navegacion.get().estado) },
                posiciones = { ubicacion.get().posiciones() },
                limiteKmh = {
                    alertas.alertas.value
                        ?.exceso
                        ?.limiteKmh
                },
                alcance = alcance,
            )
    }
}
