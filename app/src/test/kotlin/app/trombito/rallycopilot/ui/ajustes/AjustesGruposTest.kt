package app.trombito.rallycopilot.ui.ajustes

import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Subpantallas que reúnen varias secciones: subtítulos, todos los ajustes y vista previa del último grupo. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class AjustesGruposTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()

    private fun previaActual(en: BancoCompose = banco) =
        PrevistaAjustes.entries.filter { en.hay(ETIQUETA_SECCION_PREVISTA_PREFIJO + it.clave) }

    @Test
    fun `copiloto reune modo notas voz indicaciones y escucha con sus subtitulos`() {
        banco.ponerAjustes(seccion = SeccionAjustes.COPILOTO)
        val textos = banco.todosLosTextos()
        listOf("Copiloto", "Notas", "Voz", "Indicaciones", "Escucha").forEach {
            assertTrue("Falta el subtítulo $it en $textos", it in textos)
        }
        assertTrue(banco.hay(ETIQUETA_AJUSTES_MODO_PREFIJO + "completo"))
        assertTrue(banco.hay(ETIQUETA_ANTICIPACION_PREFIJO + "normal"))
        listOf(
            ETIQUETA_NOTAS_SIMPLIFICADAS,
            ETIQUETA_NOTAS_GRANDES,
            ETIQUETA_AJUSTES_AUDIO_CASCO,
            ETIQUETA_AJUSTES_ESCUCHA_CASCO,
            ETIQUETA_AJUSTES_VOLUMEN,
            ETIQUETA_AJUSTES_CRUCES,
            ETIQUETA_AJUSTES_PUENTES,
            ETIQUETA_AJUSTES_SALIDAS,
            ETIQUETA_AJUSTES_ROTONDAS,
            ETIQUETA_AJUSTES_ACTIVAR_COPILOTO,
        ).forEach { assertTrue(it, banco.hay(it)) }
    }

    @Test
    fun `conduccion lleva el cronometro con una sola vista previa y sin subtitulo`() {
        banco.ponerAjustes(seccion = SeccionAjustes.CONDUCCION)
        assertEquals(listOf(PrevistaAjustes.TRAMOS), previaActual())
        assertTrue(banco.hay(ETIQUETA_AJUSTES_CRONOMETRAR))
        // El título de la barra va en mayúsculas y, con un solo grupo, no hay subtítulo que lo repita.
        assertTrue("CONDUCCIÓN" in banco.todosLosTextos())
        assertFalse("Conducción" in banco.todosLosTextos())
    }

    @Test
    fun `mapa reune estilo capas mapas offline y regiones y el tema, y los mapas ya no estan en datos`() {
        banco.ponerAjustes(seccion = SeccionAjustes.MAPA)
        listOf(
            ETIQUETA_ORIENTACION_RUMBO,
            ETIQUETA_CAPA_PREFIJO + "satelite",
            ETIQUETA_AJUSTES_RELIEVE,
            ETIQUETA_AJUSTES_MAPAS,
            ETIQUETA_TEMA_PREFIJO + "oscuro",
        ).forEach { assertTrue(it, banco.hay(it)) }
        assertTrue("Mapas offline y regiones" in banco.todosLosTextos())
        assertEquals(listOf(PrevistaAjustes.MAPA), previaActual())

        // Otra pantalla, otro banco: una composición nueva sobre la misma actividad recuperaría el estado de la
        // anterior.
        val datos = BancoCompose()
        datos.ponerAjustes(seccion = SeccionAjustes.DATOS)
        assertFalse(datos.hay(ETIQUETA_AJUSTES_MAPAS))
    }

    @Test
    fun `grupos y datos lleva grupos copias y privacidad`() {
        var grupos = 0
        banco.ponerAjustes(seccion = SeccionAjustes.DATOS, acciones = AccionesAjustes(onGrupos = { grupos++ }))
        listOf(
            ETIQUETA_AJUSTES_GRUPOS,
            ETIQUETA_AJUSTES_COPIA_AUTOMATICA,
            ETIQUETA_AJUSTES_COPIAR_AHORA,
            ETIQUETA_AJUSTES_EXPORTAR,
            ETIQUETA_AJUSTES_IMPORTAR,
            ETIQUETA_AJUSTES_PRIVACIDAD,
        ).forEach { assertTrue(it, banco.hay(it)) }
        banco.pulsar(banco.conEtiqueta(ETIQUETA_AJUSTES_GRUPOS))
        assertEquals(1, grupos)
        assertTrue(banco.textoDe(ETIQUETA_AJUSTES_PRIVACIDAD).contains("Todo se queda en tu móvil"))
        assertTrue(previaActual().isEmpty())
    }

    @Test
    fun `al abrir la vista previa es la del primer grupo y pasa a la del ultimo grupo tocado`() {
        banco.ponerAjustes(seccion = SeccionAjustes.COPILOTO)
        assertEquals(listOf(PrevistaAjustes.COPILOTO), previaActual())
        banco.pulsarInterruptor(ETIQUETA_NOTAS_SIMPLIFICADAS)
        assertEquals(listOf(PrevistaAjustes.NOTAS), previaActual())
        banco.pulsar(banco.conEtiqueta(ETIQUETA_AJUSTES_MODO_PREFIJO + "silencio"))
        assertEquals(listOf(PrevistaAjustes.COPILOTO), previaActual())
    }

    @Test
    fun `en copiloto tocar un aviso de voz, una indicacion o la escucha cambia a su vista previa`() {
        banco.ponerAjustes(seccion = SeccionAjustes.COPILOTO)
        banco.pulsarInterruptor(ETIQUETA_AJUSTES_AUDIO_CASCO)
        assertEquals(listOf(PrevistaAjustes.VOZ), previaActual())
        banco.pulsarInterruptor(ETIQUETA_AJUSTES_CRUCES)
        assertEquals(listOf(PrevistaAjustes.INDICACIONES), previaActual())
        banco.pulsarInterruptor(ETIQUETA_AJUSTES_ACTIVAR_COPILOTO)
        assertEquals(listOf(PrevistaAjustes.ESCUCHA), previaActual())
        banco.pulsarInterruptor(ETIQUETA_AJUSTES_AUDIO_CASCO)
        assertEquals(listOf(PrevistaAjustes.VOZ), previaActual())
    }

    @Test
    fun `en mapa tocar el tema cambia a su vista previa y tocar el mapa vuelve a la del mapa`() {
        banco.ponerAjustes(seccion = SeccionAjustes.MAPA)
        assertEquals(listOf(PrevistaAjustes.MAPA), previaActual())
        banco.pulsar(banco.conEtiqueta(ETIQUETA_TEMA_PREFIJO + "claro"))
        assertEquals(listOf(PrevistaAjustes.TEMA), previaActual())
        banco.pulsar(banco.conEtiqueta(ETIQUETA_ORIENTACION_NORTE))
        assertEquals(listOf(PrevistaAjustes.MAPA), previaActual())
    }

    @Test
    fun `con una vista previa inicial la subpantalla se abre con la de ese grupo`() {
        // Un banco por pantalla: una composición nueva sobre la misma actividad recuperaría el estado de la anterior.
        listOf(
            Triple(SeccionAjustes.COPILOTO, "escucha", PrevistaAjustes.ESCUCHA),
            Triple(SeccionAjustes.MAPA, "tema", PrevistaAjustes.TEMA),
            Triple(SeccionAjustes.COPILOTO, "no-existe", PrevistaAjustes.COPILOTO),
        ).forEach { (seccion, previa, esperada) ->
            val pantalla = BancoCompose()
            pantalla.ponerAjustes(seccion = seccion, previa = previa)
            assertEquals(previa, listOf(esperada), previaActual(pantalla))
        }
    }

    @Test
    fun `las ocho claves antiguas se traducen a las cinco categorias nuevas`() {
        val esperadas =
            mapOf(
                "copiloto" to DestinoAjustes(SeccionAjustes.COPILOTO),
                "voz" to DestinoAjustes(SeccionAjustes.COPILOTO, "voz"),
                "escucha" to DestinoAjustes(SeccionAjustes.COPILOTO, "escucha"),
                "tramos" to DestinoAjustes(SeccionAjustes.CONDUCCION),
                "mapa" to DestinoAjustes(SeccionAjustes.MAPA),
                "tema" to DestinoAjustes(SeccionAjustes.MAPA, "tema"),
                "datos" to DestinoAjustes(SeccionAjustes.DATOS),
                "ayuda" to DestinoAjustes(SeccionAjustes.AYUDA),
            )
        esperadas.forEach { (clave, destino) -> assertEquals(clave, destino, SeccionAjustes.deClave(clave)) }
        SeccionAjustes.entries.forEach { assertEquals(DestinoAjustes(it), SeccionAjustes.deClave(it.clave)) }
        assertNull(SeccionAjustes.deClave("desconocida"))
    }

    @Test
    fun `toda clave antigua con vista previa existe como grupo de su categoria`() {
        listOf("voz", "escucha", "notas", "indicaciones", "tema").forEach { clave ->
            val destino = checkNotNull(SeccionAjustes.deClave(clave))
            val claves = destino.seccion.grupos().map { it.previa.clave }
            assertTrue("«$clave» no está en ${destino.seccion}: $claves", destino.previa in claves)
        }
    }
}
