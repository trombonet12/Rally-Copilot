package app.trombito.rallycopilot.ui.perfil

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.fuerzas.EstiloConduccion
import app.trombito.rallycopilot.ui.comun.FormatoEs
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.comun.TarjetaWrc
import app.trombito.rallycopilot.ui.theme.Ayuda
import app.trombito.rallycopilot.ui.theme.CifraMedia
import app.trombito.rallycopilot.ui.theme.Cuerpo
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.LocalColoresRally
import kotlin.math.roundToInt

const val ETIQUETA_ESTILO = "estilo-conduccion"
const val ETIQUETA_ESTILO_VACIO = "estilo-vacio"
const val ETIQUETA_ESTILO_SUAVIDAD = "estilo-suavidad"
const val ETIQUETA_ESTILO_ETIQUETA = "estilo-etiqueta"
const val ETIQUETA_ESTILO_FRENADAS = "estilo-frenadas"
const val ETIQUETA_ESTILO_ACELERACIONES = "estilo-aceleraciones"
const val ETIQUETA_ESTILO_CURVAS = "estilo-curvas"
const val ETIQUETA_ESTILO_PICO_FRENADA = "estilo-pico-frenada"
const val ETIQUETA_ESTILO_PICO_ACELERACION = "estilo-pico-aceleracion"
const val ETIQUETA_ESTILO_PICO_CURVA = "estilo-pico-curva"
const val ETIQUETA_ESTILO_LIMITE = "estilo-limite"
const val ETIQUETA_ESTILO_EXCESO = "estilo-exceso"
const val ETIQUETA_ESTILO_FRASE = "estilo-frase"

/** La etiqueta de la suavidad: «Suave» desde 75, «Normal» de 50 a 74 y «Brusco» por debajo de 50. */
enum class EtiquetaSuavidad { SUAVE, NORMAL, BRUSCO }

private const val SUAVE_DESDE = 75
private const val NORMAL_DESDE = 50

internal fun etiquetaSuavidad(suavidad: Int): EtiquetaSuavidad =
    when {
        suavidad >= SUAVE_DESDE -> EtiquetaSuavidad.SUAVE
        suavidad >= NORMAL_DESDE -> EtiquetaSuavidad.NORMAL
        else -> EtiquetaSuavidad.BRUSCO
    }

/** La frase sobre los límites de velocidad. */
enum class FraseLimite { RESPETAS, POR_ENCIMA }

private const val RESPETA_HASTA = 0.05f
private const val POR_ENCIMA_DESDE = 0.20f

/**
 * «Respetas los límites» con el 5 % o menos del tiempo por encima y «Sueles ir por encima» con más del 20 %; entre
 * medias, ninguna frase.
 */
internal fun fraseLimite(fraccionSobreLimite: Float): FraseLimite? =
    when {
        fraccionSobreLimite <= RESPETA_HASTA -> FraseLimite.RESPETAS
        fraccionSobreLimite > POR_ENCIMA_DESDE -> FraseLimite.POR_ENCIMA
        else -> null
    }

private const val MIN_DISTANCIA_M = 1_000.0
private const val METROS_CIEN_KM = 100_000.0

/** Maniobras por cada 100 km; null con menos de 1 km recorrido (la cifra no diría nada). */
internal fun porCienKm(
    eventos: Int,
    distanciaM: Double,
): Double? = if (distanciaM < MIN_DISTANCIA_M) null else eventos * METROS_CIEN_KM / distanciaM

private const val PORCIENTO = 100

/**
 * «Estilo de conducción»: la suavidad de 0 a 100 en grande con su etiqueta, las maniobras bruscas por 100 km, los
 * picos de G y el tiempo por encima del límite. Sin [estilo] (aún no se ha conducido) lo dice en una línea.
 */
@Composable
internal fun TarjetaEstilo(estilo: EstiloConduccion?) {
    TarjetaWrc(Modifier.fillMaxWidth().testTag(ETIQUETA_ESTILO), relleno = Espacio.m) {
        EtiquetaConIcono(Iconos.Velocimetro, stringResource(R.string.estilo_titulo))
        if (estilo == null) {
            Text(
                text = stringResource(R.string.estilo_vacio),
                style = Cuerpo,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag(ETIQUETA_ESTILO_VACIO),
            )
        } else {
            CuerpoEstilo(estilo)
        }
    }
}

