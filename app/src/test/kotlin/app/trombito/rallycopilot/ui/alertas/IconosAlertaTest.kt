package app.trombito.rallycopilot.ui.alertas

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.motor.alertas.GravedadIncidencia
import app.trombito.rallycopilot.motor.alertas.Incidencia
import app.trombito.rallycopilot.motor.alertas.IncidenciaCercana
import app.trombito.rallycopilot.motor.alertas.MatizIncidencia
import app.trombito.rallycopilot.motor.alertas.SubtipoIncidencia
import app.trombito.rallycopilot.motor.alertas.TipoIncidencia
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant

/** Iconos, títulos e imágenes de mapa de radares e incidencias (iconografía 2.5). */
@RunWith(RobolectricTestRunner::class)
class IconosAlertaTest {
    private val recursos = ApplicationProvider.getApplicationContext<Context>().resources

    // ---- Radares

    @Test
    fun `cada clase de radar tiene su icono y su imagen, distintos entre si`() {
        val iconos = ClaseRadar.entries.map { iconoRadar(it) }
        assertEquals(ClaseRadar.entries.size, iconos.toSet().size)
        assertTrue(iconos.all { it != 0 })
        assertEquals(
            ClaseRadar.entries.size,
            ClaseRadar.entries
                .map { imagenRadar(it) }
                .toSet()
                .size,
        )
    }

    @Test
    fun `el radar marcado por ti tiene un icono propio y no usa el triangulo de cuidado`() {
        assertEquals(R.drawable.ic_radar_propio, iconoRadarPropio())
        assertNotEquals(R.drawable.ic_nota_cuidado, iconoRadarPropio())
        assertFalse(iconoRadarPropio() in ClaseRadar.entries.map { iconoRadar(it) })
    }

    // ---- Incidencias

    @Test
    fun `cada subtipo tiene su icono, salvo el firme en mal estado que usa el del baden`() {
        val iconos = SubtipoIncidencia.entries.associateWith { iconoSubtipo(it) }
        assertTrue(iconos.values.all { it != 0 })
        assertEquals(R.drawable.ic_nota_baden, iconos.getValue(SubtipoIncidencia.FIRME_DETERIORADO))
        assertEquals(SubtipoIncidencia.entries.size, iconos.values.toSet().size)
        val deTipo = TipoIncidencia.entries.map { iconoIncidencia(it) }
        assertTrue("un subtipo no repite el icono de un tipo", iconos.values.none { it in deTipo })
    }

    @Test
    fun `los seis tipos tienen icono distinto y ninguno repite el triangulo de cuidado`() {
        val iconos = TipoIncidencia.entries.map { iconoIncidencia(it) }
        assertEquals(TipoIncidencia.entries.size, iconos.toSet().size)
        assertFalse(R.drawable.ic_nota_cuidado in iconos)
        assertFalse(R.drawable.ic_modo_alertas in iconos)
    }

    @Test
    fun `un subtipo solo cambia el icono dentro de su tipo`() {
        val meteo = TipoIncidencia.METEO
        assertEquals(R.drawable.ic_alerta_desprendimiento, iconoIncidencia(meteo, SubtipoIncidencia.DESPRENDIMIENTO))
        assertEquals(R.drawable.ic_alerta_averiado, iconoIncidencia(TipoIncidencia.OTRA, SubtipoIncidencia.AVERIADO))
        // Un corte con un subtipo de meteo (no debería pasar) sigue siendo el icono del corte.
        val corte = iconoIncidencia(TipoIncidencia.CORTE, SubtipoIncidencia.DESPRENDIMIENTO)
        assertEquals(R.drawable.ic_alerta_corte, corte)
        assertEquals(R.drawable.ic_alerta_meteo, iconoIncidencia(meteo, null))
    }

    @Test
    fun `cada subtipo y cada matiz tienen un nombre hablado distinto para TalkBack`() {
        val subtipos = SubtipoIncidencia.entries.map { recursos.getString(tituloSubtipo(it)) }
        assertTrue(subtipos.all { it.isNotBlank() })
        assertEquals(subtipos.size, subtipos.toSet().size)
        val matices = MatizIncidencia.entries.map { recursos.getString(tituloMatiz(it)) }
        assertTrue(matices.all { it.isNotBlank() })
        assertEquals(matices.size, matices.toSet().size)
    }

    @Test
    fun `el titulo es el del subtipo si lo hay y si no el del tipo`() {
        assertEquals(R.string.alerta_subtipo_niebla, tituloIncidencia(TipoIncidencia.METEO, SubtipoIncidencia.NIEBLA))
        assertEquals(R.string.alerta_incidencia_meteo, tituloIncidencia(TipoIncidencia.METEO))
        assertEquals(R.string.alerta_incidencia_otra, tituloIncidencia(TipoIncidencia.OTRA, SubtipoIncidencia.NIEBLA))
    }

