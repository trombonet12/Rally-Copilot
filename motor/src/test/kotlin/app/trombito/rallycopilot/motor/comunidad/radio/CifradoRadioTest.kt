package app.trombito.rallycopilot.motor.comunidad.radio

import app.trombito.rallycopilot.motor.comunidad.Base64Url
import app.trombito.rallycopilot.motor.comunidad.FirmanteSoftware
import app.trombito.rallycopilot.motor.comunidad.Hkdf
import app.trombito.rallycopilot.motor.comunidad.Identidad
import app.trombito.rallycopilot.motor.comunidad.MensajeGrupo
import app.trombito.rallycopilot.motor.comunidad.MensajeInvalido
import app.trombito.rallycopilot.motor.comunidad.MiembroFirmado
import app.trombito.rallycopilot.motor.comunidad.PaletaMiembros
import app.trombito.rallycopilot.motor.comunidad.vivo.CifradoVivo
import app.trombito.rallycopilot.motor.comunidad.vivo.Fin
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

internal const val SESION_RADIO = "0123456789abcdef"

/** Un miembro firmado de verdad (par ECDSA nuevo) para las notas de prueba. */
internal fun miembroDePrueba(
    seudonimo: String = "Joan",
    color: Int = PaletaMiembros.colores[5],
): MiembroFirmado {
    val firmante = FirmanteSoftware.generar()
    return MiembroFirmado.firmar(Identidad.crear(firmante.clavePublicaSpki(), seudonimo, color), firmante)
}

internal fun audioDePrueba(bytes: Int): ByteArray = ByteArray(bytes) { (it * 31 + 7).toByte() }

class CifradoRadioTest {
    private val clave = ByteArray(32) { it.toByte() }
    private val otraClave = ByteArray(32) { (it + 1).toByte() }
    private val nonce = ByteArray(12) { (0xA0 + it).toByte() }

    private fun nota(
        audio: ByteArray = audioDePrueba(3_000),
        miembro: MiembroFirmado = miembroDePrueba(),
    ) = NotaRadio(SESION_RADIO, miembro, 4_200, audio)

    @Test
    fun `una nota se cifra y se descifra entera, con su autor, seudonimo y color firmados`() {
        val original = nota(miembro = miembroDePrueba("Neus", PaletaMiembros.colores[3]))
        val leida = CifradoRadio(clave).descifrar(CifradoRadio(clave).cifrar(original))
        assertEquals(original, leida)
        assertEquals("Neus", leida.miembro.identidad.seudonimo)
        assertEquals(PaletaMiembros.colores[3], leida.miembro.identidad.color)
        assertEquals(SESION_RADIO, leida.sesionId)
        assertEquals(4_200, leida.duracionMs)
        assertContentEquals(original.audio, leida.audio)
    }

    @Test
    fun `el nonce aleatorio hace distintos dos cifrados de la misma nota y el fijo lo hace repetible`() {
        val cifrado = CifradoRadio(clave)
        val n = nota()
        assertNotEquals(cifrado.cifrar(n), cifrado.cifrar(n))
        assertEquals(cifrado.cifrar(n, nonce), cifrado.cifrar(n, nonce))
    }

    @Test
    fun `otra clave, un byte alterado o texto ajeno no se aceptan`() {
        val texto = CifradoRadio(clave).cifrar(nota())
        assertFailsWith<NotaRadioInvalida> { CifradoRadio(otraClave).descifrar(texto) }
        val alterado = texto.replaceRange(40, 41, if (texto[40] == 'A') "B" else "A")
        assertFailsWith<NotaRadioInvalida> { CifradoRadio(clave).descifrar(alterado) }
        assertFailsWith<NotaRadioInvalida> { CifradoRadio(clave).descifrar("no es b64u!") }
        assertFailsWith<NotaRadioInvalida> { CifradoRadio(clave).descifrar("AAAA") }
    }

    @Test
    fun `los dominios de cifrado estan separados de los mensajes de grupo y de la sesion en vivo`() {
        val vivo = CifradoVivo(clave).cifrar(Fin(SESION_RADIO, "ab12"))
        assertFailsWith<NotaRadioInvalida> { CifradoRadio(clave).descifrar(vivo) }
        val radio = CifradoRadio(clave).cifrar(nota())
        assertFailsWith<MensajeInvalido> { MensajeGrupo.descifrar(radio, clave) }
    }

    @Test
    fun `la clave del grupo tiene que medir 32 bytes y el nonce 12`() {
        assertFailsWith<IllegalArgumentException> { CifradoRadio(ByteArray(16)) }
        assertFailsWith<IllegalArgumentException> { CifradoRadio(clave).cifrar(nota(), ByteArray(8)) }
    }

    @Test
    fun `una nota del tamano maximo cabe en el limite de 60 KiB y la siguiente ni se construye`() {
        val texto = CifradoRadio(clave).cifrar(nota(audio = audioDePrueba(LimitesRadio.MAX_AUDIO_BYTES)))
        assertTrue(texto.length <= LimitesRadio.MAX_CONTENIDO_BYTES, "ocupa ${texto.length}")
        assertFailsWith<IllegalArgumentException> { nota(audio = audioDePrueba(LimitesRadio.MAX_AUDIO_BYTES + 1)) }
    }

