package app.trombito.rallycopilot.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * v29 -> v30 (trabajo, avisos ocultos y análisis G): `ajustes_conduccion` gana el trabajo, los tipos de aviso ocultos y
 * las dos capas de mapa apagables sin tocar los valores existentes; `estilo_recorrido` gana la rosa y los picos G,
 * nulos en los viajes anteriores; tabla nueva `pasada_seccion` (pasada real de una sección completa de la ruta
 * guiada), vacía. Nombre de base corto (MAX_PATH).
 */
@RunWith(RobolectricTestRunner::class)
class MigracionRoomV30Test {
    private val contexto = ApplicationProvider.getApplicationContext<Context>()
    private val antigua = BaseAntigua(contexto)
    private var base: RallyDatabase? = null

    @After
    fun cerrar() {
        base?.close()
        base = null
        contexto.deleteDatabase(BaseAntigua.NOMBRE)
    }

    private fun sembrarV29() {
        val archivo = antigua.crear(29)
        SQLiteDatabase.openDatabase(archivo.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL(
                "UPDATE ajustes_conduccion SET casaLat = 39.6, casaLon = 2.9, avisarCruces = 0, avisarPuentes = 1, " +
                    "avisarRasantes = 0, canalesVoz = ''",
            )
            db.execSQL(
                "INSERT INTO recorrido (id, inicioMs, finMs, distanciaM, destinoNombre, viasTroceadas, llegado) " +
                    "VALUES (1, 100, 200, 5000.0, NULL, 1, 0)",
            )
            db.execSQL(
                "INSERT INTO estilo_recorrido VALUES " +
                    "(1, 300.0, 5000.0, 0.4, 0.3, 0.5, 2, 1, 3, 200.0, 20.0, 300.0, 80)",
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
    fun `los ajustes existentes se conservan y lo nuevo nace con sus valores por defecto`() =
        runBlocking {
            sembrarV29()
            val db = migrar()

            assertTrue(RallyDatabase.VERSION >= 30)
            assertEquals(RallyDatabase.VERSION, db.openHelper.writableDatabase.version)
            val fila = checkNotNull(db.ajustesConduccionDao().observar().first())
            assertEquals(2, fila.nivelZoom)
            assertEquals(39.6, checkNotNull(fila.casaLat), 0.0)
            assertEquals(2.9, checkNotNull(fila.casaLon), 0.0)
            assertFalse(fila.avisarCruces)
            assertTrue(fila.avisarPuentes)
            assertFalse(fila.avisarRasantes)
            assertEquals("", fila.canalesVoz)
            assertNull(fila.trabajoLat)
            assertNull(fila.trabajoLon)
            assertEquals("", fila.tiposAvisoOcultos)
            assertFalse(fila.ocultarRadaresMapa)
            assertFalse(fila.ocultarIncidenciasMapa)
            // La animación «Búsqueda» nace encendida (columna añadida dentro de la propia migración 29 -> 30).
            assertTrue(fila.mostrarExploracion)
        }

    @Test
    fun `lo nuevo de los ajustes se guarda y se lee`() =
        runBlocking {
            sembrarV29()
            val dao = migrar().ajustesConduccionDao()
            val fila = checkNotNull(dao.observar().first())

            dao.guardar(
                fila.copy(
                    trabajoLat = 39.7,
                    trabajoLon = 3.0,
                    tiposAvisoOcultos = "TUNEL,STOP",
                    ocultarRadaresMapa = true,
                    ocultarIncidenciasMapa = true,
                    mostrarExploracion = false,
                ),
            )

            val leida = checkNotNull(dao.observar().first())
            assertEquals(39.7, checkNotNull(leida.trabajoLat), 0.0)
            assertEquals(3.0, checkNotNull(leida.trabajoLon), 0.0)
            assertEquals("TUNEL,STOP", leida.tiposAvisoOcultos)
            assertTrue(leida.ocultarRadaresMapa)
            assertTrue(leida.ocultarIncidenciasMapa)
            assertFalse(leida.mostrarExploracion)
        }

    @Test
    fun `el estilo anterior se conserva sin rosa ni picos y admite los nuevos`() =
        runBlocking {
            sembrarV29()
            val dao = migrar().estiloDao()

            val anterior = checkNotNull(dao.observar(1).first())
            assertEquals(80, anterior.suavidad)
            assertEquals(300.0, anterior.segundos, 0.0)
            assertNull(anterior.rosaG)
            assertNull(anterior.picosG)

            dao.guardar(anterior.copy(rosaG = "rosa", picosG = "picos"))
            val nuevo = checkNotNull(dao.observar(1).first())
            assertEquals("rosa", nuevo.rosaG)
            assertEquals("picos", nuevo.picosG)
            assertNotNull(dao.observarTodos().first().single())
        }

    @Test
    fun `las pasadas de seccion nacen vacias, se guardan sin repetirse y se podan a las mas rapidas`() =
        runBlocking {
            sembrarV29()
            val dao = migrar().tramosDao()
            assertTrue(dao.pasadasSeccion().isEmpty())

            val pasada =
                PasadaSeccionEntity(
                    clave = "A+B",
                    longitudM = 3_000.0,
                    inicio = 1_000L,
                    totalMs = 150_000L,
                    marcas = "0:0;2990000:150000",
                )
            dao.anadirPasadaSeccion(pasada)
            dao.anadirPasadaSeccion(pasada)
            assertEquals(listOf("A+B"), dao.pasadasSeccion().map { it.clave })

            for (i in 1..PASADAS_SECCION_MAX + 2) {
                dao.anadirPasadaSeccion(pasada.copy(inicio = 2_000L + i, totalMs = 150_000L + i))
            }
            val guardadas = dao.pasadasSeccion()
            assertEquals(PASADAS_SECCION_MAX, guardadas.size)
            assertEquals(150_000L, guardadas.first().totalMs)
        }
}
