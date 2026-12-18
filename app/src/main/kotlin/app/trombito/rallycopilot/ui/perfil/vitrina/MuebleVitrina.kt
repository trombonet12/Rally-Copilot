package app.trombito.rallycopilot.ui.perfil.vitrina

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.motor.perfil.CategoriaVitrina
import app.trombito.rallycopilot.motor.perfil.EstadoMedalla
import app.trombito.rallycopilot.ui.theme.Ayuda
import app.trombito.rallycopilot.ui.theme.EtiquetaIcono

private val ANCHO_TROFEO_BALDA = 58.dp
private val ALTO_SUBTEXTO = 30.dp
private const val TROFEOS_POR_BALDA = 4
private const val TAMANO_MINIMO_SP = 10f
private val NOMBRE_MAXIMO = 12.sp
private val SUBTEXTO_MAXIMO = 11.sp

/**
 * Texto que se encoge por pasos hasta caber en su caja y en [maxLineas]: los nombres de las baldas no se cortan ni con
 * la letra grande. El mínimo baja con la escala de fuente para que no acabe más grande de lo que cabe.
 */
@Suppress("LongParameterList") // texto, color, tamaño máximo y las opciones del texto
@Composable
internal fun TextoAjustado(
    texto: String,
    color: Color,
    tamanoMaximo: TextUnit,
    modifier: Modifier = Modifier,
    estilo: TextStyle = EtiquetaIcono,
    maxLineas: Int = 1,
    alineacion: TextAlign = TextAlign.Center,
) {
    val escala = LocalDensity.current.fontScale
    Text(
        text = texto,
        color = color,
        style = estilo,
        textAlign = alineacion,
        maxLines = maxLineas,
        autoSize =
            TextAutoSize.StepBased(
                minFontSize = (TAMANO_MINIMO_SP / maxOf(escala, 1f)).sp,
                maxFontSize = tamanoMaximo,
                stepSize = 0.5.sp,
            ),
        modifier = modifier,
    )
}

/**
 * Un estante de la vitrina: marco de madera con la placa de latón de la [categoria] (icono, nombre y cuántos lleva) y,
 * dentro del cristal, los [estados] en baldas de cuatro. [conseguidos] es lo que cuenta la placa (de toda la
 * categoría, no solo de lo que deja pasar el filtro). Una [nota] opcional va al pie del cristal.
 */
