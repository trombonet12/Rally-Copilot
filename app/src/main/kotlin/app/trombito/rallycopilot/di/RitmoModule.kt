package app.trombito.rallycopilot.di

import app.trombito.rallycopilot.data.notas.ProveedorParadasRutaImpl
import app.trombito.rallycopilot.data.recorridos.ProveedorCaminoHabitualImpl
import app.trombito.rallycopilot.data.recorridos.ProveedorTrazasHabitualesRoom
import app.trombito.rallycopilot.data.ritmo.ProveedorPerfilRitmoImpl
import app.trombito.rallycopilot.domain.ritmo.ProveedorPerfilRitmo
import app.trombito.rallycopilot.domain.ruta.ProveedorCaminoHabitual
import app.trombito.rallycopilot.domain.ruta.ProveedorParadasRuta
import app.trombito.rallycopilot.domain.ruta.ProveedorTrazasHabituales
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class RitmoModule {
    @Binds
    abstract fun proveedorPerfilRitmo(implementacion: ProveedorPerfilRitmoImpl): ProveedorPerfilRitmo

    @Binds
    abstract fun proveedorParadasRuta(implementacion: ProveedorParadasRutaImpl): ProveedorParadasRuta

    @Binds
    abstract fun proveedorCaminoHabitual(implementacion: ProveedorCaminoHabitualImpl): ProveedorCaminoHabitual

    @Binds
    abstract fun proveedorTrazasHabituales(implementacion: ProveedorTrazasHabitualesRoom): ProveedorTrazasHabituales
}
