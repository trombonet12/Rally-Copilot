package app.trombito.rallycopilot.ui.perfil

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.perfil.DIAS_CALOR
import app.trombito.rallycopilot.domain.perfil.FRANJAS_CALOR
import app.trombito.rallycopilot.motor.analisis.KmSemana
import app.trombito.rallycopilot.ui.comun.FormatoEs
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.comun.TarjetaWrc
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.EtiquetaIcono
import app.trombito.rallycopilot.ui.theme.RojoAcento

const val ETIQUETA_PERFIL_ACTIVIDAD = "perfil-actividad"
const val ETIQUETA_PERFIL_SEMANAS = "perfil-semanas"
const val ETIQUETA_PERFIL_CALOR = "perfil-calor"

/** Semanas que dibuja la actividad: unos tres meses. */
internal const val SEMANAS_VISIBLES = 12

private val ALTO_COLUMNAS = 64.dp
private val ALTO_MINIMO_COLUMNA = 3.dp
private val LADO_PUNTO = 7.dp
private val ALTO_CELDA_CALOR = 17.dp
private val ANCHO_ICONO_CALOR = 20.dp
private val LADO_ICONO_CALOR = 14.dp
private val HUECO_CELDAS = 3.dp
private val HUECO_COLUMNAS = 5.dp
private const val OPACIDAD_COLUMNA = 0.7f
private const val OPACIDAD_CELDA_VACIA = 0.6f
private const val CALOR_MINIMO = 0.25f
private const val MITAD = 0.5f

/**
 * Actividad: columnas de los kilómetros de las últimas 12 semanas (la actual en rojo), un punto bajo cada semana con
 * salida y, si hay [salidas], el mapa de calor de cuándo conduces. Las semanas que faltan al principio quedan vacías.
 */
@Composable
internal fun BloqueActividad(
    semanas: List<KmSemana>,
    salidas: List<Int>?,
    modifier: Modifier = Modifier,
) {
    val ultimas = semanas.takeLast(SEMANAS_VISIBLES)
    val huecos = List(SEMANAS_VISIBLES - ultimas.size) { null }
    val columnas: List<KmSemana?> = huecos + ultimas
    TarjetaWrc(modifier.fillMaxWidth().testTag(ETIQUETA_PERFIL_ACTIVIDAD), relleno = Espacio.m) {
        EncabezadoBloque(
            icono = Iconos.Grafico,
            titulo = stringResource(R.string.perfil_actividad_titulo),
            contador = stringResource(R.string.perfil_actividad_contador, SEMANAS_VISIBLES),
        )
        Spacer(Modifier.height(Espacio.m))
        ColumnasSemanas(columnas, ultimas)
        if (salidas != null) {
            Spacer(Modifier.height(Espacio.m))
            Box(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
            Spacer(Modifier.height(Espacio.m))
            CalorSemana(salidas)
            Text(
                text = stringResource(R.string.perfil_calor_titulo),
                style = EtiquetaIcono,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Espacio.s),
            )
        }
    }
}

