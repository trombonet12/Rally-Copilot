package app.trombito.rallycopilot.motor.voz

import app.trombito.rallycopilot.motor.notas.Aviso
import app.trombito.rallycopilot.motor.notas.Direccion
import app.trombito.rallycopilot.motor.notas.ElementoHoja
import app.trombito.rallycopilot.motor.notas.HojaNotas
import app.trombito.rallycopilot.motor.notas.Nota
import app.trombito.rallycopilot.motor.notas.NotaVisible
import app.trombito.rallycopilot.motor.notas.TipoAviso
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/** Qué canal de voz habla por cada cosa de la hoja y que cada modo solo deja decir lo suyo. */
class CanalesHojaTest {
    private val rotondaConSalida = Aviso(100.0, TipoAviso.ROTONDA, salidaRotonda = 3)
    private val rotondaSola = Aviso(100.0, TipoAviso.ROTONDA)

    private fun curva(
        unidos: List<Aviso> = emptyList(),
        puente: Aviso? = null,
        rasante: Aviso? = null,
    ) = ElementoHoja.DeNota(Nota(500.0, 520.0, Direccion.DERECHA, grado = 3), unidos, puente, rasante)

    @Test
    fun `la rotonda con salida de una ruta guiada es de Ruta y en libre de Notas`() {
        assertEquals(CanalVoz.RUTA, CanalesHoja.canalDe(rotondaConSalida, guiada = true))
        assertEquals(CanalVoz.NOTAS, CanalesHoja.canalDe(rotondaConSalida, guiada = false))
    }

    @Test
    fun `la rotonda sin salida es de Notas, guiada o libre`() {
        assertEquals(CanalVoz.NOTAS, CanalesHoja.canalDe(rotondaSola, guiada = true))
        assertEquals(CanalVoz.NOTAS, CanalesHoja.canalDe(rotondaSola, guiada = false))
    }

    @Test
    fun `stop, ceda, cruce y el resto de avisos de carretera son de Alertas`() {
        val deCarretera = TipoAviso.entries - TipoAviso.ROTONDA
        for (tipo in deCarretera) {
            for (guiada in listOf(true, false)) {
                val canal = CanalesHoja.canalDe(Aviso(0.0, tipo, salidaRotonda = 2), guiada)
                assertEquals("$tipo", CanalVoz.ALERTAS, canal)
            }
        }
    }

    @Test
    fun `con los tres canales o sin nada que quitar es la misma hoja`() {
        val hoja = HojaNotas(listOf(ElementoHoja.DeAviso(Aviso(10.0, TipoAviso.STOP)), curva()))
        assertSame(hoja, CanalesHoja.aplicar(hoja, ModoCopiloto.COMPLETO, guiada = true))
        val sinAvisos = HojaNotas(listOf(curva()))
        assertSame(sinAvisos, CanalesHoja.aplicar(sinAvisos, ModoCopiloto.SOLO_NOTAS, guiada = true))
    }

    @Test
    fun `con solo Notas la curva no lleva stop, ceda, cruce ni resalto pero conserva sobre puente y sobre rasante`() {
        val unidos =
            listOf(
                Aviso(490.0, TipoAviso.STOP),
                Aviso(492.0, TipoAviso.CEDA),
                Aviso(494.0, TipoAviso.CRUCE),
                Aviso(496.0, TipoAviso.BACHE),
            )
        val hoja = HojaNotas(listOf(curva(unidos, Aviso(510.0, TipoAviso.PUENTE), Aviso(515.0, TipoAviso.RASANTE))))

        val filtrada = CanalesHoja.aplicar(hoja, ModoCopiloto.SOLO_NOTAS, guiada = false)

        assertEquals("derecha tres sobre puente sobre rasante", filtrada.elementos.single().frase)
        assertEquals(
            "cuidado, stop, ceda el paso, cruce, resalto, derecha tres sobre puente sobre rasante",
            hoja.elementos.single().frase,
        )
    }

