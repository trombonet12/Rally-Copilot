package app.trombito.rallycopilot.data.repeticion

import app.trombito.rallycopilot.motor.notas.Direccion
import app.trombito.rallycopilot.motor.notas.Modificador
import app.trombito.rallycopilot.motor.notas.Nota
import app.trombito.rallycopilot.motor.repeticion.PuntoViaje
import app.trombito.rallycopilot.motor.tramos.MarcaTiempo
import app.trombito.rallycopilot.motor.tramos.Pasada
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class ConstructorDatosViajeTest {
    private val lat0 = 39.8
    private val lon0 = 2.8
    private val mPorGradoLat = 111_320.0

    /** Ruta recta hacia el norte, un punto por segundo a [velocidadMs], desde el instante [t0]. */
    private fun recta(
        n: Int,
        velocidadMs: Double,
        t0: Long = 1_000_000L,
    ) = List(n) { PuntoViaje(lat0 + it * velocidadMs / mPorGradoLat, lon0, t0 + it * 1_000L, velocidadMs) }

    private fun pasadaA(
        velocidadMs: Double,
        largoM: Double,
    ): Pasada {
        val marcas =
            (0..(largoM / 50).toInt()).map {
                MarcaTiempo(
                    it * 50.0,
                    (it * 50.0 / velocidadMs * 1_000).toLong(),
                )
            }
        return Pasada("t", marcas, marcas.last().tMs)
    }

    @Test
    fun `sin record anterior no hay deltas`() {
        val d = ConstructorDatosViaje.deltas(recta(60, 20.0), 1_000_000L, 1_060_000L, 1_000.0, 0.0, null, null)
        assertTrue(d.isEmpty())
    }

    @Test
    fun `el ultimo delta es el tiempo del tramo menos el mejor previo`() {
        val puntos = recta(61, 20.0) // 1 200 m en 60 s
        val record = pasadaA(24.0, 1_200.0) // 50 s para los mismos 1 200 m
        val mejorMs = 50_000L
        val d =
            ConstructorDatosViaje.deltas(puntos, 1_000_000L, 1_060_000L, 1_200.0, 0.0, record, mejorMs)
        assertTrue(d.isNotEmpty())
        assertEquals(1_060_000L, d.last().tiempoMs)
        assertEquals(10_000L, d.last().deltaMs) // 60 s - 50 s: mas lento
        assertTrue("los deltas crecen si vamos mas lentos", d.first().deltaMs <= d.last().deltaMs)
        assertEquals(d.sortedBy { it.tiempoMs }, d)
    }

    @Test
    fun `ir mas rapido que el record da delta negativo`() {
        val puntos = recta(41, 30.0) // 1 200 m en 40 s
        val record = pasadaA(20.0, 1_200.0) // 60 s
        val d = ConstructorDatosViaje.deltas(puntos, 1_000_000L, 1_040_000L, 1_200.0, 0.0, record, 60_000L)
        assertEquals(-20_000L, d.last().deltaMs)
        assertTrue(d.all { it.deltaMs <= 0L })
    }

    @Test
    fun `un tramo que empieza a mitad del tramo del record usa su parte de la curva`() {
        val puntos = recta(31, 20.0) // 600 m en 30 s
        val record = pasadaA(20.0, 2_000.0) // 100 s para 2 000 m
        // Trozo de 600 m desde el metro 800: el record lo hizo en 30 s.
        val d = ConstructorDatosViaje.deltas(puntos, 1_000_000L, 1_030_000L, 600.0, 800.0, record, 30_000L)
        assertEquals(0L, d.last().deltaMs)
        assertTrue(d.all { kotlin.math.abs(it.deltaMs) < 500L })
    }

    @Test
    fun `un record que no cubre el trozo no da deltas`() {
        val d =
            ConstructorDatosViaje.deltas(
                recta(61, 20.0),
                1_000_000L,
                1_060_000L,
                1_200.0,
                0.0,
                pasadaA(20.0, 400.0),
                20_000L,
            )
        assertTrue(d.isEmpty())
    }

    @Test
    fun `los deltas no pasan del maximo de muestras`() {
        val puntos = recta(3_001, 20.0)
        val record = pasadaA(24.0, 60_000.0)
        val d = ConstructorDatosViaje.deltas(puntos, 1_000_000L, 4_001_000L, 60_000.0, 0.0, record, 2_500_000L)
        assertTrue(d.size <= ConstructorDatosViaje.MAX_MUESTRAS_DELTA + 2)
    }

    @Test
    fun `las notas salen de la geometria del viaje con su instante`() {
        // Recta de 500 m, una curva de 90 grados a la derecha (radio 40 m) y otra recta de 500 m.
        val puntos = ArrayList<PuntoViaje>()
        var t = 0L

        fun anadir(
            lat: Double,
            lon: Double,
        ) {
            puntos += PuntoViaje(lat, lon, t, 15.0)
            t += 1_000L
        }
        val mLon = mPorGradoLat * cos(Math.toRadians(lat0))
        for (i in 0..50) anadir(lat0 + i * 10.0 / mPorGradoLat, lon0)
        val centroLat = lat0 + 500.0 / mPorGradoLat
        val centroLon = lon0 + 40.0 / mLon
        for (g in 1..90 step 3) {
            val a = Math.toRadians(g.toDouble())
            anadir(centroLat + 40.0 * sin(a) / mPorGradoLat, centroLon - 40.0 * cos(a) / mLon)
        }
        val ultLat = centroLat + 40.0 / mPorGradoLat
        val ultLon = centroLon
        for (i in 1..50) anadir(ultLat, ultLon + i * 10.0 / mLon)
        val notas = ConstructorDatosViaje.notas(puntos)
        assertTrue("debe haber al menos una nota de la curva", notas.isNotEmpty())
        val primera = notas.first()
        assertTrue(primera.texto, primera.texto.contains("derecha"))
        assertTrue(primera.tiempoMs in 30_000L..80_000L)
        assertTrue(primera.grado in 1..6)
    }

    @Test
    fun `con menos de dos puntos no hay notas`() {
        assertTrue(ConstructorDatosViaje.notas(recta(1, 10.0)).isEmpty())
    }

    @Test
    fun `las frases de las notas son las que canta el copiloto con el grado en cifra`() {
        fun nota(
            dir: Direccion,
            grado: Int?,
            vararg mod: Modificador,
        ) = Nota(0.0, 10.0, dir, grado, mod.toSet(), distanciaSiguienteM = 120, cuidado = true)
        assertEquals(
            "izquierda 2 abre",
            ConstructorDatosViaje.textoNota(nota(Direccion.IZQUIERDA, 2, Modificador.ABRE)),
        )
        assertEquals("horquilla derecha", ConstructorDatosViaje.textoNota(nota(Direccion.DERECHA, null)))
        assertEquals(
            "izquierda escuadra",
            ConstructorDatosViaje.textoNota(nota(Direccion.IZQUIERDA, 3, Modificador.ESCUADRA)),
        )
        assertEquals(1, ConstructorDatosViaje.gradoBolita(nota(Direccion.DERECHA, null)))
        assertEquals(1, ConstructorDatosViaje.gradoBolita(nota(Direccion.IZQUIERDA, 3, Modificador.ESCUADRA)))
        assertEquals(4, ConstructorDatosViaje.gradoBolita(nota(Direccion.DERECHA, 4)))
    }
}
