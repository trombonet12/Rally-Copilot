package app.trombito.rallycopilot.data.repeticion.audio

import android.util.Log
import app.trombito.rallycopilot.data.voz.SintetizadorTts
import app.trombito.rallycopilot.data.voz.VocesInstaladas
import app.trombito.rallycopilot.domain.ajustes.RepositorioAjustesConduccion
import app.trombito.rallycopilot.domain.voz.VozCopiloto
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/** Convierte las frases del copiloto en PCM, fuera de línea. Bloqueante. */
fun interface SintetizadorVoces {
    /** El PCM de cada frase que se pudo sintetizar (las que fallan se omiten: el vídeo sale sin esa frase). */
    suspend fun sintetizar(frases: List<FraseVoz>): List<VozPcm>
}

/**
 * [SintetizadorVoces] con el mismo motor y la misma voz que el copiloto de la app (sherpa-onnx, Piper es_ES): la voz
 * elegida en Ajustes (o Dave) y su velocidad de habla. Sintetiza a PCM en memoria, sin reproducir ni pedir el foco de
 * audio, así que funciona con la pantalla apagada y sin interrumpir lo que suene.
 */
class SintetizadorVocesTts
    @Inject
    constructor(
        private val motor: SintetizadorTts,
        private val voces: VocesInstaladas,
        private val ajustes: RepositorioAjustesConduccion,
    ) : SintetizadorVoces {
        @Suppress("TooGenericExceptionCaught") // el motor nativo puede lanzar cualquier RuntimeException
        override suspend fun sintetizar(frases: List<FraseVoz>): List<VozPcm> {
            if (frases.isEmpty()) return emptyList()
            val actuales = ajustes.ajustes.first()
            val voz = voces.efectiva(actuales.voz ?: VozCopiloto.DAVEFX)
            return frases.mapNotNull { f ->
                try {
                    val audio = motor.sintetizar(voz, f.texto, actuales.velocidadHabla)
                    VozPcm(f.instanteS, audio.muestras, audio.frecuenciaHz)
                } catch (e: RuntimeException) {
                    Log.w(TAG, "No se pudo sintetizar una frase de ${f.texto.length} caracteres", e)
                    null
                }
            }
        }

        private companion object {
            const val TAG = "SintetizadorVoces"
        }
    }
