package app.trombito.rallycopilot.di

import android.content.Context
import app.trombito.rallycopilot.data.alertas.AlertasEnVivoImpl
import app.trombito.rallycopilot.data.alertas.CargadorRadares
import app.trombito.rallycopilot.data.alertas.FuenteActivable
import app.trombito.rallycopilot.data.alertas.FuenteIncidencias
import app.trombito.rallycopilot.data.alertas.FuenteRadares
import app.trombito.rallycopilot.data.alertas.RadaresParaMapa
import app.trombito.rallycopilot.data.alertas.RepositorioIncidenciasCompuesto
import app.trombito.rallycopilot.data.alertas.RepositorioIncidenciasFuente
import app.trombito.rallycopilot.data.datosmapa.ClienteHttp
import app.trombito.rallycopilot.data.datosmapa.ConfigDatosMapa
import app.trombito.rallycopilot.data.region.RegionActiva
import app.trombito.rallycopilot.domain.alertas.ProveedorAlertas
import app.trombito.rallycopilot.domain.alertas.ProveedorRadaresMapa
import app.trombito.rallycopilot.domain.alertas.RepositorioIncidencias
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import java.io.File
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class AlertasModule {
    @Binds
    abstract fun proveedorAlertas(implementacion: AlertasEnVivoImpl): ProveedorAlertas

    @Binds
    abstract fun fuenteRadares(implementacion: CargadorRadares): FuenteRadares

    @Binds
    abstract fun proveedorRadaresMapa(implementacion: RadaresParaMapa): ProveedorRadaresMapa

    companion object {
        /**
         * DGT siempre; SCT y Trafikoa solo si su región (`es-ct`, `es-pv`) está instalada. Las regiones se consultan
         * en cada refresco, así que instalar o quitar una cambia las fuentes sin reiniciar. Sin regiones instaladas
         * cuenta la activa (Mallorca).
         */
        @Provides
        @Singleton
        fun repositorioIncidencias(
            @ApplicationContext contexto: Context,
            config: ConfigDatosMapa,
            region: RegionActiva,
            @DispatcherIo dispatcher: CoroutineDispatcher,
        ): RepositorioIncidencias {
            val http = ClienteHttp.paraDgt(config)
            val directorio = File(contexto.filesDir, "alertas")
            val regiones = { region.instaladas().ifEmpty { listOf(region.region()) } }
            return RepositorioIncidenciasCompuesto(
                FuenteIncidencias.entries.map { fuente ->
                    FuenteActivable(
                        fuente,
                        RepositorioIncidenciasFuente(
                            http,
                            fuente.url,
                            directorio,
                            System::currentTimeMillis,
                            dispatcher,
                            zonas = { fuente.zonasPara(regiones()) },
                            fuente = fuente,
                        ),
                        activa = { fuente.activaPara(regiones()) },
                    )
                },
            )
        }
    }
}
