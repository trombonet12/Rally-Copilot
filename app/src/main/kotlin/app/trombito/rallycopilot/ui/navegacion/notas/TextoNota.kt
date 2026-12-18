package app.trombito.rallycopilot.ui.navegacion.notas

import android.content.res.Resources
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Dp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.motor.notas.Direccion
import app.trombito.rallycopilot.motor.notas.ElementoHoja
import app.trombito.rallycopilot.motor.notas.FrasesNota
import app.trombito.rallycopilot.motor.notas.GrupoAvisos
import app.trombito.rallycopilot.motor.notas.Modificador
import app.trombito.rallycopilot.motor.notas.Nota
import app.trombito.rallycopilot.motor.notas.NotaVisible
import kotlin.math.roundToInt

private const val PASO_DISTANCIA_M = 10
private const val PASO_DISTANCIA_LEJOS_M = 50
private const val UMBRAL_DISTANCIA_LEJOS_M = 200

/**
 * Distancia que se escribe en la tarjeta grande: de 10 en 10 metros por debajo de 200 y de 50 en 50 a partir de ahí.
 * Nunca negativa.
 */
internal fun distanciaRedondeadaM(distanciaM: Double): Int {
    val metros = distanciaM.coerceAtLeast(0.0)
    val paso = if (metros < UMBRAL_DISTANCIA_LEJOS_M) PASO_DISTANCIA_M else PASO_DISTANCIA_LEJOS_M
    return (metros / paso).roundToInt() * paso
}

/**
 * Texto visible en mayúsculas, completo y sin abreviar, como lo canta el copiloto: solo la curva con el grado en cifra
 * («IZQUIERDA 3 CIERRA», «HORQUILLA DERECHA MUY LARGA»). La distancia a la siguiente nota ya solo se canta por voz; en
 * pantalla queda únicamente lo que falta para la curva (la cifra de la tarjeta). El cuidado, los avisos unidos y el
 * puente de la curva van como iconos, no en el texto. Un aviso suelto lleva su palabra («PUENTE», «CEDA EL PASO») y un
 * [grupo] de avisos su forma corta («3 RESALTOS»).
 */
internal fun textoNota(
    elemento: ElementoHoja,
    simplificada: Boolean,
    grupo: GrupoAvisos? = null,
): AnnotatedString = AnnotatedString((grupo?.fraseCorta ?: fraseVisible(elemento, simplificada)).uppercase())

/** La nota lleva el texto libre de Joan: no se puede acotar, así que es la única que puede acabar en «…». */
internal fun esTextoLibre(elemento: ElementoHoja): Boolean =
    elemento is ElementoHoja.DeNota && elemento.nota.textoPropio != null

/** La curva sin «cuidado», avisos, puente ni distancia; un aviso suelto, su palabra. */
private fun fraseVisible(
    elemento: ElementoHoja,
    simplificada: Boolean,
): String =
    when (elemento) {
        is ElementoHoja.DeAviso -> {
            elemento.frase
        }

        is ElementoHoja.DeNota -> {
            val nota = elemento.nota.copy(cuidado = false, distanciaSiguienteM = null)
            cifraEnVezDePalabra(FrasesNota.frase(nota, simplificada), nota, simplificada)
        }
    }

/**
 * En pantalla el grado va en cifra («derecha 4 larga»): cambia solo la palabra del grado de la frase del motor. La
 * escuadra no lleva número: sale «DERECHA ESCUADRA».
 */
private fun cifraEnVezDePalabra(
    frase: String,
    nota: Nota,
    simplificada: Boolean,
): String {
    val grado = nota.grado
    val conCifra = !simplificada && Modificador.ESCUADRA !in nota.modificadores
    // El texto libre de Joan se muestra tal cual, sin cambiarle las palabras por cifras.
    if (grado == null || nota.textoPropio != null || !conCifra) return frase
    val direccion = if (nota.direccion == Direccion.IZQUIERDA) "izquierda" else "derecha"
    return frase.replace("$direccion ${FrasesNota.enPalabras(grado)}", "$direccion $grado")
}

/** Lo que lee TalkBack: la misma frase que canta la voz y a cuántos metros queda (redondeado a 10). */
internal fun descripcionNota(
    recursos: Resources,
    visible: NotaVisible,
    simplificada: Boolean,
    grupo: GrupoAvisos? = null,
): String {
    val hablada =
        when (val elemento = visible.elemento) {
            is ElementoHoja.DeAviso -> grupo?.frase ?: elemento.frase
            is ElementoHoja.DeNota -> elemento.frase(simplificada)
        }
    val metros = (visible.distanciaM.coerceAtLeast(0.0) / PASO_DISTANCIA_M).roundToInt() * PASO_DISTANCIA_M
    return recursos.getString(R.string.notas_descripcion, hablada, metros)
}

/** La distancia («120 m») de la nota actual, en una línea, con la letra de [tamano] dp reales. */
@Composable
internal fun DistanciaNotaActual(
    distanciaM: Double,
    color: Color,
    tamano: Dp,
) {
    Text(
        text = stringResource(R.string.notas_distancia_nota, distanciaRedondeadaM(distanciaM)),
        color = color,
        style = estiloNota(tamano, LocalDensity.current),
        maxLines = 1,
        softWrap = false,
        modifier = Modifier.testTag(ETIQUETA_NOTA_DISTANCIA_PREFIJO + 0),
    )
}
