package app.trombito.rallycopilot.ui.mapa

import android.content.res.Resources
import androidx.compose.runtime.Immutable
import app.trombito.rallycopilot.R
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Por debajo de esto la distancia se da al metro; de ahí hasta el kilómetro, de 10 en 10. */
private const val LIMITE_METRO_EXACTO_M = 100.0
private const val PASO_REDONDEO_M = 10.0
private const val METROS_KM = 1_000.0

/** Diferencias menores que esto (en segundos) se dan por empate: no se pinta un «+0,0 s» o «−0,0 s». */
private const val SEGUNDO_EMPATE = 0.05

/** La app es solo en español: los decimales llevan coma aunque el móvil esté en otro idioma. */
private val LOCALE_ES: Locale = Locale.forLanguageTag("es-ES")

/**
 * Lo que se sabe de un marcador móvil ya formateado: [titulo] (quién es, para la tarjeta), la velocidad, la
 * [distanciaM] con signo (positivo = delante del jugador), la diferencia [deltaS] en segundos (positivo = va por
 * delante) y la [inicial] que lleva dentro la flecha. El [texto] (nombre solo si es del grupo o un amigo, velocidad y
 * distancia) ya no se pinta sobre la flecha: el mapa no lleva rótulos fijos y todo sale en la tarjeta al tocarla; se
 * conserva como resumen de una línea del marcador.
 */
@Immutable
data class RotuloMarcador(
    val titulo: String,
    val kmh: Int?,
    val distanciaM: Double?,
    val deltaS: Double?,
    val texto: String,
    val inicial: String = "",
)

/**
 * Lo que hace falta para armar un [RotuloMarcador]: [titulo] para la tarjeta, el [nombreVisible] que va sobre la flecha
 * (solo el grupo y los amigos; puede traer ya varias líneas), la velocidad [kmh] sin redondear (una negativa o no
 * finita se toma por desconocida), la [distanciaM] y la [deltaS] con signo y la [inicial] de la flecha.
 */
@Immutable
data class DatosMarcador(
    val titulo: String,
    val nombreVisible: String?,
    val kmh: Double?,
    val distanciaM: Double?,
    val deltaS: Double?,
    val inicial: String = "",
)

/** Una fila de la tarjeta: «Distancia» y «120 m por delante». */
@Immutable
data class FilaFicha(
    val etiqueta: String,
    val valor: String,
)

/**
 * La tarjeta que sale al tocar un marcador: quién es ([titulo], con su [inicial] y [color]) y sus [filas]. La [clave]
 * identifica al marcador entre actualizaciones: con ella la tarjeta abierta se rehace con los datos vigentes.
 */
@Immutable
data class FichaMarcador(
    val titulo: String,
    val inicial: String,
    val color: Int,
    val filas: List<FilaFicha>,
    val clave: String = "",
)

/** [absoluta] metros redondeados: al metro por debajo de 100 m y a 10 m desde ahí. */
private fun redondear(absoluta: Double): Double =
    if (absoluta < LIMITE_METRO_EXACTO_M) {
        absoluta.roundToInt().toDouble()
    } else {
        (absoluta / PASO_REDONDEO_M).roundToInt() * PASO_REDONDEO_M
    }

/**
 * Una distancia sin signo, igual en el rótulo y en la tarjeta: «120 m», «8 m», «0 m» y, desde el kilómetro, «1,2 km»
 * (con coma y un decimal). Redondea al metro por debajo de 100 m y a 10 m hasta el kilómetro.
 */
internal fun textoMetros(
    recursos: Resources,
    metros: Double,
): String {
    val redondeada = redondear(abs(metros))
    return when {
        redondeada == 0.0 -> {
            recursos.getString(R.string.fantasma_distancia_cero)
        }

        redondeada >= METROS_KM -> {
            recursos.getString(R.string.fantasma_distancia_km, String.format(LOCALE_ES, "%.1f", redondeada / METROS_KM))
        }

        else -> {
            recursos.getString(R.string.fantasma_distancia_m, redondeada.roundToInt())
        }
    }
}

/** La distancia con signo: «+120 m» si va delante, «−80 m» si va detrás, «+1,2 km» desde el kilómetro; «0 m» a cero. */
internal fun textoDistancia(
    recursos: Resources,
    metros: Double,
): String {
    val texto = textoMetros(recursos, metros)
    val id =
        when {
            redondear(abs(metros)) == 0.0 -> null
            metros >= 0 -> R.string.fantasma_distancia_signo_delante
            else -> R.string.fantasma_distancia_signo_detras
        }
    return id?.let { recursos.getString(it, texto) } ?: texto
}

