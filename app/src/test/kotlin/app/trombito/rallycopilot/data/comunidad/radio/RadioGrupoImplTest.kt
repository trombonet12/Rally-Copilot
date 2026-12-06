package app.trombito.rallycopilot.data.comunidad.radio

import app.trombito.rallycopilot.domain.comunidad.EstadoRadio
import app.trombito.rallycopilot.domain.comunidad.EstadoSesion
import app.trombito.rallycopilot.domain.comunidad.FalloRadio
import app.trombito.rallycopilot.domain.comunidad.Grupo
import app.trombito.rallycopilot.domain.comunidad.Miembro
import app.trombito.rallycopilot.motor.comunidad.FirmanteSoftware
import app.trombito.rallycopilot.motor.comunidad.Identidad
import app.trombito.rallycopilot.motor.comunidad.Invitacion
import app.trombito.rallycopilot.motor.comunidad.MiembroFirmado
import app.trombito.rallycopilot.motor.comunidad.PaletaMiembros
import app.trombito.rallycopilot.motor.comunidad.radio.NostrRadio
import app.trombito.rallycopilot.ui.comunidad.FalsoSesionVivo
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val ID_GRUPO = "00112233445566aa"
private const val SESION_ID = "0123456789abcdef"
private const val RELOJ_BASE_MS = 1_700_000_000_000L
private const val ASENTAR_MS = 20_000L
private val URLS = listOf("wss://a.test", "wss://b.test", "wss://c.test")

