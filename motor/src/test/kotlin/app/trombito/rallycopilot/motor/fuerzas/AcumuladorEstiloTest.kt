package app.trombito.rallycopilot.motor.fuerzas

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AcumuladorEstiloTest {
    private val acumulador = AcumuladorEstilo()
    private var t = 0L

    /** Una fijación por segundo a [v] m/s con la fuerza dada. */
    private fun paso(
        long: Float = 0f,
        lat: Float = 0f,
        v: Double = 20.0,
        limite: Int? = null,
    ) {
        t += 1_000
        acumulador.anadir(t, v, MuestraG(long, lat, t), limite)
    }

    @Test
    fun `sin datos el resumen esta vacio y la suavidad es 100`() {
        val r = acumulador.resumen()

        assertEquals(0.0, r.segundos, 0.0)
        assertEquals(0, r.frenadasBruscas + r.aceleracionesBruscas + r.curvasBruscas)
        assertEquals(100, r.suavidad)
        assertEquals(0f, r.fraccionSobreLimite, 0f)
        assertEquals(0f, r.excesoMedioKmh, 0f)
    }

    @Test
    fun `tiempo y distancia suman los intervalos entre fijaciones`() {
        acumulador.anadir(0, 10.0, null, null) // la primera no tiene intervalo
        repeat(10) { paso(v = 10.0) }

        val r = acumulador.resumen()
        assertEquals(10.0, r.segundos, 1e-9)
        assertEquals(100.0, r.distanciaM, 1e-9)
    }

    @Test
    fun `un hueco de mas de 5 s no cuenta como tiempo conducido`() {
        acumulador.anadir(0, 10.0, null, null)
        acumulador.anadir(60_000, 10.0, null, null)
        acumulador.anadir(61_000, 10.0, null, null)

        assertEquals(1.0, acumulador.resumen().segundos, 1e-9)
    }

    @Test
    fun `cada frenada brusca cuenta una vez hasta que baja del umbral`() {
        paso(long = -0.31f)
        paso(long = -0.45f) // la misma frenada
        paso(long = -0.29f) // se acaba
        paso(long = -0.30f) // exactamente en el umbral: otra
        paso(long = 0f)
        paso(long = -0.5f) // y otra

        val r = acumulador.resumen()
        assertEquals(3, r.frenadasBruscas)
        assertEquals(0.5f, r.maxFrenadaG, 1e-6f)
    }

    @Test
    fun `aceleraciones y curvas con sus umbrales`() {
        paso(long = 0.24f, lat = 0.34f) // por debajo de ambos
        paso(long = 0.25f, lat = -0.35f) // justo en ambos
        paso(long = 0.40f, lat = -0.50f) // mismos eventos
        paso(long = 0f, lat = 0f)
        paso(long = 0.26f, lat = 0.36f) // otros dos

        val r = acumulador.resumen()
        assertEquals(2, r.aceleracionesBruscas)
        assertEquals(2, r.curvasBruscas)
        assertEquals(0.40f, r.maxAceleracionG, 1e-6f)
        assertEquals(0.50f, r.maxLateralG, 1e-6f)
        assertEquals(0f, r.maxFrenadaG, 0f)
    }

    @Test
    fun `una frenada suave no cuenta aunque sea la mayor`() {
        paso(long = -0.2f)

        val r = acumulador.resumen()
        assertEquals(0, r.frenadasBruscas)
        assertEquals(0.2f, r.maxFrenadaG, 1e-6f)
    }

    @Test
    fun `sobre el limite cuenta solo con limite conocido y mas de 5 km h de margen`() {
        acumulador.anadir(0, 0.0, null, null)
        paso(v = 80 / 3.6, limite = 90) // dentro
        paso(v = 94 / 3.6, limite = 90) // 4 km/h sobre: dentro del margen, no cuenta
        paso(v = 100 / 3.6, limite = 90) // 10 sobre
        paso(v = 110 / 3.6, limite = 90) // 20 sobre
        paso(v = 200 / 3.6, limite = null) // sin limite: ni cuenta ni suma tiempo con limite

        val r = acumulador.resumen()
        assertEquals(4.0, r.segundosConLimite, 1e-9)
        assertEquals(2.0, r.segundosSobreLimite, 1e-9)
        assertEquals(0.5f, r.fraccionSobreLimite, 1e-6f)
        assertEquals(15f, r.excesoMedioKmh, 1e-3f)
    }

    @Test
    fun `el percentil 95 sale de la fuerza total`() {
        repeat(95) { paso(long = 0.10f) }
        repeat(5) { paso(long = 0.40f, lat = 0.30f) } // 0,5 g

        assertEquals(0.10, acumulador.percentil95G(), 0.011)
    }

    @Test
    fun `la fuerza total usa los dos ejes`() {
        repeat(100) { paso(long = 0.3f, lat = 0.4f) } // 0,5 g

        assertEquals(0.5, acumulador.percentil95G(), 0.011)
    }

    @Test
    fun `suavidad vale 100 sin eventos y con fuerzas bajas`() {
        assertEquals(100, Suavidad.calcular(eventos = 0, distanciaM = 50_000.0, p95G = 0.05))
        assertEquals(100, Suavidad.calcular(eventos = 0, distanciaM = 50_000.0, p95G = 0.10))
    }

    @Test
    fun `suavidad penaliza los eventos por cien km hasta 50 puntos`() {
        // 15 eventos en 100 km = 15 por 100 km: mitad de la pena.
        assertEquals(75, Suavidad.calcular(eventos = 15, distanciaM = 100_000.0, p95G = 0.0))
        assertEquals(50, Suavidad.calcular(eventos = 30, distanciaM = 100_000.0, p95G = 0.0))
        assertEquals(50, Suavidad.calcular(eventos = 3_000, distanciaM = 100_000.0, p95G = 0.0))
    }

    @Test
    fun `suavidad penaliza el percentil 95 entre 0,10 y 0,45 g`() {
        assertEquals(75, Suavidad.calcular(eventos = 0, distanciaM = 10_000.0, p95G = 0.275))
        assertEquals(50, Suavidad.calcular(eventos = 0, distanciaM = 10_000.0, p95G = 0.45))
        assertEquals(50, Suavidad.calcular(eventos = 0, distanciaM = 10_000.0, p95G = 1.0))
    }

    @Test
    fun `suavidad puede llegar a 0 y los viajes cortos cuentan como 1 km`() {
        assertEquals(0, Suavidad.calcular(eventos = 100, distanciaM = 1_000.0, p95G = 0.8))
        // 3 eventos en 200 m se miden como en 1 km: 300 por 100 km, pena maxima.
        assertEquals(50, Suavidad.calcular(eventos = 3, distanciaM = 200.0, p95G = 0.0))
    }

    @Test
    fun `el resumen lleva la suavidad calculada`() {
        // 100 s a 20 m/s = 2 km; 1 frenada y 1 curva = 1 por km = 100 por 100 km: pena maxima de eventos.
        repeat(98) { paso(long = 0.05f) }
        paso(long = -0.4f)
        paso(lat = 0.4f)

        val r = acumulador.resumen()
        assertEquals(2, r.frenadasBruscas + r.curvasBruscas)
        assertEquals(50, r.suavidad)
    }

    // LongParameterList: helper de prueba que construye un ResumenEstilo completo (12 campos, ya agrupados en Triple).
    @Suppress("LongParameterList")
    private fun resumen(
        segundos: Double,
        distanciaM: Double,
        maximos: Triple<Float, Float, Float>,
        eventos: Triple<Int, Int, Int>,
        tiemposLimite: Triple<Double, Double, Double>,
        suavidad: Int,
    ) = ResumenEstilo(
        segundos = segundos,
        distanciaM = distanciaM,
        maxFrenadaG = maximos.first,
        maxAceleracionG = maximos.second,
        maxLateralG = maximos.third,
        frenadasBruscas = eventos.first,
        aceleracionesBruscas = eventos.second,
        curvasBruscas = eventos.third,
        segundosConLimite = tiemposLimite.first,
        segundosSobreLimite = tiemposLimite.second,
        excesoKmhSegundos = tiemposLimite.third,
        suavidad = suavidad,
    )

    @Test
    fun `combinar suma y toma maximos`() {
        val a = resumen(100.0, 3_000.0, Triple(0.4f, 0.2f, 0.3f), Triple(2, 1, 0), Triple(80.0, 8.0, 80.0), 80)
        val b = resumen(50.0, 1_000.0, Triple(0.3f, 0.35f, 0.2f), Triple(1, 0, 4), Triple(20.0, 2.0, 40.0), 40)

        val r = checkNotNull(ResumenEstilo.combinar(listOf(a, b)))

        assertEquals(150.0, r.segundos, 1e-9)
        assertEquals(4_000.0, r.distanciaM, 1e-9)
        assertEquals(0.4f, r.maxFrenadaG, 0f)
        assertEquals(0.35f, r.maxAceleracionG, 0f)
        assertEquals(0.3f, r.maxLateralG, 0f)
        assertEquals(3, r.frenadasBruscas)
        assertEquals(1, r.aceleracionesBruscas)
        assertEquals(4, r.curvasBruscas)
        assertEquals(0.1f, r.fraccionSobreLimite, 1e-6f)
        assertEquals(12f, r.excesoMedioKmh, 1e-4f) // (80 + 40) / 10 s
        assertEquals(70, r.suavidad) // (80·3 + 40·1) / 4
    }

    @Test
    fun `combinar sin viajes es nulo y con uno devuelve el mismo`() {
        assertNull(ResumenEstilo.combinar(emptyList()))
        val uno = acumulador.also { repeat(3) { paso() } }.resumen()

        assertEquals(uno, ResumenEstilo.combinar(listOf(uno)))
    }
}
