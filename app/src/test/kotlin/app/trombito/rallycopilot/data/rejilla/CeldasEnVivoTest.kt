package app.trombito.rallycopilot.data.rejilla

import app.trombito.rallycopilot.domain.comunidad.CeldaEnCurso
import app.trombito.rallycopilot.domain.comunidad.EstadoComunidad
import app.trombito.rallycopilot.domain.comunidad.Miembro
import app.trombito.rallycopilot.domain.comunidad.ProveedorCeldaEnCurso
import app.trombito.rallycopilot.domain.comunidad.PuestoCelda
import app.trombito.rallycopilot.domain.comunidad.PuestoProvisional
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.geo.longitudMetros
import app.trombito.rallycopilot.motor.rejilla.CeldaRejilla
import app.trombito.rallycopilot.motor.rejilla.SentidoCelda
import app.trombito.rallycopilot.motor.tramos.MarcaTiempo
import app.trombito.rallycopilot.motor.tramos.Pasada
import app.trombito.rallycopilot.motor.velocidad.Fijacion
import app.trombito.rallycopilot.ui.comunidad.EjemploComunidad
import app.trombito.rallycopilot.ui.comunidad.FalsoRepositorioComunidad
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Celda en curso de la conducción (seguimiento + publicación) y puesto provisional frente al grupo. */
@OptIn(ExperimentalCoroutinesApi::class)
class CeldasEnVivoTest {
    private val metrosPorGrado = Math.toRadians(PuntoGeo.RADIO_TIERRA_M)

    private fun enCarretera(metros: Double) = PuntoGeo(39.5 + metros / metrosPorGrado, 2.6)

    private val traza = (0..400).map { enCarretera(it * 5.0) }
    private val celda =
        CeldaRejilla(
            "es.07.ma-10.c.001",
            "Ma-10",
            SentidoCelda.CRECIENTE,
            "Ma-10 · km 1",
            null,
            null,
            traza.longitudMetros(),
            "h1",
            traza,
        )

    private var datos: DatosRejilla? = DatosRejilla(listOf(celda))
    private val fuente =
        object : FuenteRejilla {
            override suspend fun datos(): DatosRejilla? = datos
        }

    /** Fijaciones a 20 m/s (una por segundo) desde la salida hasta [hastaM]. */
    private fun viaje(hastaM: Double): List<Fijacion> =
        (0..(hastaM / VELOCIDAD_MS).toInt()).map { k ->
            Fijacion(enCarretera(k * VELOCIDAD_MS), k * 1000L, null, null, null)
        }

    @Test
    fun `publica la celda en curso con su progreso y su parcial y la retira al cerrar`() =
        runBlocking {
            val publicadas = mutableListOf<CeldaEnCurso?>()
            val seguimiento = SeguimientoCeldasEnVivo(fuente, { publicadas += it })
            seguimiento.preparar()

            viaje(1000.0).forEach(seguimiento::alFijar)

            val ultima = publicadas.last()
            assertEquals(celda.id, ultima?.celdaId)
            assertEquals("Ma-10 · km 1", ultima?.nombre)
            assertEquals(1000.0, ultima?.distanciaM ?: 0.0, 15.0)
            assertEquals(celda.longitudM, ultima?.longitudM ?: 0.0, 0.001)
            assertEquals(50_000.0, (ultima?.parcialMs ?: 0L).toDouble(), 1500.0)

            seguimiento.cerrar()
            assertNull(publicadas.last())
        }

    @Test
    fun `sin rejilla descargada no publica nada`() =
        runBlocking {
            datos = null
            val publicadas = mutableListOf<CeldaEnCurso?>()
            val seguimiento = SeguimientoCeldasEnVivo(fuente, { publicadas += it })
            seguimiento.preparar()

            viaje(500.0).forEach(seguimiento::alFijar)
            seguimiento.cerrar()

            assertEquals(emptyList<CeldaEnCurso?>(), publicadas)
        }

    @Test
    fun `el cierre tardio de una sesion anterior no borra la celda de la nueva`() =
        runBlocking {
            val enVivo = CeldasEnVivo(fuente)
            val vieja = enVivo.nuevaSesion()
            val nueva = enVivo.nuevaSesion()
            vieja.preparar()
            nueva.preparar()

            viaje(500.0).forEach(vieja::alFijar)
            viaje(800.0).forEach(nueva::alFijar)
            assertNotNull(enVivo.celda.value)

            vieja.cerrar()
            assertNotNull(enVivo.celda.value)

            nueva.cerrar()
            assertNull(enVivo.celda.value)
        }

