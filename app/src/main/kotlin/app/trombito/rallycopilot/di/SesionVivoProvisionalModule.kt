package app.trombito.rallycopilot.di

import app.trombito.rallycopilot.domain.comunidad.Convocatoria
import app.trombito.rallycopilot.domain.comunidad.EstadoSesion
import app.trombito.rallycopilot.domain.comunidad.SesionVivo
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Singleton

/**
 * PROVISIONAL (ui): [SesionVivo] siempre inactiva y sin convocatorias, solo para que la interfaz de «Salir juntos»
 * compile y arranque mientras la capa de datos no aporta la sesión real. Quien implemente la sesión en vivo debe
 * borrar este módulo y proveer su implementación en su lugar (un solo binding de [SesionVivo]).
 */
@Module
@InstallIn(SingletonComponent::class)
object SesionVivoProvisionalModule {
    @Provides
    @Singleton
    fun sesionVivo(): SesionVivo = SesionVivoInactiva
}

private object SesionVivoInactiva : SesionVivo {
    override val estado: StateFlow<EstadoSesion> = MutableStateFlow(EstadoSesion.Inactiva)
    override val convocatorias: StateFlow<List<Convocatoria>> = MutableStateFlow(emptyList())

    override suspend fun convocar(
        grupoId: String,
        rutaPolyline: String?,
    ) = Unit

    override suspend fun unirse(convocatoria: Convocatoria) = Unit

    override suspend fun reordenar(autoresEnOrden: List<String>) = Unit

    override suspend fun terminar() = Unit
}
