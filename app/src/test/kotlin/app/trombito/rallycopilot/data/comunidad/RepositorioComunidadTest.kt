package app.trombito.rallycopilot.data.comunidad

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.trombito.rallycopilot.domain.comunidad.EstadoComunidad
import app.trombito.rallycopilot.domain.comunidad.Miembro
import app.trombito.rallycopilot.domain.comunidad.ResultadoSync
import app.trombito.rallycopilot.motor.comunidad.FirmanteSoftware
import app.trombito.rallycopilot.motor.comunidad.Identidad
import app.trombito.rallycopilot.motor.comunidad.Invitacion
import app.trombito.rallycopilot.motor.comunidad.MarcaCompartida
import app.trombito.rallycopilot.motor.comunidad.MensajeGrupo
import app.trombito.rallycopilot.motor.comunidad.PaletaMiembros
import app.trombito.rallycopilot.motor.comunidad.PaqueteGrupo
import app.trombito.rallycopilot.motor.comunidad.PaqueteInvalido
import app.trombito.rallycopilot.motor.comunidad.PasadaCompartida
import app.trombito.rallycopilot.motor.comunidad.PasadaFirmada
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.ZoneId

/** Grupos de amigos con dos «móviles» (cada uno con su base e identidad) que se pasan paquetes `.rcgrupo`. */
@RunWith(RobolectricTestRunner::class)
class RepositorioComunidadTest {
    private val contexto = ApplicationProvider.getApplicationContext<Context>()
    private val moviles = mutableListOf<MovilFalso>()
    private val rojo = PaletaMiembros.colores[0]
    private val azul = PaletaMiembros.colores[5]
    private val celda = RejillaFalsa.CELDA

    @After
    fun cerrar() = moviles.forEach { it.cerrar() }

    private fun movil(
        rejilla: RejillaFalsa = RejillaFalsa(),
        zona: ZoneId = ZoneId.of("UTC"),
    ) = MovilFalso(contexto, rejilla, zona).also { moviles += it }

    private fun mensajesDe(
        movil: MovilFalso,
        grupoId: String,
    ): List<String> = PaqueteGrupo.leer(runBlocking { movil.repo.exportar(grupoId) }).mensajes

    @Test
    fun `sin normas el estado esta vacio y tras aceptarlas hay identidad`() =
        runBlocking {
            val a = movil()
            assertEquals(EstadoComunidad(false, null), a.repo.estado.first())

            val yo = a.repo.aceptarNormas("  Joan   López ", rojo)

            assertEquals("Joan López", yo.seudonimo)
            assertEquals(rojo, yo.color)
            assertEquals(EstadoComunidad(true, yo), a.repo.estado.first())
        }

    @Test
    fun `crear un grupo sin aceptar las normas falla con un mensaje`() =
        runBlocking {
            val a = movil()
            try {
                a.repo.crearGrupo("Amigos")
                fail("debía exigir las normas")
            } catch (e: IllegalStateException) {
                assertTrue(e.message.orEmpty().contains("normas"))
            }
        }

    @Test
    fun `crear un grupo guarda mi presentacion y publica mis records`() =
        runBlocking {
            val a = movil()
            val yo = a.repo.aceptarNormas("Joan", rojo)
            a.pasada(totalMs = 90_000)

            val grupo = a.repo.crearGrupo("Amigos")

            assertEquals("Amigos", grupo.nombre)
            assertEquals(listOf(yo), grupo.miembros)
            assertEquals(listOf(grupo), a.repo.grupos.first())
            val clasificacion =
                a.repo
                    .clasificacion(celda)
                    .first()
                    .getValue(grupo)
            assertEquals("Ma-10 Valldemossa", clasificacion.nombre)
            assertEquals(listOf(90_000L), clasificacion.puestos.map { it.totalMs })
            assertEquals(yo, clasificacion.puestos.single().miembro)
            assertEquals("2026-12-01", clasificacion.puestos.single().dia)
        }

