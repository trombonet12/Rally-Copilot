@file:Suppress("TooManyFunctions") // la pantalla agrupa un bloque de controles por ajuste y sus símbolos

package app.trombito.rallycopilot.ui.ajustes

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.ajustes.ColorMarcador
import app.trombito.rallycopilot.domain.ajustes.ContornoMarcador
import app.trombito.rallycopilot.domain.ajustes.IconoPosicion
import app.trombito.rallycopilot.domain.ajustes.OpcionesMarcador
import app.trombito.rallycopilot.domain.ajustes.TamanoMarcador
import app.trombito.rallycopilot.ui.comun.BarraSuperior
import app.trombito.rallycopilot.ui.comun.BotonIcono
import app.trombito.rallycopilot.ui.comun.FondoWrc
import app.trombito.rallycopilot.ui.comun.nombre
import app.trombito.rallycopilot.ui.mapa.bitmapMarcador
import app.trombito.rallycopilot.ui.mapa.ladoBitmapMarcadorDp
import app.trombito.rallycopilot.ui.theme.Ayuda
import app.trombito.rallycopilot.ui.theme.Cuerpo
import app.trombito.rallycopilot.ui.theme.Espacio

const val ETIQUETA_COLOR_PRINCIPAL_PREFIJO = "icono-posicion-principal-"
const val ETIQUETA_COLOR_ACENTO_PREFIJO = "icono-posicion-acento-"
const val ETIQUETA_CONTORNO_PREFIJO = "icono-posicion-contorno-"
const val ETIQUETA_HALO_PREFIJO = "icono-posicion-halo-"
const val ETIQUETA_TAMANO_PREFIJO = "icono-posicion-tamano-"
const val ETIQUETA_TAMANO_SIMBOLO_PREFIJO = "icono-posicion-simbolo-de-tamano-"
const val ETIQUETA_DORSAL = "icono-posicion-dorsal"
const val ETIQUETA_RESTABLECER = "icono-posicion-restablecer"

/** Callbacks de la pantalla «Icono de posición». */
data class AccionesIconoPosicion(
    val onVolver: () -> Unit = {},
    val onIcono: (IconoPosicion) -> Unit = {},
    val onPrincipal: (ColorMarcador) -> Unit = {},
    val onAcento: (ColorMarcador) -> Unit = {},
    val onContorno: (ContornoMarcador) -> Unit = {},
    val onHalo: (Boolean) -> Unit = {},
    val onTamano: (TamanoMarcador) -> Unit = {},
    val onDorsal: (String) -> Unit = {},
    val onRestablecer: () -> Unit = {},
)

private val LADO_TACTIL = 48.dp
private val LADO_ICONO_REJILLA = 44.dp
private val LADO_MUESTRA = 32.dp
private val LADO_SIMBOLO = 28.dp

/** Lo que mide, como mucho, el dibujo del tamaño más grande dentro de su botón (el resto, en proporción). */
private const val LADO_MAXIMO_SIMBOLO_TAMANO_DP = 40f
private val ESCALA_SIMBOLO_TAMANO = LADO_MAXIMO_SIMBOLO_TAMANO_DP / ladoBitmapMarcadorDp(TamanoMarcador.ENORME)

/** Con menos ancho que esto por botón, la rejilla baja una columna (cada botón es un objetivo de 48 dp). */
private val ANCHO_MINIMO_COLUMNA = 52.dp
private const val COLUMNAS_MAX_ICONOS = 6
private const val COLUMNAS_MIN_ICONOS = 3
private const val MUESTRAS_EN_FILA = 8
private const val MUESTRAS_EN_DOS_FILAS = 4

/**
 * Ajustes > Mapa > Icono de posición: arriba, la vista previa en vivo del marcador sobre mapa claro, oscuro y satélite
 * (gira despacio); debajo, la rejilla de los once iconos y los ajustes de color principal y de acento, contorno, halo,
 * tamaño y dorsal (solo en los iconos que lo admiten). Todo se guarda al tocar. [rotar] apaga el giro de la vista
 * previa (pruebas). En apaisado, la vista previa a la izquierda y los controles a la derecha.
 */
