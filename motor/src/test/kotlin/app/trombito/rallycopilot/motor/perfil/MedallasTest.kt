package app.trombito.rallycopilot.motor.perfil

import app.trombito.rallycopilot.motor.analisis.UsoVia
import app.trombito.rallycopilot.motor.vias.SentidoUnico
import app.trombito.rallycopilot.motor.vias.Via
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class MedallasTest {
    private fun base(
        km: Double = 300.0,
        viajes: Int = 12,
        vias: ResumenVias? = null,
        estilo: EstiloResumen? = null,
        horas: Double = 6.0,
    ) = ResumenConduccion(kmTotales = km, viajes = viajes, horas = horas, vias = vias, estilo = estilo)

    @Suppress("LongParameterList") // un parámetro por cifra del estilo
    private fun estilo(
        km: Double = 100.0,
        suavidad: Int = 60,
        lateral: Float = 0.3f,
        frenadas: Double? = 2.0,
        aceleraciones: Double? = 2.0,
        curvas: Double? = 2.0,
        sobreLimite: Float = 0.10f,
        exceso: Float = 8f,
    ) = EstiloResumen(km, suavidad, lateral, 0.3f, 0.3f, frenadas, aceleraciones, curvas, sobreLimite, exceso)

    private fun vias(vararg km: Pair<TipoVia, Double>) =
        ResumenVias(km.toMap(), listOf(CarreteraUsada("Ma-10", km.first().second, km.first().first)))

    private fun estado(
        resumen: ResumenConduccion,
        id: String,
    ): EstadoMedalla? = Medallas.evaluar(resumen).firstOrNull { it.medalla.id == id }

    private fun conseguida(
        resumen: ResumenConduccion,
        id: String,
    ) = estado(resumen, id)?.conseguida == true

    @Test
    fun `el catalogo tiene al menos 15 medallas con ids unicos y textos`() {
        val todas = Medallas.todas
        assertTrue(todas.size >= 15)
        assertEquals(todas.size, todas.map { it.id }.toSet().size)
        assertTrue(todas.all { it.nombre.isNotBlank() && it.descripcion.isNotBlank() && it.pista.isNotBlank() })
    }

    @Test
    fun `sin viajes no hay ninguna medalla`() {
        assertTrue(Medallas.evaluar(base(km = 0.0, viajes = 0)).isEmpty())
    }

    @Test
    fun `kilometros sube de nivel en 100 500 y 2000`() {
        assertFalse(conseguida(base(km = 99.0), "kilometros"))
        assertEquals(NivelMedalla.BRONCE, estado(base(km = 100.0), "kilometros")?.nivel)
        assertEquals(NivelMedalla.BRONCE, estado(base(km = 499.0), "kilometros")?.nivel)
        assertEquals(NivelMedalla.PLATA, estado(base(km = 500.0), "kilometros")?.nivel)
        assertEquals(NivelMedalla.ORO, estado(base(km = 2_000.0), "kilometros")?.nivel)
        assertNull(estado(base(km = 99.0), "kilometros")?.nivel)
    }

    @Test
    fun `los contadores por escalones usan sus umbrales`() {
        val r = base().copy(tramos = 10, records = 5, mejorRachaSemanas = 26, carreterasDistintas = 30, curvas = 300)
        assertEquals(NivelMedalla.PLATA, estado(r, "coleccionista_de_tramos")?.nivel)
        assertEquals(NivelMedalla.PLATA, estado(r, "record_man")?.nivel)
        assertEquals(NivelMedalla.ORO, estado(r, "constancia")?.nivel)
        assertEquals(NivelMedalla.PLATA, estado(r, "explorador")?.nivel)
        assertEquals(NivelMedalla.BRONCE, estado(r, "cazacurvas")?.nivel)
        assertEquals(NivelMedalla.BRONCE, estado(base(viajes = 10), "habitual")?.nivel)
        assertFalse(conseguida(base(viajes = 9), "habitual"))
    }

    @Test
    fun `explorador y cazacurvas no se evaluan sin el dato`() {
        assertNull(estado(base(), "explorador"))
        assertNull(estado(base(), "cazacurvas"))
        assertNull(estado(base(horas = 0.0), "horas_de_vuelo"))
    }

    @Test
    fun `viaje largo y el mas rapido`() {
        assertNull(estado(base(), "viaje_largo"))
        assertEquals(NivelMedalla.BRONCE, estado(base().copy(viajeMasLargoKm = 50.0), "viaje_largo")?.nivel)
        assertEquals(NivelMedalla.ORO, estado(base().copy(viajeMasLargoKm = 250.0), "viaje_largo")?.nivel)
        assertEquals(NivelMedalla.BRONCE, estado(base(km = 90.0, horas = 2.0), "el_mas_rapido")?.nivel)
        assertEquals(NivelMedalla.ORO, estado(base(km = 130.0, horas = 2.0), "el_mas_rapido")?.nivel)
        assertNull(estado(base(km = 49.0, horas = 0.5), "el_mas_rapido"))
        assertFalse(conseguida(base(km = 80.0, horas = 2.0), "el_mas_rapido"))
    }

    @Test
    fun `rey de las secundarias exige el 60 por ciento y 20 km de vias`() {
        val justo = base(vias = vias(TipoVia.SECUNDARIA to 60.0, TipoVia.AUTOVIA to 40.0))
        assertTrue(conseguida(justo, "rey_de_las_secundarias"))
        val casi = base(vias = vias(TipoVia.SECUNDARIA to 59.0, TipoVia.AUTOVIA to 41.0))
        assertFalse(conseguida(casi, "rey_de_las_secundarias"))
        val poco = base(vias = vias(TipoVia.SECUNDARIA to 19.0))
        assertNull(estado(poco, "rey_de_las_secundarias"))
        assertNull(estado(base(), "rey_de_las_secundarias"))
    }

    @Test
    fun `autovia y urbana tienen su umbral`() {
        val r = base(vias = vias(TipoVia.AUTOVIA to 40.0, TipoVia.URBANA to 50.0, TipoVia.OTRAS to 10.0))
        assertTrue(conseguida(r, "senor_de_la_autovia"))
        assertTrue(conseguida(r, "alcalde_del_barrio"))
        val otra = base(vias = vias(TipoVia.AUTOVIA to 39.0, TipoVia.URBANA to 49.0, TipoVia.SECUNDARIA to 12.0))
        assertFalse(conseguida(otra, "senor_de_la_autovia"))
        assertFalse(conseguida(otra, "alcalde_del_barrio"))
    }

    @Test
    fun `fiel a su carretera pide el 40 por ciento en una vía y 30 km`() {
        val carreteras =
            listOf(CarreteraUsada("Ma-10", 40.0, TipoVia.SECUNDARIA), CarreteraUsada("Ma-13", 30.0, TipoVia.PRINCIPAL))
        val total = mapOf(TipoVia.SECUNDARIA to 40.0, TipoVia.PRINCIPAL to 30.0, TipoVia.URBANA to 30.0)
        assertTrue(conseguida(base(vias = ResumenVias(total, carreteras)), "fiel_a_su_carretera"))
        val repartido = listOf(CarreteraUsada("Ma-10", 39.0, TipoVia.SECUNDARIA))
        assertFalse(conseguida(base(vias = ResumenVias(total, repartido)), "fiel_a_su_carretera"))
        val corto =
            ResumenVias(mapOf(TipoVia.SECUNDARIA to 29.0), listOf(CarreteraUsada("Ma-10", 29.0, TipoVia.SECUNDARIA)))
        assertNull(estado(base(vias = corto), "fiel_a_su_carretera"))
    }

    @Test
    fun `pie de plomo mas del 20 y ciudadano ejemplar hasta el 3`() {
        assertFalse(conseguida(base(estilo = estilo(sobreLimite = 0.20f)), "pie_de_plomo"))
        assertTrue(conseguida(base(estilo = estilo(sobreLimite = 0.21f)), "pie_de_plomo"))
        assertTrue(conseguida(base(estilo = estilo(sobreLimite = 0.03f)), "ciudadano_ejemplar"))
        assertFalse(conseguida(base(estilo = estilo(sobreLimite = 0.04f)), "ciudadano_ejemplar"))
    }

    @Test
    fun `exceso de velocidad pide 15 km h de media cuando te pasas`() {
        assertTrue(conseguida(base(estilo = estilo(sobreLimite = 0.1f, exceso = 15f)), "exceso_de_velocidad"))
        assertFalse(conseguida(base(estilo = estilo(sobreLimite = 0.1f, exceso = 14f)), "exceso_de_velocidad"))
        assertFalse(conseguida(base(estilo = estilo(sobreLimite = 0f, exceso = 20f)), "exceso_de_velocidad"))
    }

    @Test
    fun `seda desde 85`() {
        assertTrue(conseguida(base(estilo = estilo(suavidad = 85)), "seda"))
        assertFalse(conseguida(base(estilo = estilo(suavidad = 84)), "seda"))
    }

    @Test
    fun `kamikaze frenazo y cohete por 100 km`() {
        val brusco = base(estilo = estilo(curvas = 15.0, frenadas = 10.0, aceleraciones = 10.0))
        assertTrue(conseguida(brusco, "kamikaze"))
        assertTrue(conseguida(brusco, "frenazo"))
        assertTrue(conseguida(brusco, "cohete"))
        val suave = base(estilo = estilo(curvas = 14.9, frenadas = 9.9, aceleraciones = 9.9))
        assertFalse(conseguida(suave, "kamikaze"))
        assertFalse(conseguida(suave, "frenazo"))
        assertFalse(conseguida(suave, "cohete"))
        assertNull(estado(base(estilo = estilo(curvas = null)), "kamikaze"))
    }

    @Test
    fun `fuerza g con 0,6 g laterales aunque haya pocos km`() {
        assertTrue(conseguida(base(estilo = estilo(km = 5.0, lateral = 0.6f)), "fuerza_g"))
        assertFalse(conseguida(base(estilo = estilo(lateral = 0.59f)), "fuerza_g"))
    }

    @Test
    fun `las medallas de estilo no se evaluan con menos de 20 km de estilo ni sin estilo`() {
        val corto = base(estilo = estilo(km = 19.0, suavidad = 99, sobreLimite = 0f))
        assertNull(estado(corto, "seda"))
        assertNull(estado(corto, "ciudadano_ejemplar"))
        assertNull(estado(base(), "seda"))
        assertNull(estado(base(), "fuerza_g"))
    }

    @Test
    fun `madrugador y buho con cinco viajes`() {
        assertTrue(conseguida(base().copy(viajesMadrugada = 5), "madrugador"))
        assertFalse(conseguida(base().copy(viajesMadrugada = 4), "madrugador"))
        assertTrue(conseguida(base().copy(viajesNocturnos = 5), "buho"))
        assertFalse(conseguida(base().copy(viajesNocturnos = 4), "buho"))
    }

    @Test
    fun `una medalla no conseguida sigue en la lista para enseñarla en gris`() {
        val e = estado(base(km = 10.0), "kilometros")
        assertNotNull(e)
        assertFalse(e!!.conseguida)
        assertTrue(e.medalla.porNiveles)
    }
}

