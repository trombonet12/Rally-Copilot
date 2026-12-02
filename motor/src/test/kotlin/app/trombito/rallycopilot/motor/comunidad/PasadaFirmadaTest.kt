package app.trombito.rallycopilot.motor.comunidad

import app.trombito.rallycopilot.motor.tramos.MarcaTiempo
import app.trombito.rallycopilot.motor.tramos.Pasada
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PasadaFirmadaTest {
    private val firmante = Vectores.firmante()
    private val identidad = Identidad.crear(firmante.clavePublicaSpki(), "Joan", PaletaMiembros.colores[0])

    private fun pasadaDe(
        autor: String = identidad.autor,
        marcas: List<MarcaCompartida> = MARCAS,
        totalMs: Long = 7400,
    ) = PasadaCompartida(
        celda = "es.07.ma-10.c.012",
        huella = "a1b2c3d4",
        dia = "2026-12-02",
        totalMs = totalMs,
        marcas = marcas,
        autor = autor,
        seudonimo = "Joan",
        color = PaletaMiembros.colores[0],
    )

    private fun motivo(json: String): MotivoRechazo =
        assertThrows(FirmadoRechazado::class.java) { PasadaFirmada.desdeJson(json) }.motivo

    @Test
    fun `el cuerpo canonico es exactamente el del vector (claves en orden fijo, sin espacios)`() {
        assertEquals(Vectores.AUTOR_ESPERADO, identidad.autor)
        assertEquals(Vectores.CUERPO, pasadaDe().cuerpoCanonico())
        assertEquals(Vectores.CUERPO, String(pasadaDe().bytesCanonicos(), Charsets.UTF_8))
        assertEquals(PaletaMiembros.colores[0].toLong() and 0xFFFFFFFFL, Vectores.COLOR)
    }

    @Test
    fun `vector fijo - la pasada firmada por otra implementacion se acepta y se reescribe igual`() {
        val firmada = PasadaFirmada.desdeJson(Vectores.PASADA_FIRMADA)
        assertEquals(pasadaDe(), firmada.pasada)
        assertEquals(Vectores.PASADA_FIRMADA, firmada.json())
        assertEquals(Vectores.SPKI, firmada.clave)
        assertEquals(Vectores.FIRMA, firmada.firma)
        assertEquals(identidad, firmada.identidad())
    }

    @Test
    fun `firmar y volver a leer da la misma pasada verificada`() {
        val firmada = PasadaFirmada.firmar(pasadaDe(), firmante)
        val firma = Base64Url.decodificar(firmada.firma)
        assertTrue(Verificador.verificar(firmante.clavePublicaSpki(), pasadaDe().bytesCanonicos(), firma))
        val leida = PasadaFirmada.desdeJson(firmada.json())
        assertEquals(firmada, leida)
        assertEquals(firmada.hashCode(), leida.hashCode())
    }

    @Test
    fun `firmar exige que el autor sea el del firmante`() {
        assertThrows(IllegalArgumentException::class.java) {
            PasadaFirmada.firmar(pasadaDe(autor = "0000000000000000"), firmante)
        }
        assertThrows(IllegalArgumentException::class.java) {
            PasadaFirmada.firmar(pasadaDe(), FirmanteSoftware.generar())
        }
    }

    @Test
    fun `se rechaza si cambia cualquier campo firmado (firma no valida)`() {
        val cambios =
            listOf(
                "\"totalMs\":7400" to "\"totalMs\":7399",
                "[50,2900]" to "[50,2901]",
                "\"celda\":\"es.07.ma-10.c.012\"" to "\"celda\":\"es.07.ma-10.c.013\"",
                "\"huella\":\"a1b2c3d4\"" to "\"huella\":\"a1b2c3d5\"",
                "2026-12-02" to "2026-12-03",
                "\"seudonimo\":\"Joan\"" to "\"seudonimo\":\"Joana\"",
                "\"color\":4293212469" to "\"color\":${PaletaMiembros.colores[1].toLong() and 0xFFFFFFFFL}",
            )
        cambios.forEach { (de, a) ->
            assertEquals("$de -> $a", MotivoRechazo.FIRMA, motivo(Vectores.PASADA_FIRMADA.replace(de, a)))
        }
    }

    @Test
    fun `se rechaza si un solo byte de la firma o de la clave esta alterado`() {
        val firma = Vectores.FIRMA
        val rota = firma.substring(0, 20) + (if (firma[20] == 'A') 'B' else 'A') + firma.substring(21)
        assertEquals(MotivoRechazo.FIRMA, motivo(Vectores.PASADA_FIRMADA.replace(firma, rota)))
        // clave de otro firmante: ya no cuadra el autor
        val otra = FirmanteSoftware.generar().clavePublicaSpki()
        assertEquals(
            MotivoRechazo.AUTOR,
            motivo(Vectores.PASADA_FIRMADA.replace(Vectores.SPKI, Base64Url.codificar(otra))),
        )
    }

    @Test
    fun `se rechaza si el autor no coincide con la clave aunque la firma sea valida`() {
        val ajeno = FirmanteSoftware.generar()
        val cuerpo = pasadaDe(autor = Identidad.autorDe(firmante.clavePublicaSpki()))
        // el firmante ajeno firma una pasada que dice ser de otro: la firma es valida, el autor no
        val json =
            Sobre.escribir(
                cuerpo.cuerpoCanonico(),
                Base64Url.codificar(ajeno.clavePublicaSpki()),
                Sobre.firmar(cuerpo.cuerpoCanonico(), ajeno),
            )
        assertEquals(MotivoRechazo.AUTOR, motivo(json))
    }

    @Test
    fun `se rechaza si las marcas no son monotonas`() {
        val tiempoAtras = Vectores.PASADA_FIRMADA.replace("[100,5700]", "[100,2000]")
        assertEquals(MotivoRechazo.MARCAS, motivo(tiempoAtras))
        val distanciaAtras = Vectores.PASADA_FIRMADA.replace("[100,5700]", "[40,5700]")
        assertEquals(MotivoRechazo.MARCAS, motivo(distanciaAtras))
        val e =
            assertThrows(FirmadoRechazado::class.java) {
                pasadaDe(marcas = listOf(MarcaCompartida(0, 0), MarcaCompartida(100, 5), MarcaCompartida(50, 9)))
            }
        assertEquals(MotivoRechazo.MARCAS, e.motivo)
    }

    @Test
    fun `las marcas con distancia o tiempo repetidos son validas (monotonas, no estrictas)`() {
        val marcas = listOf(0 to 0L, 50 to 100L, 50 to 100L, 80 to 100L).map { (d, t) -> MarcaCompartida(d, t) }
        assertEquals(marcas, pasadaDe(marcas = marcas, totalMs = 100).marcas)
    }

    @Test
    fun `el orden de las claves del cuerpo recibido no importa, se firma el canonico`() {
        val desordenado =
            """{"cuerpo":{"color":4293212469,"seudonimo":"Joan","autor":"${Vectores.AUTOR_ESPERADO}",""" +
                """"marcas":[[0,0],[50,2900],[100,5700],[130,7400]],"totalMs":7400,"dia":"2026-12-02",""" +
                """"huella":"a1b2c3d4","celda":"es.07.ma-10.c.012","v":1},"clave":"${Vectores.SPKI}",""" +
                """"firma":"${Vectores.FIRMA}"}"""
        assertEquals(Vectores.PASADA_FIRMADA, PasadaFirmada.desdeJson(desordenado).json())
    }

    @Test
    fun `formato incorrecto se rechaza`() {
        val malos =
            listOf(
                "",
                "no es json",
                "[]",
                "{}",
                Vectores.PASADA_FIRMADA.replace(",\"firma\"", ",\"otra\":1,\"firma\""), // clave extra en el sobre
                Vectores.PASADA_FIRMADA.replace("\"v\":1,", "\"v\":1,\"x\":0,"), // clave extra en el cuerpo
                Vectores.PASADA_FIRMADA.replace("\"v\":1,", "\"v\":2,"),
                Vectores.PASADA_FIRMADA.replace("\"totalMs\":7400", "\"totalMs\":\"7400\""),
                Vectores.PASADA_FIRMADA.replace("\"totalMs\":7400", "\"totalMs\":7400.5"),
                Vectores.PASADA_FIRMADA.replace("\"totalMs\":7400", "\"totalMs\":0"),
                Vectores.PASADA_FIRMADA.replace("2026-12-02", "2026-02-30"),
                Vectores.PASADA_FIRMADA.replace("2026-12-02", "02/12/2026"),
                Vectores.PASADA_FIRMADA.replace("[50,2900]", "[50]"),
                Vectores.PASADA_FIRMADA.replace("[50,2900]", "[50,\"2900\"]"),
                Vectores.PASADA_FIRMADA.replace("[[0,0],[50,2900],[100,5700],[130,7400]]", "[[0,0]]"),
                Vectores.PASADA_FIRMADA.replace("[0,0],", "[-1,0],"),
                Vectores.PASADA_FIRMADA.replace("\"color\":4293212469", "\"color\":4278190080"), // fuera de la paleta
                Vectores.PASADA_FIRMADA.replace("\"color\":4293212469", "\"color\":-1"),
                Vectores.PASADA_FIRMADA.replace("\"seudonimo\":\"Joan\"", "\"seudonimo\":\"\""),
                Vectores.PASADA_FIRMADA.replace("\"seudonimo\":\"Joan\"", "\"seudonimo\":\"${"x".repeat(21)}\""),
                Vectores.PASADA_FIRMADA.replace("\"seudonimo\":\"Joan\"", "\"seudonimo\":\" Joan\""),
                Vectores.PASADA_FIRMADA.replace("\"autor\":\"${Vectores.AUTOR_ESPERADO}\"", "\"autor\":\"ABC\""),
                Vectores.PASADA_FIRMADA.replace("a1b2c3d4", "con espacios"),
                Vectores.PASADA_FIRMADA.replace(",\"clave\":\"${Vectores.SPKI}\"", ",\"clave\":\"@@@\""),
                Vectores.PASADA_FIRMADA.replace(",\"clave\":\"${Vectores.SPKI}\"", ",\"clave\":\"AAAA\""),
                Vectores.PASADA_FIRMADA.replace(Vectores.FIRMA, "@@@"),
                Vectores.PASADA_FIRMADA.replace("\"cuerpo\":{", "\"cuerpo\":["),
            )
        malos.forEach { assertEquals("«$it»", MotivoRechazo.FORMATO, motivo(it)) }
    }

    @Test
    fun `rechaza una pasada con demasiadas marcas`() {
        val marcas = List(PasadaCompartida.MAX_MARCAS + 1) { MarcaCompartida(it, it.toLong()) }
        assertThrows(FirmadoRechazado::class.java) { pasadaDe(marcas = marcas, totalMs = 1) }
    }

    @Test
    fun `desde una Pasada del motor remuestrea cada 50 m y no lleva coordenadas`() {
        val pasada =
            Pasada(
                "tramo-1",
                listOf(0.0 to 0L, 30.0 to 2000L, 120.0 to 8000L, 130.4 to 8600L).map { (d, t) -> MarcaTiempo(d, t) },
                8600,
            )
        val compartida = PasadaCompartida.desde(pasada, "es.07.ma-10.c.012", "a1b2c3d4", "2026-12-02", identidad)
        assertEquals(
            listOf(0 to 0L, 50 to 3333L, 100 to 6667L, 130 to 8600L).map { (d, t) -> MarcaCompartida(d, t) },
            compartida.marcas,
        )
        assertEquals(8600L, compartida.totalMs)
        assertEquals(identidad.autor, compartida.autor)
        assertEquals(identidad.seudonimo, compartida.seudonimo)
        assertEquals(identidad.color, compartida.color)
        val json = compartida.cuerpoCanonico()
        assertFalse(json.contains("lat") || json.contains("lon"))
    }

    @Test
    fun `desde una Pasada que empieza despues de la salida usa la primera marca`() {
        val pasada = Pasada("t", listOf(MarcaTiempo(49.7, 1000), MarcaTiempo(260.0, 12000)), 12000)
        val marcas = PasadaCompartida.desde(pasada, "celda", "h", "2026-01-01", identidad).marcas
        assertEquals(MarcaCompartida(50, 1000), marcas.first())
        assertEquals(listOf(50, 100, 150, 200, 250, 260), marcas.map { it.distanciaM })
        assertTrue(marcas.zipWithNext().all { (a, b) -> b.tMs >= a.tMs })
        assertEquals(MarcaCompartida(260, 12000), marcas.last())
    }

    @Test
    fun `ida y vuelta con la Pasada del motor conserva la curva`() {
        val compartida = PasadaFirmada.desdeJson(Vectores.PASADA_FIRMADA).pasada
        val pasada = compartida.haciaPasada()
        assertEquals("es.07.ma-10.c.012", pasada.tramoId)
        assertEquals(7400L, pasada.totalMs)
        assertEquals(listOf(0.0, 50.0, 100.0, 130.0), pasada.tiempos.map { it.distanciaM })
        assertEquals(listOf(0L, 2900L, 5700L, 7400L), pasada.tiempos.map { it.tMs })
        assertEquals(4300.0, pasada.tiempoEn(75.0)!!, 1e-9)
        assertEquals("otro", compartida.haciaPasada("otro").tramoId)
    }

    @Test
    fun `desde exige una pasada con marcas`() {
        assertThrows(IllegalArgumentException::class.java) {
            PasadaCompartida.desde(Pasada("t", emptyList(), 1), "c", "h", "2026-01-01", identidad)
        }
    }

    @Test
    fun `el seudonimo con comillas y acentos se escapa y se conserva`() {
        val id = Identidad.crear(firmante.clavePublicaSpki(), "Joan \"Tòfol\" \\o/", PaletaMiembros.colores[0])
        val firmada = PasadaFirmada.firmar(pasadaDe().copy(seudonimo = id.seudonimo), firmante)
        val leida = PasadaFirmada.desdeJson(firmada.json())
        assertEquals("Joan \"Tòfol\" \\o/", leida.pasada.seudonimo)
    }

    private companion object {
        val MARCAS =
            listOf(0 to 0L, 50 to 2900L, 100 to 5700L, 130 to 7400L).map { (d, t) -> MarcaCompartida(d, t) }
    }
}
