package app.trombito.rallycopilot.ui.mapa

import app.trombito.rallycopilot.domain.navegacion.Destino
import app.trombito.rallycopilot.domain.navegacion.EstadoNavegacion
import app.trombito.rallycopilot.domain.ruta.PerfilRuta
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.ruta.Ruta
import app.trombito.rallycopilot.motor.velocidad.Fijacion
import app.trombito.rallycopilot.ui.navegacion.NavegacionUiState
import app.trombito.rallycopilot.ui.navegacion.OpcionRuta
import app.trombito.rallycopilot.ui.navegacion.VistaPrevia
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** De la navegación a lo que necesita la animación «buscando camino»: cuándo se busca, con qué y hacia dónde. */
class SituacionBusquedaTest {
    private val origen = PuntoGeo(39.60, 2.90)
    private val destino = Destino("Sóller", PuntoGeo(39.77, 2.71))
    private val posicion = Fijacion(origen, 1_000L, 10.0, 45.0, 5.0)
    private val ruta =
        Ruta(listOf(origen, destino.punto), emptyList(), longitudM = 25_000.0, tiempoS = 1_800.0)

    @Test
    fun `parado sin nada abierto no hay busqueda ni camino probable`() {
        val situacion = situacionBusqueda(NavegacionUiState(), posicion)
        assertFalse(situacion.buscable)
        assertFalse(situacion.libre)
        assertTrue(situacion.candidatas.isEmpty())
    }

    @Test
    fun `la vista previa con rutas cargando busca desde la posicion hacia el destino`() {
        val estado = NavegacionUiState(vistaPrevia = VistaPrevia(destino))
        val situacion = situacionBusqueda(estado, posicion)
        assertTrue(situacion.calculando)
        assertTrue(situacion.buscable)
        assertTrue(situacion.animable)
        assertEquals(origen, situacion.origen)
        assertEquals(destino.punto, situacion.destino)
    }

    @Test
    fun `sin posicion GPS la vista previa no busca`() {
        val estado = NavegacionUiState(vistaPrevia = VistaPrevia(destino, sinPosicion = true))
        assertFalse(situacionBusqueda(estado, null).buscable)
    }

    @Test
    fun `con las rutas listas salen como candidatas y la elegida es la del perfil`() {
        val opciones = PerfilRuta.entries.associateWith { OpcionRuta.Lista(ruta) as OpcionRuta }
        val estado = NavegacionUiState(vistaPrevia = VistaPrevia(destino, opciones = opciones))
        val situacion = situacionBusqueda(estado, posicion)
        assertFalse(situacion.calculando)
        assertTrue(situacion.candidatas.isNotEmpty())
        assertEquals(TipoCandidata.RAPIDA, situacion.candidatas.first().tipo)
        assertEquals(situacion.candidatas.first().id, situacion.elegida)
    }

    @Test
    fun `en libre solo hay camino probable con la posicion y el rumbo`() {
        val estado = NavegacionUiState(control = EstadoNavegacion.Libre(desdeMs = 0L, distanciaM = 0.0))
        val situacion = situacionBusqueda(estado, posicion)
        assertTrue(situacion.libre)
        assertEquals(origen, situacion.origen)
        assertEquals(45.0, situacion.rumbo)
        assertFalse(situacion.buscable)
        assertNull(situacionBusqueda(estado, null).origen)
    }

    private fun guiando(recalculando: Boolean) =
        NavegacionUiState(
            control = EstadoNavegacion.Guiando(destino, PerfilRuta.MAS_RAPIDA, ruta, null, recalculando),
        )

    @Test
    fun `guiando solo se busca al recalcular`() {
        val recalculando = situacionBusqueda(guiando(recalculando = true), posicion)
        assertTrue(recalculando.buscable)
        assertEquals(destino.punto, recalculando.destino)

        val normal = situacionBusqueda(guiando(recalculando = false), posicion)
        assertFalse(normal.calculando)
        assertEquals(listOf(ID_CANDIDATA_RECALCULADA), normal.candidatas.map { it.id })
        assertEquals(ID_CANDIDATA_RECALCULADA, normal.elegida)
    }

    @Test
    fun `solo la vista previa es animable y el recalculo en marcha no`() {
        assertFalse(situacionBusqueda(guiando(recalculando = true), posicion).animable)
        assertFalse(situacionBusqueda(guiando(recalculando = false), posicion).animable)
        assertFalse(situacionBusqueda(NavegacionUiState(), posicion).animable)
    }
}
