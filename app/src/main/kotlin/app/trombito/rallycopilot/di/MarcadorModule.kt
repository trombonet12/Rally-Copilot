package app.trombito.rallycopilot.di

import app.trombito.rallycopilot.data.ajustes.PreferenciasMarcadorPreferencias
import app.trombito.rallycopilot.domain.ajustes.PreferenciasMarcador
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** La personalización del marcador de posición (colores, contorno, halo, tamaño y dorsal), en preferencias. */
@Module
@InstallIn(SingletonComponent::class)
abstract class MarcadorModule {
    @Binds
    abstract fun preferenciasMarcador(implementacion: PreferenciasMarcadorPreferencias): PreferenciasMarcador
}
