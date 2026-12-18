package app.trombito.rallycopilot.ui.navegacion.notas

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.motor.notas.Aviso
import app.trombito.rallycopilot.motor.notas.Direccion
import app.trombito.rallycopilot.motor.notas.ElementoHoja
import app.trombito.rallycopilot.motor.notas.GrupoAvisos
import app.trombito.rallycopilot.motor.notas.GruposAvisos
import app.trombito.rallycopilot.motor.notas.Modificador
import app.trombito.rallycopilot.motor.notas.Nota
import app.trombito.rallycopilot.motor.notas.TipoAviso
import app.trombito.rallycopilot.ui.comun.sinSaltoEnGuion
import app.trombito.rallycopilot.ui.theme.Rotulo

private const val PASO_TAMANO_DP = 0.5f
private const val FACTOR_ALTO_LINEA = 1.15f

/** Holgura del alto de la caja: cada línea se redondea a píxeles enteros hacia arriba. */
private val MARGEN_REDONDEO = 2.dp

/** Letras algo apretadas, en dp para que tampoco cambien con la letra del sistema (el [Rotulo] las lleva en sp). */
private val ESPACIADO_LETRAS = (-0.5).dp
private const val FRASES_DEL_PEOR_CASO = 24
private const val SALIDAS_ROTONDA = 10
private const val GRADO_MAXIMO = 6
private const val GRADO_ESCUADRA = 3

/** El tamaño de letra de la nota nunca baja de aquí (dp reales): por debajo no se lee conduciendo. */
internal val TAMANO_NOTA_MINIMO = 12.dp

/**
 * Todas las notas que puede mostrar una tarjeta: la curva (izquierda y derecha × horquilla, grados 1–6 y escuadra ×
 * ningún modificador, «larga» o «muy larga», y «cierra» o «abre» —el editor no deja combinar «larga» con «muy larga»
 * ni «cierra» con «abre»—) y los avisos sueltos (todos los tipos y las diez salidas de rotonda). Cada curva, con las
 * notas completas y simplificadas.
 */
internal fun elementosPosiblesDeNota(): List<Pair<ElementoHoja, Boolean>> {
    val largura = listOf<Set<Modificador>>(emptySet(), setOf(Modificador.LARGA), setOf(Modificador.MUY_LARGA))
    val tendencia = listOf<Set<Modificador>>(emptySet(), setOf(Modificador.CIERRA), setOf(Modificador.ABRE))
    val modificadores =
        largura.flatMap { l -> tendencia.map { t -> l + t } } + listOf(setOf(Modificador.ESCUADRA))
    val curvas =
        Direccion.entries.flatMap { direccion ->
            (listOf<Int?>(null) + (1..GRADO_MAXIMO)).flatMap { grado ->
                modificadores.mapNotNull { mods ->
                    val escuadra = Modificador.ESCUADRA in mods
                    when {
                        escuadra && grado != null && grado != GRADO_ESCUADRA -> null
                        escuadra && grado == null -> null
                        else -> Nota(0.0, 30.0, direccion, grado, mods)
                    }
                }
            }
        }
    val avisos =
        TipoAviso.entries.map { Aviso(0.0, it) } +
            (1..SALIDAS_ROTONDA).map { Aviso(0.0, TipoAviso.ROTONDA, salidaRotonda = it) }
    return curvas.flatMap { listOf(ElementoHoja.DeNota(it) to false, ElementoHoja.DeNota(it) to true) } +
        avisos.map { ElementoHoja.DeAviso(it) to false }
}

private const val MAX_AVISOS_GRUPO = 20
private const val SEPARACION_AVISOS_GRUPO_M = 10.0
private const val INICIO_GRUPO_M = 10_000.0

/**
 * Todos los grupos de avisos que puede mostrar una tarjeta («2 resaltos» … «20 pasos de peatones»): para cada tipo
 * que se agrupa, de 2 a [MAX_AVISOS_GRUPO] avisos seguidos.
 */
internal fun gruposPosiblesDeNota(): List<GrupoAvisos> =
    TipoAviso.entries.filter { it.plural != null }.flatMap { tipo ->
        (2..MAX_AVISOS_GRUPO).mapNotNull { cantidad ->
            val inicio = (tipo.ordinal * 100 + cantidad) * INICIO_GRUPO_M
            val avisos = List(cantidad) { ElementoHoja.DeAviso(Aviso(inicio + it * SEPARACION_AVISOS_GRUPO_M, tipo)) }
            GruposAvisos.de(avisos).firstOrNull()
        }
    }

/**
 * Las frases más largas posibles de una nota, en mayúsculas como se pintan: el tamaño de la letra se elige para que
 * estas quepan en el alto fijo de la caja, y así cualquier otra nota (más corta) cabe también.
 */
