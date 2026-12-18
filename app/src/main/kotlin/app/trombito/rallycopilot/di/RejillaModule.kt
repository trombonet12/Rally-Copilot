package app.trombito.rallycopilot.di

import app.trombito.rallycopilot.data.comunidad.FantasmasGrupoEnVivo
import app.trombito.rallycopilot.data.db.RallyDatabase
import app.trombito.rallycopilot.data.db.RejillaDao
import app.trombito.rallycopilot.data.rejilla.CargadorRejilla
import app.trombito.rallycopilot.data.rejilla.CeldasCubiertasRejilla
import app.trombito.rallycopilot.data.rejilla.CeldasEnVivo
import app.trombito.rallycopilot.data.rejilla.FantasmaAmigoEnVivo
import app.trombito.rallycopilot.data.rejilla.FuenteRejilla
import app.trombito.rallycopilot.data.rejilla.MarcaBarridoCeldas
import app.trombito.rallycopilot.data.rejilla.MarcaBarridoCeldasPreferencias
import app.trombito.rallycopilot.data.rejilla.PuestoProvisionalEnVivo
import app.trombito.rallycopilot.data.rejilla.RivalesFijadosPreferencias
import app.trombito.rallycopilot.domain.comunidad.CeldasCubiertas
import app.trombito.rallycopilot.domain.comunidad.ProveedorCeldaEnCurso
import app.trombito.rallycopilot.domain.comunidad.ProveedorFantasmaAmigo
import app.trombito.rallycopilot.domain.comunidad.ProveedorFantasmasGrupo
import app.trombito.rallycopilot.domain.comunidad.ProveedorPuestoProvisional
import app.trombito.rallycopilot.domain.comunidad.RivalesFijados
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Rejilla de tramos compartidos (H37): su archivo de datos y la tabla de pasadas por celda. */
@Module
@InstallIn(SingletonComponent::class)
abstract class RejillaModule {
    @Binds
    abstract fun fuenteRejilla(implementacion: CargadorRejilla): FuenteRejilla

    @Binds
    abstract fun celdasCubiertas(implementacion: CeldasCubiertasRejilla): CeldasCubiertas

    @Binds
    abstract fun marcaBarridoCeldas(implementacion: MarcaBarridoCeldasPreferencias): MarcaBarridoCeldas

    @Binds
    abstract fun proveedorCeldaEnCurso(implementacion: CeldasEnVivo): ProveedorCeldaEnCurso

    @Binds
    abstract fun proveedorPuestoProvisional(implementacion: PuestoProvisionalEnVivo): ProveedorPuestoProvisional

    @Binds
    abstract fun proveedorFantasmaAmigo(implementacion: FantasmaAmigoEnVivo): ProveedorFantasmaAmigo

    @Binds
    abstract fun proveedorFantasmasGrupo(implementacion: FantasmasGrupoEnVivo): ProveedorFantasmasGrupo

    @Binds
    abstract fun rivalesFijados(implementacion: RivalesFijadosPreferencias): RivalesFijados

    companion object {
        @Provides
        fun rejillaDao(base: RallyDatabase): RejillaDao = base.rejillaDao()
    }
}
