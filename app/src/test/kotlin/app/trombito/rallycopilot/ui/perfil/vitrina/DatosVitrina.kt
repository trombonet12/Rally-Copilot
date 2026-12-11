package app.trombito.rallycopilot.ui.perfil.vitrina

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import app.trombito.rallycopilot.motor.perfil.EstadoMedalla
import app.trombito.rallycopilot.motor.perfil.EstiloResumen
import app.trombito.rallycopilot.motor.perfil.Medallas
import app.trombito.rallycopilot.motor.perfil.ResumenConduccion
import app.trombito.rallycopilot.ui.comun.BancoCompose

/** Un piloto con mucho recorrido y fuerzas G, pero sin vías instaladas: hay de todo (oro, plata, bronce, candados). */
internal fun resumenPrueba(): ResumenConduccion =
    ResumenConduccion(
        kmTotales = 1_360.0,
        viajes = 40,
        horas = 20.0,
        tramos = 5,
        records = 2,
        curvas = 1_200,
        horquillas = 64,
        mejorRachaSemanas = 3,
        viajeMasLargoKm = 80.0,
        estilo =
            EstiloResumen(
                km = 120.0,
                suavidad = 70,
                maxLateralG = 0.43f,
                maxFrenadaG = 0.3f,
                maxAceleracionG = 0.3f,
                frenadasPor100Km = 2.0,
                aceleracionesPor100Km = 2.0,
                curvasPor100Km = 2.0,
                fraccionSobreLimite = 0.1f,
                excesoMedioKmh = 8f,
            ),
        ritmoSemanal = mapOf("kilometros" to 50.0),
    )

internal fun estadosPrueba(): List<EstadoMedalla> = Medallas.evaluar(resumenPrueba())

/** Un piloto recién llegado: nada conseguido y casi todo sin datos. */
internal fun estadosVacios(): List<EstadoMedalla> = Medallas.evaluar(ResumenConduccion(0.0, 0, 0.0))

internal fun List<EstadoMedalla>.con(id: String): EstadoMedalla = first { it.medalla.id == id }

/** Los textos cortados de la pantalla (ver [cortado]). */
internal fun BancoCompose.textosCortados(): List<String> =
    nodos()
        .filter { it.config.contains(SemanticsActions.GetTextLayoutResult) }
        .filter { nodo ->
            val resultados = mutableListOf<TextLayoutResult>()
            nodo.config
                .getOrNull(SemanticsActions.GetTextLayoutResult)
                ?.action
                ?.invoke(resultados)
            resultados.any { cortado(it) }
        }.map { textos(it).toString() }

/**
 * Un texto está cortado si pierde líneas, lleva elipsis, es de una sola línea más estrecho que lo que pide, o parte una
 * palabra entre dos líneas (un texto que baja de línea entre palabras no está cortado).
 */
private fun cortado(t: TextLayoutResult): Boolean {
    val texto = t.layoutInput.text.text
    val partePalabra =
        (0 until t.lineCount - 1).any { linea ->
            val fin = t.getLineEnd(linea)
            fin in 1 until texto.length && !texto[fin - 1].isWhitespace() && !texto[fin].isWhitespace()
        }
    return t.multiParagraph.didExceedMaxLines ||
        (0 until t.lineCount).any { t.isLineEllipsized(it) } ||
        (t.lineCount == 1 && t.size.width + 1f < t.multiParagraph.maxIntrinsicWidth) ||
        partePalabra
}

/** Los trofeos de la vitrina que se salen por la derecha de su caja, para no dejar ninguno fuera de la pantalla. */
internal fun BancoCompose.fueraDePantalla(
    prefijo: String,
    pantalla: Rect,
): List<String> =
    nodos()
        .filter { n ->
            n.config.getOrNull(SemanticsProperties.TestTag)?.startsWith(prefijo) == true
        }.filter { it.boundsInRoot.right > pantalla.right + 1f }
        .map { it.config.getOrNull(SemanticsProperties.TestTag).orEmpty() }
