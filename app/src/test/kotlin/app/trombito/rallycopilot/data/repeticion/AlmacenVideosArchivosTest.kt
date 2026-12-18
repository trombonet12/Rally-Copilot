package app.trombito.rallycopilot.data.repeticion

import android.content.Context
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
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class AlmacenVideosArchivosTest {
    private val contexto = ApplicationProvider.getApplicationContext<Context>()
    private val raiz = File(contexto.filesDir, "repeticion")
    private val almacen = AlmacenVideosArchivos(contexto, Dispatchers.Unconfined)

    @Before
    @After
    fun limpiar() {
        raiz.deleteRecursively()
    }

    private fun archivo(
        id: Long,
        nombre: String,
        bytes: Int = 10,
    ): File = File(almacen.directorioDe(id), nombre).also { it.writeBytes(ByteArray(bytes)) }

    @Test
    fun `el directorio del recorrido se crea dentro de files repeticion`() {
        val ruta = almacen.directorioDe(7L)
        assertEquals(File(raiz, "7").absolutePath, ruta)
        assertTrue(File(ruta).isDirectory)
    }

    @Test
    fun `sin videos la lista sale vacia`() =
        runBlocking {
            assertTrue(almacen.listar(99L).isEmpty())
        }

    @Test
    fun `lista los videos del mas reciente al mas antiguo con su formato y tamano`() =
        runBlocking {
            archivo(7L, "repeticion_vertical_1000.mp4", bytes = 30)
            archivo(7L, "repeticion_horizontal_3000.mp4", bytes = 50)
            archivo(7L, "repeticion_vertical_2000.mp4", bytes = 40)
            val videos = almacen.listar(7L)
            assertEquals(listOf(3000L, 2000L, 1000L), videos.map { it.creadoMs })
            assertEquals(
                listOf(FormatoRender.HORIZONTAL_16_9, FormatoRender.VERTICAL_9_16, FormatoRender.VERTICAL_9_16),
                videos.map { it.formato },
            )
            assertEquals(listOf(50L, 40L, 30L), videos.map { it.tamanoBytes })
            assertTrue(videos.all { File(it.ruta).isFile })
        }

    @Test
    fun `los temporales y los archivos ajenos no salen en la lista y cada recorrido tiene la suya`() =
        runBlocking {
            archivo(7L, "repeticion_vertical_1000.mp4")
            archivo(7L, "repeticion_vertical_2000.tmp")
            archivo(7L, "notas.txt")
            archivo(8L, "repeticion_horizontal_4000.mp4")
            assertEquals(listOf("repeticion_vertical_1000.mp4"), almacen.listar(7L).map { it.nombreArchivo })
            assertEquals(listOf("repeticion_horizontal_4000.mp4"), almacen.listar(8L).map { it.nombreArchivo })
        }

    @Test
    fun `borrar quita el archivo del video`() =
        runBlocking {
            val f = archivo(7L, "repeticion_vertical_1000.mp4")
            val video = almacen.listar(7L).single()
            assertTrue(almacen.borrar(video))
            assertFalse(f.exists())
            assertTrue(almacen.listar(7L).isEmpty())
        }

    @Test
    fun `borrar un video que ya no existe dice que no`() =
        runBlocking {
            val ruta = File(almacen.directorioDe(7L), "repeticion_vertical_1.mp4").path
            assertFalse(almacen.borrar(VideoRepeticion(ruta, FormatoRender.VERTICAL_9_16, 1L, 0L)))
        }

    @Test
    fun `nunca borra fuera de la carpeta de repeticiones`() =
        runBlocking {
            val ajeno = File(contexto.cacheDir, "ajeno.mp4").also { it.writeBytes(ByteArray(3)) }
            val escapado = File(almacen.directorioDe(7L), "../../../cache/ajeno.mp4")
            val vecino = File(contexto.filesDir, "repeticion_vertical_1.mp4").also { it.writeBytes(ByteArray(3)) }
            listOf(ajeno.path, escapado.path, vecino.path).forEach { ruta ->
                assertFalse(almacen.borrar(VideoRepeticion(ruta, FormatoRender.VERTICAL_9_16, 1L, 3L)))
            }
            assertTrue(ajeno.exists())
            assertTrue(vecino.exists())
            ajeno.delete()
            vecino.delete()
            Unit
        }

    @Test
    fun `limpiar temporales quita lo que no es un video y deja los videos`() =
        runBlocking {
            val video = archivo(7L, "repeticion_vertical_1000.mp4")
            val tmp = archivo(7L, "repeticion_vertical_2000.tmp")
            val medio = archivo(7L, "render.part")
            val otro = archivo(8L, "repeticion_vertical_5.tmp")
            assertEquals(2, almacen.limpiarTemporales(7L))
            assertTrue(video.exists())
            assertFalse(tmp.exists())
            assertFalse(medio.exists())
            assertTrue("no toca otros recorridos", otro.exists())
            assertEquals(0, almacen.limpiarTemporales(7L))
            assertEquals(0, almacen.limpiarTemporales(404L))
        }
}
