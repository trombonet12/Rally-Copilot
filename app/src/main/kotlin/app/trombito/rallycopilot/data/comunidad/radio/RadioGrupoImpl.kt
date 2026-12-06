package app.trombito.rallycopilot.data.comunidad.radio

import app.trombito.rallycopilot.data.comunidad.GestorIdentidad
import app.trombito.rallycopilot.data.comunidad.nostr.AbridorRelay
import app.trombito.rallycopilot.data.comunidad.nostr.FuenteRelays
import app.trombito.rallycopilot.data.escucha.PuertoMicrofono
import app.trombito.rallycopilot.domain.comunidad.EstadoRadio
import app.trombito.rallycopilot.domain.comunidad.EstadoSesion
import app.trombito.rallycopilot.domain.comunidad.FalloRadio
import app.trombito.rallycopilot.domain.comunidad.Miembro
import app.trombito.rallycopilot.domain.comunidad.RadioGrupo
import app.trombito.rallycopilot.domain.comunidad.SesionVivo
import app.trombito.rallycopilot.domain.diagnostico.RegistroDiagnostico
import app.trombito.rallycopilot.motor.comunidad.MiembroFirmado
import app.trombito.rallycopilot.motor.comunidad.nostr.EventoNostr
import app.trombito.rallycopilot.motor.comunidad.radio.CifradoRadio
import app.trombito.rallycopilot.motor.comunidad.radio.DetectorFinDeNota
import app.trombito.rallycopilot.motor.comunidad.radio.FinDeNota
import app.trombito.rallycopilot.motor.comunidad.radio.LimitesRadio
import app.trombito.rallycopilot.motor.comunidad.radio.NostrRadio
import app.trombito.rallycopilot.motor.comunidad.radio.NotaRadio
import app.trombito.rallycopilot.motor.comunidad.radio.NotaRadioInvalida
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs

/** Quién firma mi presentación en las notas de radio (mi identidad de grupo); null si aún no hay identidad. */
fun interface FuenteMiembro {
    suspend fun firmado(): MiembroFirmado?
}

/** [FuenteMiembro] sobre [GestorIdentidad] (Keystore y disco: fuera del hilo que llama). */
class FuenteMiembroGestor(
    private val gestor: GestorIdentidad,
    private val dispatcher: CoroutineDispatcher,
) : FuenteMiembro {
    override suspend fun firmado(): MiembroFirmado? =
        withContext(dispatcher) {
            val firmante = gestor.firmante()
            val identidad = gestor.identidad()
            if (firmante == null || identidad == null) null else MiembroFirmado.firmar(identidad, firmante)
        }
}

/**
 * La radio del grupo (H47): notas de voz cortas dentro de la salida en vivo. Solo existe mientras [sesion] está activa:
 * con ella se conecta a los 2 primeros relays de [relays] (eventos efímeros `kind` 21778 cifrados con la clave del
 * grupo, ver `NostrRadio` y `CifradoRadio`), recibe las notas de los demás y las encola en [ReproductorRadio], que
 * las hace sonar en cuanto calla el copiloto y sin pisarlo nunca.
 *
 * Para hablar se graba con [grabador] mientras se mantiene pulsado el botón ([empezarAGrabar] / [terminarDeGrabar]) o
 * con la orden de voz ([grabarPorVoz]: hasta 10 s o hasta que uno se calla). El micrófono lo tiene Vosk escuchando
 * «Copiloto»: [microfono] le pide que lo suelte mientras se graba. Una nota de menos de [MIN_NOTA_MS] se tira (un
 * toque sin querer). Al acabar se firma el miembro, se cifra, se firma el evento y se publica; si ningún relay lo
 * acepta el fallo queda en [EstadoRadio.fallo].
 */
