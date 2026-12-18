package app.trombito.rallycopilot.ui.mapa

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import app.trombito.rallycopilot.domain.datos.DatosInstalados
import app.trombito.rallycopilot.domain.datos.EstadoDatosMapa
import app.trombito.rallycopilot.domain.datos.EstilosMapa
import app.trombito.rallycopilot.domain.navegacion.EstadoNavegacion
import app.trombito.rallycopilot.domain.voz.VozCopiloto
import app.trombito.rallycopilot.motor.voz.ModoCopiloto
import app.trombito.rallycopilot.ui.ajustes.ETIQUETA_NOTAS_SIMPLIFICADAS
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.copiloto.AccionesCopiloto
import app.trombito.rallycopilot.ui.copiloto.CopilotoEnMapa
import app.trombito.rallycopilot.ui.copiloto.CopilotoUiState
import app.trombito.rallycopilot.ui.copiloto.ETIQUETA_AVISAR_INCIDENCIAS
import app.trombito.rallycopilot.ui.copiloto.ETIQUETA_AVISAR_RADARES
import app.trombito.rallycopilot.ui.copiloto.ETIQUETA_AVISAR_VELOCIDAD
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

private const val ETIQUETA_MAPA_FALSO = "mapa-falso"
private const val ETIQUETA_SILENCIO_ANTIGUA = "copiloto-silencio-boton"
private const val LADO_MINIMO_DP = 48

/**
 * La sección «Qué canta» de la hoja de conducción subida: sin botón de silencio (es un modo del casco) y con los
 * interruptores de lo que dice el copiloto, que se ven al subir la hoja y llaman a su acción al tocarlos.
 */
abstract class QueCantaEnLaHojaBase {
    @get:Rule val limpieza = LimpiezaCompose()

    protected val banco = BancoCompose()
    private val inicial = CopilotoUiState(cargado = true, voz = VozCopiloto.DAVEFX, modo = ModoCopiloto.SOLO_NOTAS)
    protected var copiloto by mutableStateOf(inicial)

    private val datos = EstadoDatosMapa(instalados = DatosInstalados("2026.10.1", 1_000_000, conSatelite = false))

    private val acciones =
        AccionesCopiloto(
            onNotasSimplificadas = { copiloto = copiloto.copy(notasSimplificadas = it) },
            onAvisarCruces = { copiloto = copiloto.copy(avisarCruces = it) },
            onAvisarPuentes = { copiloto = copiloto.copy(avisarPuentes = it) },
            onAvisarResaltos = { copiloto = copiloto.copy(avisarResaltos = it) },
            onAvisarRasantes = { copiloto = copiloto.copy(avisarRasantes = it) },
            onAvisarSalidasAutopista = { copiloto = copiloto.copy(avisarSalidasAutopista = it) },
            onAvisarRotondas = { copiloto = copiloto.copy(avisarRotondas = it) },
            onAvisarRadares = { copiloto = copiloto.copy(avisarRadares = it) },
            onAvisarIncidencias = { copiloto = copiloto.copy(avisarIncidencias = it) },
            onAvisarVelocidad = { copiloto = copiloto.copy(avisarVelocidad = it) },
        )

    /** Los nueve interruptores de iconos (seis indicaciones y tres avisos por voz) y lo que valen ahora. */
    protected val interruptores: Map<String, () -> Boolean> =
        mapOf(
            ETIQUETA_AVISAR_CRUCES to { copiloto.avisarCruces },
            ETIQUETA_AVISAR_PUENTES to { copiloto.avisarPuentes },
            ETIQUETA_AVISAR_RESALTOS to { copiloto.avisarResaltos },
            ETIQUETA_AVISAR_RASANTES to { copiloto.avisarRasantes },
            ETIQUETA_AVISAR_SALIDAS_AUTOPISTA to { copiloto.avisarSalidasAutopista },
            ETIQUETA_AVISAR_ROTONDAS to { copiloto.avisarRotondas },
            ETIQUETA_AVISAR_RADARES to { copiloto.avisarRadares },
            ETIQUETA_AVISAR_INCIDENCIAS to { copiloto.avisarIncidencias },
            ETIQUETA_AVISAR_VELOCIDAD to { copiloto.avisarVelocidad },
        )

