package app.trombito.rallycopilot.data.repeticion

import app.trombito.rallycopilot.domain.repeticion.MotivoFalloRepeticion
import app.trombito.rallycopilot.domain.repeticion.ProgresoRepeticion
import app.trombito.rallycopilot.motor.repeticion.OpcionesRepeticion
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class GeneradorRepeticionNoDisponibleTest {
    private val generador = GeneradorRepeticionNoDisponible()

    @Test
    fun `prepara diciendo que no esta disponible, sin prometer descargas`() =
        runBlocking {
            val prep = generador.preparar(7L, OpcionesRepeticion())
            assertFalse(prep.disponible)
            assertEquals(0, prep.megabytesFaltantes)
        }

    @Test
    fun `generar acaba enseguida con el fallo de no disponible`() =
        runBlocking {
            val pasos = generador.generar(7L, OpcionesRepeticion(), permitirDatosMoviles = true).toList()
            val esperado = ProgresoRepeticion.Fallo(MotivoFalloRepeticion.NO_DISPONIBLE)
            assertEquals(listOf<ProgresoRepeticion>(esperado), pasos)
            generador.cancelar()
        }
}
