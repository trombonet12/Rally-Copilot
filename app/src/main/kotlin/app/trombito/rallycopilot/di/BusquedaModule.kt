package app.trombito.rallycopilot.di

import app.trombito.rallycopilot.data.busqueda.BuscadorSqlite
import app.trombito.rallycopilot.data.datosmapa.EsperaDatosSembrados
import app.trombito.rallycopilot.data.region.RegionActiva
import app.trombito.rallycopilot.domain.busqueda.Buscador
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object BusquedaModule {
    @Provides
    @Singleton
    fun buscador(
        region: RegionActiva,
        siembra: EsperaDatosSembrados,
        @DispatcherIo dispatcher: CoroutineDispatcher,
    ): Buscador = BuscadorSqlite({ region.archivo("busqueda", "sqlite") }, dispatcher, siembra)
}
