package app.trombito.rallycopilot.data.voz

import android.util.Log
import app.trombito.rallycopilot.domain.diagnostico.RegistroDiagnostico
import app.trombito.rallycopilot.domain.voz.Locutor
import app.trombito.rallycopilot.domain.voz.PrioridadVoz
import app.trombito.rallycopilot.domain.voz.VelocidadHabla
import app.trombito.rallycopilot.domain.voz.VozCopiloto
import app.trombito.rallycopilot.motor.voz.LlamadasNotas
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Reloj monótono en ms (`System.nanoTime`) para los plazos de [Locutor.decir]: quien pide la frase y el locutor tienen
 * que medir contra el mismo reloj. A diferencia de `SystemClock`, también existe en las pruebas JVM sin Android.
 */
fun relojMonotonicoMs(): Long = System.nanoTime() / NS_POR_MS

private const val NS_POR_MS = 1_000_000L

/**
 * [Locutor] sobre un [SintetizadorTts] y una [CacheFrases].
 *
 * - **Síntesis**: siempre en [dispatcherSintesis] (un solo hilo) y de una en una (un [Mutex] justo): la cola de
 *   [preparar] y las frases urgentes de [decir] se turnan, así que [decir] espera como mucho a la frase en curso.
 * - **Cola de [preparar]**: sin duplicados, sin lo ya cacheado ni lo que se está sintetizando, y cada llamada sustituye
 *   a la lista anterior (lo que ya no se pide se descarta antes de sintetizarlo).
 * - **Velocidad de habla**: [usarVelocidad] cambia la de lo que se sintetice a partir de ahora; cada velocidad
 *   tiene su propia caché y la cola de [preparar] de la anterior se descarta.
 * - **Volumen**: [usarVolumen] aplica una ganancia al PCM justo antes de reproducir (la caché guarda el original), así
 *   que el cambio vale para la frase siguiente y puede subir de 100 % sin saturar ([GananciaPcm]).
 * - **[decir]**: una frase a la vez, por orden de llegada. Sintetiza si no está en caché, pide el foco, suena y lo
 *   suelta. [hablando] es `true` desde que se pide [decir] (también durante la síntesis, para que el copiloto no
 *   encole otra frase mientras tanto) hasta que acaba la última de la cola; si se deniega el foco, no suena y vuelve a
 *   `false`.
 *   Una frase [PrioridadVoz.URGENTE] vacía las que esperan sin haber empezado y pasa la primera (la que ya suena no se
 *   corta); una con `caducaMs` se descarta si su plazo (del [reloj] monótono) llega antes de empezar a sonar.
 * - **Conectores colgantes**: antes de sintetizar, [LlamadasNotas.sinConectorColgante] quita del final de cada texto
 *   («… y», «, e», «luego») para que la voz nunca acabe en «y» y se quede callada; el texto de [decir], [preparar] y
 *   [duracionEstimadaS] es el mismo ya limpio (misma clave de caché).
 * - **Registro**: cada frase pedida deja `voz dice=<texto> prioridad=<…>` y cada una que no llega a sonar entera
 *   (vaciada por una urgente, caducada, sin foco) `voz cortada=<texto> motivo=<…>` (sin datos personales).
 * - **Caché**: las lecturas solo actualizan el orden LRU en memoria; la fecha de los archivos se vuelca tras
 *   [INACTIVIDAD_CACHE_MS] sin hablar y al [cerrar] ([CacheFrases.persistirUso]).
 */
