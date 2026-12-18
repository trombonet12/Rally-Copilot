@file:Suppress("TooManyFunctions") // un traductor de datos del motor a texto por cada dato de un trofeo

package app.trombito.rallycopilot.ui.perfil.vitrina

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.motor.perfil.CategoriaVitrina
import app.trombito.rallycopilot.motor.perfil.DatoFaltante
import app.trombito.rallycopilot.motor.perfil.EstadoMedalla
import app.trombito.rallycopilot.motor.perfil.MotivoBloqueo
import app.trombito.rallycopilot.motor.perfil.NivelMedalla
import app.trombito.rallycopilot.motor.perfil.UnidadMedalla
import app.trombito.rallycopilot.ui.comun.FormatoEs
import kotlin.math.ceil
import kotlin.math.roundToInt

private const val PORCIENTO = 100
private const val MIN_DIGITOS_AGRUPADOS = 5
private const val DIGITOS_POR_GRUPO = 3

/**
 * Un número con coma decimal y punto de millar desde las cinco cifras («1360», «12.345»), como escribe el español.
 * Con [decimales] cifras detrás de la coma.
 */
internal fun numeroEs(
    valor: Double,
    decimales: Int,
): String {
    val base = FormatoEs.decimal(valor, decimales)
    val partes = base.split(',', limit = 2)
    val entera = partes[0]
    val signo = if (entera.startsWith("-")) "-" else ""
    val digitos = entera.removePrefix("-")
    val agrupada =
        if (digitos.length >= MIN_DIGITOS_AGRUPADOS) {
            digitos
                .reversed()
                .chunked(DIGITOS_POR_GRUPO)
                .joinToString(".")
                .reversed()
        } else {
            digitos
        }
    val decimal = if (partes.size > 1) "," + partes[1] else ""
    return signo + agrupada + decimal
}

/** Cifras decimales con las que se enseña cada unidad. */
internal fun decimalesDe(unidad: UnidadMedalla): Int =
    when (unidad) {
        UnidadMedalla.HORAS,
        UnidadMedalla.PORCIENTO_SOBRE_LIMITE,
        UnidadMedalla.CURVAS_BRUSCAS,
        UnidadMedalla.FRENADAS_BRUSCAS,
        UnidadMedalla.ACELERACIONES_BRUSCAS,
        -> 1

        UnidadMedalla.G -> 2

        else -> 0
    }

/** El número con la unidad que le toca: «878 km», «64 horquillas», «48 % de km», «0,43 g». */
@Suppress("CyclomaticComplexMethod") // una rama por unidad: es una tabla de textos
@Composable
internal fun textoValor(
    unidad: UnidadMedalla,
    valor: Double,
): String {
    val numero = numeroEs(valor, decimalesDe(unidad))
    val cuenta = valor.roundToInt()
    return when (unidad) {
        UnidadMedalla.KM -> stringResource(R.string.vitrina_valor_km, numero)
        UnidadMedalla.HORAS -> stringResource(R.string.vitrina_valor_horas, numero)
        UnidadMedalla.VIAJES -> pluralStringResource(R.plurals.vitrina_valor_viajes, cuenta, numero)
        UnidadMedalla.TRAMOS -> pluralStringResource(R.plurals.vitrina_valor_tramos, cuenta, numero)
        UnidadMedalla.RECORDS -> pluralStringResource(R.plurals.vitrina_valor_records, cuenta, numero)
        UnidadMedalla.SEMANAS -> pluralStringResource(R.plurals.vitrina_valor_semanas, cuenta, numero)
        UnidadMedalla.CARRETERAS -> pluralStringResource(R.plurals.vitrina_valor_carreteras, cuenta, numero)
        UnidadMedalla.CURVAS -> pluralStringResource(R.plurals.vitrina_valor_curvas, cuenta, numero)
        UnidadMedalla.HORQUILLAS -> pluralStringResource(R.plurals.vitrina_valor_horquillas, cuenta, numero)
        UnidadMedalla.PORCIENTO_KM -> stringResource(R.string.vitrina_valor_porciento_km, numero)
        UnidadMedalla.PORCIENTO_SOBRE_LIMITE -> stringResource(R.string.vitrina_valor_porciento_limite, numero)
        UnidadMedalla.KMH_MEDIA -> stringResource(R.string.vitrina_valor_kmh_media, numero)
        UnidadMedalla.KMH_EXCESO -> stringResource(R.string.vitrina_valor_kmh_exceso, numero)
        UnidadMedalla.SUAVIDAD -> stringResource(R.string.vitrina_valor_suavidad, numero)
        UnidadMedalla.G -> stringResource(R.string.vitrina_valor_g, numero)
        UnidadMedalla.CURVAS_BRUSCAS -> stringResource(R.string.vitrina_valor_curvas_bruscas, numero)
        UnidadMedalla.FRENADAS_BRUSCAS -> stringResource(R.string.vitrina_valor_frenadas_bruscas, numero)
        UnidadMedalla.ACELERACIONES_BRUSCAS -> stringResource(R.string.vitrina_valor_aceleraciones_bruscas, numero)
    }
}

