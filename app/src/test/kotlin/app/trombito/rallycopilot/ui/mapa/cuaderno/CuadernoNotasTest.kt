package app.trombito.rallycopilot.ui.mapa.cuaderno

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.AccessibilityAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import app.trombito.rallycopilot.domain.navegacion.Destino
import app.trombito.rallycopilot.domain.navegacion.EstadoNavegacion
import app.trombito.rallycopilot.domain.ruta.PerfilRuta
import app.trombito.rallycopilot.domain.tramos.CronoEnCurso
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.notas.Aviso
import app.trombito.rallycopilot.motor.notas.Direccion
import app.trombito.rallycopilot.motor.notas.ElementoHoja
import app.trombito.rallycopilot.motor.notas.GrupoAvisos
import app.trombito.rallycopilot.motor.notas.GruposAvisos
import app.trombito.rallycopilot.motor.notas.Modificador
import app.trombito.rallycopilot.motor.notas.NotaVisible
import app.trombito.rallycopilot.motor.notas.TipoAviso
import app.trombito.rallycopilot.motor.ruta.EstadoRuta
import app.trombito.rallycopilot.motor.ruta.Maniobra
import app.trombito.rallycopilot.motor.ruta.Ruta
import app.trombito.rallycopilot.motor.ruta.TipoManiobra
import app.trombito.rallycopilot.ui.alertas.AlertasUiState
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.mapa.ContenidoRoadbook
import app.trombito.rallycopilot.ui.mapa.ETIQUETA_COLUMNA_BOTONES
import app.trombito.rallycopilot.ui.mapa.ETIQUETA_NOTAS_GRANDES_BOTON
import app.trombito.rallycopilot.ui.mapa.ETIQUETA_VELOCIDAD
import app.trombito.rallycopilot.ui.mapa.ZonaRoadbook
import app.trombito.rallycopilot.ui.navegacion.notas.NotasUiState
import app.trombito.rallycopilot.ui.navegacion.notas.deNota
import app.trombito.rallycopilot.ui.navegacion.notas.nota
import app.trombito.rallycopilot.ui.navegacion.notas.visible
import app.trombito.rallycopilot.ui.theme.RallyCopilotTheme
import app.trombito.rallycopilot.ui.tramos.cronoConocido
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Una ruta guiada con la maniobra actual a 352 m, para que la cabecera del cuaderno la enseñe. */
internal fun guiandoConManiobra(): EstadoNavegacion.Guiando {
    val izquierda = Maniobra(TipoManiobra.IZQUIERDA, "instrucción", listOf("Ma-10"), 0, 1, 800.0, 30.0, null)
    val recto = Maniobra(TipoManiobra.RECTO, "instrucción", emptyList(), 0, 1, 500.0, 30.0, null)
    val ruta =
        Ruta(
            puntos = listOf(PuntoGeo(39.0, 3.0), PuntoGeo(39.1, 3.1)),
            maniobras = listOf(izquierda, recto),
            longitudM = 1_300.0,
            tiempoS = 120.0,
        )
    val progreso =
        EstadoRuta(
            progresoM = 100.0,
            distanciaRestanteM = 12_400.0,
            tiempoRestanteS = 3_900.0,
            llegadaMs = 1_700_000_000_000L,
            maniobraActual = izquierda,
            distanciaAManiobraM = 352.0,
            maniobraSiguiente = recto,
            distanciaALaRutaM = 3.0,
            llegado = false,
        )
    val destino = Destino("Cala Figuera", PuntoGeo(39.3, 3.1))
    return EstadoNavegacion.Guiando(destino, PerfilRuta.MAS_RAPIDA, ruta, progreso, false)
}

private const val DENSIDAD_440 = 440 / 160f
private const val ESPERA_PAGINA_MS = 1_000L
private const val MINIMO_RENGLON_DP = 48
private const val MINIMO_ALTO = 0.8f

