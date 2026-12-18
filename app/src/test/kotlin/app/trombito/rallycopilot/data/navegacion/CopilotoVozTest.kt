package app.trombito.rallycopilot.data.navegacion

import app.trombito.rallycopilot.domain.ajustes.AjustesConduccion
import app.trombito.rallycopilot.domain.notas.NotasEnCurso
import app.trombito.rallycopilot.domain.notas.OrigenNotas
import app.trombito.rallycopilot.domain.voz.Locutor
import app.trombito.rallycopilot.domain.voz.PrioridadVoz
import app.trombito.rallycopilot.domain.voz.VelocidadHabla
import app.trombito.rallycopilot.domain.voz.VozCopiloto
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.notas.Aviso
import app.trombito.rallycopilot.motor.notas.Direccion
import app.trombito.rallycopilot.motor.notas.ElementoHoja
import app.trombito.rallycopilot.motor.notas.HojaNotas
import app.trombito.rallycopilot.motor.notas.Nota
import app.trombito.rallycopilot.motor.notas.TipoAviso
import app.trombito.rallycopilot.motor.ruta.Maniobra
import app.trombito.rallycopilot.motor.ruta.TipoManiobra
import app.trombito.rallycopilot.motor.voz.AvisosManiobra
import app.trombito.rallycopilot.motor.voz.CanalVoz
import app.trombito.rallycopilot.motor.voz.Frase
import app.trombito.rallycopilot.motor.voz.ModoCopiloto
import app.trombito.rallycopilot.motor.voz.TipoFrase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private class LocutorFalso : Locutor {
    val estaHablando = MutableStateFlow(false)
    override val hablando: StateFlow<Boolean> = estaHablando
    val dichas = mutableListOf<String>()

    /** Plazo (`caducaMs`) con el que se pidió cada frase de [dichas], en el mismo orden. */
    val caducas = mutableListOf<Long?>()
    val vocesUsadas = mutableListOf<VozCopiloto>()
    val volumenes = mutableListOf<Int>()
    val velocidades = mutableListOf<VelocidadHabla>()
    val preparadas = mutableListOf<List<String>>()

    override fun usarVoz(v: VozCopiloto) {
        vocesUsadas += v
    }

    override fun usarVolumen(porcentaje: Int) {
        volumenes += porcentaje
    }

    override fun usarVelocidad(v: VelocidadHabla) {
        velocidades += v
    }

    override fun preparar(textos: List<String>) {
        preparadas += textos
    }

    override fun decir(
        texto: String,
        prioridad: PrioridadVoz,
        caducaMs: Long?,
    ) {
        dichas += texto
        caducas += caducaMs
    }

    override fun duracionEstimadaS(texto: String) = 1.0

    override fun probar(v: VozCopiloto) = Unit

    override fun cerrar() = Unit
}

class CopilotoVozTest {
    // Curva a 960 m y cruce a la izquierda a 1000 m; a 920 m y 20 m/s ambas están activas.
    private val hoja = HojaNotas(listOf(ElementoHoja.DeNota(Nota(960.0, 990.0, Direccion.DERECHA, grado = 3))))
    private val maniobra = Maniobra(TipoManiobra.IZQUIERDA, "izquierda", emptyList(), 0, 0, 100.0, 10.0, null)
    private val salida = Maniobra(TipoManiobra.SALIDA, "salida", emptyList(), 0, 0, 100.0, 10.0, null)

    private fun ruta() = RutaVoz(AvisosManiobra(listOf(salida, maniobra), listOf(0.0, 1000.0)), listOf(0.0, 1000.0))

    private fun notas(posicionM: Double) = NotasEnCurso(hoja, posicionM, 20.0, OrigenNotas.GUIADO)

    private fun copiloto(
        locutor: LocutorFalso,
        ajustes: AjustesConduccion,
        registro: ((String) -> Unit)? = null,
    ) = CopilotoVoz(locutor, flowOf(ajustes), registro).also { runBlocking { it.seguirAjustes() } }

    private fun CopilotoVoz.fijar(
        ruta: RutaVoz?,
        posicionM: Double,
    ) = alFijar(notas(posicionM), ruta, posicionM, 20.0)

    private fun con(
        modo: ModoCopiloto,
        voz: VozCopiloto? = VozCopiloto.DAVEFX,
    ) = AjustesConduccion(modoCopiloto = modo, voz = voz)

    @Test
    fun `el volumen de los ajustes llega al locutor una sola vez`() {
        val locutor = LocutorFalso()
        val copiloto = copiloto(locutor, con(ModoCopiloto.COMPLETO).copy(volumenVoz = 130))
        val ruta = ruta()

        copiloto.fijar(ruta, 920.0)
        copiloto.fijar(ruta, 921.0)

        assertEquals(listOf(130), locutor.volumenes)
    }

    @Test
    fun `en modo notas dice primero la maniobra y luego la nota, una sola vez cada una`() {
        val locutor = LocutorFalso()
        val copiloto = copiloto(locutor, con(ModoCopiloto.COMPLETO))
        val ruta = ruta()

        repeat(4) { copiloto.fijar(ruta, 920.0) }

        assertEquals(listOf("izquierda", "derecha tres"), locutor.dichas)
    }

    @Test
    fun `cada nota dicha se avisa con su posicion y las maniobras no`() {
        val locutor = LocutorFalso()
        val notasDichas = mutableListOf<Frase>()
        val copiloto =
            CopilotoVoz(locutor, flowOf(con(ModoCopiloto.COMPLETO)), alDecirNota = { notasDichas += it })
                .also { runBlocking { it.seguirAjustes() } }
        val ruta = ruta()

        repeat(4) { copiloto.fijar(ruta, 920.0) }

        assertEquals(listOf("izquierda", "derecha tres"), locutor.dichas)
        assertEquals(listOf("derecha tres"), notasDichas.map { it.texto })
        assertEquals(listOf(960.0), notasDichas.map { it.puntoM })
    }

    @Test
    fun `en modo completo tambien dice notas y maniobras`() {
        val locutor = LocutorFalso()
        val copiloto = copiloto(locutor, con(ModoCopiloto.COMPLETO))
        val ruta = ruta()

        repeat(3) { copiloto.fijar(ruta, 920.0) }

        assertEquals(listOf("izquierda", "derecha tres"), locutor.dichas)
    }

    @Test
    fun `en silencio no dice nada ni prepara nada`() {
        val locutor = LocutorFalso()
        val copiloto = copiloto(locutor, con(ModoCopiloto.SILENCIO))
        val ruta = ruta()

        repeat(3) { copiloto.fijar(ruta, 920.0) }

        assertEquals(emptyList<String>(), locutor.dichas)
        assertTrue(locutor.preparadas.all { it.isEmpty() })
    }

    @Test
    fun `solo alertas dice las maniobras y calla las notas`() {
        val locutor = LocutorFalso()
        val copiloto = copiloto(locutor, con(ModoCopiloto.ALERTAS_Y_RUTA))
        val ruta = ruta()

        repeat(3) { copiloto.fijar(ruta, 920.0) }

        assertEquals(listOf("izquierda"), locutor.dichas)
    }

    @Test
    fun `en conduccion libre dice las notas sin maniobras`() {
        val locutor = LocutorFalso()
        val copiloto = copiloto(locutor, con(ModoCopiloto.COMPLETO))

        repeat(2) { copiloto.alFijar(notas(920.0), null, null, 20.0) }

        assertEquals(listOf("derecha tres"), locutor.dichas)
    }

