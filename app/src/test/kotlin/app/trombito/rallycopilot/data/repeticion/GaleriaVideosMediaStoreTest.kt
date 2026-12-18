package app.trombito.rallycopilot.data.repeticion

import android.content.ContentProvider
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import androidx.test.core.app.ApplicationProvider
import app.trombito.rallycopilot.domain.repeticion.VideoRepeticion
import app.trombito.rallycopilot.motor.repeticion.FormatoRender
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.util.ReflectionHelpers
import java.io.File

/** El proveedor `media` de pruebas: apunta lo que se le inserta, actualiza y borra y escribe en un archivo. */
class ProveedorMediaFalso : ContentProvider() {
    val insertados = mutableListOf<ContentValues>()
    val actualizados = mutableListOf<ContentValues>()
    var borrados = 0
    var rechazarInsercion = false
    lateinit var destino: File

    override fun onCreate() = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null

    override fun insert(
        uri: Uri,
        values: ContentValues?,
    ): Uri? {
        if (rechazarInsercion) return null
        insertados += ContentValues(values ?: ContentValues())
        return ContentUris.withAppendedId(uri, insertados.size.toLong())
    }

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int {
        actualizados += ContentValues(values ?: ContentValues())
        return 1
    }

    override fun delete(
        uri: Uri,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int {
        borrados++
        return 1
    }

    override fun openFile(
        uri: Uri,
        mode: String,
    ): ParcelFileDescriptor =
        ParcelFileDescriptor.open(
            destino,
            ParcelFileDescriptor.MODE_READ_WRITE or ParcelFileDescriptor.MODE_CREATE,
        )
}

@RunWith(RobolectricTestRunner::class)
class GaleriaVideosMediaStoreTest {
    private val contexto = ApplicationProvider.getApplicationContext<Context>()
    private val galeria = GaleriaVideosMediaStore(contexto, Dispatchers.Unconfined)
    private val origen = File(contexto.cacheDir, "repeticion_vertical_1700000000000.mp4")
    private lateinit var media: ProveedorMediaFalso

    @Before
    fun preparar() {
        origen.writeBytes(ByteArray(2_048) { (it % 251).toByte() })
        media = Robolectric.buildContentProvider(ProveedorMediaFalso::class.java).create("media").get()
        media.destino = File(contexto.cacheDir, "destino-galeria.mp4").also { it.delete() }
    }

    @After
    fun limpiar() {
        origen.delete()
        media.destino.delete()
    }

    private fun video(archivo: File = origen) = VideoRepeticion(archivo.path, FormatoRender.VERTICAL_9_16, 1L, 2_048L)

    @Test
    fun `desde Android 10 copia el video a Peliculas con IS_PENDING mientras escribe y lo libera al acabar`() =
        runBlocking {
            assertTrue(galeria.disponible)
            assertTrue(galeria.guardar(video()))
            val alta = media.insertados.single()
            assertEquals(origen.name, alta.getAsString(MediaStore.Video.Media.DISPLAY_NAME))
            assertEquals("video/mp4", alta.getAsString(MediaStore.Video.Media.MIME_TYPE))
            assertEquals("Movies/Rally Copilot", alta.getAsString(MediaStore.Video.Media.RELATIVE_PATH))
            assertEquals(1, alta.getAsInteger(MediaStore.Video.Media.IS_PENDING))
            assertEquals(0, media.actualizados.single().getAsInteger(MediaStore.Video.Media.IS_PENDING))
            assertEquals(0, media.borrados)
            assertEquals(origen.readBytes().toList(), media.destino.readBytes().toList())
        }

    @Test
    fun `si el video ya no existe no deja ninguna fila a medias`() =
        runBlocking {
            assertFalse(galeria.guardar(video(File(contexto.cacheDir, "no-existe.mp4"))))
            assertTrue(media.insertados.isEmpty())
            assertEquals(0, media.borrados)
        }

    @Test
    fun `si MediaStore rechaza el alta dice que no`() =
        runBlocking {
            media.rechazarInsercion = true
            assertFalse(galeria.guardar(video()))
            assertTrue(media.actualizados.isEmpty())
        }

    @Test
    fun `en Android 9 o anterior no esta disponible y no toca MediaStore`() {
        // Sin @Config(sdk): otra versión de Android en el mismo JVM rompe la carga de los tests Compose nativos.
        val real = Build.VERSION.SDK_INT
        ReflectionHelpers.setStaticField(Build.VERSION::class.java, "SDK_INT", Build.VERSION_CODES.P)
        try {
            runBlocking {
                assertFalse(galeria.disponible)
                assertFalse(galeria.guardar(video()))
                assertTrue(media.insertados.isEmpty())
            }
        } finally {
            ReflectionHelpers.setStaticField(Build.VERSION::class.java, "SDK_INT", real)
        }
    }
}
