package app.trombito.rallycopilot.motor.notas

/**
 * Longitud mínima (m) de tablero continuo para avisar de un puente. Por debajo, un paso superior o un puentecillo no
 * se canta (decisión de Joan, 2026-12-18): solo los puentes notorios, salvo que crucen agua ([AguaDePuente]).
 */
const val LONGITUD_MINIMA_PUENTE_M = 40.0

/**
 * Distancia máxima (m) de la ruta a la vía con `bridge` para decir que la ruta va por su tablero. Más lejos es un
 * viaducto vecino (la otra calzada, un paso superior) al que el índice de vías llega por su radio de búsqueda de 25 m.
 */
const val RADIO_PUENTE_M = 15.0

/**
 * Criterio de «el puente cruza agua» con lo que traen los datos de vías hoy: solo el nombre de la vía. Los datos
 * (`vias` y `vias-notas`) no traen `waterway` ni ningún atributo de cruce de agua, así que el nombre es una
 * aproximación: no cubre el torrente bajo un puente sin nombre de agua. Para el cruce real hay que ampliar el pipeline
 * de datos (ver `docs/DECISIONES.md`) y sustituir [cruzaAgua] por esa columna; este es el único punto a tocar.
 */
internal object AguaDePuente {
    private val PALABRAS_DE_AGUA =
        Regex(
            "(?<![\\p{L}\\p{N}])(torrent|torrente|riera|rierol|riu|río|rio|barranc|barranco|canal)(?![\\p{L}\\p{N}])",
            RegexOption.IGNORE_CASE,
        )

    /** El [nombre] de la vía nombra un torrente, riera, río, barranco o canal; false si no hay nombre. */
    fun cruzaAgua(nombre: String?): Boolean = !nombre.isNullOrBlank() && PALABRAS_DE_AGUA.containsMatchIn(nombre)
}

/**
 * Sigue un puente a lo largo de las muestras de la ruta (una cada [AlturasRuta.PASO_M] m) y lo da por notorio al
 * llegar a [LONGITUD_MINIMA_PUENTE_M] de tablero continuo o en cuanto la vía tenga nombre de agua. Tramos contiguos
 * con puente son un mismo puente (la longitud se suma); un tramo sin puente lo termina. El aviso va en el punto donde
 * empezó el tablero, aunque se confirme más adelante.
 */
internal class SeguimientoPuente {
    private var inicioM: Double? = null
    private var avisado = false
    private var cruzaAgua = false

    /**
     * Procesa la muestra a [posicionM] m. [enPuente]: la ruta va por una vía con puente (ver el criterio en
     * `LectorTramos`); [nombre], el de esa vía. Devuelve el aviso la única vez que el puente resulta notorio.
     */
    fun actualizar(
        posicionM: Double,
        enPuente: Boolean,
        nombre: String?,
    ): Aviso? {
        if (!enPuente) {
            inicioM = null
            return null
        }
        if (inicioM == null) empezar(posicionM)
        val inicio = inicioM ?: posicionM
        cruzaAgua = cruzaAgua || AguaDePuente.cruzaAgua(nombre)
        // Cada muestra representa PASO_M metros de tablero: el último tramo cuenta entero.
        val largoM = posicionM - inicio + AlturasRuta.PASO_M
        val notorio = cruzaAgua || largoM >= LONGITUD_MINIMA_PUENTE_M
        return if (avisado || !notorio) {
            null
        } else {
            avisado = true
            Aviso(inicio, TipoAviso.PUENTE)
        }
    }

    private fun empezar(posicionM: Double) {
        inicioM = posicionM
        avisado = false
        cruzaAgua = false
    }
}