@Composable
private fun ColumnasSemanas(
    columnas: List<KmSemana?>,
    reales: List<KmSemana>,
) {
    val maximo = reales.maxOfOrNull { it.km } ?: 0.0
    val descripcion =
        stringResource(
            R.string.perfil_semanas_descripcion,
            reales.size,
            FormatoEs.kilometros(reales.sumOf { it.km }),
            FormatoEs.kilometros(maximo),
        )
    val activa = MaterialTheme.colorScheme.primary.copy(alpha = OPACIDAD_COLUMNA)
    val vacia = MaterialTheme.colorScheme.surfaceContainerHighest
    val punto = MaterialTheme.colorScheme.primary
    Column(
        Modifier
            .fillMaxWidth()
            .testTag(ETIQUETA_PERFIL_SEMANAS)
            .clearAndSetSemantics { contentDescription = descripcion },
        verticalArrangement = Arrangement.spacedBy(Espacio.s),
    ) {
        Row(
            Modifier.fillMaxWidth().height(ALTO_COLUMNAS),
            horizontalArrangement = Arrangement.spacedBy(HUECO_COLUMNAS),
            verticalAlignment = Alignment.Bottom,
        ) {
            columnas.forEachIndexed { indice, semana ->
                if (semana == null) {
                    Spacer(Modifier.weight(1f))
                } else {
                    val proporcion = if (maximo > 0.0) (semana.km / maximo).toFloat() else 0f
                    val color =
                        when {
                            indice == columnas.lastIndex -> RojoAcento
                            semana.km > 0.0 -> activa
                            else -> vacia
                        }
                    Box(
                        Modifier
                            .weight(1f)
                            .height(maxOf(ALTO_MINIMO_COLUMNA, ALTO_COLUMNAS * proporcion))
                            .background(color, RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)),
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(HUECO_COLUMNAS)) {
            columnas.forEach { semana ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    if (semana != null) {
                        Box(Modifier.size(LADO_PUNTO).background(if (semana.km > 0.0) punto else vacia, CircleShape))
                    }
                }
            }
        }
    }
}

private fun iconoFranja(franja: Int): ImageVector =
    when (franja) {
        0 -> IconosPerfil.Amanecer
        1 -> Iconos.TemaClaro
        2 -> IconosPerfil.Atardecer
        else -> Iconos.TemaOscuro
    }

/** Color de una celda del mapa de calor: de la pista tenue al ámbar y, en lo más frecuente, al rojo. */
private fun colorCalor(
    cuenta: Int,
    maximo: Int,
    vacio: Color,
    medio: Color,
    caliente: Color,
): Color {
    if (cuenta <= 0 || maximo <= 0) return vacio
    val t = CALOR_MINIMO + (1f - CALOR_MINIMO) * cuenta / maximo
    return if (t < MITAD) lerp(vacio, medio, t / MITAD) else lerp(medio, caliente, (t - MITAD) / MITAD)
}

/** Lo que lee TalkBack del mapa: la celda con más salidas (día y franja) o, sin salidas, el nombre del mapa. */
@Composable
private fun descripcionCalor(
    salidas: List<Int>,
    maximo: Int,
): String {
    if (maximo <= 0) return stringResource(R.string.perfil_calor_descripcion)
    val mejor = salidas.indexOf(maximo)
    val dia = stringArrayResource(R.array.perfil_dias_largo)[mejor % DIAS_CALOR]
    val franja = stringArrayResource(R.array.perfil_franjas_calor)[mejor / DIAS_CALOR]
    return stringResource(R.string.perfil_calor_descripcion_max, dia, franja, maximo)
}

/**
 * Mapa de calor de cuándo conduces: siete días (lunes a domingo) por cuatro franjas del día, cada celda más cálida
 * cuantas más salidas. [salidas] son 28 enteros (`franja * 7 + dia`). Es decorativo para TalkBack: un solo anuncio.
 */
@Composable
internal fun CalorSemana(
    salidas: List<Int>,
    modifier: Modifier = Modifier,
) {
    require(salidas.size == FRANJAS_CALOR * DIAS_CALOR) { "Las salidas son 28 celdas" }
    val dias = stringArrayResource(R.array.perfil_dias_corto)
    val maximo = salidas.max()
    val descripcion = descripcionCalor(salidas, maximo)
    val vacio = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = OPACIDAD_CELDA_VACIA)
    val medio = MaterialTheme.colorScheme.primary
    Column(
        modifier
            .fillMaxWidth()
            .testTag(ETIQUETA_PERFIL_CALOR)
            .clearAndSetSemantics { contentDescription = descripcion },
        verticalArrangement = Arrangement.spacedBy(HUECO_CELDAS),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(HUECO_CELDAS)) {
            Spacer(Modifier.width(ANCHO_ICONO_CALOR))
            dias.forEach { dia ->
                Text(
                    text = dia,
                    style = EtiquetaIcono.copy(fontSize = 10.sp, lineHeight = 12.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        repeat(FRANJAS_CALOR) { franja ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(HUECO_CELDAS),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.width(ANCHO_ICONO_CALOR), contentAlignment = Alignment.CenterStart) {
                    Icon(
                        iconoFranja(franja),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(LADO_ICONO_CALOR),
                    )
                }
                repeat(DIAS_CALOR) { dia ->
                    val color = colorCalor(salidas[franja * DIAS_CALOR + dia], maximo, vacio, medio, RojoAcento)
                    Box(
                        Modifier
                            .weight(1f)
                            .height(ALTO_CELDA_CALOR)
                            .background(color, RoundedCornerShape(3.dp)),
                    )
                }
            }
        }
    }
}
