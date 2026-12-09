package app.trombito.rallycopilot.ui.perfil

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import app.trombito.rallycopilot.domain.perfil.ConduccionPerfil
import app.trombito.rallycopilot.domain.perfil.TableroPiloto
import app.trombito.rallycopilot.motor.perfil.CarreteraUsada
import app.trombito.rallycopilot.motor.perfil.EstiloResumen
import app.trombito.rallycopilot.motor.perfil.Medallas
import app.trombito.rallycopilot.motor.perfil.NivelMedalla
import app.trombito.rallycopilot.motor.perfil.ResumenConduccion
import app.trombito.rallycopilot.motor.perfil.ResumenVias
import app.trombito.rallycopilot.motor.perfil.TipoVia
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

/** Un resumen con de todo: vías, tramos, tiempos y estilo con fuerzas G. */
private fun resumenRico(vias: ResumenVias? = viasDePrueba()) =
    ResumenConduccion(
        kmTotales = 620.0,
        viajes = 48,
        horas = 14.5,
        vias = vias,
        tramos = 4,
        records = 2,
        curvas = 800,
        carreterasDistintas = 12,
        mejorRachaSemanas = 5,
        viajeMasLargoKm = 85.0,
        viajesMadrugada = 6,
        viajesNocturnos = 1,
        estilo =
            EstiloResumen(
                km = 400.0,
                suavidad = 88,
                maxLateralG = 0.64f,
                maxFrenadaG = 0.5f,
                maxAceleracionG = 0.3f,
                frenadasPor100Km = 2.0,
                aceleracionesPor100Km = 1.0,
                curvasPor100Km = 4.0,
                fraccionSobreLimite = 0.02f,
                excesoMedioKmh = 6f,
            ),
    )

private fun viasDePrueba() =
    ResumenVias(
        kmPorTipo =
            mapOf(
                TipoVia.SECUNDARIA to 300.0,
                TipoVia.AUTOVIA to 120.0,
                TipoVia.URBANA to 80.0,
                TipoVia.PRINCIPAL to 40.0,
                TipoVia.OTRAS to 10.0,
            ),
        carreteras =
            listOf(
                CarreteraUsada("Ma-10", 180.0, TipoVia.SECUNDARIA),
                CarreteraUsada("Ma-13", 90.0, TipoVia.PRINCIPAL),
                CarreteraUsada("Carrer de la Constitució", 60.0, TipoVia.URBANA),
                CarreteraUsada("Ma-2141", 40.0, TipoVia.SECUNDARIA),
                CarreteraUsada("Ma-11", 30.0, TipoVia.SECUNDARIA),
                CarreteraUsada("Ma-12", 20.0, TipoVia.SECUNDARIA),
            ),
    )

private fun conduccionDePrueba(resumen: ResumenConduccion = resumenRico()) =
    ConduccionPerfil(resumen, Medallas.evaluar(resumen))

