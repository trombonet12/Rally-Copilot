package app.trombito.rallycopilot.motor.busqueda

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MunicipiosTest {
    private val bizkaia = Municipios(listOf("Bilbao", "Getxo", "Donostia"), mapOf("San Sebastián" to "Donostia"))

    @Test
    fun `Mallorca sigue siendo el conjunto por defecto`() {
        val direccion = LectorDireccion.leer("Carrer Major, 3, 07460 Pollensa")
        assertEquals("Pollença", direccion.municipio)
        assertEquals(direccion, LectorDireccion.leer("Carrer Major, 3, 07460 Pollensa", Municipios.MALLORCA))
        assertEquals("Palma", Municipios.MALLORCA.oficial("palma de mallorca"))
    }

    @Test
    fun `otro conjunto reconoce sus municipios y no los de Mallorca`() {
        assertEquals("Bilbao", LectorDireccion.leer("Gran Via, 1, 48001 Bilbao, Bizkaia", bizkaia).municipio)
        assertEquals("Donostia", LectorDireccion.leer("Calle Mayor, San Sebastián", bizkaia).municipio)
        assertNull(LectorDireccion.leer("Carrer Colom, 5, 07001 Palma", bizkaia).municipio)
    }

    @Test
    fun `la cola de la consulta se limpia con el conjunto pedido`() {
        val palabras = listOf("gran", "via", "5", "bilbao")
        assertEquals(listOf("gran", "via", "bilbao"), LimpiezaConsulta.sinDatosDePortal(palabras, bizkaia))
        // Con el conjunto de Mallorca «bilbao» no es municipio: solo se recorta el final numérico, que aquí no hay.
        assertEquals(palabras, LimpiezaConsulta.sinDatosDePortal(palabras))
    }

    @Test
    fun `las consultas usan el conjunto indicado`() {
        val consultas = ConsultaBusqueda.intentos("Gran Via, 1, 48001 Bilbao", bizkaia)
        assertEquals(listOf("gran", "via", "bilbao"), consultas.first().palabras.map { it.escrita })
    }
}
