package app.trombito.rallycopilot.ui.perfil

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.fuerzas.EstiloConduccion
import app.trombito.rallycopilot.domain.perfil.AnalisisPerfil
import app.trombito.rallycopilot.motor.fuerzas.UmbralesEstilo
import app.trombito.rallycopilot.motor.perfil.ResumenVias
import app.trombito.rallycopilot.motor.perfil.TipoVia
import app.trombito.rallycopilot.ui.comun.ANCHO_ROTULO_FILA
import app.trombito.rallycopilot.ui.comun.AnilloWrc
import app.trombito.rallycopilot.ui.comun.FilaBarra
import app.trombito.rallycopilot.ui.comun.FormatoEs
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.comun.LeyendaPartes
import app.trombito.rallycopilot.ui.comun.ParteBarra
import app.trombito.rallycopilot.ui.comun.RosaG
import app.trombito.rallycopilot.ui.comun.TarjetaWrc
import app.trombito.rallycopilot.ui.theme.Ayuda
import app.trombito.rallycopilot.ui.theme.CifraPequena
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.EtiquetaIcono
import app.trombito.rallycopilot.ui.theme.LocalColoresRally
import app.trombito.rallycopilot.ui.theme.RojoAcento
import kotlin.math.abs
import kotlin.math.roundToInt

const val ETIQUETA_CONDUCE = "conduce"
const val ETIQUETA_CONDUCE_VACIO = "conduce-vacio"
const val ETIQUETA_CONDUCE_SUAVIDAD = "conduce-suavidad"
const val ETIQUETA_CONDUCE_ROSA = "conduce-rosa"
const val ETIQUETA_CONDUCE_PICO = "conduce-pico-"
const val ETIQUETA_CONDUCE_LIMITE = "conduce-limite"
const val ETIQUETA_CONDUCE_VIAS = "conduce-vias"
const val ETIQUETA_CONDUCE_CURVAS = "conduce-curvas"
const val ETIQUETA_CONDUCE_CURVAS_GRADO = "conduce-curvas-grado-"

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

/** Fuerza (g) a la que llega el borde de las barras de picos: la misma escala que la rosa. */
internal const val ESCALA_PICO_G = 0.6f

private const val PORCIENTO = 100
private val LADO_ANILLO_SUAVIDAD = 92.dp
private val LADO_ROSA = 218.dp
private const val OPACIDAD_BARRA_CURVA = 0.7f
private const val OPACIDAD_PENULTIMA_VIA = 0.7f
private const val OPACIDAD_ULTIMA_VIA = 0.5f

@StringRes
private fun nombreCortoVia(tipo: TipoVia): Int =
    when (tipo) {
        TipoVia.AUTOVIA -> R.string.conduce_tipo_autovia
        TipoVia.PRINCIPAL -> R.string.perfil_via_principal
        TipoVia.SECUNDARIA -> R.string.conduce_tipo_secundaria
        TipoVia.URBANA -> R.string.conduce_tipo_urbana
        TipoVia.OTRAS -> R.string.perfil_via_otras
    }

/**
 * «Cómo conduces», todo en una tarjeta: el anillo de suavidad y la rosa G rotulada por maniobra, los picos de frenada,
 * aceleración y curva frente a su umbral de brusca, el tiempo por encima del límite, el reparto por tipo de vía y las
 * curvas por grado con su velocidad de paso. Cada parte sale solo si tiene su dato; sin ninguno, una línea. El
 * contador son los kilómetros con G: los que cubren la suavidad y los picos (todos los viajes con fuerzas G).
 */
@Composable
internal fun BloqueComoConduces(
    estilo: EstiloConduccion?,
    vias: ResumenVias?,
    analisis: AnalisisPerfil,
    modifier: Modifier = Modifier,
) {
    val contador =
        estilo?.takeIf { it.distanciaM > 0.0 }?.let {
            stringResource(R.string.perfil_conduces_km_g, FormatoEs.kilometrosDesdeMetros(it.distanciaM))
        }
    TarjetaWrc(modifier.fillMaxWidth().testTag(ETIQUETA_CONDUCE), relleno = Espacio.m) {
        EncabezadoBloque(Iconos.Curvas, stringResource(R.string.conduce_titulo), contador = contador)
        val curvas = analisis.curvas
        if (estilo == null && vias == null && curvas == null) {
            Text(
                text = stringResource(R.string.perfil_conduces_vacio),
                style = Ayuda,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Espacio.s).testTag(ETIQUETA_CONDUCE_VACIO),
            )
        }
        if (estilo != null) {
            Spacer(Modifier.height(Espacio.m))
            SuavidadYRosa(estilo)
            PicosYLimite(estilo)
        }
        if (vias != null) {
            Spacer(Modifier.height(Espacio.s))
            ViasConducidas(vias)
        }
        if (curvas != null) {
            Spacer(Modifier.height(Espacio.m))
            CurvasPorGrado(analisis)
        }
    }
}

