package app.trombito.rallycopilot.data.repeticion.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.util.Log
import app.trombito.rallycopilot.data.repeticion.recursoRaw
import app.trombito.rallycopilot.di.ApplicationScope
import app.trombito.rallycopilot.domain.repeticion.PistaMusica
import app.trombito.rallycopilot.domain.repeticion.PreviaMusica
import app.trombito.rallycopilot.domain.voz.Locutor
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [PreviaMusica] con `MediaPlayer` sobre el recurso `R.raw.musica_*` de la pista: los primeros [FRAGMENTO_MS] ms. Pide
 * el foco de audio (transitorio) y se para si lo pierde, si el copiloto empieza a hablar (el [Locutor] manda en el
 * audio de la app), al acabar el fragmento y al fallar. El reproductor se libera siempre al parar. Seguro entre hilos.
 */
@Singleton
class PreviaMusicaAndroid
    @Inject
    constructor(
        @ApplicationContext private val contexto: Context,
        locutor: Locutor,
        @ApplicationScope ambito: CoroutineScope,
    ) : PreviaMusica {
        private val estado = MutableStateFlow<PistaMusica?>(null)
        override val sonando: StateFlow<PistaMusica?> = estado.asStateFlow()

        private val audio get() = contexto.getSystemService(AudioManager::class.java)
        private val principal = Handler(Looper.getMainLooper())
        private val acabarFragmento = Runnable { parar() }
        private var reproductor: MediaPlayer? = null
        private var peticionFoco: AudioFocusRequest? = null

        init {
            ambito.launch { locutor.hablando.collect { if (it) parar() } }
        }

        @Synchronized
        override fun alternar(pista: PistaMusica) {
            if (estado.value == pista) {
                parar()
            } else {
                parar()
                empezar(pista)
            }
        }

        @Synchronized
        override fun parar() {
            principal.removeCallbacks(acabarFragmento)
            val actual = reproductor
            reproductor = null
            estado.value = null
            if (actual != null) {
                runCatching { actual.stop() }
                actual.release()
            }
            peticionFoco?.let { audio?.abandonAudioFocusRequest(it) }
            peticionFoco = null
        }

        @Suppress("TooGenericExceptionCaught")
        private fun empezar(pista: PistaMusica) {
            if (!pedirFoco()) return
            try {
                val jugador =
                    MediaPlayer.create(
                        contexto,
                        pista.recursoRaw(),
                        atributos(),
                        AudioManager.AUDIO_SESSION_ID_GENERATE,
                    )
                if (jugador == null) {
                    parar()
                    return
                }
                reproductor = jugador
                jugador.setOnCompletionListener { parar() }
                jugador.setOnErrorListener { _, _, _ ->
                    parar()
                    true
                }
                jugador.start()
                estado.value = pista
                principal.postDelayed(acabarFragmento, FRAGMENTO_MS)
            } catch (e: RuntimeException) {
                Log.w(TAG, "No se pudo reproducir la previa de ${pista.id}", e)
                parar()
            }
        }

        private fun pedirFoco(): Boolean {
            val gestor = audio ?: return false
            val peticion =
                AudioFocusRequest
                    .Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(atributos())
                    .setOnAudioFocusChangeListener { cambio ->
                        if (cambio != AudioManager.AUDIOFOCUS_GAIN) principal.post { parar() }
                    }.build()
            val concedido = gestor.requestAudioFocus(peticion) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            if (concedido) peticionFoco = peticion
            return concedido
        }

        private fun atributos() =
            AudioAttributes
                .Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()

        private companion object {
            const val TAG = "PreviaMusica"

            /** Fragmento que suena (ms): los primeros 25 s de la pista. */
            const val FRAGMENTO_MS = 25_000L
        }
    }