    @Test
    fun `la clasificacion para colocar coches lleva la curva real y la de la lista solo un par ficticio`() =
        runBlocking {
            val a = movil()
            a.repo.aceptarNormas("Joan", rojo)
            a.pasada(totalMs = 90_000)
            val grupo = a.repo.crearGrupo("Amigos")

            val enLista =
                a.repo
                    .clasificacion(celda)
                    .first()
                    .getValue(grupo)
                    .puestos
                    .single()
                    .curva
            val real =
                a.repo
                    .clasificacionConCurvas(celda)
                    .first()
                    .getValue(grupo)
                    .puestos
                    .single()
                    .curva

            // La de la lista no carga curvas: un par (0 m, 0 ms), que dejaría parado a cualquier fantasma.
            assertEquals(listOf(0.0), enLista!!.tiempos.map { it.distanciaM }.distinct())
            assertNotNull(real)
            // La real es la curva completa (una marca cada pocos metros), no el par ficticio de la lista.
            assertTrue(real!!.tiempos.size > 2)
            assertEquals(1_000.0, real.tiempos.last().distanciaM, 0.001)
            assertEquals(90_000L, real.tiempos.last().tMs)
            assertEquals(90_000L, real.totalMs)
        }

    @Test
    fun `publicar records es idempotente y solo envia lo nuevo`() =
        runBlocking {
            val a = movil()
            a.repo.aceptarNormas("Joan", rojo)
            a.pasada(totalMs = 90_000)
            val grupo = a.repo.crearGrupo("Amigos")

            assertEquals(0, a.repo.publicarRecords())

            a.pasada(totalMs = 80_000, inicio = MovilFalso.INSTANTE + 1_000)
            assertEquals(1, a.repo.publicarRecords())
            assertEquals(0, a.repo.publicarRecords())
            // Una pasada peor que la mejor no se publica.
            a.pasada(totalMs = 95_000, inicio = MovilFalso.INSTANTE + 2_000)
            assertEquals(0, a.repo.publicarRecords())
            assertEquals(2, a.base.comunidadDao().contarPasadas(grupo.id))
        }

    @Test
    fun `sin normas o sin grupos no se publica nada`() =
        runBlocking {
            val a = movil()
            a.pasada(totalMs = 90_000)
            assertEquals(0, a.repo.publicarRecords())

            a.repo.aceptarNormas("Joan", rojo)
            assertEquals(0, a.repo.publicarRecords())
            val grupo = a.repo.crearGrupo("Amigos")
            a.repo.salir(grupo.id)
            assertEquals(0, a.repo.publicarRecords())
            assertEquals(emptyList<Any>(), a.repo.grupos.first())
        }

    @Test
    fun `el dia es la fecha local del inicio`() =
        runBlocking {
            val a = movil(zona = ZoneId.of("Europe/Madrid"))
            a.repo.aceptarNormas("Joan", rojo)
            // 2026-12-01 23:30 UTC = 2026-12-02 00:30 en Madrid.
            a.pasada(totalMs = 90_000, inicio = 1_796_167_800_000L)
            val grupo = a.repo.crearGrupo("Amigos")

            val ultimas =
                a.repo
                    .resumen(grupo.id)
                    .first()!!
                    .ultimos

            assertEquals(listOf("2026-12-02"), ultimas.map { it.dia })
            val marcas = ultimas.single().marcas
            assertEquals(MarcaCompartida(0, 0), marcas.first())
            assertEquals(MarcaCompartida(500, 30_000), marcas.first { it.distanciaM == 500 })
            assertEquals(MarcaCompartida(1000, 90_000), marcas.last())
        }

