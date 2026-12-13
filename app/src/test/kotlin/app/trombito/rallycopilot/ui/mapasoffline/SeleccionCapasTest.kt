package app.trombito.rallycopilot.ui.mapasoffline

import app.trombito.rallycopilot.motor.region.CapasRegion
import app.trombito.rallycopilot.motor.region.NivelSatelite
import app.trombito.rallycopilot.ui.comun.regionCuadrada
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val MB = 1024L * 1024L

/** Qué se baja, cuánto pesa y cuándo se pide confirmar según las capas elegidas (sin Compose). */
class SeleccionCapasTest {
    private val tamanos = mapOf(NivelSatelite.GENERAL to 400 * MB, NivelSatelite.DETALLADO to 3_000 * MB)

    private val nueva =
        regionCuadrada("es-ar", "Aragón", 40.0, -2.0, bytes = 300 * MB, bytesRelieve = 50 * MB, bytesSatelite = tamanos)

    private val instalada = nueva.copy(instalada = true)

    @Test
    fun `sin capas es la descarga de siempre`() {
        val vacia = SeleccionCapas()

        assertTrue(vacia.vacia)
        assertEquals(CapasRegion(), vacia.aCapas())
        assertEquals(300 * MB, nueva.bytesADescargar(vacia))
        assertEquals(0L, nueva.bytesExtra(vacia))
        assertFalse(nueva.pideConfirmar(vacia))
    }

    @Test
    fun `los tamanos suman mapas y vias mas las capas elegidas`() {
        val relieve = SeleccionCapas(relieve = true)
        val todo = SeleccionCapas(relieve = true, satelite = NivelSatelite.DETALLADO)

        assertEquals(350 * MB, nueva.bytesADescargar(relieve))
        assertEquals(300 * MB + 50 * MB + 3_000 * MB, nueva.bytesADescargar(todo))
        assertEquals(3_050 * MB, nueva.bytesExtra(todo))
        assertEquals(CapasRegion(true, NivelSatelite.DETALLADO), todo.aCapas())
        assertFalse(todo.vacia)
    }

    @Test
    fun `una comunidad instalada solo cuenta lo que se anade`() {
        val general = SeleccionCapas(satelite = NivelSatelite.GENERAL)

        assertEquals(400 * MB, instalada.bytesADescargar(general))
        assertEquals(400 * MB + 50 * MB, instalada.bytesADescargar(SeleccionCapas(true, NivelSatelite.GENERAL)))
        assertEquals(0L, instalada.bytesADescargar(SeleccionCapas()))
        assertFalse(instalada.hayQueDescargar(SeleccionCapas()))
        assertTrue(instalada.hayQueDescargar(general))
    }

    @Test
    fun `una actualizacion cuenta los datos aunque no se elija nada`() {
        val conCambios = instalada.copy(actualizable = true)

        assertTrue(conCambios.hayQueDescargar(SeleccionCapas()))
        assertEquals(300 * MB, conCambios.bytesADescargar(SeleccionCapas()))
    }

    @Test
    fun `lo ya instalado no se cuenta otra vez`() {
        val conTodo =
            instalada.copy(
                relieveInstalado = true,
                sateliteInstalado = NivelSatelite.GENERAL,
                bytesSatelite = mapOf(NivelSatelite.GENERAL to 0L, NivelSatelite.DETALLADO to 2_600 * MB),
            )

        assertFalse(conTodo.pideRelieve(SeleccionCapas(relieve = true)))
        assertFalse(conTodo.pideSatelite(SeleccionCapas(satelite = NivelSatelite.GENERAL)))
        assertTrue(conTodo.pideSatelite(SeleccionCapas(satelite = NivelSatelite.DETALLADO)))
        assertEquals(2_600 * MB, conTodo.bytesADescargar(SeleccionCapas(true, NivelSatelite.DETALLADO)))
        assertFalse(conTodo.hayQueDescargar(SeleccionCapas(true, NivelSatelite.GENERAL)))
    }

    @Test
    fun `sin relieve publicado el relieve elegido no cuenta`() {
        val sinRelieve = nueva.copy(bytesRelieve = 0L)

        assertFalse(sinRelieve.pideRelieve(SeleccionCapas(relieve = true)))
        assertEquals(300 * MB, sinRelieve.bytesADescargar(SeleccionCapas(relieve = true)))
    }

    @Test
    fun `los niveles ofrecidos son los que mejoran lo instalado`() {
        assertEquals(
            listOf(NivelSatelite.NINGUNO, NivelSatelite.GENERAL, NivelSatelite.DETALLADO),
            nueva.nivelesOfrecidos(),
        )
        assertEquals(
            listOf(NivelSatelite.NINGUNO, NivelSatelite.DETALLADO),
            nueva.copy(sateliteInstalado = NivelSatelite.GENERAL).nivelesOfrecidos(),
        )
        assertEquals(
            listOf(NivelSatelite.NINGUNO),
            nueva.copy(sateliteInstalado = NivelSatelite.DETALLADO).nivelesOfrecidos(),
        )
    }

    @Test
    fun `el satelite cabe si su tamano no pasa del espacio disponible`() {
        val general = SeleccionCapas(satelite = NivelSatelite.GENERAL)
        val detallado = SeleccionCapas(satelite = NivelSatelite.DETALLADO)

        assertTrue(nueva.cabeSatelite(general, 400 * MB))
        assertFalse(nueva.cabeSatelite(general, 400 * MB - 1))
        assertFalse(nueva.cabeSatelite(detallado, 1_000 * MB))
        assertTrue("sin satélite siempre cabe", nueva.cabeSatelite(SeleccionCapas(relieve = true), 0L))
    }

    @Test
    fun `solo las capas extra grandes piden confirmar`() {
        assertFalse("el relieve de 50 MB no", nueva.pideConfirmar(SeleccionCapas(relieve = true)))
        assertTrue(nueva.pideConfirmar(SeleccionCapas(satelite = NivelSatelite.GENERAL)))
        assertFalse("los mapas y vías solos tampoco", nueva.pideConfirmar(SeleccionCapas()))
        val casiGrande = nueva.copy(bytesRelieve = UMBRAL_CONFIRMAR_BYTES - 1)
        assertFalse(casiGrande.pideConfirmar(SeleccionCapas(relieve = true)))
        assertTrue(casiGrande.copy(bytesRelieve = UMBRAL_CONFIRMAR_BYTES).pideConfirmar(SeleccionCapas(relieve = true)))
    }
}
