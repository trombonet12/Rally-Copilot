package app.trombito.rallycopilot.motor.comunidad.vivo

/** Reloj de test: avanza solo cuando el test lo dice. */
internal class RelojFalso(
    var ahoraMs: Long = T0,
) {
    operator fun invoke(): Long = ahoraMs

    fun avanzar(ms: Long) {
        ahoraMs += ms
    }

    companion object {
        const val T0 = 1_700_000_000_000L
    }
}
