package app.trombito.rallycopilot.data.ruta

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.ruta.Maniobra
import app.trombito.rallycopilot.motor.ruta.Ruta
import app.trombito.rallycopilot.motor.ruta.TipoManiobra
import org.junit.Assert.assertEquals
import org.junit.Test

class UnirRutasTest {
    private fun p(n: Int) = PuntoGeo(40.0, n / 10.0)

    private fun m(
        tipo: TipoManiobra,
        inicio: Int,
        fin: Int,
        longitud: Double = 0.0,
        anillo: Int? = null,
    ) = Maniobra(tipo, "", emptyList(), inicio, fin, longitud, longitud / 10, null, anillo)

    private val a =
        Ruta(
            listOf(p(0), p(1), p(2)),
            listOf(
                m(TipoManiobra.SALIDA, 0, 0, 100.0),
                m(TipoManiobra.DERECHA, 0, 2, 200.0),
                m(TipoManiobra.DESTINO, 2, 2),
            ),
            300.0,
            30.0,
        )
    private val b =
        Ruta(
            listOf(p(3), p(4), p(5)),
            listOf(
                m(TipoManiobra.SALIDA, 0, 1, 50.0),
                m(TipoManiobra.IZQUIERDA, 1, 2, 70.0),
                m(TipoManiobra.DESTINO, 2, 2),
            ),
            120.0,
            12.0,
            indicesParadas = emptyList(),
        )

    @Test
    fun `la llegada de la primera y la salida de la segunda desaparecen y la maniobra continua`() {
        val r = UnirRutas.unir(listOf(a, b))

        assertEquals(listOf(p(0), p(1), p(2), p(3), p(4), p(5)), r.puntos)
        assertEquals(
            listOf(TipoManiobra.SALIDA, TipoManiobra.DERECHA, TipoManiobra.IZQUIERDA, TipoManiobra.DESTINO),
            r.maniobras.map { it.tipo },
        )
        // La derecha ahora llega hasta el principio de la izquierda (índice 4) con la salida de [b] dentro.
        val derecha = r.maniobras[1]
        assertEquals(0, derecha.inicioIndice)
        assertEquals(4, derecha.finIndice)
        assertEquals(250.0, derecha.longitudM, 1e-9)
        assertEquals(4, r.maniobras[2].inicioIndice)
        assertEquals(5, r.maniobras[2].finIndice)
        assertEquals(420.0, r.longitudM, 1e-9)
        assertEquals(42.0, r.tiempoS, 1e-9)
    }

    @Test
    fun `un punto de union repetido se cuenta una vez`() {
        val bRepetida = b.copy(puntos = listOf(p(2), p(4), p(5)))

        val r = UnirRutas.unir(listOf(a, bRepetida))

        assertEquals(listOf(p(0), p(1), p(2), p(4), p(5)), r.puntos)
        assertEquals(3, r.maniobras[2].inicioIndice)
    }

    @Test
    fun `las paradas de las dos rutas se conservan con sus indices`() {
        val conParada = a.copy(indicesParadas = listOf(1))
        val tambien = b.copy(indicesParadas = listOf(1))

        val r = UnirRutas.unir(listOf(conParada, tambien))

        assertEquals(listOf(1, 4), r.indicesParadas)
    }

    @Test
    fun `tras una rotonda la salida de la segunda pasa a recto sin alargarla`() {
        val rotonda =
            a.copy(maniobras = listOf(m(TipoManiobra.SALIDA, 0, 0), m(TipoManiobra.ROTONDA_ENTRADA, 0, 2, 80.0, 1)))

        val r = UnirRutas.unir(listOf(rotonda, b))

        assertEquals(
            listOf(
                TipoManiobra.SALIDA,
                TipoManiobra.ROTONDA_ENTRADA,
                TipoManiobra.RECTO,
                TipoManiobra.IZQUIERDA,
                TipoManiobra.DESTINO,
            ),
            r.maniobras.map { it.tipo },
        )
        assertEquals(2, r.maniobras[1].finIndice)
        assertEquals(2, r.maniobras[2].inicioIndice)
    }

    @Test
    fun `tres rutas se unen una tras otra`() {
        val r = UnirRutas.unir(listOf(a, b, a))

        assertEquals(9, r.puntos.size)
        assertEquals(720.0, r.longitudM, 1e-9)
        assertEquals(TipoManiobra.DESTINO, r.maniobras.last().tipo)
    }
}
