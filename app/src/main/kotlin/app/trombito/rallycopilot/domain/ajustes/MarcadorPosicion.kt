package app.trombito.rallycopilot.domain.ajustes

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Los ocho colores de la paleta cerrada del marcador de posición (principal y acento); [argb] es el color opaco.
 * Son los mismos en la maqueta aprobada de 2.5 y no cambian con el tema: el mapa no sigue el tema de la app.
 */
enum class ColorMarcador(
    val argb: Int,
) {
    LATON(0xFFE5AB46.toInt()),
    ROJO(0xFFD8232A.toInt()),
    BLANCO(0xFFF6F3EA.toInt()),
    AZUL(0xFF2F7DE1.toInt()),
    VERDE(0xFF2FBF71.toInt()),
    NARANJA(0xFFF28C28.toInt()),
    VIOLETA(0xFF8E5BD6.toInt()),
    CARBON(0xFF23262B.toInt()),
    ;

    companion object {
        /** El color con ese nombre guardado; `null` si no existe (copia dañada o paleta futura). */
        fun desdeCodigo(codigo: String?): ColorMarcador? = entries.firstOrNull { it.name == codigo }
    }
}

/**
 * Icono de la posición en el mapa (estilo «Miniatura», 2.5). Joan lo elige en Ajustes; por defecto, [FLECHA]. Cada
 * icono trae sus colores de fábrica ([principalDeFabrica] y [acentoDeFabrica]); [usaAcento] dice si el acento se ve en
 * el dibujo (la flecha solo lleva el principal) y [admiteDorsal] si lleva el dorsal de hasta dos caracteres.
 *
 * Los nombres se guardan en Room: `FLECHA_WRC` (la antigua flecha de rally) ya no existe y se lee como [GALONES]
 * (ver [desdeCodigo]); `COCHE_RALLY` y `CASCO` siguen con su nombre y pasan a los dibujos nuevos.
 */
enum class IconoPosicion(
    val principalDeFabrica: ColorMarcador,
    val acentoDeFabrica: ColorMarcador,
    val admiteDorsal: Boolean = false,
    val usaAcento: Boolean = true,
) {
    FLECHA(ColorMarcador.LATON, ColorMarcador.ROJO, usaAcento = false),
    GALONES(ColorMarcador.LATON, ColorMarcador.ROJO),
    DELTA(ColorMarcador.BLANCO, ColorMarcador.ROJO),
    GOTA(ColorMarcador.AZUL, ColorMarcador.BLANCO),
    CASCO(ColorMarcador.ROJO, ColorMarcador.BLANCO),
    COCHE_RALLY(ColorMarcador.ROJO, ColorMarcador.BLANCO, admiteDorsal = true),
    MONOPLAZA(ColorMarcador.AZUL, ColorMarcador.BLANCO, admiteDorsal = true),
    CLASICO(ColorMarcador.VERDE, ColorMarcador.BLANCO, admiteDorsal = true),
    HELICOPTERO(ColorMarcador.BLANCO, ColorMarcador.ROJO),
    KART(ColorMarcador.NARANJA, ColorMarcador.CARBON, admiteDorsal = true),
    TROMBITO(ColorMarcador.ROJO, ColorMarcador.BLANCO),
    ;

    companion object {
        /** Nombre con el que se guardaba la antigua flecha de rally: hoy es [GALONES]. */
        const val CODIGO_FLECHA_WRC = "FLECHA_WRC"

        /** El icono guardado con ese nombre (el antiguo `FLECHA_WRC` vale [GALONES]); `null` si no existe. */
        fun desdeCodigo(codigo: String): IconoPosicion? =
            if (codigo == CODIGO_FLECHA_WRC) GALONES else entries.firstOrNull { it.name == codigo }
    }
}

/** Contorno del marcador: oscuro (por defecto), claro (ayuda sobre satélite y mapa oscuro) o ninguno. */
enum class ContornoMarcador {
    OSCURO,
    CLARO,
    NINGUNO,
    ;

    companion object {
        fun desdeCodigo(codigo: String?): ContornoMarcador? = entries.firstOrNull { it.name == codigo }
    }
}

