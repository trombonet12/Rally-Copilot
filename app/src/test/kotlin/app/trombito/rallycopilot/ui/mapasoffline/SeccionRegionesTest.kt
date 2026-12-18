package app.trombito.rallycopilot.ui.mapasoffline

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.platform.testTag
import app.trombito.rallycopilot.domain.datos.DatosInstalados
import app.trombito.rallycopilot.domain.datos.EstadoDatosMapa
import app.trombito.rallycopilot.domain.region.EstadoRegion
import app.trombito.rallycopilot.domain.region.EstadoRegiones
import app.trombito.rallycopilot.ui.comun.BancoCompose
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

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class SeccionRegionesTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()

    private val baleares = regionCuadrada("es-ib", "Illes Balears", 39.0, 2.0, bytes = 200 * MB, instalada = true)
    private val aragon = regionCuadrada("es-ar", "Aragón", 40.0, -2.0, bytes = 300 * MB, bytesRelieve = 50 * MB)
    private val andalucia = regionCuadrada("es-an", "Andalucía", 36.0, -6.0, bytes = 400 * MB)

    // El mapa de pruebas es un recuadro vacío: guarda el callback del toque para simularlo desde el test.
    private var tocarMapa: (String?) -> Unit = {}
    private var regionesEnMapa: List<EstadoRegion> = emptyList()
    private var elegidaEnMapa: String? = null

    private val mapaFalso: ContenidoMapaRegiones = { regiones, elegida, onToque, modificador ->
        tocarMapa = onToque
        regionesEnMapa = regiones
        elegidaEnMapa = elegida
        Box(modificador.testTag("mapa-falso"))
    }

    private fun poner(
        regiones: List<EstadoRegion>,
        acciones: AccionesMapasOffline = AccionesMapasOffline(),
    ) = poner(EstadoRegiones(regiones), acciones)

    private fun poner(
        regiones: EstadoRegiones,
        acciones: AccionesMapasOffline = AccionesMapasOffline(),
    ) {
        val estado =
            MapasOfflineUiState(
                cargando = false,
                datos = EstadoDatosMapa(instalados = DatosInstalados("2026.10.1", 1_500_000_000, conSatelite = true)),
                regiones = regiones,
            )
        banco.poner { RallyCopilotTheme { MapasOfflineScreen(estado, acciones, mapaRegiones = mapaFalso) } }
    }

    private fun pulsarFila(id: String) = banco.pulsar(banco.conEtiqueta(ETIQUETA_REGION_PREFIJO + id))

    @Test
    fun `sin indice la seccion sale igualmente y dice que busca regiones`() {
        poner(emptyList())
        assertTrue(banco.hay(ETIQUETA_REGIONES))
        assertTrue(banco.hay(ETIQUETA_REGIONES_BUSCANDO))
        assertTrue("Buscando regiones…" in banco.textos(banco.conEtiqueta(ETIQUETA_REGIONES)))
        assertFalse(banco.hay(ETIQUETA_REGIONES_REINTENTAR))
        assertFalse(banco.hay("mapa-falso"))
    }

    @Test
    fun `mientras baja el indice sale Buscando regiones`() {
        poner(EstadoRegiones(buscando = true))
        assertTrue(banco.hay(ETIQUETA_REGIONES_BUSCANDO))
        assertFalse(banco.hay(ETIQUETA_REGIONES_ERROR))
    }

    @Test
    fun `si el indice falla sale el error con Reintentar y reintentar vuelve a bajarlo`() {
        var reintentos = 0
        poner(EstadoRegiones(errorIndice = true), AccionesMapasOffline(onReintentarRegiones = { reintentos++ }))
        assertTrue(banco.hay(ETIQUETA_REGIONES_ERROR))
        assertFalse(banco.hay(ETIQUETA_REGIONES_BUSCANDO))
        assertTrue("Reintentar" in banco.textos(banco.conEtiqueta(ETIQUETA_REGIONES)))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_REGIONES_REINTENTAR))
        assertEquals(1, reintentos)
    }

    @Test
    fun `con indice ya no sale ni la busqueda ni el error`() {
        poner(listOf(baleares))
        assertTrue(banco.hay("mapa-falso"))
        assertFalse(banco.hay(ETIQUETA_REGIONES_BUSCANDO))
        assertFalse(banco.hay(ETIQUETA_REGIONES_ERROR))
    }

    @Test
    fun `con regiones salen el mapa, la leyenda y una fila por comunidad en orden alfabetico`() {
        poner(listOf(baleares, aragon, andalucia))
        assertTrue(banco.hay(ETIQUETA_REGIONES))
        assertTrue(banco.hay("mapa-falso"))
        assertEquals(3, regionesEnMapa.size)
        val textos = banco.textos(banco.conEtiqueta(ETIQUETA_REGIONES))
        assertTrue("Regiones" in textos)
        listOf("Instalada", "Con actualización", "Descargando", "Sin descargar").forEach { assertTrue(it in textos) }
        assertEquals(
            listOf("mapas-region-es-an", "mapas-region-es-ar", "mapas-region-es-ib"),
            banco.etiquetas(ETIQUETA_REGION_PREFIJO),
        )
    }

    @Test
    fun `cada fila dice su estado y su tamano`() {
        val cataluna =
            regionCuadrada("es-ct", "Cataluña", 41.0, 1.0, bytes = 150 * MB, instalada = true, actualizable = true)
        poner(listOf(baleares, aragon, andalucia.copy(progreso = 0.42f), cataluna))

        fun fila(id: String) = banco.textos(banco.conEtiqueta(ETIQUETA_REGION_PREFIJO + id))
        assertTrue("Instalada · 200 MB" in fila("es-ib"))
        assertTrue("Sin descargar · 300 MB" in fila("es-ar"))
        assertTrue("Descargando 42 %" in fila("es-an"))
        assertTrue("Hay actualización · 150 MB" in fila("es-ct"))
    }

    @Test
    fun `tocar una comunidad en el mapa abre su hoja con los tamanos y Descargar`() {
        val descargadas = mutableListOf<String>()
        poner(listOf(baleares, aragon), AccionesMapasOffline(onDescargarRegion = { descargadas += it }))
        assertFalse(banco.hay(ETIQUETA_REGION_HOJA))
        tocarMapa("es-ar")
        banco.reposo()
        assertTrue(banco.hay(ETIQUETA_REGION_HOJA))
        assertEquals("es-ar", elegidaEnMapa)
        val textos = banco.todosLosTextos()
        assertTrue("Mapas y vías" in textos)
        assertTrue("Relieve" in textos)
        assertTrue("300 MB" in textos)
        assertTrue("50 MB" in textos)
        assertFalse(banco.hay(ETIQUETA_REGION_BORRAR))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_REGION_DESCARGAR))
        assertEquals(listOf("es-ar"), descargadas)
    }

    @Test
    fun `pulsar una fila de la lista abre la misma hoja`() {
        poner(listOf(baleares, aragon))
        pulsarFila("es-ib")
        assertTrue(banco.hay(ETIQUETA_REGION_HOJA))
        assertEquals("es-ib", elegidaEnMapa)
    }

    @Test
    fun `sin relieve publicado la hoja no lo menciona`() {
        poner(listOf(andalucia))
        pulsarFila("es-an")
        // La pantalla ya trae un «Relieve» propio (el de los datos de Mallorca): se mira solo la hoja de la comunidad.
        assertFalse("Relieve" in banco.textos(banco.conEtiqueta(ETIQUETA_REGION_HOJA)))
    }

    @Test
    fun `una comunidad instalada ofrece borrar con confirmacion y no descargar`() {
        val borradas = mutableListOf<String>()
        poner(listOf(baleares), AccionesMapasOffline(onBorrarRegion = { borradas += it }))
        pulsarFila("es-ib")
        assertFalse(banco.hay(ETIQUETA_REGION_DESCARGAR))
        assertFalse(banco.hay(ETIQUETA_REGION_ACTUALIZAR))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_REGION_BORRAR))
        assertEquals("el borrado pide confirmación", emptyList<String>(), borradas)
        assertTrue("¿Borrar Illes Balears?" in banco.todosLosTextos())
        banco.pulsar(banco.conEtiqueta(ETIQUETA_REGION_BORRAR_CONFIRMAR))
        assertEquals(listOf("es-ib"), borradas)
        assertFalse(banco.hay(ETIQUETA_REGION_HOJA))
    }

    @Test
    fun `una comunidad con actualizacion ofrece Actualizar y Borrar`() {
        val descargadas = mutableListOf<String>()
        poner(
            listOf(baleares.copy(actualizable = true)),
            AccionesMapasOffline(onDescargarRegion = { descargadas += it }),
        )
        pulsarFila("es-ib")
        assertFalse(banco.hay(ETIQUETA_REGION_DESCARGAR))
        assertTrue(banco.hay(ETIQUETA_REGION_BORRAR))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_REGION_ACTUALIZAR))
        assertEquals(listOf("es-ib"), descargadas)
    }

    @Test
    fun `descargando la hoja solo ensena el progreso`() {
        poner(listOf(aragon.copy(progreso = 0.6f)))
        pulsarFila("es-ar")
        assertTrue(banco.hay(ETIQUETA_REGION_PROGRESO))
        assertTrue("Descargando 60 %" in banco.todosLosTextos())
        assertFalse(banco.hay(ETIQUETA_REGION_DESCARGAR))
        assertFalse(banco.hay(ETIQUETA_REGION_ACTUALIZAR))
        assertFalse(banco.hay(ETIQUETA_REGION_BORRAR))
    }

    @Test
    fun `un toque en el mar no abre nada`() {
        poner(listOf(aragon))
        tocarMapa(null)
        banco.reposo()
        assertFalse(banco.hay(ETIQUETA_REGION_HOJA))
    }

    @Test
    fun `las filas y los botones de la hoja tienen nombre para TalkBack`() {
        poner(listOf(andalucia))
        assertEquals(0, banco.pulsablesSinNombre().size)
        pulsarFila("es-an")
        assertEquals(0, banco.pulsablesSinNombre().size)
    }

    @Test
    fun `una comunidad no disponible sale como Pronto y su hoja dice que se esta preparando`() {
        val descargadas = mutableListOf<String>()
        poner(
            listOf(baleares, andalucia.copy(disponible = false)),
            AccionesMapasOffline(onDescargarRegion = { descargadas += it }),
        )
        assertTrue("Pronto" in banco.textos(banco.conEtiqueta(ETIQUETA_REGION_PREFIJO + "es-an")))
        assertEquals(EstadoVisualRegion.PRONTO, andalucia.copy(disponible = false).estadoVisual())
        pulsarFila("es-an")
        assertTrue(banco.hay(ETIQUETA_REGION_PREPARANDO))
        assertTrue("Se está preparando" in banco.todosLosTextos())
        assertFalse(banco.hay(ETIQUETA_REGION_DESCARGAR))
        assertFalse(banco.hay(ETIQUETA_REGION_BORRAR))
        assertEquals(emptyList<String>(), descargadas)
    }

    @Test
    fun `cada estado se pinta de un color distinto`() {
        val colores = EstadoVisualRegion.entries.map(::colorDe)
        assertEquals(colores.size, colores.toSet().size)
    }
}