/**
 * El cuaderno del modo de solo notas: ocupa casi toda la pantalla (sin columna de botones ni nada flotante), la nota
 * actual va subrayada, las notas no se cortan, las páginas se pasan deslizando y sale un aviso cuando la nota actual
 * no está en la página que se ve. Probado a 392 dp y 440 dpi (el móvil de Joan), vertical y apaisado, en oscuro y
 * en claro.
 */
abstract class CuadernoNotasBase {
    @get:Rule val limpieza = LimpiezaCompose()

    protected val banco = BancoCompose()

    /** Catorce notas = tres páginas (6 + 6 + 2), todas ya por delante en la ventana. */
    private val hoja: List<ElementoHoja> =
        List(14) {
            deNota(
                nota(
                    grado = 1 + it % 6,
                    direccion = if (it % 2 == 0) Direccion.DERECHA else Direccion.IZQUIERDA,
                    posicionM = 100.0 * (it + 1),
                ),
            )
        }

    private var ventana by mutableStateOf(ventanaDesde(0))
    private var gruposDelCuaderno: Map<ElementoHoja, GrupoAvisos> = emptyMap()
    private var salidas = 0

    private val guiando = guiandoConManiobra()

    private fun ventanaDesde(actual: Int): List<NotaVisible> =
        hoja.drop(actual).take(VENTANA).mapIndexed { i, e -> visible(e, 100.0 * (i + 1), activa = i == 0) }

    /** Las notas más largas que da el motor: horquilla muy larga con cuidado y un aviso unido, y un texto libre. */
    protected fun usarNotasLargas() {
        val largas =
            List(RENGLONES_POR_PAGINA) {
                val base =
                    nota(
                        grado = if (it % 2 == 0) null else 1,
                        direccion = if (it % 2 == 0) Direccion.DERECHA else Direccion.IZQUIERDA,
                        modificadores = setOf(Modificador.MUY_LARGA),
                        cuidado = true,
                        posicionM = 100.0 * (it + 1),
                    )
                if (it == RENGLONES_POR_PAGINA - 1) {
                    deNota(base.copy(textoLibre = "Cuidado gravilla, derecha tres"))
                } else {
                    deNota(base, TipoAviso.PUENTE)
                }
            }
        ventana = largas.mapIndexed { i, e -> visible(e, 1_250.0 + 100.0 * i, activa = i == 0) }
    }

