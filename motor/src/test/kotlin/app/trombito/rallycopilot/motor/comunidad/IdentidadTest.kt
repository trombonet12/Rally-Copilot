package app.trombito.rallycopilot.motor.comunidad

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.MessageDigest
import kotlin.math.pow

class IdentidadTest {
    private val spki = Vectores.SPKI_BYTES

    @Test
    fun `autor son los 16 hex del SHA-256 de la clave publica`() {
        assertEquals(Vectores.AUTOR_ESPERADO, Identidad.autorDe(spki))
        val sha = MessageDigest.getInstance("SHA-256").digest(spki).joinToString("") { "%02x".format(it) }
        assertEquals(sha.take(16), Identidad.autorDe(spki))
        assertEquals(16, Identidad.autorDe(spki).length)
    }

    @Test
    fun `crear sanea el seudonimo y elige el color del autor`() {
        val id = Identidad.crear(spki, "  Joan \u0000 López\n")
        assertEquals("Joan López", id.seudonimo)
        assertEquals(Base64Url.codificar(spki), id.clave)
        assertEquals(Vectores.AUTOR_ESPERADO, id.autor)
        assertEquals(PaletaMiembros.colorDe(id.autor), id.color)
        assertTrue(PaletaMiembros.contiene(id.color))
        assertEquals(id, Identidad.crear(spki, "Joan López", id.color))
    }

    @Test
    fun `el seudonimo mide de 1 a 20 caracteres`() {
        assertEquals("Piloto", Identidad.sanearSeudonimo(""))
        assertEquals("Piloto", Identidad.sanearSeudonimo(" \u0007​\n "))
        assertEquals("x".repeat(20), Identidad.sanearSeudonimo("x".repeat(50)))
        assertEquals("a".repeat(19), Identidad.sanearSeudonimo("a".repeat(19) + " " + "b".repeat(10)))
        assertTrue(Identidad.esSeudonimoValido("Joan"))
        assertTrue(Identidad.esSeudonimoValido("x".repeat(20)))
        assertFalse(Identidad.esSeudonimoValido(""))
        assertFalse(Identidad.esSeudonimoValido("x".repeat(21)))
        assertFalse(Identidad.esSeudonimoValido(" Joan"))
        assertFalse(Identidad.esSeudonimoValido("Jo  an"))
        assertFalse(Identidad.esSeudonimoValido("Jo\nan"))
    }

    @Test
    fun `quita invisibles que falsean el texto y no parte emojis`() {
        // U+202E invierte el sentido de lectura; U+200B es un espacio de ancho cero.
        assertEquals("Joan", Identidad.sanearSeudonimo("‮Jo​an"))
        val emojis = "😀".repeat(25) // 25 caritas, cada una un par sustituto
        val corto = Identidad.sanearSeudonimo(emojis)
        assertEquals(20, corto.codePointCount(0, corto.length))
        assertEquals("😀".repeat(20), corto)
        assertEquals("ab", Identidad.sanearSeudonimo("a\uD83Db")) // sustituto suelto fuera
    }

    @Test
    fun `sanear es idempotente`() {
        listOf("", " a  b ", "x".repeat(40), "a b ".repeat(10), "😀 hola \u0000 mundo", "Ñandú  Ç").forEach {
            val una = Identidad.sanearSeudonimo(it)
            assertEquals(una, Identidad.sanearSeudonimo(una))
        }
    }

    @Test
    fun `el constructor valida clave, seudonimo y color`() {
        val clave = Base64Url.codificar(spki)
        val color = PaletaMiembros.colores[0]
        assertThrows(IllegalArgumentException::class.java) { Identidad("no es una clave!", "Joan", color) }
        val ceros = Base64Url.codificar(ByteArray(91))
        assertThrows(IllegalArgumentException::class.java) { Identidad(ceros, "Joan", color) }
        assertThrows(IllegalArgumentException::class.java) { Identidad(clave, "", color) }
        assertThrows(IllegalArgumentException::class.java) { Identidad(clave, "Joan", 0xFF123456.toInt()) }
    }

    @Test
    fun `clavePublicaSpki devuelve los bytes de la clave`() {
        assertTrue(Identidad.crear(spki, "Joan").clavePublicaSpki().contentEquals(spki))
    }

    @Test
    fun `la paleta tiene 8 colores opacos y distintos`() {
        assertEquals(8, PaletaMiembros.colores.size)
        assertEquals(8, PaletaMiembros.colores.toSet().size)
        assertTrue(PaletaMiembros.colores.all { (it ushr 24) == 0xFF })
    }

    @Test
    fun `cada color se lee sobre el mapa claro y sobre el oscuro (contraste al menos 3 a 1)`() {
        val claro = 0xFFF2EFE9.toInt()
        val oscuro = 0xFF1F2328.toInt()
        PaletaMiembros.colores.forEach {
            assertTrue("${it.toUInt().toString(16)} sobre claro", contraste(it, claro) >= 3.0)
            assertTrue("${it.toUInt().toString(16)} sobre oscuro", contraste(it, oscuro) >= 3.0)
        }
    }

    @Test
    fun `colorDe es estable y cubre toda la paleta`() {
        assertEquals(PaletaMiembros.colorDe("00aabbccddeeff00"), PaletaMiembros.colorDe("00aabbccddeeff00"))
        assertEquals(PaletaMiembros.colores[0], PaletaMiembros.colorDe("00".padEnd(16, '0')))
        assertEquals(PaletaMiembros.colores[1], PaletaMiembros.colorDe("01".padEnd(16, '0')))
        assertEquals(PaletaMiembros.colores[7], PaletaMiembros.colorDe("ff".padEnd(16, '0'))) // 255 % 8 = 7
        val usados = (0..255).map { PaletaMiembros.colorDe("%02x".format(it).padEnd(16, '0')) }.toSet()
        assertEquals(PaletaMiembros.colores.toSet(), usados)
    }

    private fun luminancia(argb: Int): Double {
        fun canal(c: Int): Double {
            val v = c / 255.0
            return if (v <= 0.03928) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
        }
        val rojo = canal((argb shr 16) and 0xFF)
        val verde = canal((argb shr 8) and 0xFF)
        val azul = canal(argb and 0xFF)
        return 0.2126 * rojo + 0.7152 * verde + 0.0722 * azul
    }

    private fun contraste(
        a: Int,
        b: Int,
    ): Double {
        val (alto, bajo) = listOf(luminancia(a), luminancia(b)).sortedDescending()
        return (alto + 0.05) / (bajo + 0.05)
    }
}
