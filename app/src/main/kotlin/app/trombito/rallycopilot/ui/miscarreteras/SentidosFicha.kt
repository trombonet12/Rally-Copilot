package app.trombito.rallycopilot.ui.miscarreteras

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.motor.analisis.FichaCarretera
import app.trombito.rallycopilot.motor.analisis.SentidoCarretera
import app.trombito.rallycopilot.motor.vias.SentidoVia
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.comun.Sparkline
import app.trombito.rallycopilot.ui.theme.Ayuda
import app.trombito.rallycopilot.ui.theme.Espacio
import kotlin.math.roundToInt

/** Prefijo de la etiqueta de prueba de cada columna: `ficha-sentido-<CRECIENTE|DECRECIENTE|DESCONOCIDO>`. */
const val ETIQUETA_FICHA_SENTIDO_PREFIJO = "ficha-sentido-"
const val ETIQUETA_FICHA_SENTIDOS = "ficha-sentidos"

/** Prefijo de la etiqueta del sparkline de cada sentido: `ficha-sparkline-<CRECIENTE|DECRECIENTE|DESCONOCIDO>`. */
const val ETIQUETA_FICHA_SPARKLINE_PREFIJO = "ficha-sparkline-"

private val LADO_FLECHA = 18.dp
private val ALTO_SPARKLINE = 26.dp
private val ANCHO_SPARKLINE = 120.dp
private const val MIN_PUNTOS_SPARKLINE = 2

/** La flecha de un sentido: hacia arriba si crece el punto kilométrico, hacia abajo si decrece. */
internal fun iconoDeSentido(sentido: SentidoVia): ImageVector =
    when (sentido) {
        SentidoVia.CRECIENTE -> Iconos.FlechaArriba
        SentidoVia.DECRECIENTE -> Iconos.FlechaAbajo
        SentidoVia.DESCONOCIDO -> Iconos.Regla
    }

/**
 * El ritmo en cada sentido, en dos columnas: la flecha, la velocidad media en marcha y en cuántos viajes se fue así,
 * con el destino debajo («Hacia Sóller») y, si se conoce, el ritmo viaje a viaje en [ritmos]. Si ningún viaje se pudo
 * orientar, una sola columna con el ritmo de la carretera entera.
 */
@Composable
internal fun SentidosFicha(
    ficha: FichaCarretera,
    destinos: Map<SentidoVia, String>,
    modifier: Modifier = Modifier,
    ritmos: Map<SentidoVia, List<Double>> = emptyMap(),
) {
    val orientada = ficha.creciente.viajes > 0 || ficha.decreciente.viajes > 0 || ficha.sinSentido.viajes == 0
    Column(modifier.testTag(ETIQUETA_FICHA_SENTIDOS), verticalArrangement = Arrangement.spacedBy(Espacio.s)) {
        CabeceraBloque(Iconos.Direcciones, stringResource(R.string.ficha_sentidos_titulo))
        if (orientada) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Espacio.l)) {
                val columna = Modifier.weight(1f)
                ColumnaSentido(SentidoVia.CRECIENTE, ficha.creciente, destinos, ritmos, columna)
                ColumnaSentido(SentidoVia.DECRECIENTE, ficha.decreciente, destinos, ritmos, columna)
            }
        } else {
            ColumnaSentido(SentidoVia.DESCONOCIDO, ficha.sinSentido, destinos, ritmos, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun ColumnaSentido(
    sentido: SentidoVia,
    datos: SentidoCarretera,
    destinos: Map<SentidoVia, String>,
    ritmos: Map<SentidoVia, List<Double>>,
    modifier: Modifier = Modifier,
) {
    val etiqueta = etiquetaSentido(sentido, destinos[sentido])
    val kmh = datos.velMediaKmh?.roundToInt()
    val ritmo = kmh?.let { stringResource(R.string.carreteras_ritmo, it) }
    val viajes = pluralStringResource(R.plurals.carreteras_viajes, datos.viajes, datos.viajes)
    val resumen = if (ritmo != null) "$ritmo, $viajes" else stringResource(R.string.ficha_sentido_sin_datos)
    val descripcion = stringResource(R.string.ficha_sentido_descripcion, etiqueta, resumen)
    val serie = ritmos[sentido].orEmpty()
    Column(
        modifier
            .testTag(ETIQUETA_FICHA_SENTIDO_PREFIJO + sentido.name)
            .clearAndSetSemantics { contentDescription = descripcion },
        verticalArrangement = Arrangement.spacedBy(Espacio.xs),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Espacio.xs)) {
            Icon(
                iconoDeSentido(sentido),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(LADO_FLECHA),
            )
            if (ritmo != null) {
                Text(
                    ritmo,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    stringResource(R.string.carreteras_veces, datos.viajes),
                    style = Ayuda,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(etiqueta, style = Ayuda, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (ritmo == null) {
            Text(
                stringResource(R.string.ficha_sentido_sin_datos),
                style = Ayuda,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else if (serie.size >= MIN_PUNTOS_SPARKLINE) {
            Box(Modifier.testTag(ETIQUETA_FICHA_SPARKLINE_PREFIJO + sentido.name)) {
                Sparkline(serie, ancho = ANCHO_SPARKLINE, alto = ALTO_SPARKLINE, area = true)
            }
        }
    }
}