/**
 * Alto del icono en el mapa, en dp (sin el margen del halo y la sombra): 56, 68 (por defecto), 80 o 96. Desde la 2.6
 * el mínimo es el que antes era «grande» (56): los tamaños antiguos 40, 48 y 56 se guardaban como `tamano_dp` y se
 * leen con [desdeDpAntiguo] (PEQUENO, NORMAL y GRANDE, que ahora son más grandes).
 */
enum class TamanoMarcador(
    val dp: Int,
) {
    PEQUENO(56),
    NORMAL(68),
    GRANDE(80),
    ENORME(96),
    ;

    companion object {
        fun desdeDp(dp: Int): TamanoMarcador? = entries.firstOrNull { it.dp == dp }

        /** El tamaño que se guardaba antes de la 2.6 como dp (40, 48 o 56); `null` si no es uno de ellos. */
        fun desdeDpAntiguo(dp: Int): TamanoMarcador? =
            when (dp) {
                DP_ANTIGUO_PEQUENO -> PEQUENO
                DP_ANTIGUO_NORMAL -> NORMAL
                DP_ANTIGUO_GRANDE -> GRANDE
                else -> null
            }

        private const val DP_ANTIGUO_PEQUENO = 40
        private const val DP_ANTIGUO_NORMAL = 48
        private const val DP_ANTIGUO_GRANDE = 56
    }
}

/**
 * Cómo se dibuja el marcador de posición. [principal] y [acento] valen `null` cuando se usan los colores de fábrica del
 * icono (se ven con [principalDe] y [acentoDe]); [halo] pone un disco translúcido del color principal bajo el icono;
 * [dorsal] son hasta [DORSAL_MAX] letras o números que solo se pintan en los iconos que lo admiten (ver [dorsalDe]).
 */
data class OpcionesMarcador(
    val principal: ColorMarcador? = null,
    val acento: ColorMarcador? = null,
    val contorno: ContornoMarcador = ContornoMarcador.OSCURO,
    val halo: Boolean = false,
    val tamano: TamanoMarcador = TamanoMarcador.NORMAL,
    val dorsal: String = "",
) {
    init {
        require(dorsal.length <= DORSAL_MAX) { "dorsal de más de $DORSAL_MAX caracteres: $dorsal" }
    }

    fun principalDe(icono: IconoPosicion): ColorMarcador = principal ?: icono.principalDeFabrica

    fun acentoDe(icono: IconoPosicion): ColorMarcador = acento ?: icono.acentoDeFabrica

    /** El dorsal que sale en [icono]: el elegido si el icono lo admite y vacío si no. */
    fun dorsalDe(icono: IconoPosicion): String = if (icono.admiteDorsal) dorsal else ""

    /** Estas opciones con los colores de fábrica del icono (al cambiar de icono se parte de los suyos). */
    fun conColoresDeFabrica(): OpcionesMarcador = copy(principal = null, acento = null)

    companion object {
        const val DORSAL_MAX = 2

        /** El texto como dorsal válido: solo letras y números, en mayúsculas y de hasta [DORSAL_MAX] caracteres. */
        fun limpiarDorsal(texto: String): String = texto.filter(Char::isLetterOrDigit).uppercase().take(DORSAL_MAX)
    }
}

/**
 * Personalización del marcador de posición en este móvil (colores, contorno, halo, tamaño y dorsal). Va en
 * preferencias, no en Room: no hay tabla ni migración. El icono elegido sigue en `AjustesConduccion`.
 */
interface PreferenciasMarcador {
    val opciones: StateFlow<OpcionesMarcador>

    /** Guarda las [opciones] y las publica al instante. */
    fun guardar(opciones: OpcionesMarcador)
}

/** [PreferenciasMarcador] en memoria (pruebas y valor por defecto de quien no necesita persistencia). */
class PreferenciasMarcadorMemoria(
    inicial: OpcionesMarcador = OpcionesMarcador(),
) : PreferenciasMarcador {
    private val estado = MutableStateFlow(inicial)

    override val opciones: StateFlow<OpcionesMarcador> get() = estado

    override fun guardar(opciones: OpcionesMarcador) {
        estado.value = opciones
    }
}