@Composable
fun IconoPosicionScreen(
    estado: IconoPosicionUiState,
    acciones: AccionesIconoPosicion,
    modifier: Modifier = Modifier,
    rotar: Boolean = true,
) {
    FondoWrc(modifier) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            BarraSuperior(stringResource(R.string.ajustes_icono_titulo), acciones.onVolver)
            BoxWithConstraints(Modifier.weight(1f)) {
                if (maxWidth > maxHeight) {
                    Row(
                        modifier = Modifier.padding(horizontal = Espacio.l).padding(bottom = Espacio.s),
                        horizontalArrangement = Arrangement.spacedBy(Espacio.l),
                    ) {
                        PreviaMarcador(
                            estado.icono,
                            estado.opciones,
                            Modifier.weight(1f).fillMaxHeight(),
                            horizontal = false,
                            rotar = rotar,
                        )
                        Controles(estado, acciones, Modifier.weight(1f))
                    }
                } else {
                    Column(
                        modifier = Modifier.padding(horizontal = Espacio.l),
                        verticalArrangement = Arrangement.spacedBy(Espacio.m),
                    ) {
                        PreviaMarcador(estado.icono, estado.opciones, rotar = rotar)
                        Controles(estado, acciones, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun Controles(
    estado: IconoPosicionUiState,
    acciones: AccionesIconoPosicion,
    modifier: Modifier = Modifier,
) {
    val icono = estado.icono
    val opciones = estado.opciones
    BoxWithConstraints(modifier) {
        val ancho = maxWidth
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = Espacio.l),
            verticalArrangement = Arrangement.spacedBy(Espacio.l),
        ) {
            BloqueIconos(icono, ancho, acciones.onIcono)
            BloqueColores(
                titulo = R.string.icono_posicion_color_principal,
                actual = opciones.principalDe(icono),
                prefijo = ETIQUETA_COLOR_PRINCIPAL_PREFIJO,
                ancho = ancho,
                onColor = acciones.onPrincipal,
            )
            if (icono.usaAcento) {
                BloqueColores(
                    titulo = R.string.icono_posicion_color_acento,
                    actual = opciones.acentoDe(icono),
                    prefijo = ETIQUETA_COLOR_ACENTO_PREFIJO,
                    ancho = ancho,
                    onColor = acciones.onAcento,
                )
            }
            BloqueContorno(opciones.contorno, acciones.onContorno)
            BloqueHalo(opciones.halo, acciones.onHalo)
            BloqueTamano(icono, opciones, acciones.onTamano)
            if (icono.admiteDorsal) BloqueDorsal(icono, opciones.dorsal, acciones.onDorsal)
            PieAjuste(acciones.onRestablecer)
        }
    }
}

@Composable
private fun TituloBloque(
    texto: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = texto,
        style = Cuerpo.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.semantics { heading() },
    )
}

@Composable
private fun Bloque(
    titulo: String,
    contenido: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Espacio.xs)) {
        TituloBloque(titulo)
        contenido()
    }
}

