package app.trombito.rallycopilot.di

import android.content.Context
import app.trombito.rallycopilot.data.comunidad.wifi.DescubridorNsd
import app.trombito.rallycopilot.data.comunidad.wifi.DescubrimientoWifi
import app.trombito.rallycopilot.data.comunidad.wifi.FuenteGruposRepositorio
import app.trombito.rallycopilot.data.comunidad.wifi.FuenteGruposWifi
import app.trombito.rallycopilot.data.comunidad.wifi.SincroWifi
import app.trombito.rallycopilot.data.comunidad.wifi.SincroWifiLocal
import app.trombito.rallycopilot.domain.comunidad.RepositorioComunidad
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import javax.inject.Singleton

/** Sincronización de grupos por Wi-Fi local (NSD + TCP), sin Play Services. Solo corre tras `activar()`. */
@Module
@InstallIn(SingletonComponent::class)
object SincroWifiModule {
    @Provides
    @Singleton
    fun fuenteGruposWifi(repositorio: RepositorioComunidad): FuenteGruposWifi = FuenteGruposRepositorio(repositorio)

    @Provides
    @Singleton
    fun descubrimientoWifi(
        @ApplicationContext contexto: Context,
    ): DescubrimientoWifi = DescubridorNsd(contexto)

    @Provides
    @Singleton
    fun sincroWifi(
        fuente: FuenteGruposWifi,
        descubrimiento: DescubrimientoWifi,
        @ApplicationScope ambito: CoroutineScope,
        @DispatcherIo dispatcher: CoroutineDispatcher,
    ): SincroWifi = SincroWifiLocal(fuente, descubrimiento, ambito, dispatcher)
}