    @Test
    fun `no habla mientras se escucha una orden y dice la siguiente vigente al terminar`() {
        val locutor = LocutorFalso()
        var escuchando = true
        val copiloto =
            CopilotoVoz(locutor, flowOf(con(ModoCopiloto.COMPLETO)), escuchando = { escuchando })
                .also { runBlocking { it.seguirAjustes() } }
        val ruta = ruta()

        repeat(3) { copiloto.fijar(ruta, 920.0 + it) }
        assertEquals(emptyList<String>(), locutor.dichas)

        escuchando = false
        copiloto.fijar(ruta, 924.0)
        assertEquals(listOf("izquierda"), locutor.dichas)
    }

    @Test
    fun `no habla mientras el locutor esta hablando y lo dice cuando acaba`() {
        val locutor = LocutorFalso()
        val copiloto = copiloto(locutor, con(ModoCopiloto.COMPLETO))
        val ruta = ruta()

        locutor.estaHablando.value = true
        copiloto.fijar(ruta, 920.0)
        assertEquals(emptyList<String>(), locutor.dichas)

        locutor.estaHablando.value = false
        copiloto.fijar(ruta, 921.0)
        assertEquals(listOf("izquierda"), locutor.dichas)
    }

    @Test
    fun `sin voz elegida no habla ni prepara ni fija voz`() {
        val locutor = LocutorFalso()
        val copiloto = copiloto(locutor, con(ModoCopiloto.COMPLETO, voz = null))
        val ruta = ruta()

        repeat(3) { copiloto.fijar(ruta, 920.0) }

        assertEquals(emptyList<String>(), locutor.dichas)
        assertEquals(emptyList<List<String>>(), locutor.preparadas)
        assertEquals(emptyList<VozCopiloto>(), locutor.vocesUsadas)
    }

    @Test
    fun `fija la voz elegida una sola vez`() {
        val locutor = LocutorFalso()
        val copiloto = copiloto(locutor, con(ModoCopiloto.COMPLETO, VozCopiloto.SHARVARD))
        val ruta = ruta()

        repeat(3) { copiloto.fijar(ruta, 920.0) }

        assertEquals(listOf(VozCopiloto.SHARVARD), locutor.vocesUsadas)
    }

    @Test
    fun `prepara las proximas frases, tambien el aviso inminente que aun no esta vigente`() {
        val locutor = LocutorFalso()
        val copiloto = copiloto(locutor, con(ModoCopiloto.COMPLETO))

        // A 600 m la curva y el cruce aun quedan lejos (ni activas ni vigentes), pero ya se sintetizan.
        copiloto.fijar(ruta(), 600.0)

        assertEquals(listOf("derecha tres", "izquierda"), locutor.preparadas.last().take(2))
        assertEquals(emptyList<String>(), locutor.dichas)
    }

    @Test
    fun `prepara de una vez todas las variantes del preaviso, que cambia de distancia cada cien metros`() {
        val locutor = LocutorFalso()
        val copiloto = copiloto(locutor, con(ModoCopiloto.COMPLETO))
        val ruta = ruta()

        // A 20 m/s el preaviso va de «trescientos» (300 m) a «cien» (justo antes del inminente, a 100 m).
        copiloto.fijar(ruta, 500.0)
        val preparadas = locutor.preparadas.last()
        val variantes = listOf("cien", "doscientos", "trescientos").map { "a $it, izquierda" }
        assertTrue("$preparadas", preparadas.containsAll(variantes))

        // Todo lo que se dice al acercarse (sin que lo avise el copiloto de otra forma) ya estaba preparado.
        for (posicionM in 700..900 step 50) copiloto.fijar(ruta, posicionM.toDouble())
        assertTrue(locutor.dichas.any { it.startsWith("a ") })
        for (dicha in locutor.dichas) assertTrue(dicha, dicha in preparadas)
    }

    @Test
    fun `en silencio tampoco prepara las variantes del preaviso`() {
        val locutor = LocutorFalso()
        val copiloto = copiloto(locutor, con(ModoCopiloto.SILENCIO))

        copiloto.fijar(ruta(), 500.0)

        assertTrue(locutor.preparadas.all { it.isEmpty() })
    }

    @Test
    fun `una nota caduca cuando el coche llega a su punto y las maniobras no llevan plazo`() {
        val locutor = LocutorFalso()
        val copiloto =
            CopilotoVoz(locutor, flowOf(con(ModoCopiloto.COMPLETO)), reloj = { 5_000L })
                .also { runBlocking { it.seguirAjustes() } }

        // Nota a 960 m desde 920 m a 20 m/s: 2 s.
        repeat(2) { copiloto.fijar(ruta(), 920.0) }

        assertEquals(listOf("izquierda", "derecha tres"), locutor.dichas)
        assertEquals(listOf(null, 7_000L), locutor.caducas)
    }

    @Test
    fun `sin voz elegida lo pendiente caduca y al elegir voz no suena lo viejo`() {
        val locutor = LocutorFalso()
        val ajustes = MutableStateFlow(con(ModoCopiloto.COMPLETO, voz = null))
        val copiloto = CopilotoVoz(locutor, ajustes)
        val trabajo = Job()
        CoroutineScope(Dispatchers.Unconfined + trabajo).launch { copiloto.seguirAjustes() }
        copiloto.anunciarParada(1, "parada alcanzada")

        repeat(30) { copiloto.fijar(ruta(), 100.0 + it) }
        ajustes.value = ajustes.value.copy(voz = VozCopiloto.DAVEFX)
        repeat(3) { copiloto.fijar(ruta(), 140.0 + it) }
        trabajo.cancel()

        assertEquals(emptyList<String>(), locutor.dichas)
    }

    /**
     * Ruta de un recálculo: parte del coche, así que el cruce (a 1000 m de la ruta anterior) queda a
     * `1000 − progresoM` de su origen, más [extraM] si el giro cambia de sitio.
     */
    private fun rutaRecalculada(
        progresoM: Double,
        tipo: TipoManiobra = TipoManiobra.IZQUIERDA,
        extraM: Double = 0.0,
    ): RutaVoz {
        val posiciones = listOf(0.0, 1000.0 - progresoM + extraM)
        val giro = maniobra.copy(tipo = tipo)
        return RutaVoz(AvisosManiobra(listOf(salida, giro), posiciones), posiciones)
    }

    @Test
    fun `tras recalcular una maniobra equivalente ya dicha no se repite`() {
        val locutor = LocutorFalso()
        val copiloto = copiloto(locutor, con(ModoCopiloto.ALERTAS_Y_RUTA))

        val primera = ruta()
        copiloto.fijar(primera, 920.0)
        copiloto.fijar(primera, 921.0)
        assertEquals(listOf("izquierda"), locutor.dichas)

        // Recálculo en el progreso 921: la nueva ruta empieza en 0 y el mismo cruce queda a 79 m.
        val nueva = rutaRecalculada(921.0)
        copiloto.alFijar(null, nueva, 1.0, 20.0)
        copiloto.alFijar(null, nueva, 2.0, 20.0)
        copiloto.alFijar(null, nueva, 3.0, 20.0)

        assertEquals(listOf("izquierda"), locutor.dichas)
    }