/** «62 km/h · +120 m» con lo que se sepa; null si no se sabe ni la velocidad ni la distancia. */
internal fun textoDatos(
    recursos: Resources,
    kmh: Int?,
    distanciaM: Double?,
): String? {
    val velocidad = kmh?.let { recursos.getString(R.string.fantasma_velocidad, it) }
    val distancia = distanciaM?.let { textoDistancia(recursos, it) }
    return if (velocidad != null && distancia != null) {
        recursos.getString(R.string.fantasma_rotulo_datos, velocidad, distancia)
    } else {
        velocidad ?: distancia
    }
}

/**
 * Cada línea del [nombre] con un tope de [MAX_NOMBRE_ROTULO] caracteres (con «…» si se pasa): un nombre de otro móvil
 * puede ser largo y, si envolviese a una tercera línea, el rótulo pisaría el globo de charla que va justo encima.
 * La tarjeta lleva el nombre completo.
 */
internal fun nombreAcotado(nombre: String): String =
    nombre.lines().joinToString("\n") { linea ->
        if (linea.codePointCount(0, linea.length) <= MAX_NOMBRE_ROTULO) {
            linea
        } else {
            linea.substring(0, linea.offsetByCodePoints(0, MAX_NOMBRE_ROTULO - 1)).trimEnd() + "…"
        }
    }

/** Caracteres de cada línea del nombre en el rótulo: lo que admite un seudónimo (20), que cabe sin envolver. */
internal const val MAX_NOMBRE_ROTULO = 20

/**
 * Datos de un marcador: su nombre visible (solo el grupo y los amigos) y la velocidad redondeada y la distancia como
 * resumen de texto, y los números de su tarjeta. El título es el nombre para la tarjeta (el récord y la media también
 * lo tienen). No se pinta sobre el mapa: solo se ve la tarjeta, al tocar.
 */
internal fun rotuloMarcador(
    recursos: Resources,
    datos: DatosMarcador,
): RotuloMarcador {
    val velocidad = datos.kmh?.takeIf { it.isFinite() && it >= 0.0 }?.roundToInt()
    val lineaDatos = textoDatos(recursos, velocidad, datos.distanciaM)
    val nombre = datos.nombreVisible?.takeIf { it.isNotBlank() }?.let(::nombreAcotado)
    val texto =
        when {
            nombre == null -> lineaDatos.orEmpty()
            lineaDatos == null -> nombre
            else -> recursos.getString(R.string.fantasma_rotulo_nombre_datos, nombre, lineaDatos)
        }
    return RotuloMarcador(datos.titulo, velocidad, datos.distanciaM, datos.deltaS, texto, datos.inicial)
}

/** Primera letra visible de [nombre] en mayúscula (por «code point», para no partir un emoji); vacío si no hay. */
internal fun inicialDe(nombre: String): String {
    val texto = nombre.trim()
    return if (texto.isEmpty()) "" else String(Character.toChars(texto.codePointAt(0))).uppercase(Locale.ROOT)
}

/**
 * La tarjeta de un marcador con su distancia en metros, la diferencia en segundos y la velocidad (las que se sepan),
 * sacadas de su [rotulo]; [color] es el de su flecha y [clave] la que lo identifica. La distancia y la diferencia
 * llevan signo: positivo = por delante del jugador.
 */
internal fun fichaMarcador(
    recursos: Resources,
    rotulo: RotuloMarcador,
    color: Int,
    clave: String,
): FichaMarcador {
    val filas = mutableListOf<FilaFicha>()
    rotulo.distanciaM?.let { distancia ->
        val metros = textoMetros(recursos, distancia)
        val valor =
            when {
                redondear(abs(distancia)) == 0.0 -> recursos.getString(R.string.fantasma_ficha_junto)
                distancia > 0 -> recursos.getString(R.string.fantasma_ficha_delante, metros)
                else -> recursos.getString(R.string.fantasma_ficha_detras, metros)
            }
        filas += FilaFicha(recursos.getString(R.string.fantasma_ficha_distancia), valor)
    }
    rotulo.deltaS?.let { delta ->
        val numero = String.format(LOCALE_ES, "%.1f", abs(delta))
        val valor =
            when {
                abs(delta) < SEGUNDO_EMPATE -> recursos.getString(R.string.fantasma_ficha_segundos_cero, numero)
                delta > 0 -> recursos.getString(R.string.fantasma_ficha_segundos_mas, numero)
                else -> recursos.getString(R.string.fantasma_ficha_segundos_menos, numero)
            }
        filas += FilaFicha(recursos.getString(R.string.fantasma_ficha_diferencia), valor)
    }
    rotulo.kmh?.let { kmh ->
        val valor = recursos.getString(R.string.fantasma_velocidad, kmh)
        filas += FilaFicha(recursos.getString(R.string.fantasma_ficha_velocidad), valor)
    }
    return FichaMarcador(rotulo.titulo, rotulo.inicial, color, filas, clave)
}
