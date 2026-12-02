package app.trombito.rallycopilot.motor.comunidad.nostr

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** BIP-340 contra `bip-0340/test-vectors.csv` (copia exacta en `src/test/resources`). */
class SchnorrBip340Test {
    @Suppress("LongParameterList") // una fila del CSV oficial de BIP-340: sus columnas, sin agrupar
    private class Vector(
        val indice: Int,
        val claveSecreta: ByteArray?,
        val clavePublica: ByteArray,
        val aux: ByteArray?,
        val mensaje: ByteArray,
        val firma: ByteArray,
        val valido: Boolean,
        val nota: String,
    )

    private fun hex(texto: String) = Hex.decodificar(texto.lowercase())

    private val vectores: List<Vector> by lazy {
        val csv =
            checkNotNull(javaClass.getResourceAsStream("/bip340-test-vectors.csv")) { "Falta el CSV de vectores" }
                .bufferedReader(Charsets.UTF_8)
                .readLines()
        csv.drop(1).filter { it.isNotBlank() }.map { linea ->
            val c = linea.split(",", limit = 8)
            Vector(
                indice = c[0].toInt(),
                claveSecreta = c[1].takeIf { it.isNotEmpty() }?.let(::hex),
                clavePublica = hex(c[2]),
                aux = c[3].takeIf { it.isNotEmpty() }?.let(::hex),
                mensaje = hex(c[4]),
                firma = hex(c[5]),
                valido = c[6] == "TRUE",
                nota = c.getOrElse(7) { "" },
            )
        }
    }

    @Test
    fun `el CSV trae los 19 vectores oficiales`() {
        assertEquals((0..18).toList(), vectores.map { it.indice })
    }

    @Test
    fun `la clave publica sale de la secreta en los vectores de firma`() {
        val conClave = vectores.filter { it.claveSecreta != null }
        assertEquals(listOf(0, 1, 2, 3, 15, 16, 17, 18), conClave.map { it.indice })
        for (v in conClave) {
            val publica = SchnorrBip340.clavePublica(checkNotNull(v.claveSecreta))
            assertContentEquals(v.clavePublica, publica, "vector ${v.indice}")
        }
    }

    @Test
    fun `firmar reproduce las firmas oficiales byte a byte`() {
        for (v in vectores.filter { it.claveSecreta != null }) {
            val firma = SchnorrBip340.firmar(v.mensaje, checkNotNull(v.claveSecreta), checkNotNull(v.aux))
            assertContentEquals(v.firma, firma, "vector ${v.indice}")
        }
    }

    @Test
    fun `verificar acepta y rechaza como dicen los 19 vectores`() {
        for (v in vectores) {
            assertEquals(
                v.valido,
                SchnorrBip340.verificar(v.mensaje, v.clavePublica, v.firma),
                "vector ${v.indice} ${v.nota}",
            )
        }
    }

    @Test
    fun `una firma con el aux por defecto valida y cambia entre llamadas`() {
        val sk = hex("b7e151628aed2a6abf7158809cf4f3c762e7160f38b4da56a784d9045190cfef")
        val mensaje = ByteArray(32) { it.toByte() }
        val a = SchnorrBip340.firmar(mensaje, sk)
        val b = SchnorrBip340.firmar(mensaje, sk)
        val pub = SchnorrBip340.clavePublica(sk)
        assertTrue(SchnorrBip340.verificar(mensaje, pub, a))
        assertTrue(SchnorrBip340.verificar(mensaje, pub, b))
        assertFalse(a.contentEquals(b), "el aux aleatorio debe cambiar la firma")
    }

    @Test
    fun `cambiar un byte del mensaje o de la firma invalida`() {
        val sk = hex("b7e151628aed2a6abf7158809cf4f3c762e7160f38b4da56a784d9045190cfef")
        val mensaje = ByteArray(32) { it.toByte() }
        val pub = SchnorrBip340.clavePublica(sk)
        val firma = SchnorrBip340.firmar(mensaje, sk)
        assertFalse(SchnorrBip340.verificar(mensaje.copyOf().also { it[0] = 9 }, pub, firma))
        assertFalse(SchnorrBip340.verificar(mensaje, pub, firma.copyOf().also { it[40] = (it[40] + 1).toByte() }))
        assertFalse(SchnorrBip340.verificar(mensaje, pub, firma.copyOf(63)))
        assertFalse(SchnorrBip340.verificar(mensaje, pub.copyOf(31), firma))
    }

    @Test
    fun `una clave secreta fuera de rango se rechaza`() {
        assertFailsWith<IllegalArgumentException> { SchnorrBip340.clavePublica(ByteArray(32)) }
        assertFailsWith<IllegalArgumentException> { SchnorrBip340.clavePublica(ByteArray(32) { 0xFF.toByte() }) }
        assertFailsWith<IllegalArgumentException> { SchnorrBip340.clavePublica(ByteArray(31) { 1 }) }
    }
}