class MedallasViasTest {
    private fun via(
        id: Long,
        clase: String,
        ref: String?,
        nombre: String? = null,
    ) = Via(id, clase, null, null, null, SentidoUnico.NO, ref, nombre, emptyList())

    @Test
    fun `agrupa la clase highway en tipos`() {
        assertEquals(TipoVia.AUTOVIA, TipoVia.de("motorway"))
        assertEquals(TipoVia.AUTOVIA, TipoVia.de("trunk_link"))
        assertEquals(TipoVia.PRINCIPAL, TipoVia.de("primary"))
        assertEquals(TipoVia.SECUNDARIA, TipoVia.de("secondary"))
        assertEquals(TipoVia.SECUNDARIA, TipoVia.de("Tertiary"))
        assertEquals(TipoVia.URBANA, TipoVia.de("residential"))
        assertEquals(TipoVia.OTRAS, TipoVia.de("track"))
        assertEquals(TipoVia.OTRAS, TipoVia.de("unclassified"))
    }

    @Test
    fun `suma km por tipo y carretera y ordena por km`() {
        val usos =
            listOf(
                listOf(
                    UsoVia(via(1, "secondary", "Ma-10"), 6_000.0, 3),
                    UsoVia(via(2, "residential", null, "Carrer Major"), 2_000.0, 0),
                ),
                listOf(
                    UsoVia(via(3, "secondary", "ma-10"), 4_000.0, 2),
                    UsoVia(via(4, "motorway", "Ma-13"), 1_000.0, 0),
                ),
            )
        val resumen = ResumenVias.de(usos)!!
        assertEquals(13.0, resumen.kmTotales, 1e-9)
        assertEquals(10.0, resumen.kmPorTipo.getValue(TipoVia.SECUNDARIA), 1e-9)
        assertEquals(listOf("Ma-10", "Carrer Major", "Ma-13"), resumen.carreteras.map { it.nombre })
        assertEquals(10.0, resumen.carreteras.first().km, 1e-9)
        assertEquals(TipoVia.SECUNDARIA, resumen.carreteras.first().tipo)
        assertEquals(10.0 / 13.0, resumen.fraccion(TipoVia.SECUNDARIA), 1e-9)
        assertEquals(10.0 / 13.0, resumen.fraccionMasUsada, 1e-9)
    }