internal val FRASES_DEL_PEOR_CASO_NOTA: List<String> by lazy {
    (
        elementosPosiblesDeNota().map { (elemento, simplificada) -> textoNota(elemento, simplificada).text } +
            gruposPosiblesDeNota().map { textoNota(it.primero, false, it).text }
    ).distinct()
        .sortedByDescending { it.length }
        .take(FRASES_DEL_PEOR_CASO)
}

/** Estilo de la letra de una nota de [tamano] dp reales (no escala con la letra del sistema) y alto de línea fijo. */
internal fun estiloNota(
    tamano: Dp,
    densidad: Density,
    alineacion: TextAlign = TextAlign.Start,
): TextStyle =
    with(densidad) {
        Rotulo.copy(
            fontSize = tamano.toSp(),
            lineHeight = (tamano * FACTOR_ALTO_LINEA).toSp(),
            letterSpacing = ESPACIADO_LETRAS.toSp(),
            textAlign = alineacion,
        )
    }

/** Cabe en [lineas] líneas y ninguna empieza a media palabra: el salto de línea solo vale tras un espacio. */
private fun cabeSinPartir(
    medidor: TextMeasurer,
    texto: String,
    estilo: TextStyle,
    anchoPx: Int,
    lineas: Int,
): Boolean {
    val d = medidor.measure(texto, estilo, constraints = Constraints(maxWidth = anchoPx), maxLines = lineas + 1)
    if (d.lineCount > lineas) return false
    return (1 until d.lineCount).all { texto[d.getLineStart(it) - 1] == ' ' }
}

/**
 * El tamaño (dp) más grande entre [minimo] y [maximo] con el que la peor frase posible cabe en [lineas] líneas de
 * [anchoPx] sin partir palabras. Depende solo del ancho y de la letra del dispositivo, nunca de la nota: todas las
 * notas de una tarjeta llevan el mismo tamaño.
 */
@Suppress("LongParameterList") // medidor, densidad, ancho, líneas y límites del tamaño
internal fun tamanoParaElPeorCaso(
    medidor: TextMeasurer,
    densidad: Density,
    anchoPx: Int,
    lineas: Int,
    maximo: Dp,
    minimo: Dp = TAMANO_NOTA_MINIMO,
): Dp {
    var tamano = maximo.value
    while (tamano > minimo.value) {
        val estilo = estiloNota(tamano.dp, densidad)
        if (FRASES_DEL_PEOR_CASO_NOTA.all { cabeSinPartir(medidor, it, estilo, anchoPx, lineas) }) return tamano.dp
        tamano -= PASO_TAMANO_DP
    }
    return minimo
}

/** Alto de la caja del texto de una nota: [lineas] líneas de la letra más grande posible ([maximo] dp). */
internal fun altoCajaTexto(
    maximo: Dp,
    lineas: Int,
): Dp = maximo * FACTOR_ALTO_LINEA * lineas + MARGEN_REDONDEO

/**
 * Texto de una nota con una letra fija elegida para el peor caso de todas las notas ([tamanoParaElPeorCaso]), de
 * [maximo] dp como mucho. Parte solo entre palabras y nunca acaba en «…», salvo con [elipsis] (el texto libre de Joan,
 * que no se puede acotar).
 *
 * Con [cajaFija] va en una caja de [lineas] líneas de alto de la letra más grande ([maximo]; siempre el mismo, la nota
 * ocupe una o dos) con el texto centrado en vertical. Sin ella no se reserva ninguna línea de más: mide lo que ocupa el
 * texto (una o dos líneas) y quien lo usa lo centra junto con lo que lleve debajo.
 */
@Composable
@Suppress("LongParameterList") // API de componente: cada opción visual es un parámetro con valor por defecto
internal fun TextoNotaFijo(
    texto: String,
    color: Color,
    maximo: Dp,
    modifier: Modifier = Modifier,
    lineas: Int = 2,
    elipsis: Boolean = false,
    alineacion: TextAlign = TextAlign.Start,
    cajaFija: Boolean = true,
) {
    val medidor = rememberTextMeasurer()
    val densidad = LocalDensity.current
    BoxWithConstraints(modifier) {
        val ancho = constraints.maxWidth
        val tamano =
            remember(ancho, densidad, maximo, lineas) {
                tamanoParaElPeorCaso(medidor, densidad, ancho, lineas, maximo)
            }
        val letra: @Composable () -> Unit = {
            Text(
                text = sinSaltoEnGuion(texto),
                style = estiloNota(tamano, densidad, alineacion).copy(color = color),
                maxLines = lineas,
                overflow = if (elipsis) TextOverflow.Ellipsis else TextOverflow.Clip,
            )
        }
        if (cajaFija) {
            Box(
                modifier = Modifier.fillMaxWidth().height(altoCajaTexto(maximo, lineas)),
                contentAlignment = if (alineacion == TextAlign.Center) Alignment.Center else Alignment.CenterStart,
            ) { letra() }
        } else {
            Box(Modifier.fillMaxWidth()) { letra() }
        }
    }
}
