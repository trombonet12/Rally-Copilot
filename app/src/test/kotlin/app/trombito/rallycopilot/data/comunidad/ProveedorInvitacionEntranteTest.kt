package app.trombito.rallycopilot.data.comunidad

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import app.trombito.rallycopilot.domain.comunidad.ClasificacionCelda
import app.trombito.rallycopilot.domain.comunidad.EstadoComunidad
import app.trombito.rallycopilot.domain.comunidad.Grupo
import app.trombito.rallycopilot.domain.comunidad.Miembro
import app.trombito.rallycopilot.domain.comunidad.RepositorioComunidad
import app.trombito.rallycopilot.domain.comunidad.ResultadoSync
import app.trombito.rallycopilot.domain.comunidad.ResumenGrupo
import app.trombito.rallycopilot.motor.comunidad.Invitacion
import app.trombito.rallycopilot.motor.comunidad.PaqueteInvalido
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Lo que llega a la app desde fuera: invitaciones `rallycopilot://unirse#…` y archivos `.rcgrupo`. */
@RunWith(RobolectricTestRunner::class)
class ProveedorInvitacionEntranteTest {
    private class RepositorioFalso : RepositorioComunidad {
        val importados = mutableListOf<String>()
        var respuesta: () -> ResultadoSync = { ResultadoSync(0, 0) }

        override val estado: Flow<EstadoComunidad> = emptyFlow()
        override val grupos: Flow<List<Grupo>> = emptyFlow()

        override suspend fun aceptarNormas(
            seudonimo: String,
            color: Int,
        ): Miembro = error("no se usa")

        override suspend fun cambiarIdentidad(
            seudonimo: String,
            color: Int,
        ): Miembro = error("no se usa")

        override suspend fun crearGrupo(nombre: String): Grupo = error("no se usa")

        override suspend fun unirse(invitacion: Invitacion): Grupo = error("no se usa")

        override suspend fun salir(grupoId: String) {
            error("no se usa")
        }

        override val bloqueados: Flow<Set<String>> = emptyFlow()

        override suspend fun bloquear(autor: String) = error("no se usa")

        override suspend fun desbloquear(autor: String) = error("no se usa")

        override suspend fun regenerarInvitacion(grupoId: String): Grupo = error("no se usa")

        override fun resumen(grupoId: String): Flow<ResumenGrupo?> = emptyFlow()

        override fun clasificacion(celdaId: String): Flow<Map<Grupo, ClasificacionCelda>> = emptyFlow()

        override suspend fun publicarRecords(): Int = 0

        override suspend fun exportar(grupoId: String): String = error("no se usa")

        override suspend fun importar(paquete: String): ResultadoSync {
            importados += paquete
            return respuesta()
        }
    }

    private val repo = RepositorioFalso()
    private var bytes: ByteArray? = "{\"v\":1}".toByteArray()

    /** El nombre visible que da el proveedor del archivo (null = no lo da, como pasa con casi todos). */
    private var nombreVisible: String? = null

    private fun proveedor() =
        ProveedorInvitacionEntrante(
            repositorio = { repo },
            alcance = CoroutineScope(Dispatchers.Unconfined),
            dispatcher = Dispatchers.Unconfined,
            lector =
                object : LectorUriEntrante {
                    override fun leer(uri: Uri): ByteArray? = bytes

                    override fun nombre(uri: Uri): String? = nombreVisible
                },
        )

