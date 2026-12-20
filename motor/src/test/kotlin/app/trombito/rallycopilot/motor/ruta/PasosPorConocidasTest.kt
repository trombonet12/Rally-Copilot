package app.trombito.rallycopilot.motor.ruta

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.geo.Rumbo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class PasosPorConocidasTest {
    private val origen = PuntoGeo(39.60, 2.60)

    /** Metros hacia el este / norte de [origen] (plano local, suficiente para estos tests). */
    private fun p(
        esteM: Double,
        norteM: Double = 0.0,
    ) = PuntoGeo(origen.lat + norteM / M_POR_GRADO, origen.lon + esteM / (M_POR_GRADO * COS_LAT))

    /** La rápida: 20 km hacia el este, con un punto cada 500 m. */
    private val rapida = (0..40).map { p(it * 500.0) }

    /** Una vía recta de [desdeM] a [hastaM] hacia el este, a [norteM] de la rápida, con un punto cada 100 m. */
    private fun via(
        desdeM: Double,
        hastaM: Double,
        norteM: Double,
        sentidoUnico: SentidoPaso = SentidoPaso.AMBOS,
        alReves: Boolean = false,
    ): ViaConocida {
        val puntos = (0..((hastaM - desdeM) / 100.0).toInt()).map { p(desdeM + it * 100.0, norteM) }
        return ViaConocida(if (alReves) puntos.reversed() else puntos, sentidoUnico)
    }

    @Test
    fun `una vía conocida paralela a un kilómetro da un paso en su mitad con el rumbo de la marcha`() {
        val pasos = PasosPorConocidas.buscar(rapida, listOf(via(6_000.0, 10_000.0, norteM = 1_000.0)))

        val paso = pasos.single()
        assertEquals(8_000.0, (paso.punto.lon - origen.lon) * M_POR_GRADO * COS_LAT, 150.0)
        assertEquals(1_000.0, (paso.punto.lat - origen.lat) * M_POR_GRADO, 5.0)
        assertEquals(90.0, paso.rumboGrados, 3.0)
        assertEquals(4_000.0, paso.metrosConocidos, 150.0)
    }

    @Test
    fun `una vía conocida dibujada al revés da el rumbo de la marcha de la ruta`() {
        val paso = PasosPorConocidas.buscar(rapida, listOf(via(6_000.0, 10_000.0, 1_000.0, alReves = true))).single()

        assertEquals(90.0, paso.rumboGrados, 3.0)
    }

    @Test
    fun `una vía de sentido único contrario a la marcha no sirve`() {
        // Dibujada al revés (hacia el oeste) y solo hacia delante: la ruta va al este, no se puede usar.
        val contraria = via(6_000.0, 10_000.0, 1_000.0, SentidoPaso.SOLO_ADELANTE, alReves = true)
        assertTrue(PasosPorConocidas.buscar(rapida, listOf(contraria)).isEmpty())
        val buena = via(6_000.0, 10_000.0, 1_000.0, SentidoPaso.SOLO_ADELANTE)
        assertEquals(1, PasosPorConocidas.buscar(rapida, listOf(buena)).size)
        val atras = via(6_000.0, 10_000.0, 1_000.0, SentidoPaso.SOLO_ATRAS, alReves = true)
        assertEquals(1, PasosPorConocidas.buscar(rapida, listOf(atras)).size)
    }

    @Test
    fun `una vía que ya es la propia ruta no aporta nada`() {
        assertTrue(PasosPorConocidas.buscar(rapida, listOf(via(6_000.0, 10_000.0, norteM = 60.0))).isEmpty())
    }

    @Test
    fun `una vía fuera del corredor no sirve`() {
        assertTrue(PasosPorConocidas.buscar(rapida, listOf(via(6_000.0, 10_000.0, norteM = 9_000.0))).isEmpty())
    }

    @Test
    fun `una vía corta no compensa el desvío`() {
        assertTrue(PasosPorConocidas.buscar(rapida, listOf(via(6_000.0, 6_500.0, norteM = 1_000.0))).isEmpty())
    }

    @Test
    fun `una vía que cruza de través no sirve`() {
        val cruce = ViaConocida((0..30).map { p(10_000.0, -1_500.0 + it * 100.0) }, SentidoPaso.AMBOS)
        assertTrue(PasosPorConocidas.buscar(rapida, listOf(cruce)).isEmpty())
    }

    @Test
    fun `una vía antes del origen o pasado el destino no sirve`() {
        assertTrue(PasosPorConocidas.buscar(rapida, listOf(via(-3_000.0, 600.0, norteM = 1_000.0))).isEmpty())
        assertTrue(PasosPorConocidas.buscar(rapida, listOf(via(19_500.0, 23_000.0, norteM = 1_000.0))).isEmpty())
    }

    @Test
    fun `como mucho dos pasos y separados entre si`() {
        val vias =
            listOf(
                via(2_000.0, 5_000.0, 1_000.0), // 3 km
                via(2_500.0, 5_500.0, 1_800.0), // 3 km, al lado de la anterior
                via(12_000.0, 14_500.0, -1_200.0), // 2,5 km, lejos
                via(15_000.0, 16_200.0, 1_500.0), // 1,2 km
            )
        val pasos = PasosPorConocidas.buscar(rapida, vias)

        assertEquals(2, pasos.size)
        assertTrue(pasos[0].metrosConocidos >= pasos[1].metrosConocidos)
        val e0 = (pasos[0].punto.lon - origen.lon) * M_POR_GRADO * COS_LAT
        val e1 = (pasos[1].punto.lon - origen.lon) * M_POR_GRADO * COS_LAT
        assertTrue(abs(e0 - e1) >= PasosPorConocidas.SEPARACION_M)
    }

    @Test
    fun `sin vías conocidas o con una rápida degenerada no hay pasos`() {
        assertTrue(PasosPorConocidas.buscar(rapida, emptyList()).isEmpty())
        assertTrue(PasosPorConocidas.buscar(listOf(origen), listOf(via(0.0, 5_000.0, 1_000.0))).isEmpty())
        assertTrue(PasosPorConocidas.buscar(emptyList(), listOf(via(0.0, 5_000.0, 1_000.0))).isEmpty())
    }

    @Test
    fun `el rumbo sigue la vía y no la ruta cuando esta se curva`() {
        // Vía que sube hacia el noreste: el rumbo de paso es el suyo (~45°), en el sentido de la marcha.
        val diagonal = ViaConocida((0..40).map { p(6_000.0 + it * 100.0, 800.0 + it * 100.0) }, SentidoPaso.AMBOS)
        val paso = PasosPorConocidas.buscar(rapida, listOf(diagonal)).single()
        assertEquals(Rumbo.entre(diagonal.puntos[19], diagonal.puntos[21]), paso.rumboGrados, 5.0)
    }

    private companion object {
        const val M_POR_GRADO = 111_195.0
        val COS_LAT = Math.cos(Math.toRadians(39.60))
    }
}
