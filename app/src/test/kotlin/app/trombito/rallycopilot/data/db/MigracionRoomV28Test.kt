package app.trombito.rallycopilot.data.db

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * v27 -> v28 (estilo de conducción): la tabla `estilo_recorrido` nace vacía sin tocar lo anterior, guarda un resumen
 * por recorrido (reemplazable) y se borra en cascada con el recorrido. Nombre de base corto (MAX_PATH).
 */
@RunWith(RobolectricTestRunner::class)
class MigracionRoomV28Test {
    private val contexto = ApplicationProvider.getApplicationContext<Context>()
    private val antigua = BaseAntigua(contexto)
    private var base: RallyDatabase? = null

    @After
    fun cerrar() {
        base?.close()
        base = null
        contexto.deleteDatabase(BaseAntigua.NOMBRE)
    }

    private fun sembrarV27() {
        val archivo = antigua.crear(27)
        SQLiteDatabase.openDatabase(archivo.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL(
                "INSERT INTO recorrido (id, inicioMs, finMs, distanciaM, destinoNombre, viasTroceadas, llegado) " +
                    "VALUES (1, 100, 200, 5000.0, NULL, 1, 0)",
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

    private fun estilo(
        id: Long,
        suavidad: Int = 80,
    ) = EstiloRecorridoEntity(
        idRecorrido = id,
        segundos = 300.0,
        distanciaM = 5_000.0,
        maxFrenadaG = 0.4f,
        maxAceleracionG = 0.3f,
        maxLateralG = 0.5f,
        frenadasBruscas = 2,
        aceleracionesBruscas = 1,
        curvasBruscas = 3,
        segundosConLimite = 200.0,
        segundosSobreLimite = 20.0,
        excesoKmhSegundos = 300.0,
        suavidad = suavidad,
    )

    @Test
    fun `lo anterior se conserva y la tabla de estilo nace vacia`() =
        runBlocking {
            sembrarV27()
            val db = migrar()

            assertTrue(RallyDatabase.VERSION >= 28)
            assertEquals(RallyDatabase.VERSION, db.openHelper.writableDatabase.version)
            assertEquals(5_000.0, checkNotNull(db.recorridosDao().recorrido(1)).distanciaM, 0.0)
            assertTrue(
                db
                    .estiloDao()
                    .observarTodos()
                    .first()
                    .isEmpty(),
            )
            assertNull(db.estiloDao().observar(1).first())
        }

    @Test
    fun `guarda reemplaza y lee el estilo de un recorrido`() =
        runBlocking {
            sembrarV27()
            val dao = migrar().estiloDao()

            dao.guardar(estilo(1))
            dao.guardar(estilo(1, suavidad = 60))

            assertEquals(estilo(1, suavidad = 60), dao.observar(1).first())
            assertEquals(1, dao.observarTodos().first().size)
        }

    @Test
    fun `sin recorrido no se guarda estilo y al borrarlo se va el suyo`() =
        runBlocking {
            sembrarV27()
            val db = migrar()
            val dao = db.estiloDao()

            val huerfano = runCatching { dao.guardar(estilo(99)) }
            assertTrue(huerfano.exceptionOrNull() is SQLiteConstraintException)
            dao.guardar(estilo(1))

            db.recorridosDao().borrar(1)

            assertTrue(dao.observarTodos().first().isEmpty())
        }
}
