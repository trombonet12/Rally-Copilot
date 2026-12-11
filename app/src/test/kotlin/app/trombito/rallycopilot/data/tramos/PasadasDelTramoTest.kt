package app.trombito.rallycopilot.data.tramos

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.trombito.rallycopilot.data.db.PasadaEntity
import app.trombito.rallycopilot.data.db.RallyDatabase
import app.trombito.rallycopilot.domain.tramos.OrigenPasada
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.tramos.MarcaTiempo
import app.trombito.rallycopilot.motor.tramos.Pasada
import app.trombito.rallycopilot.motor.tramos.Tramo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** La consulta del modo caos: todas las pasadas de un tramo, de la más rápida a la más lenta, sin tocar nada. */
@RunWith(RobolectricTestRunner::class)
class PasadasDelTramoTest {
    private lateinit var base: RallyDatabase
    private lateinit var fuente: PasadasDelTramo

    private val tramo =
        Tramo("t1", listOf(PuntoGeo(39.70, 2.90), PuntoGeo(39.71, 2.90)), 1_112.0, emptyList(), emptyList())

    @Before
    fun preparar() {
        val contexto = ApplicationProvider.getApplicationContext<Context>()
        base = Room.inMemoryDatabaseBuilder(contexto, RallyDatabase::class.java).allowMainThreadQueries().build()
        fuente = PasadasDelTramo(base.tramosDao(), Dispatchers.Unconfined)
    }

    @After
    fun cerrar() = base.close()

    private fun pasada(totalMs: Long) =
        Pasada(tramo.id, listOf(MarcaTiempo(0.0, 0L), MarcaTiempo(tramo.metaM, totalMs)), totalMs)

    private fun guardar(vararg tiempos: Long) =
        runBlocking {
            val dao = base.tramosDao()
            dao.insertarTramo(tramo.aEntidad(null, 1_000L))
            tiempos.forEachIndexed { i, total ->
                dao.insertarPasada(pasada(total).aEntidad(OrigenPasada(2_000L + i), tramo.cortesExactosM()))
            }
        }

    private fun cuantasPasadas() = runBlocking { base.tramosDao().pasadas(tramo.id).size }

    @Test
    fun `las pasadas salen de la mas rapida a la mas lenta`() {
        guardar(80_000L, 60_000L, 70_000L)
        val datos = runBlocking { fuente.de(tramo.id, 12) }
        assertNotNull(datos)
        assertEquals(tramo.id, datos!!.tramo.id)
        assertEquals(listOf(60_000L, 70_000L, 80_000L), datos.pasadas.map { it.totalMs })
    }

    @Test
    fun `las pasadas llevan su curva real y no un par ficticio`() {
        guardar(60_000L)
        val curva = runBlocking { fuente.de(tramo.id, 12) }!!.pasadas.single()
        assertTrue(curva.tiempos.size >= 2)
        assertEquals(tramo.metaM, curva.tiempos.last().distanciaM, 1e-6)
        assertEquals(60_000L, curva.tiempos.last().tMs)
    }

    @Test
    fun `el tope se queda con las mas rapidas`() {
        guardar(90_000L, 50_000L, 70_000L, 60_000L, 80_000L)
        val datos = runBlocking { fuente.de(tramo.id, 3) }!!
        assertEquals(listOf(50_000L, 60_000L, 70_000L), datos.pasadas.map { it.totalMs })
    }

    @Test
    fun `una pasada danada se ignora sin romper las demas`() {
        guardar(60_000L, 70_000L)
        runBlocking {
            val rota = PasadaEntity(tramoId = tramo.id, inicio = 9L, totalMs = 50_000L, marcas = "basura")
            base.tramosDao().insertarPasada(rota)
        }
        val datos = runBlocking { fuente.de(tramo.id, 12) }!!
        assertEquals(listOf(60_000L, 70_000L), datos.pasadas.map { it.totalMs })
    }

    @Test
    fun `sin tramo guardado o sin pasadas no hay nada`() {
        assertNull(runBlocking { fuente.de("no-existe", 12) })
        runBlocking { base.tramosDao().insertarTramo(tramo.aEntidad(null, 1_000L)) }
        assertNull(runBlocking { fuente.de(tramo.id, 12) })
    }

    @Test
    fun `solo lee no cambia lo guardado`() {
        guardar(60_000L, 70_000L)
        runBlocking { fuente.de(tramo.id, 1) }
        runBlocking { fuente.de(tramo.id, 12) }
        assertEquals(2, cuantasPasadas())
    }
}
