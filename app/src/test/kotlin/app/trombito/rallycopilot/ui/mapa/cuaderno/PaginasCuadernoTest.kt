package app.trombito.rallycopilot.ui.mapa.cuaderno

import app.trombito.rallycopilot.motor.notas.Aviso
import app.trombito.rallycopilot.motor.notas.ElementoHoja
import app.trombito.rallycopilot.motor.notas.NotaVisible
import app.trombito.rallycopilot.motor.notas.TipoAviso
import app.trombito.rallycopilot.ui.navegacion.notas.deNota
import app.trombito.rallycopilot.ui.navegacion.notas.nota
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** La lógica de las páginas del cuaderno: se acumulan las notas vistas y las páginas no se mueven al avanzar. */
class PaginasCuadernoTest {
    private val hoja: List<ElementoHoja> = List(20) { deNota(nota(1 + it % 6, posicionM = 100.0 * (it + 1))) }

    private fun ventana(
        desde: Int,
        n: Int = 8,
    ) = hoja.drop(desde).take(n).mapIndexed { i, e -> NotaVisible(e, 100.0 * (i + 1), i == 0) }

    @Test
    fun `al avanzar se acumulan las notas y las ya cantadas siguen en su sitio`() {
        val acumulador = AcumuladorCuaderno()
        acumulador.fusionar(ventana(0))
        val tras = acumulador.fusionar(ventana(5))
        assertEquals(hoja.take(13), tras)
        assertEquals(0, acumulador.generacion)
    }

    @Test
    fun `la nota actual es la primera de la ventana y su pagina cambia al cruzar la sexta`() {
        val acumulador = AcumuladorCuaderno()
        val v0 = ventana(0)
        assertEquals(0, paginaDeLaActual(entradasCuaderno(acumulador.fusionar(v0), v0)))
        val v5 = ventana(5)
        assertEquals(0, paginaDeLaActual(entradasCuaderno(acumulador.fusionar(v5), v5)))
        val v6 = ventana(6)
        val entradas = entradasCuaderno(acumulador.fusionar(v6), v6)
        assertEquals(1, paginaDeLaActual(entradas))
        assertEquals(6, entradas.indexOfFirst { it.actual })
        assertEquals(3, totalPaginas(entradas))
    }

    @Test
    fun `una ventana que no encaja empieza el cuaderno de nuevo`() {
        val acumulador = AcumuladorCuaderno()
        acumulador.fusionar(ventana(10))
        val otraRuta = listOf(NotaVisible(deNota(nota(3, posicionM = 40.0)), 40.0, true))
        assertEquals(otraRuta.map { it.elemento }, acumulador.fusionar(otraRuta))
        assertEquals(1, acumulador.generacion)
    }

    @Test
    fun `un aviso y una nota en la misma posicion no rompen la fusion`() {
        val aviso = ElementoHoja.DeAviso(Aviso(300.0, TipoAviso.PUENTE))
        val curva = deNota(nota(3, posicionM = 300.0))
        assertEquals(listOf(aviso, curva), fusionarElementos(listOf(aviso), listOf(aviso, curva)))
    }

    @Test
    fun `sin notas por delante el cuaderno se vacia y sin ventana previa no hay nada que fusionar`() {
        val acumulador = AcumuladorCuaderno()
        acumulador.fusionar(ventana(0))
        assertEquals(emptyList<ElementoHoja>(), acumulador.fusionar(emptyList()))
        assertNull(fusionarElementos(listOf(hoja[5]), listOf(hoja[0])))
    }
}