/** «Cómo conduces» y «Medallas» del perfil a 392 dp y 440 dpi, en tema oscuro y claro. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w392dp-h2400dp-440dpi")
class MedallasPerfilTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()
    private val estado =
        PerfilUiState(
            cargando = false,
            tablero = TableroPiloto(viajes = 3, kmTotales = 42.0, primerViajeMs = 1_000L),
            temporada = temporadaDePrueba(),
        )

    private fun poner(
        conduccion: ConduccionPerfil?,
        oscuro: Boolean,
    ) = banco.poner {
        RallyCopilotTheme(darkTheme = oscuro) {
            PerfilScreen(estado, AccionesPerfil(), pestanaInicial = PestanaPerfil.TEMPORADA, conduccion = conduccion)
        }
    }

    private fun textos(etiqueta: String) = banco.textos(banco.conEtiqueta(etiqueta))

    private fun hojas(nodo: SemanticsNode): List<SemanticsNode> = listOf(nodo) + nodo.children.flatMap(::hojas)

    /** Problemas de los textos de las dos tarjetas: elipsis, líneas perdidas, palabras partidas o fuera de caja. */
    private fun textosCortados(): List<String> =
        listOf(ETIQUETA_CONDUCE, ETIQUETA_MEDALLAS).flatMap { etiqueta ->
            val tarjeta = banco.conEtiqueta(etiqueta)
            val disposiciones = mutableListOf<TextLayoutResult>()
            hojas(tarjeta).forEach { n ->
                n.config
                    .getOrNull(SemanticsActions.GetTextLayoutResult)
                    ?.action
                    ?.invoke(disposiciones)
            }
            check(disposiciones.size >= 3) { "$etiqueta: sin textos medidos" }
            disposiciones.flatMap { d -> problemas(d).map { "«${d.layoutInput.text.text}» $it" } }
        }

    private fun problemas(d: TextLayoutResult): List<String> {
        val texto = d.layoutInput.text.text
        val fallos = mutableListOf<String>()
        if (d.multiParagraph.didExceedMaxLines) fallos += "pierde líneas"
        for (i in 0 until d.lineCount) {
            if (d.getLineRight(i) > d.multiParagraph.width + 1f) fallos += "la línea $i sale por la derecha"
            if (d.isLineEllipsized(i)) fallos += "elipsis en la línea $i"
            val fin = d.getLineEnd(i)
            val partida =
                i < d.lineCount - 1 && fin in 1 until texto.length && texto[fin - 1] != ' ' && texto[fin] != ' '
            if (partida) fallos += "palabra partida entre las líneas $i y ${i + 1}"
        }
        return fallos
    }

    @Test
    fun `cómo conduces enseña los tiempos con km horas y velocidad media`() {
        listOf(true, false).forEach { oscuro ->
            poner(conduccionDePrueba(), oscuro)
            assertEquals(listOf("Kilómetros", "620,0 km"), textos(ETIQUETA_CONDUCE_KM))
            assertEquals(listOf("Horas al volante", "14,5 h"), textos(ETIQUETA_CONDUCE_HORAS))
            assertEquals(listOf("Velocidad media", "43 km/h"), textos(ETIQUETA_CONDUCE_VELOCIDAD))
        }
    }

    @Test
    fun `cómo conduces enseña las cinco carreteras más usadas con sus km`() {
        poner(conduccionDePrueba(), oscuro = true)
        assertEquals(listOf("1. Ma-10", "180,0 km"), textos(ETIQUETA_CONDUCE_CARRETERA + 1))
        assertEquals(listOf("3. Carrer de la Constitució", "60,0 km"), textos(ETIQUETA_CONDUCE_CARRETERA + 3))
        assertEquals(listOf("5. Ma-11", "30,0 km"), textos(ETIQUETA_CONDUCE_CARRETERA + 5))
        assertFalse(banco.hay(ETIQUETA_CONDUCE_CARRETERA + 6))
    }

    @Test
    fun `cómo conduces reparte los km por tipo de vía`() {
        poner(conduccionDePrueba(), oscuro = false)
        assertEquals(listOf("Secundarias", "55 %"), textos(ETIQUETA_CONDUCE_TIPO + "secundaria"))
        assertEquals(listOf("Autovías", "22 %"), textos(ETIQUETA_CONDUCE_TIPO + "autovia"))
        assertEquals(listOf("Urbanas", "15 %"), textos(ETIQUETA_CONDUCE_TIPO + "urbana"))
        assertEquals(listOf("Carreteras principales", "7 %"), textos(ETIQUETA_CONDUCE_TIPO + "principal"))
        assertEquals(listOf("Caminos y otras", "2 %"), textos(ETIQUETA_CONDUCE_TIPO + "otras"))
    }

    @Test
    fun `sin datos de vias avisa pero deja los tiempos`() {
        poner(conduccionDePrueba(resumenRico(vias = null)), oscuro = true)
        assertTrue(banco.hay(ETIQUETA_CONDUCE_SIN_VIAS))
        assertTrue(banco.hay(ETIQUETA_CONDUCE_KM))
        assertFalse(banco.hay(ETIQUETA_CONDUCE_CARRETERA + 1))
    }

    @Test
    fun `las medallas salen en una rejilla con las conseguidas primero y el contador`() {
        listOf(true, false).forEach { oscuro ->
            val conduccion = conduccionDePrueba()
            poner(conduccion, oscuro)
            val todas = conduccion.medallas
            val conseguidas = todas.count { it.conseguida }
            assertTrue(conseguidas > 0 && conseguidas < todas.size)
            assertEquals(listOf("$conseguidas de ${todas.size}"), textos(ETIQUETA_MEDALLAS_CONTADOR))
            assertEquals(todas.size, banco.etiquetas(ETIQUETA_MEDALLA).count { it != ETIQUETA_MEDALLA_DETALLE })
            val y = { id: String -> banco.conEtiqueta(ETIQUETA_MEDALLA + id).boundsInRoot.top }
            val primeraConseguida = todas.first { it.conseguida }.medalla.id
            val primeraSinConseguir = todas.first { !it.conseguida }.medalla.id
            assertTrue(y(primeraConseguida) < y(primeraSinConseguir))
        }
    }

    @Test
    fun `cada medalla tiene objetivo de al menos 48 dp y se anuncia con su estado`() {
        val conduccion = conduccionDePrueba()
        poner(conduccion, oscuro = true)
        val minimoPx = 48 * 440 / 160f
        conduccion.medallas.forEach { e ->
            val nodo = banco.conEtiqueta(ETIQUETA_MEDALLA + e.medalla.id)
            assertTrue(banco.esPulsable(nodo))
            assertTrue("${e.medalla.id} mide ${nodo.size.height}", nodo.size.height >= minimoPx - 1f)
            val descripcion = banco.descripcion(nodo).orEmpty()
            assertTrue(descripcion.startsWith(e.medalla.nombre))
            assertEquals(!e.conseguida, descripcion.endsWith("sin conseguir"))
        }
        val kilometros = conduccion.medallas.first { it.medalla.id == "kilometros" }
        assertEquals(NivelMedalla.PLATA, kilometros.nivel)
        assertEquals("Kilómetros, nivel Plata", banco.descripcion(banco.conEtiqueta(ETIQUETA_MEDALLA + "kilometros")))
    }

    @Test
    fun `tocar una medalla conseguida enseña su descripcion y otro toque la cierra`() {
        poner(conduccionDePrueba(), oscuro = true)
        assertFalse(banco.hay(ETIQUETA_MEDALLA_DETALLE))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_MEDALLA + "seda"))
        val detalle = textos(ETIQUETA_MEDALLA_DETALLE)
        assertTrue(detalle.contains("Seda"))
        assertTrue(detalle.contains("Suavidad de 85 o más. Tus pasajeros no derraman el café."))
        assertFalse(detalle.any { it.startsWith("Cómo conseguirla") })
        banco.pulsar(banco.conEtiqueta(ETIQUETA_MEDALLA + "seda"))
        assertFalse(banco.hay(ETIQUETA_MEDALLA_DETALLE))
    }

    @Test
    fun `tocar una medalla sin conseguir enseña la pista de como conseguirla`() {
        poner(conduccionDePrueba(), oscuro = false)
        banco.pulsar(banco.conEtiqueta(ETIQUETA_MEDALLA + "pie_de_plomo"))
        val detalle = textos(ETIQUETA_MEDALLA_DETALLE)
        assertTrue(detalle.contains("Sin conseguir"))
        assertTrue(detalle.contains("Cómo conseguirla: Pasa más del 20 % del tiempo por encima del límite."))
    }

    @Test
    fun `sin conduccion no salen ni las medallas ni cómo conduces`() {
        poner(null, oscuro = true)
        assertFalse(banco.hay(ETIQUETA_MEDALLAS))
        assertFalse(banco.hay(ETIQUETA_CONDUCE))
        assertTrue(banco.hay(ETIQUETA_ESTILO))
    }

    @Test
    fun `sin medallas evaluables lo dice`() {
        poner(ConduccionPerfil(resumenRico(), emptyList()), oscuro = true)
        assertTrue(banco.hay(ETIQUETA_MEDALLAS_VACIO))
    }

    @Test
    fun `la temporada sigue primero y luego van cómo conduces el estilo y las medallas`() {
        poner(conduccionDePrueba(), oscuro = true)
        val ficha = banco.conEtiqueta(ETIQUETA_TEMPORADA_FICHA).boundsInRoot.top
        val conduce = banco.conEtiqueta(ETIQUETA_CONDUCE).boundsInRoot.top
        val estilo = banco.conEtiqueta(ETIQUETA_ESTILO).boundsInRoot.top
        val medallas = banco.conEtiqueta(ETIQUETA_MEDALLAS).boundsInRoot.top
        assertTrue(ficha < conduce && conduce < estilo && estilo < medallas)
    }

    @Test
    fun `ningun texto sale cortado a 392 dp y 440 dpi en claro y oscuro, con y sin detalle`() {
        listOf(true, false).forEach { oscuro ->
            poner(conduccionDePrueba(), oscuro)
            assertEquals(emptyList<String>(), textosCortados())
            banco.pulsar(banco.conEtiqueta(ETIQUETA_MEDALLA + "pie_de_plomo"))
            assertEquals(emptyList<String>(), textosCortados())
        }
    }

    @Test
    fun `una medalla sin nivel no anuncia nivel`() {
        poner(conduccionDePrueba(), oscuro = true)
        assertFalse(Medallas.todas.first { it.id == "seda" }.porNiveles)
        assertEquals("Seda, conseguida", banco.descripcion(banco.conEtiqueta(ETIQUETA_MEDALLA + "seda")))
    }
}
