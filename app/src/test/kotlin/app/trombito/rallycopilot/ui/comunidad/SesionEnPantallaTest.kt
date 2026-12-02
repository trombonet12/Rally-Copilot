package app.trombito.rallycopilot.ui.comunidad

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.theme.RallyCopilotTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class SesionEnPantallaTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()

    private val ofrecida = ConvocatoriaUi(EjemploSesion.convocatoria(conRuta = true), "Amigos")

    private fun poner(
        estado: SesionGlobalUi,
        enMapa: Boolean = false,
        acciones: AccionesConvocatoria = AccionesConvocatoria(),
    ) = banco.poner {
        RallyCopilotTheme(darkTheme = true) {
            Box(Modifier.fillMaxSize()) { SesionEnPantalla(estado, enMapa, acciones) }
        }
    }

    @Test
    fun `sin salida ni convocatoria no pinta nada`() {
        poner(SesionGlobalUi())
        assertFalse(banco.hay(ETIQUETA_SESION_INDICADOR))
        assertFalse(banco.hay(ETIQUETA_SESION_CONVOCATORIA))
    }

    @Test
    fun `mientras se comparte, el indicador dice con quien y se lee entero`() {
        poner(SesionGlobalUi(grupoNombre = "Amigos"))
        val indicador = banco.conEtiqueta(ETIQUETA_SESION_INDICADOR)
        assertEquals("Compartiendo posición con Amigos", banco.descripcion(indicador))
    }

    @Test
    fun `en el mapa el indicador lo lleva el panel y aqui se omite`() {
        poner(SesionGlobalUi(grupoNombre = "Amigos"), enMapa = true)
        assertFalse(banco.hay(ETIQUETA_SESION_INDICADOR))
    }

    @Test
    fun `la convocatoria nombra a quien sale y al grupo y se une con un toque`() {
        var unidos = 0
        poner(SesionGlobalUi(convocatoria = ofrecida), acciones = AccionesConvocatoria(onUnirme = { unidos++ }))
        val tarjeta = banco.conEtiqueta(ETIQUETA_SESION_CONVOCATORIA)
        assertEquals(
            "Ana quiere salir con Amigos. Puedes unirte o dejarlo para luego.",
            banco.descripcion(tarjeta),
        )
        assertTrue(banco.textos(tarjeta).contains("Ana sale con Amigos"))
        assertTrue(banco.textos(tarjeta).any { it.contains("Va con ruta guiada y será el líder.") })
        banco.pulsar(banco.conEtiqueta(ETIQUETA_SESION_UNIRME))
        assertEquals(1, unidos)
    }

    @Test
    fun `ahora no la deja para luego`() {
        var descartadas = 0
        poner(SesionGlobalUi(convocatoria = ofrecida), acciones = AccionesConvocatoria(onAhoraNo = { descartadas++ }))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_SESION_AHORA_NO))
        assertEquals(1, descartadas)
    }

    @Test
    fun `uniendose se bloquean los botones y un fallo se dice`() {
        poner(SesionGlobalUi(convocatoria = ofrecida, uniendo = true, fallo = true))
        assertFalse(banco.estaHabilitado(banco.conEtiqueta(ETIQUETA_SESION_UNIRME)))
        assertFalse(banco.estaHabilitado(banco.conEtiqueta(ETIQUETA_SESION_AHORA_NO)))
        assertTrue(banco.hay(ETIQUETA_SESION_FALLO))
    }

    @Test
    fun `los botones de la convocatoria son de al menos 48 dp y todos tienen nombre`() {
        poner(SesionGlobalUi(grupoNombre = "Amigos", convocatoria = ofrecida), enMapa = false)
        assertTrue(banco.pulsablesSinNombre().isEmpty())
        listOf(ETIQUETA_SESION_UNIRME, ETIQUETA_SESION_AHORA_NO).forEach {
            assertTrue("$it >= 48 dp", banco.conEtiqueta(it).size.height >= 48 * 3)
        }
    }
}
