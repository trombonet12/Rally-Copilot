package app.trombito.rallycopilot.di

import app.trombito.rallycopilot.data.alertas.ProveedorIncidenciasRutaImpl
import app.trombito.rallycopilot.data.ruta.EnrutadorConAvisoDeRegiones
import app.trombito.rallycopilot.data.ruta.FabricaMotorRutas
import app.trombito.rallycopilot.data.ruta.FabricaMotorValhalla
import app.trombito.rallycopilot.data.ruta.FuenteTarsRegionales
import app.trombito.rallycopilot.data.ruta.TarsDeRegionesInstaladas
import app.trombito.rallycopilot.data.ruta.ValoradorRuta
import app.trombito.rallycopilot.data.ruta.ViasConocidasDeCarreteras
import app.trombito.rallycopilot.domain.ruta.Enrutador
import app.trombito.rallycopilot.domain.ruta.ProveedorIncidenciasRuta
import app.trombito.rallycopilot.domain.ruta.ValoracionRuta
import app.trombito.rallycopilot.domain.ruta.ViasConocidas
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class RutaModule {
    @Binds
    abstract fun enrutador(implementacion: EnrutadorConAvisoDeRegiones): Enrutador

    @Binds
    abstract fun tarsRegionales(implementacion: TarsDeRegionesInstaladas): FuenteTarsRegionales

    @Binds
    abstract fun fabricaMotorRutas(implementacion: FabricaMotorValhalla): FabricaMotorRutas

    @Binds
    abstract fun viasConocidas(implementacion: ViasConocidasDeCarreteras): ViasConocidas

    @Binds
    abstract fun incidenciasRuta(implementacion: ProveedorIncidenciasRutaImpl): ProveedorIncidenciasRuta

    @Binds
    abstract fun valoracionRuta(implementacion: ValoradorRuta): ValoracionRuta
}
