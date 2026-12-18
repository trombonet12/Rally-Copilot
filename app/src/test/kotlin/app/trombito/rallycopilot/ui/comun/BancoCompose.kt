package app.trombito.rallycopilot.ui.comun

import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import app.trombito.rallycopilot.ui.mapa.ETIQUETA_DESPLEGABLE_ASA
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration

/**
 * Banco mínimo para probar composables en la JVM con Robolectric sin `ui-test`: monta el contenido en una actividad,
 * deja pasar los fotogramas y lee el árbol de semántica sin fusionar.
 */
@OptIn(InternalComposeUiApi::class)
class BancoCompose {
    private var controlador = nuevaActividad()
    private var puesto = false

    /**
     * Monta [contenido]. Cada llamada empieza de cero: a partir de la segunda se cierra la actividad anterior y se abre
     * otra, porque una composición nueva sobre la misma actividad recupera el estado `rememberSaveable` de la anterior
     * (un panel que ya estaba abierto, la pestaña elegida, la pila de navegación...) y no es lo que quiere el test.
     */
    fun poner(contenido: @Composable () -> Unit) {
        if (puesto) {
            controlador.pause().stop().destroy()
            vivos.remove(controlador)
            controlador = nuevaActividad()
        }
        puesto = true
        controlador.get().setContent(content = contenido)
        reposo()
    }

    /** Si algún `BackHandler` está activo (si no, el «atrás» sigue a la navegación o cierra la actividad). */
    fun hayAtrasCapturado(): Boolean = controlador.get().onBackPressedDispatcher.hasEnabledCallbacks()

    /** Deja correr composición, medida y dibujo pendientes. */
    fun reposo() {
        dejarCorrer()
        // Con un dibujo propio en el árbol (el fondo WRC) Robolectric no vuelve a medir tras un cambio de estado: se
        // fuerza la medida y la colocación, como haría el siguiente fotograma de un móvil.
        (buscarRaiz(controlador.get().window.decorView))?.measureAndLayoutForTest()
        dejarCorrer()
    }