    @Test
    fun `crear exportar importar en otro movil y clasificar con los dos`() =
        runBlocking {
            val a = movil()
            val b = movil()
            val joan = a.repo.aceptarNormas("Joan", rojo)
            val pere = b.repo.aceptarNormas("Pere", azul)
            a.pasada(totalMs = 90_000)
            b.pasada(totalMs = 85_000)
            val grupoA = a.repo.crearGrupo("Amigos")
            val grupoB = b.repo.unirse(grupoA.invitacion)
            assertEquals(grupoA.id, grupoB.id)

            val enA = a.repo.importar(b.repo.exportar(grupoB.id))
            val enB = b.repo.importar(a.repo.exportar(grupoA.id))

            assertEquals(ResultadoSync(nuevos = 2, rechazados = 0), enA)
            assertEquals(ResultadoSync(nuevos = 2, rechazados = 0), enB)
            for (movil in listOf(a, b)) {
                val clasificacion =
                    movil.repo
                        .clasificacion(celda)
                        .first()
                        .values
                        .single()
                assertEquals(listOf(pere, joan), clasificacion.puestos.map { it.miembro })
                assertEquals(listOf(1, 2), clasificacion.puestos.map { it.puesto })
                assertEquals(listOf(0L, 5_000L), clasificacion.puestos.map { it.distanciaAlLiderMs })
                assertEquals(
                    setOf(joan, pere),
                    movil.repo.grupos
                        .first()
                        .single()
                        .miembros
                        .toSet(),
                )
            }
            // Los dos móviles acaban con los mismos mensajes (4: dos presentaciones y dos pasadas).
            assertEquals(4, mensajesDe(a, grupoA.id).size)
            assertEquals(4, mensajesDe(b, grupoA.id).size)
        }

    @Test
    fun `importar dos veces no duplica`() =
        runBlocking {
            val a = movil()
            val b = movil()
            a.repo.aceptarNormas("Joan", rojo)
            b.repo.aceptarNormas("Pere", azul)
            a.pasada(totalMs = 90_000)
            val grupo = a.repo.crearGrupo("Amigos")
            b.repo.unirse(grupo.invitacion)
            val paquete = a.repo.exportar(grupo.id)

            val primera = b.repo.importar(paquete)
            val segunda = b.repo.importar(paquete)

            assertEquals(2, primera.nuevos)
            assertEquals(ResultadoSync(nuevos = 0, rechazados = 0), segunda)
            assertEquals(1, b.base.comunidadDao().contarPasadas(grupo.id))
            assertEquals(
                1,
                b.repo
                    .clasificacion(celda)
                    .first()
                    .values
                    .single()
                    .puestos.size,
            )
            assertEquals(3, mensajesDe(b, grupo.id).size) // presentación de B y las dos de A
        }

    @Test
    fun `un mensaje manipulado se rechaza y el resto se acepta`() =
        runBlocking {
            val a = movil()
            val b = movil()
            a.repo.aceptarNormas("Joan", rojo)
            b.repo.aceptarNormas("Pere", azul)
            a.pasada(totalMs = 90_000)
            val grupo = a.repo.crearGrupo("Amigos")
            b.repo.unirse(grupo.invitacion)
            val original = mensajesDe(a, grupo.id)
            val primero = original.first()
            val manipulado = primero.replaceRange(20, 21, if (primero[20] == 'A') "B" else "A")

            val paquete = PaqueteGrupo(grupo.id, listOf(manipulado) + original.drop(1))
            val resultado = b.repo.importar(paquete.json())

            assertEquals(ResultadoSync(nuevos = 1, rechazados = 1), resultado)
        }

    @Test
    fun `un mensaje cifrado con otra clave de grupo se rechaza`() =
        runBlocking {
            val a = movil()
            a.repo.aceptarNormas("Joan", rojo)
            val grupo = a.repo.crearGrupo("Amigos")
            val intruso = FirmanteSoftware.generar()
            val identidad = Identidad.crear(intruso.clavePublicaSpki(), "Intruso")
            val pasada =
                PasadaCompartida(
                    celda = celda,
                    huella = "h1",
                    dia = "2026-12-01",
                    totalMs = 70_000,
                    marcas = listOf(MarcaCompartida(0, 0), MarcaCompartida(1000, 70_000)),
                    autor = identidad.autor,
                    seudonimo = identidad.seudonimo,
                    color = identidad.color,
                )
            val otraClave = Invitacion.nueva("Otro").clave
            val ajeno = MensajeGrupo.DePasada(PasadaFirmada.firmar(pasada, intruso)).cifrar(otraClave)

            val resultado = a.repo.importar(PaqueteGrupo(grupo.id, listOf(ajeno)).json())

            assertEquals(ResultadoSync(nuevos = 0, rechazados = 1), resultado)
            assertTrue(
                a.repo
                    .clasificacion(celda)
                    .first()
                    .values
                    .single()
                    .puestos
                    .isEmpty(),
            )
        }

