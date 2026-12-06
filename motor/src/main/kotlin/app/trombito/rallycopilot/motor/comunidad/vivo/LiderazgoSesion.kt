package app.trombito.rallycopilot.motor.comunidad.vivo

/**
 * Quién lidera la sesión en vivo, igual para todos los móviles (DECISIONES § v2.2). Lógica pura con reloj inyectado;
 * una instancia por sesión y móvil, usada desde un solo hilo (la lectura de [lider] es segura desde otros).
 *
 * - **Cesión** ([ceder]): solo vale si la hace el líder actual. Si dos móviles toman el liderazgo a la vez desde el
 *   mismo líder (dos tomas automáticas), gana el de menor autor (orden de texto), así todos acaban en el mismo.
 * - **Afirmación** ([afirmar]): la convocatoria que repite el líder trae quién es; sirve para ponerse al día si se
 *   perdió una cesión (un móvil sin señal). Nunca devuelve el liderazgo a quien ya lo cedió.
 * - **Toma automática** ([evaluar]): si el líder lleva más de [sinSenalMs] sin datos, lo toma el primero de la fila
 *   con datos recientes. Solo lo anuncia quien sale elegido; los demás lo adoptan al recibir la cesión.
 */
class LiderazgoSesion(
    private val reloj: () -> Long,
    liderInicial: String,
    private val sinSenalMs: Long = SIN_SENAL_MS,
) {
    /** El líder actual. */
    @Volatile
    var lider: String = liderInicial
        private set

    /** Líderes que ya cedieron o se dieron por perdidos en esta sesión: una afirmación suya vieja no cuenta. */
    private val anteriores = LinkedHashSet<String>()
    private var predecesor: String? = null
    private var desdeMs: Long = reloj()

    /**
     * El liderazgo pasa de [de] a [a]. Devuelve true si cambió el líder (false si la cesión no vale: no la hace el
     * líder actual, es a sí mismo o pierde el desempate frente a otra toma desde el mismo líder).
     */
    fun ceder(
        de: String,
        a: String,
    ): Boolean {
        val desdeElLider = de == lider
        val tomaConcurrente = de == predecesor && a < lider
        val valida = de != a && a != lider && (desdeElLider || tomaConcurrente)
        if (!valida) return false
        if (desdeElLider) predecesor = de
        cambiar(a)
        return true
    }

    /**
     * [autor] se da como líder (convocatoria del líder). Se adopta salvo que sea el actual o alguien que ya cedió.
     * Devuelve true si cambió el líder.
     */
    fun afirmar(autor: String): Boolean {
        if (autor == lider || autor in anteriores) return false
        predecesor = lider
        cambiar(autor)
        return true
    }

    /**
     * El autor que debe tomar el liderazgo ahora, o null si no toca: el líder tiene datos o lleva menos de
     * [sinSenalMs] sin ellos. Si el líder ni aparece en [fila] cuenta desde que es líder para este móvil.
     */
    fun evaluar(fila: List<CocheMostrado>): String? {
        val actual = lider
        val edadMs = fila.firstOrNull { it.autor == actual }?.edadMs ?: (reloj() - desdeMs)
        return if (edadMs > sinSenalMs) siguiente(fila, actual) else null
    }

    /** El primero de la [fila] (por orden) con datos que no sea [excluir]; sin congelados (más de 60 s sin datos). */
    fun siguiente(
        fila: List<CocheMostrado>,
        excluir: String,
    ): String? = fila.firstOrNull { it.autor != excluir && !it.congelada }?.autor

    private fun cambiar(nuevo: String) {
        anteriores.add(lider)
        anteriores.remove(nuevo)
        lider = nuevo
        desdeMs = reloj()
    }

    companion object {
        /** Sin datos del líder durante más de esto, lo toma el siguiente de la fila. */
        const val SIN_SENAL_MS = 120_000L
    }
}
