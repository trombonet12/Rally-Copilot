package app.trombito.rallycopilot.motor.comunidad

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class MiembroFirmadoTest {
    private val firmante = Vectores.firmante()
    private val identidad = Identidad.crear(firmante.clavePublicaSpki(), "Joan", PaletaMiembros.colores[0])

    private fun motivo(json: String): MotivoRechazo =
        assertThrows(FirmadoRechazado::class.java) { MiembroFirmado.desdeJson(json) }.motivo

    @Test
    fun `vector fijo - la presentacion firmada por otra implementacion se acepta y se reescribe igual`() {
        val miembro = MiembroFirmado.desdeJson(Vectores.MIEMBRO_FIRMADO)
        assertEquals(identidad, miembro.identidad)
        assertEquals(Vectores.MIEMBRO_FIRMADO, miembro.json())
        assertEquals(Vectores.AUTOR_ESPERADO, miembro.identidad.autor)
    }

    @Test
    fun `firmar y leer ida y vuelta`() {
        val miembro = MiembroFirmado.firmar(identidad, firmante)
        assertEquals(miembro, MiembroFirmado.desdeJson(miembro.json()))
        val esperado =
            "{\"v\":1,\"autor\":\"${identidad.autor}\",\"clave\":\"${identidad.clave}\"," +
                "\"seudonimo\":\"Joan\",\"color\":4293212469}"
        assertEquals(esperado, miembro.cuerpoCanonico())
    }

    @Test
    fun `firmar exige la clave del firmante`() {
        assertThrows(IllegalArgumentException::class.java) {
            MiembroFirmado.firmar(identidad, FirmanteSoftware.generar())
        }
    }

    @Test
    fun `cambiar el seudonimo o el color invalida la firma`() {
        val v = Vectores.MIEMBRO_FIRMADO
        assertEquals(MotivoRechazo.FIRMA, motivo(v.replace("\"seudonimo\":\"Joan\"", "\"seudonimo\":\"Pep\"")))
        val otroColor = PaletaMiembros.colores[3].toLong() and 0xFFFFFFFFL
        assertEquals(MotivoRechazo.FIRMA, motivo(v.replace("\"color\":4293212469", "\"color\":$otroColor")))
    }

    @Test
    fun `un autor que no es el de la clave se rechaza`() {
        val v = Vectores.MIEMBRO_FIRMADO
        val ajeno = v.replace("\"autor\":\"${Vectores.AUTOR_ESPERADO}\"", "\"autor\":\"0000000000000000\"")
        assertEquals(MotivoRechazo.AUTOR, motivo(ajeno))
    }

    @Test
    fun `formato incorrecto se rechaza`() {
        val v = Vectores.MIEMBRO_FIRMADO
        val malos =
            listOf(
                "",
                "{}",
                v.replace("\"v\":1", "\"v\":2"),
                v.replace("\"v\":1,", "\"v\":1,\"x\":1,"),
                v.replace("\"color\":4293212469", "\"color\":1"), // fuera de la paleta
                v.replace("\"seudonimo\":\"Joan\"", "\"seudonimo\":\"\""),
                // la clave del cuerpo no es la del sobre
                v.replaceFirst(Vectores.SPKI, Base64Url.codificar(FirmanteSoftware.generar().clavePublicaSpki())),
            )
        malos.forEach { assertEquals("«$it»", MotivoRechazo.FORMATO, motivo(it)) }
    }
}
