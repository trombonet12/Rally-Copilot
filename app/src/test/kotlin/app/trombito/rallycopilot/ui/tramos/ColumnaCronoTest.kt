package app.trombito.rallycopilot.ui.tramos

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import app.trombito.rallycopilot.domain.comunidad.Miembro
import app.trombito.rallycopilot.domain.comunidad.PuestoProvisional
import app.trombito.rallycopilot.domain.tramos.CronoEnCurso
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

/**
 * El panel del tramo en sus tres estilos, a 392 dp y 440 dpi: la columna mínima de la ruta guiada (tiempo, delta y
 * barra vertical, sin parciales ni media), el HUD resumido del modo libre (compacto, sin parciales ni media) y el
 * HUD completo de siempre.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w392dp-h851dp-440dpi")
class ColumnaCronoTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()
    private val conParciales =
        cronoConocido(parciales = listOf(sector(1, -300L), sector(2, 1_200L))).copy(deltaMediaMs = -400L)

    private fun poner(
        crono: CronoEnCurso?,
        estilo: EstiloCrono,
        compacto: Boolean = false,
        puesto: PuestoProvisional? = null,
    ) = banco.poner {
        RallyCopilotTheme(darkTheme = true) {
            CompositionLocalProvider(
                LocalEstiloCrono provides estilo,
                LocalPuestoProvisional provides remember { mutableStateOf(puesto) },
            ) {
                CronoSuperior(crono, compacto = compacto, reloj = { AHORA_PRUEBA_MS })
            }
        }
    }

    private fun textos(etiqueta: String) = banco.textos(banco.conEtiqueta(etiqueta))

    @Test
    fun `guiado es una columna con tiempo, delta y barra, sin HUD ancho ni parciales ni media`() {
        poner(conParciales, EstiloCrono.GUIADO)
        assertTrue(banco.hay(ETIQUETA_CRONO_COLUMNA))
        assertFalse(banco.hay(ETIQUETA_CRONO_HUD))
        assertEquals(listOf("02:30,4"), textos(ETIQUETA_CRONO_TIEMPO))
        assertEquals(listOf("▲ +1,2"), textos(ETIQUETA_CRONO_DELTA))
        assertTrue(banco.hay(ETIQUETA_CRONO_BARRA))
        assertTrue(banco.etiquetas(ETIQUETA_CRONO_PARCIAL_PREFIJO).isEmpty())
        assertFalse(banco.hay(ETIQUETA_CRONO_DELTA_MEDIA))
        assertFalse(banco.hay(ETIQUETA_CRONO_ROTULO))
    }

    @Test
    fun `la columna es estrecha y la barra es vertical`() {
        poner(conParciales, EstiloCrono.GUIADO)
        val columna = banco.conEtiqueta(ETIQUETA_CRONO_COLUMNA).boundsInRoot
        val barra = banco.conEtiqueta(ETIQUETA_CRONO_BARRA).boundsInRoot
        val densidad = 2.75f
        assertTrue("estrecha: $columna", columna.width < 140 * densidad)
        assertTrue("la barra es vertical: $barra", barra.height > barra.width * 3)
        assertTrue("la barra cabe en la columna", barra.top >= columna.top && barra.bottom <= columna.bottom)
    }

    @Test
    fun `TalkBack lee el cronometro y el progreso de la columna`() {
        poner(conParciales, EstiloCrono.GUIADO)
        val lectura = banco.nodos().mapNotNull { banco.descripcion(it) }
        assertTrue(lectura.any { it.startsWith("Cronómetro del tramo: 2 minutos 30,4 segundos") })
        assertTrue(lectura.any { it.startsWith("Progreso del tramo") })
    }

    @Test
    fun `en apaisado la barra va a la derecha del tiempo y la columna es baja`() {
        poner(conParciales, EstiloCrono.GUIADO, compacto = true)
        val columna = banco.conEtiqueta(ETIQUETA_CRONO_COLUMNA).boundsInRoot
        val barra = banco.conEtiqueta(ETIQUETA_CRONO_BARRA).boundsInRoot
        val tiempo = banco.conEtiqueta(ETIQUETA_CRONO_TIEMPO).boundsInRoot
        assertTrue("la barra a la derecha: $barra vs $tiempo", barra.left >= tiempo.right)
        assertTrue("baja: $columna", columna.height < 90 * 2.75f)
    }

    @Test
    fun `la salida pendiente dice LISTO en la columna y no ensena delta`() {
        poner(conParciales.copy(enMarcha = false), EstiloCrono.GUIADO)
        assertEquals(listOf("LISTO"), textos(ETIQUETA_CRONO_TIEMPO))
        assertFalse(banco.hay(ETIQUETA_CRONO_DELTA))
    }

    @Test
    fun `en libre el HUD es resumido, sin parciales ni media pero con delta y barra`() {
        poner(conParciales, EstiloCrono.LIBRE)
        assertTrue(banco.hay(ETIQUETA_CRONO_HUD))
        assertFalse(banco.hay(ETIQUETA_CRONO_COLUMNA))
        assertEquals(listOf("02:30,4"), textos(ETIQUETA_CRONO_TIEMPO))
        assertEquals(listOf("▲ +1,2"), textos(ETIQUETA_CRONO_DELTA))
        assertTrue(banco.hay(ETIQUETA_CRONO_BARRA))
        assertTrue(banco.etiquetas(ETIQUETA_CRONO_PARCIAL_PREFIJO).isEmpty())
        assertFalse(banco.hay(ETIQUETA_CRONO_DELTA_MEDIA))
    }

    @Test
    fun `el HUD completo de siempre sigue con parciales y media`() {
        poner(conParciales, EstiloCrono.COMPLETO)
        assertTrue(banco.hay(ETIQUETA_CRONO_HUD))
        assertTrue(banco.hay(ETIQUETA_CRONO_PARCIAL_PREFIJO + "S1"))
        assertTrue(banco.hay(ETIQUETA_CRONO_DELTA_MEDIA))
    }

    @Test
    fun `con un subtramo la columna dice de que trozo es`() {
        poner(cronoConSubtramo(), EstiloCrono.GUIADO)
        assertTrue(banco.hay(ETIQUETA_CRONO_COLUMNA))
        val lectura = banco.nodos().mapNotNull { banco.descripcion(it) }
        assertTrue(lectura.any { it.contains("Subtramo") })
    }

    @Test
    fun `sin tramo conocido no hay columna, solo el cronometro pequeno del panel`() {
        poner(cronoSinReferencia(), EstiloCrono.GUIADO)
        assertFalse(banco.hay(ETIQUETA_CRONO_COLUMNA))
    }

    private val puestoProvisional =
        PuestoProvisional("c1", "Amigos", 2, 3, 1_400L, Miembro("autor-ana", "Ana", 0xFF2E7D32.toInt()))

    @Test
    fun `con grupo la columna enseña el puesto provisional bajo el delta`() {
        poner(conParciales, EstiloCrono.GUIADO, puesto = puestoProvisional)
        assertEquals(listOf("P2 ·", "+1,4"), textos(ETIQUETA_CRONO_PUESTO))
        val delta = banco.conEtiqueta(ETIQUETA_CRONO_DELTA).boundsInRoot
        val puesto = banco.conEtiqueta(ETIQUETA_CRONO_PUESTO).boundsInRoot
        assertTrue("el puesto va bajo el delta: $puesto vs $delta", puesto.top >= delta.bottom)
        val lectura = banco.nodos().mapNotNull { banco.descripcion(it) }
        assertTrue(lectura.any { it.contains("Puesto provisional 2 de 3 en Amigos") })
    }

    @Test
    fun `sin grupo no hay puesto en la columna`() {
        poner(conParciales, EstiloCrono.GUIADO)
        assertFalse(banco.hay(ETIQUETA_CRONO_PUESTO))
    }

    @Test
    fun `con la salida pendiente no hay puesto en la columna`() {
        poner(conParciales.copy(enMarcha = false), EstiloCrono.GUIADO, puesto = puestoProvisional)
        assertFalse(banco.hay(ETIQUETA_CRONO_PUESTO))
    }
}
