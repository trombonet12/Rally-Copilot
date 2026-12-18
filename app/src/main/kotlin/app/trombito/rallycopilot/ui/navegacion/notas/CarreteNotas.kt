package app.trombito.rallycopilot.ui.navegacion.notas

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.motor.notas.GrupoAvisos
import app.trombito.rallycopilot.motor.notas.NotaVisible
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.comun.TarjetaWrc
import app.trombito.rallycopilot.ui.comun.VarianteTarjeta
import app.trombito.rallycopilot.ui.mapa.VENTANA_NOTAS_MAPA_M
import app.trombito.rallycopilot.ui.theme.LocalTamanoTextoConduccion
import app.trombito.rallycopilot.ui.theme.Radios
import app.trombito.rallycopilot.ui.theme.Rotulo
import app.trombito.rallycopilot.ui.theme.SobreMapa
import app.trombito.rallycopilot.ui.theme.factorNotas

/** Solo se enseñan en el carrete las notas a [VENTANA_NOTAS_MAPA_M] (1000 m) o menos; las que se están pasando, sí. */
internal fun NotasUiState.enVentana(ventanaM: Double = VENTANA_NOTAS_MAPA_M): NotasUiState =
    visibles.filter { it.distanciaM <= ventanaM }.let { if (it.size == visibles.size) this else copy(visibles = it) }

/** Contenedor del carrete (ocupa todo el ancho; no existe sin notas). */
const val ETIQUETA_FRANJA_NOTAS = "notas-franja"
const val ETIQUETA_NOTA_PREFIJO = "notas-fila-"
const val ETIQUETA_NOTA_CUIDADO_PREFIJO = "notas-cuidado-"

/** Confirmación breve que sustituye a la nota actual tras la pulsación larga («Nota anotada»). */
const val ETIQUETA_NOTA_MAL_CONFIRMACION = "notas-mal-confirmacion"

/** Distancia hasta la nota («120 m»); solo la lleva la nota actual: `notas-distancia-0`. */
const val ETIQUETA_NOTA_DISTANCIA_PREFIJO = "notas-distancia-"

/** Icono de un aviso unido (o del puente de la curva) de la nota: `notas-aviso-<fila>-<TIPO>`. */
const val ETIQUETA_NOTA_AVISO_PREFIJO = "notas-aviso-"

/** Rótulo «Notas en pausa» bajo el carrete (solo con las notas en pausa por posición poco fiable). */
const val ETIQUETA_NOTAS_EN_PAUSA = "notas-en-pausa"

private val SEPARACION_ETIQUETA = 4.dp

internal val SEPARACION_TARJETAS = 6.dp

/** La actual ocupa este reparto de la fila; la siguiente, el resto. */
internal const val PESO_ACTUAL = 0.7f
internal const val PESO_SIGUIENTE = 0.3f
private val ANCHO_COLUMNA_DERECHA = 64.dp
private val LADO_AVISO_ACTUAL = 14.dp
private val LADO_ICONO_PEQUENO = 16.dp
private val DISTANCIA_DP = 14.dp
private val ALTO_FILA_DISTANCIA = 17.dp
private val HUECO_TEXTO_DISTANCIA = 4.dp
private val GRADO_DP = 26.dp
private val HUECO_ICONO_TEXTO = 6.dp
private val HUECO_COLUMNA_DERECHA = 3.dp
private val HOLGURA_ANCHO_TEXTO = 1.dp

private val MEDIDAS_SIGUIENTE = Medidas(28.dp, 16.sp, 16.dp, Radios.formaTarjeta, 6.dp, 2)
private val MEDIDAS_SIGUIENTE_COMPACTA = Medidas(24.dp, 15.sp, 16.dp, Radios.formaTarjeta, 6.dp, 2)

/**
 * Medidas de la tarjeta de la nota actual para el factor [f] del tamaño de texto ([factorNotas]): el tope de la letra
 * crece ×[f]. En vertical la flecha no crece: el ancho de la tarjeta es lo que limita la letra (se elige para la peor
 * nota posible) y cada dp de flecha se lo quita al texto; en apaisado, con ancho de sobra, crece la mitad de lo que
 * crece la letra. A [f] = 1 son las medidas de la 2.5.
 */