    protected fun poner(
        horizontal: Boolean,
        oscuro: Boolean = true,
        conMarcha: Boolean = false,
        crono: CronoEnCurso? = null,
        letra: Float = 1f,
    ) = banco.poner {
        val densidad = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(densidad.density, fontScale = letra)) {
            RallyCopilotTheme(darkTheme = oscuro) {
                ZonaRoadbook(
                    ContenidoRoadbook(
                        notas = NotasUiState(ventana, grupos = gruposDelCuaderno),
                        guiando = guiando.takeIf { conMarcha },
                        alertas = AlertasUiState(),
                        crono = crono,
                        ventana = ventana,
                        conduccion = ConduccionRoadbook(velocidadKmh = 62, limiteKmh = 50),
                        onSalirModo = { salidas++ },
                    ),
                    horizontal = horizontal,
                )
            }
        }
    }

    /** La nota [indice] de la hoja pasa a ser la actual (se ha avanzado hasta ella). */
    protected fun avanzarHasta(indice: Int) {
        ventana = ventanaDesde(indice)
        banco.reposo()
    }

    protected fun bounds(etiqueta: String) = banco.conEtiqueta(etiqueta).boundsInRoot

    private fun renglon(indice: Int) = ETIQUETA_CUADERNO_RENGLON_PREFIJO + indice

    protected fun paginaVista(): Int =
        banco
            .etiquetas(
                ETIQUETA_CUADERNO_NUMERO_PREFIJO,
            ).single()
            .removePrefix(ETIQUETA_CUADERNO_NUMERO_PREFIJO)
            .toInt()

    private var haciaAdelante = SemanticsActions.PageRight
    private var haciaAtras = SemanticsActions.PageLeft

    /**
     * Pasa la hoja con el gesto de paginar del propio pager (el mismo que usa TalkBack al deslizar). Qué acción es
     * adelante depende del sentido de lectura: se prueba la esperada y, si no movió la página, se cambian.
     */
    protected fun pasarHoja(adelante: Boolean) {
        val pager: SemanticsNode = banco.nodos().first { it.config.contains(haciaAdelante) }
        val antes = paginaVista()
        invocar(pager, if (adelante) haciaAdelante else haciaAtras)
        if (paginaVista() == antes) {
            haciaAdelante = haciaAtras.also { haciaAtras = haciaAdelante }
            invocar(pager, if (adelante) haciaAdelante else haciaAtras)
        }
    }

    private fun invocar(
        pager: SemanticsNode,
        accion: SemanticsPropertyKey<AccessibilityAction<() -> Boolean>>,
    ) {
        pager.config
            .getOrNull(accion)
            ?.action
            ?.invoke()
        banco.esperar(ESPERA_PAGINA_MS)
    }

    /** El cuaderno ocupa al menos el [MINIMO_ALTO] del alto y [minimoAncho] del ancho, sin salirse de la pantalla. */
    private fun comprobarOcupacion() {
        val pantalla = banco.raiz().boundsInRoot
        val cuaderno = bounds(ETIQUETA_CUADERNO)
        assertTrue(
            "el cuaderno ocupa poco alto: ${cuaderno.height} de ${pantalla.height}",
            cuaderno.height >= MINIMO_ALTO * pantalla.height,
        )
        assertTrue(
            "el cuaderno ocupa poco ancho: ${cuaderno.width} de ${pantalla.width}",
            cuaderno.width >= minimoAncho() * pantalla.width,
        )
        assertTrue(cuaderno.left >= pantalla.left && cuaderno.right <= pantalla.right)
        assertTrue(cuaderno.top >= pantalla.top && cuaderno.bottom <= pantalla.bottom)
    }

    @Test
    fun `el cuaderno ocupa casi toda la pantalla en tema oscuro`() {
        poner(horizontal())
        comprobarOcupacion()
    }

    @Test
    fun `el cuaderno ocupa casi toda la pantalla en tema claro`() {
        poner(horizontal(), oscuro = false)
        comprobarOcupacion()
    }

    @Test
    fun `con la maniobra y el crono sigue ocupando casi toda la pantalla y todo cabe sin pisarse`() {
        poner(horizontal(), conMarcha = true, crono = cronoConocido())
        comprobarOcupacion()
        val maniobra = bounds(ETIQUETA_ROADBOOK_MANIOBRA)
        val crono = bounds(ETIQUETA_ROADBOOK_CRONO)
        val salir = bounds(ETIQUETA_ROADBOOK_SALIR)
        val cuaderno = bounds(ETIQUETA_CUADERNO)
        val pantalla = banco.raiz().boundsInRoot
        listOf(maniobra, crono, salir).forEach {
            assertTrue("sale de la pantalla: $it vs $pantalla", it.left >= 0f && it.right <= pantalla.right)
            assertFalse("pisa el cuaderno: $it vs $cuaderno", it.overlaps(cuaderno))
        }
        assertFalse(maniobra.overlaps(crono))
        assertFalse(crono.overlaps(salir))
        assertFalse(maniobra.overlaps(salir))
        assertEquals("+1,2", banco.textos(banco.conEtiqueta(ETIQUETA_ROADBOOK_CRONO_DELTA)).single())
        assertTrue(banco.hay(ETIQUETA_ROADBOOK_CRONO_TIEMPO))
    }

    @Test
    fun `no hay columna de botones y la velocidad y el limite siguen a la vista sin tapar el cuaderno`() {
        poner(horizontal(), conMarcha = true, crono = cronoConocido())
        assertFalse(banco.hay(ETIQUETA_COLUMNA_BOTONES))
        assertFalse(banco.hay(ETIQUETA_NOTAS_GRANDES_BOTON))
        val velocidad = bounds(ETIQUETA_VELOCIDAD)
        val pantalla = banco.raiz().boundsInRoot
        assertTrue(velocidad.left >= 0f && velocidad.right <= pantalla.right && velocidad.bottom <= pantalla.bottom)
        assertFalse(velocidad.overlaps(bounds(ETIQUETA_CUADERNO)))
    }

    @Test
    fun `el boton discreto vuelve al mapa, mide 48 dp y tiene nombre`() {
        poner(horizontal())
        val boton = banco.conEtiqueta(ETIQUETA_ROADBOOK_SALIR)
        assertTrue(banco.esPulsable(boton))
        val minimo = MINIMO_RENGLON_DP * DENSIDAD_440
        assertTrue(boton.boundsInRoot.width >= minimo && boton.boundsInRoot.height >= minimo)
        assertEquals("Volver al mapa", banco.descripcion(boton))
        banco.pulsar(boton)
        assertEquals(1, salidas)
    }

    @Test
    fun `ninguna nota se corta ni lleva puntos suspensivos, ni siquiera las mas largas`() {
        usarNotasLargas()
        poner(horizontal())
        (0 until RENGLONES_POR_PAGINA).forEach { i ->
            val nodo = banco.conEtiqueta(renglon(i))
            val medidos = descendientes(nodo).flatMap { disposiciones(it) }
            assertTrue("el renglón $i no tiene texto medido", medidos.size >= 2)
            val fallos = medidos.map { it to problemas(it) }.filter { it.second.isNotEmpty() }
            val detalle = fallos.map { "«${it.first.layoutInput.text}» ${it.second}" }
            assertTrue("el renglón $i se corta: $detalle", fallos.isEmpty())
            assertTrue("el renglón $i no enseña la distancia", banco.textos(nodo).any { it.endsWith("m") })
        }
    }

    /** Notas con textos libres larguísimos (el peor caso de lo que escribe Joan o agrupa el motor). */
    private fun usarNotasMuyLargas() {
        val textos =
            listOf(
                "izquierda tres larga no cortes cuidado rasante",
                null,
                "cuidado gravilla, derecha tres cierra y luego sigue larga",
                "izquierda cuatro larga sobre puente con rasante",
                null,
                "derecha uno cuidado no cortes",
            )
        // Los renglones sin texto libre son grupos de avisos (forma corta: «4 semáforos», «12 pasos de peatones»).
        val grupos =
            listOf(1 to (TipoAviso.SEMAFORO to 4), 4 to (TipoAviso.PASO_PEATONES to 12)).associate { (i, par) ->
                i to
                    GruposAvisos
                        .de(List(par.second) { ElementoHoja.DeAviso(Aviso(100.0 * (i + 1) + 10.0 * it, par.first)) })
                        .single()
            }
        gruposDelCuaderno = grupos.values.associateBy<GrupoAvisos, ElementoHoja> { it.primero }
        val largas =
            List<ElementoHoja>(RENGLONES_POR_PAGINA) {
                grupos[it]?.primero
                    ?: deNota(
                        nota(
                            grado = 3,
                            direccion = if (it % 2 == 0) Direccion.DERECHA else Direccion.IZQUIERDA,
                            cuidado = true,
                            posicionM = 100.0 * (it + 1),
                        ).copy(textoLibre = textos[it]),
                        TipoAviso.PUENTE,
                    )
            }
        ventana = largas.mapIndexed { i, e -> visible(e, 1_250.0 + 100.0 * i, activa = i == 0) }
    }

    /**
     * Una página con pasos de peatones: uno suelto entre curvas, un grupo de tres (que se enseña en una sola nota, como
     * en directo) y otro suelto; el resto, curvas.
     */
    private fun usarPeatones() {
        val grupo =
            GruposAvisos
                .de(List(3) { ElementoHoja.DeAviso(Aviso(400.0 + 60.0 * it, TipoAviso.PASO_PEATONES)) })
                .single()
        gruposDelCuaderno = mapOf<ElementoHoja, GrupoAvisos>(grupo.primero to grupo)
        val curva = { i: Int -> deNota(nota(grado = 3, posicionM = 100.0 * (i + 1))) }
        val elementos: List<ElementoHoja> =
            listOf(
                curva(0),
                ElementoHoja.DeAviso(Aviso(150.0, TipoAviso.PASO_PEATONES)),
                curva(2),
                grupo.primero,
                curva(4),
                ElementoHoja.DeAviso(Aviso(900.0, TipoAviso.PASO_PEATONES)),
            )
        ventana = elementos.mapIndexed { i, e -> visible(e, 1_250.0 + 100.0 * i, activa = i == 0) }
    }

    private fun textosDelRenglon(indice: Int) = banco.textos(banco.conEtiqueta(renglon(indice))).joinToString(" ")

    @Test
    fun `un paso de peatones sale en el cuaderno con el texto completo y su icono, solo o en grupo`() {
        usarPeatones()
        poner(horizontal())
        assertTrue(textosDelRenglon(1), textosDelRenglon(1).contains("PASO DE PEATONES"))
        assertTrue(textosDelRenglon(3), textosDelRenglon(3).contains("3 PASOS DE PEATONES"))
        assertTrue(textosDelRenglon(5), textosDelRenglon(5).contains("PASO DE PEATONES"))
        // Los renglones de peatones llevan la distancia como cualquier nota y no se cortan.
        listOf(1, 3, 5).forEach { assertTrue(textosDelRenglon(it), textosDelRenglon(it).contains("m")) }
        comprobarSinCortes("peatones")
    }

    @Test
    fun `los pasos de peatones del cuaderno no se cortan a 440 dpi con letra grande, en oscuro y en claro`() {
        usarPeatones()
        listOf(1f, 1.3f).forEach { letra ->
            listOf(true, false).forEach { oscuro ->
                poner(horizontal(), oscuro = oscuro, letra = letra)
                comprobarSinCortes("peatones letra=$letra oscuro=$oscuro")
            }
        }
    }

    /** Con [libres] (texto libre de Joan, que no se puede acotar) vale acabar en «…», pero nunca partir una palabra. */
    private fun comprobarSinCortes(
        etiqueta: String,
        libres: Boolean = false,
    ) {
        (0 until RENGLONES_POR_PAGINA).forEach { i ->
            val nodo = banco.conEtiqueta(renglon(i))
            val medidos = descendientes(nodo).flatMap { disposiciones(it) }
            val fallos = medidos.map { it to problemas(it, libres) }.filter { it.second.isNotEmpty() }
            val detalle = fallos.map { "«${it.first.layoutInput.text}» ${it.second}" }
            assertTrue("$etiqueta: el renglón $i se corta: $detalle", fallos.isEmpty())
        }
    }

    @Test
    fun `con notas larguisimas y letra grande ningun texto se corta, en oscuro y en claro`() {
        usarNotasMuyLargas()
        listOf(1f, 1.3f).forEach { letra ->
            listOf(true, false).forEach { oscuro ->
                poner(horizontal(), oscuro = oscuro, letra = letra)
                comprobarSinCortes("letra=$letra oscuro=$oscuro", libres = true)
            }
        }
    }

    private fun disposiciones(nodo: SemanticsNode): List<TextLayoutResult> {
        val lista = mutableListOf<TextLayoutResult>()
        nodo.config
            .getOrNull(SemanticsActions.GetTextLayoutResult)
            ?.action
            ?.invoke(lista)
        return lista
    }

    private fun problemas(
        d: TextLayoutResult,
        libre: Boolean = false,
    ): List<String> {
        val fallos = mutableListOf<String>()
        val texto = d.layoutInput.text.text
        if (!libre && d.multiParagraph.didExceedMaxLines) fallos += "pierde líneas"
        if (d.lineCount > 2) fallos += "pasa de dos líneas"
        for (i in 0 until d.lineCount) {
            if (d.getLineRight(i) > d.size.width + 1f) fallos += "la línea $i sale por la derecha"
            if (!libre && d.isLineEllipsized(i)) fallos += "elipsis en la línea $i"
            if (i > 0 && texto[d.getLineStart(i) - 1] != ' ') fallos += "parte una palabra en la línea $i"
        }
        return fallos
    }

    private fun descendientes(nodo: SemanticsNode): List<SemanticsNode> =
        nodo.children.flatMap { listOf(it) + descendientes(it) }

    @Test
    fun `la nota actual se marca con el subrayado y las demas no`() {
        poner(horizontal())
        assertEquals(1, banco.etiquetas(ETIQUETA_CUADERNO_ACTUAL).size)
        assertTrue(bounds(ETIQUETA_CUADERNO_ACTUAL).overlaps(bounds(renglon(0))))
        assertFalse(bounds(ETIQUETA_CUADERNO_ACTUAL).overlaps(bounds(renglon(1))))
        assertEquals("Ahora", banco.descripcionEstado(renglon(0)))
    }

    @Test
    fun `en tema claro el cuaderno compone la hoja, el subrayado y los seis renglones`() {
        poner(horizontal(), oscuro = false)
        assertEquals(RENGLONES_POR_PAGINA, banco.etiquetas(ETIQUETA_CUADERNO_RENGLON_PREFIJO).size)
        assertEquals(1, banco.etiquetas(ETIQUETA_CUADERNO_ACTUAL).size)
        assertTrue(bounds(ETIQUETA_CUADERNO_ACTUAL).overlaps(bounds(renglon(0))))
        assertTrue(banco.pulsablesSinNombre().isEmpty())
    }

    @Test
    fun `cada pagina ensena seis notas legibles con su numero de pagina`() {
        poner(horizontal())
        assertEquals(RENGLONES_POR_PAGINA, banco.etiquetas(ETIQUETA_CUADERNO_RENGLON_PREFIJO).size)
        assertEquals("Página 1 de 3", banco.textos(banco.conEtiqueta(ETIQUETA_CUADERNO_NUMERO_PREFIJO + 0)).single())
        val minimo = MINIMO_RENGLON_DP * DENSIDAD_440
        (0 until RENGLONES_POR_PAGINA).forEach {
            val b = bounds(renglon(it))
            assertTrue("el renglón $it es bajo: ${b.height} < $minimo", b.height >= minimo)
        }
        val cuaderno = bounds(ETIQUETA_CUADERNO)
        assertTrue(bounds(renglon(5)).bottom <= cuaderno.bottom)
        assertTrue(bounds(renglon(5)).right <= cuaderno.right)
    }

    @Test
    fun `al avanzar el subrayado baja por la pagina y la hoja no cambia sola`() {
        poner(horizontal())
        avanzarHasta(2)
        assertTrue(bounds(ETIQUETA_CUADERNO_ACTUAL).overlaps(bounds(renglon(2))))
        assertEquals(0, paginaVista())
        assertFalse(banco.hay(ETIQUETA_CUADERNO_PASA_PAGINA))
        assertFalse(banco.hay(ETIQUETA_CUADERNO_VUELVE))
    }

    @Test
    fun `las notas ya cantadas se quedan en su renglon sin distancia`() {
        poner(horizontal())
        avanzarHasta(3)
        assertEquals(RENGLONES_POR_PAGINA, banco.etiquetas(ETIQUETA_CUADERNO_RENGLON_PREFIJO).size)
        assertTrue(banco.textos(banco.conEtiqueta(renglon(0))).none { it.endsWith("m") })
        assertTrue(banco.textos(banco.conEtiqueta(renglon(3))).any { it.endsWith("m") })
    }

    @Test
    fun `se pasa la pagina deslizando y se ve la siguiente`() {
        poner(horizontal())
        pasarHoja(adelante = true)
        assertEquals(1, paginaVista())
        assertEquals("Página 2 de 3", banco.textos(banco.conEtiqueta(ETIQUETA_CUADERNO_NUMERO_PREFIJO + 1)).single())
        assertTrue(banco.hay(renglon(6)))
        assertFalse(banco.hay(renglon(0)))
        pasarHoja(adelante = false)
        assertEquals(0, paginaVista())
        assertTrue(banco.hay(renglon(0)))
    }

    @Test
    fun `si te quedas atras sale Pasa pagina, no pasa sola y al tocarlo pasa la hoja`() {
        poner(horizontal())
        avanzarHasta(7)
        assertEquals(0, paginaVista())
        assertTrue(banco.hay(ETIQUETA_CUADERNO_PASA_PAGINA))
        assertFalse(banco.hay(ETIQUETA_CUADERNO_VUELVE))
        assertEquals("Pasa página →", banco.textos(banco.conEtiqueta(ETIQUETA_CUADERNO_PASA_PAGINA)).single())
        banco.pulsar(banco.conEtiqueta(ETIQUETA_CUADERNO_PASA_PAGINA))
        banco.esperar(ESPERA_PAGINA_MS)
        assertEquals(1, paginaVista())
        assertTrue(banco.hay(ETIQUETA_CUADERNO_ACTUAL))
        assertFalse(banco.hay(ETIQUETA_CUADERNO_PASA_PAGINA))
    }

    @Test
    fun `el aviso de pagina va en el pie de la hoja y no tapa ninguna nota`() {
        poner(horizontal())
        avanzarHasta(7)
        val aviso = bounds(ETIQUETA_CUADERNO_PASA_PAGINA)
        (0 until RENGLONES_POR_PAGINA).forEach { assertFalse(aviso.overlaps(bounds(renglon(it)))) }
        assertTrue(aviso.bottom <= bounds(ETIQUETA_CUADERNO).bottom)
    }

    @Test
    fun `si ojeas por delante sale el aviso para volver a la nota y al tocarlo vuelve`() {
        poner(horizontal())
        pasarHoja(adelante = true)
        assertTrue(banco.hay(ETIQUETA_CUADERNO_VUELVE))
        assertEquals("← Vuelve a la nota", banco.textos(banco.conEtiqueta(ETIQUETA_CUADERNO_VUELVE)).single())
        assertFalse(banco.hay(ETIQUETA_CUADERNO_ACTUAL))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_CUADERNO_VUELVE))
        banco.esperar(ESPERA_PAGINA_MS)
        assertEquals(0, paginaVista())
        assertTrue(banco.hay(ETIQUETA_CUADERNO_ACTUAL))
        assertFalse(banco.hay(ETIQUETA_CUADERNO_VUELVE))
    }

    @Test
    fun `los avisos de pagina son pulsables de 48 dp y tienen descripcion`() {
        poner(horizontal())
        avanzarHasta(7)
        val aviso = banco.conEtiqueta(ETIQUETA_CUADERNO_PASA_PAGINA)
        assertTrue(banco.esPulsable(aviso))
        assertTrue(aviso.boundsInRoot.height >= MINIMO_RENGLON_DP * DENSIDAD_440)
        assertTrue(banco.descripcion(aviso).orEmpty().startsWith("Pasa página"))
        assertTrue(banco.pulsablesSinNombre().isEmpty())
    }

    protected abstract fun horizontal(): Boolean

    /** Fracción mínima del ancho de la pantalla que ocupa el cuaderno. */
    protected abstract fun minimoAncho(): Float

    private companion object {
        const val VENTANA = 14
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w392dp-h851dp-440dpi")
class CuadernoNotasVerticalTest : CuadernoNotasBase() {
    override fun horizontal() = false

    override fun minimoAncho() = 0.9f
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w872dp-h392dp-land-440dpi")
class CuadernoNotasHorizontalTest : CuadernoNotasBase() {
    override fun horizontal() = true

    override fun minimoAncho() = 0.6f
}