/** Reparte [elementos] en filas de [columnas], cada uno en una celda del mismo ancho (la última fila se completa). */
@Composable
private fun <T> Rejilla(
    elementos: List<T>,
    columnas: Int,
    celda: @Composable (T) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Espacio.xs)) {
        elementos.chunked(columnas).forEach { fila ->
            Row(Modifier.fillMaxWidth()) {
                fila.forEach { elemento ->
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { celda(elemento) }
                }
                repeat(columnas - fila.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

private fun columnasDeIconos(ancho: Dp): Int =
    (ancho / ANCHO_MINIMO_COLUMNA).toInt().coerceIn(COLUMNAS_MIN_ICONOS, COLUMNAS_MAX_ICONOS)

private fun columnasDeMuestras(ancho: Dp): Int =
    if (ancho >= ANCHO_MINIMO_COLUMNA * MUESTRAS_EN_FILA) MUESTRAS_EN_FILA else MUESTRAS_EN_DOS_FILAS

@Composable
private fun BloqueIconos(
    actual: IconoPosicion,
    ancho: Dp,
    onIcono: (IconoPosicion) -> Unit,
) {
    Bloque(stringResource(R.string.icono_posicion_icono, stringResource(actual.nombre()))) {
        Rejilla(IconoPosicion.entries, columnasDeIconos(ancho)) { icono ->
            BotonIcono(
                descripcion = stringResource(icono.nombre()),
                onClick = { onIcono(icono) },
                modifier = Modifier.testTag(ETIQUETA_ICONO_PREFIJO + icono.name.lowercase()),
                estado = estadoSeleccion(icono == actual),
            ) { MiniaturaIcono(icono) }
        }
    }
}

/** El icono con sus colores de fábrica, a 44 dp, para la rejilla. */
@Composable
private fun MiniaturaIcono(icono: IconoPosicion) {
    val densidad = LocalDensity.current.density
    val imagen = remember(icono, densidad) { bitmapMarcador(icono, OpcionesMarcador(), densidad).asImageBitmap() }
    Image(imagen, contentDescription = null, modifier = Modifier.size(LADO_ICONO_REJILLA))
}

@Composable
private fun BloqueColores(
    @StringRes titulo: Int,
    actual: ColorMarcador,
    prefijo: String,
    ancho: Dp,
    onColor: (ColorMarcador) -> Unit,
) {
    Bloque(stringResource(titulo)) {
        Rejilla(ColorMarcador.entries, columnasDeMuestras(ancho)) { color ->
            BotonIcono(
                descripcion = stringResource(color.nombre()),
                onClick = { onColor(color) },
                modifier = Modifier.testTag(prefijo + color.name.lowercase()),
                estado = estadoSeleccion(color == actual),
            ) { MuestraColor(color) }
        }
    }
}

@Composable
private fun MuestraColor(color: ColorMarcador) {
    Box(
        Modifier
            .size(LADO_MUESTRA)
            .background(Color(color.argb), CircleShape)
            .border(1.5.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f), CircleShape),
    )
}

@Composable
private fun FilaBotones(contenido: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Espacio.s)) { contenido() }
}

@Composable
private fun BloqueContorno(
    actual: ContornoMarcador,
    onContorno: (ContornoMarcador) -> Unit,
) {
    Bloque(stringResource(R.string.icono_posicion_contorno)) {
        FilaBotones {
            ContornoMarcador.entries.forEach { contorno ->
                BotonIcono(
                    descripcion = stringResource(contorno.descripcion()),
                    onClick = { onContorno(contorno) },
                    modifier = Modifier.testTag(ETIQUETA_CONTORNO_PREFIJO + contorno.name.lowercase()),
                    estado = estadoSeleccion(contorno == actual),
                ) { SimboloContorno(contorno) }
            }
        }
    }
}

@StringRes
private fun ContornoMarcador.descripcion(): Int =
    when (this) {
        ContornoMarcador.OSCURO -> R.string.icono_posicion_contorno_oscuro
        ContornoMarcador.CLARO -> R.string.icono_posicion_contorno_claro
        ContornoMarcador.NINGUNO -> R.string.icono_posicion_contorno_ninguno
    }

private val LATON_SIMBOLO = Color(0xFFE5AB46)
private val CARBON_SIMBOLO = Color(0xFF0E0F12)
private val CREMA_SIMBOLO = Color(0xFFF2EDE0)

/** Un disco latón con el contorno que representa el botón (oscuro, claro o ninguno). */
@Composable
private fun SimboloContorno(contorno: ContornoMarcador) {
    Canvas(Modifier.size(LADO_SIMBOLO)) {
        val centro = Offset(size.width / 2, size.height / 2)
        val radio = size.minDimension * 0.29f
        val borde =
            when (contorno) {
                ContornoMarcador.OSCURO -> CARBON_SIMBOLO
                ContornoMarcador.CLARO -> CREMA_SIMBOLO
                ContornoMarcador.NINGUNO -> null
            }
        if (borde != null) drawCircle(borde, radio + size.minDimension * 0.07f, centro)
        drawCircle(LATON_SIMBOLO, radio, centro)
    }
}

@Composable
private fun BloqueHalo(
    actual: Boolean,
    onHalo: (Boolean) -> Unit,
) {
    Bloque(stringResource(R.string.icono_posicion_halo)) {
        FilaBotones {
            listOf(false, true).forEach { conHalo ->
                BotonIcono(
                    descripcion =
                        stringResource(
                            if (conHalo) R.string.icono_posicion_halo_si else R.string.icono_posicion_halo_no,
                        ),
                    onClick = { onHalo(conHalo) },
                    modifier = Modifier.testTag(ETIQUETA_HALO_PREFIJO + if (conHalo) "si" else "no"),
                    estado = estadoSeleccion(conHalo == actual),
                ) { SimboloHalo(conHalo) }
            }
        }
    }
}

@Composable
private fun SimboloHalo(conHalo: Boolean) {
    Canvas(Modifier.size(LADO_SIMBOLO)) {
        val centro = Offset(size.width / 2, size.height / 2)
        if (conHalo) drawCircle(LATON_SIMBOLO.copy(alpha = 0.35f), size.minDimension * 0.46f, centro)
        drawCircle(LATON_SIMBOLO, size.minDimension * 0.22f, centro)
    }
}

@Composable
private fun BloqueTamano(
    icono: IconoPosicion,
    opciones: OpcionesMarcador,
    onTamano: (TamanoMarcador) -> Unit,
) {
    Bloque(stringResource(R.string.icono_posicion_tamano)) {
        FilaBotones {
            TamanoMarcador.entries.forEach { tamano ->
                BotonIcono(
                    descripcion = stringResource(R.string.icono_posicion_tamano_dp, tamano.dp),
                    onClick = { onTamano(tamano) },
                    modifier = Modifier.testTag(ETIQUETA_TAMANO_PREFIJO + tamano.dp),
                    estado = estadoSeleccion(tamano == opciones.tamano),
                ) { SimboloTamano(icono, opciones, tamano) }
            }
        }
    }
}

/**
 * El icono elegido, con sus colores y su contorno, a la escala del [tamano] del botón: los cuatro botones llevan el
 * mismo dibujo y crecen en proporción a su tamaño real (sin halo ni dorsal, que a esta escala no se leen).
 */
@Composable
private fun SimboloTamano(
    icono: IconoPosicion,
    opciones: OpcionesMarcador,
    tamano: TamanoMarcador,
) {
    val densidad = LocalDensity.current.density
    val propias = remember(opciones, tamano) { opciones.copy(tamano = tamano, halo = false, dorsal = "") }
    val imagen = remember(icono, propias, densidad) { bitmapMarcador(icono, propias, densidad).asImageBitmap() }
    Image(
        bitmap = imagen,
        contentDescription = null,
        modifier =
            Modifier
                .testTag(ETIQUETA_TAMANO_SIMBOLO_PREFIJO + tamano.dp)
                .size((ladoBitmapMarcadorDp(tamano) * ESCALA_SIMBOLO_TAMANO).dp),
    )
}

@Composable
private fun BloqueDorsal(
    icono: IconoPosicion,
    dorsal: String,
    onDorsal: (String) -> Unit,
) {
    var texto by remember(icono) { mutableStateOf(dorsal) }
    Bloque(stringResource(R.string.icono_posicion_dorsal)) {
        OutlinedTextField(
            value = texto,
            onValueChange = {
                val limpio = OpcionesMarcador.limpiarDorsal(it)
                texto = limpio
                onDorsal(limpio)
            },
            singleLine = true,
            label = { Text(stringResource(R.string.icono_posicion_dorsal_campo)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
            modifier = Modifier.fillMaxWidth().heightIn(min = LADO_TACTIL).testTag(ETIQUETA_DORSAL),
        )
    }
}

@Composable
private fun PieAjuste(onRestablecer: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Espacio.s),
    ) {
        Text(
            text = stringResource(R.string.icono_posicion_guardado),
            style = Ayuda,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        TextButton(
            onClick = onRestablecer,
            modifier = Modifier.heightIn(min = LADO_TACTIL).testTag(ETIQUETA_RESTABLECER),
        ) { Text(stringResource(R.string.icono_posicion_restablecer)) }
    }
}