    @Test
    fun `tras recalcular el preaviso dicho no se repite pero el inminente aun no dicho si suena`() {
        val locutor = LocutorFalso()
        val copiloto = copiloto(locutor, con(ModoCopiloto.ALERTAS_Y_RUTA))

        copiloto.fijar(ruta(), 720.0) // a 280 m: preaviso
        assertEquals(listOf("a trescientos, izquierda"), locutor.dichas)

        val nueva = rutaRecalculada(721.0)
        copiloto.alFijar(null, nueva, 1.0, 20.0) // el preaviso sigue vigente (279 m) pero heredado como dicho
        assertEquals(listOf("a trescientos, izquierda"), locutor.dichas)
        copiloto.alFijar(null, nueva, 200.0, 20.0) // a 79 m: inminente
        assertEquals(listOf("a trescientos, izquierda", "izquierda"), locutor.dichas)
    }

    @Test
    fun `tras recalcular una maniobra de otro tipo suena aunque repita indice`() {
        val locutor = LocutorFalso()
        val copiloto = copiloto(locutor, con(ModoCopiloto.ALERTAS_Y_RUTA))

        val primera = ruta()
        copiloto.fijar(primera, 920.0)
        copiloto.fijar(primera, 921.0)

        val otroTipo = rutaRecalculada(921.0, TipoManiobra.DERECHA)
        copiloto.alFijar(null, otroTipo, 1.0, 20.0)
        copiloto.alFijar(null, otroTipo, 2.0, 20.0)

        assertEquals(listOf("izquierda", "derecha"), locutor.dichas)
    }

    @Test
    fun `tras recalcular un cruce del mismo tipo a mas de 30 m de donde estaba no hereda lo dicho`() {
        val locutor = LocutorFalso()
        val copiloto = copiloto(locutor, con(ModoCopiloto.ALERTAS_Y_RUTA))

        val primera = ruta()
        copiloto.fijar(primera, 920.0)
        copiloto.fijar(primera, 921.0)

        val masLejos = rutaRecalculada(921.0, extraM = 60.0) // su cruce cae 60 m más allá del anterior
        copiloto.alFijar(null, masLejos, 1.0, 20.0)
        copiloto.alFijar(null, masLejos, 50.0, 20.0)

        assertEquals("izquierda", locutor.dichas.last())
        assertEquals(3, locutor.dichas.size)
    }

    /** Hoja con una derecha (m en su propio origen), cuyo origen está [origenM] al este del de la primera hoja. */
    private fun hojaRegenerada(
        derecha: Double,
        origenM: Double,
        izquierda: Double? = null,
        posicionM: Double,
    ): NotasEnCurso {
        val elementos =
            listOfNotNull(
                ElementoHoja.DeNota(Nota(derecha, derecha + 30.0, Direccion.DERECHA, grado = 3)),
                izquierda?.let { ElementoHoja.DeNota(Nota(it, it + 30.0, Direccion.IZQUIERDA, grado = 3)) },
            )
        return NotasEnCurso(HojaNotas(elementos), posicionM, 20.0, OrigenNotas.LIBRE, puntoEn = {
            PuntoGeo(39.7, 2.9 + (it + origenM) / METROS_POR_GRADO_LON)
        })
    }

    private fun CopilotoVoz.fijarLibre(notas: NotasEnCurso) = alFijar(notas, null, null, 20.0)

    @Test
    fun `una hoja regenerada con otro origen no repite la misma curva y si canta la siguiente`() {
        val locutor = LocutorFalso()
        val copiloto = copiloto(locutor, con(ModoCopiloto.COMPLETO))

        // Primera hoja: derecha a 960 m e izquierda a 1100 m.
        copiloto.fijarLibre(hojaRegenerada(960.0, 0.0, 1100.0, posicionM = 920.0))
        copiloto.fijarLibre(hojaRegenerada(960.0, 0.0, 1100.0, posicionM = 921.0))
        assertEquals(listOf("derecha tres"), locutor.dichas)

        // Regenerada 500 m más adelante: la misma curva ahora está a 460 m, la izquierda a 600 m.
        copiloto.fijarLibre(hojaRegenerada(460.0, 500.0, 600.0, posicionM = 425.0))
        copiloto.fijarLibre(hojaRegenerada(460.0, 500.0, 600.0, posicionM = 426.0))
        assertEquals(listOf("derecha tres"), locutor.dichas)

        copiloto.fijarLibre(hojaRegenerada(460.0, 500.0, 600.0, posicionM = 570.0))
        copiloto.fijarLibre(hojaRegenerada(460.0, 500.0, 600.0, posicionM = 571.0))
        assertEquals(listOf("derecha tres", "izquierda tres"), locutor.dichas)
    }

    @Test
    fun `curvas distintas en hojas con otro origen suenan las dos`() {
        val locutor = LocutorFalso()
        val copiloto = copiloto(locutor, con(ModoCopiloto.COMPLETO))

        copiloto.fijarLibre(hojaRegenerada(960.0, 0.0, posicionM = 920.0))
        copiloto.fijarLibre(hojaRegenerada(960.0, 0.0, posicionM = 921.0))
        // La hoja nueva tiene una derecha a 1020 m absolutos (60 m más allá): otra curva.
        copiloto.fijarLibre(hojaRegenerada(520.0, 500.0, posicionM = 480.0))
        copiloto.fijarLibre(hojaRegenerada(520.0, 500.0, posicionM = 481.0))

        assertEquals(listOf("derecha tres", "derecha tres"), locutor.dichas)
    }

    @Test
    fun `tras recalcular la ruta guiada no repite la nota ya dicha`() {
        val locutor = LocutorFalso()
        val copiloto = copiloto(locutor, con(ModoCopiloto.COMPLETO))
        val guiada = { n: NotasEnCurso -> n.copy(origen = OrigenNotas.GUIADO) }

        val primera = ruta()
        copiloto.alFijar(guiada(hojaRegenerada(960.0, 0.0, posicionM = 920.0)), primera, 920.0, 20.0)
        copiloto.alFijar(guiada(hojaRegenerada(960.0, 0.0, posicionM = 921.0)), primera, 921.0, 20.0)
        assertEquals(1, locutor.dichas.count { it == "derecha tres" })

        // Recálculo: ruta nueva, hoja nueva con otro origen; la curva sigue 38 m por delante.
        val nueva = ruta()
        copiloto.alFijar(guiada(hojaRegenerada(40.0, 922.0, posicionM = 2.0)), nueva, 2.0, 20.0)
        copiloto.alFijar(guiada(hojaRegenerada(40.0, 922.0, posicionM = 3.0)), nueva, 3.0, 20.0)
        assertEquals(1, locutor.dichas.count { it == "derecha tres" })
    }

    @Test
    fun `registra id metros y velocidad de la frase dicha, sin coordenadas`() {
        val locutor = LocutorFalso()
        val registro = mutableListOf<String>()
        val copiloto = copiloto(locutor, con(ModoCopiloto.COMPLETO), registro::add)

        copiloto.fijar(ruta(), 920.0)

        assertEquals(listOf("dice id=r1-maniobra-1-inminente faltan=80m v=72km/h"), registro)
    }

    @Test
    fun `al cerrar vacia lo que habia por sintetizar`() {
        val locutor = LocutorFalso()
        val copiloto = copiloto(locutor, con(ModoCopiloto.COMPLETO))
        copiloto.fijar(ruta(), 600.0)

        copiloto.cerrar()

        assertEquals(emptyList<String>(), locutor.preparadas.last())
    }

    private fun radar(puntoM: Double? = 1000.0) =
        Frase("radar-f1", "radar a quinientos, ochenta", TipoFrase.ALERTA, puntoM)

