package app.trombito.rallycopilot.ui.maniobras

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.domain.ajustes.TamanoTextoConduccion
import app.trombito.rallycopilot.motor.ruta.FrasesManiobra
import app.trombito.rallycopilot.motor.ruta.Maniobra
import app.trombito.rallycopilot.motor.ruta.TipoManiobra
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.navegacion.guiado.abreviarVias
import app.trombito.rallycopilot.ui.navegacion.guiado.calleDeFrase
import app.trombito.rallycopilot.ui.navegacion.guiado.quitarCalle
import app.trombito.rallycopilot.ui.navegacion.guiado.separarViaDeFrase
import app.trombito.rallycopilot.ui.theme.LocalTamanoTextoConduccion
import app.trombito.rallycopilot.ui.theme.RallyCopilotTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule

/**
 * Anchos del banner: 309 dp (el de 336 recortado un 8 %: margen para una fuente más ancha que la de Robolectric, como
 * la de MIUI en el Poco F3), el del móvil más estrecho que soporta el layout (360 dp menos 24 de márgenes) y el de
 * 393 dp.
 */
internal val ANCHOS_BANNER_DP = listOf(309, 336, 369)
internal val LETRAS = listOf(1f, 1.3f)

/** Apaisado del móvil más pequeño (640 dp de pantalla) menos 24 de márgenes. */
internal const val ANCHO_APAISADO_DP = 616
internal const val NOMBRES_HABITUALES = 4

/** Lo que pinta el banner para una maniobra: la frase, la placa, la frase de la ficha «Luego» y la calle (aparte). */
data class Caso(
    val tipo: TipoManiobra,
    val frase: String,
    val via: String?,
    val siguiente: String,
    val calle: String? = null,
    val tipoSiguiente: TipoManiobra = TipoManiobra.DERECHA,
    val siguienteSalida: Int? = null,
    val siguienteVia: String? = null,
)

/** Lo común de los tests del texto largo del banner: los casos del glosario y las comprobaciones de ajuste. */
abstract class BannerTextoBase {
    @get:Rule val limpieza = LimpiezaCompose()

    protected val banco = BancoCompose()