    protected fun poner(oscuro: Boolean = true) {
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
                    mapa = { _, m -> Box(m.fillMaxSize().testTag(ETIQUETA_MAPA_FALSO)) },
                    navegacion = NavegacionEnMapa(NavegacionUiState(control = EstadoNavegacion.Libre(0L, 0.0))),
                    copiloto = CopilotoEnMapa(copiloto, acciones),
                )
            }
        }
    }

    protected fun bounds(etiqueta: String): Rect = banco.conEtiqueta(etiqueta).boundsInRoot

    /** Sube la hoja tocando su asa. */
    protected fun abrirHoja() = banco.pulsar(banco.conEtiqueta(ETIQUETA_DESPLEGABLE_ASA))

    protected fun valores(): Map<String, Boolean> = interruptores.mapValues { (_, valor) -> valor() }
}

/** A 392 dp y 440 dpi (el móvil de Joan), en tema oscuro y claro. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w392dp-h851dp-440dpi")
class QueCantaEnLaHojaTest : QueCantaEnLaHojaBase() {
    private fun comprobarSeccion(oscuro: Boolean) {
        poner(oscuro)
        assertFalse("plegada no hay sección", banco.hay(ETIQUETA_QUE_CANTA))
        assertTrue("el micrófono va en la fila de la hoja plegada", banco.hay(ETIQUETA_MICROFONO_BOTON))
        abrirHoja()
        assertFalse("el silencio ya no es un botón de la hoja", banco.hay(ETIQUETA_SILENCIO_ANTIGUA))
        assertTrue("sí están las notas grandes", banco.hay(ETIQUETA_NOTAS_GRANDES_BOTON))
        val microfono = bounds(ETIQUETA_MICROFONO_BOTON).center
        val zonaAcciones = bounds(ETIQUETA_DESPLEGABLE_ACCIONES)
        assertFalse("el micrófono ya no está en las acciones", zonaAcciones.contains(microfono))
        assertTrue(banco.hay(ETIQUETA_QUE_CANTA))
        assertTrue("el rótulo", "Qué canta" in banco.textos(banco.conEtiqueta(ETIQUETA_QUE_CANTA)))
        val raiz = banco.raiz().boundsInRoot
        val hoja = bounds(ETIQUETA_HOJA)
        val rejilla = bounds(ETIQUETA_DESPLEGABLE_ACCIONES)
        val seccion = bounds(ETIQUETA_QUE_CANTA)
        assertTrue("bajo las acciones: $seccion vs $rejilla", seccion.top >= rejilla.bottom - 1f)
        assertTrue("empieza dentro de la hoja: $seccion vs $hoja", seccion.top < hoja.bottom)
        // El desplegable se desplaza dentro de la hoja: lo que no se ve de entrada se comprueba tras bajar.
        var pendientes = (interruptores.keys + ETIQUETA_NOTAS_SIMPLIFICADAS).toList()
        repeat(2) {
            pendientes =
                pendientes.filter { etiqueta ->
                    assertTrue("falta $etiqueta", banco.hay(etiqueta))
                    val b = bounds(etiqueta)
                    val enAncho = b.left >= raiz.left && b.right <= raiz.right
                    assertTrue("$etiqueta sale de la pantalla: $b vs $raiz", enAncho)
                    !hoja.contains(b.center)
                }
            if (pendientes.isNotEmpty()) banco.desplazarAlFinal()
        }
        assertTrue("fuera de la hoja incluso desplazando: $pendientes", pendientes.isEmpty())
        interruptores.keys.forEach { etiqueta ->
            val nodo = banco.conEtiqueta(etiqueta)
            val minimo = LADO_MINIMO_DP * DENSIDAD_440
            assertTrue("$etiqueta mide ${nodo.size}", nodo.size.width >= minimo - 1f && nodo.size.height >= minimo - 1f)
            assertTrue("$etiqueta sin nombre", !banco.descripcion(nodo).isNullOrBlank())
        }
        assertTrue(banco.pulsablesSinNombre().isEmpty())
    }

    @Test
    fun `la hoja subida no tiene silencio y si Que canta con sus interruptores en oscuro`() = comprobarSeccion(true)

    @Test
    fun `la hoja subida no tiene silencio y si Que canta con sus interruptores en claro`() = comprobarSeccion(false)

    @Test
    fun `cada interruptor llama a su accion, cambia solo el suyo y se puede volver a tocar`() {
        poner()
        abrirHoja()
        interruptores.forEach { (etiqueta, valor) ->
            val antes = valores()
            banco.pulsar(banco.conEtiqueta(etiqueta))
            assertEquals("$etiqueta cambia", !antes.getValue(etiqueta), valor())
            assertEquals(
                "$etiqueta no toca a los demás",
                antes - etiqueta,
                valores() - etiqueta,
            )
            banco.pulsar(banco.conEtiqueta(etiqueta))
            assertEquals("$etiqueta vuelve", antes, valores())
        }
        assertTrue("la hoja sigue subida", banco.hay(ETIQUETA_QUE_CANTA))
    }

    @Test
    fun `las notas simples tambien se cambian desde la hoja`() {
        poner()
        abrirHoja()
        assertFalse(copiloto.notasSimplificadas)
        banco.pulsar(banco.conEtiqueta(ETIQUETA_NOTAS_SIMPLIFICADAS).children.first { banco.esPulsable(it) })
        assertTrue(copiloto.notasSimplificadas)
        banco.pulsar(banco.conEtiqueta(ETIQUETA_NOTAS_SIMPLIFICADAS).children.first { banco.esPulsable(it) })
        assertFalse(copiloto.notasSimplificadas)
    }

    @Test
    fun `los valores de base se ven marcados en los interruptores`() {
        poner()
        abrirHoja()
        val marcado = { etiqueta: String -> banco.conEtiqueta(etiqueta).config.getOrNull(SemanticsProperties.Selected) }
        interruptores.forEach { (etiqueta, valor) -> assertEquals("$etiqueta marcado", valor(), marcado(etiqueta)) }
    }

    private companion object {
        /** Densidad de 440 dpi. */
        const val DENSIDAD_440 = 2.75f
    }
}

