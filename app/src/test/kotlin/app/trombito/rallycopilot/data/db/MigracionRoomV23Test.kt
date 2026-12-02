package app.trombito.rallycopilot.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * v22 -> v23 (avisos de resaltos y de rasantes): los ajustes de Joan se conservan tal cual y las dos columnas nuevas
 * nacen activas (el comportamiento de siempre). Nombre de base corto (MAX_PATH en Windows).
 */
@RunWith(RobolectricTestRunner::class)
class MigracionRoomV23Test {
    private val contexto = ApplicationProvider.getApplicationContext<Context>()
    private val antigua = BaseAntigua(contexto)
    private var base: RallyDatabase? = null

    @After
    fun cerrar() {
        base?.close()
        base = null
        contexto.deleteDatabase(BaseAntigua.NOMBRE)
    }

    private fun sembrarV22() {
        val archivo = antigua.crear(22)
        SQLiteDatabase.openDatabase(archivo.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL("UPDATE ajustes_conduccion SET nivelZoom = 2, avisarPuentes = 1, avisarRotondas = 0")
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
    fun `los ajustes se conservan y resaltos y rasantes nacen activos`() =
        runBlocking {
            sembrarV22()
            val dao = migrar().ajustesConduccionDao()
            val migrados = checkNotNull(dao.observar().first())

            assertEquals(true, migrados.avisarResaltos)
            assertEquals(true, migrados.avisarRasantes)
            assertEquals(2, migrados.nivelZoom)
            assertEquals(true, migrados.avisarPuentes)
            assertEquals(false, migrados.avisarRotondas)
        }

    @Test
    fun `resaltos y rasantes se pueden apagar y guardar de forma independiente`() =
        runBlocking {
            sembrarV22()
            val dao = migrar().ajustesConduccionDao()
            dao.guardar(checkNotNull(dao.observar().first()).copy(avisarRasantes = false))
            val guardados = checkNotNull(dao.observar().first())

            assertEquals(true, guardados.avisarResaltos)
            assertEquals(false, guardados.avisarRasantes)
        }

    @Test
    fun `la base migrada llega a la version actual`() =
        runBlocking {
            sembrarV22()
            val db = migrar().openHelper.writableDatabase

            assertEquals(RallyDatabase.VERSION, db.version)
            assertTrue(db.version >= 23)
        }
}