/**
 * Lo que falta o sobra, para «faltan …»: como [textoValor] salvo la suavidad, que sola («suavidad 5») no se entiende
 * detrás de «faltan».
 */
@Composable
internal fun textoCantidad(
    unidad: UnidadMedalla,
    valor: Double,
): String =
    if (unidad == UnidadMedalla.SUAVIDAD) {
        stringResource(R.string.vitrina_cantidad_suavidad, numeroEs(valor, decimalesDe(unidad)))
    } else {
        textoValor(unidad, valor)
    }

/** La unidad sola, para el título de la escalera: «km», «% de km», «curvas bruscas por 100 km». */
@Suppress("CyclomaticComplexMethod") // una rama por unidad: es una tabla de textos
@Composable
internal fun textoUnidad(unidad: UnidadMedalla): String =
    stringResource(
        when (unidad) {
            UnidadMedalla.KM -> R.string.vitrina_unidad_km
            UnidadMedalla.HORAS -> R.string.vitrina_unidad_horas
            UnidadMedalla.VIAJES -> R.string.vitrina_unidad_viajes
            UnidadMedalla.TRAMOS -> R.string.vitrina_unidad_tramos
            UnidadMedalla.RECORDS -> R.string.vitrina_unidad_records
            UnidadMedalla.SEMANAS -> R.string.vitrina_unidad_semanas
            UnidadMedalla.CARRETERAS -> R.string.vitrina_unidad_carreteras
            UnidadMedalla.CURVAS -> R.string.vitrina_unidad_curvas
            UnidadMedalla.HORQUILLAS -> R.string.vitrina_unidad_horquillas
            UnidadMedalla.PORCIENTO_KM -> R.string.vitrina_unidad_porciento_km
            UnidadMedalla.PORCIENTO_SOBRE_LIMITE -> R.string.vitrina_unidad_porciento_limite
            UnidadMedalla.KMH_MEDIA -> R.string.vitrina_unidad_kmh_media
            UnidadMedalla.KMH_EXCESO -> R.string.vitrina_unidad_kmh_exceso
            UnidadMedalla.SUAVIDAD -> R.string.vitrina_unidad_suavidad
            UnidadMedalla.G -> R.string.vitrina_unidad_g
            UnidadMedalla.CURVAS_BRUSCAS -> R.string.vitrina_unidad_curvas_bruscas
            UnidadMedalla.FRENADAS_BRUSCAS -> R.string.vitrina_unidad_frenadas_bruscas
            UnidadMedalla.ACELERACIONES_BRUSCAS -> R.string.vitrina_unidad_aceleraciones_bruscas
        },
    )

@Composable
internal fun nombreNivel(nivel: NivelMedalla): String =
    stringResource(
        when (nivel) {
            NivelMedalla.BRONCE -> R.string.vitrina_nivel_bronce
            NivelMedalla.PLATA -> R.string.vitrina_nivel_plata
            NivelMedalla.ORO -> R.string.vitrina_nivel_oro
        },
    )

