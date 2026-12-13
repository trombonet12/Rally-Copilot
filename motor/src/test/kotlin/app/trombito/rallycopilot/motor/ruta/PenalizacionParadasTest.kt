package app.trombito.rallycopilot.motor.ruta

import app.trombito.rallycopilot.motor.notas.Aviso
import app.trombito.rallycopilot.motor.notas.TipoAviso
import org.junit.Assert.assertEquals
import org.junit.Test

class PenalizacionParadasTest {
    private val paradas =
        listOf(
            ParadaEnRuta(100.0, TipoParada.SEMAFORO),
            ParadaEnRuta(300.0, TipoParada.STOP),
            ParadaEnRuta(500.0, TipoParada.CEDA),
            ParadaEnRuta(700.0, TipoParada.PASO_PEATONES),
            ParadaEnRuta(900.0, TipoParada.ROTONDA),
        )

    @Test
    fun `las cifras de partida son las documentadas`() {
        assertEquals(18.0, TipoParada.SEMAFORO.esperaS, 0.0)
        assertEquals(8.0, TipoParada.STOP.esperaS, 0.0)
        assertEquals(4.0, TipoParada.CEDA.esperaS, 0.0)
        assertEquals(3.0, TipoParada.PASO_PEATONES.esperaS, 0.0)
        assertEquals(4.0, TipoParada.ROTONDA.esperaS, 0.0)
    }

    @Test
    fun `desde el inicio suma todas las paradas`() {
        assertEquals(18.0 + 8.0 + 4.0 + 3.0 + 4.0, PenalizacionParadas.segundos(paradas, 0.0), 1e-9)
    }

    @Test
    fun `al pasar una parada su penalizacion se quita`() {
        assertEquals(8.0 + 4.0 + 3.0 + 4.0, PenalizacionParadas.segundos(paradas, 150.0), 1e-9)
        assertEquals(4.0, PenalizacionParadas.segundos(paradas, 800.0), 1e-9)
    }

    @Test
    fun `estar justo en la parada ya cuenta como pasada`() {
        assertEquals(8.0 + 4.0 + 3.0 + 4.0, PenalizacionParadas.segundos(paradas, 100.0), 1e-9)
    }

    @Test
    fun `sin paradas por delante o sin paradas no hay penalizacion`() {
        assertEquals(0.0, PenalizacionParadas.segundos(paradas, 900.0), 0.0)
        assertEquals(0.0, PenalizacionParadas.segundos(emptyList(), 0.0), 0.0)
    }

    @Test
    fun `con un limite solo cuenta hasta ahi`() {
        assertEquals(18.0 + 8.0, PenalizacionParadas.segundos(paradas, 0.0, hastaM = 300.0), 1e-9)
    }

    @Test
    fun `un ceda justo antes de una rotonda es su entrada y no suma aparte`() {
        val entrada = listOf(ParadaEnRuta(960.0, TipoParada.CEDA), ParadaEnRuta(1_000.0, TipoParada.ROTONDA))
        assertEquals(4.0, PenalizacionParadas.segundos(entrada, 0.0), 1e-9)
        val lejos = listOf(ParadaEnRuta(500.0, TipoParada.CEDA), ParadaEnRuta(1_000.0, TipoParada.ROTONDA))
        assertEquals(8.0, PenalizacionParadas.segundos(lejos, 0.0), 1e-9)
    }

    @Test
    fun `de los avisos solo salen semaforos, stops, cedas, pasos de peatones y rotondas, ordenados`() {
        val avisos =
            listOf(
                Aviso(400.0, TipoAviso.ROTONDA),
                Aviso(50.0, TipoAviso.PUENTE),
                Aviso(300.0, TipoAviso.SEMAFORO),
                Aviso(120.0, TipoAviso.STOP),
                Aviso(200.0, TipoAviso.CRUCE),
                Aviso(250.0, TipoAviso.CEDA),
                Aviso(260.0, TipoAviso.BACHE),
                Aviso(350.0, TipoAviso.PASO_PEATONES),
            )
        assertEquals(
            listOf(
                ParadaEnRuta(120.0, TipoParada.STOP),
                ParadaEnRuta(250.0, TipoParada.CEDA),
                ParadaEnRuta(300.0, TipoParada.SEMAFORO),
                ParadaEnRuta(350.0, TipoParada.PASO_PEATONES),
                ParadaEnRuta(400.0, TipoParada.ROTONDA),
            ),
            PenalizacionParadas.desdeAvisos(avisos),
        )
    }
}
