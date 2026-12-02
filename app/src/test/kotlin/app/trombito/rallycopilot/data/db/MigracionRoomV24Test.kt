package app.trombito.rallycopilot.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * v23 -> v24 (tramos de vía que crecen): la tabla `pasada_sector` nace vacía y no se toca ningún tramo ni pasada
 * existentes; sus pasadas se borran con el tramo. Nombre de base corto (MAX_PATH en Windows).
 */
@RunWith(RobolectricTestRunner::class)
class MigracionRoomV24Test {
    private val contexto = ApplicationProvider.getApplicationContext<Context>()
    private val antigua = BaseAntigua(contexto)
    private var base: RallyDatabase? = null

    @After
    fun cerrar() {
        base?.close()
        base = null
        contexto.deleteDatabase(BaseAntigua.NOMBRE)
    }

    private fun sembrarV23() {
        val archivo = antigua.crear(23)
        SQLiteDatabase.openDatabase(archivo.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL(
                "INSERT INTO tramo (id, nombre, traza, longitudM, sectores, microsectores, creadoEn) " +
                    "VALUES ('t1', 'Mi tramo', 'x', 1000.0, '250.0,500.0', '', 1)",
            )
            db.execSQL(
                "INSERT INTO pasada (tramoId, inicio, totalMs, marcas) VALUES ('t1', 7, 90000, '0:0;1000000:90000')",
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
    fun `los tramos y sus pasadas se conservan y las pasadas de sector nacen vacias`() =
        runBlocking {
            sembrarV23()
            val dao = migrar().tramosDao()

            assertEquals("Mi tramo", dao.tramo("t1")?.nombre)
            assertEquals(1, dao.pasadas("t1").size)
            assertTrue(dao.pasadasSector("t1").isEmpty())
            assertEquals(0, dao.contarPasadasSector())
        }

    @Test
    fun `una pasada de sector se guarda aparte y se borra con su tramo`() =
        runBlocking {
            sembrarV23()
            val dao = migrar().tramosDao()
            dao.anadirPasadaSector(
                PasadaSectorEntity(
                    tramoId = "t1",
                    desdeM = 0.0,
                    hastaM = 500.0,
                    inicio = 9,
                    totalMs = 40_000,
                    marcas = "0:0;500000:40000",
                ),
            )

            // No es una pasada del tramo entero: el récord, la media y los contadores no la ven.
            assertEquals(1, dao.pasadasSector("t1").size)
            assertEquals(90_000L, dao.mejorPasada("t1")?.totalMs)
            assertEquals(1, dao.pasadas("t1").size)
            assertEquals(9L, dao.tramo("t1")?.ultimoUso)

            dao.borrar("t1")

            assertTrue(dao.pasadasSector("t1").isEmpty())
        }

    @Test
    fun `la base migrada llega a la version actual`() =
        runBlocking {
            sembrarV23()
            val db = migrar().openHelper.writableDatabase

            assertEquals(RallyDatabase.VERSION, db.version)
            assertTrue(db.version >= 24)
        }
}