@Composable
internal fun nombreCategoria(categoria: CategoriaVitrina): String =
    stringResource(
        when (categoria) {
            CategoriaVitrina.CARRETERA -> R.string.vitrina_cat_carretera
            CategoriaVitrina.VIAS -> R.string.vitrina_cat_vias
            CategoriaVitrina.ESTILO -> R.string.vitrina_cat_estilo
            CategoriaVitrina.CONSTANCIA -> R.string.vitrina_cat_constancia
            CategoriaVitrina.CARACTER -> R.string.vitrina_cat_caracter
        },
    )

/** Una línea corta de lo que falta para evaluar el trofeo, para la balda: «faltan 12 km», «sin mapa de vías». */
@Composable
internal fun textoBloqueo(motivo: MotivoBloqueo): String {
    val faltan = motivo.faltan?.let { numeroEs(ceil(it), 0) }
    return when (motivo.dato) {
        DatoFaltante.FUERZAS_G -> {
            if (faltan != null) {
                stringResource(R.string.vitrina_falta_km_ritmo, faltan)
            } else {
                stringResource(R.string.vitrina_falta_g_sin_cifra)
            }
        }

        DatoFaltante.VIAS_SIN_INSTALAR -> {
            stringResource(R.string.vitrina_falta_vias)
        }

        DatoFaltante.KM_SOBRE_VIAS -> {
            stringResource(R.string.vitrina_falta_km_vias, faltan.orEmpty())
        }

        DatoFaltante.KM_PARA_RITMO -> {
            stringResource(R.string.vitrina_falta_km_ritmo, faltan.orEmpty())
        }

        DatoFaltante.CURVAS_SIN_MEDIR -> {
            stringResource(R.string.vitrina_falta_curvas)
        }
    }
}

/** Lo que falta para evaluarlo, con todas las letras, para el detalle: «faltan 12 km con G». */
@Composable
internal fun textoBloqueoLargo(motivo: MotivoBloqueo): String {
    val faltan = motivo.faltan?.let { numeroEs(ceil(it), 0) }
    return if (motivo.dato == DatoFaltante.FUERZAS_G && faltan != null) {
        stringResource(R.string.vitrina_falta_g, faltan)
    } else {
        textoBloqueo(motivo)
    }
}

/** Qué hacer para que el trofeo se pueda evaluar. */
@Composable
internal fun ayudaBloqueo(motivo: MotivoBloqueo): String =
    stringResource(
        when (motivo.dato) {
            DatoFaltante.FUERZAS_G -> R.string.vitrina_ayuda_g
            DatoFaltante.VIAS_SIN_INSTALAR -> R.string.vitrina_ayuda_vias
            DatoFaltante.KM_SOBRE_VIAS -> R.string.vitrina_ayuda_km_vias
            DatoFaltante.KM_PARA_RITMO -> R.string.vitrina_ayuda_km_ritmo
            DatoFaltante.CURVAS_SIN_MEDIR -> R.string.vitrina_ayuda_curvas
        },
    )

/** El porcentaje entero de un progreso 0..1. */
internal fun porcentaje(progreso: Double): Int = (progreso * PORCIENTO).toInt().coerceIn(0, PORCIENTO)

/**
 * Lo que lee TalkBack de un trofeo: nombre, nivel y valor; o, si falta, su progreso; o, si no se puede evaluar, qué
 * falta. El nombre del nivel (bronce, plata, oro) va aquí y no en el dibujo.
 */
@Composable
internal fun descripcionTrofeo(estado: EstadoMedalla): String {
    val nombre = estado.medalla.nombre
    val valor = estado.valor
    val nivel = estado.nivel
    val motivo = estado.motivoBloqueo
    return when {
        motivo != null -> {
            stringResource(R.string.vitrina_desc_bloqueado, nombre, textoBloqueoLargo(motivo))
        }

        nivel != null && valor != null -> {
            stringResource(
                R.string.vitrina_desc_nivel,
                nombre,
                nombreNivel(nivel),
                textoValor(estado.medalla.unidad, valor),
            )
        }

        estado.conseguida -> {
            stringResource(R.string.vitrina_desc_etiqueta, nombre)
        }

        else -> {
            stringResource(R.string.vitrina_desc_progreso, nombre, porcentaje(estado.progreso))
        }
    }
}
