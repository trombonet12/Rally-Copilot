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
 * v26 -> v27 (pasadas guardadas dos veces): se borran las pasadas idénticas (mismo `tramoId`, `inicio` y `totalMs`) de
 * `pasada` y de `pasada_sector`, se conserva la de menor `id` y un índice único impide que se repitan. Nombre de base
 * corto (MAX_PATH).
 */
@RunWith(RobolectricTestRunner::class)
class MigracionRoomV27Test {
    private val contexto = ApplicationProvider.getApplicationContext<Context>()
    private val antigua = BaseAntigua(contexto)
    private var base: RallyDatabase? = null

    @After
    fun cerrar() {
        base?.close()
        base = null
        contexto.deleteDatabase(BaseAntigua.NOMBRE)
    }

    private fun sembrarV26ConDuplicados() {
        val archivo = antigua.crear(26)
        SQLiteDatabase.openDatabase(archivo.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL(
                "INSERT INTO recorrido (id, inicioMs, finMs, distanciaM, destinoNombre, viasTroceadas, llegado) " +
                    "VALUES (98, 100, 200, 5000.0, NULL, 1, 0)",
            )
            for (id in listOf("t1", "t2")) {
                db.execSQL(
                    "INSERT INTO tramo (id, nombre, traza, longitudM, sectores, microsectores, creadoEn) " +
                        "VALUES ('$id', NULL, 'x', 1000.0, '', '', 1)",
                )
            }
            // 1 y 3 son la misma pasada (la 3 con otros puntos); 2 tiene otra salida; 4 es de otro tramo.
            pasada(db, 1, "t1", 7, 90_000, null)
            pasada(db, 2, "t1", 8, 90_000, 98)
            pasada(db, 3, "t1", 7, 90_000, 98)
            pasada(db, 4, "t2", 7, 90_000, null)
            pasada(db, 5, "t1", 7, 80_000, null)
            // Tres iguales en pasada_sector: queda la de menor id.
            sector(db, 10, "t1", 7, 40_000)
            sector(db, 11, "t1", 7, 40_000)
            sector(db, 12, "t1", 7, 40_000)
            sector(db, 13, "t1", 7, 41_000)
            sembrarCasiDuplicados(db)
        }
    }

    /** t3: la conducción en vivo y el troceado fechan la misma pasada con unos segundos y ms de diferencia. */
    private fun sembrarCasiDuplicados(db: SQLiteDatabase) {
        db.execSQL(
            "INSERT INTO recorrido (id, inicioMs, finMs, distanciaM, destinoNombre, viasTroceadas, llegado) " +
                "VALUES (99, 100, 200, 5000.0, NULL, 1, 0)",
        )
        db.execSQL(
            "INSERT INTO tramo (id, nombre, traza, longitudM, sectores, microsectores, creadoEn) " +
                "VALUES ('t3', NULL, 'x', 1000.0, '', '', 1)",
        )
        pasada(db, 20, "t3", 1_000_000, 90_000, 98) // se queda (menor id)
        pasada(db, 21, "t3", 1_003_000, 91_000, 98) // casi duplicada de la 20: se borra
        pasada(db, 22, "t3", 1_010_000, 90_000, 98) // salida a 10 s: se queda
        pasada(db, 23, "t3", 1_001_000, 90_000, 99) // otro recorrido: se queda
        pasada(db, 24, "t3", 1_002_000, 93_000, 98) // total a 3 s: se queda
        pasada(db, 25, "t3", 1_001_000, 90_500, null) // sin recorrido no se da por duplicada: se queda
        pasada(db, 26, "t3", 1_002_000, 90_300, null)
        sector(db, 30, "t3", 1_000_000, 40_000, 98)
        sector(db, 31, "t3", 1_002_000, 40_500, 98) // casi duplicado del 30: se borra
        sector(db, 32, "t3", 1_003_000, 40_500, 99) // otro recorrido y otra salida (índice único): se queda
    }

    @Suppress("LongParameterList") // las columnas de la fila que se siembra
    private fun pasada(
        db: SQLiteDatabase,
        id: Int,
        tramo: String,
        inicio: Long,
        total: Long,
        recorrido: Int?,
    ) = db.execSQL(
        "INSERT INTO pasada (id, tramoId, inicio, totalMs, marcas, recorridoId) " +
            "VALUES ($id, '$tramo', $inicio, $total, '0:0;1000000:$total', ${recorrido ?: "NULL"})",
    )

    @Suppress("LongParameterList") // las columnas de la fila que se siembra
    private fun sector(
        db: SQLiteDatabase,
        id: Int,
        tramo: String,
        inicio: Long,
        total: Long,
        recorrido: Int? = null,
    ) = db.execSQL(
        "INSERT INTO pasada_sector (id, tramoId, desdeM, hastaM, inicio, totalMs, marcas, recorridoId) " +
            "VALUES ($id, '$tramo', 0.0, 500.0, $inicio, $total, '0:0;500000:$total', ${recorrido ?: "NULL"})",
    )

    private fun migrar(): RallyDatabase =
        Room
            .databaseBuilder(contexto, RallyDatabase::class.java, BaseAntigua.NOMBRE)
            .addMigrations(*TODAS_LAS_MIGRACIONES)
            .allowMainThreadQueries()
            .build()
            .also { base = it }

    @Test
    fun `borra las pasadas duplicadas dejando la de menor id y conserva el resto`() =
        runBlocking {
            sembrarV26ConDuplicados()
            val dao = migrar().tramosDao()

            assertTrue(RallyDatabase.VERSION >= 27)
            assertEquals(listOf(1L, 2L, 5L), dao.pasadas("t1").map { it.id }.sorted())
            assertEquals(listOf(4L), dao.pasadas("t2").map { it.id })
            assertEquals(listOf(10L, 13L), dao.pasadasSector("t1").map { it.id }.sorted())
            assertEquals(RallyDatabase.VERSION, checkNotNull(base).openHelper.writableDatabase.version)
        }

    @Test
    fun `borra tambien las casi duplicadas del mismo recorrido y respeta las de otro recorrido o sin recorrido`() =
        runBlocking {
            sembrarV26ConDuplicados()
            val dao = migrar().tramosDao()

            assertEquals(listOf(20L, 22L, 23L, 24L, 25L, 26L), dao.pasadas("t3").map { it.id }.sorted())
            assertEquals(listOf(30L, 32L), dao.pasadasSector("t3").map { it.id }.sorted())
        }

    @Test
    fun `tras migrar la misma pasada no se guarda dos veces ni en pasada ni en pasada_sector`() =
        runBlocking {
            sembrarV26ConDuplicados()
            val dao = migrar().tramosDao()
            val repetida = PasadaEntity(tramoId = "t1", inicio = 8, totalMs = 90_000, marcas = "m", recorridoId = 98)
            val sectorRepetido =
                PasadaSectorEntity(
                    tramoId = "t1",
                    desdeM = 0.0,
                    hastaM = 500.0,
                    inicio = 7,
                    totalMs = 40_000,
                    marcas = "m",
                )

            // Devuelve el id de la que ya estaba y no inserta otra.
            assertEquals(2L, dao.anadirPasada(repetida))
            assertEquals(10L, dao.anadirPasadaSector(sectorRepetido))
            assertEquals(3, dao.pasadas("t1").size)
            assertEquals(2, dao.pasadasSector("t1").size)
            // Una pasada distinta sí entra.
            assertTrue(dao.anadirPasada(repetida.copy(inicio = 99)) > 5L)
            assertEquals(4, dao.pasadas("t1").size)
        }
}
