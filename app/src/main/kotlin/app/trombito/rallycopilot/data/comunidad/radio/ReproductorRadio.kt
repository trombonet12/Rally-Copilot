package app.trombito.rallycopilot.data.comunidad.radio

import app.trombito.rallycopilot.domain.comunidad.HablaPorRadio
import app.trombito.rallycopilot.domain.comunidad.Miembro
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull

/** Una nota de la radio recibida y lista para sonar: [id] es el del evento (no se reproduce dos veces). */
class NotaRecibida(
    val id: String,
    val miembro: Miembro,
    val audio: ByteArray,
    val duracionMs: Int,
    val recibidaEnMs: Long,
)

/** Hace sonar una nota; es lo único de Android que necesita [ReproductorRadio], y los tests lo sustituyen. */
fun interface SalidaRadio {
    /**
     * Suena [nota] y vuelve cuando acaba. Si la corrutina se cancela, corta el sonido al instante. No lanza (salvo
     * cancelación): lo que no se pueda reproducir (audio ilegible, sin foco) se da por saltado.
     */
    suspend fun reproducir(nota: NotaRecibida)
}

/**
 * La cola de notas recibidas de la radio y su prioridad frente al copiloto (H47, DECISIONES § v2.0).
 *
 * - Una nota suena sola en cuanto el copiloto está callado ([copilotoHablando] `false`) y yo no estoy grabando
 *   ([grabando] `false`) durante [margenMs] seguidos (entre dos frases del copiloto hay huecos de milisegundos: no se
 *   cuela una nota de radio entre ellas).
 * - **La nota del copiloto siempre tiene prioridad**: si empieza a hablar (o yo empiezo a grabar) con una nota sonando,
 *   la nota se corta al instante y vuelve al principio de la cola para sonar entera cuando haya silencio; cada nota se
 *   interrumpe como mucho [MAX_INTERRUPCIONES] veces, y pasada esa se descarta.
 * - Las notas esperan en orden de llegada; solo se guardan las últimas [MAX_COLA] y las que llevan más de [caducaMs]
 *   esperando se tiran sin sonar (la charla de hace minutos ya no importa).
 * - Las notas de un autor bloqueado ([bloqueados], en este móvil) no suenan: no se encolan y las que esperaban se tiran.
 * - [sonando] dice quién habla mientras suena (para el aviso breve con su color y nombre) y [pendientes] cuántas
 *   esperan.
 */
