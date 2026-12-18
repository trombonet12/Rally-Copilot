package app.trombito.rallycopilot.ui.resumen

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.fuerzas.EstiloConduccion
import app.trombito.rallycopilot.motor.fuerzas.PicoG
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.comun.Maniobra
import app.trombito.rallycopilot.ui.comun.RosaG
import app.trombito.rallycopilot.ui.comun.TarjetaWrc
import app.trombito.rallycopilot.ui.comun.formatearG
import app.trombito.rallycopilot.ui.comun.maniobrasDeSector
import app.trombito.rallycopilot.ui.comun.textoManiobraDeSector
import app.trombito.rallycopilot.ui.theme.Ayuda
import app.trombito.rallycopilot.ui.theme.CifraPequena
import app.trombito.rallycopilot.ui.theme.Cuerpo
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.EtiquetaIcono
import app.trombito.rallycopilot.ui.theme.LocalColoresRally

const val ETIQUETA_RESUMEN_ESTILO = "resumen-estilo"
const val ETIQUETA_RESUMEN_SUAVIDAD = "resumen-suavidad"
const val ETIQUETA_RESUMEN_BRUSCAS = "resumen-bruscas"
const val ETIQUETA_RESUMEN_SIN_BRUSCAS = "resumen-sin-bruscas"
const val ETIQUETA_RESUMEN_MAS_TIEMPO = "resumen-mas-tiempo"
const val ETIQUETA_RESUMEN_SIN_ROSA = "resumen-sin-rosa"

private val ANCHO_LATERAL = 100.dp
private val LADO_ANILLO = 80.dp
private val GROSOR_ANILLO = 9.dp
private val ROSA_MAXIMA = 240.dp
private val ROSA_MINIMA = 170.dp
internal val ICONO_MANIOBRA = 18.dp
private val ALTO_BARRA = 8.dp

/** Las curvas no son de un lado: los dos iconos. */
private val CURVAS = listOf(Maniobra.CURVA_IZQUIERDA, Maniobra.CURVA_DERECHA)
private const val SUAVE_DESDE = 75
private const val NORMAL_DESDE = 50
private const val SUAVIDAD_MAXIMA = 100
private const val GRADOS_VUELTA = 360f
private const val ARRIBA_GRADOS = -90f

/** Cuántas g llena una barra de máximos (la escala de la rosa estándar). */
private const val G_BARRA_LLENA = 0.6

/**
 * Tarjeta «Fuerzas G» del viaje: el anillo de suavidad con los contadores de maniobras bruscas, la rosa de calor con
 * los [picos] numerados y, debajo, hacia dónde fue la fuerza más tiempo. Un viaje anterior a la 2.4 (sin rosa) enseña
 * en su lugar sus tres máximos como barras.
 */
@Composable
internal fun TarjetaFuerzasG(
    estilo: EstiloConduccion,
    picos: List<PicoG>,
) {
    TarjetaWrc(Modifier.fillMaxWidth().testTag(ETIQUETA_RESUMEN_ESTILO)) {
        TituloSeccion(stringResource(R.string.resumen_g_titulo))
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val rosa = estilo.rosa
            val ancho = maxWidth
            val tamanoRosa = (ancho - ANCHO_LATERAL - Espacio.s).coerceAtMost(ROSA_MAXIMA)
            when {
                rosa == null -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(Espacio.s)) {
                        Medidores(estilo, Modifier.width(ANCHO_LATERAL))
                        MaximosComoBarras(estilo, Modifier.weight(1f))
                    }
                }

                tamanoRosa >= ROSA_MINIMA -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(Espacio.s)) {
                        Medidores(estilo, Modifier.width(ANCHO_LATERAL))
                        RosaG(rosa, picos, tamanoRosa, conPicos = true, conEtiquetas = true)
                    }
                }

                else -> {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        Medidores(estilo, Modifier)
                        RosaG(rosa, picos, ancho.coerceAtMost(ROSA_MAXIMA), conPicos = true, conEtiquetas = true)
                    }
                }
            }
        }
        if (estilo.rosa == null) {
            Text(
                text = stringResource(R.string.resumen_g_sin_rosa),
                style = Ayuda,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag(ETIQUETA_RESUMEN_SIN_ROSA),
            )
        } else {
            MasTiempo(estilo.rosa?.dominante())
        }
    }
}