internal fun medidasActual(
    compacta: Boolean,
    f: Float,
): Medidas {
    val flecha = 1f + (f - 1f) / 2f
    return if (compacta) {
        Medidas((32 * flecha).dp, (18 * f).sp, 20.dp, Radios.formaTarjeta, 6.dp, 2, true)
    } else {
        Medidas(40.dp, (20 * f).sp, 24.dp, Radios.formaTarjeta, 10.dp, 2, true)
    }
}

/**
 * La letra (dp reales) de la nota actual elegida para el peor caso en la franja del carrete (ver [LocalLetraCarrete]).
 * `null` fuera de [CarreteNotas]: cada tarjeta usa entonces el tope de sus [Medidas].
 */
internal val LocalLetraCarrete = compositionLocalOf<Dp?> { null }

/**
 * La letra más grande (hasta el tope de [medidasActual]) con la que la peor nota posible cabe en dos líneas en la
 * tarjeta de la actual, para una franja de [ancho] dp con la siguiente a su lado (el caso más estrecho). Así la letra
 * es la misma con o sin siguiente y el alto de las tarjetas se calcula con la letra real, sin reservar la del tope.
 */
@Composable
internal fun rememberLetraCarrete(
    ancho: Dp,
    compacta: Boolean,
    f: Float,
): Dp {
    val medidor = rememberTextMeasurer()
    val densidad = LocalDensity.current
    return remember(ancho, compacta, f, densidad) {
        val medidas = medidasActual(compacta, f)
        val tarjeta = (ancho - SEPARACION_TARJETAS) * PESO_ACTUAL
        val columnaDerecha = if (compacta) ANCHO_COLUMNA_DERECHA + HUECO_ICONO_TEXTO else 0.dp
        val texto = tarjeta - medidas.relleno * 2 - medidas.icono - HUECO_ICONO_TEXTO - columnaDerecha
        val anchoPx = with(densidad) { (texto - HOLGURA_ANCHO_TEXTO).roundToPx() }
        tamanoParaElPeorCaso(medidor, densidad, anchoPx, medidas.lineas, medidas.texto.value.dp)
    }
}

/**
 * Alto de las dos tarjetas del carrete, el mismo para las dos y para cualquier nota: relleno, la caja del texto (dos
 * líneas de la [letra] elegida) y, en vertical, la fila de la distancia debajo (que crece con el factor [f]). En
 * apaisado la distancia va a un lado.
 */
internal fun altoTarjetasCarrete(
    compacta: Boolean,
    f: Float,
    letra: Dp,
): Dp {
    val medidas = medidasActual(compacta, f)
    // En apaisado, a la derecha van la distancia y los avisos en columna: la tarjeta no baja de lo que pide.
    val columnaDerecha = if (compacta) ALTO_FILA_DISTANCIA + HUECO_COLUMNA_DERECHA + LADO_AVISO_ACTUAL else 0.dp
    val texto = maxOf(altoCajaTexto(letra, medidas.lineas), columnaDerecha)
    return medidas.relleno * 2 + texto + if (compacta) 0.dp else HUECO_TEXTO_DISTANCIA + ALTO_FILA_DISTANCIA * f
}

/** El alto de las tarjetas con el tamaño de texto y la letra del carrete en curso. */
@Composable
internal fun altoTarjetasCarrete(compacta: Boolean): Dp {
    val f = LocalTamanoTextoConduccion.current.factorNotas()
    val letra = LocalLetraCarrete.current ?: medidasActual(compacta, f).texto.value.dp
    return altoTarjetasCarrete(compacta, f, letra)
}

/**
 * Carrete de notas bajo el banner de maniobra (o arriba del todo en modo libre): en una misma fila, la nota actual a
 * la izquierda (70 %) y la siguiente a la derecha (30 %), del mismo alto y con todo centrado en vertical.
 *
 * La actual es una tarjeta de carbón con su icono de roadbook y el texto completo y sin abreviar en cursiva Black
 * («IZQUIERDA 6 MUY LARGA»), con la distancia («120 m») y los iconos de aviso debajo y la insignia ámbar «!» si pide
 * cuidado; si ya toca cantarla ([NotaVisible.activa]) lleva el borde ámbar. El texto lleva una letra fija en una caja
 * de alto fijo (dos líneas, partidas solo entre palabras y sin «…»; ver [TextoNotaFijo]) elegida para la peor nota
 * posible, así que no cambia de una nota a otra.
 *
 * Al cambiar la nota se anima (ver [Carrete]). La siguiente va compacta y sin palabras: su flecha, el grado en cifra
 * grande y los modificadores y avisos como
 * iconos pequeños (TalkBack lee la frase completa). Al cantarse la actual, todo el carrete se desliza hacia la
 * izquierda (la siguiente pasa a ser la actual) como un carrete de fotos. El texto es solo la curva: los avisos unidos
 * y el puente van como iconos; un aviso suelto (cruce, rasante…) es una nota más. Con [compacta] (pantalla apaisada)
 * las tarjetas son más bajas y la distancia va a un lado. Solo enseña las notas a 1000 m o menos ([enVentana]); sin
 * ninguna no pinta nada (ni ocupa pantalla).
 */