@Suppress("TooManyFunctions", "LongParameterList") // una función por orden del Locutor; colaboradores de voz y reloj
class LocutorImpl(
    private val cache: CacheFrases,
    private val sintetizador: SintetizadorTts,
    private val reproductor: ReproductorPcm,
    private val foco: FocoAudio,
    private val ambito: CoroutineScope,
    private val dispatcherSintesis: CoroutineDispatcher,
    /** Reloj monótono (ms) contra el que se miden las caducidades de [decir]; el mismo que usa [CopilotoVoz]. */
    private val reloj: () -> Long = ::relojMonotonicoMs,
    /**
     * La voz con la que se habla de verdad cuando se pide una [VozCopiloto] (`VocesInstaladas.efectiva`): una voz
     * que no está instalada (Sharvard aún sin descargar) se sustituye por Dave. Se consulta en cada frase, así que en
     * cuanto acaba la descarga se empieza a usar. La caché de frases es de la voz efectiva: no se mezclan.
     */
    private val vozDisponible: (VozCopiloto) -> VozCopiloto = { it },
    /** Registro de diagnóstico (errores de voz, sin el texto de las frases). */
    private val registro: RegistroDiagnostico = RegistroDiagnostico.Nulo,
) : Locutor {
    private class Peticion(
        val voz: VozCopiloto,
        val texto: String,
        val velocidad: VelocidadHabla,
        val caducaMs: Long? = null,
    )

    private val estaHablando = MutableStateFlow(false)
    override val hablando: StateFlow<Boolean> = estaHablando.asStateFlow()

    @Volatile private var voz = VozCopiloto.DAVEFX

    @Volatile private var velocidad = VelocidadHabla.NORMAL

    /** La última voz pedida y no instalada de la que ya se avisó en el registro (una sola vez por voz). */
    @Volatile private var vozSustituidaAvisada: VozCopiloto? = null

    @Volatile private var volumenPorcentaje = GananciaPcm.NORMAL

    private val turnoSintesis = Mutex()

    /** Frases de [decir] que esperan turno; se accede siempre con [lockTurnos]. */
    private val esperaDeVoz = ArrayDeque<Peticion>()
    private val lockTurnos = Any()

    /** Despierta al hablante cuando hay algo en [esperaDeVoz]; conflada: basta una señal para vaciar la cola. */
    private val avisoDeVoz = Channel<Unit>(Channel.CONFLATED)

    private val lockCola = Any()
    private val pendientes = LinkedHashMap<String, Peticion>()
    private var enCurso: String? = null
    private var trabajando = false

    private val lockPersistencia = Any()
    private var persistencia: Job? = null

    init {
        ambito.launch {
            while (avisoDeVoz.receiveCatching().isSuccess) {
                while (true) {
                    val peticion = synchronized(lockTurnos) { esperaDeVoz.removeFirstOrNull() } ?: break
                    hablar(peticion)
                }
            }
        }
    }

    override fun usarVoz(v: VozCopiloto) {
        voz = v
        synchronized(lockCola) { pendientes.clear() }
    }

    override fun usarVelocidad(v: VelocidadHabla) {
        velocidad = v
        synchronized(lockCola) { pendientes.clear() }
    }

    override fun preparar(textos: List<String>) {
        val vozActual = vozDisponible(voz)
        val velocidadActual = velocidad
        val nuevas =
            textos
                .map(LlamadasNotas::sinConectorColgante)
                .filter { it.isNotBlank() }
                .distinct()
                .filterNot { cache.contiene(vozActual, it, velocidadActual) }
        val lanzar =
            synchronized(lockCola) {
                pendientes.clear()
                for (texto in nuevas) {
                    val clave = CacheFrases.clave(vozActual, texto, velocidadActual)
                    if (clave != enCurso) pendientes[clave] = Peticion(vozActual, texto, velocidadActual)
                }
                (pendientes.isNotEmpty() && !trabajando).also { if (it) trabajando = true }
            }
        if (lanzar) ambito.launch { trabajarCola() }
    }

    override fun decir(
        texto: String,
        prioridad: PrioridadVoz,
        caducaMs: Long?,
    ) {
        val limpio = LlamadasNotas.sinConectorColgante(texto)
        if (limpio.isBlank()) return
        if (limpio != texto.trimEnd()) registro.info(ETIQUETA, "voz conector colgante quitado original=$texto")
        registro.info(ETIQUETA, "voz dice=$limpio prioridad=${prioridad.name.lowercase()}")
        val efectiva = vozDisponible(voz)
        if (efectiva != voz && vozSustituidaAvisada != voz) {
            registro.aviso(ETIQUETA, "voz no instalada voz=${voz.name} se usa=${efectiva.name}")
            vozSustituidaAvisada = voz
        }
        encolar(Peticion(efectiva, limpio, velocidad, caducaMs), prioridad)
    }

    private fun encolar(
        peticion: Peticion,
        prioridad: PrioridadVoz = PrioridadVoz.NORMAL,
    ) {
        synchronized(lockTurnos) {
            if (prioridad == PrioridadVoz.URGENTE) {
                esperaDeVoz.forEach { registrarCortada(it, "urgente") }
                esperaDeVoz.clear()
            }
            esperaDeVoz.addLast(peticion)
            // Ocupado desde ya: entre este aviso y el sonido hay sintesis, y el copiloto no debe encolar otra frase.
            estaHablando.value = true
        }
        avisoDeVoz.trySend(Unit)
    }

    override fun duracionEstimadaS(texto: String): Double {
        val limpio = LlamadasNotas.sinConectorColgante(texto)
        val vozActual = vozDisponible(voz)
        val velocidadActual = velocidad
        val bytes = cache.bytes(vozActual, limpio, velocidadActual)
        return if (bytes != null) {
            bytes / BYTES_POR_MUESTRA / sintetizador.frecuenciaHz(vozActual).toDouble()
        } else {
            limpio.length * SEGUNDOS_POR_CARACTER / velocidadActual.factor
        }
    }

    override fun probar(v: VozCopiloto) {
        encolar(Peticion(vozDisponible(v), FRASE_PRUEBA, velocidad))
    }

    override fun usarVolumen(porcentaje: Int) {
        volumenPorcentaje = porcentaje.coerceIn(GananciaPcm.MINIMA, GananciaPcm.MAXIMA)
    }

    override fun probarFrase(
        v: VozCopiloto,
        texto: String,
    ) {
        if (texto.isNotBlank()) encolar(Peticion(vozDisponible(v), texto, velocidad))
    }

    override fun cerrar() {
        ambito.cancel()
        avisoDeVoz.close()
        synchronized(lockTurnos) {
            esperaDeVoz.clear()
            estaHablando.value = false
        }
        synchronized(lockCola) { pendientes.clear() }
        foco.soltar()
        // liberar() espera a que acabe la frase en curso: va por el hilo de síntesis, no por el que llama.
        CoroutineScope(dispatcherSintesis).launch {
            cache.persistirUso()
            sintetizador.liberar()
        }
    }

    /** Vuelca el uso de la caché cuando el copiloto lleva [INACTIVIDAD_CACHE_MS] sin hablar (cada frase lo aplaza). */
    private fun programarPersistenciaDeCache() {
        synchronized(lockPersistencia) {
            persistencia?.cancel()
            persistencia =
                ambito.launch {
                    delay(INACTIVIDAD_CACHE_MS)
                    withContext(dispatcherSintesis) { cache.persistirUso() }
                }
        }
    }

    private suspend fun trabajarCola() {
        while (true) {
            val peticion = siguiente() ?: return
            try {
                if (!cache.contiene(peticion.voz, peticion.texto, peticion.velocidad)) sintetizar(peticion)
            } finally {
                synchronized(lockCola) { enCurso = null }
            }
        }
    }

    private fun siguiente(): Peticion? =
        synchronized(lockCola) {
            val primera = pendientes.entries.firstOrNull()
            if (primera == null) {
                trabajando = false
                null
            } else {
                pendientes.remove(primera.key)
                enCurso = primera.key
                primera.value
            }
        }

    /** Devuelve el PCM de la frase (de la caché o recién sintetizado) o `null` si no se pudo sintetizar. */
    private suspend fun sintetizar(p: Peticion): ShortArray? =
        withContext(dispatcherSintesis) {
            turnoSintesis.withLock {
                cache.leer(p.voz, p.texto, p.velocidad) ?: try {
                    sintetizador.sintetizar(p.voz, p.texto, p.velocidad).muestras.also {
                        cache.guardar(p.voz, p.texto, it, p.velocidad)
                    }
                } catch (e: ErrorSintesis) {
                    Log.w(TAG, "No se pudo sintetizar una frase de ${p.texto.length} caracteres", e)
                    registro.error(TAG, "voz error sintesis chars=${p.texto.length} tipo=${e.javaClass.simpleName}")
                    null
                }
            }
        }

    private fun caducada(peticion: Peticion): Boolean = peticion.caducaMs?.let { reloj() > it } ?: false

    /** El PCM de [peticion], o `null` si caducó (antes o mientras se sintetizaba) o no se pudo sintetizar. */
    private suspend fun muestrasVigentes(peticion: Peticion): ShortArray? {
        if (caducada(peticion)) {
            registrarCortada(peticion, "caducada")
            return null
        }
        val muestras = cache.leer(peticion.voz, peticion.texto, peticion.velocidad) ?: sintetizar(peticion)
        // Sintetizar puede tardar: si mientras tanto caducó, ya no vale.
        val vigentes = muestras?.takeUnless { caducada(peticion) }
        if (muestras != null && vigentes == null) registrarCortada(peticion, "caducada")
        return vigentes
    }

    /** Anota que [peticion] no llegó a sonar entera (solo el texto, sin coordenadas ni datos propios). */
    private fun registrarCortada(
        peticion: Peticion,
        motivo: String,
    ) = registro.info(ETIQUETA, "voz cortada=${peticion.texto} motivo=$motivo")

    /** Una frase de punta a punta; al acabar (suene o se descarte) [hablando] solo baja si no queda nada esperando. */
    private suspend fun hablar(peticion: Peticion) {
        try {
            reproducirVigente(peticion)
        } catch (e: CancellationException) {
            throw e
        } catch (
            @Suppress("TooGenericExceptionCaught") e: Exception,
        ) {
            // Cualquier otro fallo (audio, nativo, disco) no puede matar el bucle del hablante: sin esto la voz
            // quedaba muda el resto del viaje y el registro no decía por qué.
            Log.w(TAG, "Fallo inesperado al hablar", e)
            registro.error(TAG, "voz error inesperado tipo=${e.javaClass.simpleName}")
            registrarCortada(peticion, "error_inesperado")
        } finally {
            synchronized(lockTurnos) { estaHablando.value = esperaDeVoz.isNotEmpty() }
        }
    }

    private suspend fun reproducirVigente(peticion: Peticion) {
        val muestras = muestrasVigentes(peticion) ?: return
        try {
            if (foco.pedir()) {
                val conGanancia = GananciaPcm.aplicar(muestras, volumenPorcentaje)
                reproductor.reproducir(conGanancia, sintetizador.frecuenciaHz(peticion.voz))
            } else {
                registro.aviso(ETIQUETA, "voz foco de audio denegado")
                registrarCortada(peticion, "sin_foco")
            }
        } catch (e: ErrorSintesis) {
            Log.w(TAG, "No se pudo reproducir la frase", e)
            registro.error(TAG, "voz error reproduccion tipo=${e.javaClass.simpleName}")
            registrarCortada(peticion, "error_reproduccion")
        } finally {
            foco.soltar()
            programarPersistenciaDeCache()
        }
    }

    companion object {
        /** Silencio del copiloto tras el que se guarda el orden de uso de la caché. */
        const val INACTIVIDAD_CACHE_MS = 60_000L
        private const val TAG = "Locutor"
        private const val ETIQUETA = "Diagnostico"
        private const val SEGUNDOS_POR_CARACTER = 0.07
        private const val BYTES_POR_MUESTRA = 2
        private const val FRASE_PRUEBA = "Atención: izquierda cuatro, cien metros, y después derecha seis."
    }
}