    @Test
    fun `las vias sin nombre cuentan en el tipo pero no en la lista y sin vias es null`() {
        val resumen = ResumenVias.de(listOf(listOf(UsoVia(via(1, "primary", null), 3_000.0, 0))))!!
        assertEquals(3.0, resumen.kmPorTipo.getValue(TipoVia.PRINCIPAL), 1e-9)
        assertTrue(resumen.carreteras.isEmpty())
        assertEquals(0.0, resumen.fraccionMasUsada, 1e-9)
        assertNull(ResumenVias.de(listOf(emptyList())))
        assertNull(ResumenVias.de(emptyList()))
    }

    @Test
    fun `madrugada y noche segun la hora local de salida`() {
        val zona = ZoneId.of("Europe/Madrid")

        fun ms(hora: String) =
            LocalDateTime
                .parse("2026-11-02T$hora")
                .atZone(zona)
                .toInstant()
                .toEpochMilli()
        assertTrue(HorarioViaje.esMadrugada(ms("05:00"), zona))
        assertTrue(HorarioViaje.esMadrugada(ms("07:59"), zona))
        assertFalse(HorarioViaje.esMadrugada(ms("08:00"), zona))
        assertFalse(HorarioViaje.esMadrugada(ms("04:59"), zona))
        assertTrue(HorarioViaje.esNocturno(ms("22:00"), zona))
        assertTrue(HorarioViaje.esNocturno(ms("04:59"), zona))
        assertFalse(HorarioViaje.esNocturno(ms("05:00"), zona))
        assertFalse(HorarioViaje.esNocturno(ms("21:59"), zona))
    }
}
