package app.trombito.rallycopilot.ui.mapasoffline

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import app.trombito.rallycopilot.domain.datos.DatosInstalados
import app.trombito.rallycopilot.domain.datos.EstadoDatosMapa
import app.trombito.rallycopilot.domain.region.EstadoRegion
import app.trombito.rallycopilot.domain.region.EstadoRegiones
import app.trombito.rallycopilot.domain.region.ProgresoCapas
import app.trombito.rallycopilot.motor.region.CapaRegion
import app.trombito.rallycopilot.motor.region.CapasRegion
import app.trombito.rallycopilot.motor.region.NivelSatelite
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.ETIQUETA_SEGMENTO
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.comun.regionCuadrada
import app.trombito.rallycopilot.ui.theme.RallyCopilotTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val MB = 1024L * 1024L
private const val GB = 1024L * MB

/** La hoja de una comunidad con su descarga por capas: relieve, satélite, tamaños, confirmación y progreso. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class CapasRegionTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()

    private val tamanosSatelite = mapOf(NivelSatelite.GENERAL to 350 * MB, NivelSatelite.DETALLADO to 3 * GB)

    private val aragon =
        regionCuadrada(
            "es-ar",
            "Aragón",
            40.0,
            -2.0,
            bytes = 300 * MB,
            bytesRelieve = 50 * MB,
            bytesSatelite = tamanosSatelite,
        )

    private val mapaFalso: ContenidoMapaRegiones = { _, _, _, modificador -> Box(modificador.testTag("mapa-falso")) }

    private fun poner(
        region: EstadoRegion,
        acciones: AccionesMapasOffline = AccionesMapasOffline(),
        espacio: Long = Long.MAX_VALUE,
    ) {
        val estado =
            MapasOfflineUiState(
                cargando = false,
                datos = EstadoDatosMapa(instalados = DatosInstalados("2026.10.1", 1_500_000_000, conSatelite = true)),
                regiones = EstadoRegiones(listOf(region), espacioSatelite = espacio),
            )
        banco.poner { RallyCopilotTheme { MapasOfflineScreen(estado, acciones, mapaRegiones = mapaFalso) } }
        banco.pulsar(banco.conEtiqueta(ETIQUETA_REGION_PREFIJO + region.id))
    }

    /** El segmento del selector de satélite (la pantalla trae otros selectores con las mismas etiquetas). */
    private fun segmento(indice: Int) = segmentos().getOrNull(indice) ?: error("No hay segmento $indice en el satélite")

    private fun segmentos() =
        banco
            .descendientes(banco.conEtiqueta(ETIQUETA_CAPA_SATELITE))
            .filter { it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith(ETIQUETA_SEGMENTO) == true }

    @Test
    fun `la hoja ensena cada capa con su tamano antes de descargar`() {
        poner(aragon)

        val textos = banco.todosLosTextos()
        assertTrue("Qué descargar" in textos)
        assertTrue("Mapas y vías" in textos)
        assertTrue("300 MB" in textos)
        assertTrue("Relieve" in textos)
        assertTrue("50 MB" in textos)
        assertTrue("Satélite" in textos)
        listOf("Sin satélite", "General", "Detallado").forEach { assertTrue(it in textos) }
        assertTrue(textos.any { it.startsWith("General: ") && "350 MB" in it })
        assertTrue(textos.any { it.startsWith("Detallado: ") && "3,0 GB" in it })
        assertTrue(banco.hay(ETIQUETA_CAPA_RELIEVE))
        assertTrue(banco.hay(ETIQUETA_CAPA_SATELITE))
    }

    @Test
    fun `sin elegir capas Descargar baja solo mapas y vias como siempre`() {
        val descargadas = mutableListOf<String>()
        val capas = mutableListOf<Pair<String, CapasRegion>>()
        val acciones =
            AccionesMapasOffline(
                onDescargarRegion = { descargadas += it },
                onDescargarCapas = { i, c -> capas += i to c },
            )
        poner(aragon, acciones)

        assertFalse("sin capas extra no hay total aparte", banco.hay(ETIQUETA_REGION_TOTAL))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_REGION_DESCARGAR))

        assertEquals(listOf("es-ar"), descargadas)
        assertTrue(capas.isEmpty())
    }

    @Test
    fun `elegir el relieve suma su tamano y lo pide sin confirmar si es pequeno`() {
        val capas = mutableListOf<Pair<String, CapasRegion>>()
        poner(aragon, AccionesMapasOffline(onDescargarCapas = { i, c -> capas += i to c }))

        banco.pulsar(banco.conEtiqueta(ETIQUETA_CAPA_RELIEVE))

        assertTrue("Se descargarán 350 MB" in banco.textos(banco.conEtiqueta(ETIQUETA_REGION_TOTAL)))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_REGION_DESCARGAR))
        assertEquals(listOf("es-ar" to CapasRegion(relieve = true)), capas)
    }

    @Test
    fun `las capas grandes piden confirmar y solo se descargan al confirmar`() {
        val capas = mutableListOf<Pair<String, CapasRegion>>()
        poner(aragon, AccionesMapasOffline(onDescargarCapas = { i, c -> capas += i to c }))

        banco.pulsar(banco.conEtiqueta(ETIQUETA_CAPA_RELIEVE))
        banco.pulsar(segmento(2))
        assertTrue(banco.textos(banco.conEtiqueta(ETIQUETA_REGION_TOTAL)).any { "3,3 GB" in it })
        banco.pulsar(banco.conEtiqueta(ETIQUETA_REGION_DESCARGAR))

        assertTrue("Descarga grande" in banco.todosLosTextos())
        assertTrue(capas.isEmpty())
        banco.pulsar(banco.conEtiqueta(ETIQUETA_REGION_CONFIRMAR_DESCARGA))
        assertEquals(listOf("es-ar" to CapasRegion(relieve = true, satelite = NivelSatelite.DETALLADO)), capas)
    }

    @Test
    fun `no confirmar la descarga grande no baja nada`() {
        val capas = mutableListOf<Pair<String, CapasRegion>>()
        poner(aragon, AccionesMapasOffline(onDescargarCapas = { i, c -> capas += i to c }))

        banco.pulsar(segmento(1))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_REGION_DESCARGAR))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_REGION_CONFIRMAR_CANCELAR))

        assertTrue(capas.isEmpty())
        assertFalse(banco.hay(ETIQUETA_REGION_CONFIRMAR_DESCARGA))
    }

    @Test
    fun `un satelite que no cabe avisa y no se puede descargar`() {
        poner(aragon, espacio = 1 * GB)

        banco.pulsar(segmento(2))

        assertTrue(banco.hay(ETIQUETA_CAPA_SATELITE_NO_CABE))
        assertFalse(banco.estaHabilitado(banco.conEtiqueta(ETIQUETA_REGION_DESCARGAR)))

        banco.pulsar(segmento(1))
        assertFalse("el general sí cabe", banco.hay(ETIQUETA_CAPA_SATELITE_NO_CABE))
        assertTrue(banco.estaHabilitado(banco.conEtiqueta(ETIQUETA_REGION_DESCARGAR)))
    }

    @Test
    fun `sin relieve publicado ni satelite estimado la hoja solo trae mapas y vias`() {
        poner(regionCuadrada("es-an", "Andalucía", 36.0, -6.0, bytes = 400 * MB))

        assertFalse(banco.hay(ETIQUETA_CAPA_RELIEVE))
        assertFalse(banco.hay(ETIQUETA_CAPA_SATELITE))
        assertTrue(banco.hay(ETIQUETA_REGION_DESCARGAR))
    }

    @Test
    fun `una comunidad instalada deja anadir capas despues`() {
        val capas = mutableListOf<Pair<String, CapasRegion>>()
        val instalada = aragon.copy(instalada = true)
        poner(instalada, AccionesMapasOffline(onDescargarCapas = { i, c -> capas += i to c }))

        assertFalse("nada que bajar de entrada", banco.hay(ETIQUETA_REGION_DESCARGAR))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_CAPA_RELIEVE))
        assertTrue(banco.hay(ETIQUETA_REGION_DESCARGAR))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_REGION_DESCARGAR))

        assertEquals(listOf("es-ar" to CapasRegion(relieve = true)), capas)
    }

    @Test
    fun `con relieve y satelite general instalados se pueden quitar y subir a detallado`() {
        val quitadas = mutableListOf<Pair<String, CapaRegion>>()
        val capas = mutableListOf<Pair<String, CapasRegion>>()
        val instalada =
            aragon.copy(
                instalada = true,
                relieveInstalado = true,
                sateliteInstalado = NivelSatelite.GENERAL,
                bytesSateliteInstalado = 300 * MB,
                bytesSatelite = mapOf(NivelSatelite.GENERAL to 0L, NivelSatelite.DETALLADO to 2 * GB),
            )
        poner(
            instalada,
            AccionesMapasOffline(
                onQuitarCapa = { i, c -> quitadas += i to c },
                onDescargarCapas = { i, c -> capas += i to c },
            ),
        )

        val textos = banco.todosLosTextos()
        assertTrue("Instalado · 50 MB" in textos)
        assertTrue("General instalado · 300 MB" in textos)
        assertTrue("Sin cambios" in textos && "Detallado" in textos)
        assertFalse("el general ya está", "General" in textos)

        banco.pulsar(banco.conEtiqueta(ETIQUETA_CAPA_RELIEVE_QUITAR))
        assertTrue("el quitado pide confirmar", quitadas.isEmpty())
        banco.pulsar(banco.conEtiqueta(ETIQUETA_CAPA_QUITAR_CONFIRMAR))
        assertEquals(listOf("es-ar" to CapaRegion.RELIEVE), quitadas)

        banco.pulsar(segmento(1))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_REGION_DESCARGAR))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_REGION_CONFIRMAR_DESCARGA))
        assertEquals(listOf("es-ar" to CapasRegion(satelite = NivelSatelite.DETALLADO)), capas)
    }

    @Test
    fun `quitar el satelite pide confirmar y lo quita`() {
        val quitadas = mutableListOf<Pair<String, CapaRegion>>()
        val instalada =
            aragon.copy(
                instalada = true,
                sateliteInstalado = NivelSatelite.DETALLADO,
                bytesSateliteInstalado = 3 * GB,
            )
        poner(instalada, AccionesMapasOffline(onQuitarCapa = { i, c -> quitadas += i to c }))

        assertTrue("Detallado instalado · 3,0 GB" in banco.todosLosTextos())
        assertTrue("con el detallado no hay nada que añadir", segmentos().isEmpty())
        banco.pulsar(banco.conEtiqueta(ETIQUETA_CAPA_SATELITE_QUITAR))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_CAPA_QUITAR_CONFIRMAR))

        assertEquals(listOf("es-ar" to CapaRegion.SATELITE), quitadas)
    }

    @Test
    fun `descargando se ve el progreso de cada capa y se puede cancelar`() {
        val canceladas = mutableListOf<String>()
        val bajando =
            aragon.copy(
                progreso = 0.5f,
                capas = ProgresoCapas(datos = 0.8f, relieve = 0.1f, satelite = 0.25f),
            )
        poner(bajando, AccionesMapasOffline(onCancelarRegion = { canceladas += it }))

        val textos = banco.todosLosTextos()
        assertTrue("Mapas y vías · 80 %" in textos)
        assertTrue("Relieve · 10 %" in textos)
        assertTrue("Satélite · 25 %" in textos)
        assertTrue(banco.hay(ETIQUETA_CAPA_PROGRESO_PREFIJO + "datos"))
        assertTrue(banco.hay(ETIQUETA_CAPA_PROGRESO_PREFIJO + "relieve"))
        assertTrue(banco.hay(ETIQUETA_CAPA_PROGRESO_PREFIJO + "satelite"))
        assertFalse(banco.hay(ETIQUETA_REGION_DESCARGAR))
        assertFalse(banco.hay(ETIQUETA_REGION_BORRAR))

        banco.pulsar(banco.conEtiqueta(ETIQUETA_REGION_CANCELAR))
        assertEquals(listOf("es-ar"), canceladas)
    }

    @Test
    fun `solo el satelite descargando tambien ensena su progreso y avisa si espera WiFi`() {
        val bajando = aragon.copy(instalada = true, capas = ProgresoCapas(satelite = 0.0f, sateliteEsperando = true))
        poner(bajando)

        assertTrue("Satélite · esperando WiFi" in banco.todosLosTextos())
        assertFalse(banco.hay(ETIQUETA_REGION_PROGRESO))
        assertTrue(banco.hay(ETIQUETA_REGION_CANCELAR))
    }

    @Test
    fun `los controles de las capas tienen nombre para TalkBack`() {
        poner(aragon.copy(instalada = true, relieveInstalado = true, sateliteInstalado = NivelSatelite.GENERAL))

        assertEquals(0, banco.pulsablesSinNombre().size)
    }
}
