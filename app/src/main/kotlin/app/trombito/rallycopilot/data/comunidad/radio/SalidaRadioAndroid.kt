package app.trombito.rallycopilot.data.comunidad.radio

import android.util.Log
import app.trombito.rallycopilot.data.voz.ErrorSintesis
import app.trombito.rallycopilot.data.voz.FocoAudio
import app.trombito.rallycopilot.data.voz.ReproductorPcm
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * [SalidaRadio] real: decodifica el AAC de la nota ([decodificador], en [dispatcher]) y la hace sonar con el mismo
 * [ReproductorPcm] que la voz del copiloto, es decir, por la misma ruta de audio (altavoz o canal de comunicación SCO
 * del intercom del casco, ver `RutaAudio`) y con los mismos atributos. Pide su propio [foco]
 * (`GAIN_TRANSIENT_MAY_DUCK`: la música baja mientras suena la nota) y lo suelta al acabar o al cortarla
 * `ReproductorRadio` porque habla el copiloto. Si no se concede el foco (una llamada en curso, por ejemplo) o la nota
 * no se decodifica, se salta.
 */
class SalidaRadioAndroid(
    private val decodificador: DecodificadorNota,
    private val reproductor: ReproductorPcm,
    private val foco: FocoAudio,
    private val dispatcher: CoroutineDispatcher,
) : SalidaRadio {
    override suspend fun reproducir(nota: NotaRecibida) {
        val pcm = withContext(dispatcher) { decodificador.decodificar(nota.audio) }
        if (pcm == null) {
            Log.w(ETIQUETA, "Nota ilegible: se salta")
            return
        }
        if (!foco.pedir()) {
            Log.w(ETIQUETA, "Sin foco de audio: la nota no suena")
            return
        }
        try {
            reproductor.reproducir(pcm.muestras, pcm.frecuenciaHz)
        } catch (e: ErrorSintesis) {
            Log.w(ETIQUETA, "No se pudo reproducir la nota: ${e.javaClass.simpleName}")
        } finally {
            foco.soltar()
        }
    }

    private companion object {
        const val ETIQUETA = "RadioGrupo"
    }
}