    private val exceso = Frase("exceso-1", "límite ochenta", TipoFrase.AVISO_VELOCIDAD, null)

    @Test
    fun `en solo alertas dice las alertas aunque callen las notas`() {
        val locutor = LocutorFalso()
        val copiloto = copiloto(locutor, con(ModoCopiloto.ALERTAS_Y_RUTA))

        copiloto.alFijar(notas(920.0), null, null, 20.0, listOf(radar()))

        assertEquals(listOf("radar a quinientos, ochenta"), locutor.dichas)
    }

    @Test
    fun `en silencio no dice las alertas ni las prepara`() {
        val locutor = LocutorFalso()
        val copiloto = copiloto(locutor, con(ModoCopiloto.SILENCIO))

        repeat(3) { copiloto.alFijar(notas(920.0), ruta(), 920.0, 20.0, listOf(radar(), exceso)) }

        assertEquals(emptyList<String>(), locutor.dichas)
        assertTrue(locutor.preparadas.all { it.isEmpty() })
    }

    @Test
    fun `una alerta manda sobre la maniobra y la nota cuando coinciden`() {
        val locutor = LocutorFalso()
        val copiloto = copiloto(locutor, con(ModoCopiloto.COMPLETO))

        val ruta = ruta()

        repeat(4) { copiloto.alFijar(notas(920.0), ruta, 920.0, 20.0, listOf(radar(puntoM = 1000.0))) }

        assertEquals(listOf("radar a quinientos, ochenta", "izquierda", "derecha tres"), locutor.dichas)
    }

    @Test
    fun `el exceso de velocidad se dice una vez aunque llegue en cada fijacion`() {
        val locutor = LocutorFalso()
        val copiloto = copiloto(locutor, con(ModoCopiloto.ALERTAS_Y_RUTA))

        repeat(5) { copiloto.alFijar(null, null, 500.0 + it, 25.0, listOf(exceso)) }

        assertEquals(listOf("límite ochenta"), locutor.dichas)
    }

    @Test
    fun `el exceso va por detras de la maniobra y la nota aunque llegue antes`() {
        val locutor = LocutorFalso()
        val copiloto = copiloto(locutor, con(ModoCopiloto.COMPLETO))
        val ruta = ruta()

        repeat(6) { copiloto.alFijar(notas(920.0), ruta, 920.0, 20.0, listOf(exceso)) }

        assertEquals(listOf("izquierda", "derecha tres", "límite ochenta"), locutor.dichas)
    }

    @Test
    fun `el exceso espera si una nota queda a menos de 8 s aunque aun no este activa`() {
        val locutor = LocutorFalso()
        val copiloto = copiloto(locutor, con(ModoCopiloto.COMPLETO))

        // A 840 m la curva (960 m) queda a 6 s: el exceso espera.
        copiloto.alFijar(notas(840.0), ruta(), 840.0, 20.0, listOf(exceso))

        assertTrue("límite ochenta" !in locutor.dichas)
    }

    @Test
    fun `el exceso suena enseguida si nada queda a menos de 8 s`() {
        val locutor = LocutorFalso()
        val copiloto = copiloto(locutor, con(ModoCopiloto.COMPLETO))

        copiloto.alFijar(notas(600.0), ruta(), 600.0, 20.0, listOf(exceso))

        assertEquals(listOf("límite ochenta"), locutor.dichas)
    }

    @Test
    fun `el exceso y la media del tramo suenan en solo alertas`() {
        val locutor = LocutorFalso()
        val copiloto = copiloto(locutor, con(ModoCopiloto.ALERTAS_Y_RUTA))
        val media = Frase("tramo-media-t-1", "media alta", TipoFrase.AVISO_VELOCIDAD, null)

        repeat(4) { copiloto.alFijar(null, null, null, 25.0, listOf(media, exceso)) }

        assertEquals(setOf("media alta", "límite ochenta"), locutor.dichas.toSet())
        assertEquals(2, locutor.dichas.size)
    }

    @Test
    fun `un fijo del sentido contrario no se dice aunque sea candidata`() {
        val locutor = LocutorFalso()
        val copiloto = copiloto(locutor, con(ModoCopiloto.COMPLETO))
        val contra = Frase("radar-f1-contra", "radar, sentido contrario", TipoFrase.ALERTA, 1000.0)

        repeat(3) { copiloto.alFijar(notas(920.0), null, null, 20.0, listOf(contra)) }

        assertEquals(listOf("derecha tres"), locutor.dichas)
    }

    @Test
    fun `recalculando solo se dice si la salida dura mas de 5 s y una vez por episodio`() {
        val locutor = LocutorFalso()
        val copiloto = copiloto(locutor, con(ModoCopiloto.ALERTAS_Y_RUTA))

        copiloto.alRecalcular(true, 0L)
        copiloto.alRecalcular(true, 5_000L)
        copiloto.alFijar(null, null, null, 20.0)
        assertEquals(emptyList<String>(), locutor.dichas)

        copiloto.alRecalcular(true, 5_001L)
        copiloto.alFijar(null, null, null, 20.0)
        assertEquals(listOf("recalculando"), locutor.dichas)

        copiloto.alRecalcular(true, 9_000L)
        copiloto.alFijar(null, null, null, 20.0)
        assertEquals(listOf("recalculando"), locutor.dichas)

        // Un recálculo corto no habla; uno largo nuevo sí.
        copiloto.alRecalcular(false, 10_000L)
        copiloto.alRecalcular(true, 20_000L)
        copiloto.alRecalcular(false, 22_000L)
        copiloto.alFijar(null, null, null, 20.0)
        assertEquals(listOf("recalculando"), locutor.dichas)
        copiloto.alRecalcular(true, 30_000L)
        copiloto.alRecalcular(true, 36_000L)
        copiloto.alFijar(null, null, null, 20.0)
        assertEquals(listOf("recalculando", "recalculando"), locutor.dichas)
    }

    @Test
    fun `en silencio recalculando tampoco se dice`() {
        val locutor = LocutorFalso()
        val copiloto = copiloto(locutor, con(ModoCopiloto.SILENCIO))

        copiloto.alRecalcular(true, 0L)
        copiloto.alRecalcular(true, 6_000L)
        copiloto.alFijar(null, null, null, 20.0)

        assertEquals(emptyList<String>(), locutor.dichas)
    }

    @Test
    fun `una alerta ya dicha no se repite y una nueva sin notas en libre suena igual`() {
        val locutor = LocutorFalso()
        val copiloto = copiloto(locutor, con(ModoCopiloto.ALERTAS_Y_RUTA))

        // Libre sin notas ni ruta: el eje arranca en 0 y el radar queda a 300 m.
        copiloto.alFijar(null, null, null, 20.0, listOf(radar(puntoM = 300.0)))
        copiloto.alFijar(null, null, null, 20.0, listOf(radar(puntoM = 280.0)))

        assertEquals(listOf("radar a quinientos, ochenta"), locutor.dichas)
    }

    @Test
    fun `una alerta que ya no llega a tiempo se descarta`() {
        val locutor = LocutorFalso()
        val copiloto = copiloto(locutor, con(ModoCopiloto.ALERTAS_Y_RUTA))

        // A 20 m/s quedan 10 m (0,5 s) y la frase dura 1 s: llegaría tarde.
        copiloto.alFijar(null, null, 990.0, 20.0, listOf(radar(puntoM = 1000.0)))

        assertEquals(emptyList<String>(), locutor.dichas)
    }