@Suppress("LongParameterList") // salida, reloj y márgenes llegan inyectados para las pruebas
class ReproductorRadio(
    private val copilotoHablando: Flow<Boolean>,
    private val grabando: Flow<Boolean>,
    private val salida: SalidaRadio,
    ambito: CoroutineScope,
    private val ahoraMs: () -> Long,
    private val margenMs: Long = MARGEN_MS,
    private val caducaMs: Long = CADUCA_MS,
    /** Autores bloqueados en este móvil, leídos en cada decisión (el bloqueo vale también para lo que ya espera). */
    private val bloqueados: () -> Set<String> = { emptySet() },
) {
    private class Entrada(
        val nota: NotaRecibida,
        val interrupciones: Int = 0,
    )

    private val lock = Any()
    private val cola = ArrayDeque<Entrada>()
    private val vistas = LinkedHashSet<String>()

    private val _sonando = MutableStateFlow<HablaPorRadio?>(null)
    val sonando: StateFlow<HablaPorRadio?> = _sonando.asStateFlow()

    private val _pendientes = MutableStateFlow(0)
    val pendientes: StateFlow<Int> = _pendientes.asStateFlow()

    private val aviso = Channel<Unit>(Channel.CONFLATED)

    /** Sube con cada [vaciar]: la nota que esperaba turno de una generación anterior ya no suena. */
    @Volatile private var generacion = 0

    /** `true` cuando una nota puede sonar: ni habla el copiloto ni estoy grabando. */
    private val libre: Flow<Boolean> =
        combine(copilotoHablando, grabando) { habla, graba -> !habla && !graba }.distinctUntilChanged()

    init {
        ambito.launch {
            for (ignored in aviso) vaciarCola()
        }
    }

    /** Añade [nota] a la cola; una con el mismo [NotaRecibida.id] que otra ya vista se ignora. */
    fun encolar(nota: NotaRecibida) {
        synchronized(lock) {
            if (nota.miembro.autor in bloqueados() || !vistas.add(nota.id)) return
            if (vistas.size > MAX_VISTAS) vistas.remove(vistas.first())
            cola.addLast(Entrada(nota))
            while (cola.size > MAX_COLA) cola.removeFirst()
            _pendientes.value = cola.size
        }
        aviso.trySend(Unit)
    }

    /** `true` si la nota de este [id] ya llegó (el mismo evento viene de varios relays): no se descifra otra vez. */
    fun conocida(id: String): Boolean = synchronized(lock) { id in vistas }

    /** Tira lo que esté esperando (se acabó la salida en vivo). Lo que suena en este momento acaba por su cuenta. */
    fun vaciar() {
        synchronized(lock) {
            generacion++
            cola.clear()
            vistas.clear()
            _pendientes.value = 0
        }
    }

    private suspend fun vaciarCola() {
        while (true) {
            val epoca = generacion
            val entrada = tomar() ?: return
            esperarSilencio()
            val vigente =
                epoca == generacion && ahoraMs() - entrada.nota.recibidaEnMs <= caducaMs &&
                    entrada.nota.miembro.autor !in bloqueados()
            _pendientes.value = synchronized(lock) { cola.size }
            if (!vigente) continue
            _sonando.value = HablaPorRadio(entrada.nota.miembro, ahoraMs())
            val completa =
                try {
                    sonarConPrioridad(entrada.nota)
                } finally {
                    _sonando.value = null
                }
            if (!completa) devolver(entrada, epoca)
        }
    }

    /** La siguiente nota vigente (descarta las caducadas), sin sacarla del contador hasta que suene. */
    private fun tomar(): Entrada? =
        synchronized(lock) {
            val ahora = ahoraMs()
            val tirar = bloqueados()
            cola.removeAll { it.nota.miembro.autor in tirar }
            while (cola.isNotEmpty() && ahora - cola.first().nota.recibidaEnMs > caducaMs) cola.removeFirst()
            val entrada = cola.removeFirstOrNull()
            _pendientes.value = cola.size + if (entrada != null) 1 else 0
            entrada
        }

    private fun devolver(
        entrada: Entrada,
        epoca: Int,
    ) {
        synchronized(lock) {
            if (epoca == generacion && entrada.interrupciones + 1 <= MAX_INTERRUPCIONES) {
                cola.addFirst(Entrada(entrada.nota, entrada.interrupciones + 1))
            }
            _pendientes.value = cola.size
        }
    }

    /** Espera a que no hable el copiloto ni grabe yo, y a que siga así [margenMs]. */
    private suspend fun esperarSilencio() {
        while (true) {
            libre.first { it }
            val sigueLibre = withTimeoutOrNull(margenMs) { libre.first { !it } } == null
            if (sigueLibre) return
        }
    }

    /** `true` si la nota sonó entera; `false` si el copiloto (o mi grabación) la cortó. */
    private suspend fun sonarConPrioridad(nota: NotaRecibida): Boolean =
        coroutineScope {
            val sonido =
                async {
                    salida.reproducir(nota)
                    true
                }
            val corte =
                async {
                    libre.first { !it }
                    false
                }
            val completa =
                select<Boolean> {
                    sonido.onAwait { it }
                    corte.onAwait { it }
                }
            sonido.cancel()
            corte.cancel()
            completa
        }

    companion object {
        /** Silencio seguido del copiloto antes de que suene una nota. */
        const val MARGEN_MS = 350L

        /** Lo máximo que una nota espera su turno antes de tirarse. */
        const val CADUCA_MS = 90_000L

        /** Notas que se guardan a la espera; las más antiguas se pierden. */
        const val MAX_COLA = 6

        /** Cuántas veces puede cortarse una nota por el copiloto antes de descartarla. */
        const val MAX_INTERRUPCIONES = 3

        private const val MAX_VISTAS = 64
    }
}
