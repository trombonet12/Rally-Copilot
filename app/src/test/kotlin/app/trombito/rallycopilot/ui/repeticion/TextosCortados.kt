package app.trombito.rallycopilot.ui.repeticion

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import app.trombito.rallycopilot.ui.comun.BancoCompose

/**
 * Los textos de pantalla (también los de los diálogos abiertos) que salen cortados: pierden líneas, se salen por la
 * derecha, acaban en puntos suspensivos o parten una palabra en dos líneas. Vacía si todo cabe.
 */
internal fun BancoCompose.textosCortados(): List<String> = nodos().flatMap { fallosDelNodo(it) }

/** Lo mismo, pero solo para [raiz] y lo que lleva dentro (un elemento concreto de una pantalla ajena). */
internal fun textosCortados(raiz: SemanticsNode): List<String> =
    fallosDelNodo(raiz) + raiz.children.flatMap { textosCortados(it) }

private fun fallosDelNodo(nodo: SemanticsNode): List<String> {
    val disposiciones = mutableListOf<TextLayoutResult>()
    nodo.config
        .getOrNull(SemanticsActions.GetTextLayoutResult)
        ?.action
        ?.invoke(disposiciones)
    return disposiciones.flatMap { fallosDe(it) }
}

private fun fallosDe(d: TextLayoutResult): List<String> {
    val texto = d.layoutInput.text.text
    val fallos = mutableListOf<String>()
    if (d.multiParagraph.didExceedMaxLines) fallos += "«$texto» pierde líneas"
    for (i in 0 until d.lineCount) {
        // Con textAlign Centro o Fin la línea se coloca en un ancho mayor que el texto: cuenta lo que ocupa el texto.
        if (d.getLineRight(i) - d.getLineLeft(i) > d.size.width + 1f) fallos += "«$texto» línea $i sale por la derecha"
        if (d.isLineEllipsized(i)) fallos += "«$texto» elipsis en la línea $i"
        if (i < d.lineCount - 1 && partidaEnLinea(d, texto, i)) fallos += "«$texto» palabra partida en la línea $i"
    }
    return fallos
}

private fun partidaEnLinea(
    d: TextLayoutResult,
    texto: String,
    linea: Int,
): Boolean {
    val fin = d.getLineEnd(linea)
    return fin in 1 until texto.length && texto[fin - 1] != ' ' && texto[fin] != ' '
}