    @Test
    fun `sin alertas ni posicion no hace nada`() {
        val locutor = LocutorFalso()
        val copiloto = copiloto(locutor, con(ModoCopiloto.COMPLETO))

        copiloto.alFijar(null, null, null, 20.0)

        assertEquals(emptyList<String>(), locutor.dichas)
        assertEquals(emptyList<VozCopiloto>(), locutor.vocesUsadas)
    }

    private companion object {
        const val METROS_POR_GRADO_LON = 85_500.0
    }

    @Test
    fun `una parada alcanzada se dice una vez, con prioridad, y no caduca por distancia`() {
        val locutor = LocutorFalso()
        val c = copiloto(locutor, con(ModoCopiloto.ALERTAS_Y_RUTA))
        c.anunciarParada(1, "parada alcanzada, siguiente cruce, izquierda")

        c.fijar(ruta(), 100.0)
        c.fijar(ruta(), 140.0)

        assertEquals(listOf("parada alcanzada, siguiente cruce, izquierda"), locutor.dichas)
    }

    @Test
    fun `una parada alcanzada espera a que el altavoz quede libre`() {
        val locutor = LocutorFalso()
        val c = copiloto(locutor, con(ModoCopiloto.ALERTAS_Y_RUTA))
        locutor.estaHablando.value = true
        c.anunciarParada(1, "parada alcanzada")
        c.fijar(ruta(), 100.0)
        assertTrue(locutor.dichas.isEmpty())

        locutor.estaHablando.value = false
        c.fijar(ruta(), 120.0)

        assertEquals(listOf("parada alcanzada"), locutor.dichas)
    }

    @Test
    fun `en silencio la parada alcanzada no se dice nunca`() {
        val locutor = LocutorFalso()
        val c = copiloto(locutor, con(ModoCopiloto.SILENCIO))
        c.anunciarParada(1, "parada alcanzada")

        repeat(30) { c.fijar(ruta(), 100.0 + it) }

        assertTrue(locutor.dichas.isEmpty())
    }

    private val delta = Frase("crono:t:1:sector:1", "menos dos décimas", TipoFrase.CRONO, null)

    @Test
    fun `el delta del cronometro solo suena en modo completo`() {
        val parciales =
            listOf(
                ModoCopiloto.SILENCIO,
                ModoCopiloto.SOLO_ALERTAS,
                ModoCopiloto.SOLO_NOTAS,
                ModoCopiloto.SOLO_RUTA,
                ModoCopiloto.ALERTAS_Y_RUTA,
                ModoCopiloto.de(CanalVoz.ALERTAS, CanalVoz.NOTAS),
                ModoCopiloto.de(CanalVoz.NOTAS, CanalVoz.RUTA),
            )
        for (modo in parciales) {
            val locutor = LocutorFalso()
            val c = copiloto(locutor, con(modo))
            c.anunciarCrono(delta)
            repeat(20) { c.fijar(null, 100.0 + it) }
            assertEquals("modo $modo", emptyList<String>(), locutor.dichas)
        }

        val locutor = LocutorFalso()
        val c = copiloto(locutor, con(ModoCopiloto.COMPLETO))
        c.anunciarCrono(delta)
        repeat(3) { c.fijar(null, 100.0 + it) }

        assertEquals(listOf("menos dos décimas"), locutor.dichas)
    }

    @Test
    fun `sin notas ni ruta el delta se dice igualmente, una sola vez`() {
        val locutor = LocutorFalso()
        val c = copiloto(locutor, con(ModoCopiloto.COMPLETO))
        c.anunciarCrono(delta)

        repeat(3) { c.alFijar(null, null, null, 20.0) }

        assertEquals(listOf("menos dos décimas"), locutor.dichas)
    }

    // ---- Interruptores de avisos por familia y velocidad de habla

    private val incidencia = Frase("incidencia-i1", "obras a quinientos", TipoFrase.ALERTA, 1000.0)
    private val media = Frase("tramo-media-t-1", "media alta", TipoFrase.AVISO_VELOCIDAD, null)

    private fun diceCon(
        ajustes: AjustesConduccion,
        vararg alertas: Frase,
    ): Set<String> {
        val locutor = LocutorFalso()
        val copiloto = copiloto(locutor, ajustes)
        repeat(6) { copiloto.alFijar(null, null, 500.0 + it, 20.0, alertas.toList()) }
        return locutor.dichas.toSet()
    }

    private val todasLasAlertas = arrayOf(radar(), incidencia, exceso, media)
    private val textoRadar = "radar a quinientos, ochenta"

    @Test
    fun `con todos los avisos encendidos se dicen las tres familias`() {
        val dichas = diceCon(con(ModoCopiloto.COMPLETO), *todasLasAlertas)

        assertEquals(setOf(textoRadar, "obras a quinientos", "límite ochenta", "media alta"), dichas)
    }

    @Test
    fun `sin radares solo se callan los radares`() {
        val dichas = diceCon(con(ModoCopiloto.COMPLETO).copy(avisarRadares = false), *todasLasAlertas)

        assertEquals(setOf("obras a quinientos", "límite ochenta", "media alta"), dichas)
    }

    @Test
    fun `sin incidencias solo se callan las incidencias`() {
        val dichas = diceCon(con(ModoCopiloto.COMPLETO).copy(avisarIncidencias = false), *todasLasAlertas)

        assertEquals(setOf(textoRadar, "límite ochenta", "media alta"), dichas)
    }

    @Test
    fun `sin velocidad se callan el exceso y la media del tramo y nada mas`() {
        val dichas = diceCon(con(ModoCopiloto.COMPLETO).copy(avisarVelocidad = false), *todasLasAlertas)

        assertEquals(setOf(textoRadar, "obras a quinientos"), dichas)
    }

    @Test
    fun `con las tres familias apagadas siguen las notas y las maniobras`() {
        val locutor = LocutorFalso()
        val apagado =
            con(ModoCopiloto.COMPLETO).copy(avisarRadares = false, avisarIncidencias = false, avisarVelocidad = false)
        val copiloto = copiloto(locutor, apagado)
        val ruta = ruta()

        repeat(6) { copiloto.alFijar(notas(920.0), ruta, 920.0, 20.0, todasLasAlertas.toList()) }

        assertEquals(listOf("izquierda", "derecha tres"), locutor.dichas)
    }

    @Test
    fun `apagar una familia vale en la siguiente fijacion`() {
        val locutor = LocutorFalso()
        val ajustes = MutableStateFlow(con(ModoCopiloto.COMPLETO))
        val copiloto = CopilotoVoz(locutor, ajustes)
        val trabajo = Job()
        CoroutineScope(Dispatchers.Unconfined + trabajo).launch { copiloto.seguirAjustes() }

        ajustes.value = ajustes.value.copy(avisarVelocidad = false)
        copiloto.alFijar(null, null, 500.0, 20.0, listOf(exceso))
        ajustes.value = ajustes.value.copy(avisarVelocidad = true)
        copiloto.alFijar(null, null, 501.0, 20.0, listOf(exceso))
        trabajo.cancel()

        assertEquals(listOf("límite ochenta"), locutor.dichas)
    }