    @Test
    fun `importar un paquete de un grupo desconocido o un archivo ajeno lanza un error claro`() =
        runBlocking {
            val a = movil()
            a.repo.aceptarNormas("Joan", rojo)
            a.repo.crearGrupo("Amigos")
            try {
                a.repo.importar(PaqueteGrupo("0123456789abcdef", emptyList()).json())
                fail("debía rechazar el grupo ajeno")
            } catch (e: PaqueteInvalido) {
                assertTrue(e.message.orEmpty().contains("grupo"))
            }
            try {
                a.repo.importar("esto no es json")
                fail("debía rechazar el texto")
            } catch (e: PaqueteInvalido) {
                assertNotEquals("", e.message)
            }
        }

    @Test
    fun `una pasada de otra huella queda en espera y no cuenta`() =
        runBlocking {
            val a = movil()
            a.repo.aceptarNormas("Joan", rojo)
            a.pasada(totalMs = 90_000, huella = "h0")
            val grupo = a.repo.crearGrupo("Amigos")

            assertTrue(
                a.repo
                    .clasificacion(celda)
                    .first()
                    .getValue(grupo)
                    .puestos
                    .isEmpty(),
            )
            // Con la rejilla sin descargar se usa la huella más común de lo recibido.
            a.rejilla.datos = null
            val sinRejilla =
                a.repo
                    .clasificacion(celda)
                    .first()
                    .getValue(grupo)
            assertNull(sinRejilla.nombre)
            assertEquals(1, sinRejilla.puestos.size)
        }

    @Test
    fun `el resumen da los lideres por celda y los ultimos records`() =
        runBlocking {
            val a = movil()
            val b = movil()
            a.repo.aceptarNormas("Joan", rojo)
            b.repo.aceptarNormas("Pere", azul)
            a.pasada(totalMs = 90_000)
            b.pasada(totalMs = 85_000)
            val grupo = a.repo.crearGrupo("Amigos")
            b.repo.unirse(grupo.invitacion)
            a.repo.importar(b.repo.exportar(grupo.id))

            val resumen = a.repo.resumen(grupo.id).first()!!

            assertEquals(1, resumen.lideres.size)
            assertEquals(
                "Pere",
                resumen.lideres
                    .single()
                    .puestos
                    .first()
                    .miembro.seudonimo,
            )
            assertEquals(setOf(90_000L, 85_000L), resumen.ultimos.map { it.totalMs }.toSet())
            assertNull(a.repo.resumen("ffffffffffffffff").first())
        }

    @Test
    fun `cambiar de identidad actualiza mi fila y publica la nueva presentacion una vez`() =
        runBlocking {
            val a = movil()
            a.repo.aceptarNormas("Joan", rojo)
            val grupo = a.repo.crearGrupo("Amigos")
            val antes = mensajesDe(a, grupo.id).size

            val nueva = a.repo.cambiarIdentidad("Joan R", azul)

            assertEquals(
                Miembro(nueva.autor, "Joan R", azul),
                a.repo.grupos
                    .first()
                    .single()
                    .miembros
                    .single(),
            )
            assertEquals(antes + 1, mensajesDe(a, grupo.id).size)
            a.repo.cambiarIdentidad("Joan R", azul)
            assertEquals(antes + 1, mensajesDe(a, grupo.id).size)
        }

    @Test
    fun `unirse a un grupo en el que ya estoy no hace nada`() =
        runBlocking {
            val a = movil()
            a.repo.aceptarNormas("Joan", rojo)
            val grupo = a.repo.crearGrupo("Amigos")
            val mensajes = mensajesDe(a, grupo.id)

            val otra = a.repo.unirse(grupo.invitacion)

            assertEquals(grupo, otra)
            assertEquals(mensajes, mensajesDe(a, grupo.id))
        }

