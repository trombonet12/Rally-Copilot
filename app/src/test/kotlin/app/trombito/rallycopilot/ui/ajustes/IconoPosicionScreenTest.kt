package app.trombito.rallycopilot.ui.ajustes

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.domain.ajustes.ColorMarcador
import app.trombito.rallycopilot.domain.ajustes.ContornoMarcador
import app.trombito.rallycopilot.domain.ajustes.IconoPosicion
import app.trombito.rallycopilot.domain.ajustes.OpcionesMarcador
import app.trombito.rallycopilot.domain.ajustes.TamanoMarcador
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.ETIQUETA_VOLVER
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.comun.pulsablesPequenos
import app.trombito.rallycopilot.ui.repeticion.textosCortados
import app.trombito.rallycopilot.ui.theme.RallyCopilotTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val DENSIDAD = 2.75f
private const val OBJETIVO_MINIMO_DP = 48
private val TEMAS = listOf(true, false)
private val ICONOS_A_COMPROBAR =
    listOf(IconoPosicion.FLECHA, IconoPosicion.GALONES, IconoPosicion.KART, IconoPosicion.HELICOPTERO)

/**
 * La pantalla «Icono de posición» a 392 dp y 440 dpi (el móvil de Joan), en tema oscuro y claro: la rejilla de los once
 * iconos, los selectores de color principal y de acento, contorno, halo, tamaño y dorsal (solo donde cabe), la vista
 * previa sobre mapa claro, oscuro y satélite y «Restablecer»; sin textos cortados y con objetivos de 48 dp.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w392dp-h2400dp-440dpi")
class IconoPosicionScreenTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()

    /**
     * Pone la pantalla con estado propio, como con el ViewModel: lo que se toca se aplica. Los callbacks de [acciones]
     * se llaman además. [rotar] apagado: sin el giro continuo, para que el reloj virtual no se mueva sin motivo.
     */
    private fun poner(
        inicial: IconoPosicionUiState = IconoPosicionUiState(),
        acciones: AccionesIconoPosicion = AccionesIconoPosicion(),
        oscuro: Boolean = true,
    ) = banco.poner {
        var estado by remember { mutableStateOf(inicial) }
        RallyCopilotTheme(darkTheme = oscuro) {
            IconoPosicionScreen(
                estado = estado,
                acciones =
                    acciones.copy(
                        onIcono = {
                            estado = IconoPosicionUiState(it, estado.opciones.conColoresDeFabrica())
                            acciones.onIcono(it)
                        },
                        onPrincipal = {
                            estado = estado.copy(opciones = estado.opciones.copy(principal = it))
                            acciones.onPrincipal(it)
                        },
                        onAcento = {
                            estado = estado.copy(opciones = estado.opciones.copy(acento = it))
                            acciones.onAcento(it)
                        },
                        onContorno = {
                            estado = estado.copy(opciones = estado.opciones.copy(contorno = it))
                            acciones.onContorno(it)
                        },
                        onHalo = {
                            estado = estado.copy(opciones = estado.opciones.copy(halo = it))
                            acciones.onHalo(it)
                        },
                        onTamano = {
                            estado = estado.copy(opciones = estado.opciones.copy(tamano = it))
                            acciones.onTamano(it)
                        },
                        onRestablecer = {
                            estado = IconoPosicionUiState()
                            acciones.onRestablecer()
                        },
                    ),
                rotar = false,
            )
        }
    }

    private fun sinCortes(contexto: String) {
        val cortados = banco.textosCortados()
        assertTrue("texto cortado ($contexto): $cortados", cortados.isEmpty())
        val sinNombre = banco.pulsablesSinNombre()
        assertTrue("sin nombre ($contexto): $sinNombre", sinNombre.isEmpty())
        val pequenos = banco.pulsablesPequenos(OBJETIVO_MINIMO_DP)
        assertTrue("objetivos de menos de 48 dp ($contexto): $pequenos", pequenos.isEmpty())
        banco.nodos().filter { banco.esPulsable(it) }.forEach {
            assertTrue("objetivo estrecho ($contexto)", it.size.width >= OBJETIVO_MINIMO_DP * DENSIDAD - 1f)
        }
    }

    @Test
    fun `la rejilla tiene los once iconos con nombre y marca el elegido`() {
        poner(IconoPosicionUiState(IconoPosicion.KART))
        assertEquals(11, banco.etiquetas(ETIQUETA_ICONO_PREFIJO).size)
        val nombres =
            mapOf(
                IconoPosicion.FLECHA to "Flecha",
                IconoPosicion.GALONES to "Galones",
                IconoPosicion.DELTA to "Delta",
                IconoPosicion.GOTA to "Gota",
                IconoPosicion.CASCO to "Casco",
                IconoPosicion.COCHE_RALLY to "Coche de rally",
                IconoPosicion.MONOPLAZA to "Monoplaza",
                IconoPosicion.CLASICO to "Clásico",
                IconoPosicion.HELICOPTERO to "Helicóptero",
                IconoPosicion.KART to "Kart",
                IconoPosicion.TROMBITO to "Trombito",
            )
        IconoPosicion.entries.forEach { icono ->
            val etiqueta = ETIQUETA_ICONO_PREFIJO + icono.name.lowercase()
            val nodo = banco.conEtiqueta(etiqueta)
            assertTrue(banco.textos(nodo).isEmpty())
            assertEquals(nombres.getValue(icono), banco.descripcion(nodo))
            assertEquals(
                if (icono == IconoPosicion.KART) "Seleccionado" else null,
                banco.descripcionEstado(etiqueta),
            )
        }
        assertTrue("Icono: Kart" in banco.todosLosTextos())
    }

    @Test
    fun `tocar un icono lo elige y la vista previa lo describe`() {
        val pedidos = mutableListOf<IconoPosicion>()
        poner(acciones = AccionesIconoPosicion(onIcono = { pedidos += it }))
        IconoPosicion.entries.forEach { icono ->
            banco.pulsar(banco.conEtiqueta(ETIQUETA_ICONO_PREFIJO + icono.name.lowercase()))
        }
        assertEquals(IconoPosicion.entries.toList(), pedidos)
        assertEquals("Icono: Trombito", banco.todosLosTextos().first { it.startsWith("Icono: ") })
        assertEquals(
            "Trombito: Vista previa sobre mapa claro",
            banco.descripcion(banco.conEtiqueta(ETIQUETA_ICONO_PREVIA_PREFIJO + "claro")),
        )
    }

    @Test
    fun `la vista previa enseña el marcador sobre mapa claro oscuro y satelite`() {
        poner(IconoPosicionUiState(IconoPosicion.CASCO))
        assertEquals(3, banco.etiquetas(ETIQUETA_ICONO_PREVIA_PREFIJO).size)
        listOf(
            "claro" to "Casco: Vista previa sobre mapa claro",
            "oscuro" to "Casco: Vista previa sobre mapa oscuro",
            "satelite" to "Casco: Vista previa sobre satélite",
        ).forEach { (clave, descripcion) ->
            assertEquals(descripcion, banco.descripcion(banco.conEtiqueta(ETIQUETA_ICONO_PREVIA_PREFIJO + clave)))
        }
    }

    @Test
    fun `hay ocho muestras para el color principal y se puede elegir`() {
        val pedidos = mutableListOf<ColorMarcador>()
        poner(
            IconoPosicionUiState(IconoPosicion.GALONES),
            AccionesIconoPosicion(onPrincipal = { pedidos += it }),
        )
        assertEquals(8, banco.etiquetas(ETIQUETA_COLOR_PRINCIPAL_PREFIJO).size)
        ColorMarcador.entries.forEach { color ->
            val nodo = banco.conEtiqueta(ETIQUETA_COLOR_PRINCIPAL_PREFIJO + color.name.lowercase())
            assertFalse(banco.descripcion(nodo).isNullOrBlank())
            banco.pulsar(nodo)
        }
        assertEquals(ColorMarcador.entries.toList(), pedidos)
        // El color de fábrica del icono sale marcado al principio: latón en los galones.
        poner(IconoPosicionUiState(IconoPosicion.GALONES))
        assertEquals(
            "Seleccionado",
            banco.descripcionEstado(ETIQUETA_COLOR_PRINCIPAL_PREFIJO + "laton"),
        )
    }

    @Test
    fun `el color de acento se elige salvo en la flecha que no lo usa`() {
        val pedidos = mutableListOf<ColorMarcador>()
        poner(IconoPosicionUiState(IconoPosicion.FLECHA))
        assertTrue(banco.etiquetas(ETIQUETA_COLOR_ACENTO_PREFIJO).isEmpty())
        poner(IconoPosicionUiState(IconoPosicion.DELTA), AccionesIconoPosicion(onAcento = { pedidos += it }))
        assertEquals(8, banco.etiquetas(ETIQUETA_COLOR_ACENTO_PREFIJO).size)
        banco.pulsar(banco.conEtiqueta(ETIQUETA_COLOR_ACENTO_PREFIJO + "azul"))
        assertEquals(listOf(ColorMarcador.AZUL), pedidos)
        // Los de fábrica de la delta son blanco y rojo; tras elegir el azul, es el marcado.
        assertEquals("Seleccionado", banco.descripcionEstado(ETIQUETA_COLOR_ACENTO_PREFIJO + "azul"))
        assertNull(banco.descripcionEstado(ETIQUETA_COLOR_ACENTO_PREFIJO + "rojo"))
    }

    @Test
    fun `contorno halo y tamano se eligen con un toque cada uno`() {
        val contornos = mutableListOf<ContornoMarcador>()
        val halos = mutableListOf<Boolean>()
        val tamanos = mutableListOf<TamanoMarcador>()
        poner(
            acciones =
                AccionesIconoPosicion(
                    onContorno = { contornos += it },
                    onHalo = { halos += it },
                    onTamano = { tamanos += it },
                ),
        )
        assertEquals(3, banco.etiquetas(ETIQUETA_CONTORNO_PREFIJO).size)
        assertEquals(2, banco.etiquetas(ETIQUETA_HALO_PREFIJO).size)
        assertEquals(4, banco.etiquetas(ETIQUETA_TAMANO_PREFIJO).size)
        // Por defecto: contorno oscuro, sin halo y 68 dp.
        assertEquals("Seleccionado", banco.descripcionEstado(ETIQUETA_CONTORNO_PREFIJO + "oscuro"))
        assertEquals("Seleccionado", banco.descripcionEstado(ETIQUETA_HALO_PREFIJO + "no"))
        assertEquals("Seleccionado", banco.descripcionEstado(ETIQUETA_TAMANO_PREFIJO + 68))
        ContornoMarcador.entries.forEach {
            banco.pulsar(banco.conEtiqueta(ETIQUETA_CONTORNO_PREFIJO + it.name.lowercase()))
        }
        banco.pulsar(banco.conEtiqueta(ETIQUETA_HALO_PREFIJO + "si"))
        TamanoMarcador.entries.forEach { banco.pulsar(banco.conEtiqueta(ETIQUETA_TAMANO_PREFIJO + it.dp)) }
        assertEquals(ContornoMarcador.entries.toList(), contornos)
        assertEquals(listOf(true), halos)
        assertEquals(TamanoMarcador.entries.toList(), tamanos)
        assertEquals("Seleccionado", banco.descripcionEstado(ETIQUETA_HALO_PREFIJO + "si"))
        assertEquals("Seleccionado", banco.descripcionEstado(ETIQUETA_TAMANO_PREFIJO + 96))
        assertEquals("Tamaño 56 dp", banco.descripcion(banco.conEtiqueta(ETIQUETA_TAMANO_PREFIJO + 56)))
    }

    @Test
    fun `los botones de tamano llevan el icono elegido y crecen con el tamano sin salirse del boton`() {
        IconoPosicion.entries.forEach { icono ->
            poner(IconoPosicionUiState(icono))
            val lados =
                TamanoMarcador.entries.map { tamano ->
                    val simbolo = banco.conEtiqueta(ETIQUETA_TAMANO_SIMBOLO_PREFIJO + tamano.dp).boundsInRoot
                    val boton = banco.conEtiqueta(ETIQUETA_TAMANO_PREFIJO + tamano.dp).boundsInRoot
                    assertTrue("$icono ${tamano.dp}: $simbolo sale de $boton", boton.contains(simbolo.center))
                    assertTrue("$icono ${tamano.dp}: $simbolo no cabe en $boton", simbolo.width <= boton.width)
                    simbolo.width
                }
            assertEquals("$icono: los cuatro crecen en orden: $lados", lados.sorted(), lados)
            assertEquals("$icono: sin repetir: $lados", lados.size, lados.distinct().size)
        }
    }

    @Test
    fun `el dorsal solo sale en los iconos que lo admiten`() {
        IconoPosicion.entries.forEach { icono ->
            poner(IconoPosicionUiState(icono))
            assertEquals("dorsal en $icono", icono.admiteDorsal, banco.hay(ETIQUETA_DORSAL))
        }
        poner(IconoPosicionUiState(IconoPosicion.KART, OpcionesMarcador(dorsal = "7")))
        assertTrue(banco.hay(ETIQUETA_DORSAL))
    }

    @Test
    fun `al cambiar de un icono con dorsal a uno sin el el campo desaparece`() {
        poner(IconoPosicionUiState(IconoPosicion.COCHE_RALLY))
        assertTrue(banco.hay(ETIQUETA_DORSAL))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_ICONO_PREFIJO + "helicoptero"))
        assertFalse(banco.hay(ETIQUETA_DORSAL))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_ICONO_PREFIJO + "kart"))
        assertTrue(banco.hay(ETIQUETA_DORSAL))
    }

    @Test
    fun `restablecer vuelve a la flecha de fabrica`() {
        var restablecido = 0
        poner(
            IconoPosicionUiState(IconoPosicion.KART, OpcionesMarcador(halo = true)),
            AccionesIconoPosicion(onRestablecer = { restablecido++ }),
        )
        banco.pulsar(banco.conEtiqueta(ETIQUETA_RESTABLECER))
        assertEquals(1, restablecido)
        assertTrue("Icono: Flecha" in banco.todosLosTextos())
        assertEquals("Seleccionado", banco.descripcionEstado(ETIQUETA_HALO_PREFIJO + "no"))
        assertNull(banco.descripcionEstado(ETIQUETA_HALO_PREFIJO + "si"))
    }

    @Test
    fun `volver llama a su accion`() {
        var volvio = false
        poner(acciones = AccionesIconoPosicion(onVolver = { volvio = true }))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_VOLVER))
        assertTrue(volvio)
    }

    @Test
    fun `a 440 dpi no corta texto y los objetivos miden 48 dp en tema oscuro y claro`() {
        TEMAS.forEach { oscuro ->
            ICONOS_A_COMPROBAR.forEach {
                poner(IconoPosicionUiState(it, OpcionesMarcador(dorsal = "12")), oscuro = oscuro)
                sinCortes("${it.name.lowercase()}, oscuro=$oscuro")
            }
        }
    }
}

