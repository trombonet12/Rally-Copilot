package app.trombito.rallycopilot.di

import android.content.Context
import app.trombito.rallycopilot.data.alertas.NotificadorObrasAndroid
import app.trombito.rallycopilot.data.alertas.PreferenciasObras
import app.trombito.rallycopilot.data.alertas.ProgramadorObras
import app.trombito.rallycopilot.data.alertas.ProgramadorObrasWork
import app.trombito.rallycopilot.data.alertas.RevisorObrasProgramadas
import app.trombito.rallycopilot.data.alertas.TrazasRecientesRoom
import app.trombito.rallycopilot.domain.alertas.AjustesObrasProgramadas
import app.trombito.rallycopilot.domain.alertas.AlmacenObrasAvisadas
import app.trombito.rallycopilot.domain.alertas.NotificadorObras
import app.trombito.rallycopilot.domain.alertas.RepositorioIncidencias
import app.trombito.rallycopilot.domain.alertas.TrazasHabituales
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import javax.inject.Singleton

/** Aviso matinal de obras programadas (v2.5): revisión diaria por WorkManager, ajuste y avisadas en preferencias. */
@Module
@InstallIn(SingletonComponent::class)
abstract class ObrasProgramadasModule {
    @Binds
    abstract fun trazasHabituales(implementacion: TrazasRecientesRoom): TrazasHabituales

    @Binds
    abstract fun ajustesObras(implementacion: PreferenciasObras): AjustesObrasProgramadas

    @Binds
    abstract fun almacenObras(implementacion: PreferenciasObras): AlmacenObrasAvisadas

    companion object {
        @Provides
        @Singleton
        fun preferenciasObras(
            @ApplicationContext contexto: Context,
            @DispatcherIo dispatcher: CoroutineDispatcher,
        ): PreferenciasObras = PreferenciasObras(contexto, dispatcher)

        @Provides
        @Singleton
        fun notificadorObras(
            @ApplicationContext contexto: Context,
        ): NotificadorObras = NotificadorObrasAndroid(contexto)

        @Provides
        @Singleton
        fun programadorObras(
            @ApplicationContext contexto: Context,
        ): ProgramadorObras = ProgramadorObrasWork(contexto)

        @Provides
        fun revisorObras(
            incidencias: RepositorioIncidencias,
            trazas: TrazasHabituales,
            notificador: NotificadorObras,
            ajustes: AjustesObrasProgramadas,
            almacen: AlmacenObrasAvisadas,
        ): RevisorObrasProgramadas = RevisorObrasProgramadas(incidencias, trazas, notificador, ajustes, almacen)
    }
}
