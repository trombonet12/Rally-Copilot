package app.trombito.rallycopilot.motor.mapa

import app.trombito.rallycopilot.motor.notas.Aviso
import app.trombito.rallycopilot.motor.notas.Direccion
import app.trombito.rallycopilot.motor.notas.ElementoHoja
import app.trombito.rallycopilot.motor.notas.HojaNotas
import app.trombito.rallycopilot.motor.notas.Modificador
import app.trombito.rallycopilot.motor.notas.Nota
import app.trombito.rallycopilot.motor.notas.TipoAviso
import app.trombito.rallycopilot.motor.ruta.Maniobra
import app.trombito.rallycopilot.motor.ruta.TipoManiobra
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ZoomContextualTest {
    private val delta = 1e-9
    private val zoom = ZoomContextual()

    private fun ctx(
        maniobra: Double? = null,
        cerrada: Double? = null,
        curva: Double? = cerrada,
    ) = ContextoZoom(maniobra, cerrada, curva)

    private fun curva(
        inicio: Double,
        grado: Int?,
        fin: Double = inicio + 40.0,
    ) = ElementoHoja.DeNota(Nota(inicio, fin, Direccion.DERECHA, grado))

    private fun maniobra(tipo: TipoManiobra) = Maniobra(tipo, "", emptyList(), 0, 1, 10.0, 1.0, null)

    @Test
    fun `una curva cerrada a menos de 300 m acerca la camara 1,5`() {
        assertEquals(1.5, zoom.ajuste(60.0, ctx(cerrada = 250.0)), delta)
    }

    @Test
    fun `una maniobra guiada a menos de 300 m tambien acerca`() {
        assertEquals(1.5, zoom.ajuste(50.0, ctx(maniobra = 120.0)), delta)
    }

    @Test
    fun `una curva cerrada lejana no acerca`() {
        assertEquals(0.0, zoom.ajuste(50.0, ctx(cerrada = 500.0)), delta)
    }

    @Test
    fun `en una recta sin nada en un kilometro y deprisa se aleja 1`() {
        assertEquals(-1.0, zoom.ajuste(100.0, ctx()), delta)
        assertEquals(-1.0, ZoomContextual().ajuste(100.0, ctx(curva = 1_200.0, cerrada = null)), delta)
    }

    @Test
    fun `despacio no se aleja aunque no haya nada`() {
        assertEquals(0.0, zoom.ajuste(40.0, ctx()), delta)
    }

    @Test
    fun `si hay una curva suave a menos de un kilometro no se aleja ni se acerca`() {
        assertEquals(0.0, zoom.ajuste(100.0, ctx(curva = 600.0, cerrada = null)), delta)
    }

    @Test
    fun `sin datos no cambia nada`() {
        assertEquals(0.0, zoom.ajuste(100.0, null), delta)
    }

    @Test
    fun `lo cercano manda sobre alejar`() {
        assertEquals(1.5, zoom.ajuste(120.0, ctx(cerrada = 100.0)), delta)
    }

    @Test
    fun `a mucha velocidad el umbral de cerca crece con lo que se recorre en 10 s`() {
        // 144 km/h = 40 m/s -> 400 m
        assertEquals(1.5, zoom.ajuste(144.0, ctx(cerrada = 380.0)), delta)
    }

    @Test
    fun `la histeresis de cerca mantiene el acercamiento hasta 400 m`() {
        assertEquals(1.5, zoom.ajuste(60.0, ctx(cerrada = 290.0)), delta)
        assertEquals(1.5, zoom.ajuste(60.0, ctx(cerrada = 350.0)), delta)
        assertEquals(1.5, zoom.ajuste(60.0, ctx(cerrada = 399.0)), delta)
        assertEquals(0.0, zoom.ajuste(60.0, ctx(cerrada = 420.0)), delta)
    }

    @Test
    fun `sin bailar en el limite de 300 m, para entrar hay que cruzarlo`() {
        assertEquals(0.0, zoom.ajuste(60.0, ctx(cerrada = 310.0)), delta)
        assertEquals(1.5, zoom.ajuste(60.0, ctx(cerrada = 299.0)), delta)
        assertEquals(1.5, zoom.ajuste(60.0, ctx(cerrada = 310.0)), delta)
    }

    @Test
    fun `la histeresis de lejos sale al aparecer algo a 800 m o menos, o a menos de 50 km por hora`() {
        assertEquals(-1.0, zoom.ajuste(100.0, ctx()), delta)
        assertEquals(-1.0, zoom.ajuste(100.0, ctx(curva = 900.0, cerrada = null)), delta)
        assertEquals(0.0, zoom.ajuste(100.0, ctx(curva = 790.0, cerrada = null)), delta)
        assertEquals(-1.0, zoom.ajuste(100.0, ctx()), delta)
        assertEquals(-1.0, zoom.ajuste(55.0, ctx()), delta)
        assertEquals(0.0, zoom.ajuste(45.0, ctx()), delta)
    }

    @Test
    fun `el zoom objetivo se acota a 12-18`() {
        assertEquals(18.0, ZoomContextual().objetivo(17.5, 30.0, ctx(cerrada = 100.0)), delta)
        assertEquals(12.0, ZoomContextual().objetivo(12.5, 130.0, ctx()), delta)
        assertEquals(15.0, ZoomContextual().objetivo(15.0, 0.0, null), delta)
    }

    @Test
    fun `el contexto de la hoja busca la curva mas proxima y la cerrada mas proxima`() {
        val hoja = HojaNotas(listOf(curva(150.0, 5), curva(400.0, 2), curva(700.0, 1), curva(1_500.0, 1)))
        val c = contextoZoom(hoja, 100.0, null)
        assertNotNull(c)
        assertEquals(50.0, c!!.distanciaCurvaM!!, delta)
        assertEquals(300.0, c.distanciaCurvaCerradaM!!, delta)
        assertNull(c.distanciaManiobraM)
    }

    @Test
    fun `horquilla escuadra y grado 3 cuentan como cerradas y el 4 no`() {
        assertTrue(esCurvaCerrada(Nota(0.0, 10.0, Direccion.DERECHA, null)))
        assertTrue(esCurvaCerrada(Nota(0.0, 10.0, Direccion.DERECHA, 3)))
        assertTrue(esCurvaCerrada(Nota(0.0, 10.0, Direccion.DERECHA, 5, setOf(Modificador.ESCUADRA))))
        assertFalse(esCurvaCerrada(Nota(0.0, 10.0, Direccion.DERECHA, 4)))
    }

    @Test
    fun `una curva que se esta pasando cuenta a 0 m y una ya pasada no`() {
        val enCurso = contextoZoom(HojaNotas(listOf(curva(90.0, 2, fin = 160.0))), 100.0, null)!!
        assertEquals(0.0, enCurso.distanciaCurvaCerradaM!!, delta)
        assertNull(contextoZoom(HojaNotas(listOf(curva(10.0, 1, fin = 50.0))), 100.0, null)!!.distanciaCurvaM)
    }

    @Test
    fun `los avisos sueltos no cuentan como curvas`() {
        val hoja = HojaNotas(listOf(ElementoHoja.DeAviso(Aviso(120.0, TipoAviso.ESTRECHA))))
        assertNull(contextoZoom(hoja, 100.0, null)!!.distanciaCurvaM)
    }

    @Test
    fun `sin hoja ni maniobra no hay contexto y con maniobra solo hay maniobra`() {
        assertNull(contextoZoom(null, null, null))
        assertNull(contextoZoom(HojaNotas(emptyList()), null, null))
        val c = contextoZoom(null, null, 200.0)!!
        assertEquals(200.0, c.distanciaManiobraM!!, delta)
        assertNull(c.distanciaCurvaM)
    }

    @Test
    fun `una hoja vacia con posicion es carretera despejada`() {
        assertEquals(ContextoZoom(null, null, null), contextoZoom(HojaNotas(emptyList()), 100.0, null))
    }

    @Test
    fun `la salida y los sigue recto no piden acercar la camara`() {
        assertNull(distanciaManiobraParaZoom(maniobra(TipoManiobra.SALIDA), 0.0))
        assertNull(distanciaManiobraParaZoom(maniobra(TipoManiobra.RECTO), 100.0))
        assertNull(distanciaManiobraParaZoom(null, 100.0))
        assertEquals(100.0, distanciaManiobraParaZoom(maniobra(TipoManiobra.DERECHA), 100.0)!!, delta)
    }

    @Test
    fun `el suavizador aplica el ajuste y respeta los limites`() {
        assertEquals(15.5, SuavizadorZoom().actualizar(90.0, 0, 0L, 0.5), delta)
        assertEquals(12.0, SuavizadorZoom().actualizar(130.0, -2, 0L, -5.0), delta)
    }

    @Test
    fun `el suavizador acerca poco a poco y una pausa manual lo congela`() {
        val s = SuavizadorZoom()
        assertEquals(15.0, s.actualizar(90.0, 0, 0L), delta)
        assertEquals(15.5, s.actualizar(90.0, 0, 1_000L, 1.5), delta)
        s.pausar(10_000L, 17.0)
        assertEquals(17.0, s.actualizar(90.0, 0, 5_000L, 1.5), delta)
    }
}
