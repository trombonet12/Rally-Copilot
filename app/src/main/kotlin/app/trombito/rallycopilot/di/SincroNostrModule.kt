package app.trombito.rallycopilot.di

import android.content.Context
import app.trombito.rallycopilot.data.comunidad.nostr.AbridorRelay
import app.trombito.rallycopilot.data.comunidad.nostr.AbridorRelayNoDisponible
import app.trombito.rallycopilot.data.comunidad.nostr.AlmacenNostr
import app.trombito.rallycopilot.data.comunidad.nostr.AlmacenNostrPreferencias
import app.trombito.rallycopilot.data.comunidad.nostr.ClienteRelay
import app.trombito.rallycopilot.data.comunidad.nostr.FuenteGruposNostr
import app.trombito.rallycopilot.data.comunidad.nostr.FuenteGruposNostrRepositorio
import app.trombito.rallycopilot.data.comunidad.nostr.FuenteRelays
import app.trombito.rallycopilot.data.comunidad.nostr.FuenteRelaysArchivo
import app.trombito.rallycopilot.data.comunidad.nostr.ProgramadorSincroNostr
import app.trombito.rallycopilot.data.comunidad.nostr.ProgramadorSincroNostrWork
import app.trombito.rallycopilot.data.comunidad.nostr.SincroNostr
import app.trombito.rallycopilot.domain.comunidad.RepositorioComunidad
import app.trombito.rallycopilot.domain.diagnostico.RegistroDiagnostico
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import javax.inject.Singleton

/**
 * Sincronización de grupos por Nostr (H39), sin servidor propio: relays públicos, mensajes cifrados con la clave del
 * grupo. El transporte WebSocket ([AbridorRelay]) está sin enchufar hasta decidir la dependencia (ver ESTADO.md): con
 * [AbridorRelayNoDisponible] toda conexión falla y la sincronización queda inerte sin romper nada.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class SincroNostrModule {
    @Binds
    abstract fun almacenNostr(implementacion: AlmacenNostrPreferencias): AlmacenNostr

    @Binds
    abstract fun fuenteRelays(implementacion: FuenteRelaysArchivo): FuenteRelays

    companion object {
        @Provides
        @Singleton
        fun abridorRelay(): AbridorRelay = AbridorRelayNoDisponible

        @Provides
        @Singleton
        fun clienteRelay(abridor: AbridorRelay): ClienteRelay = ClienteRelay(abridor)

        @Provides
        @Singleton
        fun fuenteGruposNostr(repositorio: RepositorioComunidad): FuenteGruposNostr =
            FuenteGruposNostrRepositorio(repositorio)

        @Provides
        @Singleton
        fun programadorSincroNostr(
            @ApplicationContext contexto: Context,
        ): ProgramadorSincroNostr = ProgramadorSincroNostrWork(contexto)

        @Provides
        @Singleton
        @Suppress("LongParameterList") // los colaboradores de la sincronización, cada uno intercambiable en las pruebas
        fun sincroNostr(
            fuente: FuenteGruposNostr,
            relays: FuenteRelays,
            cliente: ClienteRelay,
            almacen: AlmacenNostr,
            programador: ProgramadorSincroNostr,
            registro: RegistroDiagnostico,
            @DispatcherIo dispatcher: CoroutineDispatcher,
        ): SincroNostr = SincroNostr(fuente, relays, cliente, almacen, programador, registro, dispatcher)
    }
}