    /** Toca (baja y sube el dedo) en un punto de la ventana, como un toque real sobre el mapa. */
    fun tocarEn(
        x: Float,
        y: Float,
    ) {
        val vista = checkNotNull(buscarRaiz(controlador.get().window.decorView) as? View) { "No hay contenido Compose" }
        listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP).forEach { accion ->
            val ahora = SystemClock.uptimeMillis()
            val evento = MotionEvent.obtain(ahora, ahora, accion, x, y, 0)
            vista.dispatchTouchEvent(evento)
            evento.recycle()
        }
        reposo()
    }

    /**
     * Arrastra el dedo en vertical desde el centro de [nodo] (negativo = hacia arriba, como `swipeUp`) en [pasos]
     * movimientos y lo suelta: el gesto con el que se sube y se baja la hoja de conducción.
     */
    fun deslizarVertical(
        nodo: SemanticsNode,
        dyPx: Float,
        pasos: Int = PASOS_DESLIZAR,
    ) {
        mantenerArrastre(nodo, dyPx, pasos)
        soltarArrastre()
    }

    /** Baja el dedo en el centro de [nodo] y lo arrastra [dyPx] en vertical SIN soltarlo (ver [soltarArrastre]). */
    fun mantenerArrastre(
        nodo: SemanticsNode,
        dyPx: Float,
        pasos: Int = PASOS_DESLIZAR,
    ) {
        val centro = nodo.boundsInRoot.center
        arrastre = Arrastre(SystemClock.uptimeMillis(), centro.x, centro.y + dyPx, pasos)
        enviarArrastre(MotionEvent.ACTION_DOWN, 0L, centro.y)
        for (paso in 1..pasos) {
            enviarArrastre(MotionEvent.ACTION_MOVE, paso * PASO_DESLIZAR_MS, centro.y + dyPx * paso / pasos)
        }
        reposo()
    }

    /** Suelta el dedo donde lo dejó [mantenerArrastre] y espera a que la hoja se asiente en un anclaje. */
    fun soltarArrastre() {
        val gesto = checkNotNull(arrastre) { "No hay un arrastre en curso" }
        enviarArrastre(MotionEvent.ACTION_UP, (gesto.pasos + 1) * PASO_DESLIZAR_MS, gesto.finalY)
        arrastre = null
        reposo()
        esperar(ASENTAR_HOJA_MS) // la hoja de conducción se asienta en un anclaje con una animación
    }

    private class Arrastre(
        val inicio: Long,
        val x: Float,
        val finalY: Float,
        val pasos: Int,
    )

    private var arrastre: Arrastre? = null

    private fun enviarArrastre(
        accion: Int,
        ms: Long,
        y: Float,
    ) {
        val gesto = checkNotNull(arrastre)
        val vista = checkNotNull(buscarRaiz(controlador.get().window.decorView) as? View) { "No hay contenido Compose" }
        val evento = MotionEvent.obtain(gesto.inicio, gesto.inicio + ms, accion, gesto.x, y, 0)
        vista.dispatchTouchEvent(evento)
        evento.recycle()
    }

    /**
     * Pulsación larga sobre [nodo]: baja el dedo en su centro, espera [ms] milisegundos y lo sube. La espera es de
     * reloj real: los retardos de los gestos de Compose (`delay` en el despachador de la interfaz) no usan el reloj
     * virtual de Robolectric.
     */
    fun mantener(
        nodo: SemanticsNode,
        ms: Long = PULSACION_LARGA_MS,
    ) {
        val vista = checkNotNull(buscarRaiz(controlador.get().window.decorView) as? View) { "No hay contenido Compose" }
        val centro = nodo.boundsInRoot.center
        listOf(MotionEvent.ACTION_DOWN to ms, MotionEvent.ACTION_UP to 0L).forEach { (accion, espera) ->
            val ahora = SystemClock.uptimeMillis()
            val evento = MotionEvent.obtain(ahora, ahora, accion, centro.x, centro.y, 0)
            vista.dispatchTouchEvent(evento)
            evento.recycle()
            reposo() // que el gesto arranque su temporizador antes de esperar
            esperarEnReal(espera)
        }
    }

    /** Espera [ms] de reloj real (para lo que Compose retrasa fuera del reloj virtual) y recompone. */
    fun esperarEnReal(ms: Long) {
        var restante = ms
        while (restante > 0) {
            val paso = minOf(restante, PASO_REAL_MS)
            Thread.sleep(paso)
            avanzar(paso)
            reposo()
            restante -= paso
        }
        reposo()
    }

    /** Deja pasar [ms] milisegundos del reloj virtual (cuentas atrás, retardos) y recompone. */
    fun esperar(ms: Long) {
        avanzar(ms)
        reposo()
    }

    fun raiz(): SemanticsNode {
        val vista = buscarRaiz(controlador.get().window.decorView)
        return checkNotNull(vista) { "No hay contenido Compose" }.semanticsOwner.unmergedRootSemanticsNode
    }

    /** Todos los nodos: los de la actividad y los de los diálogos abiertos (ventanas aparte). */
    fun nodos(): List<SemanticsNode> = aplanar(raiz()) + raicesDeDialogos().flatMap { aplanar(it) }

    /** Todos los textos visibles, también los de los diálogos abiertos. */
    fun todosLosTextos(): List<String> =
        nodos().flatMap { n ->
            n.config
                .getOrNull(SemanticsProperties.Text)
                ?.map { it.text }
                .orEmpty()
        }

    private fun raicesDeDialogos(): List<SemanticsNode> =
        ShadowDialog.getShownDialogs().filter { it.isShowing }.mapNotNull { dialogo ->
            dialogo.window
                ?.decorView
                ?.let(::buscarRaiz)
                ?.semanticsOwner
                ?.unmergedRootSemanticsNode
        }

    fun conEtiqueta(etiqueta: String): SemanticsNode =
        checkNotNull(nodos().firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == etiqueta }) {
            "No hay nodo con etiqueta $etiqueta"
        }

    fun hay(etiqueta: String): Boolean = etiquetas(etiqueta).contains(etiqueta)

    fun esPulsable(nodo: SemanticsNode): Boolean = nodo.config.contains(SemanticsActions.OnClick)

    /**
     * Nodos pulsables que TalkBack no sabría nombrar: ni ellos, ni nada de lo que cuelga de ellos, ni un ancestro que
     * fusione su semántica (como hace TalkBack) tiene texto o `contentDescription`. Un botón de solo icono sin
     * descripción aparece aquí (UX-25).
     */
    fun pulsablesSinNombre(): List<SemanticsNode> =
        nodos().filter { esPulsable(it) && !tieneNombre(it) && !fusionadoConNombre(it) }

    private fun tieneNombre(nodo: SemanticsNode): Boolean =
        aplanar(nodo).any { n ->
            n.config
                .getOrNull(SemanticsProperties.ContentDescription)
                .orEmpty()
                .any { it.isNotBlank() } ||
                n.config
                    .getOrNull(SemanticsProperties.Text)
                    .orEmpty()
                    .any { it.text.isNotBlank() }
        }

    private fun fusionadoConNombre(nodo: SemanticsNode): Boolean =
        generateSequence(nodo.parent) { it.parent }.any { it.config.isMergingSemanticsOfDescendants && tieneNombre(it) }

    fun estaHabilitado(nodo: SemanticsNode): Boolean = !nodo.config.contains(SemanticsProperties.Disabled)

    fun descripcion(nodo: SemanticsNode): String? =
        nodo.config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull()

    /** Lo que lee TalkBack como estado (activado/desactivado, seleccionado) del nodo con la [etiqueta]. */
    fun descripcionEstado(etiqueta: String): String? =
        conEtiqueta(etiqueta).config.getOrNull(SemanticsProperties.StateDescription)

    fun etiquetas(prefijo: String): List<String> =
        nodos()
            .mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag) }
            .filter { it.startsWith(prefijo) }

    /** Textos de un nodo y de todo lo que cuelga de él. */
    fun textos(nodo: SemanticsNode): List<String> =
        aplanar(nodo).flatMap { n ->
            n.config
                .getOrNull(SemanticsProperties.Text)
                ?.map { it.text }
                .orEmpty()
        }

    fun hayDesplazable(): Boolean =
        nodos().any {
            it.config.contains(SemanticsProperties.VerticalScrollAxisRange) ||
                it.config.contains(SemanticsProperties.HorizontalScrollAxisRange) ||
                it.config.contains(SemanticsActions.ScrollBy)
        }

    /**
     * Lleva al final todo lo desplazable de la pantalla: lo que queda fuera de la vista no está colocado ni se
     * puede tocar.
     */
    fun desplazarAlFinal() {
        nodos().forEach { nodo ->
            nodo.config
                .getOrNull(SemanticsActions.ScrollBy)
                ?.action
                ?.invoke(0f, DESPLAZAMIENTO_AL_FINAL_PX)
        }
        esperar(DURACION_DESPLAZAMIENTO_MS) // el desplazamiento es animado: hasta que acaba no se sabe dónde queda todo
    }

    fun pulsar(nodo: SemanticsNode) {
        val accion = checkNotNull(nodo.config.getOrNull(SemanticsActions.OnClick)) { "El nodo no es pulsable" }
        accion.action?.invoke()
        reposo()
        // Tocar el asa de la hoja de conducción la sube o la baja con una animación: se espera a que acabe.
        if (nodo.config.getOrNull(SemanticsProperties.TestTag) == ETIQUETA_DESPLEGABLE_ASA) esperar(ASENTAR_HOJA_MS)
    }

    /** Primer nodo pulsable con ese texto dentro del nodo dado (o en todo el árbol). */
    fun pulsableConTexto(
        texto: String,
        dentroDe: SemanticsNode = raiz(),
    ): SemanticsNode =
        checkNotNull(
            aplanar(dentroDe).firstOrNull { n ->
                n.config.contains(SemanticsActions.OnClick) && textos(n).any { it == texto }
            },
        ) { "No hay botón con el texto $texto" }

    /** Los nodos que cuelgan de [nodo] (sin él). */
    fun descendientes(nodo: SemanticsNode): List<SemanticsNode> = aplanar(nodo).drop(1)

    private fun aplanar(nodo: SemanticsNode): List<SemanticsNode> = listOf(nodo) + nodo.children.flatMap(::aplanar)

    private fun buscarRaiz(vista: View): RootForTest? =
        when {
            vista is RootForTest -> vista
            vista is ViewGroup -> (0 until vista.childCount).firstNotNullOfOrNull { buscarRaiz(vista.getChildAt(it)) }
            else -> null
        }

    companion object {
        private const val PASOS_DESLIZAR = 8
        private const val ASENTAR_HOJA_MS = 600L
        private const val PASO_DESLIZAR_MS = 16L
        private const val PULSACION_LARGA_MS = 800L
        private const val DESPLAZAMIENTO_AL_FINAL_PX = 100_000f
        private const val DURACION_DESPLAZAMIENTO_MS = 1_000L
        private const val PASO_REAL_MS = 50L
        private const val FOTOGRAMAS = 4
        private const val MS_FOTOGRAMA = 20L
        private const val MAX_TAREAS = 10_000
        private val vivos = mutableListOf<ActivityController<ComponentActivity>>()

        private fun nuevaActividad() =
            Robolectric.buildActivity(ComponentActivity::class.java).setup().also {
                vivos +=
                    it
            }

        private fun dejarCorrer() {
            repeat(FOTOGRAMAS) { avanzar(MS_FOTOGRAMA) }
        }

        /**
         * Como `idleFor`, pero tarea a tarea. Con una hoja inferior abierta, `idleFor` de Robolectric no vuelve
         * (minutos de CPU con el reloj virtual disparado); ejecutar las tareas vencidas una a una sí, y avisa si no
         * se calma.
         */
        private fun avanzar(ms: Long) {
            val bucle = shadowOf(Looper.getMainLooper())
            val fin = SystemClock.uptimeMillis() + ms
            var tareas = 0
            while (true) {
                val siguiente = bucle.nextScheduledTaskTime
                if (siguiente == Duration.ZERO || siguiente.toMillis() > fin) break
                check(++tareas <= MAX_TAREAS) { "El bucle principal no se calma: más de $MAX_TAREAS tareas en $ms ms" }
                bucle.runOneTask()
            }
            val resto = fin - SystemClock.uptimeMillis()
            if (resto > 0) ShadowSystemClock.advanceBy(Duration.ofMillis(resto))
        }

        /** Vacía lo pendiente y cierra las actividades de este test (lo llama [LimpiezaCompose]). */
        internal fun cerrarTodo() {
            dejarCorrer()
            vivos.forEach { it.pause().stop().destroy() }
            vivos.clear()
            dejarCorrer()
        }
    }
}

/**
 * Regla obligatoria en toda clase que use [BancoCompose]. Al acabar cada test deja correr el bucle
 * principal y cierra las actividades. Sin ella, un cambio de estado hecho tras el último reposo deja pendiente el
 * aviso global de Compose (`Snapshot.sendApplyNotifications`); Robolectric descarta ese mensaje al reiniciar el
 * bucle, el aviso no se vuelve a enviar y ningún test posterior de la JVM recompone tras un toque.
 */
class LimpiezaCompose : TestRule {
    override fun apply(
        base: Statement,
        description: Description,
    ): Statement =
        object : Statement() {
            override fun evaluate() {
                try {
                    base.evaluate()
                } finally {
                    BancoCompose.cerrarTodo()
                }
            }
        }
}
