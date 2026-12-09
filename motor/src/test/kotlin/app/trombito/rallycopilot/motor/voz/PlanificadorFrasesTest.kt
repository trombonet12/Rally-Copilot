package app.trombito.rallycopilot.motor.voz

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlanificadorFrasesTest {
    private val duraciones = mutableMapOf<String, Double>()
    private val planificador = PlanificadorFrases({ duraciones[it] ?: 1.0 })

    private fun frase(
        id: String,
        tipo: TipoFrase = TipoFrase.NOTA,
        puntoM: Double? = 500.0,
        texto: String = "texto $id",
    ) = Frase(id, texto, tipo, puntoM)

    private fun siguiente(
        candidatas: List<Frase>,
        posicionM: Double = 0.0,
        vMs: Double? = 20.0,
        modo: ModoCopiloto = ModoCopiloto.COMPLETO,
        venideras: List<Frase> = emptyList(),
    ) = planificador.siguiente(candidatas, posicionM, vMs, modo, venideras)

    @Test
    fun `sin candidatas no hay frase`() {
        assertNull(siguiente(emptyList()))
    }

    @Test
    fun `en silencio no habla nada ni siquiera una alerta`() {
        assertNull(siguiente(listOf(frase("a", TipoFrase.ALERTA)), modo = ModoCopiloto.SILENCIO))
    }

    @Test
    fun `filtra por modo y deja pasar lo permitido`() {
        val candidatas = listOf(frase("n", TipoFrase.NOTA, 100.0), frase("m", TipoFrase.MANIOBRA, 200.0))
        assertEquals("m", siguiente(candidatas, modo = ModoCopiloto.SOLO_RUTA)?.id)
    }

    @Test
    fun `una frase callada por el modo no se descarta y suena al cambiar a un modo que la permite`() {
        val nota = frase("n", TipoFrase.NOTA)
        assertNull(siguiente(listOf(nota), modo = ModoCopiloto.ALERTAS_Y_RUTA))
        assertEquals("n", siguiente(listOf(nota), modo = ModoCopiloto.SOLO_NOTAS)?.id)
    }

    @Test
    fun `una frase que ya paso no suena y no vuelve nunca`() {
        val nota = frase("n", puntoM = 100.0)
        assertNull(siguiente(listOf(nota), posicionM = 100.0))
        assertNull(siguiente(listOf(nota), posicionM = 50.0))
    }

    @Test
    fun `una frase que no acabaria antes de llegar se descarta para siempre`() {
        duraciones["texto n"] = 2.0
        val nota = frase("n", puntoM = 100.0)
        // 10 m a 10 m/s = 1 s < 2 s de voz.
        assertNull(siguiente(listOf(nota), posicionM = 90.0, vMs = 10.0))
        // Aunque luego hubiera tiempo de sobra (p. ej. se frena), no se recupera.
        assertNull(siguiente(listOf(nota), posicionM = 0.0, vMs = 10.0))
    }

    @Test
    fun `justo a tiempo si suena`() {
        duraciones["texto n"] = 2.0
        // 20 m a 10 m/s = 2 s: no es menor que la duracion.
        assertEquals("n", siguiente(listOf(frase("n", puntoM = 100.0)), posicionM = 80.0, vMs = 10.0)?.id)
    }

    @Test
    fun `parado o sin velocidad no se aplica el corte por tiempo`() {
        duraciones["texto n"] = 5.0
        assertEquals("n", siguiente(listOf(frase("n", puntoM = 100.0)), posicionM = 99.0, vMs = 0.5)?.id)
        val otra = frase("o", puntoM = 100.0)
        duraciones["texto o"] = 5.0
        assertEquals("o", siguiente(listOf(otra), posicionM = 99.0, vMs = null)?.id)
    }

    @Test
    fun `sin punto no caduca por posicion ni por tiempo`() {
        duraciones["texto x"] = 30.0
        val alerta = frase("x", TipoFrase.ALERTA, puntoM = null)
        assertEquals("x", siguiente(listOf(alerta), posicionM = 10_000.0, vMs = 50.0)?.id)
    }

    @Test
    fun `la mayor prioridad gana aunque la otra este mas cerca`() {
        val candidatas =
            listOf(
                frase("nota", TipoFrase.NOTA, 100.0),
                frase("crono", TipoFrase.CRONO, 90.0),
                frase("maniobra", TipoFrase.MANIOBRA, 300.0),
                frase("alerta", TipoFrase.ALERTA, 400.0),
            )
        assertEquals("alerta", siguiente(candidatas)?.id)
        assertEquals("maniobra", siguiente(candidatas)?.id)
        assertEquals("nota", siguiente(candidatas)?.id)
        assertEquals("crono", siguiente(candidatas)?.id)
        assertNull(siguiente(candidatas))
    }

    @Test
    fun `a igual prioridad gana el punto mas cercano`() {
        val candidatas = listOf(frase("lejos", puntoM = 300.0), frase("cerca", puntoM = 150.0))
        assertEquals("cerca", siguiente(candidatas)?.id)
        assertEquals("lejos", siguiente(candidatas)?.id)
    }

    @Test
    fun `sin punto cuenta como la mas urgente a igual prioridad`() {
        val candidatas = listOf(frase("con", TipoFrase.ALERTA, 150.0), frase("sin", TipoFrase.ALERTA, null))
        assertEquals("sin", siguiente(candidatas)?.id)
    }

    @Test
    fun `una frase dicha no se repite aunque siga siendo candidata`() {
        val candidatas = listOf(frase("a", puntoM = 100.0), frase("b", puntoM = 200.0))
        assertEquals("a", siguiente(candidatas)?.id)
        assertEquals("b", siguiente(candidatas)?.id)
        assertNull(siguiente(candidatas))
    }

    @Test
    fun `al recalcular las mismas ids no se repiten aunque cambie el texto y las nuevas si suenan`() {
        assertEquals("x", siguiente(listOf(frase("x", texto = "a quinientos")))?.id)
        assertNull(siguiente(listOf(frase("x", texto = "a cuatrocientos"))))
        assertEquals("y", siguiente(listOf(frase("x", texto = "a cuatrocientos"), frase("y")))?.id)
    }

    @Test
    fun `una frase descartada por la mas urgente que la tapa sigue pendiente`() {
        val candidatas = listOf(frase("nota", TipoFrase.NOTA, 100.0), frase("alerta", TipoFrase.ALERTA, 200.0))
        assertEquals("alerta", siguiente(candidatas)?.id)
        assertEquals("nota", siguiente(candidatas)?.id)
    }

    @Test
    fun `proximas devuelve las n siguientes sin marcarlas como dichas`() {
        val candidatas = listOf(frase("c", puntoM = 300.0), frase("a", puntoM = 100.0), frase("b", puntoM = 200.0))
        assertEquals(listOf("a", "b"), planificador.proximas(candidatas, 0.0, ModoCopiloto.COMPLETO, 2).map { it.id })
        assertEquals(listOf("a", "b"), planificador.proximas(candidatas, 0.0, ModoCopiloto.COMPLETO, 2).map { it.id })
    }

    @Test
    fun `proximas omite lo dicho lo pasado y lo que el modo calla`() {
        val candidatas =
            listOf(
                frase("pasada", puntoM = 50.0),
                frase("dicha", puntoM = 120.0),
                frase("crono", TipoFrase.CRONO, 130.0),
                frase("ok1", puntoM = 140.0),
                frase("ok2", puntoM = 150.0),
            )
        assertEquals("dicha", siguiente(candidatas.drop(1), posicionM = 60.0)?.id)
        val proximas = planificador.proximas(candidatas, 60.0, ModoCopiloto.SOLO_NOTAS, 5)
        assertEquals(listOf("ok1", "ok2"), proximas.map { it.id })
    }

    @Test
    fun `proximas coloca primero las frases sin punto y con n cero no devuelve nada`() {
        val candidatas = listOf(frase("con", puntoM = 100.0), frase("sin", TipoFrase.ALERTA, null))
        val proximas = planificador.proximas(candidatas, 0.0, ModoCopiloto.COMPLETO, 5)
        assertEquals(listOf("sin", "con"), proximas.map { it.id })
        assertEquals(emptyList<Frase>(), planificador.proximas(candidatas, 0.0, ModoCopiloto.COMPLETO, 0))
    }

    // ---- AVISO_VELOCIDAD (exceso y media del tramo) ----

    private val aviso = frase("exceso-1", TipoFrase.AVISO_VELOCIDAD, puntoM = null)

    @Test
    fun `un aviso de velocidad va por detras de nota y maniobra aunque no tengan punto cercano`() {
        val candidatas =
            listOf(aviso, frase("nota", TipoFrase.NOTA, 1000.0), frase("maniobra", TipoFrase.MANIOBRA, 2000.0))
        assertEquals("maniobra", siguiente(candidatas)?.id)
        assertEquals("nota", siguiente(candidatas)?.id)
        assertEquals("exceso-1", siguiente(candidatas)?.id)
    }

    @Test
    fun `un aviso de velocidad gana al crono y pierde ante una alerta`() {
        val candidatas = listOf(frase("crono", TipoFrase.CRONO, null), aviso, frase("radar", TipoFrase.ALERTA, 900.0))
        assertEquals("radar", siguiente(candidatas)?.id)
        assertEquals("exceso-1", siguiente(candidatas)?.id)
        assertEquals("crono", siguiente(candidatas)?.id)
    }

    @Test
    fun `un aviso de velocidad se difiere si una nota por venir queda a menos de 8 s y suena despues`() {
        val venidera = frase("nota", TipoFrase.NOTA, 150.0) // 150 m a 20 m/s = 7,5 s
        assertNull(siguiente(listOf(aviso), posicionM = 0.0, venideras = listOf(venidera)))
        // Sigue pendiente, no se descarto: con la nota ya pasada, suena.
        assertEquals("exceso-1", siguiente(listOf(aviso), posicionM = 160.0, venideras = listOf(venidera))?.id)
    }

    @Test
    fun `una maniobra ya dicha no difiere el aviso`() {
        val maniobra = frase("m", TipoFrase.MANIOBRA, 100.0)
        planificador.marcarResuelta("m")
        // Una maniobra ya dicha no difiere nada.
        assertEquals("exceso-1", siguiente(listOf(aviso, maniobra))?.id)
    }

    @Test
    fun `una nota a mas de 8 s no difiere el aviso`() {
        val venidera = frase("nota", TipoFrase.NOTA, 170.0) // 8,5 s a 20 m/s
        assertEquals("exceso-1", siguiente(listOf(aviso), venideras = listOf(venidera))?.id)
    }

    @Test
    fun `una nota que el modo calla no difiere el aviso`() {
        val venidera = frase("nota", TipoFrase.NOTA, 100.0)
        val resultado = siguiente(listOf(aviso), modo = ModoCopiloto.SOLO_ALERTAS, venideras = listOf(venidera))
        assertEquals("exceso-1", resultado?.id)
    }

    @Test
    fun `el aviso de velocidad habla en solo alertas y en notas pero no en silencio`() {
        assertEquals("exceso-1", siguiente(listOf(aviso), modo = ModoCopiloto.SOLO_ALERTAS)?.id)
        assertNull(siguiente(listOf(frase("otro", TipoFrase.AVISO_VELOCIDAD, null)), modo = ModoCopiloto.SILENCIO))
    }

    @Test
    fun `sin velocidad no se difiere el aviso por no poder medir segundos`() {
        val venidera = frase("nota", TipoFrase.NOTA, 10.0)
        assertEquals("exceso-1", siguiente(listOf(aviso), vMs = null, venideras = listOf(venidera))?.id)
    }

    @Test
    fun `resuelta y marcarResuelta reflejan lo dicho y lo heredado`() {
        assertEquals(false, planificador.resuelta("a"))
        siguiente(listOf(frase("a", puntoM = 100.0)))
        assertEquals(true, planificador.resuelta("a"))
        planificador.marcarResuelta("b")
        assertNull(siguiente(listOf(frase("b", puntoM = 100.0))))
    }

    @Test
    fun `una llamada con varias notas da por dichas las que cubre y no se repiten`() {
        val llamada = Frase("a", "izquierda tres y derecha cuatro", TipoFrase.NOTA, 300.0, cubre = listOf("a", "b"))
        val suelta = frase("b", puntoM = 340.0)
        assertEquals("a", siguiente(listOf(llamada, suelta), posicionM = 100.0)?.id)
        assertNull(siguiente(listOf(suelta), posicionM = 110.0))
        assertEquals(true, planificador.resuelta("b"))
    }

    private fun avisoSuelto(
        id: String,
        texto: String,
        puntoM: Double,
    ) = Frase(id, texto, TipoFrase.NOTA, puntoM, canalPropio = CanalVoz.ALERTAS)

    @Test
    fun `un aviso suelto del mismo tipo cantado hace 15 s o menos no se vuelve a cantar`() {
        var ahoraMs = 0L
        val enfriado = PlanificadorFrases({ 1.0 }) { ahoraMs }

        fun pide(f: Frase) = enfriado.siguiente(listOf(f), 0.0, 20.0, ModoCopiloto.COMPLETO)?.id
        assertEquals("a", pide(avisoSuelto("a", "Cuidado, resalto", 500.0)))
        ahoraMs = 9_000
        assertNull(pide(avisoSuelto("b", "Cuidado, resalto", 520.0)))
        assertEquals(true, enfriado.resuelta("b"))
        // Otro tipo no se enfría, y el descartado no renueva el plazo: a los 15 s del primero ya vuelve a sonar.
        assertEquals("c", pide(avisoSuelto("c", "Semáforo", 540.0)))
        ahoraMs = 15_000
        assertNull(pide(avisoSuelto("d", "Cuidado, resalto", 560.0)))
        ahoraMs = 15_001
        assertEquals("e", pide(avisoSuelto("e", "Cuidado, resalto", 580.0)))
    }

    @Test
    fun `un grupo de avisos y las notas no se enfrian`() {
        var ahoraMs = 0L
        val enfriado = PlanificadorFrases({ 1.0 }) { ahoraMs }

        fun pide(f: Frase) = enfriado.siguiente(listOf(f), 0.0, 20.0, ModoCopiloto.COMPLETO)?.id
        val grupo = { id: String ->
            Frase(id, "dos semáforos", TipoFrase.NOTA, 500.0, listOf(id, "x$id"), CanalVoz.ALERTAS)
        }
        assertEquals("g1", pide(grupo("g1")))
        ahoraMs = 1_000
        assertEquals("g2", pide(grupo("g2")))
        assertEquals("n1", pide(Frase("n1", "izquierda tres", TipoFrase.NOTA, 500.0)))
        ahoraMs = 2_000
        assertEquals("n2", pide(Frase("n2", "izquierda tres", TipoFrase.NOTA, 500.0)))
    }

    @Test
    fun `un aviso enfriado deja pasar la siguiente frase en la misma consulta`() {
        var ahoraMs = 0L
        val enfriado = PlanificadorFrases({ 1.0 }) { ahoraMs }
        enfriado.siguiente(listOf(avisoSuelto("a", "Semáforo", 500.0)), 0.0, 20.0, ModoCopiloto.COMPLETO)
        ahoraMs = 5_000
        val candidatas = listOf(avisoSuelto("b", "Semáforo", 510.0), frase("n", TipoFrase.NOTA, 600.0))
        assertEquals("n", enfriado.siguiente(candidatas, 0.0, 20.0, ModoCopiloto.COMPLETO)?.id)
    }

    @Test
    fun `sin reloj no hay enfriamiento`() {
        assertEquals("a", siguiente(listOf(avisoSuelto("a", "Semáforo", 500.0)))?.id)
        assertEquals("b", siguiente(listOf(avisoSuelto("b", "Semáforo", 510.0)))?.id)
    }
}
