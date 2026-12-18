package app.trombito.rallycopilot.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.trombito.rallycopilot.data.ajustes.aDominio
import app.trombito.rallycopilot.domain.ajustes.TamanoTextoConduccion
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * v30 -> v31 (tamaño del texto de conducción): `ajustes_conduccion` gana `tamanoTextoConduccion` con `'GRANDE'`, así
 * que quien ya usaba la app pasa al tamaño nuevo del cartel de maniobra y de las notas, y el resto de la fila se
 * conserva. Nombre de base corto (MAX_PATH).
 */
@RunWith(RobolectricTestRunner::class)
class MigracionRoomV31Test {
    private val contexto = ApplicationProvider.getApplicationContext<Context>()
    private val antigua = BaseAntigua(contexto)
    private var base: RallyDatabase? = null

    @After
    fun cerrar() {
        base?.close()
        base = null
        contexto.deleteDatabase(BaseAntigua.NOMBRE)
    }

    private fun sembrarV30() {
        val archivo = antigua.crear(30)
        SQLiteDatabase.openDatabase(archivo.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL(
                "UPDATE ajustes_conduccion SET casaLat = 39.6, casaLon = 2.9, avisarCruces = 0, avisarPuentes = 1, " +
                    "trabajoLat = 39.7, trabajoLon = 3.0, tiposAvisoOcultos = 'STOP', mostrarExploracion = 0",
            )
        }
    }

    private fun migrar(): RallyDatabase =
        Room
            .databaseBuilder(contexto, RallyDatabase::class.java, BaseAntigua.NOMBRE)
            .addMigrations(*TODAS_LAS_MIGRACIONES)
            .allowMainThreadQueries()
            .build()
            .also { base = it }

    @Test
    fun `los ajustes existentes se conservan y el tamano del texto nace en Grande`() =
        runBlocking {
            sembrarV30()
            val db = migrar()

            assertTrue(RallyDatabase.VERSION >= 31)
            assertEquals(RallyDatabase.VERSION, db.openHelper.writableDatabase.version)
            val fila = checkNotNull(db.ajustesConduccionDao().observar().first())
            assertEquals("GRANDE", fila.tamanoTextoConduccion)
            assertEquals(TamanoTextoConduccion.GRANDE, fila.aDominio().tamanoTexto)
            assertEquals(39.6, checkNotNull(fila.casaLat), 0.0)
            assertEquals(39.7, checkNotNull(fila.trabajoLat), 0.0)
            assertEquals("STOP", fila.tiposAvisoOcultos)
            assertFalse(fila.avisarCruces)
            assertTrue(fila.avisarPuentes)
            assertFalse(fila.mostrarExploracion)
        }

    @Test
    fun `el tamano del texto se guarda y se lee en cada paso`() =
        runBlocking {
            sembrarV30()
            val dao = migrar().ajustesConduccionDao()
            val fila = checkNotNull(dao.observar().first())

            TamanoTextoConduccion.entries.forEach { paso ->
                dao.guardar(fila.copy(tamanoTextoConduccion = paso.name))
                val leida = checkNotNull(dao.observar().first())
                assertEquals(paso.name, leida.tamanoTextoConduccion)
                assertEquals(paso, leida.aDominio().tamanoTexto)
            }
        }
}