    /** Todas las frases distintas que puede mostrar el banner con lo que genera el glosario. */
    protected val glosario: List<Caso> =
        buildSet {
            for (tipo in TipoManiobra.entries) {
                for (salida in listOf<Int?>(null) + (1..10)) {
                    for (vias in listOf(emptyList(), listOf("Ma-10"), listOf("AP-1234a"), listOf("Carrer Major"))) {
                        for (conVia in listOf(true, false)) {
                            for (conCruce in listOf(true, false)) {
                                val m = Maniobra(tipo, "Gira a la izquierda", vias, 0, 1, 100.0, 10.0, salida)
                                val completa = FrasesManiobra.frase(m, conVia, conCruce)
                                val (sinPlaca, via) = separarViaDeFrase(completa, vias)
                                val calle = calleDeFrase(completa, vias)
                                add(
                                    Caso(
                                        tipo,
                                        quitarCalle(sinPlaca, calle),
                                        via,
                                        quitarCalle(completa, calle),
                                        calle?.let(::abreviarVias),
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }.toList()

    protected val corta = Caso(TipoManiobra.RECTO, "recto", null, "recto")

    @Suppress("LongParameterList") // un parámetro por eje de la matriz de pruebas (letra, ancho, tema, tamaño)
    protected fun montar(
        casos: List<Caso>,
        oscuro: Boolean,
        letra: Float,
        anchoDp: Int,
        compacto: Boolean = false,
        tamano: TamanoTextoConduccion = TamanoTextoConduccion.PREDETERMINADO,
    ) = banco.poner {
        val densidad = LocalDensity.current
        CompositionLocalProvider(
            LocalDensity provides Density(densidad.density, fontScale = letra),
            LocalTamanoTextoConduccion provides tamano,
        ) {
            RallyCopilotTheme(darkTheme = oscuro) {
                Column(Modifier.width(anchoDp.dp).verticalScroll(rememberScrollState())) {
                    casos.forEach {
                        BannerManiobra(
                            tipo = it.tipo,
                            distanciaM = 1234.0,
                            frase = it.frase,
                            siguiente = if (compacto) null else it.tipoSiguiente to it.siguiente,
                            via = it.via,
                            compacto = compacto,
                            siguienteSalida = it.siguienteSalida,
                            siguienteVia = it.siguienteVia,
                            calle = it.calle,
                        )
                    }
                }
            }
        }
    }

    protected fun etiquetados(etiqueta: String): List<SemanticsNode> =
        banco.nodos().filter { it.config.getOrNull(SemanticsProperties.TestTag) == etiqueta }

    protected fun descendientes(nodo: SemanticsNode): List<SemanticsNode> =
        nodo.children.flatMap { listOf(it) + descendientes(it) }

    protected fun disposicion(nodo: SemanticsNode): TextLayoutResult? {
        val lista = mutableListOf<TextLayoutResult>()
        nodo.config
            .getOrNull(SemanticsActions.GetTextLayoutResult)
            ?.action
            ?.invoke(lista)
        return lista.firstOrNull()
    }

    /**
     * Cabe partido solo entre palabras: letra normal, hasta [maxLineas] líneas, sin «…» ni palabras cortadas. La frase
     * del banner vertical va en [LINEAS_FRASE] líneas; la del apaisado y la ficha «Luego», en una.
     */
    protected fun problemasDeAjuste(
        d: TextLayoutResult,
        maxLineas: Int,
    ): List<String> {
        val fallos = mutableListOf<String>()
        if (!d.layoutInput.softWrap) fallos += "no parte la línea"
        if (d.lineCount > maxLineas) fallos += "${d.lineCount} líneas"
        // `hasVisualOverflow` no vale: el texto mide lo que ocupa y no el ancho que se le dio, y lo marca siempre.
        // Se mira si faltan líneas (didExceedMaxLines) o se recorta en vertical; el ancho lo cubren las líneas.
        val m = d.multiParagraph
        if (m.didExceedMaxLines) fallos += "no caben las líneas (caja ${m.width} px, ${m.lineCount} líneas)"
        if (d.size.height < m.height - 1f) {
            val e = d.layoutInput.style
            fallos += "altura recortada ${d.size} de ${m.height} (${d.lineCount} líneas, letra ${e.fontSize}, " +
                "alto de línea ${e.lineHeight}, escala ${d.layoutInput.density.fontScale})"
        }
        fallos += problemasComunes(d)
        return fallos
    }

    protected fun problemasComunes(d: TextLayoutResult): List<String> {
        val fallos = mutableListOf<String>()
        val texto = d.layoutInput.text.text
        val ajustado = d.layoutInput.softWrap
        for (i in 0 until d.lineCount) {
            if (d.isLineEllipsized(i)) fallos += "elipsis en la línea $i"
            if (ajustado && d.getLineRight(i) > d.size.width + 1f) fallos += "la línea $i sale por la derecha"
            // Un salto de línea solo vale justo después de un espacio: si no, parte una palabra.
            if (ajustado && i > 0 && texto[d.getLineStart(i) - 1] != ' ') fallos += "parte una palabra en $i"
        }
        return fallos
    }

    protected fun textoDeFicha(ficha: SemanticsNode): SemanticsNode =
        descendientes(ficha).first { n -> disposicion(n)?.let { it.layoutInput.text.text != "Luego" } == true }

    // `size` y no `boundsInRoot`: esta se recorta al visible y los banners de más abajo del scroll saldrían cortados.
    protected fun alturasIguales(
        contexto: String,
        alturas: List<Float>,
    ) {
        assertTrue("$contexto: sin banners", alturas.isNotEmpty())
        alturas.forEach { assertEquals("$contexto: la altura cambia con el texto", alturas.first(), it, 1f) }
    }

    /**
     * El banner solo cambia de alto entre con calle y sin ella: dentro de cada grupo mide lo mismo, con la frase que
     * sea, y no hay más de dos grupos.
     */
    protected fun alturasPorCalle(
        contexto: String,
        casos: List<Caso>,
        banners: List<SemanticsNode>,
    ) {
        assertEquals("$contexto: banners", casos.size, banners.size)
        val grupos = banners.indices.groupBy { casos[it].calle != null }
        grupos.forEach { (conCalle, indices) ->
            alturasIguales("$contexto (con calle=$conCalle)", indices.map { banners[it].size.height.toFloat() })
        }
        assertTrue("$contexto: más de dos alturas", grupos.size <= 2)
    }

    /** Nombres reales de vías de Mallorca (OSM, `vias-mallorca`): de los más habituales a los más largos. */
    protected val nombres =
        listOf(
            "carrer Major",
            "Carrer de Sant Miquel",
            "passeig de Londres",
            "carretera de Bunyola",
            "Avinguda Gabriel Alomar i Villalonga",
            "carretera de Son Macià a Cales de Mallorca",
            "carrer de la Mare de Déu de Sant Salvador",
            "carrer de l'Historiador Bernadí Mateu de Turixant",
            "Camí de Ca l'Amo en Joan des Tancat / Camí de Marina",
        )
}
