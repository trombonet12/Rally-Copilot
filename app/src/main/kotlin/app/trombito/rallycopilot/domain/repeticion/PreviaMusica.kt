package app.trombito.rallycopilot.domain.repeticion

import kotlinx.coroutines.flow.StateFlow

/**
 * Escuchar un fragmento de cada pista de música antes de elegirla para el vídeo. Suena una a la vez: empezar otra
 * corta la anterior, y todo se para solo al acabar el fragmento, al hablar el copiloto o al perder el foco de audio.
 */
interface PreviaMusica {
    /** La pista que suena ahora, o null si está parada. */
    val sonando: StateFlow<PistaMusica?>

    /** Si [pista] suena la para; si no, la pone (parando la que sonase). */
    fun alternar(pista: PistaMusica)

    /** Para lo que suene y libera el reproductor. */
    fun parar()
}
