package app.trombito.rallycopilot.di

import app.trombito.rallycopilot.data.comunidad.AjustesComunidad
import app.trombito.rallycopilot.data.comunidad.AjustesComunidadPreferencias
import app.trombito.rallycopilot.data.comunidad.AlmacenIdentidad
import app.trombito.rallycopilot.data.comunidad.AlmacenIdentidadArchivo
import app.trombito.rallycopilot.data.comunidad.CifradorKeystore
import app.trombito.rallycopilot.data.comunidad.CifradorLocal
import app.trombito.rallycopilot.data.comunidad.ProveedorInvitacionEntrante
import app.trombito.rallycopilot.data.comunidad.RepositorioComunidadImpl
import app.trombito.rallycopilot.data.db.ComunidadDao
import app.trombito.rallycopilot.data.db.RallyDatabase
import app.trombito.rallycopilot.domain.comunidad.InvitacionesEntrantes
import app.trombito.rallycopilot.domain.comunidad.RepositorioComunidad
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Grupos de amigos (H38–H41): identidad en el Keystore, preferencias, la tabla de grupos y el repositorio. */
@Module
@InstallIn(SingletonComponent::class)
abstract class ComunidadModule {
    @Binds
    abstract fun repositorioComunidad(implementacion: RepositorioComunidadImpl): RepositorioComunidad

    @Binds
    abstract fun invitacionesEntrantes(implementacion: ProveedorInvitacionEntrante): InvitacionesEntrantes

    @Binds
    abstract fun almacenIdentidad(implementacion: AlmacenIdentidadArchivo): AlmacenIdentidad

    @Binds
    abstract fun ajustesComunidad(implementacion: AjustesComunidadPreferencias): AjustesComunidad

    companion object {
        @Provides
        @Singleton
        fun cifradorLocal(): CifradorLocal = CifradorKeystore()

        @Provides
        fun comunidadDao(base: RallyDatabase): ComunidadDao = base.comunidadDao()
    }
}