    @Test
    fun `cada matiz tiene su icono y el carril estrecho usa el aviso de via estrecha`() {
        val iconos = MatizIncidencia.entries.map { iconoMatiz(it) }
        assertEquals(MatizIncidencia.entries.size, iconos.toSet().size)
        assertEquals(R.drawable.ic_nota_estrecha, iconoMatiz(MatizIncidencia.CARRIL_ESTRECHO))
    }

    // ---- Imágenes registradas en el mapa

    @Test
    fun `las imagenes registradas tienen nombres unicos y un icono real`() {
        val imagenes = imagenesDeIncidencias()
        assertEquals(imagenes.size, imagenes.map { it.nombre }.toSet().size)
        assertTrue(imagenes.all { it.icono != 0 })
    }

    @Test
    fun `hay una imagen normal y una grave por cada tipo y subtipo, y las obras tambien programadas`() {
        val imagenes = imagenesDeIncidencias().associateBy { it.nombre }
        val iconos = TipoIncidencia.entries.size + SubtipoIncidencia.entries.size
        // Cada icono en normal y grave, y las obras además en programada normal y programada grave.
        assertEquals(iconos * 2 + 2, imagenes.size)
        assertTrue(imagenes.getValue("incidencia-obras-programada").programada)
        assertTrue(imagenes.getValue("incidencia-obras-grave-programada").grave)
        assertFalse(imagenes.containsKey("incidencia-meteo-programada"))
        assertTrue(imagenes.getValue("incidencia-corte-grave").grave)
        assertEquals(R.drawable.ic_alerta_desprendimiento, imagenes.getValue("incidencia-desprendimiento").icono)
    }

    @Test
    @Suppress("NestedBlockDepth") // recorre tipos y variantes comprobando cada imagen
    fun `todo marcador posible usa una imagen que se registra`() {
        val registradas = imagenesDeIncidencias().map { it.nombre }.toSet()
        val subtipos: List<SubtipoIncidencia?> = listOf(null) + SubtipoIncidencia.entries
        for (tipo in TipoIncidencia.entries) {
            for (subtipo in subtipos) {
                for (gravedad in listOf(null, GravedadIncidencia.ALTA)) {
                    for (programada in listOf(false, true)) {
                        val m = marcador(tipo, subtipo, gravedad, programada)
                        assertTrue("$tipo $subtipo $gravedad $programada", imagenDeMarcador(m) in registradas)
                    }
                }
            }
        }
    }

    @Test
    fun `corte accidente y gravedad alta son graves y el resto no`() {
        assertTrue(esIncidenciaGrave(TipoIncidencia.CORTE, null))
        assertTrue(esIncidenciaGrave(TipoIncidencia.ACCIDENTE, GravedadIncidencia.BAJA))
        assertTrue(esIncidenciaGrave(TipoIncidencia.OBRAS, GravedadIncidencia.ALTA))
        assertFalse(esIncidenciaGrave(TipoIncidencia.OBRAS, GravedadIncidencia.MEDIA))
        assertFalse(esIncidenciaGrave(TipoIncidencia.METEO, null))
    }

    @Test
    fun `el nombre de la imagen lleva subtipo, gravedad y programada, y sin ellos es el del tipo`() {
        assertEquals("incidencia-obras", imagenMarcador(TipoIncidencia.OBRAS))
        assertEquals("incidencia-niebla", imagenMarcador(TipoIncidencia.METEO, SubtipoIncidencia.NIEBLA))
        assertEquals("incidencia-meteo-grave", imagenMarcador(TipoIncidencia.METEO, null, grave = true))
        assertEquals("incidencia-obras-programada", imagenMarcador(TipoIncidencia.OBRAS, programada = true))
        // Un subtipo que no es del tipo se ignora.
        assertEquals("incidencia-corte", imagenMarcador(TipoIncidencia.CORTE, SubtipoIncidencia.NIEBLA))
    }

    // ---- Del dato al marcador

    private fun marcador(
        tipo: TipoIncidencia,
        subtipo: SubtipoIncidencia? = null,
        gravedad: GravedadIncidencia? = null,
        programada: Boolean = false,
    ) = MarcadorIncidencia(
        id = "m",
        tipo = tipo,
        lat = 39.7,
        lon = 2.9,
        descripcion = "d",
        carretera = null,
        enRuta = false,
        subtipo = subtipo,
        gravedad = gravedad,
        programada = programada,
    )

