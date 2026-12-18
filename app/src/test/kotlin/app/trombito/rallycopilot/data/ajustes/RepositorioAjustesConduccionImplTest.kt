package app.trombito.rallycopilot.data.ajustes

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.trombito.rallycopilot.data.db.AjustesConduccionEntity
import app.trombito.rallycopilot.data.db.RallyDatabase
import app.trombito.rallycopilot.domain.ajustes.AjustesConduccion
import app.trombito.rallycopilot.domain.ajustes.EstiloManiobras
import app.trombito.rallycopilot.domain.ajustes.IconoPosicion
import app.trombito.rallycopilot.domain.ajustes.Orientacion
import app.trombito.rallycopilot.domain.ajustes.TamanoTextoConduccion
import app.trombito.rallycopilot.domain.ajustes.Tema
import app.trombito.rallycopilot.domain.ajustes.fijarMostrarExploracion
import app.trombito.rallycopilot.domain.ajustes.fijarOcultarIncidenciasMapa
import app.trombito.rallycopilot.domain.ajustes.fijarOcultarRadaresMapa
import app.trombito.rallycopilot.domain.datos.CapaMapa
import app.trombito.rallycopilot.domain.voz.VelocidadHabla
import app.trombito.rallycopilot.domain.voz.VozCopiloto
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.notas.NivelAnticipacion
import app.trombito.rallycopilot.motor.notas.TipoAviso
import app.trombito.rallycopilot.motor.voz.ModoCopiloto
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RepositorioAjustesConduccionImplTest {
    private lateinit var base: RallyDatabase
    private lateinit var repositorio: RepositorioAjustesConduccionImpl

    @Before
    fun preparar() {
        val contexto = ApplicationProvider.getApplicationContext<Context>()
        base = Room.inMemoryDatabaseBuilder(contexto, RallyDatabase::class.java).allowMainThreadQueries().build()
        // Migraciones del tema y del icono ya hechas: el resto de pruebas lee lo que escribe.
        repositorio = RepositorioAjustesConduccionImpl(base.ajustesConduccionDao(), MarcaFalsa(hecha = true))
    }

    @After
    fun cerrar() = base.close()

    @Test
    fun `sin fila devuelve los valores por defecto`() =
        runBlocking {
            assertEquals(AjustesConduccion(), repositorio.ajustes.first())
        }

    @Test
    fun `guardar y volver a leer`() =
        runBlocking {
            val ajustes =
                AjustesConduccion(
                    nivelZoom = -2,
                    icono = IconoPosicion.CASCO,
                    orientacion = Orientacion.NORTE,
                    capa = CapaMapa.SATELITE,
                    relieve = true,
                )
            repositorio.guardar(ajustes)
            assertEquals(ajustes, repositorio.ajustes.first())

            repositorio.guardar(ajustes.copy(nivelZoom = 2))
            assertEquals(ajustes.copy(nivelZoom = 2), repositorio.ajustes.first())
        }

    @Test
    fun `activar con Copiloto esta activado por defecto y se guarda y se lee`() =
        runBlocking {
            assertEquals(true, repositorio.ajustes.first().activarConCopiloto)

            repositorio.elegirActivarConCopiloto(false)
            assertEquals(false, repositorio.ajustes.first().activarConCopiloto)
            assertEquals(AjustesConduccion(activarConCopiloto = false), repositorio.ajustes.first())

            repositorio.elegirActivarConCopiloto(true)
            assertEquals(true, repositorio.ajustes.first().activarConCopiloto)
        }

    @Test
    fun `volumen de la voz y tema tienen por defecto 100 por ciento y dia y noche, y se guardan y se leen`() =
        runBlocking {
            assertEquals(100, repositorio.ajustes.first().volumenVoz)
            assertEquals(Tema.SOL, repositorio.ajustes.first().tema)

            val ajustes = repositorio.ajustes.first().copy(volumenVoz = 130, tema = Tema.SISTEMA)
            repositorio.guardar(ajustes)
            assertEquals(ajustes, repositorio.ajustes.first())
        }

    @Test
    fun `cronometrar trayectos esta activado por defecto, las notas grandes no, y ambos se guardan`() =
        runBlocking {
            assertEquals(true, repositorio.ajustes.first().cronometrar)
            assertEquals(false, repositorio.ajustes.first().notasGrandes)

            val ajustes = repositorio.ajustes.first().copy(cronometrar = false, notasGrandes = true)
            repositorio.guardar(ajustes)
            assertEquals(ajustes, repositorio.ajustes.first())
        }

    @Test
    fun `cruces y puentes estan apagados por defecto y cada aviso se guarda por separado`() =
        runBlocking {
            val defecto = repositorio.ajustes.first()
            assertEquals(false, defecto.avisarCruces)
            assertEquals(false, defecto.avisarPuentes)
            assertEquals(true, defecto.avisarSalidasAutopista)
            assertEquals(true, defecto.avisarRotondas)

            val ajustes = defecto.copy(avisarCruces = true, avisarPuentes = true, avisarRotondas = false)
            repositorio.guardar(ajustes)
            val leido = repositorio.ajustes.first()
            assertEquals(ajustes, leido)
            assertEquals(true, leido.avisarPuentes)
            assertEquals(true, leido.filtroIndicaciones.avisarCruces)
            assertEquals(true, leido.filtroIndicaciones.avisarSalidasAutopista)
            assertEquals(false, leido.filtroIndicaciones.avisarRotondas)
        }

    @Test
    fun `el audio por el casco es automatico y la escucha solo al pulsar por defecto, y ambos se guardan`() =
        runBlocking {
            val defecto = repositorio.ajustes.first()
            assertEquals(true, defecto.audioCasco)
            assertEquals(false, defecto.escuchaCascoSiempre)

            val ajustes = defecto.copy(audioCasco = false, escuchaCascoSiempre = true)
            repositorio.guardar(ajustes)
            assertEquals(ajustes, repositorio.ajustes.first())
        }

    @Test
    fun `la casa no esta fijada por defecto, se fija y se borra sin tocar el resto`() =
        runBlocking {
            assertEquals(null, repositorio.ajustes.first().casa)

            repositorio.elegirVoz(VozCopiloto.DAVEFX)
            repositorio.fijarCasa(PuntoGeo(39.6, 2.9))
            val conCasa = repositorio.ajustes.first()
            assertEquals(PuntoGeo(39.6, 2.9), conCasa.casa)
            assertEquals(VozCopiloto.DAVEFX, conCasa.voz)

            repositorio.fijarCasa(null)
            assertEquals(null, repositorio.ajustes.first().casa)
            assertEquals(VozCopiloto.DAVEFX, repositorio.ajustes.first().voz)
        }

    @Test
    fun `una casa a medias o fuera de rango en disco se lee como sin casa`() =
        runBlocking {
            val dao = base.ajustesConduccionDao()
            val fila = AjustesConduccionEntity(1, 0, "FLECHA", "RUMBO", "VECTORIAL", false)

            dao.guardar(fila.copy(casaLat = 39.6))
            assertEquals(null, repositorio.ajustes.first().casa)

            dao.guardar(fila.copy(casaLat = 139.6, casaLon = 2.9))
            assertEquals(null, repositorio.ajustes.first().casa)
        }

    @Test
    fun `un volumen fuera de rango o un tema desconocido en disco valen los de por defecto o se acotan`() =
        runBlocking {
            val dao = base.ajustesConduccionDao()
            val fila = AjustesConduccionEntity(1, 0, "FLECHA", "RUMBO", "VECTORIAL", false)
            dao.guardar(fila.copy(volumenVoz = 400, tema = "NEON"))
            val leido = repositorio.ajustes.first()
            assertEquals(AjustesConduccion.VOLUMEN_VOZ_MAX, leido.volumenVoz)
            assertEquals(Tema.PREDETERMINADO, leido.tema)

            dao.guardar(fila.copy(volumenVoz = 0, tema = "CLARO"))
            assertEquals(AjustesConduccion.VOLUMEN_VOZ_MIN, repositorio.ajustes.first().volumenVoz)
            assertEquals(Tema.CLARO, repositorio.ajustes.first().tema)
        }

    private fun repositorioSinMigrar(marca: MarcaFalsa) =
        RepositorioAjustesConduccionImpl(base.ajustesConduccionDao(), marca)

    @Test
    fun `migracion del tema una fila con Oscuro pasa a Dia y noche una sola vez`() =
        runBlocking {
            val dao = base.ajustesConduccionDao()
            val marca = MarcaFalsa(hecha = false)
            dao.guardar(AjustesConduccionEntity(1, 0, "FLECHA", "RUMBO", "VECTORIAL", false, tema = "OSCURO"))

            val migrado = repositorioSinMigrar(marca)
            assertEquals(Tema.SOL, migrado.ajustes.first().tema)
            assertEquals("SOL", dao.observar().first()?.tema)
            assertTrue(marca.hecha())

            // Joan vuelve a elegir Oscuro: ya hay marca, no se toca.
            migrado.guardar(migrado.ajustes.first().copy(tema = Tema.OSCURO))
            assertEquals(Tema.OSCURO, repositorioSinMigrar(marca).ajustes.first().tema)
        }

    @Test
    fun `migracion del tema no toca Claro ni Sistema y solo marca`() =
        runBlocking {
            val dao = base.ajustesConduccionDao()
            val fila = AjustesConduccionEntity(1, 0, "FLECHA", "RUMBO", "VECTORIAL", false)
            for (tema in listOf(Tema.CLARO, Tema.SISTEMA, Tema.SOL)) {
                val marca = MarcaFalsa(hecha = false)
                dao.guardar(fila.copy(tema = tema.name))
                assertEquals(tema, repositorioSinMigrar(marca).ajustes.first().tema)
                assertEquals(tema.name, dao.observar().first()?.tema)
                assertTrue(marca.hecha())
            }
        }

    @Test
    fun `migracion del tema sin fila marca y un Oscuro elegido despues se respeta`() =
        runBlocking {
            val marca = MarcaFalsa(hecha = false)
            val nuevo = repositorioSinMigrar(marca)
            assertEquals(Tema.SOL, nuevo.ajustes.first().tema)
            assertTrue(marca.hecha())

            nuevo.guardar(nuevo.ajustes.first().copy(tema = Tema.OSCURO))
            assertEquals(Tema.OSCURO, repositorioSinMigrar(marca).ajustes.first().tema)
        }

    @Test
    fun `migracion del icono una fila con FLECHA_WRC pasa a la flecha una sola vez`() =
        runBlocking {
            val dao = base.ajustesConduccionDao()
            val marca = MarcaFalsa(hecha = true, iconoHecha = false)
            dao.guardar(AjustesConduccionEntity(1, 0, "FLECHA_WRC", "RUMBO", "VECTORIAL", false))

            val migrado = repositorioSinMigrar(marca)
            assertEquals(IconoPosicion.FLECHA, migrado.ajustes.first().icono)
            assertEquals("FLECHA", dao.observar().first()?.icono)
            assertTrue(marca.iconoFlechaHecha())

            // Joan vuelve a elegir la antigua flecha de rally (hoy, los galones): ya hay marca, no se toca.
            migrado.guardar(migrado.ajustes.first().copy(icono = IconoPosicion.GALONES))
            assertEquals(IconoPosicion.GALONES, repositorioSinMigrar(marca).ajustes.first().icono)
            assertEquals("GALONES", dao.observar().first()?.icono)
        }

    @Test
    fun `migracion del icono no toca a quien eligio otro y solo marca`() =
        runBlocking {
            val dao = base.ajustesConduccionDao()
            val fila = AjustesConduccionEntity(1, 0, "FLECHA", "RUMBO", "VECTORIAL", false)
            for (icono in listOf(IconoPosicion.FLECHA, IconoPosicion.COCHE_RALLY, IconoPosicion.CASCO)) {
                val marca = MarcaFalsa(hecha = true, iconoHecha = false)
                dao.guardar(fila.copy(icono = icono.name))
                assertEquals(icono, repositorioSinMigrar(marca).ajustes.first().icono)
                assertEquals(icono.name, dao.observar().first()?.icono)
                assertTrue(marca.iconoFlechaHecha())
            }
        }

    @Test
    fun `migracion del icono sin fila marca y la flecha es el icono por defecto`() =
        runBlocking {
            val marca = MarcaFalsa(hecha = true, iconoHecha = false)
            val nuevo = repositorioSinMigrar(marca)
            assertEquals(IconoPosicion.FLECHA, nuevo.ajustes.first().icono)
            assertEquals(IconoPosicion.FLECHA, AjustesConduccion().icono)
            assertTrue(marca.iconoFlechaHecha())

            nuevo.guardar(nuevo.ajustes.first().copy(icono = IconoPosicion.GALONES))
            assertEquals(IconoPosicion.GALONES, repositorioSinMigrar(marca).ajustes.first().icono)
        }

    @Test
    fun `los valores antiguos de los iconos se mapean a los dibujos nuevos`() =
        runBlocking {
            val dao = base.ajustesConduccionDao()
            val fila = AjustesConduccionEntity(1, 0, "FLECHA", "RUMBO", "VECTORIAL", false)
            val esperados =
                mapOf(
                    "FLECHA" to IconoPosicion.FLECHA,
                    "FLECHA_WRC" to IconoPosicion.GALONES,
                    "COCHE_RALLY" to IconoPosicion.COCHE_RALLY,
                    "CASCO" to IconoPosicion.CASCO,
                    "DESCONOCIDO" to IconoPosicion.FLECHA,
                )
            esperados.forEach { (guardado, icono) ->
                // Con la migración del icono ya hecha, FLECHA_WRC en disco es una elección y no se cambia a FLECHA.
                dao.guardar(fila.copy(icono = guardado))
                assertEquals("$guardado -> $icono", icono, repositorio.ajustes.first().icono)
            }
        }

    @Test
    fun `los once iconos se guardan y se leen con su nombre`() =
        runBlocking {
            assertEquals(11, IconoPosicion.entries.size)
            IconoPosicion.entries.forEach { icono ->
                repositorio.guardar(repositorio.ajustes.first().copy(icono = icono))
                assertEquals(icono, repositorio.ajustes.first().icono)
                assertEquals(
                    icono.name,
                    base
                        .ajustesConduccionDao()
                        .observar()
                        .first()
                        ?.icono,
                )
            }
        }

    @Test
    fun `las dos migraciones conviven en la misma fila`() =
        runBlocking {
            val dao = base.ajustesConduccionDao()
            val marca = MarcaFalsa(hecha = false, iconoHecha = false)
            dao.guardar(AjustesConduccionEntity(1, 0, "FLECHA_WRC", "RUMBO", "VECTORIAL", false, tema = "OSCURO"))

            val leido = repositorioSinMigrar(marca).ajustes.first()
            assertEquals(IconoPosicion.FLECHA, leido.icono)
            assertEquals(Tema.SOL, leido.tema)
            assertTrue(marca.hecha() && marca.iconoFlechaHecha())
        }

    private class MarcaFalsa(
        private var hecha: Boolean,
        private var iconoHecha: Boolean = hecha,
    ) : MarcaMigracionTema {
        override fun hecha() = hecha

        override fun marcar() {
            hecha = true
        }

        override fun iconoFlechaHecha() = iconoHecha

        override fun marcarIconoFlecha() {
            iconoHecha = true
        }
    }

    @Test
    fun `un nivel de zoom fuera de rango en disco se acota`() =
        runBlocking {
            val dao = base.ajustesConduccionDao()
            dao.guardar(
                AjustesConduccionEntity(
                    nivelZoom = 9,
                    icono = "CASCO",
                    orientacion = "NORTE",
                    capa = "SATELITE",
                    relieve = true,
                ),
            )
            assertEquals(AjustesConduccion.NIVEL_MAX, repositorio.ajustes.first().nivelZoom)

            dao.guardar(
                AjustesConduccionEntity(
                    nivelZoom = -7,
                    icono = "CASCO",
                    orientacion = "NORTE",
                    capa = "SATELITE",
                    relieve = true,
                ),
            )
            assertEquals(AjustesConduccion.NIVEL_MIN, repositorio.ajustes.first().nivelZoom)
        }

    @Test
    fun `un enum desconocido en disco vuelve al valor por defecto`() =
        runBlocking {
            base.ajustesConduccionDao().guardar(
                AjustesConduccionEntity(
                    nivelZoom = 1,
                    icono = "OVNI",
                    orientacion = "???",
                    capa = "",
                    relieve = true,
                    tema = "???",
                ),
            )
            val ajustes = repositorio.ajustes.first()
            assertEquals(AjustesConduccion(nivelZoom = 1, relieve = true), ajustes)
        }

    @Test
    fun `el estilo de maniobras por defecto es la placa y se guarda`() =
        runBlocking {
            assertEquals(EstiloManiobras.PLACA, repositorio.ajustes.first().estiloManiobras)
            repositorio.guardar(AjustesConduccion(estiloManiobras = EstiloManiobras.NOTA))
            assertEquals(EstiloManiobras.NOTA, repositorio.ajustes.first().estiloManiobras)
        }

    @Test
    fun `un estilo de maniobras desconocido en disco lee la placa`() =
        runBlocking {
            base.ajustesConduccionDao().guardar(
                AjustesConduccionEntity(
                    nivelZoom = 0,
                    icono = "CASCO",
                    orientacion = "NORTE",
                    capa = "SATELITE",
                    relieve = false,
                    estiloManiobras = "HOLOGRAMA",
                ),
            )
            assertEquals(EstiloManiobras.PLACA, repositorio.ajustes.first().estiloManiobras)
        }

    @Test
    fun `la anticipacion normal y las notas completas son el valor por defecto`() =
        runBlocking {
            val ajustes = repositorio.ajustes.first()
            assertEquals(NivelAnticipacion.NORMAL, ajustes.anticipacion)
            assertEquals(false, ajustes.notasSimplificadas)
        }

    @Test
    fun `la anticipacion y las notas simplificadas se guardan`() =
        runBlocking {
            val ajustes = AjustesConduccion(anticipacion = NivelAnticipacion.MUY_PRONTO, notasSimplificadas = true)
            repositorio.guardar(ajustes)
            assertEquals(ajustes, repositorio.ajustes.first())
        }

    @Test
    fun `una anticipacion desconocida en disco lee la normal`() =
        runBlocking {
            base.ajustesConduccionDao().guardar(
                AjustesConduccionEntity(
                    nivelZoom = 0,
                    icono = "CASCO",
                    orientacion = "NORTE",
                    capa = "SATELITE",
                    relieve = false,
                    anticipacion = "TELEPATICA",
                    notasSimplificadas = true,
                ),
            )
            val ajustes = repositorio.ajustes.first()
            assertEquals(NivelAnticipacion.NORMAL, ajustes.anticipacion)
            assertEquals(true, ajustes.notasSimplificadas)
        }

    @Test
    fun `el copiloto por defecto es completo y sin voz elegida`() =
        runBlocking {
            val ajustes = repositorio.ajustes.first()
            assertEquals(ModoCopiloto.COMPLETO, ajustes.modoCopiloto)
            assertEquals(null, ajustes.voz)
        }

    @Test
    fun `el modo y la voz del copiloto se guardan con sus setters`() =
        runBlocking {
            repositorio.elegirModoCopiloto(ModoCopiloto.SOLO_ALERTAS)
            repositorio.elegirVoz(VozCopiloto.SHARVARD)
            val ajustes = repositorio.ajustes.first()
            assertEquals(ModoCopiloto.SOLO_ALERTAS, ajustes.modoCopiloto)
            assertEquals(VozCopiloto.SHARVARD, ajustes.voz)
            assertEquals(
                AjustesConduccion(modoCopiloto = ModoCopiloto.SOLO_ALERTAS, voz = VozCopiloto.SHARVARD),
                ajustes,
            )
        }

    @Test
    fun `cada combinacion de canales se guarda y se lee tal cual`() =
        runBlocking {
            val modos =
                listOf(
                    ModoCopiloto.SILENCIO,
                    ModoCopiloto.SOLO_NOTAS,
                    ModoCopiloto.ALERTAS_Y_RUTA,
                    ModoCopiloto.COMPLETO,
                )
            for (modo in modos) {
                repositorio.elegirModoCopiloto(modo)
                assertEquals(modo, repositorio.ajustes.first().modoCopiloto)
            }
        }

    @Test
    fun `un modo o una voz desconocidos en disco leen completo y sin voz`() =
        runBlocking {
            base.ajustesConduccionDao().guardar(
                AjustesConduccionEntity(
                    nivelZoom = 0,
                    icono = "CASCO",
                    orientacion = "NORTE",
                    capa = "SATELITE",
                    relieve = false,
                    canalesVoz = "CHARLATAN",
                    voz = "ROBOT",
                ),
            )
            val ajustes = repositorio.ajustes.first()
            assertEquals(ModoCopiloto.COMPLETO, ajustes.modoCopiloto)
            assertEquals(null, ajustes.voz)
        }

    @Test
    fun `los avisos por voz estan encendidos y el habla es normal por defecto y se guardan y se leen`() =
        runBlocking {
            val defecto = repositorio.ajustes.first()
            assertEquals(true, defecto.avisarRadares)
            assertEquals(true, defecto.avisarIncidencias)
            assertEquals(true, defecto.avisarVelocidad)
            assertEquals(VelocidadHabla.NORMAL, defecto.velocidadHabla)

            val cambiados =
                defecto.copy(
                    avisarRadares = false,
                    avisarIncidencias = false,
                    avisarVelocidad = false,
                    velocidadHabla = VelocidadHabla.RAPIDA,
                )
            repositorio.guardar(cambiados)

            assertEquals(cambiados, repositorio.ajustes.first())
            assertEquals(
                false,
                repositorio.ajustes
                    .first()
                    .filtroAvisos.avisarVelocidad,
            )
        }

    @Test
    fun `una velocidad de habla desconocida en disco lee la normal`() =
        runBlocking {
            base.ajustesConduccionDao().guardar(
                AjustesConduccionEntity(
                    nivelZoom = 0,
                    icono = "CASCO",
                    orientacion = "NORTE",
                    capa = "SATELITE",
                    relieve = false,
                    avisarRadares = false,
                    velocidadHabla = "TURBO",
                ),
            )
            val ajustes = repositorio.ajustes.first()
            assertEquals(VelocidadHabla.NORMAL, ajustes.velocidadHabla)
            assertEquals(false, ajustes.avisarRadares)
        }

    @Test
    fun `el trabajo no esta fijado por defecto, se fija y se borra sin tocar la casa`() =
        runBlocking {
            assertEquals(null, repositorio.ajustes.first().trabajo)

            repositorio.fijarCasa(PuntoGeo(39.6, 2.9))
            repositorio.fijarTrabajo(PuntoGeo(39.7, 3.0))
            val ajustes = repositorio.ajustes.first()
            assertEquals(PuntoGeo(39.7, 3.0), ajustes.trabajo)
            assertEquals(PuntoGeo(39.6, 2.9), ajustes.casa)

            repositorio.fijarTrabajo(null)
            assertEquals(null, repositorio.ajustes.first().trabajo)
            assertEquals(PuntoGeo(39.6, 2.9), repositorio.ajustes.first().casa)
        }

    @Test
    fun `un trabajo a medias o fuera de rango en disco se lee como sin trabajo`() =
        runBlocking {
            val dao = base.ajustesConduccionDao()
            val fila = AjustesConduccionEntity(1, 0, "FLECHA", "RUMBO", "VECTORIAL", false)

            dao.guardar(fila.copy(trabajoLat = 39.7))
            assertEquals(null, repositorio.ajustes.first().trabajo)

            dao.guardar(fila.copy(trabajoLat = 39.7, trabajoLon = 300.0))
            assertEquals(null, repositorio.ajustes.first().trabajo)
        }

    @Test
    fun `ocultar y mostrar un aviso se guarda y se lee, sin tocar lo demas`() =
        runBlocking {
            assertEquals(emptySet<TipoAviso>(), repositorio.ajustes.first().tiposAvisoOcultos)

            repositorio.elegirVoz(VozCopiloto.DAVEFX)
            repositorio.fijarAvisoVisible(TipoAviso.STOP, false)
            repositorio.fijarAvisoVisible(TipoAviso.SEMAFORO, false)
            val ocultos = repositorio.ajustes.first()
            assertEquals(setOf(TipoAviso.STOP, TipoAviso.SEMAFORO), ocultos.tiposAvisoOcultos)
            assertEquals(false, ocultos.avisoVisible(TipoAviso.STOP))
            assertEquals(true, ocultos.avisoVisible(TipoAviso.CEDA))
            assertEquals(VozCopiloto.DAVEFX, ocultos.voz)

            repositorio.fijarAvisoVisible(TipoAviso.STOP, true)
            assertEquals(setOf(TipoAviso.SEMAFORO), repositorio.ajustes.first().tiposAvisoOcultos)
        }

    @Test
    fun `los tipos ocultos desconocidos en disco se ignoran`() =
        runBlocking {
            val fila = AjustesConduccionEntity(1, 0, "FLECHA", "RUMBO", "VECTORIAL", false)
            base.ajustesConduccionDao().guardar(fila.copy(tiposAvisoOcultos = "TUNEL,NAVE_ESPACIAL,,STOP"))
            assertEquals(setOf(TipoAviso.TUNEL, TipoAviso.STOP), repositorio.ajustes.first().tiposAvisoOcultos)
        }

    @Test
    fun `las capas de radares e incidencias del mapa se apagan y se leen`() =
        runBlocking {
            val ajustes = repositorio.ajustes.first()
            assertEquals(false, ajustes.ocultarRadaresMapa)
            assertEquals(false, ajustes.ocultarIncidenciasMapa)

            repositorio.guardar(ajustes.copy(ocultarRadaresMapa = true, ocultarIncidenciasMapa = true))
            assertEquals(true, repositorio.ajustes.first().ocultarRadaresMapa)
            assertEquals(true, repositorio.ajustes.first().ocultarIncidenciasMapa)
        }

    @Test
    fun `los setters de capas y de la busqueda cambian solo lo suyo`() =
        runBlocking {
            assertEquals(true, repositorio.ajustes.first().mostrarExploracion)

            repositorio.fijarOcultarRadaresMapa(true)
            repositorio.fijarMostrarExploracion(false)
            val ajustes = repositorio.ajustes.first()
            assertEquals(true, ajustes.ocultarRadaresMapa)
            assertEquals(false, ajustes.ocultarIncidenciasMapa)
            assertEquals(false, ajustes.mostrarExploracion)

            repositorio.fijarOcultarIncidenciasMapa(true)
            repositorio.fijarMostrarExploracion(true)
            val despues = repositorio.ajustes.first()
            assertEquals(true, despues.ocultarRadaresMapa)
            assertEquals(true, despues.ocultarIncidenciasMapa)
            assertEquals(true, despues.mostrarExploracion)
        }

    @Test
    fun `mostrar un aviso con interruptor lo enciende y los hermanos de rasante siguen ocultos`() {
        val apagado = AjustesConduccion(avisarRasantes = false, avisarCruces = false)

        val cruce = apagado.conAvisoVisible(TipoAviso.CRUCE, true)
        assertEquals(true, cruce.avisarCruces)
        assertEquals(true, cruce.avisoVisible(TipoAviso.CRUCE))

        val salto = apagado.conAvisoVisible(TipoAviso.SALTO, true)
        assertEquals(true, salto.avisarRasantes)
        assertEquals(true, salto.avisoVisible(TipoAviso.SALTO))
        assertEquals(false, salto.avisoVisible(TipoAviso.RASANTE))
        assertEquals(false, salto.avisoVisible(TipoAviso.CAMBIO_RASANTE))

        val oculto = AjustesConduccion().conAvisoVisible(TipoAviso.PUENTE, false)
        assertEquals(false, oculto.avisoVisible(TipoAviso.PUENTE))
    }

    @Test
    fun `el tamano del texto de conduccion es Grande por defecto y se guarda y se lee en cada paso`() =
        runBlocking {
            assertEquals(TamanoTextoConduccion.GRANDE, repositorio.ajustes.first().tamanoTexto)
            assertEquals(TamanoTextoConduccion.PREDETERMINADO, AjustesConduccion().tamanoTexto)

            TamanoTextoConduccion.entries.forEach { paso ->
                repositorio.guardar(AjustesConduccion(tamanoTexto = paso))
                assertEquals(paso, repositorio.ajustes.first().tamanoTexto)
                assertEquals(AjustesConduccion(tamanoTexto = paso), repositorio.ajustes.first())
            }
        }

    @Test
    fun `un tamano del texto desconocido, de una copia danada, vale el por defecto`() =
        runBlocking {
            val fila = AjustesConduccionEntity(1, 0, "FLECHA", "RUMBO", "VECTORIAL", false)
            assertEquals("GRANDE", fila.tamanoTextoConduccion)
            assertEquals(TamanoTextoConduccion.GRANDE, fila.aDominio().tamanoTexto)
            assertEquals(
                TamanoTextoConduccion.GRANDE,
                fila.copy(tamanoTextoConduccion = "ENORME").aDominio().tamanoTexto,
            )
            assertEquals(
                TamanoTextoConduccion.NORMAL,
                fila.copy(tamanoTextoConduccion = "NORMAL").aDominio().tamanoTexto,
            )
        }
}
