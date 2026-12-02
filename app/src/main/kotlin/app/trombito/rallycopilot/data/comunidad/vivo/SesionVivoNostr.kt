package app.trombito.rallycopilot.data.comunidad.vivo

import android.os.SystemClock
import android.util.Log
import app.trombito.rallycopilot.data.comunidad.nostr.AbridorRelay
import app.trombito.rallycopilot.data.comunidad.nostr.EnlaceRelay
import app.trombito.rallycopilot.data.comunidad.nostr.FuenteRelays
import app.trombito.rallycopilot.domain.comunidad.AvisoSesion
import app.trombito.rallycopilot.domain.comunidad.CocheVivo
import app.trombito.rallycopilot.domain.comunidad.Convocatoria
import app.trombito.rallycopilot.domain.comunidad.EstadoComunidad
import app.trombito.rallycopilot.domain.comunidad.EstadoSesion
import app.trombito.rallycopilot.domain.comunidad.Grupo
import app.trombito.rallycopilot.domain.comunidad.Miembro
import app.trombito.rallycopilot.domain.comunidad.RepositorioComunidad
import app.trombito.rallycopilot.domain.comunidad.SesionVivo
import app.trombito.rallycopilot.domain.diagnostico.RegistroDiagnostico
import app.trombito.rallycopilot.domain.navegacion.EstadoNavegacion
import app.trombito.rallycopilot.domain.ubicacion.FuenteUbicacion
import app.trombito.rallycopilot.domain.ubicacion.PosicionEstimada
import app.trombito.rallycopilot.motor.comunidad.PaletaMiembros
import app.trombito.rallycopilot.motor.comunidad.nostr.EventoNostr
import app.trombito.rallycopilot.motor.comunidad.nostr.FiltroNostr
import app.trombito.rallycopilot.motor.comunidad.nostr.MensajeCliente
import app.trombito.rallycopilot.motor.comunidad.nostr.MensajeRelay
import app.trombito.rallycopilot.motor.comunidad.nostr.NostrDeGrupo
import app.trombito.rallycopilot.motor.comunidad.nostr.NostrInvalido
import app.trombito.rallycopilot.motor.comunidad.vivo.AvisosFila
import app.trombito.rallycopilot.motor.comunidad.vivo.CeldaParcial
import app.trombito.rallycopilot.motor.comunidad.vivo.CifradoVivo
import app.trombito.rallycopilot.motor.comunidad.vivo.EstadoCoches
import app.trombito.rallycopilot.motor.comunidad.vivo.Fin
import app.trombito.rallycopilot.motor.comunidad.vivo.MensajeVivo
import app.trombito.rallycopilot.motor.comunidad.vivo.MensajeVivoInvalido
import app.trombito.rallycopilot.motor.comunidad.vivo.Orden
import app.trombito.rallycopilot.motor.comunidad.vivo.PosicionCompartida
import app.trombito.rallycopilot.motor.comunidad.vivo.RitmoEnvio
import app.trombito.rallycopilot.motor.comunidad.vivo.Union
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.velocidad.kmh
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.math.roundToInt
import app.trombito.rallycopilot.motor.comunidad.vivo.Convocatoria as ConvocatoriaVivo

/** Tiempos de la sesión en vivo; las pruebas los acortan. */
data class TiemposVivo(
    /** Tras empezar, la conducción tiene este margen para estar activa; después, si acaba, termina la salida. */
    val graciaNavegacionMs: Long = 20_000,
    /** Cada cuánto se recalcula el estado (estimaciones y «hace N s») y se poda lo caducado. */
    val refrescoMs: Long = 1_000,
    /** El líder repite la convocatoria para quien abre la app más tarde. */
    val reconvocarMs: Long = 30_000,
    /** Una convocatoria que no se repite en este tiempo se da por acabada. */
    val vigenciaConvocatoriaMs: Long = 90_000,
    val reconexionBaseMs: Long = 1_000,
    val reconexionMaxMs: Long = 30_000,
    val plazoEnvioMs: Long = 2_000,
)

