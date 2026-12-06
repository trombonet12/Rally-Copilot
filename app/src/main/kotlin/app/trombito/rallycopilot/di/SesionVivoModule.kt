package app.trombito.rallycopilot.di

import app.trombito.rallycopilot.data.comunidad.nostr.AbridorRelay
import app.trombito.rallycopilot.data.comunidad.nostr.FuenteRelays
import app.trombito.rallycopilot.data.comunidad.vivo.SesionVivoNostr
import app.trombito.rallycopilot.domain.comunidad.ProveedorCeldaEnCurso
import app.trombito.rallycopilot.domain.comunidad.RepositorioComunidad
import app.trombito.rallycopilot.domain.comunidad.SesionVivo
import app.trombito.rallycopilot.domain.diagnostico.RegistroDiagnostico
import app.trombito.rallycopilot.domain.navegacion.ControlNavegacion
import app.trombito.rallycopilot.domain.ruta.Enrutador
import app.trombito.rallycopilot.domain.ubicacion.FuenteUbicacion
import app.trombito.rallycopilot.motor.comunidad.vivo.CeldaParcial
import dagger.Lazy
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import javax.inject.Singleton

/**
 * La sesión en vivo de los grupos (H40, «Salir juntos»): eventos efímeros de Nostr cifrados con la clave del grupo, por
 * los mismos relays y con el mismo cliente WebSocket que la sincronización. No abre ninguna conexión hasta que la
 * interfaz recoge las convocatorias o empieza una salida.
 */
@Module
@InstallIn(SingletonComponent::class)
object SesionVivoModule {
    @Provides
    @Singleton
    @Suppress("LongParameterList") // los colaboradores de la sesión, cada uno intercambiable en las pruebas
    fun sesionVivo(
        repositorio: RepositorioComunidad,
        ubicacion: FuenteUbicacion,
        navegacion: Lazy<ControlNavegacion>,
        relays: FuenteRelays,
        abridor: AbridorRelay,
        registro: RegistroDiagnostico,
        @ApplicationScope ambito: CoroutineScope,
        celdas: ProveedorCeldaEnCurso,
        enrutador: Enrutador,
    ): SesionVivo =
        SesionVivoNostr(
            repositorio = repositorio,
            ubicacion = ubicacion,
            estadoNavegacion = { navegacion.get().estado },
            relays = relays,
            abridor = abridor,
            registro = registro,
            ambito = ambito,
            celdaEnCurso = { celdas.celda.value?.let { CeldaParcial(it.celdaId, it.parcialMs.coerceAtLeast(0L)) } },
            enrutador = enrutador,
            control = { navegacion.get() },
        )
}