    @Test
    fun `con Notas y Alertas la curva lleva los avisos de carretera pero no la salida de la rotonda guiada`() {
        val unidos = listOf(Aviso(480.0, TipoAviso.BACHE), rotondaConSalida.copy(posicionM = 490.0))
        val hoja = HojaNotas(listOf(curva(unidos)))

        val guiada = CanalesHoja.aplicar(hoja, ModoCopiloto.de(CanalVoz.NOTAS, CanalVoz.ALERTAS), guiada = true)
        val libre = CanalesHoja.aplicar(hoja, ModoCopiloto.de(CanalVoz.NOTAS, CanalVoz.ALERTAS), guiada = false)

        assertEquals("cuidado, resalto, derecha tres", guiada.elementos.single().frase)
        assertEquals("cuidado, resalto, rotonda, tercera salida, derecha tres", libre.elementos.single().frase)
    }

    @Test
    fun `los avisos sueltos de un canal apagado desaparecen de la hoja`() {
        val stop = ElementoHoja.DeAviso(Aviso(10.0, TipoAviso.STOP))
        val rotonda = ElementoHoja.DeAviso(rotondaConSalida.copy(posicionM = 20.0))
        val rotondaLibre = ElementoHoja.DeAviso(rotondaSola.copy(posicionM = 30.0))
        val curva = curva()
        val hoja = HojaNotas(listOf(stop, rotonda, rotondaLibre, curva))

        fun elementos(
            modo: ModoCopiloto,
            guiada: Boolean = true,
        ) = CanalesHoja.aplicar(hoja, modo, guiada).elementos

        assertEquals(listOf(rotondaLibre, curva), elementos(ModoCopiloto.SOLO_NOTAS))
        assertEquals(listOf(rotonda, rotondaLibre, curva), elementos(ModoCopiloto.SOLO_NOTAS, guiada = false))
        // La salida de la rotonda guiada la canta la maniobra: la hoja la omite aunque Ruta esté activo.
        assertEquals(listOf(curva), elementos(ModoCopiloto.SOLO_RUTA))
        assertEquals(listOf(stop, curva), elementos(ModoCopiloto.SOLO_ALERTAS))
        assertEquals(listOf(stop, rotondaLibre, curva), elementos(ModoCopiloto.COMPLETO))
        assertEquals(listOf(curva), elementos(ModoCopiloto.SILENCIO))
    }

    private fun visibles(hoja: HojaNotas) = hoja.elementos.map { NotaVisible(it, 0.0, activa = true) }

    private fun canales(
        hoja: HojaNotas,
        guiada: Boolean,
    ) = LlamadasNotas
        .de(hoja, visibles(hoja), EstadoLlamadas(0.0, simplificada = false, guiada = guiada))
        .map { it.frase.texto to it.frase.canal }

    @Test
    fun `la llamada de un aviso suelto habla por su canal`() {
        val hoja =
            HojaNotas(
                listOf(
                    ElementoHoja.DeAviso(Aviso(10.0, TipoAviso.STOP)),
                    ElementoHoja.DeAviso(rotondaConSalida.copy(posicionM = 20.0)),
                    ElementoHoja.DeAviso(rotondaSola.copy(posicionM = 30.0)),
                    curva(),
                ),
            )

        assertEquals(
            listOf(
                "stop" to CanalVoz.ALERTAS,
                "rotonda, tercera salida" to CanalVoz.RUTA,
                "rotonda" to CanalVoz.NOTAS,
                "derecha tres" to CanalVoz.NOTAS,
            ),
            canales(hoja, guiada = true),
        )
        assertEquals(
            listOf(
                "stop" to CanalVoz.ALERTAS,
                "rotonda, tercera salida" to CanalVoz.NOTAS,
                "rotonda" to CanalVoz.NOTAS,
                "derecha tres" to CanalVoz.NOTAS,
            ),
            canales(hoja, guiada = false),
        )
    }

    @Test
    fun `la llamada de la rotonda libre no fuerza canal y la guiada si`() {
        val hoja = HojaNotas(listOf(ElementoHoja.DeAviso(rotondaConSalida)))
        val llamadaLibre = LlamadasNotas.de(hoja, visibles(hoja), EstadoLlamadas(0.0, false, guiada = false)).single()
        val llamadaGuiada = LlamadasNotas.de(hoja, visibles(hoja), EstadoLlamadas(0.0, false, guiada = true)).single()
        assertNull(llamadaLibre.frase.canalPropio)
        assertEquals(CanalVoz.RUTA, llamadaGuiada.frase.canalPropio)
    }

