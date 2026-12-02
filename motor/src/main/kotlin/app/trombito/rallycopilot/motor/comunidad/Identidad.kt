package app.trombito.rallycopilot.motor.comunidad

import java.security.MessageDigest

/**
 * Los 8 colores de los miembros de un grupo (ARGB opacos). Son tonos medios y saturados con contraste mínimo de 3:1
 * sobre el fondo del mapa claro (#F2EFE9) y sobre el oscuro (#1F2328).
 */
object PaletaMiembros {
    private const val HEX = 16

    val colores: List<Int> =
        listOf(
            0xFFE53935.toInt(), // rojo
            0xFFE65100.toInt(), // naranja
            0xFFA67C00.toInt(), // mostaza
            0xFF2E7D32.toInt(), // verde
            0xFF00838F.toInt(), // turquesa
            0xFF1E88E5.toInt(), // azul
            0xFF7E57C2.toInt(), // violeta
            0xFFD81B60.toInt(), // rosa
        )

    fun contiene(color: Int): Boolean = color in colores

    /** Color por defecto de un [autor] (16 hex): estable, salido de sus dos primeros dígitos. */
    fun colorDe(autor: String): Int = colores[autor.take(2).toInt(HEX) % colores.size]
}

/** Normalización de textos que escribe el usuario o que llegan de otros móviles. */
internal object Texto {
    private val INVISIBLES: Set<Int> =
        setOf(
            Character.CONTROL,
            Character.FORMAT,
            Character.SURROGATE,
            Character.PRIVATE_USE,
            Character.UNASSIGNED,
            Character.LINE_SEPARATOR,
            Character.PARAGRAPH_SEPARATOR,
        ).map { it.toInt() }.toSet()

    /**
     * Quita controles, invisibles y sustitutos sueltos, convierte cada espacio en un espacio simple (sin repetidos
     * ni en los bordes) y corta a [maximo] puntos de código. Es idempotente; puede devolver vacío.
     */
    fun sanear(
        texto: String,
        maximo: Int,
    ): String {
        val limpio = StringBuilder()
        var i = 0
        while (i < texto.length) {
            val cp = texto.codePointAt(i)
            i += Character.charCount(cp)
            val esEspacio = Character.isWhitespace(cp) || Character.isSpaceChar(cp)
            if (esEspacio) {
                if (limpio.isNotEmpty() && limpio.last() != ' ') limpio.append(' ')
            } else if (Character.getType(cp) !in INVISIBLES) {
                limpio.appendCodePoint(cp)
            }
        }
        val recortado = limpio.toString().trim()
        if (recortado.codePointCount(0, recortado.length) <= maximo) return recortado
        return recortado.substring(0, recortado.offsetByCodePoints(0, maximo)).trim()
    }
}

/**
 * Quién es un miembro: su clave pública ([clave], SPKI X.509 en b64u), el [autor] que sale de ella, un [seudonimo]
 * (1–20 caracteres ya saneados) y un [color] de la [PaletaMiembros]. Para construir con datos del usuario, [crear].
 */
data class Identidad(
    val clave: String,
    val seudonimo: String,
    val color: Int,
) {
    /** 16 hex del SHA-256 de la clave pública. */
    val autor: String

    init {
        val spki = Base64Url.decodificarONulo(clave)
        require(spki != null && Verificador.esClaveValida(spki)) { "Clave pública no válida" }
        require(esSeudonimoValido(seudonimo)) { "Seudónimo no válido: 1–$MAX_SEUDONIMO caracteres ya saneados" }
        require(PaletaMiembros.contiene(color)) { "El color no es de la paleta" }
        autor = autorDe(spki)
    }

    /** Clave pública en SPKI X.509 (DER). */
    fun clavePublicaSpki(): ByteArray = Base64Url.decodificar(clave)

    companion object {
        const val MAX_SEUDONIMO = 20
        const val LARGO_AUTOR = 16
        private const val SEUDONIMO_VACIO = "Piloto"

        /** `autor` de una clave pública: los 16 primeros hex (minúsculas) del SHA-256 de su SPKI. */
        fun autorDe(spki: ByteArray): String =
            MessageDigest
                .getInstance("SHA-256")
                .digest(spki)
                .joinToString("") { "%02x".format(it) }
                .take(LARGO_AUTOR)

        /** El seudónimo saneado y cortado a 20; si queda vacío, «Piloto». */
        fun sanearSeudonimo(texto: String): String = Texto.sanear(texto, MAX_SEUDONIMO).ifEmpty { SEUDONIMO_VACIO }

        /** Ya está saneado, no vacío y de a lo sumo 20 caracteres. */
        fun esSeudonimoValido(texto: String): Boolean =
            texto.isNotEmpty() && Texto.sanear(texto, MAX_SEUDONIMO) == texto

        /** Identidad con el seudónimo saneado y, sin [color], el que corresponde al autor. */
        fun crear(
            clavePublicaSpki: ByteArray,
            seudonimo: String,
            color: Int? = null,
        ): Identidad =
            Identidad(
                clave = Base64Url.codificar(clavePublicaSpki),
                seudonimo = sanearSeudonimo(seudonimo),
                color = color ?: PaletaMiembros.colorDe(autorDe(clavePublicaSpki)),
            )
    }
}
