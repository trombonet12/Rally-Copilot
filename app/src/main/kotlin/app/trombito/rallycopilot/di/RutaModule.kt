package app.trombito.rallycopilot.di

import app.trombito.rallycopilot.data.ruta.EnrutadorPorRegiones
import app.trombito.rallycopilot.data.ruta.FabricaMotorRutas
import app.trombito.rallycopilot.data.ruta.FabricaMotorValhalla
import app.trombito.rallycopilot.data.ruta.FuenteTarsRegionales
import app.trombito.rallycopilot.data.ruta.TarsDeRegionActiva
import app.trombito.rallycopilot.data.ruta.ViasConocidasDeCarreteras
import app.trombito.rallycopilot.domain.ruta.Enrutador
import app.trombito.rallycopilot.domain.ruta.ViasConocidas
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class RutaModule {
    @Binds
    abstract fun enrutador(implementacion: EnrutadorPorRegiones): Enrutador

    @Binds
    abstract fun tarsRegionales(implementacion: TarsDeRegionActiva): FuenteTarsRegionales

    @Binds
    abstract fun fabricaMotorRutas(implementacion: FabricaMotorValhalla): FabricaMotorRutas

    @Binds
    abstract fun viasConocidas(implementacion: ViasConocidasDeCarreteras): ViasConocidas
}