    @Test
    fun `con Alertas y sin Notas los avisos unidos a una curva pasan a sueltos en su punto`() {
        val unidos = listOf(Aviso(480.0, TipoAviso.BACHE), Aviso(490.0, TipoAviso.STOP))
        val curva = curva(unidos, Aviso(510.0, TipoAviso.PUENTE), Aviso(515.0, TipoAviso.RASANTE))
        val antes = ElementoHoja.DeAviso(Aviso(485.0, TipoAviso.SEMAFORO))
        val hoja = HojaNotas(listOf(antes, curva))

        val filtrada = CanalesHoja.aplicar(hoja, ModoCopiloto.SOLO_ALERTAS, guiada = false)

        assertEquals(
            listOf(
                ElementoHoja.DeAviso(Aviso(480.0, TipoAviso.BACHE)),
                antes,
                ElementoHoja.DeAviso(Aviso(490.0, TipoAviso.STOP)),
                curva.copy(avisosUnidos = emptyList()),
            ),
            filtrada.elementos,
        )
        assertEquals(
            listOf("cuidado, resalto" to CanalVoz.ALERTAS, "semáforo" to CanalVoz.ALERTAS, "stop" to CanalVoz.ALERTAS),
            canales(filtrada, guiada = false).filter { it.second != CanalVoz.NOTAS },
        )
    }

    @Test
    fun `sin Alertas o con Notas activo los avisos unidos no pasan a sueltos`() {
        val hoja = HojaNotas(listOf(curva(listOf(Aviso(480.0, TipoAviso.BACHE)))))
        assertEquals(1, CanalesHoja.aplicar(hoja, ModoCopiloto.SOLO_NOTAS, guiada = false).elementos.size)
        assertEquals(1, CanalesHoja.aplicar(hoja, ModoCopiloto.SOLO_RUTA, guiada = false).elementos.size)
        assertEquals(1, CanalesHoja.aplicar(hoja, ModoCopiloto.COMPLETO, guiada = false).elementos.size)
    }

    @Test
    fun `la rotonda con salida de una ruta guiada nunca la canta la hoja, ni suelta ni unida`() {
        val unida = curva(listOf(rotondaConSalida.copy(posicionM = 490.0)))
        val hoja = HojaNotas(listOf(ElementoHoja.DeAviso(rotondaConSalida), unida))
        val guiada = CanalesHoja.aplicar(hoja, ModoCopiloto.COMPLETO, guiada = true)
        assertEquals(listOf<ElementoHoja>(unida.copy(avisosUnidos = emptyList())), guiada.elementos)
        assertSame(hoja, CanalesHoja.aplicar(hoja, ModoCopiloto.COMPLETO, guiada = false))
    }

    @Test
    fun `lo que no toca no suena en ninguna combinacion de canales`() {
        val hoja =
            HojaNotas(
                listOf(
                    ElementoHoja.DeAviso(Aviso(10.0, TipoAviso.SEMAFORO)),
                    ElementoHoja.DeAviso(rotondaConSalida.copy(posicionM = 20.0)),
                    curva(listOf(Aviso(490.0, TipoAviso.CEDA)), Aviso(510.0, TipoAviso.PUENTE)),
                ),
            )
        val todos = CanalVoz.entries
        for (mascara in 0 until (1 shl todos.size)) {
            val modo = ModoCopiloto(todos.filterIndexed { i, _ -> mascara and (1 shl i) != 0 }.toSet())
            val textos = canales(CanalesHoja.aplicar(hoja, modo, guiada = true), guiada = true)
            textos.filter { (_, canal) -> canal == null || modo.permite(canal) }.forEach { (texto, _) ->
                comprobarQueSuena(texto, modo)
            }
            if (modo.activo(CanalVoz.ALERTAS)) {
                assertEquals(modo.codigo(), true, textos.any { "ceda" in it.first })
            }
        }
    }

    private fun comprobarQueSuena(
        texto: String,
        modo: ModoCopiloto,
    ) {
        val contexto = "'$texto' con ${modo.codigo()}"
        assertFalse(contexto, "salida" in texto)
        if (!modo.activo(CanalVoz.ALERTAS)) {
            listOf("semáforo", "ceda").forEach { assertFalse(contexto, it in texto) }
        }
    }
}
