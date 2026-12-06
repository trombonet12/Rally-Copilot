package app.trombito.rallycopilot.ui.comunidad

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.ui.theme.Ayuda
import app.trombito.rallycopilot.ui.theme.CarbonOpaco
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.Radios
import app.trombito.rallycopilot.ui.theme.TextoSecundarioSobreCarbon

/** Etiqueta de prueba del mapa del ranking. */
const val ETIQUETA_GRUPO_MAPA = "comunidad-grupo-mapa"

private val MARGEN_MAPA = 16.dp
private val UMBRAL_TOQUE = 28.dp
private val GROSOR_FONDO = 1.5.dp
private val GROSOR_CELDA = 4.5.dp
private val GROSOR_BORDE = 8.dp
private val GROSOR_ELEGIDA = 11.dp
private val GRIS_SIN_TIEMPOS = Color(0xFF3A3E46)
private val BORDE_CELDA = Color(0xCC000000)
private const val MAX_ACCIONES_ACCESIBLES = 30

/** Una acción de TalkBack del mapa: abrir la clasificación de una celda (su [texto] dice tramo y líder). */
class AccionCelda(
    val celdaId: String,
    val texto: String,
)

/** Los trazos del mapa ya hechos: la red sin tiempos y, por color de líder, las celdas con tiempos. */
private class Trazados(
    val sinTiempos: Path,
    val porColor: Map<Int, Path>,
    val porCelda: Map<String, Path>,
)

private fun construirTrazados(celdas: List<CeldaProyectada>): Trazados {
    val sinTiempos = Path()
    val porColor = HashMap<Int, Path>()
    val porCelda = HashMap<String, Path>()
    celdas.forEach { celda ->
        val destino = if (celda.color == null) sinTiempos else porColor.getOrPut(celda.color) { Path() }
        val propio = if (celda.color == null) null else Path().also { porCelda[celda.id] = it }
        celda.puntos.forEachIndexed { i, p ->
            if (i == 0) {
                destino.moveTo(p.x, p.y)
                propio?.moveTo(p.x, p.y)
            } else {
                destino.lineTo(p.x, p.y)
                propio?.lineTo(p.x, p.y)
            }
        }
    }
    return Trazados(sinTiempos, porColor, porCelda)
}

private fun DrawScope.linea(
    trazo: Path,
    color: Color,
    grosor: Float,
) {
    drawPath(trazo, color, style = Stroke(width = grosor, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** Las líneas del mapa: la red sin tiempos, cada tramo con tiempos del color de su líder y el elegido resaltado. */
private fun DrawScope.dibujarRanking(
    trazados: Trazados,
    elegida: String?,
    proyectadas: List<CeldaProyectada>,
) {
    linea(trazados.sinTiempos, GRIS_SIN_TIEMPOS, GROSOR_FONDO.toPx())
    trazados.porColor.keys.forEach { linea(trazados.porColor.getValue(it), BORDE_CELDA, GROSOR_BORDE.toPx()) }
    trazados.porColor.forEach { (color, trazo) -> linea(trazo, Color(color), GROSOR_CELDA.toPx()) }
    val marcada = elegida?.let { trazados.porCelda[it] }
    if (marcada != null) {
        linea(marcada, Color.White, GROSOR_ELEGIDA.toPx())
        val color = proyectadas.firstOrNull { it.id == elegida }?.color
        if (color != null) linea(marcada, Color(color), GROSOR_CELDA.toPx())
    }
}

/**
 * El mapa del ranking de un grupo, sin mapa base (robusto y sin red): la red de carreteras de la rejilla en gris y,
 * encima, cada tramo con tiempos del color de su líder. Un toque sobre un tramo con tiempos llama a [onCelda] con su
 * id; el tramo [elegida] se resalta. Sobre carbón también en tema claro. Para TalkBack, [acciones] abre cada tramo sin
 * tocar el dibujo.
 */
@Composable
@Suppress("LongParameterList") // los tramos, el elegido, el toque, la descripción y las acciones de TalkBack
fun MapaRankingGrupo(
    celdas: List<CeldaMapa>,
    elegida: String?,
    onCelda: (String) -> Unit,
    descripcion: String,
    modifier: Modifier = Modifier,
    acciones: List<AccionCelda> = emptyList(),
) {
    var tamano by remember { mutableStateOf(IntSize.Zero) }
    val densidad = LocalDensity.current
    val caja = remember(celdas) { CajaMapa.de(celdas) }
    val margen = with(densidad) { MARGEN_MAPA.toPx() }
    val umbral = with(densidad) { UMBRAL_TOQUE.toPx() }
    val proyectadas =
        remember(celdas, caja, tamano) {
            if (caja == null || tamano.width == 0 || tamano.height == 0) {
                emptyList()
            } else {
                proyectarCeldas(celdas, caja.proyector(tamano.width.toFloat(), tamano.height.toFloat(), margen))
            }
        }
    val trazados = remember(proyectadas) { construirTrazados(proyectadas) }
    val accionesAccesibles =
        remember(acciones, onCelda) {
            acciones.take(MAX_ACCIONES_ACCESIBLES).map { a ->
                CustomAccessibilityAction(a.texto) {
                    onCelda(a.celdaId)
                    true
                }
            }
        }
    Box(
        modifier =
            modifier
                .clip(RoundedCornerShape(Radios.tarjeta))
                .background(CarbonOpaco)
                .testTag(ETIQUETA_GRUPO_MAPA)
                .semantics {
                    contentDescription = descripcion
                    customActions = accionesAccesibles
                },
    ) {
        Canvas(
            Modifier
                .fillMaxSize()
                .onSizeChanged { tamano = it }
                .pointerInput(proyectadas) {
                    detectTapGestures { toque: Offset -> celdaMasCercana(proyectadas, toque, umbral)?.let(onCelda) }
                },
        ) {
            dibujarRanking(trazados, elegida, proyectadas)
        }
        Text(
            text = stringResource(R.string.comunidad_mapa_toca),
            style = Ayuda,
            color = TextoSecundarioSobreCarbon,
            modifier = Modifier.align(Alignment.TopStart).padding(Espacio.m),
        )
    }
}
