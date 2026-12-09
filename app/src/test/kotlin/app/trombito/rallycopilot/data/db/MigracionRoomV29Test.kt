package app.trombito.rallycopilot.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * v28 -> v29 (canales de voz): la columna `canalesVoz` se rellena desde el `modoCopiloto` antiguo (SILENCIO -> ninguno,
 * SOLO_ALERTAS -> alertas y ruta, NOTAS y COMPLETO -> los tres). Nombre de base corto (MAX_PATH).
 */
@RunWith(RobolectricTestRunner::class)
class MigracionRoomV29Test {
    private val contexto = ApplicationProvider.getApplicationContext<Context>()
    private val antigua = BaseAntigua(contexto)
    private var base: RallyDatabase? = null

    @After
    fun cerrar() {
        base?.close()
        base = null
        contexto.deleteDatabase(BaseAntigua.NOMBRE)
    }

    private fun migrar(modoAntiguo: String): String? =
        runBlocking {
            val archivo = antigua.crear(28)
            SQLiteDatabase.openDatabase(archivo.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
                db.execSQL("UPDATE ajustes_conduccion SET modoCopiloto = '$modoAntiguo'")
            }
            val nueva =
                Room
                    .databaseBuilder(contexto, RallyDatabase::class.java, BaseAntigua.NOMBRE)
                    .addMigrations(*TODAS_LAS_MIGRACIONES)
                    .allowMainThreadQueries()
                    .build()
            base = nueva
            val fila =
                nueva
                    .ajustesConduccionDao()
                    .observar()
                    .first()
                    ?.canalesVoz
            assertEquals(RallyDatabase.VERSION, nueva.openHelper.writableDatabase.version)
            nueva.close()
            base = null
            contexto.deleteDatabase(BaseAntigua.NOMBRE)
            fila
        }

    @Test
    fun `el silencio antiguo queda sin ningun canal`() {
        assertEquals("", migrar("SILENCIO"))
    }

    @Test
    fun `solo alertas antiguo queda en alertas y ruta`() {
        assertEquals("ALERTAS,RUTA", migrar("SOLO_ALERTAS"))
    }

    @Test
    fun `notas y completo antiguos quedan con los tres canales`() {
        assertEquals("ALERTAS,NOTAS,RUTA", migrar("NOTAS"))
        assertEquals("ALERTAS,NOTAS,RUTA", migrar("COMPLETO"))
    }
}
