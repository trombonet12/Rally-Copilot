package app.trombito.rallycopilot.ui.mapa

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.testTag
import app.trombito.rallycopilot.domain.comunidad.EstadoRadio
import app.trombito.rallycopilot.domain.datos.DatosInstalados
import app.trombito.rallycopilot.domain.datos.EstadoDatosMapa
import app.trombito.rallycopilot.domain.datos.EstilosMapa
import app.trombito.rallycopilot.domain.navegacion.EstadoNavegacion
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.comunidad.AccionesRadio
import app.trombito.rallycopilot.ui.comunidad.ETIQUETA_RADIO_BOTON
import app.trombito.rallycopilot.ui.comunidad.EjemploComunidad
import app.trombito.rallycopilot.ui.comunidad.EjemploSesion
import app.trombito.rallycopilot.ui.comunidad.GrupoElegible
import app.trombito.rallycopilot.ui.comunidad.SalirJuntosUi
import app.trombito.rallycopilot.ui.copiloto.ETIQUETA_MICROFONO_BOTON
import app.trombito.rallycopilot.ui.navegacion.NavegacionEnMapa
import app.trombito.rallycopilot.ui.navegacion.NavegacionUiState
import app.trombito.rallycopilot.ui.theme.RallyCopilotTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val DENSIDAD = 2.75f
private const val DESLIZAR_PX = 300f
private const val ARRASTRE_PX = 1100f

class BotonesPorFilaTest {
    @Test
    fun `hasta cuatro botones caben en una fila y con mas se reparten en dos`() {
        assertEquals(1, botonesPorFila(1, compacto = false))
        assertEquals(3, botonesPorFila(3, compacto = false))
        assertEquals(4, botonesPorFila(4, compacto = false))
        assertEquals(3, botonesPorFila(5, compacto = false))
        assertEquals(3, botonesPorFila(6, compacto = false))
    }

    @Test
    fun `en apaisado van todos en una sola fila`() {
        assertEquals(5, botonesPorFila(5, compacto = true))
        assertEquals(1, botonesPorFila(0, compacto = true))
    }
}