/**
 * La sesión en vivo de un grupo sobre Nostr (H40): de 2 a 4 coches que se ven mientras conducen, sin servidor propio.
 *
 * - **Transporte**: eventos efímeros `kind` 21777 en los dos primeros relays de la lista, con `content` = el
 *   [MensajeVivo] cifrado con la clave del grupo ([CifradoVivo]), firmados con la identidad Nostr derivada del grupo
 *   ([NostrDeGrupo]) y etiqueta `t` = HMAC(clave del grupo, "vivo"): quien no tiene la clave no puede ni encontrarlos
 *   ni leerlos. `created_at` es la hora (del sistema) de la fijación de GPS de la posición, para que `strfry` (que
 *   rechaza efímeros con más de 60 s de desfase) los acepte.
 * - **Conexión**: persistente, con reconexión y backoff, solo mientras hay una salida en marcha o alguien recoge
 *   [convocatorias] (la interfaz lo hace mientras la app está visible); si no, no hay ninguna conexión abierta.
 * - **Posición propia**: del flujo de ubicación compartido, publicada con el [RitmoEnvio]; con ruta, el progreso se
 * mide sobre la ruta del líder ([ProgresoEnRuta]); con una celda de la rejilla en curso ([celdaEnCurso]), su id y el
 * tiempo parcial (los demás lo usan para su puesto en vivo). La salida termina al terminar quien la convocó, con
 * [terminar] o al acabar la conducción de este móvil.
 * - Solo con las normas aceptadas. Los mensajes en vivo no se guardan en ningún sitio y el registro de diagnóstico
 *   solo lleva contadores.
 *
 * El `autor` de un mensaje en vivo no va firmado: la confianza es la del grupo (todos comparten la clave).
 */
