package app.trombito.rallycopilot.ui.perfil

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.motor.perfil.ResumenConduccion
import app.trombito.rallycopilot.motor.perfil.ResumenVias
import app.trombito.rallycopilot.motor.perfil.TipoVia
import app.trombito.rallycopilot.ui.comun.FormatoEs
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.comun.TarjetaWrc
import app.trombito.rallycopilot.ui.theme.Ayuda
import app.trombito.rallycopilot.ui.theme.Cuerpo
import app.trombito.rallycopilot.ui.theme.Espacio
import kotlin.math.roundToInt

const val ETIQUETA_CONDUCE = "conduce"
const val ETIQUETA_CONDUCE_KM = "conduce-km"
const val ETIQUETA_CONDUCE_HORAS = "conduce-horas"
const val ETIQUETA_CONDUCE_VELOCIDAD = "conduce-velocidad"
const val ETIQUETA_CONDUCE_SIN_VIAS = "conduce-sin-vias"
const val ETIQUETA_CONDUCE_CARRETERA = "conduce-carretera-"
const val ETIQUETA_CONDUCE_TIPO = "conduce-tipo-"

/** Cuántas carreteras salen en «Tus carreteras». */
internal const val CARRETERAS_VISIBLES = 5

private const val PORCIENTO = 100

@StringRes
internal fun nombreTipoVia(tipo: TipoVia): Int =
    when (tipo) {
        TipoVia.AUTOVIA -> R.string.conduce_tipo_autovia
        TipoVia.PRINCIPAL -> R.string.conduce_tipo_principal
        TipoVia.SECUNDARIA -> R.string.conduce_tipo_secundaria
        TipoVia.URBANA -> R.string.conduce_tipo_urbana
        TipoVia.OTRAS -> R.string.conduce_tipo_otras
    }

/** Porcentaje entero de cada tipo con kilómetros, el mayor primero (los que redondean a 0 % no salen). */
internal fun repartoPorTipo(vias: ResumenVias): List<Pair<TipoVia, Int>> =
    TipoVia.entries
        .map { it to (vias.fraccion(it) * PORCIENTO).roundToInt() }
        .filter { it.second > 0 }
        .sortedByDescending { it.second }

/**
 * «Cómo conduces»: los tiempos (kilómetros, horas al volante y velocidad media), las cinco carreteras más usadas con
 * sus kilómetros y el reparto por tipo de vía. Sin datos de vías, solo los tiempos y un aviso.
 */
@Composable
internal fun TarjetaComoConduces(resumen: ResumenConduccion) {
    TarjetaWrc(Modifier.fillMaxWidth().testTag(ETIQUETA_CONDUCE), relleno = Espacio.m) {
        EtiquetaConIcono(Iconos.Direcciones, stringResource(R.string.conduce_titulo))
        Subtitulo(stringResource(R.string.conduce_tiempos_titulo))
        FilaDato(stringResource(R.string.conduce_km), FormatoEs.kilometros(resumen.kmTotales), ETIQUETA_CONDUCE_KM)
        if (resumen.horas > 0.0) {
            FilaDato(
                stringResource(R.string.conduce_horas),
                stringResource(R.string.conduce_valor_horas, FormatoEs.decimal(resumen.horas, 1)),
                ETIQUETA_CONDUCE_HORAS,
            )
        }
        resumen.velocidadMediaKmh?.let { media ->
            FilaDato(
                stringResource(R.string.conduce_velocidad),
                stringResource(R.string.conduce_valor_velocidad, media.roundToInt()),
                ETIQUETA_CONDUCE_VELOCIDAD,
            )
            Text(
                text = stringResource(R.string.conduce_velocidad_nota),
                style = Ayuda,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val vias = resumen.vias
        if (vias == null) {
            Text(
                text = stringResource(R.string.conduce_sin_vias),
                style = Cuerpo,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag(ETIQUETA_CONDUCE_SIN_VIAS),
            )
        } else {
            CarreterasMasUsadas(vias)
            TiposDeVia(vias)
        }
    }
}

@Composable
private fun CarreterasMasUsadas(vias: ResumenVias) {
    if (vias.carreteras.isEmpty()) return
    Subtitulo(stringResource(R.string.conduce_carreteras_titulo))
    vias.carreteras.take(CARRETERAS_VISIBLES).forEachIndexed { indice, carretera ->
        FilaDato(
            stringResource(R.string.conduce_carretera_fila, indice + 1, carretera.nombre),
            FormatoEs.kilometros(carretera.km),
            ETIQUETA_CONDUCE_CARRETERA + (indice + 1),
        )
    }
}

@Composable
private fun TiposDeVia(vias: ResumenVias) {
    Subtitulo(stringResource(R.string.conduce_tipos_titulo))
    repartoPorTipo(vias).forEach { (tipo, porcentaje) ->
        val nombre = stringResource(nombreTipoVia(tipo))
        val descripcion = stringResource(R.string.conduce_tipo_descripcion, nombre, porcentaje)
        Column(
            Modifier
                .fillMaxWidth()
                .testTag(ETIQUETA_CONDUCE_TIPO + tipo.name.lowercase())
                .semantics(mergeDescendants = true) { contentDescription = descripcion },
            verticalArrangement = Arrangement.spacedBy(Espacio.xs),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Espacio.m),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = nombre,
                    style = Cuerpo,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = stringResource(R.string.conduce_tipo_porcentaje, porcentaje),
                    style = Cuerpo.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            BarraProgresoWrc(progreso = porcentaje / PORCIENTO.toFloat(), descripcion = descripcion)
        }
    }
}

@Composable
private fun Subtitulo(texto: String) {
    Text(
        text = texto,
        style = Ayuda,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = Espacio.s),
    )
}

/** Una fila «nombre ..... valor»: el nombre a la izquierda (hasta dos líneas) y la cifra a la derecha. */
@Composable
private fun FilaDato(
    nombre: String,
    valor: String,
    etiqueta: String,
) {
    Row(
        Modifier.fillMaxWidth().testTag(etiqueta).semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(Espacio.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = nombre,
            style = Cuerpo,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = valor,
            style = Cuerpo.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