    private val ahora = Instant.parse("2026-12-11T10:00:00Z")

    private fun cercana(
        tipo: TipoIncidencia,
        inicio: Instant?,
        subtipo: SubtipoIncidencia? = null,
        matiz: MatizIncidencia? = null,
        gravedad: GravedadIncidencia? = null,
    ) = IncidenciaCercana(
        Incidencia(
            id = "i",
            tipo = tipo,
            puntos = listOf(PuntoGeo(39.7, 2.9)),
            carretera = "Ma-10",
            descripcion = "d",
            inicio = inicio,
            fin = null,
            gravedad = gravedad,
            subtipo = subtipo,
            matiz = matiz,
        ),
        enRuta = true,
        distanciaM = 500.0,
    )

    @Test
    fun `el marcador lleva el subtipo, el matiz y la gravedad de la incidencia`() {
        val m =
            marcadoresDe(
                listOf(
                    cercana(
                        TipoIncidencia.METEO,
                        null,
                        SubtipoIncidencia.INUNDACION,
                        MatizIncidencia.DESVIO,
                        GravedadIncidencia.ALTA,
                    ),
                ),
                ahora,
            ).single()
        assertEquals(SubtipoIncidencia.INUNDACION, m.subtipo)
        assertEquals(MatizIncidencia.DESVIO, m.matiz)
        assertEquals(GravedadIncidencia.ALTA, m.gravedad)
        assertFalse(m.programada)
    }

    @Test
    fun `solo es programada una obra que empieza mas adelante`() {
        val futura = ahora.plusSeconds(86_400)
        val pasada = ahora.minusSeconds(86_400)

        fun programada(
            tipo: TipoIncidencia,
            inicio: Instant?,
        ) = marcadoresDe(listOf(cercana(tipo, inicio)), ahora).single().programada
        assertTrue(programada(TipoIncidencia.OBRAS, futura))
        assertFalse(programada(TipoIncidencia.OBRAS, pasada))
        assertFalse(programada(TipoIncidencia.OBRAS, null))
        assertFalse(programada(TipoIncidencia.ACCIDENTE, futura))
    }

    @Test
    fun `el bocadillo de una obra programada lo dice y el de una normal no`() {
        val programada = ContenidoBocadillo.Incidencia(TipoIncidencia.OBRAS, programada = true)
        assertEquals("Obras, programada", textoBocadillo(recursos, programada))
        assertEquals("Obras", textoBocadillo(recursos, programada.copy(programada = false)))
        val averiado = ContenidoBocadillo.Incidencia(TipoIncidencia.OTRA, subtipo = SubtipoIncidencia.AVERIADO)
        assertEquals("Vehículo averiado", textoBocadillo(recursos, averiado))
    }

    @Test
    fun `el matiz solo acompana al bocadillo de la incidencia tocada`() {
        val tocada =
            ContenidoBocadillo.Incidencia(TipoIncidencia.OBRAS, completo = true, matiz = MatizIncidencia.DESVIO)
        assertEquals(MatizIncidencia.DESVIO, matizDelBocadillo(tocada))
        assertEquals(null, matizDelBocadillo(tocada.copy(completo = false)))
        assertEquals(null, matizDelBocadillo(ContenidoBocadillo.Radar(ClaseRadar.FIJO, 80, false)))
    }

    @Test
    fun `la linea de detalle de la incidencia tocada empieza por el nombre del matiz`() {
        val tocada =
            ContenidoBocadillo.Incidencia(
                TipoIncidencia.OBRAS,
                carretera = "Ma-13",
                completo = true,
                matiz = MatizIncidencia.CIRCULACION_ALTERNA,
            )
        assertEquals(listOf("Circulación alterna · Ma-13"), lineasDetalleBocadillo(recursos, tocada))
        assertEquals(listOf("Ma-13"), lineasDetalleBocadillo(recursos, tocada.copy(matiz = null)))
        // La que se acerca no lleva matiz.
        assertEquals(listOf("Ma-13"), lineasDetalleBocadillo(recursos, tocada.copy(completo = false)))
    }

    @Test
    fun `el banner usa el icono y el titulo del subtipo`() {
        val aviso = AvisoAlerta.Incidencia(TipoIncidencia.OTRA, "Ma-13", 300, SubtipoIncidencia.INCENDIO)
        assertEquals(R.drawable.ic_alerta_incendio, iconoDeAviso(aviso))
        assertEquals("Incendio", tituloAviso(recursos, aviso))
        assertEquals("OTRA", claveDeAviso(aviso))
    }
}
