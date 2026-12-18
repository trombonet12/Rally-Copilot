package app.trombito.rallycopilot.motor.perfil

import app.trombito.rallycopilot.motor.analisis.CategoriaHito
import app.trombito.rallycopilot.motor.analisis.Hito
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
        hitos: List<Hito> = emptyList(),
    ): EstadoMedalla = Medallas.evaluar(resumen, hitos).first { it.medalla.id == id }

    private fun conseguida(
        resumen: ResumenConduccion,
        id: String,
    ) = estado(resumen, id).conseguida

    private fun hito(
        categoria: CategoriaHito,
        umbral: Int,
        ms: Long?,
    ) = Hito("${categoria.name.lowercase()}-$umbral", categoria, umbral, "$umbral", 0.0, 1.0, ms)

    /** Un piloto con de todo: muchos km, G, rachas… pero sin vías instaladas. */
    private fun rico() =
        base(km = 2_500.0, viajes = 60, horas = 30.0, estilo = estilo(suavidad = 90, sobreLimite = 0.02f)).copy(
            tramos = 3,
            records = 1,
            curvas = 400,
            horquillas = 12,
            mejorRachaSemanas = 4,
            viajeMasLargoKm = 60.0,
            viajesMadrugada = 5,
        )

    @Test
    fun `el catalogo tiene 25 trofeos con ids unicos, textos cortos y descripciones sin cifras`() {
        val todas = Medallas.todas
        assertEquals(25, todas.size)
        assertEquals(todas.size, todas.map { it.id }.toSet().size)
        assertTrue(todas.all { it.nombre.isNotBlank() && it.descripcion.isNotBlank() && it.corto.length <= 13 })
        assertTrue("los umbrales son datos, no texto", todas.none { m -> m.descripcion.any(Char::isDigit) })
        assertEquals(CategoriaVitrina.entries.toSet(), todas.map { it.categoria }.toSet())
    }

    @Test
    fun `los hitos pasan a trofeos por niveles y horquillas es uno nuevo`() {
        val porNiveles = Medallas.todas.filter { it.porNiveles }.map { it.id }
        listOf("kilometros", "cazacurvas", "horquillas", "explorador", "constancia").forEach {
            assertTrue("$it debe tener niveles", it in porNiveles)
        }
        assertEquals(Baremos(10.0, 50.0, 100.0), Medallas.todas.first { it.id == "horquillas" }.baremos)
    }

    @Test
    fun `el caracter son etiquetas sin niveles y las picantes son cinco`() {
        val caracter = Medallas.todas.filter { it.categoria == CategoriaVitrina.CARACTER }
        assertEquals(
            setOf(
                "el_mas_rapido",
                "frenazo",
                "pie_de_plomo",
                "kamikaze",
                "cohete",
                "exceso_de_velocidad",
                "ciudadano_ejemplar",
            ),
            caracter.map { it.id }.toSet(),
        )
        assertTrue(caracter.none { it.porNiveles })
        assertEquals(
            setOf("frenazo", "pie_de_plomo", "kamikaze", "cohete", "exceso_de_velocidad"),
            Medallas.todas
                .filter { it.picante }
                .map { it.id }
                .toSet(),
        )
    }

    @Test
    fun `sin viajes salen los 25 trofeos y ninguno conseguido`() {
        val estados = Medallas.evaluar(base(km = 0.0, viajes = 0, horas = 0.0))
        assertEquals(25, estados.size)
        assertTrue(estados.none { it.conseguida })
    }

    @Test
    fun `kilometros sube de nivel en 100 500 y 2000 con valor baremos siguiente y progreso`() {
        val menos = estado(base(km = 99.0), "kilometros")
        assertFalse(menos.conseguida)
        assertNull(menos.nivel)
        assertEquals(NivelMedalla.BRONCE, menos.siguiente)
        assertEquals(0.99, menos.progreso, 1e-9)
        assertEquals(99.0, menos.valor!!, 1e-9)
        assertEquals(Baremos(100.0, 500.0, 2_000.0), menos.baremos)
        assertNull(menos.umbral)

        val bronce = estado(base(km = 100.0), "kilometros")
        assertEquals(NivelMedalla.BRONCE, bronce.nivel)
        assertEquals(NivelMedalla.PLATA, bronce.siguiente)
        assertEquals(0.0, bronce.progreso, 1e-9)
        assertEquals(0.5, estado(base(km = 300.0), "kilometros").progreso, 1e-9)

        val plata = estado(base(km = 500.0), "kilometros")
        assertEquals(NivelMedalla.PLATA, plata.nivel)
        assertEquals(NivelMedalla.ORO, plata.siguiente)
        assertEquals(1_500.0, plata.faltan!!, 1e-9)

        val oro = estado(base(km = 2_000.0), "kilometros")
        assertEquals(NivelMedalla.ORO, oro.nivel)
        assertNull(oro.siguiente)
        assertNull(oro.faltan)
        assertEquals(1.0, oro.progreso, 1e-9)
    }

    @Test
    fun `los contadores por escalones usan sus umbrales`() {
        val r = base().copy(tramos = 10, records = 5, mejorRachaSemanas = 26, curvas = 300, horquillas = 50)
        assertEquals(NivelMedalla.PLATA, estado(r, "coleccionista_de_tramos").nivel)
        assertEquals(NivelMedalla.PLATA, estado(r, "record_man").nivel)
        assertEquals(NivelMedalla.ORO, estado(r, "constancia").nivel)
        assertEquals(NivelMedalla.BRONCE, estado(r, "cazacurvas").nivel)
        assertEquals(NivelMedalla.PLATA, estado(r, "horquillas").nivel)
        assertEquals(NivelMedalla.BRONCE, estado(base(viajes = 10), "habitual").nivel)
        assertFalse(conseguida(base(viajes = 9), "habitual"))
    }

    @Test
    fun `explorador cuenta solo carreteras con referencia y no calles`() {
        val carreteras =
            List(12) { CarreteraUsada("Ma-$it", 1.0, TipoVia.SECUNDARIA) } +
                List(20) { CarreteraUsada("Carrer $it", 0.5, TipoVia.URBANA, conReferencia = false) }
        val vias = ResumenVias(mapOf(TipoVia.SECUNDARIA to 12.0, TipoVia.URBANA to 10.0), carreteras)
        val e = estado(base(vias = vias), "explorador")
        assertEquals(12.0, e.valor!!, 1e-9)
        assertEquals(NivelMedalla.BRONCE, e.nivel)
        assertEquals(0.1, e.progreso, 1e-9)
    }

    @Test
    fun `sin vias instaladas explorador sale con candado y dice por que`() {
        val e = estado(base(), "explorador")
        assertTrue(e.bloqueada)
        assertEquals(DatoFaltante.VIAS_SIN_INSTALAR, e.motivoBloqueo?.dato)
        assertNull(e.valor)
        assertFalse(e.conseguida)
    }

    @Test
    fun `cazacurvas y horquillas sin curvas medidas salen con candado`() {
        assertEquals(DatoFaltante.CURVAS_SIN_MEDIR, estado(base(), "cazacurvas").motivoBloqueo?.dato)
        assertEquals(DatoFaltante.CURVAS_SIN_MEDIR, estado(base(), "horquillas").motivoBloqueo?.dato)
        assertFalse(conseguida(base().copy(horquillas = 9), "horquillas"))
        assertNull(estado(base().copy(horquillas = 9), "horquillas").motivoBloqueo)
    }

    @Test
    fun `viaje largo y horas de vuelo valen cero sin datos y no se bloquean`() {
        val largo = estado(base(), "viaje_largo")
        assertNull(largo.motivoBloqueo)
        assertEquals(0.0, largo.valor!!, 1e-9)
        assertEquals(NivelMedalla.BRONCE, estado(base().copy(viajeMasLargoKm = 50.0), "viaje_largo").nivel)
        assertEquals(NivelMedalla.ORO, estado(base().copy(viajeMasLargoKm = 250.0), "viaje_largo").nivel)
        assertNull(estado(base(horas = 0.0), "horas_de_vuelo").motivoBloqueo)
    }

    @Test
    fun `el mas rapido es una etiqueta de caracter con umbral de 45 km h y pide 50 km`() {
        val justo = estado(base(km = 90.0, horas = 2.0), "el_mas_rapido")
        assertTrue(justo.conseguida)
        assertFalse(justo.medalla.porNiveles)
        assertEquals(CategoriaVitrina.CARACTER, justo.medalla.categoria)
        assertEquals(45.0, justo.umbral!!, 1e-9)
        assertEquals(45.0, justo.valor!!, 1e-9)
        val lento = estado(base(km = 80.0, horas = 2.0), "el_mas_rapido")
        assertFalse(lento.conseguida)
        assertEquals(40.0 / 45.0, lento.progreso, 1e-9)
        val corto = estado(base(km = 49.0, horas = 0.5), "el_mas_rapido")
        assertEquals(DatoFaltante.KM_PARA_RITMO, corto.motivoBloqueo?.dato)
        assertEquals(1.0, corto.motivoBloqueo?.faltan!!, 1e-9)
    }

    @Test
    fun `rey de las secundarias exige el 60 por ciento y 20 km de vias`() {
        val sesenta = base(vias = vias(TipoVia.SECUNDARIA to 60.0, TipoVia.AUTOVIA to 40.0))
        val justo = estado(sesenta, "rey_de_las_secundarias")
        assertTrue(justo.conseguida)
        assertEquals(60.0, justo.valor!!, 1e-6)
        assertEquals(60.0, justo.umbral!!, 1e-9)
        val casi = base(vias = vias(TipoVia.SECUNDARIA to 59.0, TipoVia.AUTOVIA to 41.0))
        assertFalse(conseguida(casi, "rey_de_las_secundarias"))
        val poco = estado(base(vias = vias(TipoVia.SECUNDARIA to 19.0)), "rey_de_las_secundarias")
        assertEquals(DatoFaltante.KM_SOBRE_VIAS, poco.motivoBloqueo?.dato)
        assertEquals(1.0, poco.motivoBloqueo?.faltan!!, 1e-9)
        assertEquals(DatoFaltante.VIAS_SIN_INSTALAR, estado(base(), "rey_de_las_secundarias").motivoBloqueo?.dato)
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
        val bloqueada = estado(base(vias = corto), "fiel_a_su_carretera")
        assertEquals(DatoFaltante.KM_SOBRE_VIAS, bloqueada.motivoBloqueo?.dato)
        assertEquals(1.0, bloqueada.motivoBloqueo?.faltan!!, 1e-9)
    }

    @Test
    fun `pie de plomo mas del 20 y ciudadano ejemplar hasta el 3`() {
        assertFalse(conseguida(base(estilo = estilo(sobreLimite = 0.20f)), "pie_de_plomo"))
        assertTrue(conseguida(base(estilo = estilo(sobreLimite = 0.21f)), "pie_de_plomo"))
        assertTrue(conseguida(base(estilo = estilo(sobreLimite = 0.03f)), "ciudadano_ejemplar"))
        assertFalse(conseguida(base(estilo = estilo(sobreLimite = 0.04f)), "ciudadano_ejemplar"))
    }

    @Test
    fun `una etiqueta de como mucho acerca el progreso al reducir el valor`() {
        val e = estado(base(estilo = estilo(sobreLimite = 0.06f)), "ciudadano_ejemplar")
        assertEquals(SentidoMedalla.MENOR, e.medalla.sentido)
        assertFalse(e.conseguida)
        assertEquals(3.0 / e.valor!!, e.progreso, 1e-9)
        assertEquals(e.valor!! - 3.0, e.faltan!!, 1e-9)
        assertEquals(1.0, estado(base(estilo = estilo(sobreLimite = 0f)), "ciudadano_ejemplar").progreso, 1e-9)
    }

    @Test
    fun `una etiqueta sin conseguir nunca llega al cien por cien`() {
        val e = estado(base(estilo = estilo(sobreLimite = 0.20f)), "pie_de_plomo")
        assertFalse(e.conseguida)
        assertTrue(e.progreso < 1.0)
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
        assertEquals(85.0, estado(base(estilo = estilo(suavidad = 70)), "seda").umbral!!, 1e-9)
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
        assertTrue(estado(base(estilo = estilo(curvas = null)), "kamikaze").bloqueada)
    }

    @Test
    fun `fuerza g con 0,6 g laterales aunque haya pocos km`() {
        assertTrue(conseguida(base(estilo = estilo(km = 5.0, lateral = 0.6f)), "fuerza_g"))
        assertFalse(conseguida(base(estilo = estilo(lateral = 0.59f)), "fuerza_g"))
    }

    @Test
    fun `los trofeos de estilo con menos de 20 km de G o sin estilo salen con candado y dicen cuanto falta`() {
        val corto = base(estilo = estilo(km = 19.0, suavidad = 99, sobreLimite = 0f))
        val seda = estado(corto, "seda")
        assertEquals(DatoFaltante.FUERZAS_G, seda.motivoBloqueo?.dato)
        assertEquals(1.0, seda.motivoBloqueo?.faltan!!, 1e-9)
        assertTrue(estado(corto, "ciudadano_ejemplar").bloqueada)
        assertEquals(Medallas.MIN_KM_ESTILO, estado(base(), "seda").motivoBloqueo?.faltan!!, 1e-9)
        assertNull(estado(base(), "fuerza_g").motivoBloqueo?.faltan)
        assertTrue(estado(base(), "fuerza_g").bloqueada)
    }

    @Test
    fun `madrugador y buho son etiquetas con progreso de 3 de 5`() {
        assertTrue(conseguida(base().copy(viajesMadrugada = 5), "madrugador"))
        assertFalse(conseguida(base().copy(viajesMadrugada = 4), "madrugador"))
        assertTrue(conseguida(base().copy(viajesNocturnos = 5), "buho"))
        assertFalse(conseguida(base().copy(viajesNocturnos = 4), "buho"))
        val tres = estado(base().copy(viajesMadrugada = 3), "madrugador")
        assertEquals(0.6, tres.progreso, 1e-9)
        assertEquals(2.0, tres.faltan!!, 1e-9)
        assertEquals(CategoriaVitrina.CONSTANCIA, tres.medalla.categoria)
    }

    @Test
    fun `una medalla sin conseguir sigue en la lista con su progreso`() {
        val e = estado(base(km = 10.0), "kilometros")
        assertNotNull(e)
        assertFalse(e.conseguida)
        assertTrue(e.medalla.porNiveles)
        assertEquals(0.1, e.progreso, 1e-9)
    }

    @Test
    fun `las fechas de cada nivel salen de los hitos cuyo umbral coincide con el baremo`() {
        val hitos =
            listOf(
                hito(CategoriaHito.KM, 100, 1_000L),
                hito(CategoriaHito.KM, 250, 1_500L),
                hito(CategoriaHito.KM, 500, 2_000L),
                hito(CategoriaHito.KM, 1_000, null),
                hito(CategoriaHito.HORQUILLAS, 10, 3_000L),
            )
        val km = estado(base(km = 600.0), "kilometros", hitos)
        assertEquals(mapOf(NivelMedalla.BRONCE to 1_000L, NivelMedalla.PLATA to 2_000L), km.fechas)
        assertEquals(2_000L, km.fechaActual)
        val horquillas = estado(base().copy(horquillas = 12), "horquillas", hitos)
        assertEquals(mapOf(NivelMedalla.BRONCE to 3_000L), horquillas.fechas)
        assertTrue(estado(base(km = 600.0), "kilometros").fechas.isEmpty())
        assertTrue(estado(base().copy(records = 2), "record_man", hitos).fechas.isEmpty())
    }

    @Test
    fun `las fechas salen del historial aunque el umbral del hito no coincida con el baremo`() {
        val historial =
            mapOf(
                "kilometros" to listOf(1_000L to 90.0, 2_000L to 130.0, 3_000L to 700.0, 4_000L to 2_100.0),
                "cazacurvas" to listOf(1_000L to 200.0, 2_000L to 320.0),
            )
        val resumen = base(km = 2_100.0).copy(curvas = 320, historial = historial)
        val km = estado(resumen, "kilometros")
        assertEquals(
            mapOf(NivelMedalla.BRONCE to 2_000L, NivelMedalla.PLATA to 3_000L, NivelMedalla.ORO to 4_000L),
            km.fechas,
        )
        assertEquals(4_000L, km.fechaActual)
        assertEquals(mapOf(NivelMedalla.BRONCE to 2_000L), estado(resumen, "cazacurvas").fechas)
        assertTrue("sin historial ni hito no hay fecha", estado(base(km = 2_100.0), "kilometros").fechas.isEmpty())
    }

    @Test
    fun `la proyeccion en semanas sale del ritmo y solo si lo hay`() {
        val r = base(km = 600.0)
        val con = estado(r.copy(ritmoSemanal = mapOf("kilometros" to 100.0)), "kilometros")
        assertEquals(1_400.0, con.faltan!!, 1e-9)
        assertEquals(14, con.semanasHastaSiguiente)
        assertEquals(19, estado(r.copy(ritmoSemanal = mapOf("kilometros" to 75.0)), "kilometros").semanasHastaSiguiente)
        assertNull(estado(r, "kilometros").semanasHastaSiguiente)
        assertNull(estado(r.copy(ritmoSemanal = mapOf("kilometros" to 0.0)), "kilometros").semanasHastaSiguiente)
        val oro = base(km = 3_000.0).copy(ritmoSemanal = mapOf("kilometros" to 50.0))
        assertNull(estado(oro, "kilometros").semanasHastaSiguiente)
    }

    @Test
    fun `las estrellas no cuentan el caracter y las etiquetas se cuentan aparte`() {
        val estados = Medallas.evaluar(rico())
        assertEquals(11, VitrinaMedallas.estrellas(estados))
        assertEquals(2, VitrinaMedallas.etiquetas(estados))
        assertTrue(estados.filter { it.conseguida && it.medalla.esCaracter }.all { !it.medalla.porNiveles })
    }

    @Test
    fun `los mejores son oro primero, luego plata y bronce, sin caracter`() {
        val mejores = VitrinaMedallas.mejores(Medallas.evaluar(rico()), 5)
        assertEquals(
            listOf("kilometros", "horas_de_vuelo", "habitual", "viaje_largo", "cazacurvas"),
            mejores.map { it.medalla.id },
        )
    }

    @Test
    fun `cerca es pasar del 60 por ciento hacia el siguiente sin estar bloqueado ni en el oro`() {
        assertTrue(VitrinaMedallas.cerca(estado(base(km = 450.0), "kilometros")))
        assertFalse(VitrinaMedallas.cerca(estado(base(km = 300.0), "kilometros")))
        assertFalse(VitrinaMedallas.cerca(estado(base(km = 2_500.0), "kilometros")))
        assertFalse(VitrinaMedallas.cerca(estado(base(), "explorador")))
    }

    @Test
    fun `casi es el trofeo que mas avanza y no hay si nadie ha empezado`() {
        val casi = VitrinaMedallas.casi(Medallas.evaluar(base(km = 450.0)))
        assertEquals("kilometros", casi?.medalla?.id)
        assertNull(VitrinaMedallas.casi(Medallas.evaluar(base(km = 0.0, viajes = 0, horas = 0.0))))
    }

    @Test
    fun `el estante se ordena con lo conseguido primero y lo bloqueado al final`() {
        val constancia = Medallas.evaluar(rico()).filter { it.medalla.categoria == CategoriaVitrina.CONSTANCIA }
        assertEquals(
            listOf("habitual", "constancia", "madrugador", "buho"),
            VitrinaMedallas.ordenar(constancia).map { it.medalla.id },
        )
        val carretera = Medallas.evaluar(rico()).filter { it.medalla.categoria == CategoriaVitrina.CARRETERA }
        assertEquals(
            "explorador",
            VitrinaMedallas
                .ordenar(carretera)
                .last()
                .medalla.id,
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun `los baremos deben crecer`() {
        Baremos(10.0, 10.0, 20.0)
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

    @Test
    fun `las calles sin referencia no cuentan como carreteras con referencia`() {
        val usos =
            listOf(
                listOf(
                    UsoVia(via(1, "secondary", "Ma-10"), 6_000.0, 3),
                    UsoVia(via(2, "residential", null, "Carrer Major"), 2_000.0, 0),
                ),
            )
        val resumen = ResumenVias.de(usos)!!
        assertEquals(2, resumen.carreteras.size)
        assertEquals(1, resumen.carreterasConReferencia)
        assertTrue(resumen.carreteras.first { it.nombre == "Ma-10" }.conReferencia)
        assertFalse(resumen.carreteras.first { it.nombre == "Carrer Major" }.conReferencia)
    }
}
