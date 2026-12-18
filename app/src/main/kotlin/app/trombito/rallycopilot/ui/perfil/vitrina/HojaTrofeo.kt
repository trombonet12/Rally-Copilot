@file:Suppress("TooManyFunctions") // la hoja se parte en un bloque por cosa que cuenta del trofeo

package app.trombito.rallycopilot.ui.perfil.vitrina

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.InfiniteTransition
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.motor.perfil.EstadoMedalla
import app.trombito.rallycopilot.motor.perfil.NivelMedalla
import app.trombito.rallycopilot.motor.perfil.SentidoMedalla
import app.trombito.rallycopilot.ui.comun.HojaInferiorWrc
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.mistramos.formatearFechaCorta
import app.trombito.rallycopilot.ui.theme.Ayuda
import app.trombito.rallycopilot.ui.theme.Cuerpo
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.EtiquetaIcono
import app.trombito.rallycopilot.ui.theme.Medidas
import app.trombito.rallycopilot.ui.theme.Radios
import app.trombito.rallycopilot.ui.theme.Titulo

private const val FRACCION_ALTO_MAXIMO = 0.9f
private val UMBRAL_DESLIZAR = 72.dp
private const val GIRO_MAXIMO_GRADOS = 7f
private const val BALANCEO_MS = 1_700
private const val DISTANCIA_CAMARA = 16f
private const val PROGRESO_MS = 500
private const val SEMANAS_MAXIMAS = 52
private val ANCHO_TROFEO_HERO = 124.dp
private val ALTO_HERO = 150.dp
private val LUZ_DESTELLO = Color(0xFFFFECB4)

/**
 * El detalle de un trofeo, en una hoja inferior: el trofeo grande (balanceándose y con destellos si está conseguido,
 * quieto con «reducir movimiento»), por qué tiene ese nivel, cuánto le falta para el siguiente con su proyección, la
 * escalera de baremos con el «tú» y, abajo, para ir al [anterior] o al [siguiente] sin cerrar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Suppress("LongParameterList") // el trofeo, sus vecinos, las dos salidas y el movimiento
@Composable
internal fun HojaTrofeo(
    estado: EstadoMedalla,
    anterior: EstadoMedalla?,
    siguiente: EstadoMedalla?,
    onIr: (String) -> Unit,
    onCerrar: () -> Unit,
    reducirMovimiento: Boolean,
    modifier: Modifier = Modifier,
) {
    val altoVentana = LocalWindowInfo.current.containerSize.height
    val altoMaximo = with(LocalDensity.current) { (altoVentana * FRACCION_ALTO_MAXIMO).toDp() }
    ModalBottomSheet(
        onDismissRequest = onCerrar,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        modifier = modifier.testTag(ETIQUETA_HOJA_TROFEO),
        sheetMaxWidth = Dp.Unspecified,
        shape = Radios.formaHoja,
        containerColor = Color.Transparent,
        dragHandle = null,
    ) {
        HojaInferiorWrc(Modifier.heightIn(max = altoMaximo)) {
            // Cada trofeo abre con su propio desplazamiento, siempre desde arriba.
            key(estado.medalla.id) {
                ContenidoHoja(estado, anterior, siguiente, onIr, onCerrar, reducirMovimiento)
            }
        }
    }
}

/** Lo de dentro de la hoja; deslizar a un lado pasa al trofeo vecino de ese lado. */
@Suppress("LongParameterList") // el trofeo, sus vecinos, las dos salidas y el movimiento
@Composable
private fun ColumnScope.ContenidoHoja(
    estado: EstadoMedalla,
    anterior: EstadoMedalla?,
    siguiente: EstadoMedalla?,
    onIr: (String) -> Unit,
    onCerrar: () -> Unit,
    reducirMovimiento: Boolean,
) {
    Column(
        Modifier
            .weight(1f, fill = false)
            .pointerInput(anterior?.medalla?.id, siguiente?.medalla?.id) {
                var arrastre = 0f
                val umbral = UMBRAL_DESLIZAR.toPx()
                detectHorizontalDragGestures(
                    onDragStart = { arrastre = 0f },
                    onDragEnd = {
                        if (arrastre <= -umbral && siguiente != null) {
                            onIr(siguiente.medalla.id)
                        } else if (arrastre >= umbral && anterior != null) {
                            onIr(anterior.medalla.id)
                        }
                    },
                ) { _, dx -> arrastre += dx }
            }.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(Espacio.m),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        HeroTrofeo(estado, reducirMovimiento, onCerrar)
        CabeceraTrofeo(estado)
        LineaPorQue(estado)
        if (estado.conseguida) {
            Text(
                text = stringResource(R.string.vitrina_humor, estado.medalla.descripcion),
                style = Ayuda.copy(fontStyle = FontStyle.Italic),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag(ETIQUETA_HOJA_HUMOR),
            )
        }
        BloqueProgreso(estado, reducirMovimiento)
        EscaleraBaremos(estado)
        NavegacionTrofeos(estado, anterior, siguiente, onIr)
    }
}