@Suppress("TooManyFunctions", "LongParameterList") // máquina de estados de la sesión con sus colaboradores inyectables
class SesionVivoNostr(
    private val repositorio: RepositorioComunidad,
    private val ubicacion: FuenteUbicacion,
    private val estadoNavegacion: () -> StateFlow<EstadoNavegacion>,
    private val relays: FuenteRelays,
    private val abridor: AbridorRelay,
    private val registro: RegistroDiagnostico,
    private val ambito: CoroutineScope,
    private val tiempos: TiemposVivo = TiemposVivo(),
    private val ahoraMs: () -> Long = System::currentTimeMillis,
    private val monotonicoMs: () -> Long = SystemClock::elapsedRealtime,
    private val azar: (Int) -> ByteArray = { ByteArray(it).also(SecureRandom()::nextBytes) },
    private val celdaEnCurso: () -> CeldaParcial? = { null },
) : SesionVivo {
    private class GrupoVivo(
        val grupo: Grupo,
    ) {
        private val clave = grupo.invitacion.clave
        val nostr = NostrDeGrupo(clave)
        val cifrado = CifradoVivo(clave)
    }

    private class Salida(
        val grupo: GrupoVivo,
        val id: String,
        val lider: Miembro,
        val yo: Miembro,
        val ruta: String?,
        ahoraMs: () -> Long,
    ) {
        val coches = EstadoCoches(ahoraMs, lider.autor, ruta)
        val avisos = AvisosFila(ahoraMs, lider.autor)
        val ritmo = RitmoEnvio()
        val progreso = ProgresoEnRuta.desde(ruta)
        var ultimoRumbo = 0.0
        var tarea: Job? = null
    }

    private class Pendiente(
        val convocatoria: Convocatoria,
        val ruta: String?,
        var vistaMs: Long,
    )

    private val cerrojo = Mutex()
    private var salida: Salida? = null
    private val convocadas = LinkedHashMap<String, Pendiente>()
    private val vistos = LinkedHashSet<String>()

    /** Salidas ya terminadas: una convocatoria repetida que llega tarde (otro relay) no las resucita. */
    private val terminadas = LinkedHashSet<String>()
    private val conexiones = ConcurrentHashMap<String, EnlaceRelay>()
    private val conectados = MutableStateFlow(0)

    @Volatile private var gruposActuales: List<Grupo> = emptyList()

    @Volatile private var yoActual: Miembro? = null

    @Volatile private var porClave: Map<String, GrupoVivo> = emptyMap()
    private val enviados = AtomicInteger()
    private val recibidos = AtomicInteger()
    private val rechazados = AtomicInteger()
    private val reconexiones = AtomicInteger()

    private val _estado = MutableStateFlow<EstadoSesion>(EstadoSesion.Inactiva)
    override val estado: StateFlow<EstadoSesion> = _estado.asStateFlow()

    private val _convocatorias = MutableStateFlow<List<Convocatoria>>(emptyList())
    override val convocatorias: StateFlow<List<Convocatoria>> = _convocatorias.asStateFlow()

    init {
        ambito.launch { supervisar() }
    }

    /**
     * Mantiene las conexiones mientras haya salida o alguien recoja las convocatorias, con las normas aceptadas y algún
     * grupo; se reinicia al cambiar el conjunto de grupos. Sin eso, ninguna conexión y la salida en curso se acaba.
     */
    private suspend fun supervisar() {
        combine(
            _estado.map { it is EstadoSesion.Activa }.distinctUntilChanged(),
            _convocatorias.subscriptionCount.map { it > 0 }.distinctUntilChanged(),
            repositorio.estado.onEach { yoActual = it.yo },
            repositorio.grupos.catch { emit(emptyList()) }.onEach { gruposActuales = it },
        ) { activa, oyendo, comunidad, grupos ->
            idsAEscuchar(activa || oyendo, comunidad, grupos)
        }.distinctUntilChanged().collectLatest { ids ->
            val actual = salida
            if (actual != null && (ids == null || actual.grupo.grupo.id !in ids)) finalizar(actual)
            if (ids != null) escuchar(ids)
        }
    }

    // --- Acciones de la interfaz ---------------------------------------------------------------------------------

    override suspend fun convocar(
        grupoId: String,
        rutaPolyline: String?,
    ) {
        val (yo, grupo) = requisitos(grupoId)
        val ruta = rutaPolyline?.let(RutaConvocatoria::comprimir)
        cerrojo.withLock {
            if (salida != null) return
            empezar(Salida(grupo, azar(ID_BYTES).joinToString("") { "%02x".format(it) }, yo, yo, ruta, ahoraMs))
        }
    }

    override suspend fun unirse(convocatoria: Convocatoria) {
        val (yo, grupo) = requisitos(convocatoria.grupoId)
        cerrojo.withLock {
            val pendiente = convocadas[convocatoria.sesionId] ?: return
            if (salida != null) return
            empezar(Salida(grupo, convocatoria.sesionId, convocatoria.lider, yo, pendiente.ruta, ahoraMs))
        }
    }

    override suspend fun reordenar(autoresEnOrden: List<String>) {
        val actual = salida ?: return
        val autores = autoresEnOrden.distinct()
        if (autores.isEmpty()) return
        cerrojo.withLock { actual.coches.fijarOrden(autores) }
        publicar(actual.grupo, Orden(actual.id, autores), ahoraMs() / MS_POR_S)
        refrescar()
    }

    override suspend fun terminar() {
        val actual = salida ?: return
        publicar(actual.grupo, Fin(actual.id, actual.yo.autor), ahoraMs() / MS_POR_S)
        finalizar(actual)
    }

    private suspend fun requisitos(grupoId: String): Pair<Miembro, GrupoVivo> {
        val comunidad = repositorio.estado.first()
        check(comunidad.normasAceptadas) { "Acepta las normas de los grupos antes de salir juntos." }
        val yo = checkNotNull(comunidad.yo) { "Falta tu identidad de grupo." }
        val grupo = repositorio.grupos.first().firstOrNull { it.id == grupoId }
        return yo to GrupoVivo(checkNotNull(grupo) { "No perteneces a ese grupo." })
    }

    /** Con el cerrojo tomado. */
    private fun empezar(nueva: Salida) {
        salida = nueva
        convocadas.remove(nueva.id)
        enviados.set(0)
        recibidos.set(0)
        rechazados.set(0)
        reconexiones.set(0)
        _convocatorias.value = convocadas.values.map { it.convocatoria }
        _estado.value = construirEstado(nueva)
        nueva.tarea = ambito.launch { correr(nueva) }
    }

    private suspend fun finalizar(actual: Salida) {
        val eraLaActual =
            cerrojo.withLock {
                if (salida !== actual) {
                    false
                } else {
                    salida = null
                    _estado.value = EstadoSesion.Inactiva
                    true
                }
            }
        if (!eraLaActual) return
        registro.info(
            ETIQUETA,
            "Diagnostico vivo enviados=${enviados.get()} recibidos=${recibidos.get()} " +
                "rechazados=${rechazados.get()} reconexiones=${reconexiones.get()}",
        )
        actual.tarea?.cancel()
    }

    // --- La salida en marcha -------------------------------------------------------------------------------------

    private suspend fun correr(actual: Salida) =
        coroutineScope {
            launch { anunciar(actual) }
            launch { vigilarConduccion() }
            launch { ubicacion.posiciones().collect { alLlegarPosicion(actual, it) } }
        }

    /** En cuanto hay conexión, me uno; el líder, además, repite la convocatoria para quien abra la app después. */
    private suspend fun anunciar(actual: Salida) {
        conectados.first { it > 0 }
        publicar(actual.grupo, Union(actual.id, actual.yo.autor), ahoraMs() / MS_POR_S)
        if (actual.lider.autor != actual.yo.autor) return
        while (true) {
            val convocatoria = ConvocatoriaVivo(actual.id, actual.grupo.grupo.id, actual.lider.autor, actual.ruta)
            publicar(actual.grupo, convocatoria, ahoraMs() / MS_POR_S)
            delay(tiempos.reconvocarMs)
        }
    }

    /** Al acabar la conducción de este móvil (pasada la gracia inicial) la salida termina sola. */
    private suspend fun vigilarConduccion() {
        delay(tiempos.graciaNavegacionMs)
        estadoNavegacion().first { it is EstadoNavegacion.Inactiva }
        ambito.launch { terminar() }
    }

    private suspend fun alLlegarPosicion(
        actual: Salida,
        posicion: PosicionEstimada,
    ) {
        if (!posicion.precisa) return
        val ahora = ahoraMs()
        val fijacion = posicion.cruda
        val instanteFijacion = ahora - (monotonicoMs() - fijacion.tiempoMs).coerceAtLeast(0L)
        val rumboBruto = posicion.rumboGrados ?: actual.ultimoRumbo
        actual.ultimoRumbo = rumboBruto
        val rumbo = (((rumboBruto % VUELTA) + VUELTA) % VUELTA).roundToInt() % VUELTA.toInt()
        val velocidad = kmh(posicion.velocidadMs ?: 0.0)
        val compartida =
            PosicionCompartida(
                autor = actual.yo.autor,
                tMs = instanteFijacion,
                lat = fijacion.punto.lat,
                lon = fijacion.punto.lon,
                rumboGrados = rumbo,
                kmh = velocidad,
                progresoM = actual.progreso?.progreso(fijacion.punto),
                celdaActual = celdaEnCurso(),
            )
        cerrojo.withLock { actual.coches.recibir(compartida, ahora) }
        if (actual.ritmo.debePublicar(ahora, rumbo.toDouble(), velocidad.toDouble())) {
            publicar(actual.grupo, compartida, instanteFijacion / MS_POR_S)
        }
    }

    private suspend fun publicar(
        grupo: GrupoVivo,
        mensaje: MensajeVivo,
        creadoEnS: Long,
    ) {
        val evento = grupo.nostr.eventoVivo(grupo.cifrado.cifrar(mensaje), creadoEnS)
        val texto = MensajeCliente.Publicar(evento).json()
        coroutineScope {
            conexiones.values
                .toList()
                .map { enlace ->
                    async {
                        val hecho =
                            try {
                                withTimeoutOrNull(tiempos.plazoEnvioMs) { enlace.enviar(texto).let { true } } ?: false
                            } catch (_: IOException) {
                                false
                            }
                        if (hecho) enviados.incrementAndGet()
                    }
                }.awaitAll()
        }
    }

    // --- Estado --------------------------------------------------------------------------------------------------

    private suspend fun refrescar() {
        cerrojo.withLock {
            podarConvocatorias()
            salida?.let { _estado.value = construirEstado(it) }
        }
    }

    /** Con el cerrojo tomado. */
    private fun construirEstado(actual: Salida): EstadoSesion.Activa {
        val todos = actual.coches.coches()
        val aviso = actual.avisos.evaluar(todos)?.let { AvisoSesion.valueOf(it.name) }
        val grupo = gruposActuales.firstOrNull { it.id == actual.grupo.grupo.id } ?: actual.grupo.grupo
        val otros =
            todos
                .filter { it.autor != actual.yo.autor }
                .map { c ->
                    CocheVivo(
                        miembro = miembroDe(grupo, c.autor),
                        posicion = PuntoGeo(c.posicion.lat, c.posicion.lon),
                        rumboGrados = c.rumboGrados.toFloat(),
                        kmh = c.kmh.toFloat(),
                        edadMs = c.edadMs,
                        estimada = c.estimada,
                        congelada = c.congelada,
                        orden = c.orden,
                        intervaloMs = c.intervaloMs,
                    )
                }
        return EstadoSesion.Activa(
            sesionId = actual.id,
            grupo = grupo,
            lider = actual.lider,
            yo = actual.yo,
            coches = otros,
            rutaPolyline = actual.ruta,
            aviso = aviso,
            sinConexion = conectados.value == 0,
        )
    }

    private fun miembroDe(
        grupo: Grupo,
        autor: String,
    ): Miembro =
        grupo.miembros.firstOrNull { it.autor == autor }
            ?: Miembro(autor, autor.take(SEUDONIMO_SUPLENTE), colorSuplente(autor))

    private fun colorSuplente(autor: String): Int = runCatching { PaletaMiembros.colorDe(autor) }.getOrDefault(GRIS)

    /** Con el cerrojo tomado. */
    private fun podarConvocatorias() {
        val ahora = ahoraMs()
        convocadas.values.removeAll { ahora - it.vistaMs > tiempos.vigenciaConvocatoriaMs }
        _convocatorias.value = convocadas.values.map { it.convocatoria }.sortedBy { it.recibidaEnMs }
    }

    // --- Conexiones ----------------------------------------------------------------------------------------------

    private suspend fun escuchar(ids: Set<String>) {
        val grupos = gruposActuales.filter { it.id in ids }.map { GrupoVivo(it) }
        porClave = grupos.associateBy { it.nostr.clavePublica }
        val urls = relays.urls().take(MAX_RELAYS)
        coroutineScope {
            urls.forEach { url -> launch { mantener(url, grupos) } }
            launch {
                while (true) {
                    delay(tiempos.refrescoMs)
                    refrescar()
                }
            }
        }
    }

    /** Los grupos a escuchar (sus ids) o null si no toca: sin salida ni quien oiga, sin normas o sin grupos. */
    private fun idsAEscuchar(
        hayInteres: Boolean,
        comunidad: EstadoComunidad,
        grupos: List<Grupo>,
    ): Set<String>? =
        if (hayInteres && comunidad.normasAceptadas && grupos.isNotEmpty()) grupos.map { it.id }.toSet() else null

    private suspend fun mantener(
        url: String,
        grupos: List<GrupoVivo>,
    ) {
        var intento = 0
        while (true) {
            try {
                escuchar(url, grupos) { intento = 0 }
            } catch (e: IOException) {
                Log.i(ETIQUETA, "Relay del vivo sin conexión: ${e.javaClass.simpleName}")
            }
            reconexiones.incrementAndGet()
            delay(minOf(tiempos.reconexionMaxMs, tiempos.reconexionBaseMs shl minOf(intento, MAX_DESPLAZAMIENTO)))
            intento++
        }
    }

    /** Una conexión: abre, suscribe ([alSuscribir] avisa de que ya hay sesión) y lee hasta que el relay cierre. */
    private suspend fun escuchar(
        url: String,
        grupos: List<GrupoVivo>,
        alSuscribir: () -> Unit,
    ) {
        val enlace = abridor.abrir(url)
        try {
            conexiones[url] = enlace
            conectados.value = conexiones.size
            enlace.enviar(MensajeCliente.Suscribir(SUSCRIPCION, listOf(filtro(grupos))).json())
            alSuscribir()
            while (true) alRecibirTexto(enlace.recibir() ?: break)
        } finally {
            conexiones.remove(url, enlace)
            conectados.value = conexiones.size
            enlace.cerrar()
        }
    }

    private fun filtro(grupos: List<GrupoVivo>) =
        FiltroNostr(
            authors = grupos.map { it.nostr.clavePublica },
            kinds = listOf(NostrDeGrupo.KIND_VIVO),
            etiquetas = mapOf("t" to grupos.map { it.nostr.temaVivo }),
            since = ahoraMs() / MS_POR_S - VENTANA_INICIAL_S,
        )

    @Suppress("TooGenericExceptionCaught") // un mensaje raro de un relay no puede tumbar la conexión
    private suspend fun alRecibirTexto(texto: String) {
        try {
            when (val mensaje = MensajeRelay.leer(texto)) {
                is MensajeRelay.Evento -> alRecibirEvento(mensaje.evento)
                is MensajeRelay.Respuesta -> if (!mensaje.aceptado) rechazados.incrementAndGet()
                else -> Unit
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: NostrInvalido) {
            // basura del relay: se ignora
        } catch (e: RuntimeException) {
            Log.w(ETIQUETA, "Mensaje del vivo descartado: ${e.javaClass.simpleName}")
        }
    }

    private suspend fun alRecibirEvento(evento: EventoNostr) {
        val recibido = descifrar(evento) ?: return
        val terminada =
            cerrojo.withLock {
                if (vistos.add(evento.id)) {
                    if (vistos.size > MAX_VISTOS) vistos.remove(vistos.first())
                    aplicar(recibido.first, recibido.second)
                } else {
                    null
                }
            }
        if (terminada != null) finalizar(terminada)
    }

    /** El grupo y el mensaje de un evento reciente de un grupo mío que descifra bien; null si no sirve. */
    private fun descifrar(evento: EventoNostr): Pair<GrupoVivo, MensajeVivo>? {
        val grupo = porClave[evento.pubkey]?.takeIf { abs(ahoraMs() / MS_POR_S - evento.createdAt) <= FRESCURA_MAX_S }
        val contenido = grupo?.nostr?.contenidoVivo(evento)
        return if (grupo == null || contenido == null) null else descifrarONulo(grupo, contenido)
    }

    private fun descifrarONulo(
        grupo: GrupoVivo,
        contenido: String,
    ): Pair<GrupoVivo, MensajeVivo>? =
        try {
            grupo to grupo.cifrado.descifrar(contenido)
        } catch (_: MensajeVivoInvalido) {
            null
        }

    /** Con el cerrojo tomado. Devuelve la salida a terminar si el líder la ha terminado. */
    private fun aplicar(
        grupo: GrupoVivo,
        mensaje: MensajeVivo,
    ): Salida? {
        val actual = salida?.takeIf { it.grupo.grupo.id == grupo.grupo.id }
        val yo = yoActual?.autor
        when (mensaje) {
            is ConvocatoriaVivo -> {
                if (mensaje.grupoId == grupo.grupo.id && mensaje.lider != yo && !yaConocida(mensaje.sesionId)) {
                    registrarConvocatoria(grupo, mensaje)
                }
            }

            is PosicionCompartida -> {
                if (actual != null && mensaje.autor != yo && actual.coches.recibir(mensaje, ahoraMs())) {
                    recibidos.incrementAndGet()
                }
            }

            is Orden -> {
                if (actual?.id == mensaje.sesionId) actual.coches.fijarOrden(mensaje.autores)
            }

            is Fin -> {
                return terminarSiLider(actual, mensaje)
            }

            is Union -> {
                Unit
            }
        }
        return null
    }

    private fun terminarSiLider(
        actual: Salida?,
        fin: Fin,
    ): Salida? {
        convocadas.remove(fin.sesionId)
        terminadas.add(fin.sesionId)
        if (terminadas.size > MAX_VISTOS) terminadas.remove(terminadas.first())
        _convocatorias.value = convocadas.values.map { it.convocatoria }
        val propia = actual?.takeIf { it.id == fin.sesionId }
        if (propia != null && fin.autor != propia.lider.autor) propia.coches.quitar(fin.autor)
        return propia?.takeIf { fin.autor == it.lider.autor }
    }

    /** La salida en curso es esa o ya se terminó: su convocatoria no se ofrece. */
    private fun yaConocida(sesionId: String): Boolean = salida?.id == sesionId || sesionId in terminadas

    private fun registrarConvocatoria(
        grupo: GrupoVivo,
        mensaje: ConvocatoriaVivo,
    ) {
        val ahora = ahoraMs()
        val previa = convocadas[mensaje.sesionId]
        if (previa != null) {
            previa.vistaMs = ahora
            return
        }
        val lider = miembroDe(grupo.grupo, mensaje.lider)
        val convocatoria = Convocatoria(mensaje.sesionId, mensaje.grupoId, lider, mensaje.rutaPolyline != null, ahora)
        convocadas[mensaje.sesionId] = Pendiente(convocatoria, mensaje.rutaPolyline, ahora)
        _convocatorias.update { convocadas.values.map { it.convocatoria } }
    }

    private companion object {
        const val ETIQUETA = "SesionVivo"
        const val SUSCRIPCION = "vivo"
        const val MAX_RELAYS = 2
        const val ID_BYTES = 8
        const val MS_POR_S = 1_000L
        const val VUELTA = 360.0
        const val MAX_VISTOS = 512
        const val MAX_DESPLAZAMIENTO = 5
        const val VENTANA_INICIAL_S = 120L
        const val FRESCURA_MAX_S = 600L
        const val SEUDONIMO_SUPLENTE = 4
        const val GRIS = 0xFF9E9E9E.toInt()
    }
}