/** «Más tiempo: frenando en curva a derechas», con los iconos de las maniobras; nada si no hubo fuerza. */
@Composable
private fun MasTiempo(dir: Int?) {
    if (dir == null) return
    val frase = textoManiobraDeSector(dir) ?: return
    Row(
        modifier = Modifier.fillMaxWidth().testTag(ETIQUETA_RESUMEN_MAS_TIEMPO),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Espacio.s),
    ) {
        maniobrasDeSector(dir).forEach { IconoManiobra(it, MaterialTheme.colorScheme.onSurface) }
        Text(
            text = stringResource(R.string.resumen_g_mas_tiempo, stringResource(frase)),
            style = Cuerpo.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
internal fun IconoManiobra(
    maniobra: Maniobra,
    color: Color,
) {
    Icon(IconosFuerzas.de(maniobra), contentDescription = null, tint = color, modifier = Modifier.size(ICONO_MANIOBRA))
}

/** El anillo de suavidad con su palabra y los contadores de bruscas (o «Sin bruscas»), leídos de una vez. */
@Composable
private fun Medidores(
    estilo: EstiloConduccion,
    modifier: Modifier,
) {
    val resumen =
        stringResource(
            R.string.estilo_resumen_linea,
            estilo.suavidad,
            estilo.frenadasBruscas,
            estilo.aceleracionesBruscas,
            estilo.curvasBruscas,
        )
    Column(
        modifier = modifier.clearAndSetSemantics { contentDescription = resumen },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Espacio.s),
    ) {
        AnilloSuavidad(estilo.suavidad)
        ContadoresBruscas(estilo)
    }
}

@Composable
private fun AnilloSuavidad(suavidad: Int) {
    val colores = LocalColoresRally.current
    val neutro = MaterialTheme.colorScheme.onSurface
    val (palabra, colorPalabra) =
        when {
            suavidad >= SUAVE_DESDE -> stringResource(R.string.estilo_etiqueta_suave) to colores.deltaMejor
            suavidad >= NORMAL_DESDE -> stringResource(R.string.estilo_etiqueta_normal) to neutro
            else -> stringResource(R.string.estilo_etiqueta_brusco) to colores.deltaPeor
        }
    val pista = MaterialTheme.colorScheme.surfaceVariant
    val progreso = MaterialTheme.colorScheme.primary
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.testTag(ETIQUETA_RESUMEN_SUAVIDAD)) {
        Box(Modifier.size(LADO_ANILLO), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(LADO_ANILLO)) {
                val grosor = GROSOR_ANILLO.toPx()
                val lado = size.minDimension - grosor
                val esquina = Offset(grosor / 2f, grosor / 2f)
                drawArc(pista, ARRIBA_GRADOS, GRADOS_VUELTA, false, esquina, Size(lado, lado), style = Stroke(grosor))
                drawArc(
                    color = progreso,
                    startAngle = ARRIBA_GRADOS,
                    sweepAngle = GRADOS_VUELTA * suavidad.coerceIn(0, SUAVIDAD_MAXIMA) / SUAVIDAD_MAXIMA,
                    useCenter = false,
                    topLeft = esquina,
                    size = Size(lado, lado),
                    style = Stroke(grosor, cap = StrokeCap.Round),
                )
            }
            Text(text = suavidad.toString(), style = CifraPequena, color = MaterialTheme.colorScheme.onSurface)
        }
        Text(text = palabra, style = EtiquetaIcono, color = colorPalabra)
    }
}

@Composable
private fun ContadoresBruscas(estilo: EstiloConduccion) {
    val colores = LocalColoresRally.current
    if (estilo.frenadasBruscas + estilo.aceleracionesBruscas + estilo.curvasBruscas == 0) {
        Row(
            modifier = Modifier.testTag(ETIQUETA_RESUMEN_SIN_BRUSCAS),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Espacio.xs),
        ) {
            Icon(
                imageVector = Iconos.Hecho,
                contentDescription = null,
                tint = colores.deltaMejor,
                modifier = Modifier.size(ICONO_MANIOBRA),
            )
            Text(
                text = stringResource(R.string.resumen_g_sin_bruscas),
                style = EtiquetaIcono,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        return
    }
    Column(
        modifier = Modifier.testTag(ETIQUETA_RESUMEN_BRUSCAS),
        verticalArrangement = Arrangement.spacedBy(Espacio.xs),
    ) {
        listOf(
            listOf(Maniobra.FRENANDO) to estilo.frenadasBruscas,
            listOf(Maniobra.ACELERANDO) to estilo.aceleracionesBruscas,
            CURVAS to estilo.curvasBruscas,
        ).forEach { (maniobras, cuenta) ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Espacio.s),
            ) {
                Row { maniobras.forEach { IconoManiobra(it, MaterialTheme.colorScheme.onSurfaceVariant) } }
                Text(
                    text = cuenta.toString(),
                    style = Cuerpo.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

/** Para un viaje sin rosa: los tres máximos (frenada, aceleración y curva) como barras con su valor en g. */
@Composable
private fun MaximosComoBarras(
    estilo: EstiloConduccion,
    modifier: Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Espacio.m)) {
        listOf(
            Triple(R.string.estilo_pico_frenada, listOf(Maniobra.FRENANDO), estilo.maxFrenadaG),
            Triple(R.string.estilo_pico_aceleracion, listOf(Maniobra.ACELERANDO), estilo.maxAceleracionG),
            Triple(R.string.estilo_pico_curva, CURVAS, estilo.maxLateralG),
        ).forEach { (nombre, maniobras, g) -> BarraMaximo(nombre, maniobras, g.toDouble()) }
    }
}

@Composable
private fun BarraMaximo(
    @StringRes nombre: Int,
    maniobras: List<Maniobra>,
    g: Double,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Espacio.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Espacio.xs)) {
            maniobras.forEach { IconoManiobra(it, MaterialTheme.colorScheme.onSurfaceVariant) }
            Text(
                text = stringResource(nombre),
                style = EtiquetaIcono,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(R.string.estilo_valor_g, formatearG(g)),
                style = Cuerpo.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        BarraProporcion((g / G_BARRA_LLENA).toFloat(), MaterialTheme.colorScheme.primary, Modifier.fillMaxWidth())
    }
}

/** Una barra redondeada llena en [fraccion] (0..1) sobre una pista del color de las superficies. */
@Composable
internal fun BarraProporcion(
    fraccion: Float,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val pista = MaterialTheme.colorScheme.surfaceVariant
    Canvas(modifier.height(ALTO_BARRA).clearAndSetSemantics {}) {
        val radio = CornerRadius(size.height / 2f)
        drawRoundRect(pista, size = size, cornerRadius = radio)
        drawRoundRect(color, size = Size(size.width * fraccion.coerceIn(0f, 1f), size.height), cornerRadius = radio)
    }
}