@Suppress("LongParameterList") // un parámetro por cosa del mueble: categoría, trofeos, contador, nota y toque
@Composable
internal fun MuebleVitrina(
    categoria: CategoriaVitrina,
    estados: List<EstadoMedalla>,
    conseguidos: Int,
    onTrofeo: (String) -> Unit,
    modifier: Modifier = Modifier,
    nota: String? = null,
) {
    val paleta = paletaVitrina()
    val nombre = nombreCategoria(categoria)
    Column(
        modifier
            .fillMaxWidth()
            .maderaDeMueble(paleta, RoundedCornerShape(14.dp))
            .padding(8.dp)
            .testTag(ETIQUETA_VITRINA_ESTANTE + categoria.name.lowercase()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PlacaLaton(categoria, nombre, conseguidos)
        CristalVitrina {
            Spacer(Modifier.height(6.dp))
            estados.chunked(TROFEOS_POR_BALDA).forEach { fila ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp)) {
                    repeat(TROFEOS_POR_BALDA) { i ->
                        val estado = fila.getOrNull(i)
                        if (estado != null) {
                            CeldaTrofeo(estado, { onTrofeo(estado.medalla.id) }, Modifier.weight(1f))
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
                TablaVitrina(Modifier.padding(horizontal = 4.dp))
                Spacer(Modifier.height(10.dp))
            }
            if (nota != null) {
                Text(
                    text = nota,
                    style = EtiquetaIcono,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 10.dp, end = 10.dp, bottom = 8.dp),
                )
            }
        }
    }
}

/** Placa de latón del estante: icono de la categoría, su nombre en cursiva y lo que lleva conseguido. */
@Composable
private fun PlacaLaton(
    categoria: CategoriaVitrina,
    nombre: String,
    conseguidos: Int,
) {
    val paleta = paletaVitrina()
    val caracter = categoria == CategoriaVitrina.CARACTER
    val cuenta =
        if (caracter) {
            pluralStringResource(R.plurals.vitrina_etiquetas, conseguidos, conseguidos)
        } else {
            stringResource(R.string.vitrina_estrellas, conseguidos)
        }
    // TalkBack lee la placa entera como un título («Estante de Carretera, 7 trofeos conseguidos») y no el glifo ★.
    val descripcionCuenta =
        if (caracter) cuenta else pluralStringResource(R.plurals.vitrina_estrellas_desc, conseguidos, conseguidos)
    val descripcion = stringResource(R.string.vitrina_desc_estante, nombre, descripcionCuenta)
    val estiloPlaca = EtiquetaIcono.copy(fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Brush.verticalGradient(paleta.placa))
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .semantics(mergeDescendants = true) {
                heading()
                contentDescription = descripcion
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconoTrazo(TrazosTrofeo.claveDe(categoria), paleta.textoPlaca, lado = 18.dp)
        Spacer(Modifier.width(8.dp))
        TextoAjustado(
            texto = nombre.uppercase(),
            color = paleta.textoPlaca,
            tamanoMaximo = 14.sp,
            estilo = estiloPlaca,
            alineacion = TextAlign.Start,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Box(Modifier.clearAndSetSemantics {}) {
            Text(text = cuenta, style = estiloPlaca, color = paleta.textoPlaca)
        }
    }
}

/**
 * Un trofeo en la balda: dibujo, nombre corto y, debajo, su estado (progreso, candado con lo que falta o barra al
 * siguiente nivel). Toda la celda es un botón que abre el detalle y TalkBack la lee entera con [descripcionTrofeo].
 */
@Composable
internal fun CeldaTrofeo(
    estado: EstadoMedalla,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val medalla = estado.medalla
    val descripcion = descripcionTrofeo(estado)
    val colorNombre =
        if (estado.conseguida) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .testTag(ETIQUETA_VITRINA_TROFEO + medalla.id)
            .semantics {
                contentDescription = descripcion
                role = Role.Button
            }.padding(horizontal = 2.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Trofeo(aspectoDe(estado), TrazosTrofeo.claveDe(medalla.id), ANCHO_TROFEO_BALDA)
        Spacer(Modifier.height(4.dp))
        TextoAjustado(
            texto = medalla.corto,
            color = colorNombre,
            tamanoMaximo = NOMBRE_MAXIMO,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(2.dp))
        SubtextoTrofeo(estado)
    }
}

@Composable
private fun SubtextoTrofeo(estado: EstadoMedalla) {
    val apagado = MaterialTheme.colorScheme.onSurfaceVariant
    Box(Modifier.fillMaxWidth().height(ALTO_SUBTEXTO), contentAlignment = Alignment.TopCenter) {
        val motivo = estado.motivoBloqueo
        when {
            motivo != null -> {
                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.Center) {
                    IconoTrazo("lock", apagado, Modifier.padding(top = 1.dp), lado = 10.dp)
                    Spacer(Modifier.width(2.dp))
                    TextoAjustado(
                        texto = textoBloqueo(motivo),
                        color = apagado,
                        tamanoMaximo = SUBTEXTO_MAXIMO,
                        estilo = EtiquetaIcono.copy(fontWeight = FontWeight.Normal),
                        maxLineas = 2,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
            }

            !estado.conseguida -> {
                Text(
                    text = stringResource(R.string.vitrina_porcentaje, porcentaje(estado.progreso)),
                    style = Ayuda.copy(fontSize = 12.sp, lineHeight = 16.sp),
                    color = apagado,
                )
            }

            estado.siguiente != null -> {
                BarraLaton(
                    estado.progreso.toFloat(),
                    Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    alto = 4.dp,
                )
            }
        }
    }
}
