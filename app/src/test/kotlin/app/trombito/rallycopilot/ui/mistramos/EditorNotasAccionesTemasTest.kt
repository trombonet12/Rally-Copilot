package app.trombito.rallycopilot.ui.mistramos

import androidx.compose.ui.Modifier
import app.trombito.rallycopilot.domain.edicion.TramoEditable
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.notas.Direccion
import app.trombito.rallycopilot.motor.notas.ElementoHoja
import app.trombito.rallycopilot.motor.notas.HojaNotas
import app.trombito.rallycopilot.motor.notas.Nota
import app.trombito.rallycopilot.motor.tramos.Tramo
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.edicion.ETIQUETA_EDITOR_DIVIDIR
import app.trombito.rallycopilot.ui.edicion.ETIQUETA_EDITOR_FUSIONAR
import app.trombito.rallycopilot.ui.theme.RallyCopilotTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val DENSIDAD = 2.75f

/**
 * Deshacer (barra superior) y fusionar y dividir (hoja del editor) son iconos con descripción: se componen, miden al
 * menos 48 dp y se pueden pulsar en el tema oscuro y en el claro, a 440 dpi (el móvil de Joan).
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w392dp-h851dp-440dpi")
class EditorNotasAccionesTemasTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()

    private val traza = List(41) { PuntoGeo(39.6 + it * 0.00085, 2.9) }
    private val tramo = Tramo("t1", traza, traza.zipWithNext { a, b -> a.distanciaA(b) }.sum())
    private val primera = Nota(300.0, 340.0, Direccion.DERECHA, 4)
    private val segunda = Nota(900.0, 950.0, Direccion.IZQUIERDA, 2)
    private val datos =
        TramoEditable(tramo, HojaNotas(listOf(primera, segunda).map { ElementoHoja.DeNota(it) }), emptyList(), 2)

    private val pedidas = mutableListOf<String>()
    private val acciones =
        AccionesEditarTramo(
            onDeshacer = { pedidas += "deshacer" },
            onFusionar = { pedidas += "fusionar" },
            onDividir = { pedidas += "dividir" },
        )
    private val mapaFalso: MapaDeEdicion = { _, _, _, _: Modifier -> }

    @Test
    fun `deshacer, fusionar y dividir son iconos con nombre, de 48 dp y pulsables en los dos temas`() {
        listOf(true, false).forEach { oscuro ->
            pedidas.clear()
            banco.poner {
                RallyCopilotTheme(darkTheme = oscuro) {
                    EditarTramoScreen(
                        EditarTramoUiState(
                            cargando = false,
                            datos = datos,
                            estiloMapaJson = "{}",
                            deshacibles = 3,
                            editor = EditorDeTramo(primera.posicionM, primera),
                        ),
                        acciones,
                        mapa = mapaFalso,
                    )
                }
            }
            val esperadas =
                mapOf(
                    ETIQUETA_EDITAR_DESHACER to "Deshacer la última edición",
                    ETIQUETA_EDITOR_FUSIONAR to "Fusionar con la siguiente",
                    ETIQUETA_EDITOR_DIVIDIR to "Dividir en dos",
                )
            esperadas.forEach { (etiqueta, descripcion) ->
                val boton = banco.conEtiqueta(etiqueta)
                assertEquals("descripción de $etiqueta (oscuro=$oscuro)", descripcion, banco.descripcion(boton))
                assertTrue("$etiqueta mide ${boton.size} (oscuro=$oscuro)", boton.size.width >= 48 * DENSIDAD - 1f)
                assertTrue("$etiqueta mide ${boton.size} (oscuro=$oscuro)", boton.size.height >= 48 * DENSIDAD - 1f)
                banco.pulsar(boton)
            }
            assertEquals(listOf("deshacer", "fusionar", "dividir"), pedidas)
        }
    }

    @Test
    fun `la confirmacion de restaurar se lee entera y se pulsa en los dos temas`() {
        listOf(true, false).forEach { oscuro ->
            pedidas.clear()
            banco.poner {
                RallyCopilotTheme(darkTheme = oscuro) {
                    EditarTramoScreen(
                        EditarTramoUiState(cargando = false, datos = datos, estiloMapaJson = "{}"),
                        acciones.copy(onRestaurar = { pedidas += "restaurar" }),
                        mapa = mapaFalso,
                    )
                }
            }
            banco.pulsar(banco.conEtiqueta(ETIQUETA_EDITAR_RESTAURAR))
            val textos = banco.todosLosTextos()
            assertTrue("título (oscuro=$oscuro)", "¿Volver a las notas originales?" in textos)
            assertTrue("cuerpo (oscuro=$oscuro)", "Se pierden 2 ediciones." in textos)
            listOf(ETIQUETA_EDITAR_RESTAURAR_CANCELAR, ETIQUETA_EDITAR_RESTAURAR_CONFIRMAR).forEach {
                val boton = banco.conEtiqueta(it)
                assertTrue("$it mide ${boton.size} (oscuro=$oscuro)", boton.size.height >= 48 * DENSIDAD - 1f)
            }
            banco.pulsar(banco.conEtiqueta(ETIQUETA_EDITAR_RESTAURAR_CONFIRMAR))
            assertEquals(listOf("restaurar"), pedidas)
        }
    }
}