/** El trofeo grande, con la ✕ para cerrar en la esquina. Es una imagen para TalkBack, con el nombre del trofeo. */
@Composable
private fun HeroTrofeo(
    estado: EstadoMedalla,
    reducirMovimiento: Boolean,
    onCerrar: () -> Unit,
) {
    val descripcion = stringResource(R.string.vitrina_desc_trofeo_hoja, estado.medalla.nombre)
    val luz = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = ALTO_HERO)
            .drawBehind {
                drawRect(
                    Brush.radialGradient(
                        listOf(luz, Color.Transparent),
                        center = Offset(size.width / 2f, size.height / 2f),
                        radius = size.height,
                    ),
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        val clave = TrazosTrofeo.claveDe(estado.medalla.id)
        Box(
            Modifier.semantics {
                contentDescription = descripcion
                role = Role.Image
            },
            contentAlignment = Alignment.Center,
        ) {
            if (estado.conseguida && !reducirMovimiento) {
                TrofeoBalanceado(aspectoDe(estado), clave)
            } else {
                Trofeo(aspectoDe(estado), clave, ANCHO_TROFEO_HERO)
            }
        }
        IconButton(onClick = onCerrar, modifier = Modifier.align(Alignment.TopEnd).size(Medidas.zonaTactil)) {
            Icon(
                imageVector = Iconos.Cerrar,
                contentDescription = stringResource(R.string.vitrina_cerrar),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** El trofeo girando un poco a un lado y a otro, con tres destellos que se encienden y se apagan. */
@Composable
private fun TrofeoBalanceado(
    aspecto: AspectoTrofeo,
    clave: String,
) {
    val transicion = rememberInfiniteTransition(label = "trofeo")
    val giro by transicion.animateFloat(
        initialValue = -GIRO_MAXIMO_GRADOS,
        targetValue = GIRO_MAXIMO_GRADOS,
        animationSpec = infiniteRepeatable(tween(BALANCEO_MS, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "giro",
    )
    val destellos =
        listOf(
            transicion.destello(0),
            transicion.destello(BALANCEO_MS / 4),
            transicion.destello(BALANCEO_MS / 2),
        )
    Box(contentAlignment = Alignment.Center) {
        Trofeo(
            aspecto,
            clave,
            ANCHO_TROFEO_HERO,
            Modifier.graphicsLayer {
                rotationY = giro
                cameraDistance = DISTANCIA_CAMARA * density
            },
        )
        Canvas(Modifier.size(ANCHO_TROFEO_HERO + 40.dp, ALTO_HERO)) {
            dibujarDestello(Offset(-0.42f, -0.30f), 5.dp.toPx(), destellos[0].value)
            dibujarDestello(Offset(0.40f, -0.18f), 4.dp.toPx(), destellos[1].value)
            dibujarDestello(Offset(0.28f, -0.40f), 3.dp.toPx(), destellos[2].value)
        }
    }
}

@Composable
private fun InfiniteTransition.destello(retrasoMs: Int): State<Float> =
    animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec =
            infiniteRepeatable(
                tween(BALANCEO_MS),
                RepeatMode.Reverse,
                initialStartOffset = StartOffset(retrasoMs),
            ),
        label = "destello",
    )

/** Una chispa de cuatro puntas a [fraccion] del ancho y el alto desde el centro, con [radio] y opacidad [alfa]. */
private fun DrawScope.dibujarDestello(
    fraccion: Offset,
    radio: Float,
    alfa: Float,
) {
    val centro = Offset(size.width / 2f + fraccion.x * size.width, size.height / 2f + fraccion.y * size.height)
    val chispa =
        Path().apply {
            moveTo(centro.x, centro.y - radio * 2f)
            quadraticTo(centro.x, centro.y, centro.x + radio * 2f, centro.y)
            quadraticTo(centro.x, centro.y, centro.x, centro.y + radio * 2f)
            quadraticTo(centro.x, centro.y, centro.x - radio * 2f, centro.y)
            quadraticTo(centro.x, centro.y, centro.x, centro.y - radio * 2f)
            close()
        }
    drawPath(chispa, LUZ_DESTELLO.copy(alpha = alfa))
}

/** Nombre del trofeo y, si lo tiene, su nivel («Oro», «Etiqueta»). */
@Composable
private fun CabeceraTrofeo(estado: EstadoMedalla) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = estado.medalla.nombre,
            style = Titulo,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.testTag(ETIQUETA_HOJA_NOMBRE).semantics { heading() },
        )
        if (estado.conseguida) {
            val nivel = estado.nivel?.let { nombreNivel(it) } ?: stringResource(R.string.vitrina_nivel_etiqueta)
            Text(
                text = nivel.uppercase(),
                style = EtiquetaIcono,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

/** Por qué está como está: valor, nivel y fecha; o, si faltan datos, el candado con lo que falta. */
@Composable
private fun LineaPorQue(estado: EstadoMedalla) {
    val motivo = estado.motivoBloqueo
    val valor = estado.valor
    Row(
        Modifier.testTag(ETIQUETA_HOJA_PORQUE),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (motivo != null) {
            IconoTrazo("lock", MaterialTheme.colorScheme.onSurfaceVariant, lado = 16.dp)
            Spacer(Modifier.width(6.dp))
            Text(
                text = textoBloqueoLargo(motivo),
                style = Cuerpo,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        } else if (valor != null) {
            Text(
                text = textoPorQue(estado, valor),
                style = Cuerpo,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun textoPorQue(
    estado: EstadoMedalla,
    valor: Double,
): String {
    val base = textoValor(estado.medalla.unidad, valor)
    val conNivel = estado.nivel?.let { stringResource(R.string.vitrina_union, base, nombreNivel(it)) } ?: base
    val fecha = estado.fechaActual?.let { formatearFechaCorta(it) }
    return if (fecha != null) stringResource(R.string.vitrina_union, conNivel, fecha) else conNivel
}

/** La barra hacia el siguiente nivel (o hacia el umbral) con lo que falta y, si se sabe, cuánto tardarás. */
@Composable
private fun BloqueProgreso(
    estado: EstadoMedalla,
    reducirMovimiento: Boolean,
) {
    val motivo = estado.motivoBloqueo
    Column(
        Modifier.fillMaxWidth().testTag(ETIQUETA_HOJA_PROGRESO),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (motivo != null) {
            Text(
                text = stringResource(R.string.vitrina_sin_datos),
                style = Cuerpo.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(text = ayudaBloqueo(motivo), style = Ayuda, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            val esFinal = estado.conseguida && estado.siguiente == null
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = etiquetaProgreso(estado),
                    style = Cuerpo.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                if (!esFinal) {
                    Text(
                        text = stringResource(R.string.vitrina_porcentaje, porcentaje(estado.progreso)),
                        style = Cuerpo.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            BarraAnimada(estado, reducirMovimiento)
            if (!esFinal) {
                textoFaltan(estado)?.let {
                    Text(text = it, style = Ayuda, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun BarraAnimada(
    estado: EstadoMedalla,
    reducirMovimiento: Boolean,
) {
    val objetivo = estado.progreso.toFloat().coerceIn(0f, 1f)
    var mostrado by remember(estado.medalla.id) { mutableFloatStateOf(if (reducirMovimiento) objetivo else 0f) }
    LaunchedEffect(estado.medalla.id, objetivo) { mostrado = objetivo }
    val avance by animateFloatAsState(
        targetValue = mostrado,
        animationSpec = if (reducirMovimiento) snap() else tween(PROGRESO_MS),
        label = "progreso",
    )
    BarraLaton(avance, alto = 10.dp)
}

@Composable
private fun etiquetaProgreso(estado: EstadoMedalla): String =
    stringResource(
        when {
            estado.siguiente == NivelMedalla.BRONCE -> R.string.vitrina_hacia_bronce
            estado.siguiente == NivelMedalla.PLATA -> R.string.vitrina_hacia_plata
            estado.siguiente == NivelMedalla.ORO -> R.string.vitrina_hacia_oro
            estado.medalla.porNiveles -> R.string.vitrina_maximo
            estado.conseguida -> R.string.vitrina_etiqueta_conseguida
            else -> R.string.vitrina_acercandote
        },
    )

/** «faltan 122 km · ~3 semanas» (o «te sobran 2 km» en una etiqueta de «como mucho»); null si no se sabe. */
@Composable
private fun textoFaltan(estado: EstadoMedalla): String? {
    val faltan = estado.faltan ?: return null
    val cantidad = textoCantidad(estado.medalla.unidad, faltan)
    val base =
        if (estado.medalla.sentido == SentidoMedalla.MENOR && !estado.medalla.porNiveles) {
            stringResource(R.string.vitrina_sobran, cantidad)
        } else {
            stringResource(R.string.vitrina_faltan, cantidad)
        }
    val semanas = estado.semanasHastaSiguiente
    val proyeccion =
        when {
            semanas == null -> null
            semanas > SEMANAS_MAXIMAS -> stringResource(R.string.vitrina_semanas_mucho)
            else -> pluralStringResource(R.plurals.vitrina_semanas_aprox, semanas, semanas)
        }
    return if (proyeccion == null) base else stringResource(R.string.vitrina_union, base, proyeccion)
}

/** Fila de abajo: el trofeo anterior a la izquierda, el estante en el centro y el siguiente a la derecha. */
@Composable
private fun NavegacionTrofeos(
    estado: EstadoMedalla,
    anterior: EstadoMedalla?,
    siguiente: EstadoMedalla?,
    onIr: (String) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (anterior != null) {
            VecinoTrofeo(anterior, atras = true, onIr, Modifier.weight(1f))
        } else {
            Spacer(Modifier.weight(1f))
        }
        Text(
            text = nombreCategoria(estado.medalla.categoria),
            style = Ayuda,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = Espacio.xs),
        )
        if (siguiente != null) {
            VecinoTrofeo(siguiente, atras = false, onIr, Modifier.weight(1f))
        } else {
            Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun VecinoTrofeo(
    vecino: EstadoMedalla,
    atras: Boolean,
    onIr: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val color = MaterialTheme.colorScheme.onSurface
    val descripcion =
        stringResource(if (atras) R.string.vitrina_anterior else R.string.vitrina_siguiente, vecino.medalla.nombre)
    Row(
        modifier
            .heightIn(min = Medidas.zonaTactil)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = { onIr(vecino.medalla.id) })
            .testTag(if (atras) ETIQUETA_HOJA_ANTERIOR else ETIQUETA_HOJA_SIGUIENTE)
            .semantics {
                contentDescription = descripcion
                role = Role.Button
            }.padding(horizontal = Espacio.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (atras) Arrangement.Start else Arrangement.End,
    ) {
        if (atras) IconoTrazo("chev", color, Modifier.rotate(180f), lado = 18.dp)
        TextoAjustado(
            texto = vecino.medalla.corto,
            color = color,
            tamanoMaximo = 13.sp,
            alineacion = if (atras) TextAlign.Start else TextAlign.End,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (!atras) IconoTrazo("chev", color, lado = 18.dp)
    }
}
