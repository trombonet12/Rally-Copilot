package app.trombito.rallycopilot.ui.ajustes

import app.trombito.rallycopilot.domain.repeticion.ZonaPrivadaGuardada
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.repeticion.textosCortados
import app.trombito.rallycopilot.ui.theme.RallyCopilotTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val DENSIDAD = 2.75f
private val TEMAS = listOf(true, false)

/**
 * Las pantallas nuevas de Ajustes de la repetición a 392 dp y 440 dpi, en tema oscuro y claro: Zonas privadas (lista,
 * sugerencias, formulario) y la sección de música de Acerca de, sin textos cortados y con objetivos de 48 dp.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w392dp-h2400dp-440dpi")
class AjustesRepeticionPantallasTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()

    private val casa = ZonaPrivadaGuardada("z1", "Casa de Joan", 39.5712, 2.6502, 300, semilla = 1L)
    private val trabajo = ZonaPrivadaGuardada("z2", "Trabajo", 39.6, 2.7, 500, semilla = 2L)

    private fun ponerZonas(
        estado: ZonasPrivadasUiState,
        onGuardar: (BorradorZona) -> ErrorZona? = { null },
        onBorrar: (String) -> Unit = {},
        oscuro: Boolean = true,
    ) = banco.poner {
        RallyCopilotTheme(darkTheme = oscuro) { ZonasPrivadasScreen(estado, {}, onGuardar, onBorrar) }
    }

    /** Un `onGuardar` que apunta cada borrador y acepta (sin error). */
    private fun anotando(guardadas: MutableList<BorradorZona>): (BorradorZona) -> ErrorZona? =
        { borrador ->
            guardadas += borrador
            null
        }

    private fun sinCortes(contexto: String) {
        val cortados = banco.textosCortados()
        assertTrue("texto cortado ($contexto): $cortados", cortados.isEmpty())
        val sinNombre = banco.pulsablesSinNombre()
        assertTrue("sin nombre ($contexto): $sinNombre", sinNombre.isEmpty())
        val pequenos = banco.nodos().filter { banco.esPulsable(it) && it.size.height < 48 * DENSIDAD - 1f }
        assertTrue("objetivos de menos de 48 dp ($contexto): ${pequenos.map { banco.textos(it) }}", pequenos.isEmpty())
    }

    // Zonas privadas

    @Test
    fun `sin zonas enseña el vacio y Añadir zona`() {
        ponerZonas(ZonasPrivadasUiState())
        assertTrue(banco.hay(ETIQUETA_ZONAS_VACIO))
        assertTrue(banco.todosLosTextos().contains("Sin zonas privadas"))
        assertTrue(banco.hay(ETIQUETA_ZONAS_ANADIR))
    }

    @Test
    fun `las zonas salen con nombre, radio y centro y se pueden borrar`() {
        val borradas = mutableListOf<String>()
        ponerZonas(ZonasPrivadasUiState(zonas = listOf(casa, trabajo)), onBorrar = { borradas += it })
        assertFalse(banco.hay(ETIQUETA_ZONAS_VACIO))
        val fila = banco.textos(banco.conEtiqueta(ETIQUETA_ZONA_PREFIJO + "z1"))
        assertTrue("Casa de Joan" in fila)
        assertTrue("300 m · 39,571, 2,650" in fila)
        assertTrue(banco.hay(ETIQUETA_ZONA_EDITAR_PREFIJO + "z2"))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_ZONA_BORRAR_PREFIJO + "z2"))
        assertEquals(listOf("z2"), borradas)
    }

    @Test
    fun `casa y trabajo se ofrecen como sugerencia sin activarse`() {
        val sugerencias =
            listOf(
                SugerenciaZona(TipoSugerencia.CASA, PuntoGeo(39.5712, 2.6502)),
                SugerenciaZona(TipoSugerencia.TRABAJO, PuntoGeo(39.6, 2.7)),
            )
        val guardadas = mutableListOf<BorradorZona>()
        ponerZonas(ZonasPrivadasUiState(sugerencias = sugerencias), onGuardar = anotando(guardadas))
        assertTrue(banco.hay(ETIQUETA_ZONAS_SUGERENCIA_PREFIJO + ID_ZONA_CASA))
        assertTrue(banco.hay(ETIQUETA_ZONAS_SUGERENCIA_PREFIJO + ID_ZONA_TRABAJO))
        // Elegirla solo abre el formulario: no guarda nada hasta confirmar.
        banco.pulsar(banco.conEtiqueta(ETIQUETA_ZONAS_SUGERENCIA_PREFIJO + ID_ZONA_CASA))
        assertTrue(banco.hay(ETIQUETA_ZONAS_DIALOGO_GUARDAR))
        assertTrue(guardadas.isEmpty())
        banco.pulsar(banco.conEtiqueta(ETIQUETA_ZONAS_DIALOGO_GUARDAR))
        assertEquals(1, guardadas.size)
        assertEquals(ID_ZONA_CASA, guardadas.single().id)
        assertEquals("Casa", guardadas.single().nombre)
        assertFalse(banco.hay(ETIQUETA_ZONAS_DIALOGO_GUARDAR))
    }

    @Test
    fun `el formulario enseña el error y no se cierra hasta que es valido`() {
        var respuesta: ErrorZona? = ErrorZona.NOMBRE
        ponerZonas(ZonasPrivadasUiState(), onGuardar = { respuesta })
        banco.pulsar(banco.conEtiqueta(ETIQUETA_ZONAS_ANADIR))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_ZONAS_DIALOGO_GUARDAR))
        assertTrue(banco.todosLosTextos().contains("Pon un nombre"))
        respuesta = ErrorZona.COORDENADAS
        banco.pulsar(banco.conEtiqueta(ETIQUETA_ZONAS_DIALOGO_GUARDAR))
        assertTrue(banco.todosLosTextos().contains("Coordenadas no válidas"))
        respuesta = null
        banco.pulsar(banco.conEtiqueta(ETIQUETA_ZONAS_DIALOGO_GUARDAR))
        assertFalse(banco.hay(ETIQUETA_ZONAS_DIALOGO_GUARDAR))
    }

    @Test
    fun `cancelar el formulario lo cierra sin guardar`() {
        val guardadas = mutableListOf<BorradorZona>()
        ponerZonas(ZonasPrivadasUiState(), onGuardar = anotando(guardadas))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_ZONAS_ANADIR))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_ZONAS_DIALOGO_CANCELAR))
        assertFalse(banco.hay(ETIQUETA_ZONAS_DIALOGO_GUARDAR))
        assertTrue(guardadas.isEmpty())
    }

    @Test
    fun `a 440 dpi zonas privadas no corta texto en tema oscuro ni claro`() {
        val sugerencias = listOf(SugerenciaZona(TipoSugerencia.TRABAJO, PuntoGeo(39.6, 2.7)))
        TEMAS.forEach { oscuro ->
            ponerZonas(ZonasPrivadasUiState(), oscuro = oscuro)
            sinCortes("vacío, oscuro=$oscuro")
            ponerZonas(ZonasPrivadasUiState(listOf(casa, trabajo), sugerencias), oscuro = oscuro)
            sinCortes("lista, oscuro=$oscuro")
            banco.pulsar(banco.conEtiqueta(ETIQUETA_ZONAS_ANADIR))
            sinCortes("formulario, oscuro=$oscuro")
        }
    }

    // Acerca de: música

    @Test
    fun `Acerca de lista las seis pistas con titulo, atribucion CC BY y enlace`() {
        banco.poner { RallyCopilotTheme { AcercaDeScreen(version = "2.6.0", onVolver = {}) } }
        assertTrue(banco.hay(ETIQUETA_ACERCA_MUSICA))
        val licencia =
            "Licensed under Creative Commons: By Attribution 4.0 License http://creativecommons.org/licenses/by/4.0/"
        // El enlace se enseña solo con el sitio (la dirección entera se partiría); al tocarlo se abre la completa.
        val macleod =
            listOf(
                "Exhilarate" to "USUAN1300028",
                "Ready Aim Fire" to "USUAN1500002",
                "Blown Away" to "USUAN1200100",
                "Eighties Action" to "USUAN1100243",
                "Neolith" to "USUAN1100140",
            ).map { (titulo, _) ->
                listOf(titulo, "\"$titulo\" Kevin MacLeod (incompetech.com) $licencia", "incompetech.com")
            }
        val skiff =
            listOf(
                "Arpanauts",
                "Music: Eric Skiff - Arpanauts - Resistor Anthems - Available at http://EricSkiff.com/music",
                "ericskiff.com",
            )
        val esperadas = macleod + listOf(skiff)
        esperadas.forEachIndexed { indice, datos ->
            val textos = banco.textos(banco.conEtiqueta(ETIQUETA_ACERCA_PISTA_PREFIJO + indice))
            assertTrue("pista $indice: $textos", textos.containsAll(datos))
        }
        assertTrue(banco.todosLosTextos().contains("Música de la repetición"))
    }

    @Test
    fun `tocar una pista no rompe aunque no haya navegador`() {
        banco.poner { RallyCopilotTheme { AcercaDeScreen(version = "2.4.0", onVolver = {}) } }
        banco.pulsar(banco.conEtiqueta(ETIQUETA_ACERCA_PISTA_PREFIJO + 0))
        assertTrue(banco.hay(ETIQUETA_ACERCA_MUSICA))
    }

    @Test
    fun `a 440 dpi la musica de Acerca de no corta texto en tema oscuro ni claro`() {
        TEMAS.forEach { oscuro ->
            banco.poner { RallyCopilotTheme(darkTheme = oscuro) { AcercaDeScreen(version = "2.4.0", onVolver = {}) } }
            sinCortes("acerca de, oscuro=$oscuro")
        }
    }
}
