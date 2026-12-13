package app.trombito.rallycopilot.ui.repeticion

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import app.trombito.rallycopilot.domain.repeticion.CalidadSatelite
import app.trombito.rallycopilot.domain.repeticion.MotivoFalloRepeticion
import app.trombito.rallycopilot.domain.repeticion.PistaMusica
import app.trombito.rallycopilot.domain.repeticion.Preparacion
import app.trombito.rallycopilot.domain.repeticion.ProgresoRepeticion
import app.trombito.rallycopilot.domain.repeticion.RedDisponible
import app.trombito.rallycopilot.domain.repeticion.VideoRepeticion
import app.trombito.rallycopilot.domain.repeticion.ZonaPrivadaGuardada
import app.trombito.rallycopilot.motor.repeticion.DuracionVideo
import app.trombito.rallycopilot.motor.repeticion.FormatoRender
import app.trombito.rallycopilot.motor.repeticion.FormatoVideo
import app.trombito.rallycopilot.motor.repeticion.OpcionesRepeticion
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.ETIQUETA_VOLVER
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.theme.RallyCopilotTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val DENSIDAD = 2.75f
private const val OBJETIVO_MINIMO_DP = 48
private val TEMAS = listOf(true, false)

/**
 * Pantalla «Repetición» a 392 dp y 440 dpi (el móvil de Joan), en tema oscuro y claro: opciones, vista previa que
 * reacciona, «Generar», progreso con «Cancelar», resultado, fallo, aviso de datos móviles y lista de vídeos; sin textos
 * cortados, con objetivos de al menos 48 dp y con nombre para TalkBack.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w392dp-h3000dp-440dpi")
class RepeticionScreenTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()

    private val zonaCasa = ZonaPrivadaGuardada("casa", "Casa", 39.5712, 2.6502, 300, semilla = 1L)
    private val vertical = videoDe(FormatoRender.VERTICAL_9_16, creadoMs = 1_700_000_000_000L)
    private val horizontal = videoDe(FormatoRender.HORIZONTAL_16_9, creadoMs = 1_700_000_100_000L)

    private fun lista(
        megabytes: Int = 0,
        red: RedDisponible = RedDisponible.WIFI,
        calidad: CalidadSatelite = CalidadSatelite.DETALLE_Z18,
    ) = EstadoPreparacion.Lista(Preparacion(megabytes, red, calidad, duracionVideoS = 49))

    private fun estado(
        opciones: OpcionesRepeticion = OpcionesRepeticion(musicaId = PistaMusica.WAR_AROUND_US.id),
        fase: FaseRepeticion = FaseRepeticion.Ajustando,
        preparacion: EstadoPreparacion = lista(),
        videos: List<VideoRepeticion> = emptyList(),
        zonas: List<ZonaPrivadaGuardada> = emptyList(),
    ) = RepeticionUiState(opciones, zonas, emptySet(), preparacion, fase, videos)

    private fun poner(
        estado: RepeticionUiState,
        acciones: AccionesRepeticion = AccionesRepeticion(),
        oscuro: Boolean = true,
    ) = banco.poner { RallyCopilotTheme(darkTheme = oscuro) { RepeticionScreen(estado, acciones) } }

    private fun cuantos(etiqueta: String) = banco.etiquetas(etiqueta).count { it == etiqueta }

    private fun textosDe(etiqueta: String) = banco.textos(banco.conEtiqueta(etiqueta))

    private fun pulsarEn(
        etiqueta: String,
        texto: String,
    ) = banco.pulsar(banco.pulsableConTexto(texto, banco.conEtiqueta(etiqueta)))

    // Opciones y vista previa

    @Test
    fun `enseña todos los grupos de opciones, la vista previa y Generar`() {
        poner(estado(zonas = listOf(zonaCasa)))
        listOf(
            ETIQUETA_REPETICION_PREVIA,
            ETIQUETA_REPETICION_FORMATO,
            ETIQUETA_REPETICION_DURACION,
            ETIQUETA_REPETICION_RECORTE_INICIO,
            ETIQUETA_REPETICION_RECORTE_FIN,
            ETIQUETA_REPETICION_VELOCIDAD,
            ETIQUETA_REPETICION_LOGO,
            ETIQUETA_REPETICION_RELIEVE,
            ETIQUETA_REPETICION_DESTACADOS,
            ETIQUETA_REPETICION_ORBITAS,
            ETIQUETA_REPETICION_MUSICA_PREFIJO + "ninguna",
            ETIQUETA_REPETICION_MUSICA_PREFIJO + "war_around_us",
            ETIQUETA_REPETICION_MUSICA_PREFIJO + "flux_rocker",
            ETIQUETA_REPETICION_MUSICA_PREFIJO + "heroic_charge",
            ETIQUETA_REPETICION_ZONA_PREFIJO + "casa",
            ETIQUETA_REPETICION_EDITAR_ZONAS,
            ETIQUETA_REPETICION_GENERAR,
            ETIQUETA_REPETICION_VIDEOS,
        ).forEach { assertTrue("falta $it", banco.hay(it)) }
    }

    @Test
    fun `los selectores avisan con el valor elegido`() {
        val formatos = mutableListOf<FormatoVideo>()
        val duraciones = mutableListOf<DuracionVideo>()
        val relieves = mutableListOf<Double>()
        val destacados = mutableListOf<Double>()
        poner(
            estado(),
            AccionesRepeticion(
                onFormato = { formatos += it },
                onDuracion = { duraciones += it },
                onExageracion = { relieves += it },
                onIntensidadDestacados = { destacados += it },
            ),
        )
        pulsarEn(ETIQUETA_REPETICION_FORMATO, "Horizontal")
        pulsarEn(ETIQUETA_REPETICION_FORMATO, "Los dos")
        pulsarEn(ETIQUETA_REPETICION_DURACION, "30 s")
        pulsarEn(ETIQUETA_REPETICION_DURACION, "120 s")
        pulsarEn(ETIQUETA_REPETICION_RELIEVE, "×1,5")
        pulsarEn(ETIQUETA_REPETICION_DESTACADOS, "Mucho")
        assertEquals(listOf(FormatoVideo.HORIZONTAL_16_9, FormatoVideo.LOS_DOS), formatos)
        assertEquals(listOf(DuracionVideo.CORTA_30, DuracionVideo.LARGA_120), duraciones)
        assertEquals(listOf(1.5), relieves)
        assertEquals(listOf(2.0), destacados)
    }

    @Test
    fun `los interruptores y la musica avisan`() {
        val velocidad = mutableListOf<Boolean>()
        val logo = mutableListOf<Boolean>()
        val musica = mutableListOf<String?>()
        poner(
            estado(),
            AccionesRepeticion(
                onMostrarVelocidad = { velocidad += it },
                onLogo = { logo += it },
                onMusica = { musica += it },
            ),
        )
        banco.pulsar(banco.conEtiqueta(ETIQUETA_REPETICION_VELOCIDAD))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_REPETICION_LOGO))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_REPETICION_MUSICA_PREFIJO + "ninguna"))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_REPETICION_MUSICA_PREFIJO + "heroic_charge"))
        assertEquals(listOf(false), velocidad)
        assertEquals(listOf(false), logo)
        assertEquals(listOf(null, "heroic_charge"), musica)
    }

    @Test
    fun `cada pista tiene su boton de escuchar de 48 dp que avisa sin elegirla`() {
        val previas = mutableListOf<String>()
        val musica = mutableListOf<String?>()
        TEMAS.forEach { oscuro ->
            previas.clear()
            poner(estado(), AccionesRepeticion(onPrevia = { previas += it }, onMusica = { musica += it }), oscuro)
            PistaMusica.entries.forEach { pista ->
                val boton = banco.conEtiqueta(ETIQUETA_REPETICION_PREVIA_PREFIJO + pista.id)
                assertTrue(banco.esPulsable(boton))
                assertTrue(boton.size.width >= OBJETIVO_MINIMO_DP * DENSIDAD)
                assertTrue(boton.size.height >= OBJETIVO_MINIMO_DP * DENSIDAD)
                assertTrue(banco.descripcion(boton).orEmpty().startsWith("Escuchar "))
            }
            banco.pulsar(banco.conEtiqueta(ETIQUETA_REPETICION_PREVIA_PREFIJO + "flux_rocker"))
            assertEquals(listOf("flux_rocker"), previas)
        }
        assertTrue("escuchar no debe elegir la pista", musica.isEmpty())
    }

    @Test
    fun `la pista que suena enseña parar y las demas siguen con escuchar`() {
        TEMAS.forEach { oscuro ->
            poner(estado().copy(pistaSonando = PistaMusica.HEROIC_CHARGE.id), oscuro = oscuro)
            val suena = banco.conEtiqueta(ETIQUETA_REPETICION_PREVIA_PREFIJO + "heroic_charge")
            val calla = banco.conEtiqueta(ETIQUETA_REPETICION_PREVIA_PREFIJO + "flux_rocker")
            assertTrue(banco.descripcion(suena).orEmpty().startsWith("Parar la música"))
            assertTrue(banco.descripcion(calla).orEmpty().startsWith("Escuchar "))
        }
    }

    @Test
    fun `la vista previa deja de enseñar la velocidad y el logo cuando se apagan`() {
        poner(estado())
        assertTrue(banco.hay(ETIQUETA_REPETICION_PREVIA_VELOCIDAD))
        assertTrue(banco.hay(ETIQUETA_REPETICION_PREVIA_LOGO))
        poner(estado(opciones = OpcionesRepeticion(mostrarVelocidad = false, logo = false)))
        assertFalse(banco.hay(ETIQUETA_REPETICION_PREVIA_VELOCIDAD))
        assertFalse(banco.hay(ETIQUETA_REPETICION_PREVIA_LOGO))
    }

    @Test
    fun `con los dos formatos la vista previa enseña los dos fotogramas`() {
        poner(estado(opciones = OpcionesRepeticion(formato = FormatoVideo.LOS_DOS)))
        assertEquals(2, cuantos(ETIQUETA_REPETICION_PREVIA))
        poner(estado(opciones = OpcionesRepeticion(formato = FormatoVideo.HORIZONTAL_16_9)))
        assertEquals(1, cuantos(ETIQUETA_REPETICION_PREVIA))
    }

    @Test
    fun `la vista previa se anuncia con su formato`() {
        poner(estado())
        val previa = banco.conEtiqueta(ETIQUETA_REPETICION_PREVIA)
        assertEquals("Vista previa del vídeo, formato Vertical", banco.descripcion(previa))
    }

    @Test
    fun `el recorte enseña sin recorte o los metros y la zona se puede dejar visible`() {
        val zonas = mutableListOf<Pair<String, Boolean>>()
        poner(
            estado(opciones = OpcionesRepeticion(recorteInicioM = 300.0), zonas = listOf(zonaCasa)),
            AccionesRepeticion(onZonaActiva = { id, activa -> zonas += id to activa }),
        )
        assertEquals(listOf("300 m"), textosDe(ETIQUETA_REPETICION_RECORTE_INICIO + "-valor"))
        assertEquals(listOf("Sin recorte"), textosDe(ETIQUETA_REPETICION_RECORTE_FIN + "-valor"))
        val chip = banco.conEtiqueta(ETIQUETA_REPETICION_ZONA_PREFIJO + "casa")
        banco.pulsar(chip.children.first { banco.esPulsable(it) })
        assertEquals(listOf("casa" to false), zonas)
    }

    @Test
    fun `sin zonas lo dice y lleva a editarlas en Ajustes`() {
        var editadas = 0
        poner(estado(), AccionesRepeticion(onEditarZonas = { editadas++ }))
        assertTrue(banco.todosLosTextos().contains("Sin zonas privadas"))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_REPETICION_EDITAR_ZONAS))
        assertEquals(1, editadas)
    }

    // Generar y lo que falta

    @Test
    fun `dice lo que falta segun la red y lanza Generar`() {
        var generar = 0
        poner(estado(preparacion = lista(34)), AccionesRepeticion(onGenerar = { generar++ }))
        assertEquals(
            listOf("Faltan 34 MB de satélite · se descargan con Wi-Fi"),
            textosDe(ETIQUETA_REPETICION_PREPARACION),
        )
        banco.pulsar(banco.conEtiqueta(ETIQUETA_REPETICION_GENERAR))
        assertEquals(1, generar)

        poner(estado(preparacion = lista(34, RedDisponible.DATOS_MOVILES)))
        assertEquals(
            listOf("Faltan 34 MB de satélite · estás con datos móviles"),
            textosDe(ETIQUETA_REPETICION_PREPARACION),
        )
        poner(estado(preparacion = lista(0, RedDisponible.DATOS_MOVILES)))
        assertEquals(listOf("No falta nada: se genera sin descargar"), textosDe(ETIQUETA_REPETICION_PREPARACION))
        poner(estado(preparacion = lista(34, RedDisponible.SIN_RED, CalidadSatelite.BAJA_Z16)))
        assertEquals(listOf("Sin red · el satélite saldrá borroso de cerca"), textosDe(ETIQUETA_REPETICION_PREPARACION))
        poner(estado(preparacion = EstadoPreparacion.Calculando))
        assertEquals(listOf("Calculando lo que falta…"), textosDe(ETIQUETA_REPETICION_PREPARACION))
        poner(estado(preparacion = EstadoPreparacion.Error))
        assertEquals(listOf("No se pudo calcular lo que falta"), textosDe(ETIQUETA_REPETICION_PREPARACION))
    }

    @Test
    fun `con datos moviles el aviso ofrece descargar o generar sin descargar`() {
        val respuestas = mutableListOf<Boolean>()
        poner(
            estado(fase = FaseRepeticion.ConfirmandoDatos(34)),
            AccionesRepeticion(onConfirmarDatos = { respuestas += it }),
        )
        assertTrue(banco.todosLosTextos().contains("Faltan 34 MB de satélite. ¿Los descargo con datos móviles?"))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_REPETICION_MOVIL_DESCARGAR))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_REPETICION_MOVIL_SIN_DESCARGAR))
        assertEquals(listOf(true, false), respuestas)
    }

    // Progreso

    @Test
    fun `mientras genera enseña el progreso con Cancelar y esconde las opciones y Generar`() {
        var cancelar = 0
        val fase = FaseRepeticion.Generando(ProgresoRepeticion.Renderizando(43, FormatoRender.VERTICAL_9_16))
        poner(estado(fase = fase), AccionesRepeticion(onCancelar = { cancelar++ }))
        assertEquals(listOf("Generando vídeo · 43 %"), textosDe(ETIQUETA_REPETICION_PROGRESO_TEXTO))
        assertFalse(banco.hay(ETIQUETA_REPETICION_GENERAR))
        assertFalse(banco.hay(ETIQUETA_REPETICION_FORMATO))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_REPETICION_CANCELAR))
        assertEquals(1, cancelar)
    }

    @Test
    fun `el progreso distingue la descarga y los dos videos`() {
        poner(estado(fase = FaseRepeticion.Generando(ProgresoRepeticion.Descargando(40, 12))))
        assertEquals(listOf("Descargando satélite · 40 %"), textosDe(ETIQUETA_REPETICION_PROGRESO_TEXTO))
        assertTrue(banco.todosLosTextos().contains("Faltan 12 MB"))
        val segundo = ProgresoRepeticion.Renderizando(80, FormatoRender.HORIZONTAL_16_9, 2, 2)
        poner(estado(fase = FaseRepeticion.Generando(segundo)))
        assertEquals(listOf("Vídeo 2 de 2 · 80 %"), textosDe(ETIQUETA_REPETICION_PROGRESO_TEXTO))
        poner(estado(fase = FaseRepeticion.Generando(ProgresoRepeticion.Preparando)))
        assertEquals(listOf("Preparando…"), textosDe(ETIQUETA_REPETICION_PROGRESO_TEXTO))
    }

    @Test
    fun `el panel de repeticion lista tras terminar permite generar otra`() {
        var otra = 0
        poner(
            estado(fase = FaseRepeticion.Terminada(listOf(vertical.ruta)), videos = listOf(vertical)),
            AccionesRepeticion(onVolverAOpciones = { otra++ }),
        )
        assertTrue(banco.hay(ETIQUETA_REPETICION_LISTO))
        pulsarEn(ETIQUETA_REPETICION_LISTO_OTRA, "Generar otra")
        assertEquals(1, otra)
    }

    @Test
    fun `un fallo dice el motivo y vuelve a las opciones`() {
        var volver = 0
        poner(
            estado(fase = FaseRepeticion.Fallida(MotivoFalloRepeticion.CODIFICADOR)),
            AccionesRepeticion(onVolverAOpciones = { volver++ }),
        )
        assertTrue(banco.todosLosTextos().contains("Falló el codificador de vídeo del móvil."))
        pulsarEn(ETIQUETA_REPETICION_FALLO_VOLVER, "Volver a las opciones")
        assertEquals(1, volver)
    }

    // Videos

    @Test
    fun `sin videos lo dice y con videos cada uno tiene reproducir, galeria, compartir y borrar`() {
        poner(estado())
        assertTrue(banco.hay(ETIQUETA_REPETICION_VIDEOS_VACIO))

        val reproducidos = mutableListOf<VideoRepeticion>()
        val guardados = mutableListOf<VideoRepeticion>()
        val compartidos = mutableListOf<VideoRepeticion>()
        val borrados = mutableListOf<VideoRepeticion>()
        poner(
            estado(videos = listOf(horizontal, vertical)),
            AccionesRepeticion(
                onReproducir = { reproducidos += it },
                onGuardarEnGaleria = { guardados += it },
                onCompartir = { compartidos += it },
                onBorrar = { borrados += it },
            ),
        )
        assertFalse(banco.hay(ETIQUETA_REPETICION_VIDEOS_VACIO))
        val nombre = vertical.nombreArchivo
        banco.pulsar(banco.conEtiqueta(ETIQUETA_REPETICION_REPRODUCIR_PREFIJO + nombre))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_REPETICION_GALERIA_PREFIJO + nombre))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_REPETICION_COMPARTIR_PREFIJO + nombre))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_REPETICION_BORRAR_PREFIJO + nombre))
        assertTrue("borrar no puede ser de un toque", borrados.isEmpty())
        banco.pulsar(banco.conEtiqueta(ETIQUETA_REPETICION_BORRAR_CONFIRMAR))
        assertEquals(listOf(vertical), reproducidos)
        assertEquals(listOf(vertical), guardados)
        assertEquals(listOf(vertical), compartidos)
        assertEquals(listOf(vertical), borrados)
        assertTrue(banco.todosLosTextos().any { it.startsWith("Vertical · 23 MB") })
        assertTrue(banco.todosLosTextos().any { it.startsWith("Horizontal · 23 MB") })
    }

    @Test
    fun `borrar pide confirmacion y conservar no borra nada`() {
        val borrados = mutableListOf<VideoRepeticion>()
        poner(estado(videos = listOf(vertical)), AccionesRepeticion(onBorrar = { borrados += it }))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_REPETICION_BORRAR_PREFIJO + vertical.nombreArchivo))
        assertTrue(banco.todosLosTextos().contains("¿Borrar este vídeo?"))
        assertTrue(banco.textosCortados().isEmpty())
        banco.pulsar(banco.conEtiqueta(ETIQUETA_REPETICION_BORRAR_CONSERVAR))
        assertTrue(borrados.isEmpty())
        assertFalse(banco.todosLosTextos().contains("¿Borrar este vídeo?"))
    }

    @Test
    fun `sin galeria en este Android no sale el boton de guardar y si compartir`() {
        poner(estado(videos = listOf(vertical)).copy(galeriaDisponible = false))
        assertFalse(banco.hay(ETIQUETA_REPETICION_GALERIA_PREFIJO + vertical.nombreArchivo))
        assertTrue(banco.hay(ETIQUETA_REPETICION_COMPARTIR_PREFIJO + vertical.nombreArchivo))
    }

    @Test
    fun `con el generador no disponible lo dice claro y Generar esta apagado`() {
        val noDisponible =
            EstadoPreparacion.Lista(
                Preparacion(0, RedDisponible.SIN_RED, CalidadSatelite.SIN_SATELITE, disponible = false),
            )
        var generar = 0
        TEMAS.forEach { oscuro ->
            poner(estado(preparacion = noDisponible), AccionesRepeticion(onGenerar = { generar++ }), oscuro)
            assertEquals(
                listOf("La repetición en vídeo aún no está disponible en esta versión"),
                textosDe(ETIQUETA_REPETICION_PREPARACION),
            )
            assertFalse(banco.estaHabilitado(banco.conEtiqueta(ETIQUETA_REPETICION_GENERAR)))
            assertTrue("texto cortado: ${banco.textosCortados()}", banco.textosCortados().isEmpty())
        }
        assertEquals(0, generar)
    }

    @Test
    fun `Generar espera a saber lo que falta`() {
        poner(estado(preparacion = EstadoPreparacion.Calculando))
        assertFalse(banco.estaHabilitado(banco.conEtiqueta(ETIQUETA_REPETICION_GENERAR)))
        poner(estado(preparacion = lista(10)))
        assertTrue(banco.estaHabilitado(banco.conEtiqueta(ETIQUETA_REPETICION_GENERAR)))
    }

    // Recorte contra el viaje

    @Test
    fun `en un viaje corto el recorte lo explica y el deslizador no deja quitarlo todo`() {
        poner(estado(OpcionesRepeticion(recorteInicioM = 300.0)).copy(longitudViajeM = 1_000.0))
        assertEquals(
            listOf("Viaje corto: entre inicio y final se pueden quitar 800 m como máximo"),
            textosDe(ETIQUETA_REPETICION_RECORTE_LIMITE),
        )
        assertTrue(banco.estaHabilitado(banco.conEtiqueta(ETIQUETA_REPETICION_RECORTE_FIN)))
        poner(estado(OpcionesRepeticion(recorteInicioM = 800.0)).copy(longitudViajeM = 1_000.0))
        assertFalse(banco.estaHabilitado(banco.conEtiqueta(ETIQUETA_REPETICION_RECORTE_FIN)))
        poner(estado().copy(longitudViajeM = 30_000.0))
        assertFalse(banco.hay(ETIQUETA_REPETICION_RECORTE_LIMITE))
        comprobarA440(estado(OpcionesRepeticion(recorteInicioM = 300.0)).copy(longitudViajeM = 1_000.0))
        comprobarA440(estado().copy(longitudViajeM = 150.0))
    }

    // Salir con la generación en marcha

    private val generandoRender =
        FaseRepeticion.Generando(ProgresoRepeticion.Renderizando(43, FormatoRender.VERTICAL_9_16))

    @Test
    fun `atras mientras genera pregunta antes de cancelar y seguir no cancela`() {
        var cancelar = 0
        var salidas = 0
        TEMAS.forEach { oscuro ->
            poner(
                estado(fase = generandoRender),
                AccionesRepeticion(onCancelar = { cancelar++ }, onVolver = { salidas++ }),
                oscuro,
            )
            assertTrue("el atrás debe estar capturado", banco.hayAtrasCapturado())
            banco.pulsar(banco.conEtiqueta(ETIQUETA_VOLVER))
            assertTrue(banco.todosLosTextos().contains("¿Cancelar la repetición?"))
            assertTrue("texto cortado: ${banco.textosCortados()}", banco.textosCortados().isEmpty())
            assertEquals(0, salidas)
            banco.pulsar(banco.conEtiqueta(ETIQUETA_REPETICION_SALIR_SEGUIR))
            assertEquals(0, cancelar)
            assertEquals(0, salidas)
            assertFalse(banco.todosLosTextos().contains("¿Cancelar la repetición?"))
        }
    }

    @Test
    fun `confirmar la salida cancela la generacion y sale`() {
        val orden = mutableListOf<String>()
        poner(
            estado(fase = generandoRender),
            AccionesRepeticion(onCancelar = { orden += "cancelar" }, onVolver = { orden += "volver" }),
        )
        banco.pulsar(banco.conEtiqueta(ETIQUETA_VOLVER))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_REPETICION_SALIR_CONFIRMAR))
        assertEquals(listOf("cancelar", "volver"), orden)
    }

    @Test
    fun `sin generar el atras no se captura y volver sale directo`() {
        poner(estado())
        assertFalse(banco.hayAtrasCapturado())
    }

    @Test
    fun `volver llama a la salida`() {
        var salidas = 0
        poner(estado(), AccionesRepeticion(onVolver = { salidas++ }))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_VOLVER))
        assertEquals(1, salidas)
    }

    // 440 dpi, tema claro y oscuro

    private fun comprobarA440(estado: RepeticionUiState) {
        TEMAS.forEach { oscuro ->
            poner(estado, oscuro = oscuro)
            val cortados = banco.textosCortados()
            assertTrue("texto cortado (oscuro=$oscuro): $cortados", cortados.isEmpty())
            val sinNombre = banco.pulsablesSinNombre()
            assertTrue("sin nombre (oscuro=$oscuro): $sinNombre", sinNombre.isEmpty())
            val pequenos =
                banco.nodos().filter { banco.esPulsable(it) && it.size.height < OBJETIVO_MINIMO_DP * DENSIDAD - 1f }
            assertTrue(
                "objetivos menores de 48 dp (oscuro=$oscuro): ${pequenos.map { banco.textos(it) }}",
                pequenos.isEmpty(),
            )
        }
    }

    @Test
    fun `a 440 dpi las opciones no cortan texto en tema oscuro ni claro`() {
        comprobarA440(estado(preparacion = lista(34), zonas = listOf(zonaCasa), videos = listOf(horizontal, vertical)))
    }

    @Test
    fun `a 440 dpi no se corta nada con los dos formatos y datos moviles ni sin red`() {
        val dos = OpcionesRepeticion(formato = FormatoVideo.LOS_DOS, duracion = DuracionVideo.LARGA_120)
        comprobarA440(estado(opciones = dos, preparacion = lista(120, RedDisponible.DATOS_MOVILES)))
        val sinRed = lista(120, RedDisponible.SIN_RED, CalidadSatelite.SIN_SATELITE)
        comprobarA440(estado(opciones = dos, preparacion = sinRed))
    }

    @Test
    fun `a 440 dpi el progreso, el resultado y el fallo no cortan texto`() {
        comprobarA440(estado(fase = FaseRepeticion.Generando(ProgresoRepeticion.Descargando(40, 12))))
        val render = ProgresoRepeticion.Renderizando(80, FormatoRender.VERTICAL_9_16, 1, 2)
        comprobarA440(estado(fase = FaseRepeticion.Generando(render)))
        comprobarA440(estado(fase = FaseRepeticion.Terminada(listOf(vertical.ruta)), videos = listOf(vertical)))
        MotivoFalloRepeticion.entries.forEach {
            comprobarA440(estado(fase = FaseRepeticion.Fallida(it)))
        }
    }

    @Test
    fun `a 440 dpi el aviso de datos moviles no corta texto`() {
        val movil = lista(1_234, RedDisponible.DATOS_MOVILES)
        comprobarA440(estado(fase = FaseRepeticion.ConfirmandoDatos(1_234), preparacion = movil))
    }

    @Test
    fun `el boton Repeticion es una claqueta con nombre y avisa al tocarlo`() {
        var abierta = 0
        TEMAS.forEach { oscuro ->
            banco.poner { RallyCopilotTheme(darkTheme = oscuro) { BotonRepeticion(onClick = { abierta++ }) } }
            val boton = banco.conEtiqueta(ETIQUETA_REPETICION_BOTON)
            assertEquals("Crear la repetición en vídeo de este viaje", banco.descripcion(boton))
            assertTrue(boton.size.height >= OBJETIVO_MINIMO_DP * DENSIDAD - 1f)
            banco.pulsar(boton.children.firstOrNull { banco.esPulsable(it) } ?: boton)
        }
        assertEquals(2, abierta)
    }
}
