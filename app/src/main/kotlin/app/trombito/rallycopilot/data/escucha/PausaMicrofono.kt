package app.trombito.rallycopilot.data.escucha

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Quien necesita el micrófono para algo propio (la radio del grupo, H47) mientras Vosk lo tiene abierto escuchando
 * «Copiloto»: [reservar] pide a la escucha continua que lo suelte y espera a que lo haga; al cerrar la reserva la
 * escucha vuelve a abrirlo.
 */
fun interface PuertoMicrofono {
    /** Pide el micrófono; cerrar lo devuelto lo devuelve. */
    suspend fun reservar(): AutoCloseable
}

/**
 * [PuertoMicrofono] sobre un contador de reservas que mira [EscuchaContinua] ([pausada]). Varias reservas a la vez
 * cuentan: la escucha vuelve cuando se cierra la última. Tras pedirla espera [margenMs]: la escucha tarda como mucho
 * una lectura del micrófono (100 ms) en notar la pausa y soltarlo.
 */
@Singleton
class PausaMicrofono internal constructor(
    private val margenMs: Long,
) : PuertoMicrofono {
    @Inject
    constructor() : this(MARGEN_MS)

    private val reservas = MutableStateFlow(0)

    /** `true` mientras alguien tiene reservado el micrófono: la escucha continua no debe abrirlo. */
    val pausada: Flow<Boolean> = reservas.map { it > 0 }.distinctUntilChanged()

    override suspend fun reservar(): AutoCloseable {
        reservas.update { it + 1 }
        val liberada = AtomicBoolean(false)
        val reserva =
            AutoCloseable {
                if (liberada.compareAndSet(false, true)) reservas.update { it - 1 }
            }
        try {
            delay(margenMs)
        } catch (e: CancellationException) {
            reserva.close()
            throw e
        }
        return reserva
    }

    private companion object {
        const val MARGEN_MS = 250L
    }
}
