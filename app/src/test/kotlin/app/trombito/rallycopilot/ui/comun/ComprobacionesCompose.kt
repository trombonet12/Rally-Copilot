package app.trombito.rallycopilot.ui.comun

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import org.robolectric.RuntimeEnvironment

/** Etiquetas de los nodos pulsables de menos de [minimoDp] de alto (el objetivo táctil mínimo es 48 dp). */
internal fun BancoCompose.pulsablesPequenos(minimoDp: Int = 48): List<String> {
    val densidad =
        RuntimeEnvironment
            .getApplication()
            .resources.displayMetrics.density
    return nodos()
        .filter { esPulsable(it) && it.size.height < minimoDp * densidad - 1 }
        .map { it.etiquetaPrueba() }
}

/** La etiqueta de prueba del nodo (vacía si no tiene). */
internal fun SemanticsNode.etiquetaPrueba(): String = config.getOrNull(SemanticsProperties.TestTag).orEmpty()

/** El alto del nodo en dp con la densidad del test. */
internal fun SemanticsNode.altoDp(): Float {
    val densidad =
        RuntimeEnvironment
            .getApplication()
            .resources.displayMetrics.density
    return size.height / densidad
}

/** El ancho del nodo en dp con la densidad del test. */
internal fun SemanticsNode.anchoDp(): Float {
    val densidad =
        RuntimeEnvironment
            .getApplication()
            .resources.displayMetrics.density
    return size.width / densidad
}