/** El marcador girando no se corta en la baldosa de la vista previa: se encoge solo el tamaño que no cabe. */
class EscalaPreviaMarcadorTest {
    private val baldosaMovil = 114.7.dp

    @Test
    fun `el tamano enorme se encoge y gira dentro de la baldosa con margen`() {
        val escala = escalaPreviaMarcador(baldosaMovil, TamanoMarcador.ENORME)
        assertTrue("se encoge: $escala", escala < 1f && escala > 0.8f)
        val radioDp = 29f * TamanoMarcador.ENORME.dp / 48f * escala
        assertTrue("cabe girando: $radioDp", radioDp <= baldosaMovil.value / 2f - 4f + 0.01f)
    }

    @Test
    fun `los demas tamanos se ven a tamano real`() {
        TamanoMarcador.entries.filter { it != TamanoMarcador.ENORME }.forEach {
            assertEquals(it.name, 1f, escalaPreviaMarcador(baldosaMovil, it), 0f)
        }
    }

    @Test
    fun `con una baldosa mayor el enorme tambien cabe a tamano real`() {
        assertEquals(1f, escalaPreviaMarcador(140.dp, TamanoMarcador.ENORME), 0f)
    }
}

/** La misma pantalla en apaisado (851 × 393 dp a 440 dpi): vista previa a la izquierda y controles a la derecha. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w851dp-h393dp-440dpi")
class IconoPosicionApaisadoTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()

    @Test
    fun `en apaisado hay vista previa y controles y los objetivos siguen midiendo 48 dp`() {
        TEMAS.forEach { oscuro ->
            banco.poner {
                RallyCopilotTheme(darkTheme = oscuro) {
                    IconoPosicionScreen(
                        estado = IconoPosicionUiState(IconoPosicion.CLASICO),
                        acciones = AccionesIconoPosicion(),
                        rotar = false,
                    )
                }
            }
            assertEquals(3, banco.etiquetas(ETIQUETA_ICONO_PREVIA_PREFIJO).size)
            assertEquals(11, banco.etiquetas(ETIQUETA_ICONO_PREFIJO).size)
            val pequenos = banco.pulsablesPequenos(OBJETIVO_MINIMO_DP)
            assertTrue("objetivos de menos de 48 dp (oscuro=$oscuro): $pequenos", pequenos.isEmpty())
            val cortados = banco.textosCortados()
            assertTrue("texto cortado (oscuro=$oscuro): $cortados", cortados.isEmpty())
        }
    }
}