/** El móvil de un piloto de pruebas: su identidad, su sesión, su micrófono, su altavoz y su [RadioGrupoImpl]. */
@OptIn(ExperimentalCoroutinesApi::class)
private class Movil(
    escena: TestScope,
    nombre: String,
    color: Int,
    red: RedEnVivoFalsa,
    private val clave: ByteArray = ByteArray(32) { it.toByte() },
    private val sesionId: String = SESION_ID,
) {
    private val firmante = FirmanteSoftware.generar()
    private val identidad = Identidad.crear(firmante.clavePublicaSpki(), nombre, color)
    val miembro = Miembro(identidad.autor, identidad.seudonimo, identidad.color)
    val sesion = FalsoSesionVivo()
    val salida = SalidaFalsa()
    val copiloto = MutableStateFlow(false)
    val bloqueados = MutableStateFlow<Set<String>>(emptySet())
    val microfono = MicrofonoFalso()
    val grabador = GrabadorFalso { RELOJ_BASE_MS + escena.currentTime }
    var senales = 0

    /** Cada fallo que ha visto la interfaz, en orden (el estado los borra solo a los 4 s). */
    val fallos = mutableListOf<FalloRadio>()
    val radio: RadioGrupoImpl
    val estado: EstadoRadio get() = radio.estado.value

    init {
        val dispatcher: CoroutineDispatcher = StandardTestDispatcher(escena.testScheduler)
        radio =
            RadioGrupoImpl(
                sesion = sesion,
                relays = { URLS },
                abridor = red,
                miembro = { MiembroFirmado.firmar(identidad, firmante) },
                grabador = grabador,
                microfono = microfono,
                salida = salida,
                copilotoHablando = copiloto,
                ambito = escena.backgroundScope,
                dispatcherIo = dispatcher,
                senalInicio = { senales++ },
                ahoraMs = { RELOJ_BASE_MS + escena.currentTime },
                bloqueados = bloqueados,
            )
        escena.backgroundScope.launch {
            radio.estado
                .map { it.fallo }
                .distinctUntilChanged()
                .collect { f -> if (f != null) fallos += f }
        }
    }

    fun entrarEnSalida() {
        val grupo = Grupo(ID_GRUPO, "Amigos", Invitacion(ID_GRUPO, "Amigos", clave), listOf(miembro), 0L)
        sesion.estadoMutable.value =
            EstadoSesion.Activa(sesionId, grupo, miembro, miembro, emptyList(), null, null, sinConexion = false)
    }

    fun salirDeLaSalida() {
        sesion.estadoMutable.value = EstadoSesion.Inactiva
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class RadioGrupoImplTest {
    private val a = RelayEnVivoFalso()
    private val b = RelayEnVivoFalso()
    private val c = RelayEnVivoFalso()
    private val red = RedEnVivoFalsa(mapOf(URLS[0] to a, URLS[1] to b, URLS[2] to c))

    private fun TestScope.movil(
        nombre: String,
        color: Int = PaletaMiembros.colores[0],
        clave: ByteArray = ByteArray(32) { it.toByte() },
        sesionId: String = SESION_ID,
    ) = Movil(this, nombre, color, red, clave, sesionId)

    /**
     * Deja que acabe todo lo pendiente de la radio. No vale `advanceUntilIdle()`: la radio vive en `backgroundScope` y
     * esa función solo espera al trabajo de primer plano (aquí, ninguno), así que no movería nada; se deja pasar un
     * rato de reloj virtual (más que cualquier plazo de la radio salvo las reconexiones, que no acaban nunca).
     */
    private fun TestScope.asentar() {
        advanceTimeBy(ASENTAR_MS)
        runCurrent()
    }

    /** Joan y Ana en la misma salida, con la radio arrancada y conectada. */
    private suspend fun TestScope.pareja(): Pair<Movil, Movil> {
        val joan = movil("Joan", PaletaMiembros.colores[5])
        val ana = movil("Ana", PaletaMiembros.colores[3])
        listOf(joan, ana).forEach {
            it.radio.arrancar()
            it.entrarEnSalida()
        }
        runCurrent()
        return joan to ana
    }

    private suspend fun TestScope.hablar(
        movil: Movil,
        ms: Long,
    ) {
        movil.radio.empezarAGrabar()
        runCurrent()
        advanceTimeBy(ms)
        movil.radio.terminarDeGrabar()
        asentar()
    }

    @Test
    fun `con una salida activa se conecta solo a los dos primeros relays y a su radio`() =
        runTest {
            val joan = movil("Joan")
            joan.radio.arrancar()
            runCurrent()
            assertFalse("sin salida no hay radio", joan.estado.disponible)
            assertEquals(0, a.abiertas)
            joan.entrarEnSalida()
            runCurrent()
            assertTrue(joan.estado.disponible)
            assertEquals(1, a.abiertas)
            assertEquals(1, b.abiertas)
            assertEquals("el tercer relay no se usa", 0, c.abiertas)
            val filtro = a.filtrosRecibidos.single().single()
            assertEquals(listOf(NostrRadio.KIND), filtro.kinds)
            assertEquals(listOf(NostrRadio(ByteArray(32) { it.toByte() }).tema), filtro.etiquetas["t"])
        }

    @Test
    fun `al acabar la salida se cierra todo y la radio deja de estar disponible`() =
        runTest {
            val joan = movil("Joan")
            joan.radio.arrancar()
            joan.entrarEnSalida()
            runCurrent()
            joan.salirDeLaSalida()
            runCurrent()
            assertFalse(joan.estado.disponible)
            assertEquals(0, a.abiertas)
            assertEquals(0, b.abiertas)
            joan.radio.empezarAGrabar()
            runCurrent()
            assertEquals(FalloRadio.SIN_SESION, joan.estado.fallo)
            assertEquals("ni se toca el micrófono", 0, joan.microfono.reservas)
        }

    @Test
    fun `lo que graba uno suena en el movil del otro, con su nombre y su color, y no en el suyo`() =
        runTest {
            val (joan, ana) = pareja()
            hablar(joan, ms = 1_500)
            assertEquals("un evento por relay usado", 1, a.publicados.size)
            assertEquals(1, b.publicados.size)
            assertEquals(0, c.publicados.size)
            assertEquals(NostrRadio.KIND, a.publicados.single().kind)
            // Ana la oye una sola vez aunque le llegue por los dos relays.
            val nota = ana.salida.notas.single()
            assertEquals("Joan", nota.miembro.seudonimo)
            assertEquals(PaletaMiembros.colores[5], nota.miembro.color)
            assertEquals(joan.miembro.autor, nota.miembro.autor)
            assertTrue(nota.audio.contentEquals(joan.grabador.audio))
            assertTrue("la duración es la grabada", nota.duracionMs in 1_400..1_700)
            // Joan no se oye a sí mismo.
            assertTrue(joan.salida.notas.isEmpty())
            // Todo queda liberado: micrófono devuelto y sin fallos.
            assertEquals(0, joan.microfono.abiertas)
            assertTrue(
                joan.grabador.grabaciones
                    .single()
                    .cancelada,
            )
            assertTrue(joan.fallos.isEmpty())
            assertFalse(joan.estado.grabando)
            assertFalse(joan.estado.enviando)
        }

    @Test
    fun `la nota de un autor bloqueado no suena y al desbloquearlo vuelve a sonar`() =
        runTest {
            val (joan, ana) = pareja()
            ana.bloqueados.value = setOf(joan.miembro.autor)
            runCurrent()

            hablar(joan, ms = 1_000)
            assertTrue("Ana tiene bloqueado a Joan: no suena", ana.salida.iniciadas.isEmpty())
            assertEquals(0, ana.estado.pendientes)

            ana.bloqueados.value = emptySet()
            runCurrent()
            hablar(joan, ms = 1_000)
            assertEquals(1, ana.salida.completas.size)
        }

    @Test
    fun `mientras graba, el estado lo dice y el micrófono esta reservado`() =
        runTest {
            val (joan, _) = pareja()
            joan.radio.empezarAGrabar()
            runCurrent()
            assertTrue(joan.estado.grabando)
            assertEquals(1, joan.microfono.abiertas)
            joan.radio.terminarDeGrabar()
            advanceTimeBy(1)
            runCurrent()
            assertFalse(joan.estado.grabando)
            assertEquals(0, joan.microfono.abiertas)
        }

    @Test
    fun `una nota que llega mientras habla el copiloto espera y no lo pisa`() =
        runTest {
            val (joan, ana) = pareja()
            ana.copiloto.value = true
            hablar(joan, ms = 1_000)
            assertTrue("el copiloto habla: la radio calla", ana.salida.iniciadas.isEmpty())
            assertEquals(1, ana.estado.pendientes)
            ana.copiloto.value = false
            asentar()
            assertEquals(1, ana.salida.completas.size)
            assertEquals(0, ana.estado.pendientes)
        }

    @Test
    fun `el copiloto corta la nota que suena y esta se repite entera cuando calla`() =
        runTest {
            val (joan, ana) = pareja()
            joan.radio.empezarAGrabar()
            runCurrent()
            advanceTimeBy(3_000)
            joan.radio.terminarDeGrabar()
            advanceTimeBy(1_500)
            runCurrent()
            assertEquals("la nota de Joan está sonando en el móvil de Ana", 1, ana.salida.iniciadas.size)
            ana.copiloto.value = true
            runCurrent()
            assertEquals("entra el copiloto: la nota se corta", 1, ana.salida.cortadas.size)
            advanceTimeBy(5_000)
            runCurrent()
            assertEquals("el copiloto habla: no se reintenta", 1, ana.salida.iniciadas.size)
            ana.copiloto.value = false
            asentar()
            assertEquals(2, ana.salida.iniciadas.size)
            assertEquals("suena entera cuando calla", 1, ana.salida.completas.size)
        }

    @Test
    fun `por voz graba hasta el silencio y la envia`() =
        runTest {
            val (joan, ana) = pareja()
            // 0,8 s de voz y silencio después.
            val inicio = currentTime
            joan.grabador.amplitud = { if (currentTime - inicio < 800) GrabadorFalso.VOZ else 0 }
            val resultado = async { joan.radio.grabarPorVoz() }
            asentar()
            assertTrue(resultado.await())
            assertEquals("el tic de inicio suena una vez", 1, joan.senales)
            assertEquals(1, a.publicados.size)
            assertEquals(
                "Joan",
                ana.salida.notas
                    .single()
                    .miembro.seudonimo,
            )
            val duracion =
                ana.salida.notas
                    .single()
                    .duracionMs
            assertTrue("hasta 1,5 s de silencio: $duracion", duracion in 2_000..2_700)
        }

    @Test
    fun `por voz sin decir nada no se envia nada`() =
        runTest {
            val (joan, ana) = pareja()
            joan.grabador.amplitud = { 0 }
            val resultado = async { joan.radio.grabarPorVoz() }
            asentar()
            assertFalse(resultado.await())
            assertEquals(listOf(FalloRadio.SIN_AUDIO), joan.fallos)
            assertTrue(a.publicados.isEmpty())
            assertTrue(ana.salida.notas.isEmpty())
            assertEquals(0, joan.microfono.abiertas)
        }

    @Test
    fun `por voz graba como mucho 10 segundos`() =
        runTest {
            val (joan, ana) = pareja()
            val resultado = async { joan.radio.grabarPorVoz() }
            asentar()
            assertTrue(resultado.await())
            assertTrue(
                ana.salida.notas
                    .single()
                    .duracionMs in 9_900..10_200,
            )
        }

    @Test
    fun `el boton mantenido mas de 10 segundos tambien se corta y se envia`() =
        runTest {
            val (joan, ana) = pareja()
            joan.radio.empezarAGrabar()
            advanceTimeBy(15_000)
            runCurrent()
            asentar()
            assertTrue(
                ana.salida.notas
                    .single()
                    .duracionMs in 9_900..10_200,
            )
        }

    @Test
    fun `un toque sin querer no se envia`() =
        runTest {
            val (joan, ana) = pareja()
            hablar(joan, ms = 150)
            assertEquals(listOf(FalloRadio.SIN_AUDIO), joan.fallos)
            assertTrue(a.publicados.isEmpty())
            assertTrue(ana.salida.notas.isEmpty())
        }

    @Test
    fun `con el microfono ocupado avisa y devuelve la reserva`() =
        runTest {
            val (joan, _) = pareja()
            joan.grabador.disponible = false
            joan.radio.empezarAGrabar()
            runCurrent()
            assertEquals(FalloRadio.SIN_MICROFONO, joan.estado.fallo)
            assertFalse(joan.estado.grabando)
            assertEquals(0, joan.microfono.abiertas)
        }

    @Test
    fun `si ningun relay acepta la nota lo dice`() =
        runTest {
            val (joan, ana) = pareja()
            a.rechazaTodo = true
            b.rechazaTodo = true
            hablar(joan, ms = 1_000)
            assertEquals(listOf(FalloRadio.SIN_CONEXION), joan.fallos)
            assertTrue(ana.salida.notas.isEmpty())
        }

    @Test
    fun `basta con que un relay acepte la nota`() =
        runTest {
            val (joan, ana) = pareja()
            a.rechazaTodo = true
            hablar(joan, ms = 1_000)
            assertTrue(joan.fallos.isEmpty())
            assertEquals(1, ana.salida.notas.size)
        }

    @Test
    fun `el fallo se borra solo a los pocos segundos`() =
        runTest {
            val (joan, _) = pareja()
            joan.grabador.disponible = false
            joan.radio.empezarAGrabar()
            runCurrent()
            assertEquals(FalloRadio.SIN_MICROFONO, joan.estado.fallo)
            advanceTimeBy(5_000)
            runCurrent()
            assertNull(joan.estado.fallo)
        }

    @Test
    fun `al acabar la salida mientras se graba, la nota se descarta`() =
        runTest {
            val (joan, ana) = pareja()
            joan.radio.empezarAGrabar()
            runCurrent()
            advanceTimeBy(1_000)
            joan.salirDeLaSalida()
            asentar()
            assertTrue(a.publicados.isEmpty())
            assertTrue(ana.salida.notas.isEmpty())
            assertEquals(0, joan.microfono.abiertas)
            assertFalse(joan.estado.grabando)
        }

    @Test
    fun `cancelar la grabacion no envia nada`() =
        runTest {
            val (joan, ana) = pareja()
            joan.radio.empezarAGrabar()
            runCurrent()
            advanceTimeBy(1_000)
            joan.radio.cancelarGrabacion()
            asentar()
            assertTrue(a.publicados.isEmpty())
            assertTrue(ana.salida.notas.isEmpty())
            assertTrue(joan.fallos.isEmpty())
        }

    @Test
    fun `solo se graba una nota a la vez`() =
        runTest {
            val (joan, _) = pareja()
            joan.radio.empezarAGrabar()
            joan.radio.empezarAGrabar()
            runCurrent()
            assertEquals(1, joan.microfono.reservas)
            assertFalse("por voz tampoco mientras ya graba", async { joan.radio.grabarPorVoz() }.await())
            joan.radio.terminarDeGrabar()
            asentar()
        }

    @Test
    fun `una nota de otro grupo, de otra salida o basura no suena`() =
        runTest {
            val (joan, ana) = pareja()
            val otroGrupo = movil("Eva", clave = ByteArray(32) { (it + 9).toByte() })
            otroGrupo.radio.arrancar()
            otroGrupo.entrarEnSalida()
            val otraSalida = movil("Leo", sesionId = "fedcba9876543210")
            otraSalida.radio.arrancar()
            otraSalida.entrarEnSalida()
            runCurrent()
            hablar(otroGrupo, ms = 1_000)
            hablar(otraSalida, ms = 1_000)
            assertTrue("otra clave: ni les llega", ana.salida.notas.isEmpty() && joan.salida.notas.isEmpty())
            // Basura con la etiqueta y el kind buenos pero que no descifra.
            val ahoraS = (RELOJ_BASE_MS + currentTime) / 1_000
            val basura = NostrRadio(ByteArray(32) { it.toByte() }).evento("QUJDREVGR0g", ahoraS)
            a.inyectar(basura)
            asentar()
            assertTrue(ana.salida.notas.isEmpty())
        }

    @Test
    fun `sin ningun relay la nota no se puede enviar y se avisa`() =
        runTest {
            val (joan, _) = pareja()
            a.caido = true
            b.caido = true
            // Los dos relays se caen: se cierran las conexiones abiertas.
            joan.salirDeLaSalida()
            runCurrent()
            joan.entrarEnSalida()
            runCurrent()
            joan.radio.empezarAGrabar()
            runCurrent()
            advanceTimeBy(1_000)
            joan.radio.terminarDeGrabar()
            advanceTimeBy(10_000)
            runCurrent()
            assertEquals(listOf(FalloRadio.SIN_CONEXION), joan.fallos)
        }
}