    @Test
    fun `la velocidad de habla llega al locutor una sola vez y su cambio regenera lo preparado`() {
        val locutor = LocutorFalso()
        val ajustes = MutableStateFlow(con(ModoCopiloto.COMPLETO))
        val copiloto = CopilotoVoz(locutor, ajustes)
        val trabajo = Job()
        CoroutineScope(Dispatchers.Unconfined + trabajo).launch { copiloto.seguirAjustes() }
        val ruta = ruta()

        copiloto.fijar(ruta, 700.0)
        copiloto.fijar(ruta, 701.0)
        val antes = locutor.preparadas.size
        ajustes.value = ajustes.value.copy(velocidadHabla = VelocidadHabla.RAPIDA)
        copiloto.fijar(ruta, 702.0)
        copiloto.fijar(ruta, 703.0)
        trabajo.cancel()

        assertEquals(listOf(VelocidadHabla.NORMAL, VelocidadHabla.RAPIDA), locutor.velocidades)
        // Mismos textos, pero el locutor los vuelve a recibir tras el cambio: tiene que sintetizarlos a otra velocidad.
        assertEquals(antes + 1, locutor.preparadas.size)
        assertEquals(locutor.preparadas[antes - 1], locutor.preparadas[antes])
    }
}

/**
 * Qué indicaciones se dicen según `avisarCruces`, `avisarSalidasAutopista` y `avisarRotondas`: los avisos «cruce» y
 * «rotonda» de la hoja y las maniobras de rotonda y de salida de autopista; girar en un cruce de la ruta no se calla
 * nunca. Todo a 20 m/s desde 920 m (la curva, los avisos y las maniobras están activos a la vez).
 */
class CopilotoVozIndicacionesTest {
    private val curva = ElementoHoja.DeNota(Nota(960.0, 990.0, Direccion.DERECHA, grado = 3))
    private val hoja =
        HojaNotas(
            listOf(
                ElementoHoja.DeAviso(Aviso(940.0, TipoAviso.CRUCE)),
                ElementoHoja.DeAviso(Aviso(950.0, TipoAviso.ROTONDA)),
                curva,
            ),
        )

    private fun maniobra(
        tipo: TipoManiobra,
        salidaRotonda: Int? = null,
    ) = Maniobra(tipo, "x", emptyList(), 0, 0, 100.0, 10.0, salidaRotonda)

    private val maniobras =
        listOf(
            maniobra(TipoManiobra.SALIDA),
            maniobra(TipoManiobra.ROTONDA_ENTRADA, salidaRotonda = 2),
            maniobra(TipoManiobra.SALIDA_AUTOVIA_DERECHA),
            maniobra(TipoManiobra.IZQUIERDA),
        )
    private val posiciones = listOf(0.0, 1000.0, 1010.0, 1020.0)

    private val avisoCruce = "cruce"
    private val avisoRotonda = "rotonda"
    private val maniobraRotonda = "rotonda, segunda salida"
    private val maniobraSalida = "salida"
    private val giroConCruce = "cruce, izquierda" // con `avisarCruces` activado
    private val giro = "izquierda" // con `avisarCruces` desactivado (el valor por defecto): sin la palabra «cruce»
    private val nota = "derecha tres"

    private fun dicho(ajustes: AjustesConduccion): Set<String> {
        val locutor = LocutorFalso()
        val copiloto = CopilotoVoz(locutor, flowOf(ajustes)).also { runBlocking { it.seguirAjustes() } }
        val ruta = RutaVoz(AvisosManiobra(maniobras, posiciones), posiciones)
        repeat(12) {
            copiloto.alFijar(NotasEnCurso(hoja, 920.0, 20.0, OrigenNotas.GUIADO), ruta, 920.0, 20.0)
        }
        return locutor.dichas.toSet()
    }

    private fun con(
        cruces: Boolean = true,
        salidas: Boolean = true,
        rotondas: Boolean = true,
    ) = AjustesConduccion(
        modoCopiloto = ModoCopiloto.COMPLETO,
        voz = VozCopiloto.DAVEFX,
        avisarCruces = cruces,
        avisarSalidasAutopista = salidas,
        avisarRotondas = rotondas,
    )

    private val todo = setOf(avisoCruce, avisoRotonda, maniobraRotonda, maniobraSalida, giroConCruce, nota)

    @Test
    fun `con todo activo se dice todo`() {
        assertEquals(todo, dicho(con()))
    }

    @Test
    fun `sin cruces solo se calla el aviso de cruce y el giro de la ruta se dice`() {
        assertEquals(todo - avisoCruce - giroConCruce + giro, dicho(con(cruces = false)))
        assertTrue(giro in dicho(con(cruces = false)))
    }

    @Test
    fun `con cruces activados el giro dice cruce y sin ellos no`() {
        val activados = dicho(con(cruces = true))
        assertTrue(giroConCruce in activados)
        assertTrue(giro !in activados)

        val desactivados = dicho(con(cruces = false))
        assertTrue(giro in desactivados)
        assertTrue(giroConCruce !in desactivados)
    }

    @Test
    fun `sin salidas de autopista solo se calla la maniobra de salida`() {
        assertEquals(todo - maniobraSalida, dicho(con(salidas = false)))
    }

    @Test
    fun `sin rotondas se callan el aviso y la maniobra de rotonda`() {
        assertEquals(todo - avisoRotonda - maniobraRotonda, dicho(con(rotondas = false)))
    }

    @Test
    fun `con todo desactivado queda la curva y el giro`() {
        assertEquals(setOf(nota, giro), dicho(con(cruces = false, salidas = false, rotondas = false)))
    }

    @Test
    fun `lo desactivado tampoco se prepara por adelantado`() {
        val locutor = LocutorFalso()
        val ajustes = con(cruces = false, salidas = false, rotondas = false)
        val copiloto = CopilotoVoz(locutor, flowOf(ajustes)).also { runBlocking { it.seguirAjustes() } }
        val ruta = RutaVoz(AvisosManiobra(maniobras, posiciones), posiciones)
        copiloto.alFijar(NotasEnCurso(hoja, 600.0, 20.0, OrigenNotas.GUIADO), ruta, 600.0, 20.0)
        val preparadas = locutor.preparadas.last().toSet()
        // Solo la curva, el giro y los textos de preaviso del giro (lo callado, ni sus preavisos, no se prepara).
        val preavisosDelGiro = listOf("cien", "doscientos", "trescientos").map { "a $it, $giro" }
        assertEquals(setOf(nota, giro) + preavisosDelGiro, preparadas)
    }

    @Test
    fun `cambiar un interruptor vale en la siguiente fijacion`() {
        val locutor = LocutorFalso()
        val ajustes = MutableStateFlow(con())
        val copiloto = CopilotoVoz(locutor, ajustes)
        val trabajo = Job()
        CoroutineScope(Dispatchers.Unconfined + trabajo).launch { copiloto.seguirAjustes() }
        ajustes.value = con(rotondas = false)
        val ruta = RutaVoz(AvisosManiobra(maniobras, posiciones), posiciones)
        repeat(12) {
            copiloto.alFijar(NotasEnCurso(hoja, 920.0, 20.0, OrigenNotas.GUIADO), ruta, 920.0, 20.0)
        }
        trabajo.cancel()
        assertEquals(todo - avisoRotonda - maniobraRotonda, locutor.dichas.toSet())
    }
}

/** Llamadas encadenadas, espera, confianza de posición (pausa, re-sincronización, relectura) y simplificado. */
class CopilotoVozLlamadasTest {
    private fun nota(
        posicionM: Double,
        direccion: Direccion = Direccion.IZQUIERDA,
        grado: Int = 3,
        unida: Boolean = false,
    ) = ElementoHoja.DeNota(Nota(posicionM, posicionM + 20.0, direccion, grado = grado, unidaConSiguiente = unida))

