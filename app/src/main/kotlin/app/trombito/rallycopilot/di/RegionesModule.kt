package app.trombito.rallycopilot.di

import app.trombito.rallycopilot.data.region.AdaptadorGestorRegiones
import app.trombito.rallycopilot.domain.region.GestorRegiones
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Lo que la interfaz de regiones usa de `data/region`. */
@Module
@InstallIn(SingletonComponent::class)
abstract class RegionesModule {
    @Binds
    abstract fun gestorRegiones(implementacion: AdaptadorGestorRegiones): GestorRegiones
}