/** En una pantalla baja la sección se desplaza por dentro de la hoja y se llega hasta su último interruptor. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w392dp-h500dp-440dpi")
class QueCantaEnPantallaBajaTest : QueCantaEnLaHojaBase() {
    @Test
    fun `si no cabe se desplaza y el ultimo interruptor queda dentro de la hoja`() {
        poner()
        abrirHoja()
        banco.desplazarAlFinal()
        val hoja = bounds(ETIQUETA_HOJA)
        val raiz = banco.raiz().boundsInRoot
        // El último chip de «Qué canta» es la animación de búsqueda (grupo «Mapa»); la velocidad va en el primer grupo.
        val ultimo = bounds(ETIQUETA_MOSTRAR_EXPLORACION)
        assertTrue("dentro de la hoja: $ultimo vs $hoja", hoja.contains(ultimo.center))
        assertTrue("dentro de la pantalla: $ultimo vs $raiz", ultimo.bottom <= raiz.bottom && ultimo.top >= raiz.top)
    }
}

/** En apaisado (851 x 392 dp) el desplegable entero se desplaza dentro de la hoja lateral. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w851dp-h392dp-land-440dpi")
class QueCantaApaisadoTest : QueCantaEnLaHojaBase() {
    @Test
    fun `en apaisado Que canta esta en la hoja y se llega al ultimo interruptor`() {
        poner()
        abrirHoja()
        assertTrue(banco.hay(ETIQUETA_QUE_CANTA))
        banco.desplazarAlFinal()
        val hoja = bounds(ETIQUETA_HOJA)
        val raiz = banco.raiz().boundsInRoot
        // El último chip de «Qué canta» es la animación de búsqueda (grupo «Mapa»); la velocidad va en el primer grupo.
        val ultimo = bounds(ETIQUETA_MOSTRAR_EXPLORACION)
        assertTrue("dentro de la hoja: $ultimo vs $hoja", hoja.contains(ultimo.center))
        assertTrue("dentro de la pantalla: $ultimo vs $raiz", ultimo.bottom <= raiz.bottom && ultimo.top >= raiz.top)
    }
}
