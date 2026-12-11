package app.trombito.rallycopilot.data.ajustes

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.trombito.rallycopilot.domain.repeticion.ZonaPrivadaGuardada
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RepositorioZonasPrivadasPreferenciasTest {
    private val contexto = ApplicationProvider.getApplicationContext<Context>()
    private val casa = ZonaPrivadaGuardada("casa", "Casa", 39.5712, 2.6502, 300, semilla = 11L)
    private val trabajo = ZonaPrivadaGuardada("trabajo", "Trabajo", 39.6, 2.7, 500, semilla = 22L)

    @Before
    fun vaciar() {
        contexto
            .getSharedPreferences("zonas_privadas", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    private fun repositorio() = RepositorioZonasPrivadasPreferencias(contexto)

    private fun escribirCrudo(texto: String) {
        contexto
            .getSharedPreferences("zonas_privadas", Context.MODE_PRIVATE)
            .edit()
            .putString("zonas", texto)
            .commit()
    }

    @Test
    fun `sin nada guardado no hay zonas`() =
        runBlocking {
            assertTrue(repositorio().zonas.first().isEmpty())
        }

    @Test
    fun `guardar persiste y otra instancia lo lee con la semilla`() =
        runBlocking {
            val uno = repositorio()
            uno.guardar(casa)
            uno.guardar(trabajo)
            assertEquals(listOf(casa, trabajo), uno.zonas.first())
            assertEquals(listOf(casa, trabajo), repositorio().zonas.first())
        }

    @Test
    fun `guardar con el mismo id sustituye la zona sin duplicarla`() =
        runBlocking {
            val repo = repositorio()
            repo.guardar(casa)
            val cambiada = casa.copy(nombre = "Casa de mi madre", radioM = 800)
            repo.guardar(cambiada)
            assertEquals(listOf(cambiada), repo.zonas.first())
            assertEquals(listOf(cambiada), repositorio().zonas.first())
        }

    @Test
    fun `borrar quita la zona y lo recuerda`() =
        runBlocking {
            val repo = repositorio()
            repo.guardar(casa)
            repo.guardar(trabajo)
            repo.borrar("casa")
            repo.borrar("no-existe")
            assertEquals(listOf(trabajo), repositorio().zonas.first())
        }

    @Test
    fun `un json corrupto se lee como sin zonas y no tumba la app`() =
        runBlocking {
            listOf("esto no es json", "{\"zonas\": 3}", "[{\"id\": \"x\"}]", "[1, 2]", "").forEach { crudo ->
                escribirCrudo(crudo)
                assertTrue("«$crudo»", repositorio().zonas.first().isEmpty())
            }
        }

    @Test
    fun `una zona manipulada que no pasa la validacion se descarta y las buenas se quedan`() =
        runBlocking {
            escribirCrudo(
                """[
                {"id":"buena","nombre":"Buena","lat":39.5,"lon":2.6,"radioM":300,"semilla":1},
                {"id":"radio","nombre":"Enorme","lat":39.5,"lon":2.6,"radioM":50000,"semilla":2},
                {"id":"lat","nombre":"Fuera","lat":123.0,"lon":2.6,"radioM":300,"semilla":3},
                {"id":" ","nombre":"Sin id","lat":39.5,"lon":2.6,"radioM":300,"semilla":4}
                ]""",
            )
            assertEquals(listOf("buena"), repositorio().zonas.first().map { it.id })
        }

    @Test
    fun `las claves desconocidas de una version futura se ignoran`() =
        runBlocking {
            escribirCrudo("""[{"id":"a","nombre":"A","lat":39.5,"lon":2.6,"radioM":300,"semilla":1,"color":"rojo"}]""")
            assertEquals(listOf("a"), repositorio().zonas.first().map { it.id })
        }
}