@Composable
private fun SuavidadYRosa(estilo: EstiloConduccion) {
    val colores = LocalColoresRally.current
    val etiqueta = etiquetaSuavidad(estilo.suavidad)
    val (texto, color) =
        when (etiqueta) {
            EtiquetaSuavidad.SUAVE -> {
                stringResource(R.string.estilo_etiqueta_suave) to colores.deltaMejor
            }

            EtiquetaSuavidad.NORMAL -> {
                stringResource(R.string.estilo_etiqueta_normal) to MaterialTheme.colorScheme.onSurface
            }

            EtiquetaSuavidad.BRUSCO -> {
                stringResource(R.string.estilo_etiqueta_brusco) to colores.deltaPeor
            }
        }
    val descripcion = stringResource(R.string.perfil_suavidad_descripcion, estilo.suavidad, texto)
    val rosa = estilo.rosa
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = if (rosa != null) Arrangement.SpaceBetween else Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier.semantics(mergeDescendants = true) { contentDescription = descripcion },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Espacio.xs),
        ) {
            AnilloWrc(
                progreso = estilo.suavidad / PORCIENTO.toFloat(),
                tamano = LADO_ANILLO_SUAVIDAD,
                grosor = 9.dp,
            ) {
                Text(
                    text = estilo.suavidad.toString(),
                    style = CifraPequena.copy(fontSize = 26.sp, lineHeight = 28.sp),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.testTag(ETIQUETA_CONDUCE_SUAVIDAD),
                )
            }
            Text(
                text = texto,
                style = EtiquetaIcono.copy(fontWeight = FontWeight.Bold),
                color = color,
            )
        }
        if (rosa != null) {
            RosaG(
                rosa = rosa,
                picos = emptyList(),
                tamano = LADO_ROSA,
                conPicos = false,
                conEtiquetas = true,
                modifier = Modifier.testTag(ETIQUETA_CONDUCE_ROSA),
            )
        }
    }
}

@Composable
private fun PicosYLimite(estilo: EstiloConduccion) {
    val frenada = abs(UmbralesEstilo.FRENADA_G)
    val picos =
        listOf(
            Triple(R.string.perfil_pico_frenada, estilo.maxFrenadaG, frenada),
            Triple(R.string.perfil_pico_acelera, estilo.maxAceleracionG, UmbralesEstilo.ACELERACION_G),
            Triple(R.string.perfil_pico_curva, estilo.maxLateralG, UmbralesEstilo.CURVA_G),
        )
    Column(Modifier.padding(top = Espacio.s)) {
        picos.forEach { (nombre, g, umbral) ->
            val etiqueta = stringResource(nombre)
            val valor = stringResource(R.string.perfil_valor_g, FormatoEs.decimal(g.toDouble(), 2))
            FilaBarra(
                descripcion =
                    stringResource(
                        R.string.perfil_pico_descripcion,
                        etiqueta,
                        valor,
                        FormatoEs.decimal(umbral.toDouble(), 2),
                    ),
                modifier = Modifier.testTag(ETIQUETA_CONDUCE_PICO + etiqueta.lowercase()),
                progreso = g / ESCALA_PICO_G,
                etiqueta = etiqueta,
                valor = valor,
                marca = umbral / ESCALA_PICO_G,
            )
        }
        val sobre = estilo.fraccionSobreLimite.coerceIn(0f, 1f)
        val porcentaje = (sobre * PORCIENTO).roundToInt()
        FilaBarra(
            descripcion = stringResource(R.string.perfil_limite_descripcion, porcentaje),
            modifier = Modifier.testTag(ETIQUETA_CONDUCE_LIMITE),
            etiqueta = stringResource(R.string.perfil_conduces_limite),
            valor = stringResource(R.string.perfil_porcentaje_espaciado, porcentaje),
            partes =
                listOf(
                    ParteBarra(1f - sobre, MaterialTheme.colorScheme.primary),
                    ParteBarra(sobre, RojoAcento),
                ),
        )
    }
}

@Composable
private fun ViasConducidas(vias: ResumenVias) {
    val reparto = repartoPorTipo(vias)
    if (reparto.isEmpty()) return
    val paleta =
        listOf(
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.primary.copy(alpha = OPACIDAD_BARRA_CURVA),
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = OPACIDAD_PENULTIMA_VIA),
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = OPACIDAD_ULTIMA_VIA),
            MaterialTheme.colorScheme.outline,
        )
    val nombres = reparto.map { stringResource(nombreCortoVia(it.first)) }
    val partes =
        reparto.mapIndexed { i, (_, porcentaje) ->
            ParteBarra(
                fraccion = porcentaje / PORCIENTO.toFloat(),
                color = paleta[i % paleta.size],
                etiqueta = stringResource(R.string.perfil_via_leyenda, nombres[i], porcentaje),
            )
        }
    val resumen = partes.joinToString(", ") { it.etiqueta }
    Column(Modifier.testTag(ETIQUETA_CONDUCE_VIAS), verticalArrangement = Arrangement.spacedBy(Espacio.xs)) {
        FilaBarra(
            descripcion = stringResource(R.string.perfil_vias_descripcion, resumen),
            etiqueta = stringResource(R.string.perfil_conduces_vias),
            valor = "",
            partes = partes,
        )
        LeyendaPartes(partes, Modifier.padding(start = ANCHO_ROTULO_FILA))
    }
}
