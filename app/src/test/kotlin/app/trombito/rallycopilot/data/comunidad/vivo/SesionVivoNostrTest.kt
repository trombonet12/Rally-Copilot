package app.trombito.rallycopilot.data.comunidad.vivo

import app.trombito.rallycopilot.data.comunidad.nostr.FuenteRelays
import app.trombito.rallycopilot.data.comunidad.nostr.RegistroEnMemoria
import app.trombito.rallycopilot.domain.comunidad.AvisoSesion
import app.trombito.rallycopilot.domain.comunidad.EstadoComunidad
import app.trombito.rallycopilot.domain.comunidad.EstadoSesion
import app.trombito.rallycopilot.domain.comunidad.Grupo
import app.trombito.rallycopilot.domain.comunidad.Miembro
import app.trombito.rallycopilot.domain.navegacion.EstadoNavegacion
import app.trombito.rallycopilot.domain.navegacion.OrdenParadas
import app.trombito.rallycopilot.domain.ruta.PerfilRuta
import app.trombito.rallycopilot.domain.ruta.ResultadoRuta
import app.trombito.rallycopilot.motor.comunidad.Invitacion
import app.trombito.rallycopilot.motor.comunidad.nostr.NostrDeGrupo
import app.trombito.rallycopilot.motor.comunidad.vivo.CeldaParcial
import app.trombito.rallycopilot.motor.comunidad.vivo.CifradoVivo
import app.trombito.rallycopilot.motor.comunidad.vivo.PosicionCompartida
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.ruta.Polyline6
import app.trombito.rallycopilot.ui.comunidad.EjemploComunidad
import app.trombito.rallycopilot.ui.comunidad.FalsoRepositorioComunidad
import app.trombito.rallycopilot.ui.navegacion.FalsoControlNavegacion
import app.trombito.rallycopilot.ui.navegacion.FalsoEnrutador
import app.trombito.rallycopilot.ui.navegacion.rutaDePrueba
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
    private val luis = EjemploComunidad.luis
    private val grupo = EjemploComunidad.grupo()
    private val grupoDeTres = EjemploComunidad.grupo(miembros = listOf(joan, ana, luis))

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

        /** La navegación real de este móvil (la usa el seguidor para guiarse hacia el líder). */
        val control = FalsoControlNavegacion().also { it.publicar(EstadoNavegacion.Libre(0, 0.0)) }
        val enrutador =
            FalsoEnrutador().also { it.respuestas[PerfilRuta.MAS_RAPIDA] = ResultadoRuta.Ok(rutaDePrueba(), 0L) }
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
                enrutador = enrutador,
                control = { control },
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

    /** Joan convoca, Ana y Luis se unen; las tres sesiones en marcha y cada una ve a las otras dos. */
    private suspend fun TestScope.salidaDeTres(): Triple<Movil, Movil, Movil> {
        val a = movil(joan, listOf(grupoDeTres))
        val b = movil(ana, listOf(grupoDeTres))
        val c = movil(luis, listOf(grupoDeTres))
        val oyentes = listOf(b.oirConvocatorias(), c.oirConvocatorias())
        a.sesion.convocar(grupoDeTres.id, null)
        esperar {
            listOf(b, c).all {
                it.sesion.convocatorias.value
                    .isNotEmpty()
            }
        }
        listOf(b, c).forEach {
            it.sesion.unirse(
                it.sesion.convocatorias.value
                    .single(),
            )
        }
        oyentes.forEach { it.cancel() }
        esperar(paso = {
            a.posicionar(LAT, LON)
            b.posicionar(LAT + DELTA, LON + DELTA)
            c.posicionar(LAT + 2 * DELTA, LON + 2 * DELTA)
            reloj.ms += AVANCE_MS
        }) { listOf(a, b, c).all { it.activa?.coches?.size == 2 } }
        return Triple(a, b, c)
    }

    @Test
    fun `al empezar el lider es quien convoco para todos`() =
        runTest {
            val (a, b) = salidaDeDos()

            assertEquals(joan, checkNotNull(a.activa).liderActual)
            assertEquals(joan, checkNotNull(b.activa).liderActual)
            assertTrue(checkNotNull(a.activa).soyLider)
            assertFalse(checkNotNull(b.activa).soyLider)
        }

    @Test
    fun `el lider cede y los dos lo ven`() =
        runTest {
            val (a, b) = salidaDeDos()

            a.sesion.ceder(ana.autor)

            esperar { a.activa?.liderActual == ana && b.activa?.liderActual == ana }
            assertFalse(checkNotNull(a.activa).soyLider)
            assertTrue(checkNotNull(b.activa).soyLider)
            assertEquals("quien convoco no cambia", joan, checkNotNull(b.activa).lider)
            assertTrue(a.sesion.estado.value is EstadoSesion.Activa)
        }

    @Test
    fun `quien no es el lider no puede ceder y el lider no puede cederse a si mismo ni a un desconocido`() =
        runTest {
            val (a, b) = salidaDeDos()

            b.sesion.ceder(joan.autor)
            a.sesion.ceder(joan.autor)
            a.sesion.ceder("e".repeat(AUTOR_LARGO))
            pasar(SIN_CONEXION_MS)

            assertEquals(joan, checkNotNull(a.activa).liderActual)
            assertEquals(joan, checkNotNull(b.activa).liderActual)
        }

    @Test
    fun `tras ceder el nuevo lider repite la convocatoria con el y el antiguo deja de hacerlo`() =
        runTest {
            val (a, b) = salidaDeDos()
            a.sesion.ceder(ana.autor)
            esperar { a.activa?.liderActual == ana && b.activa?.liderActual == ana }
            val tarde = movil(luis, listOf(grupoDeTres))
            val oyente = tarde.oirConvocatorias()

            esperar {
                tarde.sesion.convocatorias.value
                    .isNotEmpty()
            }

            assertEquals(
                ana.autor,
                tarde.sesion.convocatorias.value
                    .single()
                    .lider.autor,
            )
            oyente.cancel()
        }

    @Test
    fun `el lider cede de vuelta y la cadena de cesiones converge`() =
        runTest {
            val (a, b) = salidaDeDos()
            a.sesion.ceder(ana.autor)
            esperar { a.activa?.liderActual == ana && b.activa?.liderActual == ana }

            b.sesion.ceder(joan.autor)

            esperar { a.activa?.liderActual == joan && b.activa?.liderActual == joan }
        }

    @Test
    fun `si el lider pierde la senal mas de 2 minutos lo toma el siguiente y todos lo ven igual`() =
        runTest {
            val (a, b) = salidaDeDos()

            reloj.ms += SIN_SENAL_MS // Joan no manda nada más; Ana sigue en marcha
            esperar(paso = { b.posicionar(LAT + DELTA, LON + DELTA) }) {
                a.activa?.liderActual == ana && b.activa?.liderActual == ana
            }

            assertTrue(checkNotNull(b.activa).soyLider)
            assertTrue("sigue la salida", a.sesion.estado.value is EstadoSesion.Activa)
        }

    @Test
    fun `antes de los 2 minutos sin senal el lider no cambia`() =
        runTest {
            val (a, b) = salidaDeDos()

            reloj.ms += POCA_SENAL_MS
            esperar(paso = { b.posicionar(LAT + DELTA, LON + DELTA) }) {
                b.activa
                    ?.coches
                    ?.singleOrNull()
                    ?.estimada == true
            }
            pasar(SIN_CONEXION_MS)

            assertEquals(joan, checkNotNull(a.activa).liderActual)
            assertEquals(joan, checkNotNull(b.activa).liderActual)
        }

    @Test
    fun `un autor bloqueado no se ve en la sesion aunque siga mandando posiciones`() =
        runTest {
            val (a, b) = salidaDeDos()

            a.repositorio.bloqueadosMutable.value += ana.autor
            esperar(paso = {
                b.posicionar(LAT + DELTA, LON + DELTA)
                reloj.ms += AVANCE_MS
            }) { a.activa?.coches?.isEmpty() == true }
            repeat(3) {
                b.posicionar(LAT + DELTA, LON + DELTA)
                reloj.ms += AVANCE_MS
                pasar(PASO_MS)
            }

            assertTrue("Ana ya no cuenta para Joan", checkNotNull(a.activa).coches.isEmpty())
            assertTrue("Ana sigue viendo a Joan, que no está bloqueado", checkNotNull(b.activa).coches.isNotEmpty())

            a.repositorio.bloqueadosMutable.value -= ana.autor
            esperar(paso = {
                b.posicionar(LAT + DELTA, LON + DELTA)
                reloj.ms += AVANCE_MS
            }) { a.activa?.coches?.any { it.miembro.autor == ana.autor } == true }
        }

    @Test
    fun `un bloqueado no cuenta en la fila ni toma el liderazgo cuando se va el lider`() =
        runTest {
            val (a, b, c) = salidaDeTres()
            c.repositorio.bloqueadosMutable.value += ana.autor
            asentar()

            a.sesion.terminar()

            // Sin Ana, a Luis solo le queda su propio coche: la salida acaba en vez de pasar el liderazgo a Ana.
            esperar { c.sesion.estado.value == EstadoSesion.Inactiva && b.activa?.soyLider == true }
            assertTrue(checkNotNull(b.activa).soyLider)
        }

    @Test
    fun `si el lider termina con tres coches lo toma el siguiente de la fila y la salida sigue`() =
        runTest {
            val (a, b, c) = salidaDeTres()

            a.sesion.terminar()

            assertEquals(EstadoSesion.Inactiva, a.sesion.estado.value)
            esperar { b.activa?.liderActual == ana && c.activa?.liderActual == ana }
            assertTrue(checkNotNull(b.activa).soyLider)
            assertTrue(c.sesion.estado.value is EstadoSesion.Activa)
        }

    @Test
    fun `el seguidor se guia hacia el coche del lider y el lider no sigue a nadie`() =
        runTest {
            val (a, b) = salidaDeDos()

            esperar { b.control.empezadas.isNotEmpty() }

            val (destino, perfil, _) = b.control.empezadas.single()
            assertTrue(destino.nombre.startsWith("Siguiendo a Joan"))
            assertEquals(PerfilRuta.MAS_RAPIDA, perfil)
            assertEquals(LAT, destino.punto.lat, TOLERANCIA)
            assertEquals(LON, destino.punto.lon, TOLERANCIA)
            assertEquals(LAT, checkNotNull(b.sesion.objetivoSeguimiento.value).lat, TOLERANCIA)
            val peticion = b.enrutador.peticiones.single()
            assertEquals(LAT + DELTA, peticion.first.lat, TOLERANCIA)
            assertEquals(LAT, peticion.second.lat, TOLERANCIA)
            assertTrue(a.control.empezadas.isEmpty())
            assertNull(a.sesion.objetivoSeguimiento.value)
            assertNull(a.sesion.rutaLider.value)
        }

    @Test
    fun `el seguidor ve la ruta del lider`() =
        runTest {
            val ruta = Polyline6.codificar(listOf(PuntoGeo(39.60, 2.65), PuntoGeo(39.615, 2.65), PuntoGeo(39.63, 2.65)))
            val (a, b) = salidaDeDos(ruta)

            assertNotNull(b.sesion.rutaLider.value)
            assertNull(a.sesion.rutaLider.value)
        }

    @Test
    fun `el seguidor recalcula hacia el lider al alejarse pero no antes del limite de frecuencia`() =
        runTest {
            val (a, b) = salidaDeDos()
            esperar { b.control.empezadas.isNotEmpty() }
            assertTrue(b.control.ordenes.isEmpty())

            // El lider se aleja ~1,1 km al instante: el limite de frecuencia lo retiene.
            val lejos = LAT + LEJOS_GRADOS
            esperar(paso = {
                a.posicionar(lejos, LON)
                b.posicionar(LAT + DELTA, LON + DELTA)
                reloj.ms += PASO_RELOJ_CORTO_MS
            }) {
                b.sesion.objetivoSeguimiento.value
                    ?.lat
                    ?.let { it > LAT + LEJOS_GRADOS / 2 } == true
            }
            assertTrue("no recalcula antes del minimo", b.control.ordenes.isEmpty())

            // Pasado el minimo, si.
            esperar(paso = {
                a.posicionar(lejos, LON)
                b.posicionar(LAT + DELTA, LON + DELTA)
                reloj.ms += AVANCE_MS
            }) { b.control.ordenes.isNotEmpty() }

            val orden = b.control.ordenes.last() as OrdenParadas.CambiarDestino
            assertEquals(lejos, orden.destino.punto.lat, TOLERANCIA)
            assertTrue(orden.destino.nombre.startsWith("Siguiendo a Joan"))
        }

    @Test
    fun `al ceder el liderazgo el nuevo lider deja de seguir y el antiguo empieza a seguirle`() =
        runTest {
            val (a, b) = salidaDeDos()
            esperar { b.control.empezadas.isNotEmpty() }

            a.sesion.ceder(ana.autor)

            esperar { a.control.empezadas.isNotEmpty() && b.control.libres > 0 }
            val (destino, _, _) = a.control.empezadas.single()
            assertTrue(destino.nombre.startsWith("Siguiendo a Ana"))
            assertEquals(LAT + DELTA, destino.punto.lat, TOLERANCIA)
            assertNull(b.sesion.objetivoSeguimiento.value)
            assertEquals(LAT + DELTA, checkNotNull(a.sesion.objetivoSeguimiento.value).lat, TOLERANCIA)
        }

    @Test
    fun `al terminar la salida el seguidor vuelve al modo libre y no queda objetivo`() =
        runTest {
            val (a, b) = salidaDeDos()
            esperar { b.control.empezadas.isNotEmpty() }

            a.sesion.terminar()

            esperar { b.sesion.estado.value == EstadoSesion.Inactiva }
            assertEquals(1, b.control.libres)
            assertNull(b.sesion.objetivoSeguimiento.value)
            assertNull(b.sesion.rutaLider.value)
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
        const val SIN_SENAL_MS = 125_000L
        const val POCA_SENAL_MS = 30_000L
        const val LEJOS_GRADOS = 0.01
        const val PASO_RELOJ_CORTO_MS = 100L
        const val AUTOR_LARGO = 16
    }
}
