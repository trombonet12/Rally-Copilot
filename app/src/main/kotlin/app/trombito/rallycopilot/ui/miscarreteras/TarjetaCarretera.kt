package app.trombito.rallycopilot.ui.miscarreteras

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.motor.analisis.FichaCarretera
import app.trombito.rallycopilot.motor.analisis.OrdenCarreteras
import app.trombito.rallycopilot.ui.comun.FilaBarra
import app.trombito.rallycopilot.ui.comun.FormatoEs
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.comun.TarjetaWrc
import app.trombito.rallycopilot.ui.theme.Espacio

/** Prefijo de la etiqueta de prueba de cada fila: `carreteras-tarjeta-<id de la carretera>`. */
const val ETIQUETA_CARRETERAS_TARJETA_PREFIJO = "carreteras-tarjeta-"

private const val FRACCION_MIN_BARRA_USO = 0.04f
private const val ESCALA_MIN = 0.000_000_001

/** La escala de las barras de la lista: el mayor valor de cada orden entre las carreteras que se enseñan. */
internal class EscalaFilas(
    val maxMetros: Double,
    val maxCurvasPorKm: Double,
) {
    companion object {
        fun de(fichas: List<FichaCarretera>) =
            EscalaFilas(
                maxMetros = fichas.maxOfOrNull { it.metros } ?: 0.0,
                maxCurvasPorKm = fichas.maxOfOrNull { curvasPorKmSiFiable(it) ?: 0.0 } ?: 0.0,
            )
    }
}

/** Curvas por km solo si hay curvas y la carretera tiene al menos 1 km conducido (con menos, el dato no dice nada). */
internal fun curvasPorKmSiFiable(ficha: FichaCarretera): Double? =
    ficha.curvasPorKm?.takeIf { ficha.curvas.total > 0 && ficha.km >= 1.0 }

/** Qué parte de la barra llena la [ficha] con el [orden] elegido: curvas por km con Curvas; kilómetros con el resto. */
internal fun fraccionDeFila(
    ficha: FichaCarretera,
    orden: OrdenCarreteras,
    escala: EscalaFilas,
): Float {
    val parte =
        if (orden == OrdenCarreteras.CURVAS) {
            (curvasPorKmSiFiable(ficha) ?: 0.0) / escala.maxCurvasPorKm.coerceAtLeast(ESCALA_MIN)
        } else {
            ficha.metros / escala.maxMetros.coerceAtLeast(1.0)
        }
    return parte.toFloat().coerceIn(0f, 1f).let { if (it > 0f) it.coerceAtLeast(FRACCION_MIN_BARRA_USO) else 0f }
}

/** Las dos cifras de una fila: la destacada es la del orden activo. */
private class CifrasFila(
    val principal: String,
    val secundaria: String,
)

@Composable
private fun cifrasDeFila(
    ficha: FichaCarretera,
    orden: OrdenCarreteras,
): CifrasFila {
    val km = FormatoEs.distancia(ficha.metros)
    val sinDato = stringResource(R.string.carreteras_sin_dato)
    return when (orden) {
        OrdenCarreteras.USO -> {
            CifrasFila(km, stringResource(R.string.carreteras_veces, ficha.viajes))
        }

        OrdenCarreteras.CURVAS -> {
            val curvas = curvasPorKmSiFiable(ficha)?.let { formatoCurvasPorKm(it) }
            CifrasFila(curvas?.let { stringResource(R.string.carreteras_curvas_km_corto, it) } ?: sinDato, km)
        }

        OrdenCarreteras.RECIENTE -> {
            CifrasFila(ficha.ultimaVezMs?.let { formatoFechaCorta(it) } ?: sinDato, km)
        }
    }
}

/**
 * La fila de una carretera: su placa (las calles, su nombre encima), una barra del orden activo, las dos cifras (la
 * del orden delante) y la flecha. Toda ella es un botón que abre su ficha.
 */
@Composable
internal fun TarjetaCarretera(
    ficha: FichaCarretera,
    orden: OrdenCarreteras,
    escala: EscalaFilas,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cifras = cifrasDeFila(ficha, orden)
    val barra = fraccionDeFila(ficha, orden, escala)
    val descripcion = descripcionDeFila(ficha)
    TarjetaWrc(
        modifier.testTag(ETIQUETA_CARRETERAS_TARJETA_PREFIJO + ficha.id),
        relleno = Espacio.m,
        onClick = onClick,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Espacio.s)) {
            Column(Modifier.weight(1f)) {
                // Con placa, ella ya dice cuál es la carretera; sin placa, el nombre encima de la barra.
                if (ficha.ref == null) {
                    Text(
                        ficha.nombre.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                FilaBarra(
                    descripcion = descripcion,
                    progreso = barra,
                    placa = ficha.ref,
                    valor = cifras.principal,
                    secundario = cifras.secundaria,
                )
            }
            Icon(Iconos.Siguiente, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Primero las carreteras con referencia, en su orden; después las calles (sin referencia), también en su orden. */
internal fun separarCalles(fichas: List<FichaCarretera>): Pair<List<FichaCarretera>, List<FichaCarretera>> =
    fichas.partition { it.ref != null }

/** Lo que lee TalkBack de una fila: «Ma-10 Carretera de Valldemossa, 86,0 km, 6 viajes». */
@Composable
internal fun descripcionDeFila(ficha: FichaCarretera): String {
    val nombre = listOfNotNull(ficha.ref, ficha.nombre).joinToString(" ")
    return stringResource(
        R.string.carreteras_fila_descripcion,
        nombre,
        FormatoEs.distancia(ficha.metros),
        pluralStringResource(R.plurals.carreteras_viajes, ficha.viajes, ficha.viajes),
    )
}