@Composable
fun CarreteNotas(
    estado: NotasUiState,
    modifier: Modifier = Modifier,
    compacta: Boolean = false,
    animar: Boolean = rememberAnimarNotas(),
) {
    val cercanas = remember(estado) { estado.enVentana() }
    if (cercanas.visibles.isEmpty()) return
    val f = LocalTamanoTextoConduccion.current.factorNotas()
    Column(modifier.fillMaxWidth()) {
        BoxWithConstraints(Modifier.fillMaxWidth().clipToBounds().testTag(ETIQUETA_FRANJA_NOTAS)) {
            val letra = rememberLetraCarrete(maxWidth, compacta, f)
            CompositionLocalProvider(LocalLetraCarrete provides letra) { Carrete(cercanas, compacta, animar) }
        }
        if (cercanas.enPausa) EtiquetaEnPausa()
    }
}

/**
 * Rótulo pequeño y atenuado bajo el carrete mientras el copiloto no canta notas nuevas por posición poco fiable
 * (icono de pausa, sin rojo). Región viva educada: TalkBack lo anuncia al aparecer sin interrumpir.
 */
@Composable
private fun EtiquetaEnPausa() {
    Row(
        modifier =
            Modifier
                .padding(top = SEPARACION_ETIQUETA)
                .background(SobreMapa.panel, RoundedCornerShape(percent = 50))
                .padding(horizontal = 8.dp, vertical = 2.dp)
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
                .testTag(ETIQUETA_NOTAS_EN_PAUSA),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Iconos.Pausa,
            contentDescription = null,
            tint = SobreMapa.textoSecundario,
            modifier = Modifier.size(12.dp),
        )
        Text(
            text = stringResource(R.string.notas_en_pausa),
            color = SobreMapa.textoSecundario,
            style = Rotulo.copy(fontSize = 12.sp, lineHeight = TextUnit.Unspecified),
            maxLines = 1,
        )
    }
}

@Composable
internal fun TarjetaActual(
    visible: NotaVisible,
    simplificadas: Boolean,
    compacta: Boolean,
    modifier: Modifier,
    grupo: GrupoAvisos? = null,
) {
    val f = LocalTamanoTextoConduccion.current.factorNotas()
    val medidas = medidasActual(compacta, f)
    val letra = LocalLetraCarrete.current ?: medidas.texto.value.dp
    val recursos = LocalContext.current.resources
    val elemento = visible.elemento
    val cuidado = esCuidado(elemento)
    val color = colorNota(cuidado, visible.activa)
    val ahora = stringResource(R.string.notas_ahora)
    val notaMal = rememberNotaMal()
    val mensaje = notaMal.mensaje?.let { stringResource(it) }
    val descripcion = mensaje ?: descripcionNota(recursos, visible, simplificadas, grupo)
    val etiquetaAccion = stringResource(R.string.notas_mal_accion)
    TarjetaWrc(
        modifier =
            modifier
                .height(altoTarjetasCarrete(compacta))
                .testTag(ETIQUETA_NOTA_PREFIJO + 0)
                .anotarNotaMalConPulsacionLarga(notaMal)
                .semantics(mergeDescendants = true) {
                    contentDescription = descripcion
                    if (visible.activa) stateDescription = ahora
                    if (mensaje != null) liveRegion = LiveRegionMode.Polite
                    if (notaMal.disponible) {
                        customActions = listOf(CustomAccessibilityAction(etiquetaAccion) { notaMal.anotar() })
                    }
                },
        variante = VarianteTarjeta.MAPA,
        activa = visible.activa,
        relleno = medidas.relleno,
        opaca = true,
    ) {
        if (mensaje != null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = mensaje,
                    color = color,
                    style = estiloNota(letra, LocalDensity.current, TextAlign.Center),
                    maxLines = 1,
                    modifier = Modifier.fillMaxWidth().testTag(ETIQUETA_NOTA_MAL_CONFIRMACION),
                )
            }
        } else {
            ContenidoActual(visible, simplificadas, medidas, compacta, grupo, letra, f)
        }
    }
}