    private fun enCurso(
        elementos: List<ElementoHoja>,
        posicionM: Double,
    ) = NotasEnCurso(HojaNotas(elementos), posicionM, 20.0, OrigenNotas.GUIADO)

    private fun copiloto(
        locutor: LocutorFalso,
        ajustes: AjustesConduccion = AjustesConduccion(modoCopiloto = ModoCopiloto.COMPLETO, voz = VozCopiloto.DAVEFX),
    ) = CopilotoVoz(locutor, flowOf(ajustes)).also { runBlocking { it.seguirAjustes() } }

    private fun CopilotoVoz.fijar(
        elementos: List<ElementoHoja>,
        posicionM: Double,
        vMs: Double = 20.0,
        precisionM: Double? = null,
    ) = alFijar(
        enCurso(elementos, posicionM).copy(vMs = vMs),
        null,
        null,
        vMs,
        calidad = precisionM?.let { CalidadPosicion(it, null, ++tiempoMs * 1_000L) },
    )

    private var tiempoMs = 0L

    @Test
    fun `una cadena se canta en una sola frase y sus notas no se repiten`() {
        val locutor = LocutorFalso()
        val copiloto = copiloto(locutor)
        val hoja = listOf(nota(400.0, unida = true), nota(440.0, Direccion.DERECHA, grado = 4))

        listOf(300.0, 301.0, 330.0, 360.0).forEach { copiloto.fijar(hoja, it) }

        assertEquals(listOf("izquierda tres y derecha cuatro"), locutor.dichas)
    }

    @Test
    fun `la siguiente llamada espera a entrar en la ultima nota de la anterior`() {
        val locutor = LocutorFalso()
        val copiloto = copiloto(locutor)
        val hoja = listOf(nota(400.0), nota(500.0, Direccion.DERECHA, grado = 4))

        copiloto.fijar(hoja, 300.0)
        assertEquals(listOf("izquierda tres"), locutor.dichas)

        // La derecha ya está activa (a 115 m) pero aún no se ha entrado en la izquierda y queda fuera del margen
        // (v · T_nivel = 100 m a 20 m/s con anticipación normal).
        copiloto.fijar(hoja, 385.0)
        copiloto.fijar(hoja, 395.0)
        assertEquals(listOf("izquierda tres"), locutor.dichas)

        copiloto.fijar(hoja, 405.0)
        assertEquals(listOf("izquierda tres", "derecha cuatro"), locutor.dichas)
    }

    @Test
    fun `con mala precision pausa las notas pero las maniobras siguen`() {
        val locutor = LocutorFalso()
        val copiloto = copiloto(locutor)
        val hoja = HojaNotas(listOf(nota(960.0, Direccion.DERECHA)))
        val maniobra = Maniobra(TipoManiobra.IZQUIERDA, "izquierda", emptyList(), 0, 0, 100.0, 10.0, null)
        val salida = Maniobra(TipoManiobra.SALIDA, "salida", emptyList(), 0, 0, 100.0, 10.0, null)
        val ruta = RutaVoz(AvisosManiobra(listOf(salida, maniobra), listOf(0.0, 1000.0)), listOf(0.0, 1000.0))
        val mala = CalidadPosicion(precisionM = 80.0, lateralM = null, tMs = 1_000L)

        repeat(
            3,
        ) { copiloto.alFijar(NotasEnCurso(hoja, 920.0, 20.0, OrigenNotas.GUIADO), ruta, 920.0, 20.0, calidad = mala) }

        assertEquals(listOf("izquierda"), locutor.dichas)
        assertTrue(copiloto.notasEnPausa.value)
    }

    @Test
    fun `al recuperar la posicion no canta las notas que quedaron atras y sigue con la siguiente`() {
        val locutor = LocutorFalso()
        val copiloto = copiloto(locutor)
        val hoja = listOf(nota(400.0), nota(700.0, Direccion.DERECHA, grado = 4))

        copiloto.fijar(hoja, 100.0, precisionM = 80.0)
        assertTrue(copiloto.notasEnPausa.value)
        // Salta a 650 m (túnel, GPS perdido): tres buenas seguidas para volver.
        copiloto.fijar(hoja, 650.0, precisionM = 5.0)
        copiloto.fijar(hoja, 651.0, precisionM = 5.0)
        assertEquals(emptyList<String>(), locutor.dichas)
        copiloto.fijar(hoja, 652.0, precisionM = 5.0)
        repeat(3) { copiloto.fijar(hoja, 653.0 + it, precisionM = 5.0) }

        assertEquals(listOf("derecha cuatro"), locutor.dichas)
        assertEquals(false, copiloto.notasEnPausa.value)
    }

    @Test
    fun `releeria la siguiente nota que se descarto sin sonar, una sola vez`() {
        val locutor = LocutorFalso()
        val copiloto = copiloto(locutor)
        val hoja = listOf(nota(400.0))

        // A 5 m y 20 m/s ya no cabe la frase (1 s): se descarta sin cantarla.
        copiloto.fijar(hoja, 395.0)
        assertEquals(emptyList<String>(), locutor.dichas)
        copiloto.fijar(hoja, 396.0, vMs = 0.0, precisionM = 80.0)
        repeat(4) { copiloto.fijar(hoja, 396.5, vMs = 0.0, precisionM = 5.0) }

        assertEquals(listOf("izquierda tres"), locutor.dichas)
    }

    @Test
    fun `no relee la nota que ya sono antes de la pausa`() {
        val locutor = LocutorFalso()
        val copiloto = copiloto(locutor)
        val hoja = listOf(nota(400.0))

        copiloto.fijar(hoja, 300.0)
        assertEquals(listOf("izquierda tres"), locutor.dichas)
        copiloto.fijar(hoja, 330.0, precisionM = 80.0)
        repeat(4) { copiloto.fijar(hoja, 340.0, precisionM = 5.0) }

        assertEquals(listOf("izquierda tres"), locutor.dichas)
    }

    @Test
    fun `el modo simplificado solo canta grados 1 a 3`() {
        val locutor = LocutorFalso()
        val suave = nota(400.0, grado = 5)
        val cerrada = nota(450.0, Direccion.DERECHA, grado = 2)
        val ajustes =
            AjustesConduccion(modoCopiloto = ModoCopiloto.COMPLETO, voz = VozCopiloto.DAVEFX, notasSimplificadas = true)
        val copiloto = copiloto(locutor, ajustes)

        listOf(340.0, 341.0, 380.0, 420.0).forEach { copiloto.fijar(listOf(suave, cerrada), it) }

        assertEquals(listOf(cerrada.frase(true)), locutor.dichas)
    }
}

/**
 * Qué suena con cada combinación de canales (Alertas, Notas, Ruta): lo que no toca no suena, tampoco dentro de la frase
 * de una curva. La hoja trae un semáforo (Alertas), la rotonda con salida y otra sin ella, y una curva con un resalto y
 * un stop unidos y «sobre rasante»; la ruta, un giro. Todo a 20 m/s desde 920 m.
 */
class CopilotoVozCanalesTest {
    private val semaforo = "semáforo"
    private val rotondaConSalida = "rotonda, tercera salida"
    private val rotondaSola = "rotonda"
    private val curvaSola = "derecha tres sobre rasante"
    private val resalto = "cuidado, resalto"
    private val stop = "stop"
    private val curvaCompleta = "cuidado, resalto, stop, derecha tres sobre rasante"
    private val giro = "izquierda"

