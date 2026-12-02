package app.trombito.rallycopilot.data.copia

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.trombito.rallycopilot.data.comunidad.AjustesComunidadMemoria
import app.trombito.rallycopilot.data.comunidad.AlmacenIdentidadMemoria
import app.trombito.rallycopilot.data.comunidad.GestorIdentidad
import app.trombito.rallycopilot.data.db.RallyDatabase
import app.trombito.rallycopilot.motor.comunidad.PaletaMiembros
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipInputStream

/**
 * El par de claves de comunidad viaja en la copia de seguridad (tabla `identidad_respaldo` del zip) y vuelve a otro
 * Keystore al restaurar, sin quedarse en la base viva. Nombres cortos (MAX_PATH en Windows con Robolectric).
 */
@RunWith(RobolectricTestRunner::class)
class CopiaIdentidadTest {
    private val contexto = ApplicationProvider.getApplicationContext<Context>()
    private val nombre = "ci.db"
    private val abiertas = mutableListOf<RallyDatabase>()
    private lateinit var archivo: File
    private lateinit var base: RallyDatabase

    @Before
    fun preparar() {
        contexto.deleteDatabase(nombre)
        archivo = contexto.getDatabasePath(nombre)
        archivo.parentFile?.mkdirs()
        base = abrir()
    }

    @After
    fun cerrar() {
        abiertas.forEach { if (it.isOpen) it.close() }
        contexto.deleteDatabase(nombre)
    }

    private fun abrir(): RallyDatabase =
        Room
            .databaseBuilder(contexto, RallyDatabase::class.java, nombre)
            .allowMainThreadQueries()
            .build()
            .also { abiertas += it }

    private fun copia(identidad: GestorIdentidad?) =
        CopiaSeguridad(base, archivo, InfoApp("1", 1), Dispatchers.IO, ahora = { 1L }, identidad = identidad)

    private fun movilConIdentidad(): GestorIdentidad =
        GestorIdentidad(AlmacenIdentidadMemoria(), AjustesComunidadMemoria()).also {
            it.cambiar("Joan", PaletaMiembros.colores[2])
        }

    private fun exportar(identidad: GestorIdentidad?): ByteArray =
        ByteArrayOutputStream().also { runBlocking { copia(identidad).exportar(it) } }.toByteArray()

    private fun baseDelZip(zip: ByteArray): ByteArray {
        ZipInputStream(ByteArrayInputStream(zip)).use { entrada ->
            generateSequence { entrada.nextEntry }.forEach { if (it.name == "rally.db") return entrada.readBytes() }
        }
        error("el zip no lleva rally.db")
    }

    private fun filasDeIdentidad(bytes: ByteArray): List<List<String>> {
        val temporal = File(archivo.parentFile, "z.db")
        temporal.writeBytes(bytes)
        try {
            return SQLiteDatabase.openDatabase(temporal.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                db.rawQuery("SELECT clavePublica, clavePrivada, seudonimo FROM identidad_respaldo", null).use { c ->
                    buildList { while (c.moveToNext()) add(listOf(c.getString(0), c.getString(1), c.getString(2))) }
                }
            }
        } finally {
            temporal.delete()
        }
    }

    @Test
    fun `la copia lleva el par de claves y la base viva sigue sin el`() {
        val origen = movilConIdentidad()
        val zip = exportar(origen)

        val filas = filasDeIdentidad(baseDelZip(zip))
        assertEquals(1, filas.size)
        assertEquals("Joan", filas.single()[2])
        assertEquals(origen.paraCopia()!!.clavePrivada, filas.single()[1])
        // La base viva (la que sigue abierta) no tiene la clave privada.
        base.close()
        assertTrue(filasDeIdentidad(archivo.readBytes()).isEmpty())
    }

    @Test
    fun `sin identidad la copia no lleva nada`() {
        assertTrue(filasDeIdentidad(baseDelZip(exportar(null))).isEmpty())
        val sinPar = GestorIdentidad(AlmacenIdentidadMemoria(), AjustesComunidadMemoria())
        assertTrue(filasDeIdentidad(baseDelZip(exportar(sinPar))).isEmpty())
    }

    @Test
    fun `restaurar en otro movil recupera la identidad y no deja la clave en la base`() {
        val origen = movilConIdentidad()
        val yo = origen.identidad()!!
        val clavePrivada = origen.paraCopia()!!.clavePrivada
        val zip = exportar(origen)

        val ajustesNuevo = AjustesComunidadMemoria()
        val nuevo = GestorIdentidad(AlmacenIdentidadMemoria(), ajustesNuevo)
        runBlocking { copia(nuevo).importar(ByteArrayInputStream(zip)) }

        assertEquals(yo, nuevo.identidad())
        assertTrue(ajustesNuevo.normasAceptadas)
        assertFalse(base.isOpen)
        val bytes = archivo.readBytes()
        assertTrue(filasDeIdentidad(bytes).isEmpty())
        assertFalse(String(bytes, Charsets.ISO_8859_1).contains(clavePrivada))
    }

    @Test
    fun `importar con una copia sin identidad no cambia la del movil`() {
        val zip = exportar(null)
        val conPar = movilConIdentidad()
        val antes = conPar.identidad()

        runBlocking { copia(conPar).importar(ByteArrayInputStream(zip)) }

        assertEquals(antes, conPar.identidad())
    }
}
