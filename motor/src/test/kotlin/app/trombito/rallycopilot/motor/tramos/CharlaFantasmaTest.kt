package app.trombito.rallycopilot.motor.tramos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class CharlaFantasmaTest {
    private fun charla(
        semilla: Int = 1,
        rellenoM: Double = 3_000.0,
    ) = CharlaFantasma(Random(semilla), rellenoM = rellenoM)

    /** Una situación en marcha con récord y media; por defecto el jugador va 1 s por delante de los dos. */
    @Suppress("LongParameterList") // fixture: cada campo de SituacionCharla con su valor por defecto
    private fun situacion(
        tiempoMs: Long = 10_000L,
        recorridoM: Double = 100.0,
        deltaRecordMs: Long? = -1_000L,
        deltaMediaMs: Long? = -1_000L,
        sectores: Int = 0,
        enMarcha: Boolean = true,
        meta: Boolean = false,
        hayMedia: Boolean = true,
        clave: String = "t1",
    ) = SituacionCharla(
        clave = clave,
        enMarcha = enMarcha,
        tiempoMs = tiempoMs,
        recorridoM = recorridoM,
        hayRecord = true,
        hayMedia = hayMedia,
        deltaRecordMs = deltaRecordMs,
        deltaMediaMs = deltaMediaMs,
        sectoresCerrados = sectores,
        meta = meta,
    )

    @Test
    fun `sin eventos no habla nadie`() {
        val c = charla()
        val a = situacion()
        assertNull(c.decidir(null, a))
        assertNull(c.decidir(a, situacion(tiempoMs = 11_000L, recorridoM = 120.0)))
    }

    @Test
    fun `al dar la salida habla el record`() {
        val c = charla()
        val lista = situacion(tiempoMs = 0L, recorridoM = 0.0, enMarcha = false)
        val ya = situacion(tiempoMs = 0L, recorridoM = 0.0)
        assertNull(c.decidir(null, lista))
        val dicha = c.decidir(lista, ya)
        assertNotNull(dicha)
        assertEquals(QuienHabla.RECORD, dicha?.quien)
        assertEquals(MotivoCharla.SALIDA, dicha?.motivo)
        assertTrue(dicha!!.texto in FrasesCharla.de(QuienHabla.RECORD, MotivoCharla.SALIDA, false))
    }

    @Test
    fun `solo con media habla la media en la salida`() {
        val c = charla()
        val sinRecord = situacion(enMarcha = false).copy(hayRecord = false, deltaRecordMs = null)
        c.decidir(null, sinRecord)
        val dicha = c.decidir(sinRecord, sinRecord.copy(enMarcha = true))
        assertEquals(QuienHabla.MEDIA, dicha?.quien)
    }

    /** Solo el fantasma de un amigo (la celda de la rejilla): sin récord ni media. */
    private fun conAmigo(
        tiempoMs: Long = 10_000L,
        deltaAmigoMs: Long? = -1_000L,
        enMarcha: Boolean = true,
        meta: Boolean = false,
    ) = SituacionCharla(
        clave = "celda-1",
        enMarcha = enMarcha,
        tiempoMs = tiempoMs,
        recorridoM = tiempoMs / 100.0,
        hayRecord = false,
        hayMedia = false,
        deltaRecordMs = null,
        deltaMediaMs = null,
        meta = meta,
        hayAmigo = true,
        deltaAmigoMs = deltaAmigoMs,
    )

    @Test
    fun `el amigo habla solo en la salida con sus frases`() {
        val c = charla()
        val lista = conAmigo(tiempoMs = 0L, enMarcha = false)
        c.decidir(null, lista)
        val dicha = c.decidir(lista, conAmigo(tiempoMs = 0L))
        assertEquals(QuienHabla.AMIGO, dicha?.quien)
        assertEquals(MotivoCharla.SALIDA, dicha?.motivo)
        assertTrue(dicha!!.texto in FrasesCharla.de(QuienHabla.AMIGO, MotivoCharla.SALIDA, false))
    }

    @Test
    fun `el amigo respeta el ritmo y vacila al pasarte y en la meta`() {
        val c = charla()
        val delante = conAmigo(deltaAmigoMs = -800L)
        c.decidir(null, delante)
        // Pasados 20 s sin hablar el amigo puede volver a hacerlo: al cruzar su delta, te adelanta.
        val detras = conAmigo(tiempoMs = 30_000L, deltaAmigoMs = 600L)
        assertNull(c.decidir(delante, conAmigo(tiempoMs = 11_000L, deltaAmigoMs = -800L)))
        val adelanta = c.decidir(delante, detras)
        assertEquals(MotivoCharla.TE_ADELANTA, adelanta?.motivo)
        assertTrue(adelanta!!.texto in FrasesCharla.de(QuienHabla.AMIGO, MotivoCharla.TE_ADELANTA, false))
        val meta = c.decidir(detras, conAmigo(tiempoMs = 31_000L, deltaAmigoMs = -300L, meta = true))
        assertEquals(MotivoCharla.META, meta?.motivo)
        assertTrue(meta!!.texto in FrasesCharla.de(QuienHabla.AMIGO, MotivoCharla.META, true))
    }

    @Test
    fun `el fantasma que te pasa dice una frase de te adelanta`() {
        val c = charla()
        val delante = situacion(deltaRecordMs = -800L, deltaMediaMs = -5_000L)
        c.decidir(null, delante)
        val detras = situacion(tiempoMs = 11_000L, deltaRecordMs = 600L, deltaMediaMs = -5_000L)
        val dicha = c.decidir(delante, detras)
        assertEquals(QuienHabla.RECORD, dicha?.quien)
        assertEquals(MotivoCharla.TE_ADELANTA, dicha?.motivo)
        assertTrue(dicha!!.texto in FrasesCharla.de(QuienHabla.RECORD, MotivoCharla.TE_ADELANTA, false))
    }

    @Test
    fun `cuando tu lo pasas pica de vuelta o pone excusas`() {
        val c = charla()
        val detras = situacion(deltaRecordMs = 600L, deltaMediaMs = 5_000L)
        c.decidir(null, detras)
        val delante = situacion(tiempoMs = 11_000L, deltaRecordMs = -600L, deltaMediaMs = 5_000L)
        val dicha = c.decidir(detras, delante)
        assertEquals(MotivoCharla.LO_ADELANTAS, dicha?.motivo)
        assertTrue(dicha!!.texto in FrasesCharla.de(QuienHabla.RECORD, MotivoCharla.LO_ADELANTAS, true))
    }

    @Test
    fun `la zona muerta evita que parpadee alrededor de cero`() {
        val c = charla()
        val delante = situacion(deltaRecordMs = -800L, deltaMediaMs = null, hayMedia = false)
        c.decidir(null, delante)
        // Cruza 0 sin salir de la zona muerta (±150 ms): no cuenta.
        assertNull(c.decidir(delante, delante.copy(tiempoMs = 11_000L, deltaRecordMs = 100L)))
        assertNull(c.decidir(delante, delante.copy(tiempoMs = 12_000L, deltaRecordMs = -100L)))
    }

    @Test
    fun `cerrar un sector por delante o por detras da frases distintas`() {
        val delante = charla()
        val a = situacion(deltaRecordMs = -500L, deltaMediaMs = null, hayMedia = false)
        delante.decidir(null, a)
        val porDelante = delante.decidir(a, a.copy(tiempoMs = 11_000L, sectoresCerrados = 1))
        assertEquals(MotivoCharla.SECTOR, porDelante?.motivo)
        assertTrue(porDelante!!.texto in FrasesCharla.de(QuienHabla.RECORD, MotivoCharla.SECTOR, true))

        val detras = charla()
        val b = situacion(deltaRecordMs = 500L, deltaMediaMs = null, hayMedia = false)
        detras.decidir(null, b)
        val porDetras = detras.decidir(b, b.copy(tiempoMs = 11_000L, sectoresCerrados = 1))
        assertTrue(porDetras!!.texto in FrasesCharla.de(QuienHabla.RECORD, MotivoCharla.SECTOR, false))
    }

    @Test
    fun `en la meta habla el record y segun el delta presume o se excusa`() {
        val c = charla()
        val a = situacion()
        c.decidir(null, a)
        val gana = c.decidir(a, a.copy(tiempoMs = 12_000L, meta = true, deltaRecordMs = -300L))
        assertEquals(MotivoCharla.META, gana?.motivo)
        assertTrue(gana!!.texto in FrasesCharla.de(QuienHabla.RECORD, MotivoCharla.META, true))

        val d = charla()
        val b = situacion()
        d.decidir(null, b)
        val pierde = d.decidir(b, b.copy(tiempoMs = 12_000L, meta = true, deltaRecordMs = 900L, deltaMediaMs = 400L))
        assertTrue(pierde!!.texto in FrasesCharla.de(QuienHabla.RECORD, MotivoCharla.META, false))
    }

    @Test
    fun `si pierdes con el record pero ganas a la media habla la media`() {
        val c = charla()
        val a = situacion()
        c.decidir(null, a)
        val meta = c.decidir(a, a.copy(tiempoMs = 12_000L, meta = true, deltaRecordMs = 900L, deltaMediaMs = -400L))
        assertEquals(QuienHabla.MEDIA, meta?.quien)
        assertTrue(meta!!.texto in FrasesCharla.de(QuienHabla.MEDIA, MotivoCharla.META, true))
    }

    @Test
    fun `la meta se dice una sola vez`() {
        val c = charla()
        val a = situacion()
        c.decidir(null, a)
        val meta = a.copy(tiempoMs = 12_000L, meta = true)
        assertNotNull(c.decidir(a, meta))
        assertNull(c.decidir(meta, meta.copy(tiempoMs = 13_000L)))
    }

    @Test
    fun `sin hablar en 3 km suelta un comentario de relleno`() {
        val c = charla()
        // Sin deltas (no se sabe de qué lado va el jugador): solo puede hablar el relleno, por metros.
        val a = situacion(tiempoMs = 0L, recorridoM = 0.0, deltaRecordMs = null, deltaMediaMs = null)
        c.decidir(null, a)
        assertNull(c.decidir(a, a.copy(tiempoMs = 100_000L, recorridoM = 2_900.0)))
        val dicha = c.decidir(a, a.copy(tiempoMs = 110_000L, recorridoM = 3_050.0))
        assertEquals(MotivoCharla.RELLENO, dicha?.motivo)
        // El otro fantasma, que no había hablado, lo hace tras el respiro; y luego nadie hasta otros 3 km.
        val previa = a.copy(tiempoMs = 120_000L, recorridoM = 3_100.0)
        val media = c.decidir(previa, a.copy(tiempoMs = 130_000L, recorridoM = 3_300.0))
        assertEquals(QuienHabla.MEDIA, media?.quien)
        assertNull(c.decidir(a.copy(tiempoMs = 131_000L), a.copy(tiempoMs = 150_000L, recorridoM = 3_600.0)))
    }

    @Test
    fun `un fantasma no habla mas de una vez cada 20 s y nunca hablan dos a la vez`() {
        val c = charla()
        val a = situacion(deltaRecordMs = -500L, deltaMediaMs = -500L)
        c.decidir(null, a)
        val primera = c.decidir(a, a.copy(tiempoMs = 11_000L, sectoresCerrados = 1))
        assertNotNull(primera)
        // Otro sector al segundo siguiente: callan los dos (solape de 4 s).
        val s2 = a.copy(tiempoMs = 12_000L, sectoresCerrados = 2)
        assertNull(c.decidir(a.copy(tiempoMs = 11_000L, sectoresCerrados = 1), s2))
        // A los 5 s ya puede hablar el otro fantasma, pero el primero aún no (20 s).
        val s3 = a.copy(tiempoMs = 16_000L, sectoresCerrados = 3)
        val segunda = c.decidir(s2, s3)
        assertNotNull(segunda)
        assertNotEquals(primera!!.quien, segunda!!.quien)
        // A los 21 s de la primera vuelve a poder hablar.
        val s4 = a.copy(tiempoMs = 40_000L, sectoresCerrados = 4)
        assertNotNull(c.decidir(s3.copy(tiempoMs = 39_000L), s4))
    }

    @Test
    fun `no repite la ultima frase de un fantasma`() {
        val c = charla(semilla = 7)
        var previa = situacion(deltaRecordMs = -500L, deltaMediaMs = null, hayMedia = false)
        c.decidir(null, previa)
        var anterior: String? = null
        var tiempo = 10_000L
        repeat(40) {
            tiempo += 25_000L
            val actual = previa.copy(tiempoMs = tiempo, sectoresCerrados = previa.sectoresCerrados + 1)
            val dicha = c.decidir(previa, actual)
            assertNotNull(dicha)
            assertNotEquals(anterior, dicha!!.texto)
            anterior = dicha.texto
            previa = actual
        }
    }

    @Test
    fun `con la misma semilla dice lo mismo`() {
        fun guion(semilla: Int): List<String?> {
            val c = charla(semilla)
            val a = situacion(deltaRecordMs = -500L, deltaMediaMs = null, hayMedia = false)
            c.decidir(null, a)
            return (1..5).map { i ->
                val previa = a.copy(tiempoMs = 20_000L * i)
                c.decidir(previa, a.copy(tiempoMs = 20_000L * (i + 1), sectoresCerrados = i))?.texto
            }
        }
        assertEquals(guion(3), guion(3))
        assertTrue(guion(3).all { it != null })
    }

    @Test
    fun `al cambiar de tramo empieza de cero`() {
        val c = charla()
        val a = situacion(tiempoMs = 0L, recorridoM = 5_000.0)
        c.decidir(null, a)
        // Otro tramo con el recorrido a cero: no cuenta como 3 km sin hablar.
        val otro = situacion(tiempoMs = 1_000L, recorridoM = 10.0, clave = "t2")
        assertNull(c.decidir(a, otro))
    }

    @Test
    fun `cada fantasma tiene muchas frases por situacion y son cortas y limpias`() {
        val prohibidas = listOf("mierda", "joder", "coño", "puta", "cabron", "gilipollas", "idiota", "imbecil")
        val casos =
            QuienHabla.entries.flatMap { quien ->
                MotivoCharla.entries.flatMap { motivo -> listOf(true, false).map { Triple(quien, motivo, it) } }
            }
        for ((quien, motivo, favor) in casos) {
            val frases = FrasesCharla.de(quien, motivo, favor)
            assertTrue("$quien $motivo $favor: ${frases.size}", frases.size >= minimoDeFrases(quien, motivo))
            assertEquals(frases.size, frases.toSet().size)
            // El bocadillo del amigo lleva además su nombre: sus frases son aún más cortas.
            val tope = if (quien == QuienHabla.AMIGO) 30 else 40
            frases.forEach { f ->
                assertTrue("larga: $f", f.length <= tope)
                assertTrue("grosera: $f", prohibidas.none { f.lowercase().contains(it) })
            }
        }
    }

    /**
     * Las situaciones de antes (salida, meta, adelantamientos, sector y relleno) tenían 6 o 7 frases: ahora al menos 24
     * el récord y la media y 20 el amigo (3 o 4 veces más); las nuevas (carretera, ir por delante o por detrás), 14.
     */
    private fun minimoDeFrases(
        quien: QuienHabla,
        motivo: MotivoCharla,
    ): Int =
        when {
            motivo in nuevas -> 14
            quien == QuienHabla.AMIGO -> 20
            else -> 24
        }

    private val nuevas =
        setOf(
            MotivoCharla.CURVA,
            MotivoCharla.RECTA,
            MotivoCharla.FRENADA,
            MotivoCharla.VELOCIDAD_ALTA,
            MotivoCharla.VELOCIDAD_BAJA,
            MotivoCharla.POR_DELANTE,
            MotivoCharla.POR_DETRAS,
        )

    @Test
    fun `hay frases en todas las situaciones pedidas y el caracter de cada fantasma se mantiene`() {
        // Récord vacilón, media buena gente y amigo de colega: cada uno con sus propias frases.
        val deRecord = MotivoCharla.entries.flatMap { FrasesCharla.de(QuienHabla.RECORD, it, true) }.toSet()
        val deMedia = MotivoCharla.entries.flatMap { FrasesCharla.de(QuienHabla.MEDIA, it, true) }.toSet()
        val deAmigo = MotivoCharla.entries.flatMap { FrasesCharla.de(QuienHabla.AMIGO, it, true) }.toSet()
        assertTrue(deRecord.any { "pringao" in it })
        assertTrue(deMedia.any { "colega" in it || "campeón" in it })
        assertTrue(deAmigo.any { "colega" in it })
        assertTrue(deRecord.intersect(deMedia).isEmpty())
        assertTrue(deMedia.intersect(deAmigo).isEmpty())
    }

    // --- Comentarios de la carretera, por delante o por detrás ------------------------------------------------------

    /** Solo el récord, sin deltas: así solo puede hablar por lo que diga su marcha. */
    private fun soloRecord(
        tiempoMs: Long,
        marcha: MarchaFantasma? = null,
    ) = situacion(tiempoMs = tiempoMs, deltaRecordMs = null, deltaMediaMs = null, hayMedia = false)
        .copy(marchaRecord = marcha)

    @Test
    fun `segun como vaya el fantasma comenta la carretera`() {
        val casos =
            listOf(
                MarchaFantasma(50.0, frenada = true) to MotivoCharla.FRENADA,
                MarchaFantasma(120.0) to MotivoCharla.VELOCIDAD_ALTA,
                MarchaFantasma(15.0) to MotivoCharla.VELOCIDAD_BAJA,
                MarchaFantasma(60.0, curva = true) to MotivoCharla.CURVA,
                MarchaFantasma(70.0, recta = true) to MotivoCharla.RECTA,
            )
        for ((marcha, motivo) in casos) {
            val c = charla()
            val a = soloRecord(10_000L)
            c.decidir(null, a)
            val dicha = c.decidir(a, soloRecord(11_000L, marcha))
            assertEquals("$marcha", motivo, dicha?.motivo)
            assertEquals(QuienHabla.RECORD, dicha?.quien)
            assertTrue(dicha!!.texto in FrasesCharla.de(QuienHabla.RECORD, motivo, false))
        }
    }

    @Test
    fun `a ritmo normal en una recta suave no comenta nada`() {
        val c = charla()
        val a = soloRecord(10_000L)
        c.decidir(null, a)
        assertNull(c.decidir(a, soloRecord(11_000L, MarchaFantasma(70.0))))
        // Parado (menos de 3 km/h) tampoco: no es «ir despacio».
        assertNull(c.decidir(a, soloRecord(60_000L, MarchaFantasma(0.5))))
    }

    @Test
    fun `una frenada tiene prioridad sobre la curva`() {
        val c = charla()
        val a = soloRecord(10_000L)
        c.decidir(null, a)
        val dicha = c.decidir(a, soloRecord(11_000L, MarchaFantasma(50.0, frenada = true, curva = true)))
        assertEquals(MotivoCharla.FRENADA, dicha?.motivo)
    }

    @Test
    fun `un mismo comentario de carretera espera su enfriamiento`() {
        val c = charla()
        val frenada = MarchaFantasma(50.0, frenada = true)
        val a = soloRecord(10_000L)
        c.decidir(null, a)
        assertNotNull(c.decidir(a, soloRecord(11_000L, frenada)))
        // El fantasma ya puede hablar a los 15 s, pero otra frenada tiene que esperar sus 45 s.
        assertNull(c.decidir(a, soloRecord(30_000L, frenada)))
        assertEquals(MotivoCharla.FRENADA, c.decidir(a, soloRecord(60_000L, frenada))?.motivo)
        // Una curva, en cambio, no espera a la frenada.
        val curva = c.decidir(a, soloRecord(80_000L, MarchaFantasma(50.0, curva = true)))
        assertEquals(MotivoCharla.CURVA, curva?.motivo)
    }

    @Test
    fun `tras un buen rato por delante o por detras lo comenta`() {
        val casos =
            listOf(
                Triple(-1_000L, MotivoCharla.POR_DELANTE, true),
                Triple(1_000L, MotivoCharla.POR_DETRAS, false),
            )
        for ((delta, motivo, favor) in casos) {
            val c = charla()
            val a = situacion(deltaRecordMs = delta, deltaMediaMs = null, hayMedia = false)
            c.decidir(null, a)
            assertNull(c.decidir(a, a.copy(tiempoMs = 40_000L)))
            val dicha = c.decidir(a, a.copy(tiempoMs = 56_000L))
            assertEquals(motivo, dicha?.motivo)
            assertTrue(dicha!!.texto in FrasesCharla.de(QuienHabla.RECORD, motivo, favor))
            // Y vuelve a esperar: hasta pasado su enfriamiento (60 s) no repite.
            assertNull(c.decidir(a, a.copy(tiempoMs = 105_000L)))
            assertEquals(motivo, c.decidir(a, a.copy(tiempoMs = 120_000L))?.motivo)
        }
    }

    @Test
    fun `con otro bocadillo en el mapa callan todos menos la meta y no gastan el turno`() {
        val c = charla()
        val a = situacion(deltaRecordMs = -500L, deltaMediaMs = null, hayMedia = false)
        c.decidir(null, a)
        val sector = a.copy(tiempoMs = 11_000L, sectoresCerrados = 1)
        assertNull(c.decidir(a, sector, silencio = true))
        // Sin silencio, el fantasma habla enseguida: no gastó su turno.
        assertNotNull(c.decidir(sector, sector.copy(tiempoMs = 12_000L, sectoresCerrados = 2)))
        val meta = sector.copy(tiempoMs = 13_000L, meta = true)
        assertEquals(MotivoCharla.META, c.decidir(sector, meta, silencio = true)?.motivo)
    }

    // --- Historial: no se repite la misma frase en un rato -----------------------------------------------------------

    @Test
    fun `no se repite ninguna frase del historial`() {
        val c = charla(semilla = 11)
        var previa = situacion(deltaRecordMs = -500L, deltaMediaMs = null, hayMedia = false)
        c.decidir(null, previa)
        val dichas = mutableListOf<String>()
        var tiempo = 10_000L
        repeat(60) {
            tiempo += 25_000L
            val actual = previa.copy(tiempoMs = tiempo, sectoresCerrados = previa.sectoresCerrados + 1)
            val texto = c.decidir(previa, actual)!!.texto
            val recientes = dichas.takeLast(CAPACIDAD_HISTORIAL_FRASES)
            assertTrue("«$texto» repetida en $recientes", texto !in recientes)
            dichas += texto
            previa = actual
        }
        // Con 60 frases dichas de 24 posibles salen casi todas (variedad real, no un par de frases).
        assertTrue(dichas.toSet().size >= 16)
    }

    @Test
    fun `dos fantasmas que comparten historial no dicen lo mismo seguidos`() {
        val historial = HistorialFrases()
        val uno = CharlaFantasma(Random(1), historial = historial)
        val otro = CharlaFantasma(Random(1), historial = historial)
        val a = conAmigo(deltaAmigoMs = -500L)
        uno.decidir(null, a)
        otro.decidir(null, a)
        val sector = a.copy(tiempoMs = 11_000L)
        val primera = uno.decidir(a, sector.copy(sectoresCerrados = 1))
        val segunda = otro.decidir(a, sector.copy(sectoresCerrados = 1))
        assertNotNull(primera)
        assertNotEquals(primera!!.texto, segunda!!.texto)
    }

    @Test
    fun `el historial olvida lo mas antiguo al llenarse`() {
        val h = HistorialFrases(capacidad = 3)
        listOf("a", "b", "c", "d").forEach(h::anotar)
        assertEquals(listOf("b", "c", "d"), h.recordadas)
        assertTrue("a" !in h)
        assertEquals("d", h.ultima)
        h.limpiar()
        assertNull(h.ultima)
    }

    @Test
    fun `si todas las frases estan en el historial elige otra que la ultima`() {
        val h = HistorialFrases(capacidad = 10)
        listOf("x", "y").forEach(h::anotar)
        repeat(20) {
            assertEquals("x", h.elegir(listOf("x", "y"), Random(it)))
        }
    }

    @Test
    fun `el bocadillo dura 4500 ms mas 60 ms por caracter con tope de 8000`() {
        assertEquals(4_500L, duracionCharlaMs(""))
        assertEquals(4_500L + 60L * 10, duracionCharlaMs("0123456789"))
        assertEquals(4_500L + 60L * 40, duracionCharlaMs("x".repeat(40)))
        // 58 caracteres llegan justo a 7980 ms; 59 ya rozan el tope y 100 se quedan en 8000 ms.
        assertEquals(7_980L, duracionCharlaMs("x".repeat(58)))
        assertEquals(TOPE_CHARLA_MS, duracionCharlaMs("x".repeat(59)))
        assertEquals(TOPE_CHARLA_MS, duracionCharlaMs("x".repeat(100)))
    }

    @Test
    fun `la charla que decide el motor trae la duracion de su texto`() {
        val c = charla()
        val lista = situacion(tiempoMs = 0L, recorridoM = 0.0, enMarcha = false)
        c.decidir(null, lista)
        val dicha = c.decidir(lista, lista.copy(enMarcha = true))
        assertEquals(duracionCharlaMs(dicha!!.texto), dicha.duracionMs)
        assertTrue(dicha.duracionMs in BASE_CHARLA_MS..TOPE_CHARLA_MS)
    }
}