    private val hoja =
        HojaNotas(
            listOf(
                ElementoHoja.DeAviso(Aviso(940.0, TipoAviso.SEMAFORO)),
                ElementoHoja.DeAviso(Aviso(945.0, TipoAviso.ROTONDA, salidaRotonda = 3)),
                ElementoHoja.DeAviso(Aviso(950.0, TipoAviso.ROTONDA)),
                ElementoHoja.DeNota(
                    Nota(960.0, 990.0, Direccion.DERECHA, grado = 3),
                    avisosUnidos = listOf(Aviso(955.0, TipoAviso.BACHE), Aviso(957.0, TipoAviso.STOP)),
                    sobreRasante = Aviso(970.0, TipoAviso.RASANTE),
                ),
            ),
        )
    private val salida = Maniobra(TipoManiobra.SALIDA, "salida", emptyList(), 0, 0, 100.0, 10.0, null)
    private val maniobra = Maniobra(TipoManiobra.IZQUIERDA, "izquierda", emptyList(), 0, 0, 100.0, 10.0, null)

    private fun dicho(
        modo: ModoCopiloto,
        origen: OrigenNotas,
    ): Set<String> {
        val locutor = LocutorFalso()
        val ajustes = AjustesConduccion(modoCopiloto = modo, voz = VozCopiloto.DAVEFX)
        val copiloto = CopilotoVoz(locutor, flowOf(ajustes)).also { runBlocking { it.seguirAjustes() } }
        val guiada = origen == OrigenNotas.GUIADO
        val posiciones = listOf(0.0, 1000.0)
        val ruta = if (guiada) RutaVoz(AvisosManiobra(listOf(salida, maniobra), posiciones), posiciones) else null
        repeat(15) {
            copiloto.alFijar(NotasEnCurso(hoja, 920.0, 20.0, origen), ruta, if (guiada) 920.0 else null, 20.0)
        }
        return locutor.dichas.toSet()
    }

    private fun guiado(vararg canales: CanalVoz) = dicho(ModoCopiloto.de(*canales), OrigenNotas.GUIADO)

    @Test
    fun `con solo Notas suena la hoja de curvas y la rotonda sin salida, nada de la ruta ni de las alertas`() {
        assertEquals(setOf(rotondaSola, curvaSola), guiado(CanalVoz.NOTAS))
    }

    @Test
    fun `con solo Alertas suenan los avisos de carretera, tambien los pegados a la curva y sueltos, y no la curva`() {
        assertEquals(setOf(semaforo, resalto, stop), guiado(CanalVoz.ALERTAS))
    }

    @Test
    fun `con solo Ruta suena la maniobra y no la rotonda de la hoja`() {
        assertEquals(setOf(giro), guiado(CanalVoz.RUTA))
    }

    @Test
    fun `con Notas y Alertas la curva lleva los avisos de carretera y no suena la ruta`() {
        assertEquals(setOf(semaforo, rotondaSola, curvaCompleta), guiado(CanalVoz.NOTAS, CanalVoz.ALERTAS))
    }

    @Test
    fun `con Notas y Ruta la curva va sin avisos de carretera y la rotonda guiada suena una vez, no la de la hoja`() {
        assertEquals(setOf(rotondaSola, curvaSola, giro), guiado(CanalVoz.NOTAS, CanalVoz.RUTA))
    }

    @Test
    fun `con Alertas y Ruta no suena ninguna curva`() {
        assertEquals(setOf(semaforo, resalto, stop, giro), guiado(CanalVoz.ALERTAS, CanalVoz.RUTA))
    }

    @Test
    fun `con los tres canales suena todo y en silencio nada`() {
        assertEquals(
            setOf(semaforo, rotondaSola, curvaCompleta, giro),
            guiado(CanalVoz.ALERTAS, CanalVoz.NOTAS, CanalVoz.RUTA),
        )
        assertEquals(emptySet<String>(), guiado())
    }

    @Test
    fun `en conduccion libre la rotonda con salida de la hoja es de Notas`() {
        assertEquals(
            setOf(rotondaConSalida, rotondaSola, curvaSola),
            dicho(ModoCopiloto.SOLO_NOTAS, OrigenNotas.LIBRE),
        )
        assertEquals(emptySet<String>(), dicho(ModoCopiloto.SOLO_RUTA, OrigenNotas.LIBRE))
        assertEquals(setOf(semaforo, resalto, stop), dicho(ModoCopiloto.SOLO_ALERTAS, OrigenNotas.LIBRE))
    }

    @Test
    fun `lo que no suena tampoco se prepara por adelantado`() {
        val locutor = LocutorFalso()
        val ajustes = AjustesConduccion(modoCopiloto = ModoCopiloto.SOLO_NOTAS, voz = VozCopiloto.DAVEFX)
        val copiloto = CopilotoVoz(locutor, flowOf(ajustes)).also { runBlocking { it.seguirAjustes() } }
        copiloto.alFijar(NotasEnCurso(hoja, 600.0, 20.0, OrigenNotas.GUIADO), null, 600.0, 20.0)
        assertEquals(setOf(rotondaSola, curvaSola), locutor.preparadas.last().toSet())
    }
}

/** El aviso largo del radar (~30 s antes): canal Alertas, ajuste de radares y una sola vez por radar. */
class CopilotoVozRadarTest {
    private val hoja = HojaNotas(emptyList())

    private fun radar(texto: String) = Frase("radar-r1", texto, TipoFrase.ALERTA, 1000.0)

    private fun dicho(
        ajustes: AjustesConduccion,
        fijaciones: List<Pair<Double, String>>,
    ): List<String> {
        val locutor = LocutorFalso()
        val copiloto = CopilotoVoz(locutor, flowOf(ajustes)).also { runBlocking { it.seguirAjustes() } }
        for ((posicionM, texto) in fijaciones) {
            val notas = NotasEnCurso(hoja, posicionM, 33.3, OrigenNotas.GUIADO)
            copiloto.alFijar(notas, null, posicionM, 33.3, listOf(radar(texto)))
        }
        return locutor.dichas
    }

    private fun con(
        modo: ModoCopiloto,
        radares: Boolean = true,
    ) = AjustesConduccion(modoCopiloto = modo, voz = VozCopiloto.DAVEFX, avisarRadares = radares)

    // A 120 km/h el aviso largo sale a 1000 m; el texto cambia con la distancia pero el id no.
    private val pasadas =
        listOf(
            0.0 to "radar a mil, ochenta",
            100.0 to "radar a novecientos, ochenta",
            400.0 to "radar a seiscientos, ochenta",
        )

    @Test
    fun `el aviso largo del radar suena una sola vez aunque cambie la distancia`() {
        assertEquals(listOf("radar a mil, ochenta"), dicho(con(ModoCopiloto.SOLO_ALERTAS), pasadas))
        assertEquals(listOf("radar a mil, ochenta"), dicho(con(ModoCopiloto.COMPLETO), pasadas))
    }

    @Test
    fun `con Alertas apagado el radar no suena`() {
        assertEquals(emptyList<String>(), dicho(con(ModoCopiloto.de(CanalVoz.NOTAS, CanalVoz.RUTA)), pasadas))
        assertEquals(emptyList<String>(), dicho(con(ModoCopiloto.SILENCIO), pasadas))
    }

    @Test
    fun `con el ajuste de radares apagado el radar no suena`() {
        assertEquals(emptyList<String>(), dicho(con(ModoCopiloto.COMPLETO, radares = false), pasadas))
    }
}
