package app.trombito.rallycopilot.motor.rejilla

import app.trombito.rallycopilot.motor.geo.longitudMetros
import app.trombito.rallycopilot.motor.notas.TrazasDePrueba
import app.trombito.rallycopilot.motor.tramos.Conduccion
import app.trombito.rallycopilot.motor.tramos.assertCerca
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SeguidorCeldasTest {
    /** Carretera recta de 12 km hacia el norte, en seis celdas de 2 km (más larga que la ventana de 4 km). */
    private val carretera = TrazasDePrueba.recta(12_000.0)
    private val celdas = (0 until 6).map { celda("es.07.ma-10.c.00${it + 1}", it * 2000.0, (it + 1) * 2000.0) }

    private fun celda(
        id: String,
        desdeM: Double,
        hastaM: Double,
    ): CeldaRejilla {
        val traza = Conduccion.subtraza(carretera, desdeM, hastaM)
        val largo = traza.longitudMetros()
        return CeldaRejilla(id, "Ma-10", SentidoCelda.CRECIENTE, "Tramo $id", null, null, largo, "h-$id", traza)
    }

    @Test
    fun `sigue la celda en curso con su progreso y su parcial`() {
        val seguidor = SeguidorCeldas(celdas)
        val viaje = Conduccion.muestrear(carretera, 72.0, hastaM = 1500.0) // 20 m/s
        val vistas = viaje.map { seguidor.alFijar(it) }

        val a = vistas.last()
        assertEquals(celdas[0].id, a?.celda?.id)
        assertCerca(1500.0, a?.progresoM ?: 0.0, 15.0)
        assertCerca(75_000, a?.parcialMs ?: 0L, 1000.0)
        // Antes de cruzar la salida no hay celda en curso.
        assertNull(vistas.first())
    }

    @Test
    fun `una conduccion larga recorre las seis celdas en orden aunque salgan de la ventana inicial`() {
        val seguidor = SeguidorCeldas(celdas)
        val vistas = Conduccion.muestrear(carretera, 90.0).mapNotNull { seguidor.alFijar(it)?.celda?.id }

        assertEquals(celdas.map { it.id }, vistas.distinct())
    }

    @Test
    fun `al cruzar la meta la celda siguiente toma el relevo con su parcial desde cero`() {
        val seguidor = SeguidorCeldas(celdas)
        val viaje = Conduccion.muestrear(carretera, 72.0, hastaM = 2100.0)
        val ultima = viaje.map { seguidor.alFijar(it) }.last()

        assertEquals(celdas[1].id, ultima?.celda?.id)
        assertCerca(100.0, ultima?.progresoM ?: 0.0, 25.0)
        assertTrue((ultima?.parcialMs ?: Long.MAX_VALUE) < 10_000)
    }

    @Test
    fun `desviarse de la celda la abandona`() {
        val seguidor = SeguidorCeldas(celdas)
        val enCarretera = Conduccion.muestrear(carretera, 72.0, hastaM = 600.0)
        enCarretera.forEach { seguidor.alFijar(it) }
        val fin = enCarretera.last()
        val lejos = Conduccion.fijacion(Conduccion.desplazar(fin.punto, 0.0, 400.0), fin.tiempoMs + 1000)

        assertNull(seguidor.alFijar(lejos))
    }

    @Test
    fun `ir en sentido contrario no entra en las celdas`() {
        val seguidor = SeguidorCeldas(celdas)
        val deVuelta = Conduccion.muestrear(carretera.reversed(), 72.0, hastaM = 6000.0)

        assertTrue(deVuelta.all { seguidor.alFijar(it) == null })
    }

    @Test
    fun `sin celdas no hay nada y un id repetido no rompe`() {
        val viaje = Conduccion.muestrear(carretera, 72.0, hastaM = 500.0)
        val vacio = SeguidorCeldas(emptyList())
        assertTrue(viaje.all { vacio.alFijar(it) == null })

        val repetido = SeguidorCeldas(listOf(celdas[0], celdas[0]))
        assertEquals(
            celdas[0].id,
            viaje
                .map { repetido.alFijar(it) }
                .last()
                ?.celda
                ?.id,
        )
    }

    @Test
    fun `una celda lejos de la posicion ni se vigila`() {
        val lejos =
            CeldaRejilla(
                "es.07.ma-20.c.001",
                "Ma-20",
                SentidoCelda.CRECIENTE,
                null,
                null,
                null,
                2000.0,
                "h",
                TrazasDePrueba.enPlano(listOf(50_000.0 to 0.0, 50_000.0 to 2000.0)),
            )
        val seguidor = SeguidorCeldas(listOf(lejos, celdas[0]))
        val viaje = Conduccion.muestrear(carretera, 72.0, hastaM = 500.0)
        assertEquals(
            celdas[0].id,
            viaje
                .map { seguidor.alFijar(it) }
                .last()
                ?.celda
                ?.id,
        )
    }
}
