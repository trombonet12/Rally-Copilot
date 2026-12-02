package app.trombito.rallycopilot.data.comunidad.vivo

import app.trombito.rallycopilot.data.comunidad.nostr.FuenteRelays
import app.trombito.rallycopilot.data.comunidad.nostr.RegistroEnMemoria
import app.trombito.rallycopilot.domain.comunidad.AvisoSesion
import app.trombito.rallycopilot.domain.comunidad.EstadoComunidad
import app.trombito.rallycopilot.domain.comunidad.EstadoSesion
import app.trombito.rallycopilot.domain.comunidad.Grupo
import app.trombito.rallycopilot.domain.comunidad.Miembro
import app.trombito.rallycopilot.domain.navegacion.EstadoNavegacion
import app.trombito.rallycopilot.motor.comunidad.Invitacion
import app.trombito.rallycopilot.motor.comunidad.nostr.NostrDeGrupo
import app.trombito.rallycopilot.motor.comunidad.vivo.CeldaParcial
import app.trombito.rallycopilot.motor.comunidad.vivo.CifradoVivo
import app.trombito.rallycopilot.motor.comunidad.vivo.PosicionCompartida
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.ruta.Polyline6
import app.trombito.rallycopilot.ui.comunidad.EjemploComunidad
import app.trombito.rallycopilot.ui.comunidad.FalsoRepositorioComunidad
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Sesiones en vivo de punta a punta: móviles de verdad (la clase real) y un relay efímero en memoria.
 *
 * Todo corre en tiempo virtual: las sesiones viven en el `backgroundScope` de `runTest` (un solo planificador, un solo
 * hilo) y [esperar] avanza el reloj virtual en pasos, drenando el trabajo pendiente en cada uno. El `reloj` del sistema
 * (`ahoraMs`) lo mueve la prueba a mano y solo con todo quieto, así que ningún evento en vuelo puede llegar con la hora
 * ya cambiada.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SesionVivoNostrTest {
    private val reloj = RelojFalso()
    private val relay = RelayVivoFalso(reloj)
    private val tiempos =
        TiemposVivo(
            graciaNavegacionMs = 60_000,
            refrescoMs = 20,
            reconvocarMs = 100,
            reconexionBaseMs = 20,
            reconexionMaxMs = 50,
            plazoEnvioMs = 1_000,
        )
    private val joan = EjemploComunidad.yo
    private val ana = EjemploComunidad.ana
    private val pepe = EjemploComunidad.pepe
    private val grupo = EjemploComunidad.grupo()

    private inner class Movil(
        escena: TestScope,
        val yo: Miembro,
        grupos: List<Grupo> = listOf(grupo),
        normas: Boolean = true,
        tiemposMovil: TiemposVivo = tiempos,
        celdaEnCurso: () -> CeldaParcial? = { null },
    ) {
        val repositorio = FalsoRepositorioComunidad(EstadoComunidad(normas, yo), grupos)
        val ubicacion = UbicacionFalsa()
        val navegacion = MutableStateFlow<EstadoNavegacion>(EstadoNavegacion.Libre(0, 0.0))
        val registro = RegistroEnMemoria()
        private val ambito = escena.backgroundScope
        val sesion =
            SesionVivoNostr(
                repositorio = repositorio,
                ubicacion = ubicacion,
                estadoNavegacion = { navegacion },
                relays = FuenteRelays { listOf("wss://a", "wss://b", "wss://c") },
                abridor = relay,
                registro = registro,
                ambito = ambito,
                tiempos = tiemposMovil,
                ahoraMs = { reloj.ms },
                monotonicoMs = { reloj.ms },
                celdaEnCurso = celdaEnCurso,
            )

        /** Escucha las convocatorias, como hace la interfaz mientras la app está visible. */
        fun oirConvocatorias() = ambito.launch { sesion.convocatorias.collect { } }

        fun posicionar(
            lat: Double,
            lon: Double,
            kmh: Double = 72.0,
            haceMs: Long = 0,
        ) = ubicacion.emitir(PuntoGeo(lat, lon), reloj.ms - haceMs, kmh, rumbo = 0.0)

        val activa get() = sesion.estado.value as? EstadoSesion.Activa
    }

    private fun TestScope.movil(
        yo: Miembro,
        grupos: List<Grupo> = listOf(grupo),
        normas: Boolean = true,
        tiemposMovil: TiemposVivo = tiempos,
        celdaEnCurso: () -> CeldaParcial? = { null },
    ) = Movil(this, yo, grupos, normas, tiemposMovil, celdaEnCurso)

    /** Deja que acabe todo lo que está pendiente en este instante virtual. */
    private fun TestScope.asentar() = runCurrent()

    /** Pasa [ms] de tiempo virtual (y todo lo que vence en ellos). */
    private fun TestScope.pasar(ms: Long) {
        advanceTimeBy(ms)
        asentar()
    }

    /** Espera, en tiempo virtual (sin esperas reales), a que se cumpla la [condicion]; [paso] va en cada vuelta. */
    private fun TestScope.esperar(
        paso: () -> Unit = {},
        condicion: () -> Boolean,
    ) {
        asentar()
        var esperado = 0L
        while (!condicion()) {
            if (esperado >= ESPERA_MS) fail("La condición no se cumplió en $ESPERA_MS ms de tiempo virtual")
            paso()
            pasar(PASO_MS)
            esperado += PASO_MS
        }
    }

    /** Joan convoca, Ana se une y ambos se ven; deja las dos sesiones en marcha. */
    private suspend fun TestScope.salidaDeDos(
        ruta: String? = null,
        celdaDeJoan: () -> CeldaParcial? = { null },
        alMover: (Movil, Movil) -> Unit = { a, b ->
            a.posicionar(LAT, LON)
            b.posicionar(LAT + DELTA, LON + DELTA)
        },
    ): Pair<Movil, Movil> {
        val a = movil(joan, celdaEnCurso = celdaDeJoan)
        val b = movil(ana)
        val oyente = b.oirConvocatorias()
        a.sesion.convocar(grupo.id, ruta)
        esperar {
            b.sesion.convocatorias.value
                .isNotEmpty()
        }
        b.sesion.unirse(
            b.sesion.convocatorias.value
                .single(),
        )
        oyente.cancel()
        esperar(paso = {
            alMover(a, b)
            reloj.ms += AVANCE_MS
        }) {
            a.activa?.coches?.any { it.miembro.autor == ana.autor } == true &&
                b.activa?.coches?.any { it.miembro.autor == joan.autor } == true
        }
        return a to b
    }

    @Test
    fun `dos moviles en sesion se convocan, se unen y se ven`() =
        runTest {
            val (a, b) = salidaDeDos()

            val anaVistaPorJoan = checkNotNull(a.activa).coches.single()
            assertEquals("Ana", anaVistaPorJoan.miembro.seudonimo)
            assertEquals(LAT + DELTA, anaVistaPorJoan.posicion.lat, TOLERANCIA)
            assertEquals(LON + DELTA, anaVistaPorJoan.posicion.lon, TOLERANCIA)
            assertEquals(72f, anaVistaPorJoan.kmh, 0.5f)
            assertFalse(anaVistaPorJoan.congelada)
            assertFalse(anaVistaPorJoan.estimada)
            val joanVistoPorAna = checkNotNull(b.activa).coches.single()
            assertEquals("Joan", joanVistoPorAna.miembro.seudonimo)
            assertEquals(joan, checkNotNull(b.activa).lider)
            assertEquals(grupo.id, checkNotNull(a.activa).grupo.id)
            assertFalse(checkNotNull(a.activa).sinConexion)
            assertTrue("sin ruta no hay fila", anaVistaPorJoan.orden == null)
        }

    @Test
    fun `los eventos son efimeros, cifrados y de la identidad del grupo con la hora de la fijacion`() =
        runTest {
            val (a, _) = salidaDeDos()
            val tema = NostrDeGrupo(grupo.invitacion.clave)
            reloj.ms += PERIODO_MS // pasado el ritmo de envío, la siguiente posición se publica seguro
            val fijacion = reloj.ms - HACE_MS
            a.posicionar(LAT, LON, haceMs = HACE_MS)

            esperar { relay.publicados.any { it.createdAt == fijacion / MS_POR_S } }

            assertTrue(relay.publicados.isNotEmpty())
            for (e in relay.publicados) {
                assertEquals(NostrDeGrupo.KIND_VIVO, e.kind)
                assertEquals(tema.clavePublica, e.pubkey)
                assertEquals(listOf(listOf("t", tema.temaVivo)), e.tags)
                assertTrue(e.valido())
                assertFalse("el contenido va cifrado", e.content.contains("lat") || e.content.contains("\"k\""))
            }
        }

    @Test
    fun `la posicion publicada lleva la celda en curso con su tiempo parcial y sin celda no lleva nada`() =
        runTest {
            var celda: CeldaParcial? = CeldaParcial("es.07.ma-10.c.001", 4_200L)
            val (a, _) = salidaDeDos(celdaDeJoan = { celda })
            val nostr = NostrDeGrupo(grupo.invitacion.clave)
            val cifrado = CifradoVivo(grupo.invitacion.clave)

            fun posicionesDeJoan() =
                relay.publicados
                    .toList()
                    .mapNotNull { e -> nostr.contenidoVivo(e)?.let { cifrado.descifrar(it) } }
                    .filterIsInstance<PosicionCompartida>()
                    .filter { it.autor == joan.autor }

            esperar(paso = {
                a.posicionar(LAT, LON)
                reloj.ms += AVANCE_MS
            }) {
                posicionesDeJoan().any { it.celdaActual == CeldaParcial("es.07.ma-10.c.001", 4_200L) }
            }
            celda = null
            val antes = posicionesDeJoan().size
            esperar(paso = {
                a.posicionar(LAT, LON)
                reloj.ms += AVANCE_MS
            }) { posicionesDeJoan().size > antes }
            assertNull(posicionesDeJoan().last().celdaActual)
        }

    @Test
    fun `un tercero de otro grupo no ve nada aunque el relay le entregue todo`() =
        runTest {
            relay.ignoraFiltros = true
            val otra = Invitacion("00112233445566bb", "Otros", ByteArray(Invitacion.LARGO_CLAVE) { (it + 9).toByte() })
            val grupoOtro = Grupo(otra.grupo, "Otros", otra, listOf(pepe), 1L)
            val c = movil(pepe, listOf(grupoOtro))
            val oyenteC = c.oirConvocatorias()

            val (a, _) = salidaDeDos()
            esperar(paso = {
                a.posicionar(LAT, LON)
                reloj.ms += AVANCE_MS
            }) { relay.publicados.size > MIN_EVENTOS }

            assertTrue(
                "Pepe no recibe ninguna convocatoria",
                c.sesion.convocatorias.value
                    .isEmpty(),
            )
            assertEquals(EstadoSesion.Inactiva, c.sesion.estado.value)
            assertTrue(checkNotNull(a.activa).coches.none { it.miembro.autor == pepe.autor })
            oyenteC.cancel()
        }

    @Test
    fun `un coche sin datos pasa a estimado y a los 60 s se queda congelado con aviso`() =
        runTest {
            val (a, _) = salidaDeDos()

            reloj.ms += ESTIMADO_MS
            esperar(paso = { a.posicionar(LAT, LON) }) {
                a.activa
                    ?.coches
                    ?.singleOrNull()
                    ?.estimada == true
            }
            assertFalse(checkNotNull(a.activa).coches.single().congelada)

            reloj.ms += CONGELADO_MS
            esperar(paso = { a.posicionar(LAT, LON) }) {
                a.activa
                    ?.coches
                    ?.singleOrNull()
                    ?.congelada == true
            }
            assertEquals(AvisoSesion.ALGUIEN_SIN_SENAL, checkNotNull(a.activa).aviso)
            assertFalse(checkNotNull(a.activa).coches.single().estimada)
        }

    @Test
    fun `con ruta la fila se ordena por progreso y hay intervalo con el de delante`() =
        runTest {
            val ruta = Polyline6.codificar(listOf(PuntoGeo(39.60, 2.65), PuntoGeo(39.615, 2.65), PuntoGeo(39.63, 2.65)))
            val (a, b) =
                salidaDeDos(ruta) { joanMovil, anaMovil ->
                    joanMovil.posicionar(39.62, 2.65)
                    anaMovil.posicionar(39.605, 2.65)
                }

            esperar(paso = {
                a.posicionar(39.62, 2.65)
                b.posicionar(39.605, 2.65)
                reloj.ms += AVANCE_MS
            }) {
                a.activa
                    ?.coches
                    ?.singleOrNull()
                    ?.orden == 2 && b.activa
                    ?.coches
                    ?.singleOrNull()
                    ?.orden == 1
            }

            assertNotNull(checkNotNull(a.activa).rutaPolyline)
            assertNotNull(checkNotNull(b.activa).rutaPolyline)
            val anaDetras = checkNotNull(a.activa).coches.single()
            assertTrue("el intervalo con el de delante se calcula", (anaDetras.intervaloMs ?: 0L) > 0L)
        }

    @Test
    fun `terminar el lider acaba la salida de todos y se cierran las conexiones`() =
        runTest {
            val (a, b) = salidaDeDos()

            a.sesion.terminar()

            assertEquals(EstadoSesion.Inactiva, a.sesion.estado.value)
            esperar { b.sesion.estado.value == EstadoSesion.Inactiva }
            esperar { relay.abiertas == 0 }
            assertTrue(a.registro.lineas.any { it.startsWith("Diagnostico vivo enviados=") })
            assertTrue(b.registro.lineas.any { it.startsWith("Diagnostico vivo enviados=") })
        }

    @Test
    fun `si se va un seguidor el lider sigue y deja de verlo`() =
        runTest {
            val (a, b) = salidaDeDos()

            b.sesion.terminar()

            assertEquals(EstadoSesion.Inactiva, b.sesion.estado.value)
            esperar { a.activa?.coches?.isEmpty() == true }
            assertTrue(a.sesion.estado.value is EstadoSesion.Activa)
        }

    @Test
    fun `reordenar la fila llega a los demas`() =
        runTest {
            val (a, b) = salidaDeDos()

            a.sesion.reordenar(listOf(ana.autor, joan.autor))

            esperar(paso = {
                a.posicionar(LAT, LON)
                b.posicionar(LAT, LON)
                reloj.ms += AVANCE_MS
            }) {
                a.activa
                    ?.coches
                    ?.singleOrNull()
                    ?.orden == 1 && b.activa
                    ?.coches
                    ?.singleOrNull()
                    ?.orden == 2
            }
        }

    @Test
    fun `al acabar la conduccion la salida termina sola`() =
        runTest {
            val a = movil(joan, tiemposMovil = tiempos.copy(graciaNavegacionMs = 50))
            a.sesion.convocar(grupo.id, null)
            assertTrue(a.sesion.estado.value is EstadoSesion.Activa)

            a.navegacion.value = EstadoNavegacion.Inactiva

            esperar { a.sesion.estado.value == EstadoSesion.Inactiva }
            esperar { relay.abiertas == 0 }
        }

    @Test
    fun `sin normas no se puede salir juntos ni se abre ninguna conexion`() =
        runTest {
            val a = movil(joan, normas = false)
            try {
                a.sesion.convocar(grupo.id, null)
                fail("debía lanzar")
            } catch (_: IllegalStateException) {
                // esperado
            }
            pasar(SIN_CONEXION_MS)
            assertEquals(0, relay.totalConexiones)
            assertEquals(EstadoSesion.Inactiva, a.sesion.estado.value)
        }

    @Test
    fun `sin salida ni quien recoja las convocatorias no hay conexion y con quien las recoge si`() =
        runTest {
            val a = movil(joan)
            pasar(SIN_CONEXION_MS)
            assertEquals(0, relay.totalConexiones)

            val oyente = a.oirConvocatorias()
            esperar { relay.abiertas > 0 }
            oyente.cancel()
            esperar { relay.abiertas == 0 }
        }

    @Test
    fun `una convocatoria que el lider ya no repite caduca`() =
        runTest {
            val a = movil(joan)
            val b = movil(ana)
            val oyente = b.oirConvocatorias()
            a.sesion.convocar(grupo.id, null)
            esperar {
                b.sesion.convocatorias.value
                    .isNotEmpty()
            }

            a.sesion.terminar()

            esperar {
                b.sesion.convocatorias.value
                    .isEmpty()
            }
            assertNull(b.activa)
            oyente.cancel()
        }

    private companion object {
        const val LAT = 39.6
        const val LON = 2.65
        const val DELTA = 0.001
        const val TOLERANCIA = 0.00002
        const val ESPERA_MS = 15_000L
        const val PASO_MS = 15L
        const val AVANCE_MS = 1_600L
        const val HACE_MS = 30_000L
        const val PERIODO_MS = 3_000L
        const val MS_POR_S = 1_000L
        const val MIN_EVENTOS = 8
        const val ESTIMADO_MS = 10_000L
        const val CONGELADO_MS = 55_000L
        const val SIN_CONEXION_MS = 150L
    }
}
