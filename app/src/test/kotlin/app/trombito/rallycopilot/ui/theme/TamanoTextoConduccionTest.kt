package app.trombito.rallycopilot.ui.theme

import app.trombito.rallycopilot.domain.ajustes.TamanoTextoConduccion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Del paso del ajuste «Tamaño del texto de conducción» a los factores del cartel de maniobra y de las notas. */
class TamanoTextoConduccionTest {
    @Test
    fun `Normal es el tamano de la 2_5 y los pasos suben de uno en uno`() {
        assertEquals(1f, TamanoTextoConduccion.NORMAL.factorCartel(), 0f)
        assertEquals(1f, TamanoTextoConduccion.NORMAL.factorNotas(), 0f)
        TamanoTextoConduccion.entries.zipWithNext().forEach { (menor, mayor) ->
            assertTrue("$menor -> $mayor: cartel", mayor.factorCartel() > menor.factorCartel())
            assertTrue("$menor -> $mayor: notas", mayor.factorNotas() > menor.factorNotas())
        }
    }

    @Test
    fun `el tamano por defecto es Grande, el cartel bastante mas grande y las notas algo mas`() {
        assertEquals(TamanoTextoConduccion.GRANDE, TamanoTextoConduccion.PREDETERMINADO)
        assertEquals(1.4f, TamanoTextoConduccion.PREDETERMINADO.factorCartel(), 0f)
        assertEquals(1.17f, TamanoTextoConduccion.PREDETERMINADO.factorNotas(), 0f)
        // El cartel crece más que las notas en todos los pasos (pidió Joan el cartel bastante más grande).
        TamanoTextoConduccion.entries.drop(1).forEach {
            assertTrue("$it", it.factorCartel() > it.factorNotas())
        }
    }

    @Test
    fun `el paso se reconoce por su nombre y un nombre desconocido o ausente no es ninguno`() {
        TamanoTextoConduccion.entries.forEach {
            assertEquals(it, TamanoTextoConduccion.desdeCodigo(it.name))
        }
        assertNull(TamanoTextoConduccion.desdeCodigo("ENORME"))
        assertNull(TamanoTextoConduccion.desdeCodigo(null))
    }
}
