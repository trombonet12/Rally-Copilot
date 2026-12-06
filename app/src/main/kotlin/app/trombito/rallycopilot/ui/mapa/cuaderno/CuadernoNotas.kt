package app.trombito.rallycopilot.ui.mapa.cuaderno

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.motor.notas.ElementoHoja
import app.trombito.rallycopilot.motor.notas.NotaVisible
import app.trombito.rallycopilot.ui.navegacion.guiado.ColoresGuiado
import app.trombito.rallycopilot.ui.navegacion.notas.Icono
import app.trombito.rallycopilot.ui.navegacion.notas.IconosDeLaNota
import app.trombito.rallycopilot.ui.navegacion.notas.Medidas
import app.trombito.rallycopilot.ui.navegacion.notas.TextoAjustado
import app.trombito.rallycopilot.ui.navegacion.notas.colorNota
import app.trombito.rallycopilot.ui.navegacion.notas.descripcionNota
import app.trombito.rallycopilot.ui.navegacion.notas.distanciaRedondeadaM
import app.trombito.rallycopilot.ui.navegacion.notas.esCuidado
import app.trombito.rallycopilot.ui.navegacion.notas.textoNota
import app.trombito.rallycopilot.ui.theme.LocalColoresRally
import kotlinx.coroutines.launch

const val ETIQUETA_CUADERNO = "mapa-cuaderno"
const val ETIQUETA_CUADERNO_PAGINA_PREFIJO = "cuaderno-pagina-"
const val ETIQUETA_CUADERNO_NUMERO_PREFIJO = "cuaderno-numero-"
const val ETIQUETA_CUADERNO_RENGLON_PREFIJO = "cuaderno-renglon-"
const val ETIQUETA_CUADERNO_ACTUAL = "cuaderno-actual"
const val ETIQUETA_CUADERNO_PASA_PAGINA = "cuaderno-pasa-pagina"
const val ETIQUETA_CUADERNO_VUELVE = "cuaderno-vuelve"

private val FORMA_HOJA = RoundedCornerShape(14.dp)
private val ALTO_PIE = 40.dp
private val RELLENO_SUPERIOR = 6.dp
private val ANCHO_ESTRECHO = 400.dp
private val ALTO_DOS_LINEAS = 64.dp
private const val OPACIDAD_HECHA = 0.5f

/**
 * El cuaderno de copiloto del modo de solo notas: páginas de [RENGLONES_POR_PAGINA] notas con la actual subrayada
 * (rotulador del color de acento) que se pasan a mano deslizando, con el giro de una hoja. Las páginas no se
 * mueven solas: si la nota actual cae en otra página sale «Pasa página →» (o «← Vuelve a la nota» si has ojeado
 * más adelante), y tocarlo pasa la hoja. [ventana] son las notas por delante (la primera es la actual); lo que ya
 * se cantó se queda en su sitio, apagado, hasta que se cierra el modo.
 */
@Composable
internal fun CuadernoNotas(
    ventana: List<NotaVisible>,
    simplificadas: Boolean,
    modifier: Modifier = Modifier,
) {
    val acumulador = remember { AcumuladorCuaderno() }
    // La fusión es idempotente: repetirla con la misma ventana da el mismo cuaderno.
    val elementos = remember(ventana) { acumulador.fusionar(ventana) }
    val entradas = remember(elementos, ventana) { entradasCuaderno(elementos, ventana) }
    val paginaActual = paginaDeLaActual(entradas)
    val pager = rememberPagerState(initialPage = paginaActual) { totalPaginas(entradas) }
    val generacion = acumulador.generacion
    LaunchedEffect(generacion) { if (generacion > 0) pager.scrollToPage(paginaActual) }
    val alcance = rememberCoroutineScope()
    BoxWithConstraints(modifier.testTag(ETIQUETA_CUADERNO)) {
        val ajuste =
            AjusteHoja(
                indiceActual = entradas.indexOfFirst { it.actual },
                medidas = medidasRenglon((maxHeight - ALTO_PIE - RELLENO_SUPERIOR) / RENGLONES_POR_PAGINA, maxWidth),
                simplificadas = simplificadas,
            )
        HorizontalPager(pager, Modifier.fillMaxSize()) { pagina ->
            Hoja(
                entradas = entradas.drop(pagina * RENGLONES_POR_PAGINA).take(RENGLONES_POR_PAGINA),
                pagina = pagina,
                total = pager.pageCount,
                ajuste = ajuste,
                modifier = Modifier.hojaQueSePasa(pager, pagina),
            )
        }
        val verPagina = pager.currentPage
        if (verPagina != paginaActual) {
            val adelante = verPagina < paginaActual
            AvisoDePagina(
                texto = if (adelante) R.string.cuaderno_pasa_pagina else R.string.cuaderno_vuelve,
                descripcion =
                    if (adelante) R.string.cuaderno_pasa_pagina_descripcion else R.string.cuaderno_vuelve_descripcion,
                etiqueta = if (adelante) ETIQUETA_CUADERNO_PASA_PAGINA else ETIQUETA_CUADERNO_VUELVE,
                onClick = { alcance.launch { pager.animateScrollToPage(paginaActual) } },
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 12.dp),
            )
        }
    }
}

/** Lo que comparten los renglones de todas las hojas: cuál es la actual, sus medidas y las notas simplificadas. */
@Immutable
private class AjusteHoja(
    val indiceActual: Int,
    val medidas: Medidas,
    val simplificadas: Boolean,
)

/**
 * Medidas de un renglón según el alto que le toca: el icono y el texto crecen hasta un tope y se encogen si no
 * caben.
 */