@Composable
@Suppress("LongParameterList") // la nota, sus medidas, la letra y el factor del tamaño de texto
private fun ContenidoActual(
    visible: NotaVisible,
    simplificadas: Boolean,
    medidas: Medidas,
    compacta: Boolean,
    grupo: GrupoAvisos?,
    letra: Dp,
    f: Float,
) {
    val elemento = visible.elemento
    val color = colorNota(esCuidado(elemento), visible.activa)
    // Apaisado: la distancia y los avisos van en una columna de ancho fijo y no crecen; en vertical siguen al factor.
    val escalaFila = if (compacta) 1f else f
    val ladoAviso = LADO_AVISO_ACTUAL * escalaFila
    val texto: @Composable (Modifier) -> Unit = {
        // Compacto: caja fija con el texto centrado. Vertical: sin línea reservada; texto + distancia se centran.
        TextoNotaFijo(
            cajaFija = compacta,
            texto = textoNota(elemento, simplificadas, grupo).text,
            color = color,
            maximo = letra,
            modifier = it,
            lineas = medidas.lineas,
            elipsis = esTextoLibre(elemento),
        )
    }
    val distancia: @Composable () -> Unit = {
        DistanciaNotaActual(
            visible.distanciaM,
            color,
            DISTANCIA_DP * escalaFila,
        )
    }
    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(HUECO_ICONO_TEXTO),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icono(iconoElemento(elemento, simplificadas), color, medidas.icono)
        if (compacta) {
            texto(Modifier.weight(1f))
            Column(
                modifier = Modifier.width(ANCHO_COLUMNA_DERECHA),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(HUECO_COLUMNA_DERECHA, Alignment.CenterVertically),
            ) {
                distancia()
                AvisosDeLaNota(elemento, 0, color, ladoAviso)
            }
        } else {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(HUECO_TEXTO_DISTANCIA, Alignment.CenterVertically),
            ) {
                texto(Modifier.fillMaxWidth())
                Row(
                    modifier = Modifier.fillMaxWidth().height(ALTO_FILA_DISTANCIA * f),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    distancia()
                    AvisosDeLaNota(elemento, 0, color, ladoAviso)
                }
            }
        }
    }
}

/**
 * La siguiente nota, compacta y sin palabras: la flecha de la curva, el grado en cifra grande (sin él en la horquilla,
 * la escuadra, los avisos y las notas simples) y, a un lado, sus modificadores y avisos como iconos. Todo centrado.
 * TalkBack
 * lee la frase completa.
 */
@Composable
internal fun TarjetaSiguiente(
    visible: NotaVisible,
    simplificadas: Boolean,
    compacta: Boolean,
    modifier: Modifier,
    grupo: GrupoAvisos? = null,
) {
    val medidas = if (compacta) MEDIDAS_SIGUIENTE_COMPACTA else MEDIDAS_SIGUIENTE
    val recursos = LocalContext.current.resources
    val elemento = visible.elemento
    val color = colorNota(esCuidado(elemento), false)
    val descripcion = descripcionNota(recursos, visible, simplificadas, grupo)
    val grado = gradoEnCifra(elemento, simplificadas)
    TarjetaWrc(
        modifier =
            modifier
                .height(altoTarjetasCarrete(compacta))
                .testTag(ETIQUETA_NOTA_PREFIJO + 1)
                .semantics(mergeDescendants = true) { contentDescription = descripcion },
        variante = VarianteTarjeta.MAPA,
        relleno = medidas.relleno,
        opaca = true,
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icono(iconoElemento(elemento, simplificadas), color, medidas.icono)
            if (grado != null) {
                Text(
                    text = grado,
                    color = color,
                    style = estiloNota(GRADO_DP, LocalDensity.current),
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.testTag(ETIQUETA_NOTA_GRADO_PREFIJO + 1),
                )
            }
            IconosCompactosDeLaNota(elemento, 1, color, LADO_ICONO_PEQUENO)
        }
    }
}

/** El grado en cifra de la tarjeta compacta de la siguiente nota: `notas-grado-1`. */
const val ETIQUETA_NOTA_GRADO_PREFIJO = "notas-grado-"