@Suppress("LongParameterList", "TooManyFunctions") // cada pieza de la radio llega inyectada y se sustituye en pruebas
class RadioGrupoImpl(
    private val sesion: SesionVivo,
    private val relays: FuenteRelays,
    private val abridor: AbridorRelay,
    private val miembro: FuenteMiembro,
    private val grabador: GrabadorNota,
    private val microfono: PuertoMicrofono,
    salida: SalidaRadio,
    copilotoHablando: Flow<Boolean>,
    private val ambito: CoroutineScope,
    private val dispatcherIo: CoroutineDispatcher,
    /** Señal sonora al empezar a grabar por voz (el «tic»); antes de abrir el micrófono para no grabarla. */
    private val senalInicio: suspend () -> Unit = {},
    /** Reloj de pared en ms: pone la hora de los eventos y mide lo que dura cada nota. */
    private val ahoraMs: () -> Long = System::currentTimeMillis,
    private val registro: RegistroDiagnostico = RegistroDiagnostico.Nulo,
    /** Autores bloqueados en este móvil: sus notas no se reproducen. */
    private val bloqueados: Flow<Set<String>> = flowOf(emptySet()),
) : RadioGrupo {
    private class ContextoSesion(
        val sesionId: String,
        val yo: Miembro,
        val nostr: NostrRadio,
        val cifrado: CifradoRadio,
        val red: RedRadio,
    )

    private val _estado = MutableStateFlow(EstadoRadio())
    override val estado: StateFlow<EstadoRadio> = _estado.asStateFlow()

    private val arrancada = AtomicBoolean(false)

    @Volatile private var contexto: ContextoSesion? = null

    /** Cómo acaba la grabación en curso: `true` envía, `false` descarta. null si no hay ninguna. */
    private val finActual = AtomicReference<CompletableDeferred<Boolean>?>(null)

    @Volatile private var bloqueadosActuales: Set<String> = emptySet()

    private val cola =
        ReproductorRadio(
            copilotoHablando = copilotoHablando,
            grabando = _estado.map { it.grabando }.distinctUntilChanged(),
            salida = salida,
            ambito = ambito,
            ahoraMs = ahoraMs,
            bloqueados = { bloqueadosActuales },
        )

    override fun arrancar() {
        if (!arrancada.compareAndSet(false, true)) return
        ambito.launch { bloqueados.catch { emit(emptySet()) }.collect { bloqueadosActuales = it } }
        ambito.launch {
            sesion.estado
                .map { it as? EstadoSesion.Activa }
                .distinctUntilChangedBy { it?.sesionId }
                .collectLatest { activa -> if (activa != null) correr(activa) }
        }
        ambito.launch {
            combine(cola.sonando, cola.pendientes) { habla, pendientes -> habla to pendientes }.collect { (habla, n) ->
                _estado.update { it.copy(hablando = habla, pendientes = n) }
            }
        }
    }

    /** Vive lo que dure la salida: conecta, recibe y, al acabar (o cancelarse), lo deja todo limpio. */
    private suspend fun correr(activa: EstadoSesion.Activa) {
        val clave = activa.grupo.invitacion.clave
        val nostr = NostrRadio(clave)
        val cifrado = CifradoRadio(clave)
        val urls = relays.urls().take(MAX_RELAYS)
        lateinit var ctx: ContextoSesion
        val filtro = nostr.filtro(ahoraMs() / MS_POR_S - ATRAS_S)
        val red = RedRadio(urls, abridor, filtro, registro = registro) { evento -> alRecibir(ctx, evento) }
        ctx = ContextoSesion(activa.sesionId, activa.yo, nostr, cifrado, red)
        contexto = ctx
        _estado.update { it.copy(disponible = true, fallo = null) }
        registro.info(ETIQUETA, "radio activa relays=${urls.size}")
        try {
            red.correr()
        } finally {
            contexto = null
            finActual.get()?.complete(false)
            cola.vaciar()
            _estado.update { EstadoRadio(hablando = it.hablando, pendientes = 0) }
        }
    }

    private fun alRecibir(
        ctx: ContextoSesion,
        evento: EventoNostr,
    ) {
        val nota = descifrarReciente(ctx, evento)
        val identidad = nota?.miembro?.identidad
        if (nota != null && identidad != null && nota.sesionId == ctx.sesionId) {
            if (identidad.autor != ctx.yo.autor && identidad.autor !in bloqueadosActuales) {
                val quien = Miembro(identidad.autor, identidad.seudonimo, identidad.color)
                cola.encolar(NotaRecibida(evento.id, quien, nota.audio, nota.duracionMs, ahoraMs()))
            }
        }
    }

    /** La nota de un evento reciente y aún no visto del grupo; null si es vieja, repetida o no descifra. */
    private fun descifrarReciente(
        ctx: ContextoSesion,
        evento: EventoNostr,
    ): NotaRadio? {
        val contenido = ctx.nostr.contenido(evento)
        val desfaseS = abs(ahoraMs() / MS_POR_S - evento.createdAt)
        return if (contenido == null || desfaseS > VENTANA_S || cola.conocida(evento.id)) {
            null
        } else {
            try {
                ctx.cifrado.descifrar(contenido)
            } catch (e: NotaRadioInvalida) {
                registro.info(ETIQUETA, "radio nota descartada: ${e.javaClass.simpleName}")
                null
            }
        }
    }

    override fun empezarAGrabar() {
        val ctx = contexto
        if (ctx == null) {
            fallar(FalloRadio.SIN_SESION)
            return
        }
        val fin = CompletableDeferred<Boolean>()
        if (!finActual.compareAndSet(null, fin)) return
        ambito.launch {
            try {
                grabarYEnviar(ctx, fin, null)
            } finally {
                finActual.compareAndSet(fin, null)
            }
        }
    }

    override fun terminarDeGrabar() {
        finActual.get()?.complete(true)
    }

    override fun cancelarGrabacion() {
        finActual.get()?.complete(false)
    }

    override suspend fun grabarPorVoz(): Boolean {
        val ctx = contexto
        val fin = CompletableDeferred<Boolean>()
        return when {
            ctx == null -> {
                fallar(FalloRadio.SIN_SESION)
                false
            }

            !finActual.compareAndSet(null, fin) -> {
                false
            }

            else -> {
                try {
                    senalInicio()
                    grabarYEnviar(ctx, fin, DetectorFinDeNota())
                } finally {
                    finActual.compareAndSet(fin, null)
                }
            }
        }
    }

    private suspend fun grabarYEnviar(
        ctx: ContextoSesion,
        fin: CompletableDeferred<Boolean>,
        detector: DetectorFinDeNota?,
    ): Boolean {
        _estado.update { it.copy(fallo = null) }
        val audio = capturar(fin, detector) ?: return false
        return enviar(ctx, audio)
    }

    /** Abre el micrófono (Vosk lo suelta), graba hasta el final y lo devuelve; null si se descarta o falla. */
    private suspend fun capturar(
        fin: CompletableDeferred<Boolean>,
        detector: DetectorFinDeNota?,
    ): AudioGrabado? {
        val reserva = microfono.reservar()
        try {
            val grabacion = withContext(dispatcherIo) { grabador.iniciar() }
            if (grabacion == null) {
                fallar(FalloRadio.SIN_MICROFONO)
                return null
            }
            _estado.update { it.copy(grabando = true) }
            try {
                val enviar = esperarFin(grabacion, fin, detector)
                val audio =
                    withContext(NonCancellable + dispatcherIo) {
                        if (enviar) grabacion.terminar() else null
                    }
                if (enviar && (audio == null || audio.duracionMs < MIN_NOTA_MS)) fallar(FalloRadio.SIN_AUDIO)
                return audio?.takeIf { it.duracionMs >= MIN_NOTA_MS }
            } finally {
                _estado.update { it.copy(grabando = false) }
                withContext(NonCancellable + dispatcherIo) { grabacion.cancelar() }
            }
        } finally {
            reserva.close()
        }
    }

    /** Espera a que acabe la nota: al soltar el botón, por silencio (voz) o a los 10 s. `true` si hay que enviarla. */
    private suspend fun esperarFin(
        grabacion: GrabacionEnCurso,
        fin: CompletableDeferred<Boolean>,
        detector: DetectorFinDeNota?,
    ): Boolean {
        val inicio = ahoraMs()
        var resultado: Boolean? = null
        while (resultado == null) {
            resultado =
                withTimeoutOrNull(PASO_MS) { fin.await() } ?: decidirFin(grabacion, detector, ahoraMs() - inicio)
        }
        return resultado
    }

    /** `true` envía, `false` descarta (sin voz) y null sigue grabando. */
    private fun decidirFin(
        grabacion: GrabacionEnCurso,
        detector: DetectorFinDeNota?,
        transcurrido: Long,
    ): Boolean? {
        val decision = detector?.medir(grabacion.amplitud(), transcurrido)
        return when {
            decision == FinDeNota.SIN_VOZ -> {
                fallar(FalloRadio.SIN_AUDIO)
                false
            }

            decision == FinDeNota.SILENCIO || decision == FinDeNota.MAXIMO -> {
                true
            }

            transcurrido >= LimitesRadio.MAX_DURACION_MS -> {
                true
            }

            else -> {
                null
            }
        }
    }

    private suspend fun enviar(
        ctx: ContextoSesion,
        audio: AudioGrabado,
    ): Boolean {
        _estado.update { it.copy(enviando = true) }
        try {
            val firmado = miembro.firmado()
            val texto = firmado?.let { cifrarONulo(ctx, NotaRadio(ctx.sesionId, it, audio.duracionMs, audio.bytes)) }
            return when {
                firmado == null -> {
                    fallar(FalloRadio.SIN_SESION)
                    false
                }

                texto == null -> {
                    false
                }

                else -> {
                    publicar(ctx, audio, texto)
                }
            }
        } finally {
            _estado.update { it.copy(enviando = false) }
        }
    }

    private fun cifrarONulo(
        ctx: ContextoSesion,
        nota: NotaRadio,
    ): String? =
        try {
            ctx.cifrado.cifrar(nota)
        } catch (e: IllegalArgumentException) {
            registro.info(ETIQUETA, "radio nota no válida para enviar: ${e.message}")
            fallar(FalloRadio.SIN_AUDIO)
            null
        }

    private suspend fun publicar(
        ctx: ContextoSesion,
        audio: AudioGrabado,
        texto: String,
    ): Boolean {
        val aceptada = ctx.red.publicar(ctx.nostr.evento(texto, ahoraMs() / MS_POR_S))
        registro.info(ETIQUETA, "radio enviada ms=${audio.duracionMs} bytes=${texto.length} aceptada=$aceptada")
        if (!aceptada) fallar(FalloRadio.SIN_CONEXION)
        return aceptada
    }

    /** Deja [fallo] en el estado unos segundos (el aviso de la interfaz) y lo borra si nadie lo ha cambiado. */
    private fun fallar(fallo: FalloRadio) {
        _estado.update { it.copy(fallo = fallo) }
        ambito.launch {
            delay(AVISO_FALLO_MS)
            _estado.update { if (it.fallo == fallo) it.copy(fallo = null) else it }
        }
    }

    companion object {
        /** Relays a los que se conecta la radio: los 2 primeros de la lista (cada uno es una conexión abierta). */
        const val MAX_RELAYS = 2

        /** Una nota de menos de esto no se envía (toque sin querer). */
        const val MIN_NOTA_MS = 400

        /** Notas con más desfase que esto entre su hora y la nuestra se ignoran (repeticiones de relay). */
        const val VENTANA_S = 120L

        private const val ATRAS_S = 10L
        private const val MS_POR_S = 1_000L
        private const val PASO_MS = 100L
        private const val AVISO_FALLO_MS = 4_000L
        private const val ETIQUETA = "RadioGrupo"
    }
}