private fun medidasRenglon(
    alto: Dp,
    ancho: Dp,
): Medidas {
    val icono = (alto - 14.dp).coerceIn(28.dp, 52.dp)
    return Medidas(
        icono = icono,
        texto = (alto.value * 0.42f).coerceIn(18f, 30f).sp,
        avisoUnido = icono * 0.6f,
        forma = RectangleShape,
        relleno = 8.dp,
        lineas = if (alto >= ALTO_DOS_LINEAS) 2 else 1,
        abreviar = ancho < ANCHO_ESTRECHO,
        distancia = true,
    )
}

/** Una hoja del cuaderno: el papel con el espiral, sus renglones y el número de página. */
@Composable
private fun Hoja(
    entradas: List<EntradaCuaderno>,
    pagina: Int,
    total: Int,
    ajuste: AjusteHoja,
    modifier: Modifier,
) {
    val papel = papelHoja()
    val bordeHoja = bordeHoja()
    val agujero = colorAgujero()
    val renglon = colorRenglon()
    Column(
        modifier
            .testTag(ETIQUETA_CUADERNO_PAGINA_PREFIJO + pagina)
            .fillMaxSize()
            .background(papel, FORMA_HOJA)
            .border(1.dp, bordeHoja, FORMA_HOJA)
            .drawBehind { espiral(agujero, bordeHoja) }
            .padding(start = 28.dp, end = 12.dp, top = RELLENO_SUPERIOR),
    ) {
        Column(Modifier.weight(1f).fillMaxWidth()) {
            repeat(RENGLONES_POR_PAGINA) { i ->
                val entrada = entradas.getOrNull(i)
                Box(Modifier.weight(1f).fillMaxWidth().drawBehind { lineaDeRenglon(renglon) }) {
                    if (entrada != null) Renglon(entrada, entrada.indice < ajuste.indiceActual, ajuste)
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(ALTO_PIE), contentAlignment = Alignment.CenterStart) {
            Text(
                text = stringResource(R.string.cuaderno_pagina, pagina + 1, total),
                style = MaterialTheme.typography.labelLarge,
                color = ColoresGuiado.Texto.copy(alpha = 0.7f),
                modifier = Modifier.testTag(ETIQUETA_CUADERNO_NUMERO_PREFIJO + pagina),
            )
        }
    }
}

/** Una nota en su renglón. La actual lleva el subrayado; las ya cantadas se apagan y no llevan distancia. */
@Composable
private fun Renglon(
    entrada: EntradaCuaderno,
    hecha: Boolean,
    ajuste: AjusteHoja,
) {
    val elemento = entrada.elemento
    val visible = entrada.visible
    val medidas = ajuste.medidas
    val cuidado = esCuidado(elemento)
    val color = if (entrada.actual && !cuidado) ColoresGuiado.Texto else colorNota(cuidado, visible?.activa == true)
    val recursos = LocalContext.current.resources
    val descripcion =
        when {
            visible != null -> descripcionNota(recursos, visible, ajuste.simplificadas)
            elemento is ElementoHoja.DeNota -> elemento.frase(ajuste.simplificadas)
            else -> elemento.frase
        }
    val ahora = stringResource(R.string.notas_ahora)
    val laton = ColoresGuiado.Laton
    if (entrada.actual) Box(Modifier.fillMaxSize().testTag(ETIQUETA_CUADERNO_ACTUAL).drawBehind { subrayado(laton) })
    Row(
        modifier =
            Modifier
                .fillMaxSize()
                .alpha(if (hecha) OPACIDAD_HECHA else 1f)
                .padding(horizontal = 8.dp, vertical = 2.dp)
                .testTag(ETIQUETA_CUADERNO_RENGLON_PREFIJO + entrada.indice)
                .semantics(mergeDescendants = true) {
                    contentDescription = descripcion
                    if (entrada.actual) stateDescription = ahora
                },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconosDeLaNota(elemento, entrada.indice, ajuste.simplificadas, color, medidas)
        TextoAjustado(
            texto = textoNota(elemento, ajuste.simplificadas, medidas.abreviar),
            color = color,
            medidas = medidas,
            modifier = Modifier.weight(1f),
        )
        if (visible != null) DistanciaRenglon(visible.distanciaM, color, medidas)
        if (cuidado && elemento is ElementoHoja.DeNota) {
            Icono(R.drawable.ic_nota_cuidado, LocalColoresRally.current.aviso, medidas.avisoUnido)
        }
    }
}

@Composable
private fun DistanciaRenglon(
    distanciaM: Double,
    color: Color,
    medidas: Medidas,
) {
    Text(
        text = stringResource(R.string.notas_distancia_nota, distanciaRedondeadaM(distanciaM)),
        color = color,
        style =
            MaterialTheme.typography.titleMedium.copy(
                fontSize = medidas.texto * 0.6f,
                fontWeight = FontWeight.Bold,
            ),
        maxLines = 1,
        softWrap = false,
    )
}

/** «Pasa página →» / «← Vuelve a la nota»: discreto, pero con un objetivo táctil de 48 dp. */
@Composable
private fun AvisoDePagina(
    @StringRes texto: Int,
    @StringRes descripcion: Int,
    etiqueta: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val forma = RoundedCornerShape(50)
    val descripcionTexto = stringResource(descripcion)
    Box(
        modifier
            .heightIn(min = 48.dp)
            .widthIn(min = 48.dp)
            .testTag(etiqueta)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = descripcionTexto },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(texto),
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = ColoresGuiado.Texto,
            modifier =
                Modifier
                    .background(ColoresGuiado.Carbon.copy(alpha = 0.96f), forma)
                    .border(1.5.dp, ColoresGuiado.Laton, forma)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}