    @Test
    fun `un mensaje de mas de 60 KiB se rechaza al recibirlo sin intentar descifrarlo`() {
        val grande = "A".repeat(LimitesRadio.MAX_CONTENIDO_BYTES + 1)
        val fallo = assertFailsWith<NotaRadioInvalida> { CifradoRadio(clave).descifrar(grande) }
        assertTrue("grande" in fallo.message.orEmpty())
    }

    @Test
    fun `una nota vacia, sin duracion o con una sesion mal formada no se construye`() {
        val miembro = miembroDePrueba()
        assertFailsWith<IllegalArgumentException> { NotaRadio(SESION_RADIO, miembro, 1_000, ByteArray(0)) }
        assertFailsWith<IllegalArgumentException> { NotaRadio(SESION_RADIO, miembro, 0, audioDePrueba(10)) }
        val demasiado = LimitesRadio.MAX_DURACION_MS + LimitesRadio.MARGEN_DURACION_MS + 1
        assertFailsWith<IllegalArgumentException> { NotaRadio(SESION_RADIO, miembro, demasiado, audioDePrueba(10)) }
        assertFailsWith<IllegalArgumentException> { NotaRadio("ABC", miembro, 1_000, audioDePrueba(10)) }
    }

    /** Sella [plano] como lo haría un miembro del grupo con la clave pero con una cabecera a su gusto. */
    private fun sellar(plano: ByteArray): String {
        val derivada = Hkdf.derivar(clave, null, "rallycopilot-radio-v1".toByteArray(Charsets.UTF_8), 32)
        val cifrador =
            Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(Cipher.ENCRYPT_MODE, SecretKeySpec(derivada, "AES"), GCMParameterSpec(128, nonce))
            }
        return Base64Url.codificar(nonce + cifrador.doFinal(plano))
    }

    private fun conCabecera(
        cabecera: String,
        audio: ByteArray = audioDePrueba(100),
    ): ByteArray {
        val h = cabecera.toByteArray(Charsets.UTF_8)
        return byteArrayOf((h.size shr 8).toByte(), h.size.toByte()) + h + audio
    }

    @Test
    fun `la presentacion del miembro va verificada y una firma de otro no vale`() {
        val bueno = miembroDePrueba("Joan").json()
        val firmaAjena = Regex("\"firma\":\"([^\"]+)\"").find(miembroDePrueba("Otro").json())!!.groupValues[1]
        val falsa = bueno.replace(Regex("\"firma\":\"[^\"]+\""), "\"firma\":\"$firmaAjena\"")
        val cabecera = """{"v":1,"s":"$SESION_RADIO","d":1000,"m":$falsa}"""
        assertFailsWith<NotaRadioInvalida> { CifradoRadio(clave).descifrar(sellar(conCabecera(cabecera))) }
        // Con la presentación buena, la misma cabecera sí vale: el rechazo es por la firma.
        val buena = """{"v":1,"s":"$SESION_RADIO","d":1000,"m":$bueno}"""
        assertEquals(1_000, CifradoRadio(clave).descifrar(sellar(conCabecera(buena))).duracionMs)
    }

    @Test
    fun `cabeceras mal formadas se rechazan`() {
        val miembro = miembroDePrueba().json()
        val cifrado = CifradoRadio(clave)
        val malas =
            listOf(
                """{"v":2,"s":"$SESION_RADIO","d":1000,"m":$miembro}""",
                """{"v":1,"s":"$SESION_RADIO","m":$miembro}""",
                """{"v":1,"s":"$SESION_RADIO","d":1000,"m":$miembro,"x":1}""",
                """{"v":1,"s":"zz","d":1000,"m":$miembro}""",
                """{"v":1,"s":"$SESION_RADIO","d":0,"m":$miembro}""",
                """{"v":1,"s":"$SESION_RADIO","d":99999999999,"m":$miembro}""",
                """{"v":1,"s":"$SESION_RADIO","d":1000,"m":"no es un objeto"}""",
                "esto no es json",
            )
        for (cabecera in malas) {
            assertFailsWith<NotaRadioInvalida>(cabecera) { cifrado.descifrar(sellar(conCabecera(cabecera))) }
        }
    }

    @Test
    fun `un plano sin cabecera, con una longitud imposible o sin audio se rechaza`() {
        val cifrado = CifradoRadio(clave)
        assertFailsWith<NotaRadioInvalida> { cifrado.descifrar(sellar(byteArrayOf(0))) }
        assertFailsWith<NotaRadioInvalida> { cifrado.descifrar(sellar(byteArrayOf(0x7F, 0x7F, 1, 2, 3))) }
        val miembro = miembroDePrueba().json()
        val cabecera = """{"v":1,"s":"$SESION_RADIO","d":1000,"m":$miembro}"""
        assertFailsWith<NotaRadioInvalida> { cifrado.descifrar(sellar(conCabecera(cabecera, ByteArray(0)))) }
    }
}