/**
 * La hoja de conducción que sube (acciones y salida debajo de su fila) a 392 dp y 440 dpi (el móvil de Joan), en
 * tema oscuro y claro: se sube con el dedo hasta casi arriba del todo o tocando su asa, lo que descubre crece desde
 * la propia hoja, cada acción mide 48 dp o más, cabe en pantalla y no pisa la velocidad ni los tres botones de la
 * derecha.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w392dp-h851dp-440dpi")
class DesplegableConduccionTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()
    private val datos = EstadoDatosMapa(instalados = DatosInstalados("2026.10.1", 1_000_000, conSatelite = false))
    private val acciones = listOf(ETIQUETA_MICROFONO_BOTON, ETIQUETA_NOTAS_GRANDES_BOTON)

    private fun poner(
        oscuro: Boolean,
        conSesion: Boolean = false,
    ) {
        val sesion =
            SesionEnMapa(
                activa = EjemploSesion.activa(lider = EjemploComunidad.yo).takeIf { conSesion },
                radio = EstadoRadio(disponible = true),
                accionesRadio = AccionesRadio(),
                salirJuntos = SalirJuntosUi(grupos = listOf(GrupoElegible("g1", "Amigos"))),
            )
        banco.poner {
            RallyCopilotTheme(darkTheme = oscuro) {
                MapaScreen(
                    estado =
                        MapaUiState(
                            cargando = false,
                            datos = datos,
                            estilos = EstilosMapa("{}", null),
                            velocidadKmh = 0,
                        ),
                    vista = EstadoVistaMapa(),
                    acciones = AccionesMapa(),
                    mapa = { _, m -> Box(m.fillMaxSize().testTag("mapa-falso")) },
                    navegacion = NavegacionEnMapa(NavegacionUiState(control = EstadoNavegacion.Libre(0L, 0.0))),
                    sesion = sesion,
                )
            }
        }
    }

    private fun bounds(etiqueta: String): Rect = banco.conEtiqueta(etiqueta).boundsInRoot

    private fun asa() = banco.conEtiqueta(ETIQUETA_DESPLEGABLE_ASA)

    private fun comprobar(
        oscuro: Boolean,
        conSesion: Boolean,
    ) {
        poner(oscuro, conSesion)
        assertFalse("plegado no se ven las acciones", banco.hay(ETIQUETA_DESPLEGABLE_ACCIONES))
        assertTrue("la hoja lleva el asa", banco.hay(ETIQUETA_DESPLEGABLE_ASA))
        banco.pulsar(asa())
        // Con salida va la radio y no «Salir juntos»; sin salida, al revés.
        val esperadas = acciones + if (conSesion) ETIQUETA_RADIO_BOTON else ETIQUETA_SALIR_JUNTOS_BOTON
        val raiz = banco.raiz().boundsInRoot
        val hoja = bounds(ETIQUETA_HOJA)
        val velocidad = bounds(ETIQUETA_VELOCIDAD)
        // Con la hoja tan subida que ya no cabe, la columna de la derecha se esconde: se comprueba solo si está.
        val columna = if (banco.hay(ETIQUETA_COLUMNA_BOTONES)) bounds(ETIQUETA_COLUMNA_BOTONES) else null
        val rejilla = bounds(ETIQUETA_DESPLEGABLE_ACCIONES)
        esperadas.forEach { etiqueta ->
            val b = bounds(etiqueta)
            val nodo = banco.conEtiqueta(etiqueta)
            assertTrue("$etiqueta sin nombre", !banco.descripcion(nodo).isNullOrBlank())
            assertTrue("$etiqueta mide ${nodo.size}", b.width >= 48 * DENSIDAD - 1f && b.height >= 48 * DENSIDAD - 1f)
            assertTrue("$etiqueta sale de la pantalla: $b vs $raiz", b.left >= raiz.left && b.right <= raiz.right)
            assertTrue("$etiqueta fuera de la rejilla: $b vs $rejilla", rejilla.contains(b.center))
            assertTrue("$etiqueta fuera de la hoja: $b vs $hoja", hoja.contains(b.center))
            assertFalse("$etiqueta pisa la velocidad", b.overlaps(velocidad))
            columna?.let { assertFalse("$etiqueta pisa la columna de la derecha", b.overlaps(it)) }
        }
        val queCanta = bounds(ETIQUETA_QUE_CANTA)
        assertTrue("Qué canta va bajo las acciones: $queCanta vs $rejilla", queCanta.top >= rejilla.bottom - 1f)
        val empiezaDentro = queCanta.top >= hoja.top && queCanta.top < hoja.bottom
        assertTrue("Qué canta empieza dentro de la hoja: $queCanta vs $hoja", empiezaDentro)
        assertTrue(banco.pulsablesSinNombre().isEmpty())
        banco.pulsar(asa())
        assertFalse("tocar el asa otra vez la pliega", banco.hay(ETIQUETA_DESPLEGABLE_ACCIONES))
    }

    @Test
    fun `sin salida las acciones se ven en oscuro`() = comprobar(oscuro = true, conSesion = false)

    @Test
    fun `sin salida las acciones se ven en claro`() = comprobar(oscuro = false, conSesion = false)

    @Test
    fun `con salida las acciones y la radio se ven en oscuro`() = comprobar(oscuro = true, conSesion = true)

    @Test
    fun `con salida las acciones y la radio se ven en claro`() = comprobar(oscuro = false, conSesion = true)

    @Test
    fun `con salida plegado es solo un chip en la barrita de la hoja y sus avisos van bajo ella`() {
        poner(oscuro = true, conSesion = true)
        assertTrue(banco.hay(ETIQUETA_PANEL_SESION_CHIP))
        assertFalse("ninguna tarjeta de la salida sobre el mapa", banco.hay(ETIQUETA_PANEL_SESION))
        assertFalse(banco.hay(ETIQUETA_DESPLEGABLE_ACCIONES))
        // El chip está dentro del asa: tocarlo abre y cerrar con el asa funciona igual.
        banco.pulsar(asa())
        assertTrue(banco.hay(ETIQUETA_PANEL_SESION))
        assertTrue(banco.hay(ETIQUETA_DESPLEGABLE_ACCIONES))
        banco.pulsar(asa())
        assertFalse(banco.hay(ETIQUETA_DESPLEGABLE_ACCIONES))
        assertFalse(banco.hay(ETIQUETA_PANEL_SESION))
    }

    @Test
    fun `el asa va dentro de la hoja en su borde superior`() {
        poner(oscuro = true)
        val asa = bounds(ETIQUETA_DESPLEGABLE_ASA)
        val hoja = bounds(ETIQUETA_HOJA)
        assertTrue("el asa dentro de la hoja: $asa vs $hoja", asa.top >= hoja.top && asa.bottom <= hoja.bottom)
        assertTrue("en el borde de arriba: $asa vs $hoja", asa.top - hoja.top < 24 * DENSIDAD)
    }

    @Test
    fun `tocar el asa sube la hoja desde abajo y lo que descubre crece de ella, no aparece en medio`() {
        poner(oscuro = true, conSesion = true)
        val plegada = bounds(ETIQUETA_HOJA)
        banco.pulsar(asa())
        val subida = bounds(ETIQUETA_HOJA)
        val raiz = banco.raiz().boundsInRoot
        assertEquals("sigue pegada abajo", plegada.bottom, subida.bottom, 1f)
        assertTrue("ha subido: $subida vs $plegada", subida.top < plegada.top - 48 * DENSIDAD)
        assertTrue("a todo el ancho: $subida", subida.left <= raiz.left + 1f && subida.right >= raiz.right - 1f)
        val fila = bounds(ETIQUETA_DESPLEGABLE_ASA)
        val rejilla = bounds(ETIQUETA_DESPLEGABLE_ACCIONES)
        assertTrue("la fila de la hoja arriba y las acciones debajo: $fila vs $rejilla", rejilla.top >= fila.bottom)
        assertTrue("las acciones dentro de la hoja: $rejilla vs $subida", subida.contains(rejilla.center))
        assertTrue("el mapa sigue visible encima: $subida", subida.top > raiz.top + 48 * DENSIDAD)
    }

    @Test
    fun `la hoja sigue al dedo mientras se arrastra y se asienta en un anclaje al soltar`() {
        poner(oscuro = true, conSesion = true)
        val plegada = bounds(ETIQUETA_HOJA)
        banco.mantenerArrastre(asa(), -ARRASTRE_PX)
        val siguiendo = bounds(ETIQUETA_HOJA)
        val subido = plegada.top - siguiendo.top
        assertTrue("la hoja sube lo que el dedo (menos el umbral): $subido", subido in 0.8f * ARRASTRE_PX..ARRASTRE_PX)
        assertTrue("el contenido aparece mientras sube", banco.hay(ETIQUETA_DESPLEGABLE_ACCIONES))
        banco.soltarArrastre()
        val suelta = bounds(ETIQUETA_HOJA)
        assertTrue("se queda subida: $suelta", suelta.height > plegada.height)
        assertTrue(banco.hay(ETIQUETA_DESPLEGABLE_ACCIONES))
    }

    @Test
    fun `arrastrar hasta arriba del todo deja la hoja a mas del 85 por ciento y arrastrar abajo la pliega`() {
        poner(oscuro = true, conSesion = true)
        val raiz = banco.raiz().boundsInRoot
        val plegada = bounds(ETIQUETA_HOJA)
        banco.deslizarVertical(asa(), -raiz.height)
        val arriba = bounds(ETIQUETA_HOJA)
        assertTrue("la hoja llega arriba: ${arriba.height} de ${raiz.height}", arriba.height >= 0.85f * raiz.height)
        assertTrue("sin salirse por arriba: $arriba", arriba.top >= raiz.top - 1f)
        assertTrue(banco.hay(ETIQUETA_DESPLEGABLE_ACCIONES))
        val velocidad = bounds(ETIQUETA_VELOCIDAD)
        assertTrue("la velocidad sigue a la vista sobre la hoja: $velocidad", velocidad.top >= raiz.top - 1f)
        assertTrue("la velocidad no la tapa la hoja: $velocidad vs $arriba", velocidad.bottom <= arriba.top + 1f)
        banco.deslizarVertical(asa(), raiz.height)
        val abajo = bounds(ETIQUETA_HOJA)
        assertEquals("vuelve a plegada", plegada.height, abajo.height, 1f)
        assertFalse(banco.hay(ETIQUETA_DESPLEGABLE_ACCIONES))
    }

    @Test
    fun `una pasada larga abre la hoja y desde el contenido tambien se baja`() {
        poner(oscuro = true, conSesion = true)
        val raiz = banco.raiz().boundsInRoot
        banco.deslizarVertical(asa(), -4 * DESLIZAR_PX)
        assertTrue(banco.hay(ETIQUETA_DESPLEGABLE_ACCIONES))
        banco.deslizarVertical(banco.conEtiqueta(ETIQUETA_DESPLEGABLE_ACCIONES), raiz.height)
        assertFalse("arrastrando desde las acciones tambien se pliega", banco.hay(ETIQUETA_DESPLEGABLE_ACCIONES))
    }
}

/** Lo mismo en apaisado (851 x 392 dp a 440 dpi): la hoja queda en el lado izquierdo con ancho limitado. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w851dp-h392dp-land-440dpi")
class DesplegableConduccionApaisadoTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()
    private val datos = EstadoDatosMapa(instalados = DatosInstalados("2026.10.1", 1_000_000, conSatelite = false))

    private fun poner() {
        val sesion =
            SesionEnMapa(
                activa = EjemploSesion.activa(lider = EjemploComunidad.yo),
                radio = EstadoRadio(disponible = true),
            )
        banco.poner {
            RallyCopilotTheme(darkTheme = true) {
                MapaScreen(
                    estado =
                        MapaUiState(
                            cargando = false,
                            datos = datos,
                            estilos = EstilosMapa("{}", null),
                            velocidadKmh = 0,
                        ),
                    vista = EstadoVistaMapa(),
                    acciones = AccionesMapa(),
                    mapa = { _, m -> Box(m.fillMaxSize().testTag("mapa-falso")) },
                    navegacion = NavegacionEnMapa(NavegacionUiState(control = EstadoNavegacion.Libre(0L, 0.0))),
                    sesion = sesion,
                )
            }
        }
    }

    @Test
    fun `en apaisado la hoja sube por la izquierda hasta arriba, con la velocidad sobre ella`() {
        poner()
        val raiz = banco.raiz().boundsInRoot
        val plegada = banco.conEtiqueta(ETIQUETA_HOJA).boundsInRoot
        banco.deslizarVertical(banco.conEtiqueta(ETIQUETA_DESPLEGABLE_ASA), -raiz.height)
        val arriba = banco.conEtiqueta(ETIQUETA_HOJA).boundsInRoot
        val velocidad = banco.conEtiqueta(ETIQUETA_VELOCIDAD).boundsInRoot
        assertTrue("sube bastante: ${arriba.height} de ${raiz.height}", arriba.height >= 0.7f * raiz.height)
        assertTrue("sin salirse por arriba: $arriba", arriba.top >= raiz.top - 1f)
        assertEquals("ancho limitado, como plegada", plegada.width, arriba.width, 1f)
        assertTrue("en el lado izquierdo: $arriba", arriba.right <= raiz.width / 2f)
        assertTrue("la velocidad sobre la hoja: $velocidad vs $arriba", velocidad.bottom <= arriba.top + 1f)
        assertTrue(banco.hay(ETIQUETA_DESPLEGABLE_ACCIONES))
        banco.deslizarVertical(banco.conEtiqueta(ETIQUETA_DESPLEGABLE_ASA), raiz.height)
        assertFalse(banco.hay(ETIQUETA_DESPLEGABLE_ACCIONES))
    }
}