@Composable
private fun CuerpoEstilo(estilo: EstiloConduccion) {
    val colores = LocalColoresRally.current
    val etiqueta = etiquetaSuavidad(estilo.suavidad)
    val normal = MaterialTheme.colorScheme.onSurface
    val (texto, color) =
        when (etiqueta) {
            EtiquetaSuavidad.SUAVE -> stringResource(R.string.estilo_etiqueta_suave) to colores.deltaMejor
            EtiquetaSuavidad.NORMAL -> stringResource(R.string.estilo_etiqueta_normal) to normal
            EtiquetaSuavidad.BRUSCO -> stringResource(R.string.estilo_etiqueta_brusco) to colores.deltaPeor
        }
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(Espacio.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = estilo.suavidad.toString(),
            style = CifraMedia,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.testTag(ETIQUETA_ESTILO_SUAVIDAD),
        )
        Column(verticalArrangement = Arrangement.spacedBy(Espacio.xs)) {
            Text(
                text = texto,
                style = Cuerpo.copy(fontWeight = FontWeight.Bold),
                color = color,
                modifier = Modifier.testTag(ETIQUETA_ESTILO_ETIQUETA),
            )
            Text(
                text = stringResource(R.string.estilo_suavidad_leyenda),
                style = Ayuda,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    Subtitulo(stringResource(R.string.estilo_bruscas_titulo))
    FilaEstilo(
        R.string.estilo_frenadas,
        valorPorCien(estilo.frenadasBruscas, estilo.distanciaM),
        ETIQUETA_ESTILO_FRENADAS,
    )
    FilaEstilo(
        R.string.estilo_aceleraciones,
        valorPorCien(estilo.aceleracionesBruscas, estilo.distanciaM),
        ETIQUETA_ESTILO_ACELERACIONES,
    )
    FilaEstilo(R.string.estilo_curvas, valorPorCien(estilo.curvasBruscas, estilo.distanciaM), ETIQUETA_ESTILO_CURVAS)
    Subtitulo(stringResource(R.string.estilo_picos_titulo))
    FilaEstilo(R.string.estilo_pico_frenada, valorG(estilo.maxFrenadaG), ETIQUETA_ESTILO_PICO_FRENADA)
    FilaEstilo(R.string.estilo_pico_aceleracion, valorG(estilo.maxAceleracionG), ETIQUETA_ESTILO_PICO_ACELERACION)
    FilaEstilo(R.string.estilo_pico_curva, valorG(estilo.maxLateralG), ETIQUETA_ESTILO_PICO_CURVA)
    LimiteEstilo(estilo, colores.deltaMejor, colores.deltaPeor)
}

@Composable
private fun valorPorCien(
    eventos: Int,
    distanciaM: Double,
): String =
    porCienKm(eventos, distanciaM)?.let { stringResource(R.string.estilo_valor_por_100, FormatoEs.decimal(it, 1)) }
        ?: stringResource(R.string.estilo_sin_dato)

@Composable
private fun valorG(g: Float): String = stringResource(R.string.estilo_valor_g, FormatoEs.decimal(g.toDouble(), 2))

@Composable
private fun Subtitulo(texto: String) {
    Text(text = texto, style = Ayuda, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Una fila «Frenadas ..... 1,2»: el nombre a la izquierda y la cifra, de ancho fijo, a la derecha. */
@Composable
private fun FilaEstilo(
    @StringRes nombre: Int,
    valor: String,
    etiqueta: String,
) {
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(Espacio.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(nombre),
            style = Cuerpo,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = valor,
            style = Cuerpo.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.testTag(etiqueta),
        )
    }
}

/** El tiempo por encima del límite con su exceso medio y la frase que lo resume (si la hay). */
@Composable
private fun LimiteEstilo(
    estilo: EstiloConduccion,
    colorBien: Color,
    colorMal: Color,
) {
    val porcentaje = (estilo.fraccionSobreLimite * PORCIENTO).roundToInt()
    val frase = fraseLimite(estilo.fraccionSobreLimite)
    val respetas = frase == FraseLimite.RESPETAS
    Subtitulo(stringResource(R.string.estilo_limite_titulo))
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Espacio.xs)) {
        Text(
            text = stringResource(R.string.estilo_limite_porcentaje, porcentaje),
            style = Cuerpo.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.testTag(ETIQUETA_ESTILO_LIMITE),
        )
        if (estilo.fraccionSobreLimite > 0f) {
            Text(
                text = stringResource(R.string.estilo_limite_exceso, estilo.excesoMedioKmh.roundToInt()),
                style = Ayuda.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag(ETIQUETA_ESTILO_EXCESO),
            )
        }
        if (frase != null) {
            Text(
                text =
                    stringResource(
                        if (respetas) R.string.estilo_limite_respetas else R.string.estilo_limite_por_encima,
                    ),
                style = Cuerpo.copy(fontWeight = FontWeight.SemiBold),
                color = if (respetas) colorBien else colorMal,
                modifier = Modifier.testTag(ETIQUETA_ESTILO_FRASE),
            )
        }
    }
}
