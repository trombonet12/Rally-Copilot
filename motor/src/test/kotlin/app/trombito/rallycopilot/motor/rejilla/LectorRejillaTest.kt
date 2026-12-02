package app.trombito.rallycopilot.motor.rejilla

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.ruta.Polyline6
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class LectorRejillaTest {
    private val traza = listOf(PuntoGeo(39.5, 2.6), PuntoGeo(39.501, 2.601), PuntoGeo(39.503, 2.603))
    private val poly = Polyline6.codificar(traza)

    @Suppress("LongParameterList") // un campo del TSV por parámetro
    private fun linea(
        id: String = "es.07.ma-10.c.012",
        ref: String = "Ma-10",
        sentido: String = "c",
        nombre: String = "Valldemossa - Deià",
        pkDesde: String = "78.5",
        pkHasta: String = "84.1",
        longitud: String = "5612.4",
        huella: String = "a1b2c3d4",
        trazado: String = poly,
    ) = listOf(id, ref, sentido, nombre, pkDesde, pkHasta, longitud, huella, trazado).joinToString("\t")

    private fun leer(vararg lineas: String) = LectorRejilla.leer((listOf(LectorRejilla.CABECERA) + lineas).asSequence())

    @Test
    fun `lee una celda con todos sus campos`() {
        val resultado = leer(linea())
        assertEquals(0, resultado.descartadas)
        val celda = resultado.celdas.single()
        assertEquals("es.07.ma-10.c.012", celda.id)
        assertEquals("Ma-10", celda.ref)
        assertEquals(SentidoCelda.CRECIENTE, celda.sentido)
        assertEquals("Valldemossa - Deià", celda.nombre)
        assertEquals(78.5, celda.pkDesde!!, 1e-9)
        assertEquals(84.1, celda.pkHasta!!, 1e-9)
        assertEquals(5612.4, celda.longitudM, 1e-9)
        assertEquals("a1b2c3d4", celda.huella)
        assertEquals(3, celda.traza.size)
        assertEquals(39.503, celda.traza.last().lat, 1e-6)
        assertEquals("es.07", celda.region)
    }

    @Test
    fun `pk y nombre vacios son nulos`() {
        val celda = leer(linea(sentido = "d", nombre = "", pkDesde = "", pkHasta = "")).celdas.single()
        assertEquals(SentidoCelda.DECRECIENTE, celda.sentido)
        assertNull(celda.nombre)
        assertNull(celda.pkDesde)
        assertNull(celda.pkHasta)
    }

    @Test
    fun `una cabecera desconocida es un error claro`() {
        val e =
            assertThrows(IllegalArgumentException::class.java) {
                LectorRejilla.leer(sequenceOf("#rejilla-mallorca v2", linea()))
            }
        assertTrue(e.message!!.contains("#rejilla-mallorca v1"))
        assertTrue(e.message!!.contains("#rejilla-mallorca v2"))
    }

    @Test
    fun `un archivo vacio o sin cabecera es un error`() {
        assertThrows(IllegalArgumentException::class.java) { LectorRejilla.leer(emptySequence()) }
        assertThrows(IllegalArgumentException::class.java) { LectorRejilla.leer(sequenceOf(linea())) }
    }

    @Test
    fun `salta las lineas mal formadas y las cuenta`() {
        val resultado =
            leer(
                linea(id = "es.07.ma-10.c.001"),
                "solo\tcuatro\tcampos\tnada",
                linea(id = "es.07.ma-10.c.002", sentido = "x"),
                linea(id = "es.07.ma-10.c.003", longitud = "mucho"),
                linea(id = "es.07.ma-10.c.004", longitud = "0"),
                linea(id = "es.07.ma-10.c.005", pkDesde = "km78"),
                linea(id = "es.07.ma-10.c.006", trazado = "no es polyline"),
                linea(id = "es.07.ma-10.c.007", trazado = Polyline6.codificar(listOf(traza[0], traza[0]))),
                linea(id = "es.07.ma-10.c.008", huella = ""),
                linea(id = "", sentido = "c"),
                linea(id = "es.07.ma-10.c.009"),
            )
        assertEquals(listOf("es.07.ma-10.c.001", "es.07.ma-10.c.009"), resultado.celdas.map { it.id })
        assertEquals(9, resultado.descartadas)
    }

    @Test
    fun `un id repetido se descarta y gana el primero`() {
        val resultado = leer(linea(huella = "primera"), linea(huella = "segunda"))
        assertEquals(listOf("primera"), resultado.celdas.map { it.huella })
        assertEquals(1, resultado.descartadas)
    }

    @Test
    fun `tolera BOM, lineas en blanco y finales de linea de Windows`() {
        val resultado =
            LectorRejilla.leer(
                sequenceOf("﻿${LectorRejilla.CABECERA}\r", "", linea() + "\r", "   "),
            )
        assertEquals(1, resultado.celdas.size)
        assertEquals(0, resultado.descartadas)
    }

    @Test
    fun `lee la muestra real de rally-copilot-data con sentido en mayuscula`() {
        val lineas = requireNotNull(javaClass.getResource("/rejilla/muestra-real.tsv")).readText().lineSequence()
        val r = LectorRejilla.leer(lineas.filter { it.isNotBlank() })
        assertEquals(2, r.celdas.size)
        assertEquals(0, r.descartadas)
        assertEquals("es.07.ma-10.c.000", r.celdas[0].id)
        assertEquals(SentidoCelda.CRECIENTE, r.celdas[0].sentido)
    }
}
