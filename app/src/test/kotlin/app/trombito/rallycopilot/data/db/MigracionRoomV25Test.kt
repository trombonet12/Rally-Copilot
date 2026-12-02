package app.trombito.rallycopilot.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * v24 -> v25 (H37, rejilla de tramos compartidos): la tabla `pasada_celda` nace vacía sin tocar nada de lo anterior;
 * sus pasadas se guardan sin duplicarse y sobreviven al borrado de su viaje. Nombre de base corto (MAX_PATH).
 */
@RunWith(RobolectricTestRunner::class)
class MigracionRoomV25Test {
    private val contexto = ApplicationProvider.getApplicationContext<Context>()
    private val antigua = BaseAntigua(contexto)
    private var base: RallyDatabase? = null

    @After
    fun cerrar() {
        base?.close()
        base = null
        contexto.deleteDatabase(BaseAntigua.NOMBRE)
    }

    private fun sembrarV24() {
        val archivo = antigua.crear(24)
        SQLiteDatabase.openDatabase(archivo.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL(
                "INSERT INTO recorrido (id, inicioMs, finMs, distanciaM, destinoNombre, viasTroceadas, llegado) " +
                    "VALUES (1, 100, 200, 5000.0, NULL, 1, 0)",
            )
            db.execSQL(
                "INSERT INTO tramo (id, nombre, traza, longitudM, sectores, microsectores, creadoEn) " +
                    "VALUES ('t1', 'Mi tramo', 'x', 1000.0, '250.0,500.0', '', 1)",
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

    private fun pasada(
        inicio: Long,
        recorridoId: Long? = 1,
    ) = PasadaCeldaEntity(
        celdaId = "es.07.ma-10.c.001",
        huella = "h1",
        inicio = inicio,
        totalMs = 90_000,
        marcas = "0:0;1000000:90000",
        recorridoId = recorridoId,
    )

    @Test
    fun `lo anterior se conserva y las pasadas de celda nacen vacias`() =
        runBlocking {
            sembrarV24()
            val db = migrar()

            assertEquals("Mi tramo", db.tramosDao().tramo("t1")?.nombre)
            assertEquals(0, db.rejillaDao().contar())
            assertEquals(RallyDatabase.VERSION, db.openHelper.writableDatabase.version)
            assertTrue(RallyDatabase.VERSION >= 25)
        }

    @Test
    fun `una pasada de celda no se duplica y sobrevive al borrado de su viaje`() =
        runBlocking {
            sembrarV24()
            val dao = migrar().rejillaDao()

            assertTrue(dao.insertar(pasada(inicio = 150)) > 0)
            assertEquals(-1L, dao.insertar(pasada(inicio = 150)))
            assertEquals(1, dao.pasadasDeCelda("es.07.ma-10.c.001").size)

            checkNotNull(base).recorridosDao().borrar(1)

            val tras = dao.pasadasDeCelda("es.07.ma-10.c.001").single()
            assertNull(tras.recorridoId)
        }
}
