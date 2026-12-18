package app.trombito.rallycopilot.ui.ajustes

import app.trombito.rallycopilot.domain.ajustes.AjustesConduccion
import app.trombito.rallycopilot.motor.edicion.FrasesOrdenes
import app.trombito.rallycopilot.motor.edicion.Orden
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.ETIQUETA_VOLVER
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

/** Ajustes > Ayuda: la sección, el tutorial, la tabla de notas y la chuleta de voz. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class AyudaAjustesTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()

    @Test
    fun `la portada tiene la fila de Ayuda y acerca de y al tocarla se abre su subpantalla`() {
        val abiertas = mutableListOf<SeccionAjustes>()
        banco.ponerAjustes(acciones = AccionesAjustes(onSeccion = { abiertas += it }))
        val tarjeta = banco.conEtiqueta(ETIQUETA_SECCION_PREFIJO + SeccionAjustes.AYUDA.clave)
        assertTrue("Ayuda" in banco.textos(tarjeta).first())
        banco.pulsar(tarjeta)
        assertEquals(listOf(SeccionAjustes.AYUDA), abiertas)
        listOf(ETIQUETA_AYUDA_TUTORIAL, ETIQUETA_AYUDA_NOTAS, ETIQUETA_AYUDA_VOZ).forEach {
            assertTrue("Falta $it", banco.hay(it))
        }
        banco.pulsar(banco.conEtiqueta(ETIQUETA_VOLVER))
        assertTrue(banco.hay(ETIQUETA_SECCION_PREFIJO + SeccionAjustes.AYUDA.clave))
    }

    @Test
    fun `las filas de ayuda y de acerca de navegan`() {
        var tutorial = 0
        var notas = 0
        var voz = 0
        var acerca = 0
        banco.ponerAjustes(
            seccion = SeccionAjustes.AYUDA,
            acciones =
                AccionesAjustes(
                    onVerTutorial = { tutorial++ },
                    onAyudaNotas = { notas++ },
                    onAyudaVoz = { voz++ },
                    onAcercaDe = { acerca++ },
                ),
        )
        val textos = banco.todosLosTextos()
        listOf("Ver el tutorial otra vez", "Qué significan las notas", "Qué le puedes decir", "Acerca de").forEach {
            assertTrue("Falta $it en $textos", it in textos)
        }
        banco.pulsar(banco.conEtiqueta(ETIQUETA_AYUDA_TUTORIAL))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_AYUDA_NOTAS))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_AYUDA_VOZ))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_AYUDA_ACERCA))
        assertEquals(listOf(1, 1, 1, 1), listOf(tutorial, notas, voz, acerca))
    }

    @Test
    fun `la tabla de notas explica los seis grados, las formas, los modificadores y los avisos`() {
        banco.poner { RallyCopilotTheme { AyudaNotasScreen(onVolver = {}) } }
        listOf(
            ETIQUETA_AYUDA_NOTAS_CURVAS,
            ETIQUETA_AYUDA_NOTAS_FORMAS,
            ETIQUETA_AYUDA_NOTAS_MODIFICADORES,
            ETIQUETA_AYUDA_NOTAS_AVISOS,
        ).forEach { assertTrue("Falta $it", banco.hay(it)) }
        val curvas = banco.textos(banco.conEtiqueta(ETIQUETA_AYUDA_NOTAS_CURVAS))
        listOf("6", "5", "4", "3", "2", "1", "Casi recta, muy suave", "La más cerrada").forEach {
            assertTrue("Falta $it en $curvas", it in curvas)
        }
        val formas = banco.textos(banco.conEtiqueta(ETIQUETA_AYUDA_NOTAS_FORMAS))
        assertTrue("Escuadra" in formas && "Horquilla" in formas)
        val modificadores = banco.textos(banco.conEtiqueta(ETIQUETA_AYUDA_NOTAS_MODIFICADORES))
        listOf("LARGA", "MUY LARGA", "CIERRA", "ABRE").forEach { assertTrue("Falta $it", it in modificadores) }
        val avisos = banco.textos(banco.conEtiqueta(ETIQUETA_AYUDA_NOTAS_AVISOS))
        listOf("Puente", "Rotonda", "Resalto", "Badén", "Cambio de rasante", "Paso de peatones", "Cuidado").forEach {
            assertTrue("Falta $it", it in avisos)
        }
    }

    @Test
    fun `la chuleta de voz tiene los cinco grupos y lo que no puede hacer`() {
        banco.poner { RallyCopilotTheme { AyudaVozScreen(onVolver = {}) } }
        GrupoVoz.entries.forEach {
            assertTrue("Falta el grupo $it", banco.hay(ETIQUETA_AYUDA_VOZ_GRUPO_PREFIJO + it.name.lowercase()))
        }
        val textos = banco.todosLosTextos()
        listOf(
            "PREGUNTAS DE RUTA",
            "CONTROL DEL COPILOTO",
            "NAVEGACIÓN",
            "MAPA Y CRONO",
            "EDICIÓN DE NOTAS",
            "LO QUE NO PUEDE HACER",
            "«Llévame a Sóller»",
            "«Añade parada en Inca»",
            "«Horquilla izquierda»",
        ).forEach { assertTrue("Falta $it en $textos", it in textos) }
        FrasesOrdenes.porOrden.forEach { (orden, frases) ->
            val esperado = ChuletaVoz.formato(frases.first(), orden is Orden.Pregunta)
            assertTrue("La orden $orden ($esperado) no sale en la chuleta", esperado in textos)
        }
        val limites = banco.textos(banco.conEtiqueta(ETIQUETA_AYUDA_VOZ_LIMITES))
        assertTrue(limites.any { it.startsWith("Dictado libre") })
        assertTrue(limites.any { it.startsWith("Lugares que no estén") })
        assertTrue(limites.any { "Pollença" in it && "Llucmajor" in it })
        assertTrue(limites.any { it.startsWith("Otros idiomas") })
    }

    @Test
    fun `la tabla de notas ensena cada grado a izquierda y a derecha`() {
        banco.poner { RallyCopilotTheme { AyudaNotasScreen(onVolver = {}) } }
        (1..6).forEach {
            assertTrue("Falta la curva izquierda $it", banco.hay(ETIQUETA_AYUDA_NOTAS_IZQUIERDA_PREFIJO + it))
            assertTrue("Falta la curva derecha $it", banco.hay(ETIQUETA_AYUDA_NOTAS_DERECHA_PREFIJO + it))
        }
    }

    @Test
    fun `en la chuleta de voz los pares sin y con comparten fila y las frases van en dos columnas`() {
        banco.poner { RallyCopilotTheme { AyudaVozScreen(onVolver = {}) } }

        fun nodo(texto: String) = banco.nodos().first { n -> texto in banco.textos(n) && banco.textos(n).size == 1 }
        listOf("cruces", "puentes", "resalto", "rasante", "rotondas", "salidas").forEach {
            val sin = nodo("«Sin $it»").boundsInRoot
            val con = nodo("«Con $it»").boundsInRoot
            assertEquals("«Sin $it» y «Con $it» no están en la misma fila", sin.top, con.top, 1f)
            assertTrue("«Con $it» debe ir a la derecha de «Sin $it»", con.left > sin.left)
        }
        val columnas =
            FrasesOrdenes.porOrden
                .filter { (orden, _) -> GrupoVoz.de(orden) == GrupoVoz.RUTA }
                .map { (orden, frases) ->
                    nodo(ChuletaVoz.formato(frases.first(), orden is Orden.Pregunta)).boundsInRoot.left
                }.distinct()
        assertEquals("Las frases deben ir en dos columnas", 2, columnas.size)
    }

    @Test
    fun `Ajustes Mapa ensena la casa con Borrar`() {
        var borradas = 0
        banco.ponerAjustes(
            inicial = AjustesConduccion(casa = PuntoGeo(39.5696, 2.6502)),
            seccion = SeccionAjustes.MAPA,
            acciones = AccionesAjustes(onBorrarCasa = { borradas++ }),
        )
        assertTrue("39.5696, 2.6502" in banco.textos(banco.conEtiqueta(ETIQUETA_AJUSTES_CASA)))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_AJUSTES_CASA_BORRAR))
        assertEquals(1, borradas)
    }

    @Test
    fun `sin casa Ajustes Mapa explica como fijarla y no hay Borrar`() {
        banco.ponerAjustes(seccion = SeccionAjustes.MAPA)
        assertTrue(banco.textos(banco.conEtiqueta(ETIQUETA_AJUSTES_CASA)).any { it.startsWith("Sin fijar") })
        assertFalse(banco.hay(ETIQUETA_AJUSTES_CASA_BORRAR))
    }

    @Test
    fun `Ajustes Mapa ensena el trabajo con Borrar y sin trabajo explica como fijarlo`() {
        var borradas = 0
        banco.ponerAjustes(
            inicial = AjustesConduccion(trabajo = PuntoGeo(39.5696, 2.6502)),
            seccion = SeccionAjustes.MAPA,
            acciones = AccionesAjustes(onBorrarTrabajo = { borradas++ }),
        )
        assertTrue("39.5696, 2.6502" in banco.textos(banco.conEtiqueta(ETIQUETA_AJUSTES_TRABAJO)))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_AJUSTES_TRABAJO_BORRAR))
        assertEquals(1, borradas)
        banco.ponerAjustes(seccion = SeccionAjustes.MAPA)
        assertTrue(banco.textos(banco.conEtiqueta(ETIQUETA_AJUSTES_TRABAJO)).any { it.startsWith("Sin fijar") })
        assertFalse(banco.hay(ETIQUETA_AJUSTES_TRABAJO_BORRAR))
    }

    @Test
    fun `las pantallas de ayuda se pueden desplazar y volver`() {
        var volver = 0
        banco.poner { RallyCopilotTheme { AyudaVozScreen(onVolver = { volver++ }) } }
        assertTrue(banco.hayDesplazable())
        banco.pulsar(banco.conEtiqueta(ETIQUETA_VOLVER))
        assertEquals(1, volver)
    }
}
