package app.trombito.rallycopilot.di

import app.trombito.rallycopilot.data.alertas.FuenteIncidencias
import app.trombito.rallycopilot.data.tramos.FuenteIndicesVias
import app.trombito.rallycopilot.data.tramos.IndicesDeVias
import app.trombito.rallycopilot.motor.precarga.Rectangulo
import app.trombito.rallycopilot.motor.region.Region
import app.trombito.rallycopilot.motor.vias.EjesCarreteras
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Cada fuente autonómica sitúa con los ejes de SU región, no con los de la activa (Mallorca). */
class AlertasModuleLocalizadorTest {
    private val ib = Region.ES_IB_MALLORCA
    private val ct = Region("es-ct", "Cataluña", Rectangulo(oeste = 0.15, sur = 40.5, este = 3.35, norte = 42.9))
    private val pv = Region("es-pv", "Euskadi", Rectangulo(oeste = -3.5, sur = 42.4, este = -1.7, norte = 43.5))

    private class IndicesFalsos : FuenteIndicesVias {
        val pedidas = mutableListOf<String>()

        override suspend fun indices(): IndicesDeVias? = null

        override suspend fun ejesDeRegion(region: Region): EjesCarreteras? {
            pedidas += region.id
            return EjesCarreteras(emptyList())
        }
    }

    @Test
    fun `el SCT usa los ejes de es-ct y Trafikoa los de es-pv`() =
        runTest {
            val indices = IndicesFalsos()
            val regiones = { listOf(ib, ct, pv) }

            val sct = AlertasModule.localizadorDe(FuenteIncidencias.SCT, regiones, indices)
            val trafikoa = AlertasModule.localizadorDe(FuenteIncidencias.TRAFIKOA, regiones, indices)

            assertNotNull(sct())
            assertNotNull(trafikoa())
            assertEquals(listOf("es-ct", "es-pv"), indices.pedidas)
        }

    @Test
    fun `la DGT no tiene localizador ni carga nada`() =
        runTest {
            val indices = IndicesFalsos()

            val dgt = AlertasModule.localizadorDe(FuenteIncidencias.DGT, { listOf(ib, ct) }, indices)

            assertNull(dgt())
            assertEquals(emptyList<String>(), indices.pedidas)
        }

    @Test
    fun `sin la region de la fuente instalada no hay localizador ni se cargan ejes`() =
        runTest {
            val indices = IndicesFalsos()

            val sct = AlertasModule.localizadorDe(FuenteIncidencias.SCT, { listOf(ib, pv) }, indices)

            assertNull(sct())
            assertEquals(emptyList<String>(), indices.pedidas)
        }
}