    private fun curva(totalMs: Long) =
        Pasada(celda.id, listOf(MarcaTiempo(0.0, 0), MarcaTiempo(celda.longitudM, totalMs)), totalMs)

    private fun puestoCon(vararg rivales: Pair<Miembro, Long>) =
        EjemploComunidad.clasificacion(
            celda.id,
            celda.nombre,
            *rivales
                .mapIndexed {
                    i,
                    (miembro, total),
                    ->
                    PuestoCelda(i + 1, miembro, total, 0L, "2026-11-20", curva(total))
                }.toTypedArray(),
        )

    private val enCurso = CeldaEnCurso(celda.id, celda.nombre, celda.longitudM / 2, celda.longitudM, 30_000)

    @Test
    fun `el puesto provisional cuenta solo a los demas miembros e ignora mi propia marca`() {
        val miembros = listOf(EjemploComunidad.yo, EjemploComunidad.ana, EjemploComunidad.luis)
        val grupo = EjemploComunidad.grupo(miembros = miembros)
        // A mitad de celda: Ana iba a 25 s (más rápida), Luis a 40 s; yo llevo 30 s. Mi propia marca (20 s) no cuenta.
        val clasificacion =
            puestoCon(
                EjemploComunidad.yo to 40_000L,
                EjemploComunidad.ana to 50_000L,
                EjemploComunidad.luis to 80_000L,
            )

        val puesto = puestoProvisional(enCurso, mapOf(grupo to clasificacion), EjemploComunidad.yo)

        assertEquals(2, puesto?.puesto)
        assertEquals(3, puesto?.participantes)
        assertEquals(EjemploComunidad.ana, puesto?.lider)
        assertEquals(5_000L, puesto?.diferenciaLiderMs)
        assertEquals(grupo.nombre, puesto?.grupo)
    }

    @Test
    fun `sin otros miembros con tiempo o sin identidad no hay puesto`() {
        val grupo = EjemploComunidad.grupo()
        val soloYo = puestoCon(EjemploComunidad.yo to 40_000L)
        assertNull(puestoProvisional(enCurso, mapOf(grupo to soloYo), EjemploComunidad.yo))
        assertNull(puestoProvisional(enCurso, mapOf(grupo to puestoCon(EjemploComunidad.ana to 50_000L)), null))
        assertNull(puestoProvisional(enCurso, emptyMap(), EjemploComunidad.yo))
    }

    @Test
    fun `con varios grupos manda el que mas participantes tiene`() {
        val pequeno = EjemploComunidad.grupo(id = "1111111111111111", nombre = "Dos")
        val grande = EjemploComunidad.grupo(id = "2222222222222222", nombre = "Cuatro")
        val clasificaciones =
            mapOf(
                pequeno to puestoCon(EjemploComunidad.ana to 50_000L),
                grande to puestoCon(EjemploComunidad.ana to 50_000L, EjemploComunidad.luis to 60_000L),
            )

        assertEquals("Cuatro", puestoProvisional(enCurso, clasificaciones, EjemploComunidad.yo)?.grupo)
    }

    @Test
    fun `el flujo publica el puesto mientras hay celda y lo retira al salir de ella`() =
        runTest {
            val celdas = FalsoCeldas()
            val grupo = EjemploComunidad.grupo()
            val comunidad =
                FalsoRepositorioComunidad(
                    EstadoComunidad(normasAceptadas = true, yo = EjemploComunidad.yo),
                    listOf(grupo),
                )
            val clasificacion = puestoCon(EjemploComunidad.ana to 50_000L)
            comunidad.clasificaciones.value = mapOf(celda.id to mapOf(grupo to clasificacion))
            val alcance = backgroundScope + UnconfinedTestDispatcher(testScheduler)
            val proveedor = PuestoProvisionalEnVivo(celdas, comunidad, alcance)
            var ultimo: PuestoProvisional? = null
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { proveedor.puesto.collect { ultimo = it } }

            assertNull(ultimo)
            celdas.actual.value = enCurso
            assertEquals(2, ultimo?.puesto)
            celdas.actual.value = null
            assertNull(ultimo)
        }

    private class FalsoCeldas : ProveedorCeldaEnCurso {
        val actual = MutableStateFlow<CeldaEnCurso?>(null)
        override val celda: StateFlow<CeldaEnCurso?> = actual
    }

    private companion object {
        const val VELOCIDAD_MS = 20.0
    }
}
