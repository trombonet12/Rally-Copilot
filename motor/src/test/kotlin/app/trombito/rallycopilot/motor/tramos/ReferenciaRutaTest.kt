package app.trombito.rallycopilot.motor.tramos

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReferenciaRutaTest {
    private val origen = PuntoGeo(39.70, 2.70)

    /** Trozo de tramo que la ruta recorre de [desdeM] a [hastaM]; por defecto desde la salida del tramo. */
    private fun trozo(
        id: String,
        desdeM: Double,
        hastaM: Double,
        tramoDesdeM: Double = 0.0,
    ) = TramoEnCamino(
        tramoId = id,
        desdeM = desdeM,
        hastaM = hastaM,
        geometria = emptyList(),
        salida = origen,
        meta = origen,
        empiezaEnSalida = tramoDesdeM == 0.0,
        acabaEnMeta = true,
        tramoDesdeM = tramoDesdeM,
        tramoHastaM = tramoDesdeM + (hastaM - desdeM),
    )

    /** Pasada de [longitudM] a [velocidadMs] m/s con una marca cada 100 m. */
    private fun pasada(
        id: String,
        velocidadMs: Double,
        longitudM: Double,
    ): Pasada {
        val distancias = generateSequence(0.0) { it + 100.0 }.takeWhile { it < longitudM }.toList() + longitudM
        val marcas = distancias.map { MarcaTiempo(it, Math.round(it / velocidadMs * 1000.0)) }
        return Pasada(id, marcas, marcas.last().tMs)
    }

    private fun viaje(
        id: String,
        desdeM: Double,
        hastaM: Double,
        velocidadMs: Double,
        media: Double? = null,
    ) = FuenteEnRuta(
        trozo = trozo(id, desdeM, hastaM),
        record = pasada(id, velocidadMs, hastaM - desdeM),
        media = media?.let { pasada(id, it, hastaM - desdeM) },
        esViaje = true,
    )

    private fun via(
        id: String,
        desdeM: Double,
        hastaM: Double,
        velocidadMs: Double,
    ) = FuenteEnRuta(trozo(id, desdeM, hastaM), pasada(id, velocidadMs, hastaM - desdeM))

    @Test
    fun `un viaje que cubre la ruta es el fantasma y acaba en la meta 10 m antes del final`() {
        val ref = ReferenciaDeRuta.construir(listOf(viaje("V", 0.0, 3_000.0, 20.0)))!!

        assertEquals("V", ref.id)
        assertEquals(0.0, ref.desdeM, 1e-6)
        assertEquals(3_000.0, ref.hastaM, 1e-3)
        assertEquals(
            2_990.0,
            ref.record.tiempos
                .last()
                .distanciaM,
            1e-6,
        )
        assertEquals(149_500.0, ref.record.totalMs.toDouble(), 5.0)
        assertEquals("V", ref.record.tramoId)
        assertNull(ref.media)
        assertTrue(ref.cortesVia.isEmpty())
    }

    @Test
    fun `un tramo de via mas rapido manda en su trozo y da un corte`() {
        val ref =
            ReferenciaDeRuta.construir(
                listOf(viaje("V", 0.0, 3_000.0, 20.0), via("A", 1_000.0, 2_000.0, 25.0)),
            )!!

        assertEquals("V+A", ref.id)
        // 1000 m a 20 m/s (50 s) + 1000 m a 25 m/s (40 s) + 990 m a 20 m/s (49,5 s)
        assertEquals(139_500.0, ref.record.totalMs.toDouble(), 10.0)
        assertEquals(90_000.0, ref.record.tiempoEn(2_000.0)!!, 10.0)
        assertEquals(2_000.0, ref.cortesVia.getValue("A")!!, 0.1)
    }

    @Test
    fun `un tramo de via mas lento no sustituye al viaje pero sigue dando su corte`() {
        val ref =
            ReferenciaDeRuta.construir(
                listOf(viaje("V", 0.0, 3_000.0, 20.0), via("A", 1_000.0, 2_000.0, 10.0)),
            )!!

        assertEquals("V", ref.id)
        assertEquals(149_500.0, ref.record.totalMs.toDouble(), 10.0)
        assertEquals(2_000.0, ref.cortesVia.getValue("A")!!, 0.1)
    }

    @Test
    fun `un hueco entre dos tramos se rellena a la velocidad media de los vecinos sea cual sea su tamano`() {
        val ref =
            ReferenciaDeRuta.construir(
                listOf(via("A", 0.0, 1_000.0, 20.0), via("B", 3_000.0, 4_000.0, 10.0)),
            )!!

        assertEquals("A+B", ref.id)
        assertEquals(0.0, ref.desdeM, 1e-6)
        assertEquals(4_000.0, ref.hastaM, 1e-3)
        // 2000 m de hueco a la media de A y B: 2000 m en 150 s
        assertEquals(125_000.0, ref.record.tiempoEn(2_000.0)!!, 20.0)
        assertEquals(299_000.0, ref.record.totalMs.toDouble(), 100.0)
    }

    @Test
    fun `el fantasma empieza donde empieza lo conocido y acaba donde acaba`() {
        val ref = ReferenciaDeRuta.construir(listOf(via("A", 500.0, 1_500.0, 20.0)))!!

        assertEquals(500.0, ref.desdeM, 1e-6)
        assertEquals(1_500.0, ref.hastaM, 1e-3)
        assertEquals(
            990.0,
            ref.record.tiempos
                .last()
                .distanciaM,
            1e-6,
        )
    }

    @Test
    fun `lo que la pasada no llega a medir queda fuera del fantasma`() {
        val fuente =
            FuenteEnRuta(trozo("V", 0.0, 3_000.0), pasada("V", 20.0, 2_000.0), esViaje = true)
        val ref = ReferenciaDeRuta.construir(listOf(fuente))!!

        assertEquals(2_000.0, ref.hastaM, 1e-3)
    }

    @Test
    fun `la media usa las pasadas medias de las mismas fuentes`() {
        val ref = ReferenciaDeRuta.construir(listOf(viaje("V", 0.0, 2_000.0, 20.0, media = 10.0)))!!

        assertNotNull(ref.media)
        assertEquals(50_000.0, ref.record.tiempoEn(1_000.0)!!, 5.0)
        assertEquals(100_000.0, ref.media!!.tiempoEn(1_000.0)!!, 5.0)
        assertEquals(
            ref.record.tiempos
                .last()
                .distanciaM,
            ref.media!!
                .tiempos
                .last()
                .distanciaM,
            1e-6,
        )
    }

    @Test
    fun `sin pasada media o con una igual al record no hay segundo fantasma`() {
        val sinMedia = ReferenciaDeRuta.construir(listOf(viaje("V", 0.0, 2_000.0, 20.0)))!!
        val igual = ReferenciaDeRuta.construir(listOf(viaje("V", 0.0, 2_000.0, 20.0, media = 20.0)))!!

        assertNull(sinMedia.media)
        assertNull(igual.media)
    }

    @Test
    fun `sin fuentes utiles no hay referencia`() {
        assertNull(ReferenciaDeRuta.construir(emptyList()))
    }

    @Test
    fun `elegirViaje se queda con el que cubre mas ruta`() {
        val candidatos = listOf(trozo("corto", 0.0, 2_000.0), trozo("largo", 0.0, 3_000.0))

        val elegido = ReferenciaDeRuta.elegirViaje(candidatos) { pasada(it, 20.0, 3_000.0) }

        assertEquals("largo", elegido)
    }

    @Test
    fun `elegirViaje con cobertura equivalente prefiere el mas rapido`() {
        val candidatos = listOf(trozo("lento", 0.0, 3_000.0), trozo("rapido", 0.0, 2_980.0))

        val elegido =
            ReferenciaDeRuta.elegirViaje(candidatos) { pasada(it, if (it == "rapido") 25.0 else 20.0, 3_000.0) }

        assertEquals("rapido", elegido)
    }

    @Test
    fun `elegirViaje ignora los viajes sin pasada y devuelve null si no queda ninguno`() {
        val candidatos = listOf(trozo("sin", 0.0, 3_000.0), trozo("con", 0.0, 1_000.0))

        val elegido = ReferenciaDeRuta.elegirViaje(candidatos) { if (it == "con") pasada(it, 20.0, 1_000.0) else null }
        assertEquals("con", elegido)
        assertNull(ReferenciaDeRuta.elegirViaje(candidatos) { null })
        assertNull(ReferenciaDeRuta.elegirViaje(emptyList()) { pasada(it, 20.0, 1_000.0) })
    }
}
