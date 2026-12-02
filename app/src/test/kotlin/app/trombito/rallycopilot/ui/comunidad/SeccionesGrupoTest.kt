package app.trombito.rallycopilot.ui.comunidad

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import app.trombito.rallycopilot.domain.comunidad.claveRival
import app.trombito.rallycopilot.motor.tramos.MarcaTiempo
import app.trombito.rallycopilot.motor.tramos.Pasada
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
@Config(qualifiers = "w411dp-h2400dp-xxhdpi")
class SeccionesGrupoTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()

    private val yo = EjemploComunidad.yo
    private val ana = EjemploComunidad.ana
    private val grupo = EjemploComunidad.grupo()
    private val celdaA = "es.07.ma-10.c.001"
    private val celdaB = "es.07.ma-10.c.002"
    private val clasA =
        EjemploComunidad.clasificacion(
            celdaA,
            "Ma-10 Sóller",
            EjemploComunidad.puesto(1, ana, 60_000L),
            EjemploComunidad.puesto(2, yo, 61_500L),
        )
    private val clasB =
        EjemploComunidad.clasificacion(celdaB, null, EjemploComunidad.puesto(1, yo, 40_000L, lider = 40_000L))
    private val conTiempos =
        ClasificacionUiState(
            cargando = false,
            yoAutor = yo.autor,
            grupos = listOf(GrupoConClasificacion(grupo, listOf(clasA, clasB))),
        )

    private fun poner(
        oscuro: Boolean = true,
        seccion: LazyListScope.() -> Unit,
    ) = banco.poner { RallyCopilotTheme(darkTheme = oscuro) { LazyColumn { seccion() } } }

    @Test
    fun `la ficha enseña una tarjeta por celda con la clasificacion del grupo`() {
        poner { seccionGrupoTramo(conTiempos) }
        assertTrue(banco.hay(ETIQUETA_FICHA_GRUPO_TITULO))
        assertTrue(banco.todosLosTextos().contains("Grupo Amigos"))
        val celda = banco.conEtiqueta(ETIQUETA_FICHA_CELDA_PREFIJO + celdaA)
        assertTrue(banco.textos(celda).contains("Ma-10 Sóller"))
        assertTrue(banco.textos(celda).contains("01:00,0"))
        assertTrue(banco.textos(celda).contains("+1,5"))
        // La celda sin nombre en la rejilla sale con un nombre de relleno.
        assertTrue(banco.textos(banco.conEtiqueta(ETIQUETA_FICHA_CELDA_PREFIJO + celdaB)).contains("Tramo sin nombre"))
    }

    @Test
    fun `cada fila de la ficha se lee entera con TalkBack`() {
        poner { seccionGrupoTramo(conTiempos) }
        val fila = banco.conEtiqueta(ETIQUETA_PUESTO_PREFIJO + 2)
        assertEquals("Puesto 2, Joan, 01:01,5, a 1,5 s del líder", banco.descripcion(fila))
        val lider = banco.conEtiqueta(ETIQUETA_PUESTO_PREFIJO + 1)
        assertEquals("Puesto 1, Ana, 01:00,0, líder", banco.descripcion(lider))
    }

    private val curvaAna = Pasada(celdaA, listOf(MarcaTiempo(0.0, 0), MarcaTiempo(2_000.0, 60_000L)), 60_000L)
    private val conCurvas =
        conTiempos.copy(
            grupos =
                listOf(
                    GrupoConClasificacion(
                        grupo,
                        listOf(
                            EjemploComunidad.clasificacion(
                                celdaA,
                                "Ma-10 Sóller",
                                EjemploComunidad.puesto(1, ana, 60_000L).copy(curva = curvaAna),
                                EjemploComunidad.puesto(2, yo, 61_500L).copy(curva = curvaAna),
                            ),
                        ),
                    ),
                ),
        )

    @Test
    fun `cada miembro con curva ofrece correr contra el y yo no`() {
        val elegidos = mutableListOf<Triple<String, String, String?>>()
        poner { seccionGrupoTramo(conCurvas) { celda, g, autor -> elegidos += Triple(celda, g, autor) } }
        val etiquetaAna = ETIQUETA_RIVAL_PREFIJO + celdaA + "-" + ana.autor
        assertTrue(banco.hay(etiquetaAna))
        assertFalse(banco.hay(ETIQUETA_RIVAL_PREFIJO + celdaA + "-" + yo.autor))
        assertTrue(banco.textos(banco.conEtiqueta(etiquetaAna)).contains("Correr contra él"))
        assertEquals("Correr contra Ana", banco.descripcion(banco.conEtiqueta(etiquetaAna)))
        banco.pulsar(banco.conEtiqueta(etiquetaAna))
        assertEquals(listOf(Triple(celdaA, grupo.id, ana.autor)), elegidos)
    }

    @Test
    fun `el rival fijado ofrece quitarlo y pulsarlo lo suelta`() {
        val elegidos = mutableListOf<Triple<String, String, String?>>()
        val fijado = conCurvas.copy(rivales = mapOf(claveRival(celdaA, grupo.id) to ana.autor))
        poner { seccionGrupoTramo(fijado) { celda, g, autor -> elegidos += Triple(celda, g, autor) } }
        val etiquetaAna = ETIQUETA_RIVAL_PREFIJO + celdaA + "-" + ana.autor
        assertTrue(banco.textos(banco.conEtiqueta(etiquetaAna)).contains("Es tu rival · Quitar"))
        banco.pulsar(banco.conEtiqueta(etiquetaAna))
        assertEquals(listOf(Triple(celdaA, grupo.id, null)), elegidos)
    }

    @Test
    fun `sin curva o sin accion no hay botones de rival`() {
        poner { seccionGrupoTramo(conTiempos) { _, _, _ -> } }
        assertFalse(banco.etiquetas(ETIQUETA_RIVAL_PREFIJO).isNotEmpty())
        poner { seccionGrupoTramo(conCurvas) }
        assertFalse(banco.etiquetas(ETIQUETA_RIVAL_PREFIJO).isNotEmpty())
    }

    @Test
    fun `sin rejilla descargada la ficha solo avisa`() {
        poner { seccionGrupoTramo(ClasificacionUiState(cargando = false, sinRejilla = true)) }
        assertTrue(banco.hay(ETIQUETA_FICHA_GRUPO_SIN_REJILLA))
        assertFalse(banco.etiquetas(ETIQUETA_FICHA_CELDA_PREFIJO).isNotEmpty())
    }

    @Test
    fun `sin grupos, sin tiempos o cargando la ficha no añade nada`() {
        listOf(ClasificacionUiState(), ClasificacionUiState(cargando = false)).forEach { estado ->
            poner { seccionGrupoTramo(estado) }
            assertFalse(banco.hay(ETIQUETA_FICHA_GRUPO_TITULO))
        }
    }

    @Test
    fun `el resumen del viaje dice en cuantos tramos lideras y tu puesto en cada uno`() {
        poner { seccionGrupoViaje(conTiempos) }
        assertTrue(banco.hay(ETIQUETA_RESUMEN_GRUPO_TITULO))
        val tarjeta = banco.conEtiqueta(ETIQUETA_RESUMEN_GRUPO_PREFIJO + grupo.id)
        assertTrue(banco.textos(tarjeta).contains("Líder en 1 de 2 tramos"))
        assertTrue(banco.hay(ETIQUETA_RESUMEN_GRUPO_FILA_PREFIJO + 0))
        assertTrue(banco.hay(ETIQUETA_RESUMEN_GRUPO_FILA_PREFIJO + 1))
    }

    @Test
    fun `el resumen del viaje no añade nada si no hay mis tiempos`() {
        val sinMi = conTiempos.copy(yoAutor = EjemploComunidad.pepe.autor)
        poner { seccionGrupoViaje(sinMi) }
        assertFalse(banco.hay(ETIQUETA_RESUMEN_GRUPO_TITULO))
        poner { seccionGrupoViaje(ClasificacionUiState(cargando = false, sinRejilla = true)) }
        assertFalse(banco.hay(ETIQUETA_RESUMEN_GRUPO_TITULO))
    }

    @Test
    fun `nada queda sin nombre para TalkBack en tema claro`() {
        poner(oscuro = false) {
            seccionGrupoTramo(conTiempos)
            seccionGrupoViaje(conTiempos)
        }
        assertTrue(banco.pulsablesSinNombre().isEmpty())
    }
}