    @Test
    fun `bloquear a un miembro lo oculta en la clasificacion y en el resumen, y desbloquear lo devuelve`() =
        runBlocking {
            val a = movil()
            val b = movil()
            val joan = a.repo.aceptarNormas("Joan", rojo)
            val pere = b.repo.aceptarNormas("Pere", azul)
            a.pasada(totalMs = 90_000)
            b.pasada(totalMs = 85_000)
            val grupoA = a.repo.crearGrupo("Amigos")
            val grupoB = b.repo.unirse(grupoA.invitacion)
            a.repo.importar(b.repo.exportar(grupoB.id))

            a.repo.bloquear(pere.autor)

            assertEquals(setOf(pere.autor), a.repo.bloqueados.first())
            assertEquals(setOf(pere.autor), a.bloqueos.autores)
            val clasificacion =
                a.repo
                    .clasificacion(celda)
                    .first()
                    .values
                    .single()
            assertEquals(listOf(joan), clasificacion.puestos.map { it.miembro })
            val resumen = a.repo.resumen(grupoA.id).first()!!
            assertEquals(
                listOf(joan),
                resumen.lideres
                    .single()
                    .puestos
                    .map { it.miembro },
            )
            assertEquals(listOf(joan.autor), resumen.ultimos.map { it.autor })
            // El miembro sigue en el grupo (solo se oculta en este móvil).
            assertEquals(setOf(joan, pere), resumen.grupo.miembros.toSet())

            a.repo.desbloquear(pere.autor)

            assertEquals(emptySet<String>(), a.repo.bloqueados.first())
            val todos =
                a.repo
                    .clasificacion(celda)
                    .first()
                    .values
                    .single()
            assertEquals(listOf(pere, joan), todos.puestos.map { it.miembro })
        }

    @Test
    fun `uno no puede bloquearse a si mismo`() =
        runBlocking {
            val a = movil()
            val joan = a.repo.aceptarNormas("Joan", rojo)

            a.repo.bloquear(joan.autor)

            assertEquals(emptySet<String>(), a.repo.bloqueados.first())
        }

    @Test
    fun `el resumen trae la geometria de la rejilla para pintar el mapa`() =
        runBlocking {
            val a = movil()
            a.repo.aceptarNormas("Joan", rojo)
            val grupo = a.repo.crearGrupo("Amigos")

            val resumen = a.repo.resumen(grupo.id).first()!!

            assertEquals(listOf(celda), resumen.rejilla.map { it.celdaId })
            assertEquals(
                2,
                resumen.rejilla
                    .single()
                    .puntos.size,
            )
            a.rejilla.datos = null
            assertEquals(
                emptyList<Any>(),
                a.repo
                    .resumen(grupo.id)
                    .first()!!
                    .rejilla,
            )
        }

    @Test
    fun `regenerar la invitacion crea un grupo nuevo con el mismo nombre y deja el viejo`() =
        runBlocking {
            val a = movil()
            a.repo.aceptarNormas("Joan", rojo)
            a.pasada(totalMs = 90_000)
            val viejo = a.repo.crearGrupo("Amigos")

            val nuevo = a.repo.regenerarInvitacion(viejo.id)

            assertEquals("Amigos", nuevo.nombre)
            assertNotEquals(viejo.id, nuevo.id)
            assertNotEquals(viejo.invitacion.enlace(), nuevo.invitacion.enlace())
            assertEquals(
                setOf(viejo.id, nuevo.id),
                a.repo.grupos
                    .first()
                    .map { it.id }
                    .toSet(),
            )
            // Mis tiempos se publican en el grupo nuevo desde el primer momento.
            val enNuevo =
                a.repo
                    .clasificacion(celda)
                    .first()
                    .getValue(nuevo)
            assertEquals(listOf(90_000L), enNuevo.puestos.map { it.totalMs })

            a.repo.salir(viejo.id)

            assertEquals(
                listOf(nuevo.id),
                a.repo.grupos
                    .first()
                    .map { it.id },
            )
        }

    @Test
    fun `regenerar la invitacion de un grupo que no es mio falla con un mensaje`() =
        runBlocking {
            val a = movil()
            a.repo.aceptarNormas("Joan", rojo)
            try {
                a.repo.regenerarInvitacion("0123456789abcdef")
                fail("debía rechazar el grupo ajeno")
            } catch (e: IllegalArgumentException) {
                assertTrue(e.message.orEmpty().contains("grupo"))
            }
        }
}
