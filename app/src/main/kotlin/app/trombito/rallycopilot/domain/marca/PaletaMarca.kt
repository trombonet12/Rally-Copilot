package app.trombito.rallycopilot.domain.marca

/**
 * Colores fijos de la marca sobre carbón de retransmisión, como ARGB. Los usan la interfaz (`ui/theme` los envuelve en
 * `Color`) y los rótulos del vídeo de la repetición, que no pueden depender de `ui/`. El vídeo es siempre oscuro, así
 * que aquí no hay variantes del tema claro.
 */
object PaletaMarca {
    /** Carbón translúcido de las tarjetas y botones que flotan sobre el mapa (90 % de opacidad). */
    const val CARBON_TRANSLUCIDO = 0xE60E0F12.toInt()

    /** Carbón opaco. */
    const val CARBON = 0xFF0E0F12.toInt()

    /** Texto principal sobre el carbón fijo. */
    const val TEXTO_SOBRE_CARBON = 0xFFECEDEF.toInt()

    /** Texto secundario sobre el carbón. */
    const val TEXTO_SECUNDARIO_SOBRE_CARBON = 0xFFBFC3C9.toInt()

    /** Ámbar de la marca sobre el carbón fijo. */
    const val AMBAR_SOBRE_CARBON = 0xFFE5AB46.toInt()

    /** El único rojo de la marca (acento: nunca relleno de tarjeta). */
    const val ROJO_ACENTO = 0xFFE02A32.toInt()

    /** Delta a favor, sobre carbón. */
    const val DELTA_MEJOR = 0xFF3DDC84.toInt()

    /** Delta en contra, sobre carbón. */
    const val DELTA_PEOR = 0xFFFF6B5E.toInt()

    /** Avisos, sobre carbón. */
    const val AVISO = 0xFFFFC94A.toInt()
}
