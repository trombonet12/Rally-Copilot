package app.trombito.rallycopilot.di

import app.trombito.rallycopilot.domain.region.GestorRegiones
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * PROVISIONAL (solo para que compile la UI de regiones): enlaza [GestorRegiones] a «sin regiones». Se BORRA cuando
 * `data/region` aporte el adaptador de verdad que implemente [GestorRegiones] a partir de `data.region.GestorRegiones`
 * y del índice `regiones.json` (contornos y recuadros); con los dos enlaces Hilt daría `DuplicateBindings`.
 */
@Module
@InstallIn(SingletonComponent::class)
object RegionesProvisionalModule {
    @Provides
    @Singleton
    fun gestorRegiones(): GestorRegiones = GestorRegiones.Ninguno
}
