package app.trombito.rallycopilot.motor.alertas

/** Partículas en minúscula salvo al principio («Barberà del Vallès»). */
private val PARTICULAS =
    setOf("de", "del", "la", "las", "el", "els", "les", "los", "i", "y", "d", "l", "dels", "por", "en")

private fun String.todoEnMayusculas(): Boolean = any { it.isLetter() } && none { it.isLowerCase() }

/**
 * Los feeds del SCT y de Trafikoa escriben nombres en MAYÚSCULAS («SANT CELONI», «KURTXES(BERANGO)»): los pasa a
 * «Sant Celoni» y «Kurtxes(Berango)». Si ya trae minúsculas lo deja como está.
 */
internal fun aNombrePropio(texto: String): String {
    if (!texto.todoEnMayusculas()) return texto
    val minusculas = texto.lowercase()
    val salida = StringBuilder(minusculas.length)
    var palabra = StringBuilder()
    var primera = true

    fun cerrarPalabra() {
        if (palabra.isEmpty()) return
        val p = palabra.toString()
        salida.append(if (!primera && p in PARTICULAS) p else p.replaceFirstChar { it.uppercase() })
        primera = false
        palabra = StringBuilder()
    }
    for (c in minusculas) {
        if (c.isLetter()) {
            palabra.append(c)
        } else {
            cerrarPalabra()
            salida.append(c)
        }
    }
    cerrarPalabra()
    return salida.toString()
}

/** Referencia de carretera dentro de un texto en mayúsculas («GI-631», «N-I», «AP-8»): se conserva tal cual. */
private val REFERENCIA_VIA = Regex("""\b[A-Z]{1,3}-[A-Z0-9]{1,4}\b""")

/**
 * Una frase escrita toda en MAYÚSCULAS pasa a «Mayúscula inicial y el resto en minúsculas» (conservando las
 * referencias de carretera); si ya trae minúsculas, queda igual.
 */
internal fun aFrase(texto: String): String {
    if (!texto.todoEnMayusculas()) return texto
    val minusculas = texto.lowercase()
    val salida = StringBuilder(minusculas)
    // si minúsculas cambia de largo (casos raros de Unicode) los índices de las referencias ya no valen
    if (minusculas.length == texto.length) {
        REFERENCIA_VIA.findAll(texto).forEach { salida.replace(it.range.first, it.range.last + 1, it.value) }
    }
    return salida.toString().replaceFirstChar { it.uppercase() }
}
