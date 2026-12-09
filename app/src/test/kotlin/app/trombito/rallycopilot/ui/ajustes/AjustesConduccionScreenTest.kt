package app.trombito.rallycopilot.ui.ajustes

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import app.trombito.rallycopilot.domain.ajustes.AjustesConduccion
import app.trombito.rallycopilot.domain.ajustes.IconoPosicion
import app.trombito.rallycopilot.domain.ajustes.Orientacion
import app.trombito.rallycopilot.domain.voz.VozCopiloto
import app.trombito.rallycopilot.motor.notas.NivelAnticipacion
import app.trombito.rallycopilot.motor.voz.CanalVoz
import app.trombito.rallycopilot.motor.voz.ModoCopiloto
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.copiloto.ETIQUETA_VOZ_OPCION_PREFIJO
import app.trombito.rallycopilot.ui.copiloto.ETIQUETA_VOZ_PROBAR_PREFIJO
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

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class AjustesConduccionScreenTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()

    private fun poner(
        seccion: SeccionAjustes,
        ajustes: AjustesConduccion = AjustesConduccion(),
        acciones: AccionesAjustes = AccionesAjustes(),
        previa: String? = null,
    ) = banco.ponerAjustes(ajustes, seccion, acciones, previa = previa)

    @Test
    fun `el zoom ofrece cinco niveles con icono y etiqueta bajo el boton y marca el elegido`() {
        poner(SeccionAjustes.MAPA, AjustesConduccion(nivelZoom = 1))
        val etiquetas = banco.etiquetas(ETIQUETA_ZOOM_PREFIJO)
        assertEquals(5, etiquetas.size)
        etiquetas.forEach { assertTrue(banco.textos(banco.conEtiqueta(it)).isEmpty()) }
        val visibles = banco.textos(banco.raiz())
        listOf("Muy lejos", "Lejos", "Normal", "Cerca", "Muy cerca").forEach { assertTrue("Falta $it", it in visibles) }
        assertEquals("Mucho más lejos", banco.descripcion(banco.conEtiqueta(ETIQUETA_ZOOM_PREFIJO + -2)))
        assertEquals("Mucho más cerca", banco.descripcion(banco.conEtiqueta(ETIQUETA_ZOOM_PREFIJO + 2)))
    }

    @Test
    fun `elegir un nivel de zoom lo pide`() {
        val pedidos = mutableListOf<Int>()
        poner(SeccionAjustes.MAPA, acciones = AccionesAjustes(onNivelZoom = { pedidos += it }))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_ZOOM_PREFIJO + -2))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_ZOOM_PREFIJO + 2))
        assertEquals(listOf(-2, 2), pedidos)
    }

    @Test
    fun `hay una miniatura por icono de posicion y se puede elegir`() {
        val pedidos = mutableListOf<IconoPosicion>()
        poner(SeccionAjustes.MAPA, acciones = AccionesAjustes(onIcono = { pedidos += it }))
        assertEquals(IconoPosicion.entries.size, banco.etiquetas(ETIQUETA_ICONO_PREFIJO).size)
        IconoPosicion.entries.forEach { icono ->
            val nodo = banco.conEtiqueta(ETIQUETA_ICONO_PREFIJO + icono.name.lowercase())
            assertTrue(banco.textos(nodo).isEmpty())
            assertFalse(banco.descripcion(nodo).isNullOrBlank())
            assertTrue("La miniatura de $icono es un objetivo táctil de 48 dp", nodo.size.width >= 48 * 3)
            banco.pulsar(nodo)
        }
        assertEquals(IconoPosicion.entries.toList(), pedidos)
    }

    @Test
    fun `ya no hay selector del estilo de maniobras`() {
        poner(SeccionAjustes.MAPA)
        assertTrue(banco.etiquetas("ajustes-maniobras-").isEmpty())
    }

    @Test
    fun `la orientacion se elige con dos iconos`() {
        val pedidas = mutableListOf<Orientacion>()
        poner(SeccionAjustes.MAPA, acciones = AccionesAjustes(onOrientacion = { pedidas += it }))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_ORIENTACION_NORTE))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_ORIENTACION_RUMBO))
        assertEquals(listOf(Orientacion.NORTE, Orientacion.RUMBO), pedidas)
        assertTrue(banco.textos(banco.conEtiqueta(ETIQUETA_ORIENTACION_NORTE)).isEmpty())
        val visibles = banco.textos(banco.raiz())
        assertTrue("Rumbo arriba" in visibles && "Norte arriba" in visibles)
    }

    @Test
    fun `la anticipacion ofrece cinco niveles con icono y los segundos debajo y marca el elegido`() {
        poner(SeccionAjustes.COPILOTO, AjustesConduccion(anticipacion = NivelAnticipacion.TARDE))
        val etiquetas = banco.etiquetas(ETIQUETA_ANTICIPACION_PREFIJO)
        assertEquals(NivelAnticipacion.entries.size, etiquetas.size)
        etiquetas.forEach {
            val nodo = banco.conEtiqueta(it)
            assertTrue(banco.textos(nodo).isEmpty())
            assertFalse(banco.descripcion(nodo).isNullOrBlank())
            assertTrue("$it >= 48 dp", nodo.size.width >= 48 * 3 && nodo.size.height >= 48 * 3)
        }
        assertEquals("Muy pronto", banco.descripcion(banco.conEtiqueta(ETIQUETA_ANTICIPACION_PREFIJO + "muy_pronto")))
        val visibles = banco.textos(banco.raiz())
        listOf("8 s", "6,5 s", "5 s", "3,5 s", "2,5 s").forEach { assertTrue("Falta $it", it in visibles) }
        val elegido = banco.conEtiqueta(ETIQUETA_ANTICIPACION_PREFIJO + "tarde")
        assertEquals("Seleccionado", elegido.config.getOrNull(SemanticsProperties.StateDescription))
        val otro = banco.conEtiqueta(ETIQUETA_ANTICIPACION_PREFIJO + "normal")
        assertNull(otro.config.getOrNull(SemanticsProperties.StateDescription))
    }

    @Test
    fun `elegir un nivel de anticipacion lo pide`() {
        val pedidos = mutableListOf<NivelAnticipacion>()
        poner(SeccionAjustes.COPILOTO, acciones = AccionesAjustes(onAnticipacion = { pedidos += it }))
        NivelAnticipacion.entries.forEach {
            banco.pulsar(banco.conEtiqueta(ETIQUETA_ANTICIPACION_PREFIJO + it.name.lowercase()))
        }
        assertEquals(NivelAnticipacion.entries.toList(), pedidos)
    }

    @Test
    fun `las notas simplificadas son un interruptor que pide el cambio`() {
        val cambios = mutableListOf<Boolean>()
        poner(SeccionAjustes.COPILOTO, acciones = AccionesAjustes(onNotasSimplificadas = { cambios += it }))
        val fila = banco.conEtiqueta(ETIQUETA_NOTAS_SIMPLIFICADAS)
        assertTrue("Notas simples" in banco.textos(fila))
        banco.pulsar(fila.children.first { banco.esPulsable(it) })
        assertEquals(listOf(true), cambios)
    }

    @Test
    fun `el copiloto ofrece tres interruptores de canal y dos atajos con icono y texto`() {
        poner(SeccionAjustes.COPILOTO, AjustesConduccion(modoCopiloto = ModoCopiloto.SOLO_NOTAS))
        val etiquetas = banco.etiquetas(ETIQUETA_AJUSTES_MODO_PREFIJO)
        assertEquals(5, etiquetas.size)
        val textos = banco.textos(banco.raiz())
        listOf("Silencio", "Alertas", "Notas", "Ruta", "Completo").forEach { assertTrue("Falta $it", it in textos) }
        etiquetas.forEach { assertTrue("$it >= 48 dp", banco.conEtiqueta(it).size.height >= 48 * 3) }

        fun estado(clave: String) =
            banco
                .conEtiqueta(ETIQUETA_AJUSTES_MODO_PREFIJO + clave)
                .config
                .getOrNull(SemanticsProperties.ToggleableState)
        assertEquals(ToggleableState.On, estado("notas"))
        assertEquals(ToggleableState.Off, estado("alertas"))
        assertEquals(ToggleableState.Off, estado("ruta"))
        val atajo = banco.conEtiqueta(ETIQUETA_AJUSTES_MODO_PREFIJO + "completo")
        assertEquals(false, atajo.config.getOrNull(SemanticsProperties.Selected))
    }

    @Test
    fun `los atajos marcan el modo cuando coincide`() {
        poner(SeccionAjustes.COPILOTO, AjustesConduccion(modoCopiloto = ModoCopiloto.SILENCIO))
        val silencio = banco.conEtiqueta(ETIQUETA_AJUSTES_MODO_PREFIJO + "silencio")
        assertEquals(true, silencio.config.getOrNull(SemanticsProperties.Selected))
    }

    @Test
    fun `tocar un canal pide el modo con ese canal cambiado (acumulando) y los atajos piden completo o silencio`() {
        val pedidos = mutableListOf<ModoCopiloto>()
        poner(
            SeccionAjustes.COPILOTO,
            AjustesConduccion(modoCopiloto = ModoCopiloto.SOLO_NOTAS),
            acciones = AccionesAjustes(onModoCopiloto = { pedidos += it }),
        )
        listOf("alertas", "ruta", "notas", "completo", "silencio").forEach {
            banco.pulsar(banco.conEtiqueta(ETIQUETA_AJUSTES_MODO_PREFIJO + it))
        }
        assertEquals(
            listOf(
                ModoCopiloto.de(CanalVoz.NOTAS, CanalVoz.ALERTAS),
                ModoCopiloto.COMPLETO,
                ModoCopiloto.ALERTAS_Y_RUTA,
                ModoCopiloto.COMPLETO,
                ModoCopiloto.SILENCIO,
            ),
            pedidos,
        )
    }

    @Test
    fun `la voz ofrece dos opciones con probar y avisa si no hay ninguna elegida`() {
        poner(SeccionAjustes.COPILOTO, AjustesConduccion(voz = null), previa = "voz")
        assertEquals(VozCopiloto.entries.size, banco.etiquetas(ETIQUETA_VOZ_OPCION_PREFIJO).size)
        assertTrue(banco.hay(ETIQUETA_AJUSTES_VOZ_SIN_ELEGIR))
        val textos = banco.textos(banco.raiz())
        assertTrue("Dave" in textos && "Sharvard" in textos)
        assertFalse("Voz 1" in textos || "Voz 2" in textos)
        VozCopiloto.entries.forEach {
            val probar = banco.conEtiqueta(ETIQUETA_VOZ_PROBAR_PREFIJO + it.name.lowercase())
            assertTrue(banco.textos(probar).isEmpty())
            assertTrue(probar.size.width >= 48 * 3 && probar.size.height >= 48 * 3)
        }
    }

    @Test
    fun `con voz elegida no sale el aviso y se marca la elegida`() {
        poner(SeccionAjustes.COPILOTO, AjustesConduccion(voz = VozCopiloto.SHARVARD), previa = "voz")
        assertFalse(banco.hay(ETIQUETA_AJUSTES_VOZ_SIN_ELEGIR))
        val elegida = banco.conEtiqueta(ETIQUETA_VOZ_OPCION_PREFIJO + "sharvard")
        assertEquals(true, elegida.config.getOrNull(SemanticsProperties.Selected))
        val otra = banco.conEtiqueta(ETIQUETA_VOZ_OPCION_PREFIJO + "davefx")
        assertEquals(false, otra.config.getOrNull(SemanticsProperties.Selected))
    }

    @Test
    fun `elegir y probar una voz en ajustes llaman a sus acciones`() {
        val elegidas = mutableListOf<VozCopiloto>()
        val probadas = mutableListOf<VozCopiloto>()
        poner(
            SeccionAjustes.COPILOTO,
            previa = "voz",
            acciones = AccionesAjustes(onVozCopiloto = { elegidas += it }, onProbarVoz = { probadas += it }),
        )
        banco.pulsar(banco.conEtiqueta(ETIQUETA_VOZ_OPCION_PREFIJO + "sharvard"))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_VOZ_PROBAR_PREFIJO + "davefx"))
        assertEquals(listOf(VozCopiloto.SHARVARD), elegidas)
        assertEquals(listOf(VozCopiloto.DAVEFX), probadas)
    }

    @Test
    fun `el interruptor de notas simplificadas refleja el ajuste`() {
        poner(SeccionAjustes.COPILOTO, AjustesConduccion(notasSimplificadas = true))
        val estados =
            banco.conEtiqueta(ETIQUETA_NOTAS_SIMPLIFICADAS).children.mapNotNull {
                it.config.getOrNull(SemanticsProperties.ToggleableState)
            }
        assertEquals(listOf(ToggleableState.On), estados)
    }
}
