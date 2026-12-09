package app.trombito.rallycopilot.motor.voz

/**
 * Tipo de frase del copiloto. [prioridad] menor = más importante (ALERTA manda sobre MANIOBRA, NOTA, AVISO_VELOCIDAD y
 * CRONO). AVISO_VELOCIDAD (exceso de velocidad y media del tramo) va por detrás de maniobras y notas: un copiloto no
 * regaña por la velocidad antes de cantar la curva.
 */
enum class TipoFrase(
    val prioridad: Int,
    /** Canal de voz por el que habla; `null` en CRONO, que solo suena con los tres canales activos. */
    val canal: CanalVoz?,
) {
    ALERTA(0, CanalVoz.ALERTAS),
    MANIOBRA(1, CanalVoz.RUTA),
    NOTA(2, CanalVoz.NOTAS),
    AVISO_VELOCIDAD(3, CanalVoz.ALERTAS),
    CRONO(4, null),
}

/** Lo que puede decir el copiloto, en tres canales que se activan por separado. */
enum class CanalVoz {
    /** Cosas de la carretera: radares, incidencias, semáforos, resaltos, pasos, cruces, puentes, rasantes y más. */
    ALERTAS,

    /** Las notas de rally: curvas y su escala. */
    NOTAS,

    /** Las indicaciones de navegación (maniobras). */
    RUTA,
}

/**
 * Qué canales de voz tiene activos el copiloto. Vacío = silencio; los tres = completo (el único que deja hablar al
 * cronometraje hablado: deltas y parciales). Valor inmutable: [con] y [alternar] devuelven otro modo.
 */
data class ModoCopiloto(
    val canales: Set<CanalVoz> = emptySet(),
) {
    /** `true` si no hay ningún canal activo. */
    val silencio: Boolean get() = canales.isEmpty()

    /** `true` si están los tres canales activos. */
    val completo: Boolean get() = canales.size == CanalVoz.entries.size

    /** `true` si [canal] está activo. */
    fun activo(canal: CanalVoz): Boolean = canal in canales

    /** Este modo con [canal] activado o desactivado. */
    fun con(
        canal: CanalVoz,
        activo: Boolean,
    ): ModoCopiloto = ModoCopiloto(if (activo) canales + canal else canales - canal)

    /** Este modo con [canal] al revés de como estaba. */
    fun alternar(canal: CanalVoz): ModoCopiloto = con(canal, !activo(canal))

    /** `true` si el modo deja hablar al [canal]. */
    fun permite(canal: CanalVoz): Boolean = canal in canales

    /**
     * `true` si el modo deja hablar a las frases de [tipo]: ALERTA y AVISO_VELOCIDAD van por el canal Alertas, MANIOBRA
     * por Ruta, NOTA por Notas y CRONO solo si están los tres.
     */
    fun permite(tipo: TipoFrase): Boolean = tipo.canal?.let { permite(it) } ?: completo

    /** Como [permite] por tipo, pero respetando el [Frase.canalPropio] (p. ej. un aviso suelto de la hoja). */
    fun permite(frase: Frase): Boolean = frase.canal?.let { permite(it) } ?: completo

    /** Los canales activos separados por comas, en el orden del enum (vacío en silencio); se guarda tal cual. */
    fun codigo(): String = canales.sortedBy { it.ordinal }.joinToString(",") { it.name }

    companion object {
        /** Ningún canal. */
        val SILENCIO = ModoCopiloto()

        /** Los tres canales. */
        val COMPLETO = ModoCopiloto(CanalVoz.entries.toSet())

        /** Solo el canal Alertas. */
        val SOLO_ALERTAS = ModoCopiloto(setOf(CanalVoz.ALERTAS))

        /** Solo el canal Notas. */
        val SOLO_NOTAS = ModoCopiloto(setOf(CanalVoz.NOTAS))

        /** Solo el canal Ruta. */
        val SOLO_RUTA = ModoCopiloto(setOf(CanalVoz.RUTA))

        /** Alertas y Ruta, sin notas (lo que era el modo antiguo «solo alertas»). */
        val ALERTAS_Y_RUTA = ModoCopiloto(setOf(CanalVoz.ALERTAS, CanalVoz.RUTA))

        val POR_DEFECTO = COMPLETO

        /** El modo con esos [canales]. */
        fun de(vararg canales: CanalVoz): ModoCopiloto = ModoCopiloto(canales.toSet())

        /** Lee un [codigo]; `null` si algún canal no se reconoce. La cadena vacía es silencio. */
        fun desdeCodigo(codigo: String?): ModoCopiloto? {
            val canales =
                codigo?.split(',')?.filter { it.isNotBlank() }?.map { nombre ->
                    CanalVoz.entries.firstOrNull { it.name == nombre.trim() }
                }
            return canales?.takeIf { null !in it }?.let { ModoCopiloto(it.filterNotNull().toSet()) }
        }

        /**
         * Los canales equivalentes a un modo de los antiguos de cuatro niveles (`SILENCIO`, `SOLO_ALERTAS`, `NOTAS`,
         * `COMPLETO`): ninguno, alertas y ruta, los tres, los tres. `null` si el nombre no se reconoce.
         */
        fun desdeLegado(nombre: String?): ModoCopiloto? =
            when (nombre) {
                "SILENCIO" -> SILENCIO
                "SOLO_ALERTAS" -> ALERTAS_Y_RUTA
                "NOTAS", "COMPLETO" -> COMPLETO
                else -> null
            }
    }
}

/**
 * Algo que el copiloto puede decir. [id] es estable entre recálculos (identifica la frase aunque cambie el [texto]);
 * [puntoM] es la posición en la traza (m) a la que se refiere, o `null` si no caduca por posición (p. ej. un exceso
 * de velocidad). [cubre] son las ids de todas las notas que la frase canta de una vez (una llamada de curvas
 * encadenadas «izquierda tres y derecha cuatro»; incluye la propia [id]); vacío si es una frase de una sola cosa.
 * [canalPropio] fuerza el canal de voz cuando no es el de su [tipo] (un aviso suelto de la hoja, de tipo NOTA, habla
 * por Alertas).
 */
data class Frase(
    val id: String,
    val texto: String,
    val tipo: TipoFrase,
    val puntoM: Double?,
    val cubre: List<String> = emptyList(),
    val canalPropio: CanalVoz? = null,
) {
    /** Canal por el que habla; `null` en el cronometraje (solo con los tres canales). */
    val canal: CanalVoz? get() = canalPropio ?: tipo.canal
}