    private fun intentVer(
        uri: String,
        tipo: String? = null,
    ) = Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(uri), tipo)

    @Test
    fun `la invitacion del esquema propio llega a la interfaz`() {
        val invitacion = Invitacion.nueva("Amigos")
        val proveedor = proveedor()

        val atendido = proveedor.recibir(intentVer(invitacion.esquema()))

        assertTrue(atendido)
        assertEquals(invitacion, proveedor.invitacion.value)
        assertNull(proveedor.avisos.value)
        proveedor.consumirInvitacion()
        assertNull(proveedor.invitacion.value)
    }

    @Test
    fun `una invitacion rota da un aviso y ninguna invitacion`() {
        val proveedor = proveedor()

        assertTrue(proveedor.recibir(intentVer("rallycopilot://unirse#rc1.basura")))

        assertNull(proveedor.invitacion.value)
        assertTrue(
            proveedor.avisos.value
                .orEmpty()
                .startsWith("La invitación está dañada"),
        )
        proveedor.consumirAviso()
        assertNull(proveedor.avisos.value)
    }

    @Test
    fun `un rcgrupo recibido se importa y deja el resultado como aviso`() {
        repo.respuesta = { ResultadoSync(nuevos = 3, rechazados = 1) }
        val proveedor = proveedor()

        val atendido =
            proveedor.recibir(intentVer("content://fake.proveedor/descargas/amigos.rcgrupo", "application/json"))

        assertTrue(atendido)
        assertEquals(listOf("{\"v\":1}"), repo.importados)
        assertEquals("Grupo actualizado: 3 nuevos, 1 rechazados.", proveedor.avisos.value)
    }

    @Test
    fun `el rcgrupo con tipo generico se reconoce por la extension`() {
        val proveedor = proveedor()

        val generico = intentVer("content://fake.proveedor/descargas/amigos.RCGRUPO", "application/octet-stream")

        assertTrue(proveedor.recibir(generico))
        assertEquals(1, repo.importados.size)
    }

    @Test
    fun `un paquete invalido o ajeno da el mensaje del error`() {
        repo.respuesta = { throw PaqueteInvalido("No perteneces a este grupo: únete primero con su invitación.") }
        val proveedor = proveedor()

        proveedor.recibir(intentVer("content://fake.proveedor/a/b.rcgrupo", "application/json"))

        assertEquals("No perteneces a este grupo: únete primero con su invitación.", proveedor.avisos.value)
    }

    @Test
    fun `un archivo ilegible o desmedido avisa sin importar`() {
        val proveedor = proveedor()
        bytes = null
        proveedor.recibir(intentVer("content://fake.proveedor/a/b.rcgrupo", "application/json"))
        assertEquals("No se pudo leer el archivo del grupo.", proveedor.avisos.value)

        bytes = ByteArray(ProveedorInvitacionEntrante.MAX_ARCHIVO + 1)
        proveedor.recibir(intentVer("content://fake.proveedor/a/b.rcgrupo", "application/json"))
        assertEquals("El archivo del grupo es demasiado grande.", proveedor.avisos.value)
        assertTrue(repo.importados.isEmpty())
    }

    private fun intentEnviar(
        uri: String,
        tipo: String,
    ) = Intent(Intent.ACTION_SEND).setType(tipo).putExtra(Intent.EXTRA_STREAM, Uri.parse(uri))

    @Test
    fun `un paquete de grupo compartido como tipo generico se reconoce por su contenido`() {
        val paquete = """{"v":1,"grupo":"0123456789abcdef","mensajes":[]}"""
        bytes = paquete.toByteArray()
        val proveedor = proveedor()

        val atendido = proveedor.recibir(intentEnviar("content://fake.proveedor/x/12345", "application/octet-stream"))

        assertTrue(atendido)
        assertEquals(listOf(paquete), repo.importados)
    }

    @Test
    fun `un archivo generico que no es un paquete de grupo sigue su camino hacia el gpx`() {
        bytes = "<gpx><trk></trk></gpx>".toByteArray()
        val proveedor = proveedor()

        assertFalse(proveedor.recibir(intentEnviar("content://fake.proveedor/x/12345", "application/octet-stream")))
        assertTrue(repo.importados.isEmpty())
    }

    @Test
    fun `un gpx o un intent ajeno no se atiende y sigue su camino`() {
        val proveedor = proveedor()

        assertFalse(proveedor.recibir(intentVer("content://fake.proveedor/rutas/ruta.gpx", "application/gpx+xml")))
        val generico = intentVer("content://fake.proveedor/rutas/ruta.gpx", "application/octet-stream")
        assertFalse(proveedor.recibir(generico))
        assertFalse(proveedor.recibir(Intent(Intent.ACTION_MAIN)))
        assertFalse(proveedor.recibir(intentVer("file:///sdcard/amigos.rcgrupo", "application/json")))
        assertTrue(repo.importados.isEmpty())
        assertNull(proveedor.invitacion.value)
        assertNull(proveedor.avisos.value)
    }

    @Test
    fun `un rcgrupo de un proveedor sin extension en la ruta se reconoce por el nombre visible`() {
        nombreVisible = "Amigos de Sóller.RCGRUPO"
        // Un documento de Descargas o de WhatsApp: ruta opaca y tipo genérico, pero con nombre que acaba en .rcgrupo.
        val proveedor = proveedor()
        val opaco = "content://com.android.providers.downloads.documents/document/msf%3A123"

        val atendido = proveedor.recibir(intentVer(opaco, "*/*"))

        assertTrue(atendido)
        assertEquals(1, repo.importados.size)
    }

    @Test
    fun `un rcgrupo recibido con un tipo desconocido pero con extension en la ruta se atiende`() {
        val proveedor = proveedor()

        val atendido = proveedor.recibir(intentVer("content://fake.proveedor/descargas/amigos.rcgrupo", "text/plain"))

        assertTrue(atendido)
        assertEquals(1, repo.importados.size)
    }

    @Test
    fun `un gpx o kml con tipo generico no se lee ni se atiende aunque su contenido pareciera un grupo`() {
        bytes = """{"v":1,"grupo":"0123456789abcdef","mensajes":[]}""".toByteArray()
        val proveedor = proveedor()

        nombreVisible = "ruta-sóller.gpx"
        assertFalse(proveedor.recibir(intentVer("content://fake.proveedor/x/987", "application/octet-stream")))
        nombreVisible = "ruta.KML"
        assertFalse(proveedor.recibir(intentVer("content://fake.proveedor/x/987", "application/octet-stream")))
        nombreVisible = null
        assertFalse(proveedor.recibir(intentVer("content://fake.proveedor/x/ruta.kmz", "application/octet-stream")))
        assertTrue(repo.importados.isEmpty())
    }

    @Test
    fun `un compartir con el archivo solo en el ClipData tambien se atiende`() {
        val paquete = """{"v":1,"grupo":"0123456789abcdef","mensajes":[]}"""
        bytes = paquete.toByteArray()
        val proveedor = proveedor()
        val uri = Uri.parse("content://fake.proveedor/x/55")
        val intent =
            Intent(Intent.ACTION_SEND)
                .setType("application/octet-stream")
                .apply { clipData = ClipData.newRawUri("grupo", uri) }

        assertTrue(proveedor.recibir(intent))
        assertEquals(listOf(paquete), repo.importados)
    }

    @Test
    fun `un archivo generico cuyo nombre visible no acaba en rcgrupo y no es un paquete sigue su camino`() {
        nombreVisible = "foto.jpg"
        bytes = "no es un paquete".toByteArray()
        val proveedor = proveedor()

        assertFalse(proveedor.recibir(intentVer("content://fake.proveedor/x/1", "application/octet-stream")))
        assertTrue(repo.importados.isEmpty())
    }
}
