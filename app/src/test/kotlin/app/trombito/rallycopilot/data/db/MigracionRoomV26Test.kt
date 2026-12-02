package app.trombito.rallycopilot.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * v25 -> v26 (H38, grupos de amigos): las tablas `grupo`, `miembro`, `mensaje_grupo`, `pasada_grupo` e
 * `identidad_respaldo` nacen vacías sin tocar lo anterior; los mensajes y las pasadas se deduplican por contenido y
 * todo cuelga del grupo en cascada. Nombre de base corto (MAX_PATH).
 */
@RunWith(RobolectricTestRunner::class)
class MigracionRoomV26Test {
    private val contexto = ApplicationProvider.getApplicationContext<Context>()
    private val antigua = BaseAntigua(contexto)
    private var base: RallyDatabase? = null

    @After
    fun cerrar() {
        base?.close()
        base = null
        contexto.deleteDatabase(BaseAntigua.NOMBRE)
    }

    private fun sembrarV25() {
        val archivo = antigua.crear(25)
        SQLiteDatabase.openDatabase(archivo.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL(
                "INSERT INTO recorrido (id, inicioMs, finMs, distanciaM, destinoNombre, viasTroceadas, llegado) " +
                    "VALUES (1, 100, 200, 5000.0, NULL, 1, 0)",
            )
            db.execSQL(
                "INSERT INTO pasada_celda (celdaId, huella, inicio, totalMs, marcas, recorridoId) " +
                    "VALUES ('es.07.ma-10.c.001', 'h1', 150, 90000, '0:0;1000000:90000', 1)",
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
        totalMs: Long,
        autor: String = "aaaaaaaaaaaaaaaa",
    ) = PasadaGrupoEntity(
        grupoId = "g1",
        autor = autor,
        celdaId = "es.07.ma-10.c.001",
        huella = "h1",
        dia = "2026-12-01",
        totalMs = totalMs,
        marcas = "0:0;1000:$totalMs",
        seudonimo = "Joan",
        color = 1,
        firmaOk = true,
        recibidoEn = 5,
    )

    @Test
    fun `lo anterior se conserva y las tablas de grupos nacen vacias`() =
        runBlocking {
            sembrarV25()
            val db = migrar()
            val dao = db.comunidadDao()

            assertEquals(1, db.rejillaDao().contar())
            assertEquals(26, RallyDatabase.VERSION)
            assertEquals(RallyDatabase.VERSION, db.openHelper.writableDatabase.version)
            assertTrue(dao.grupos().first().isEmpty())
            assertTrue(dao.miembros().first().isEmpty())
            assertEquals(0, dao.contarPasadas("g1"))
            db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM identidad_respaldo").use {
                assertTrue(it.moveToFirst())
                assertEquals(0, it.getInt(0))
            }
        }

    @Test
    fun `mensajes y pasadas se deduplican por contenido y se borran con el grupo`() =
        runBlocking {
            sembrarV25()
            val dao = migrar().comunidadDao()
            assertTrue(dao.insertarGrupo(GrupoEntity("g1", "Amigos", "rc1.x", 1)) > 0)
            assertEquals(-1L, dao.insertarGrupo(GrupoEntity("g1", "Otro", "rc1.y", 2)))
            dao.guardarMiembro(MiembroEntity("g1", "aaaaaaaaaaaaaaaa", "Joan", 1, "clave"))

            assertTrue(dao.insertarMensaje(MensajeGrupoEntity("g1", "p|a|c|d|1", "texto1", 5)) > 0)
            assertEquals(-1L, dao.insertarMensaje(MensajeGrupoEntity("g1", "p|a|c|d|1", "otro texto cifrado", 6)))
            assertTrue(dao.insertarPasada(pasada(90_000)) > 0)
            assertEquals(-1L, dao.insertarPasada(pasada(90_000)))
            assertTrue(dao.insertarPasada(pasada(80_000)) > 0)
            assertEquals(listOf("texto1"), dao.textosDeMensajes("g1"))
            assertEquals(2, dao.contarPasadas("g1"))
            assertEquals(1, dao.contarPasada("g1", "aaaaaaaaaaaaaaaa", "es.07.ma-10.c.001", "2026-12-01", 80_000))

            dao.borrarGrupo("g1")

            assertNull(dao.grupo("g1"))
            assertEquals(0, dao.contarPasadas("g1"))
            assertTrue(dao.textosDeMensajes("g1").isEmpty())
            assertTrue(dao.miembrosDe("g1").isEmpty())
            assertNotNull(checkNotNull(base).rejillaDao().mejoresPorCelda().singleOrNull())
        }
}
