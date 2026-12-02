package app.trombito.rallycopilot.data.alertas

import app.trombito.rallycopilot.domain.alertas.ErrorIncidencias
import app.trombito.rallycopilot.domain.alertas.EstadoFuenteIncidencias
import app.trombito.rallycopilot.domain.alertas.IncidenciasVigentes
import app.trombito.rallycopilot.domain.alertas.RepositorioIncidencias
import app.trombito.rallycopilot.motor.alertas.Incidencia
import app.trombito.rallycopilot.motor.alertas.TipoIncidencia
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class RepositorioIncidenciasCompuestoTest {
    /** Repositorio de una fuente que al refrescar publica [alRefrescar]; cuenta las llamadas. */
    private class Falso(
        var alRefrescar: IncidenciasVigentes,
        val espera: CompletableDeferred<Unit>? = null,
    ) : RepositorioIncidencias {
        private val estado = MutableStateFlow(IncidenciasVigentes())
        override val incidencias: StateFlow<IncidenciasVigentes> = estado
        var llamadas = 0

        override suspend fun refrescar() {
            llamadas++
            espera?.await()
            estado.value = alRefrescar
        }
    }

    private fun incidencia(
        id: String,
        fuente: String,
    ) = Incidencia(id, TipoIncidencia.OBRAS, emptyList(), null, "Obras", null, null, null, fuente = fuente)

    private fun vigentes(
        fuente: String,
        vararg ids: String,
        desde: Long? = 1_000,
        error: ErrorIncidencias? = null,
    ) = IncidenciasVigentes(
        ids.map { incidencia(it, fuente) },
        desde?.let(Instant::ofEpochMilli),
        error,
    )

    private val dgt = Falso(vigentes("DGT", "1", "2"))
    private val sct = Falso(vigentes("SCT", "sct:9", desde = 5_000))
    private val trafikoa = Falso(vigentes("Trafikoa", "trafikoa:7", desde = 3_000))
    private var sctActiva = false
    private var trafikoaActiva = false

    private val compuesto =
        RepositorioIncidenciasCompuesto(
            listOf(
                FuenteActivable(FuenteIncidencias.DGT, dgt) { true },
                FuenteActivable(FuenteIncidencias.SCT, sct) { sctActiva },
                FuenteActivable(FuenteIncidencias.TRAFIKOA, trafikoa) { trafikoaActiva },
            ),
        )

    private fun ids() =
        compuesto.incidencias.value.incidencias
            .map { it.id }

    @Test
    fun `en Mallorca solo se pide la DGT`() =
        runTest {
            compuesto.refrescar()

            assertEquals(listOf("1", "2"), ids())
            assertEquals(1, dgt.llamadas)
            assertEquals(0, sct.llamadas)
            assertEquals(0, trafikoa.llamadas)
            assertEquals(
                listOf("DGT"),
                compuesto.incidencias.value.fuentes
                    .map { it.fuente },
            )
        }

    @Test
    fun `con las regiones instaladas se juntan las fuentes y cada una conserva su estado`() =
        runTest {
            sctActiva = true
            trafikoaActiva = true

            compuesto.refrescar()

            assertEquals(listOf("1", "2", "sct:9", "trafikoa:7"), ids())
            assertEquals(
                listOf(
                    EstadoFuenteIncidencias("DGT", Instant.ofEpochMilli(1_000), null),
                    EstadoFuenteIncidencias("SCT", Instant.ofEpochMilli(5_000), null),
                    EstadoFuenteIncidencias("Trafikoa", Instant.ofEpochMilli(3_000), null),
                ),
                compuesto.incidencias.value.fuentes,
            )
            assertEquals(Instant.ofEpochMilli(1_000), compuesto.incidencias.value.obtenidasEn)
            assertNull(compuesto.incidencias.value.errorUltimo)
        }

    @Test
    fun `el error de una fuente no tumba a las demas y queda anotado en la suya`() =
        runTest {
            sctActiva = true
            sct.alRefrescar = vigentes("SCT", "sct:9", desde = 5_000, error = ErrorIncidencias.SIN_RED)

            compuesto.refrescar()

            val v = compuesto.incidencias.value
            assertEquals(listOf("1", "2", "sct:9"), ids())
            assertEquals(ErrorIncidencias.SIN_RED, v.errorUltimo)
            assertNull(v.fuentes.single { it.fuente == "DGT" }.error)
            assertEquals(ErrorIncidencias.SIN_RED, v.fuentes.single { it.fuente == "SCT" }.error)
        }

    @Test
    fun `una fuente sin copia no estropea la antiguedad de las otras`() =
        runTest {
            sctActiva = true
            sct.alRefrescar = vigentes("SCT", desde = null, error = ErrorIncidencias.SERVIDOR)

            compuesto.refrescar()

            assertEquals(Instant.ofEpochMilli(1_000), compuesto.incidencias.value.obtenidasEn)
            assertNull(
                compuesto.incidencias.value.fuentes
                    .single { it.fuente == "SCT" }
                    .obtenidasEn,
            )
        }

    @Test
    fun `al desinstalar la region las incidencias de su fuente desaparecen`() =
        runTest {
            sctActiva = true
            compuesto.refrescar()
            assertTrue("sct:9" in ids())

            sctActiva = false
            compuesto.refrescar()

            assertEquals(listOf("1", "2"), ids())
            assertEquals(2, dgt.llamadas)
            assertEquals(1, sct.llamadas)
        }

    @Test
    fun `un segundo refresco con otro en marcha vuelve sin hacer nada`() =
        runTest {
            val puerta = CompletableDeferred<Unit>()
            val lenta = Falso(vigentes("DGT", "1"), puerta)
            val repo = RepositorioIncidenciasCompuesto(listOf(FuenteActivable(FuenteIncidencias.DGT, lenta) { true }))

            launch { repo.refrescar() }
            runCurrent()
            repo.refrescar()
            puerta.complete(Unit)
            advanceUntilIdle()

            assertEquals(1, lenta.llamadas)
            assertEquals(
                listOf("1"),
                repo.incidencias.value.incidencias
                    .map { it.id },
            )
        }
}
