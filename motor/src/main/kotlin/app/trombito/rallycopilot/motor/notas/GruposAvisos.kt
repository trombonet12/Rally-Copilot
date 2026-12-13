package app.trombito.rallycopilot.motor.notas

/**
 * Avisos sueltos consecutivos del mismo tipo ([TipoAviso.plural] no nulo) y seguidos (ver [GruposAvisos]) que el
 * copiloto canta de una vez («grupo de tres semáforos en ciento veinte»). Siempre hay al menos dos [avisos]; el
 * grupo se canta en el punto del primero y [abarcaM] es la distancia hasta el último.
 */
class GrupoAvisos internal constructor(
    val avisos: List<ElementoHoja.DeAviso>,
) {
    init {
        require(avisos.size >= 2) { "Un grupo tiene al menos dos avisos" }
    }

    /** El primer aviso: da la posición y el id estable del grupo. */
    val primero: ElementoHoja.DeAviso get() = avisos.first()

    val tipo: TipoAviso get() = primero.aviso.tipo

    val posicionM: Double get() = primero.posicionM

    /** Metros desde el primer aviso hasta el último. */
    val abarcaM: Double get() = avisos.last().posicionM - posicionM

    /** Cuántos avisos tiene el grupo (2 o más). */
    val cantidad: Int get() = avisos.size

    private val plural: String get() = checkNotNull(tipo.plural) { "El tipo $tipo no se agrupa" }

    /**
     * Lo que se canta: el número en palabras y el tipo en plural («grupo de tres semáforos»). Los resaltos, badenes y
     * bandas sonoras llevan «cuidado» delante, como el resalto suelto («cuidado, grupo de tres resaltos»).
     */
    val frase: String
        get() {
            val grupo = "grupo de ${FrasesNota.enPalabras(cantidad)} $plural"
            return if (tipo.esCuidado || tipo == TipoAviso.BANDAS_SONORAS) "cuidado, $grupo" else grupo
        }

    /** La forma corta para pantalla («3 resaltos»). */
    val fraseCorta: String get() = "$cantidad $plural"
}

/**
 * Agrupación de avisos de la hoja que se repiten muy seguidos. La hoja no cambia (cada aviso conserva su elemento y su
 * id para el mapa y el carrete): quien canta pide el grupo de un aviso y canta solo el del primero.
 *
 * Regla: avisos **consecutivos** de la hoja (sin otro aviso ni nota entre ellos), del **mismo tipo** agrupable y con
 * [SEPARACION_MAX_M] o menos entre uno y el siguiente forman un grupo. Un grupo no abarca más de [ABARCA_MAX_M]
 * desde su primer aviso (la distancia se canta con tope y una cadena de semáforos de varios kilómetros se vuelve a
 * anunciar).
 */
object GruposAvisos {
    /** Separación máxima (m) entre dos avisos seguidos del mismo tipo para que sean del mismo grupo. */
    const val SEPARACION_MAX_M = 250.0

    /** Distancia máxima (m) del primer al último aviso de un grupo. */
    const val ABARCA_MAX_M = 500.0

    /** Los grupos (de dos avisos o más) de [elementos], ordenados por posición, en orden de hoja. */
    fun de(elementos: List<ElementoHoja>): List<GrupoAvisos> {
        val grupos = ArrayList<GrupoAvisos>()
        var actual = ArrayList<ElementoHoja.DeAviso>()

        fun cerrar() {
            if (actual.size >= 2) grupos.add(GrupoAvisos(actual))
            actual = ArrayList()
        }
        for (elemento in elementos) {
            val aviso = elemento as? ElementoHoja.DeAviso
            if (aviso == null || !sigue(actual, aviso)) cerrar()
            if (aviso != null && aviso.aviso.tipo.plural != null) actual.add(aviso)
        }
        cerrar()
        return grupos
    }

    /**
     * El grupo al que pertenece [aviso] dentro de [elementos] (ordenados por posición), o `null` si va suelto o no está
     * en la hoja. Solo mira la cadena de avisos vecinos, no recorre toda la hoja.
     */
    fun deAviso(
        elementos: List<ElementoHoja>,
        aviso: ElementoHoja.DeAviso,
    ): GrupoAvisos? {
        val indice = indiceDe(elementos, aviso)
        if (indice < 0 || aviso.aviso.tipo.plural == null) return null
        var desde = indice
        while (desde > 0 && contiguo(elementos[desde - 1], elementos[desde])) desde--
        var hasta = indice
        while (hasta < elementos.size - 1 && contiguo(elementos[hasta], elementos[hasta + 1])) hasta++
        return de(elementos.subList(desde, hasta + 1)).firstOrNull { aviso in it.avisos }
    }

    /** `true` si [aviso] continúa el grupo en construcción [actual] (o este está vacío). */
    private fun sigue(
        actual: List<ElementoHoja.DeAviso>,
        aviso: ElementoHoja.DeAviso,
    ): Boolean =
        actual.isEmpty() ||
            (
                actual.last().aviso.tipo == aviso.aviso.tipo &&
                    aviso.posicionM - actual.last().posicionM <= SEPARACION_MAX_M &&
                    aviso.posicionM - actual.first().posicionM <= ABARCA_MAX_M
            )

    /** Dos elementos seguidos de la hoja que podrían ir en el mismo grupo (sin el tope de [ABARCA_MAX_M]). */
    private fun contiguo(
        a: ElementoHoja,
        b: ElementoHoja,
    ): Boolean =
        a is ElementoHoja.DeAviso &&
            b is ElementoHoja.DeAviso &&
            a.aviso.tipo == b.aviso.tipo &&
            a.aviso.tipo.plural != null &&
            b.posicionM - a.posicionM <= SEPARACION_MAX_M

    /** Índice de [aviso] en [elementos] (ordenados por posición), o −1 si no está. */
    private fun indiceDe(
        elementos: List<ElementoHoja>,
        aviso: ElementoHoja.DeAviso,
    ): Int {
        var bajo = 0
        var alto = elementos.size
        while (bajo < alto) {
            val medio = (bajo + alto) ushr 1
            if (elementos[medio].posicionM < aviso.posicionM) bajo = medio + 1 else alto = medio
        }
        var i = bajo
        while (i < elementos.size && elementos[i].posicionM == aviso.posicionM && elementos[i] != aviso) i++
        return if (i < elementos.size && elementos[i] == aviso) i else -1
    }
}
