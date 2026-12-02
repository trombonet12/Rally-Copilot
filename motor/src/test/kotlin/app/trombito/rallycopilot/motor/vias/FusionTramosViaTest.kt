package app.trombito.rallycopilot.motor.vias

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FusionTramosViaTest {
    private val base = PuntoGeo(39.70, 2.70)
    private val fusion = FusionTramosVia()

    /** Punto [metros] al este de la base. */
    private fun en(metros: Double): PuntoGeo {
        val grados = Math.toDegrees(metros / (PuntoGeo.RADIO_TIERRA_M * Math.cos(Math.toRadians(base.lat))))
        return PuntoGeo(base.lat, base.lon + grados)
    }

    /** Puntos cada 100 m entre [desdeM] y [hastaM] (ambos múltiplos de 100) en el orden de marcha. */
    private fun recta(
        desdeM: Double,
        hastaM: Double,
    ): List<PuntoGeo> {
        val pasos = (kotlin.math.abs(hastaM - desdeM) / 100.0).toInt()
        return (0..pasos).map { en(desdeM + (hastaM - desdeM) * it / pasos) }
    }

    @Suppress("LongParameterList") // fixture: cada campo de TramoVia con su valor por defecto
    private fun tramo(
        desdeM: Double,
        hastaM: Double,
        sentido: SentidoVia = SentidoVia.CRECIENTE,
        ref: String? = "Ma-15",
        pkDesde: Double? = null,
        pkHasta: Double? = null,
    ) = TramoVia(
        ref,
        null,
        0.0,
        kotlin.math.abs(hastaM - desdeM),
        pkDesde,
        pkHasta,
        sentido,
        null,
        recta(desdeM, hastaM),
    )

    private fun guardado(
        id: String,
        tramo: TramoVia,
    ) = TramoViaGuardado(id, tramo)

    private fun assertMetros(
        esperado: Double,
        real: Double,
    ) = assertEquals(esperado, real, 1.0)

    @Test
    fun `Ma-15 decreciente en tres trozos con huecos de 300 m es un tramo con tres sectores`() {
        val sentido = SentidoVia.DECRECIENTE
        val t1 = tramo(0.0, 9_700.0, sentido, pkDesde = 27.3, pkHasta = 17.6)
        val t2 = tramo(10_000.0, 18_200.0, sentido, pkDesde = 17.3, pkHasta = 9.1)
        val t3 = tramo(18_500.0, 24_300.0, sentido, pkDesde = 8.8, pkHasta = 3.0)

        // Entran desordenados: el orden sale de la geometría, no de la lista.
        val plan = fusion.fusionar(listOf(guardado("c", t3), guardado("a", t1), guardado("b", t2)))

        assertEquals(1, plan.grupos.size)
        val grupo = plan.grupos.single()
        assertEquals(listOf("a", "b", "c"), grupo.ids)
        assertEquals(listOf(0.0, 10_000.0, 18_500.0), grupo.sectores.map { Math.round(it.desplazamientoM).toDouble() })
        assertMetros(24_300.0, grupo.longitudM)
        assertEquals(3, grupo.limitesSectorM.size)
        assertMetros(9_700.0, grupo.limitesSectorM[0])
        assertMetros(18_200.0, grupo.limitesSectorM[1])
        assertEquals(grupo.longitudM, grupo.limitesSectorM[2], 0.0)
        assertEquals(idDeVia("Ma-15", null), grupo.idVia) // id normalizado (MA15)
        assertEquals(sentido, grupo.sentido)
        assertFalse(grupo.incluyeNuevo)
        // Los PK del tramo unido son los del primer y último trozo.
        assertEquals(27.3, grupo.tramoUnido.pkDesde ?: 0.0, 0.0)
        assertEquals(3.0, grupo.tramoUnido.pkHasta ?: 0.0, 0.0)
        // Sin duplicados: los 98 + 83 + 59 puntos de los trozos.
        assertEquals(98 + 83 + 59, grupo.traza.size)
    }

    @Test
    fun `un hueco de 800 m no une los tramos`() {
        val a = tramo(0.0, 5_000.0)
        val b = tramo(5_800.0, 9_000.0)

        assertTrue(fusion.fusionar(listOf(guardado("a", a), guardado("b", b))).grupos.isEmpty())
    }

    @Test
    fun `un hueco de 450 m si une los tramos`() {
        val plan = fusion.fusionar(listOf(guardado("a", tramo(0.0, 5_000.0)), guardado("b", tramo(5_450.0, 9_000.0))))

        assertEquals(listOf("a", "b"), plan.grupos.single().ids)
        assertMetros(9_000.0, plan.grupos.single().longitudM)
    }

    @Test
    fun `un hueco mayor que el maximo configurado no une y uno menor si`() {
        val a = guardado("a", tramo(0.0, 5_000.0))
        val b = guardado("b", tramo(5_300.0, 9_000.0))

        assertTrue(FusionTramosVia(huecoMaxM = 200.0).fusionar(listOf(a, b)).grupos.isEmpty())
        assertEquals(1, FusionTramosVia(huecoMaxM = 400.0).fusionar(listOf(a, b)).grupos.size)
    }

    @Test
    fun `sentidos contrarios nunca se unen aunque se solapen o se toquen`() {
        val a = guardado("a", tramo(0.0, 5_000.0, SentidoVia.CRECIENTE))
        val solapado = guardado("b", tramo(2_000.0, 7_000.0, SentidoVia.DECRECIENTE))
        val contiguo = guardado("c", tramo(5_100.0, 8_000.0, SentidoVia.DECRECIENTE))

        assertTrue(fusion.fusionar(listOf(a, solapado, contiguo)).grupos.none { "a" in it.ids })
        assertTrue(fusion.fusionar(listOf(a), tramo(2_000.0, 7_000.0, SentidoVia.DECRECIENTE)).grupos.isEmpty())
    }

    @Test
    fun `carreteras distintas nunca se unen`() {
        val a = guardado("a", tramo(0.0, 5_000.0, ref = "Ma-15"))
        val b = guardado("b", tramo(2_000.0, 7_000.0, ref = "Ma-13"))

        assertTrue(fusion.fusionar(listOf(a, b)).grupos.isEmpty())
    }

    @Test
    fun `un trozo nuevo que alarga por detras alarga el existente`() {
        val existente = tramo(0.0, 5_000.0)
        val nuevo = tramo(5_200.0, 8_000.0)

        val plan = fusion.fusionar(listOf(guardado("a", existente)), nuevo)

        val grupo = checkNotNull(plan.grupoDelNuevo)
        assertEquals(listOf("a", FusionTramosVia.ID_NUEVO), grupo.ids)
        assertTrue(grupo.incluyeNuevo)
        assertEquals(listOf(false, true), grupo.sectores.map { it.esNuevo })
        assertMetros(0.0, grupo.sectores[0].desplazamientoM)
        assertMetros(5_200.0, grupo.sectores[1].desplazamientoM)
        assertMetros(8_000.0, grupo.longitudM)
        assertMetros(5_000.0, grupo.limitesSectorM[0])
    }

    @Test
    fun `un trozo nuevo que alarga por delante desplaza el sector existente`() {
        val existente = tramo(3_000.0, 8_000.0)
        val nuevo = tramo(0.0, 2_800.0)

        val plan = fusion.fusionar(listOf(guardado("a", existente)), nuevo)

        val grupo = plan.grupoDelNuevo!!
        assertEquals(listOf(FusionTramosVia.ID_NUEVO, "a"), grupo.ids)
        assertMetros(0.0, grupo.sectores[0].desplazamientoM)
        assertMetros(3_000.0, grupo.sectores[1].desplazamientoM)
        assertMetros(8_000.0, grupo.longitudM)
        assertMetros(2_800.0, grupo.limitesSectorM[0])
    }

    @Test
    fun `un solape parcial del 40 por ciento se une sin duplicar geometria`() {
        val existente = tramo(0.0, 5_000.0)
        val nuevo = tramo(3_000.0, 8_000.0)

        val grupo = fusion.fusionar(listOf(guardado("a", existente)), nuevo).grupoDelNuevo!!

        assertMetros(8_000.0, grupo.longitudM)
        assertMetros(3_000.0, grupo.sectores[1].desplazamientoM)
        assertMetros(8_000.0, grupo.sectores[1].hastaM)
        // 51 puntos del existente + los 30 del nuevo que no estaban cubiertos.
        assertEquals(81, grupo.traza.size)
        assertEquals(grupo.traza.size, grupo.traza.distinct().size)
    }

    @Test
    fun `el solape por delante tampoco duplica geometria`() {
        val grupo = fusion.fusionar(listOf(guardado("a", tramo(3_000.0, 8_000.0))), tramo(0.0, 5_000.0)).grupoDelNuevo!!

        assertEquals(81, grupo.traza.size)
        assertMetros(8_000.0, grupo.longitudM)
        assertMetros(0.0, grupo.sectores[0].desplazamientoM)
        assertMetros(3_000.0, grupo.sectores[1].desplazamientoM)
    }

    @Test
    fun `un trozo contenido en otro se une sin anadir geometria`() {
        val grande = tramo(0.0, 5_000.0)
        val pequeno = tramo(1_000.0, 2_000.0)

        val grupo = fusion.fusionar(listOf(guardado("a", grande)), pequeno).grupoDelNuevo!!

        assertEquals(51, grupo.traza.size)
        assertMetros(5_000.0, grupo.longitudM)
        assertMetros(1_000.0, grupo.sectores[1].desplazamientoM)
        assertMetros(2_000.0, grupo.sectores[1].hastaM)
        assertEquals(listOf(5_000.0, 5_000.0), grupo.limitesSectorM.map { Math.round(it).toDouble() })
    }

    @Test
    fun `un trozo nuevo que contiene al existente lo envuelve`() {
        val grupo = fusion.fusionar(listOf(guardado("a", tramo(1_000.0, 2_000.0))), tramo(0.0, 5_000.0)).grupoDelNuevo!!

        assertEquals(51, grupo.traza.size)
        assertEquals(listOf("a", FusionTramosVia.ID_NUEVO).sorted(), grupo.ids.sorted())
        assertMetros(1_000.0, grupo.sectores.first { it.id == "a" }.desplazamientoM)
    }

    @Test
    fun `un trozo nuevo aislado no genera grupo y deja los guardados lejanos aparte`() {
        val plan = fusion.fusionar(listOf(guardado("a", tramo(0.0, 5_000.0))), tramo(9_000.0, 12_000.0))

        assertTrue(plan.grupos.isEmpty())
        assertNull(plan.grupoDelNuevo)
    }

    @Test
    fun `una cadena une los trozos que se tocan por parejas y deja fuera el lejano`() {
        val plan =
            fusion.fusionar(
                listOf(
                    guardado("a", tramo(0.0, 2_000.0)),
                    guardado("lejos", tramo(20_000.0, 22_000.0)),
                    guardado("c", tramo(2_400.0, 4_000.0)),
                ),
                tramo(4_300.0, 6_000.0),
            )

        assertEquals(1, plan.grupos.size)
        assertEquals(listOf("a", "c", FusionTramosVia.ID_NUEVO), plan.grupos.single().ids)
    }

    @Test
    fun `el puente aporta la geometria del hueco en vez de la recta`() {
        val curva = PuntoGeo(base.lat + 0.001, en(5_150.0).lon)
        val puente = FusionTramosVia(puente = PuenteHueco { _, _ -> listOf(curva) })
        val a = guardado("a", tramo(0.0, 5_000.0))
        val b = guardado("b", tramo(5_300.0, 9_000.0))

        val grupo = puente.fusionar(listOf(a, b)).grupos.single()

        assertTrue(curva in grupo.traza)
        assertEquals(51 + 1 + 38, grupo.traza.size)
        // El desvío alarga el tramo unido respecto a los 9 000 m en recta y el segundo sector empieza tras él.
        assertTrue(grupo.longitudM > 9_000.0)
        assertTrue(grupo.sectores[1].desplazamientoM > 5_300.0)
    }

    @Test
    fun `los tramos sin traza no se unen`() {
        val sinTraza = tramo(0.0, 5_000.0).copy(trazado = emptyList())

        val plan = fusion.fusionar(listOf(guardado("a", sinTraza)), tramo(0.0, 5_000.0))

        assertTrue(plan.grupos.isEmpty())
    }

    @Test
    fun `sin PK en algun trozo el tramo unido tampoco los tiene`() {
        val a = tramo(0.0, 5_000.0, pkDesde = 1.0, pkHasta = 6.0)
        val b = tramo(5_200.0, 8_000.0)

        val grupo = fusion.fusionar(listOf(guardado("a", a), guardado("b", b))).grupos.single()

        assertNull(grupo.tramoUnido.pkDesde)
        assertNull(grupo.tramoUnido.pkHasta)
    }
}
