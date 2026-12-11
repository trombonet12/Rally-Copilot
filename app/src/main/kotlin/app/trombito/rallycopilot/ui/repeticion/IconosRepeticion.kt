package app.trombito.rallycopilot.ui.repeticion

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

private const val LADO = 24f

private fun icono(
    nombre: String,
    trazado: String,
): ImageVector =
    ImageVector
        .Builder(
            name = nombre,
            defaultWidth = LADO.dp,
            defaultHeight = LADO.dp,
            viewportWidth = LADO,
            viewportHeight = LADO,
        ).apply { addPath(pathData = addPathNodes(trazado), fill = SolidColor(Color.Black)) }
        .build()

/** Iconos de Material (Apache 2.0) de la pantalla de repetición, como vectores propios (sin material-icons). */
internal object IconosRepeticion {
    /** Claqueta de cine (Material «movie»): la entrada «Repetición». */
    val Claqueta: ImageVector by lazy {
        icono(
            "Claqueta",
            "M18 4l2 4h-3l-2-4h-2l2 4h-3l-2-4H8l2 4H7L5 4H4c-1.1 0-1.99.9-1.99 2L2 18c0 1.1.9 2 2 2h16c1.1 0 " +
                "2-.9 2-2V4h-4z",
        )
    }

    /** Reproducir (Material «play_arrow»). */
    val Reproducir: ImageVector by lazy { icono("Reproducir", "M8 5v14l11-7z") }

    /** Guardar en el dispositivo (Material «save_alt»): la galería. */
    val Galeria: ImageVector by lazy {
        icono(
            "Galeria",
            "M19 12v7H5v-7H3v7c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2v-7h-2zm-6 .67l2.59-2.58L17 11.5l-5 5-5-5 " +
                "1.41-1.41L11 12.67V3h2z",
        )
    }

    /** Compartir (Material «share»). */
    val Compartir: ImageVector by lazy {
        icono(
            "Compartir",
            "M18 16.08c-.76 0-1.44.3-1.96.77L8.91 12.7c.05-.23.09-.46.09-.7s-.04-.47-.09-.7l7.05-4.11c.54.5 " +
                "1.25.81 2.04.81 1.66 0 3-1.34 3-3s-1.34-3-3-3-3 1.34-3 3c0 .24.04.47.09.7L8.04 9.81C7.5 9.31 " +
                "6.79 9 6 9c-1.66 0-3 1.34-3 3s1.34 3 3 3c.79 0 1.5-.31 2.04-.81l7.12 4.16c-.05.21-.08.43-.08.65 " +
                "0 1.61 1.31 2.92 2.92 2.92s2.92-1.31 2.92-2.92-1.31-2.92-2.92-2.92z",
        )
    }

    /** Nota musical (Material «music_note»). */
    val Musica: ImageVector by lazy {
        icono("Musica", "M12 3v10.55c-.59-.34-1.27-.55-2-.55-2.21 0-4 1.79-4 4s1.79 4 4 4 4-1.79 4-4V7h4V3h-6z")
    }

    /** Candado (Material «lock»): zonas privadas. */
    val Candado: ImageVector by lazy {
        icono(
            "Candado",
            "M18 8h-1V6c0-2.76-2.24-5-5-5S7 3.24 7 6v2H6c-1.1 0-2 .9-2 2v10c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V10" +
                "c0-1.1-.9-2-2-2zm-6 9c-1.1 0-2-.9-2-2s.9-2 2-2 2 .9 2 2-.9 2-2 2zm3.1-9H8.9V6c0-1.71 1.39-3.1 " +
                "3.1-3.1 1.71 0 3.1 1.39 3.1 3.1v2z",
        )
    }

    /** Tijeras (Material «content_cut»): recorte de inicio y fin. */
    val Tijeras: ImageVector by lazy {
        icono(
            "Tijeras",
            "M9.64 7.64c.23-.5.36-1.05.36-1.64 0-2.21-1.79-4-4-4S2 3.79 2 6s1.79 4 4 4c.59 0 1.14-.13 " +
                "1.64-.36L10 12l-2.36 2.36C7.14 14.13 6.59 14 6 14c-2.21 0-4 1.79-4 4s1.79 4 4 4 4-1.79 " +
                "4-4c0-.59-.13-1.14-.36-1.64L12 14l7 7h3v-1L9.64 7.64zM6 8c-1.1 0-2-.89-2-2s.9-2 2-2 2 .89 " +
                "2 2-.9 2-2 2zm0 12c-1.1 0-2-.89-2-2s.9-2 2-2 2 .89 2 2-.9 2-2 2zm6-7.5c-.28 0-.5-.22-.5-.5" +
                "s.22-.5.5-.5.5.22.5.5-.22.5-.5.5zM19 3l-6 6 2 2 7-7V3z",
        )
    }

    /** Móvil en vertical (Material «crop_portrait»). */
    val Vertical: ImageVector by lazy {
        icono(
            "Vertical",
            "M17 3H7c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h10c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2zm0 16H7V5h10v14z",
        )
    }

    /** Móvil en horizontal (Material «crop_landscape»). */
    val Horizontal: ImageVector by lazy {
        icono(
            "Horizontal",
            "M19 5H5c-1.1 0-2 .9-2 2v10c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2V7c0-1.1-.9-2-2-2zm0 12H5V7h14v10z",
        )
    }

    /** Wi-Fi (Material «wifi»). */
    val Wifi: ImageVector by lazy {
        icono(
            "Wifi",
            "M1 9l2 2c4.97-4.97 13.03-4.97 18 0l2-2C16.93 2.93 7.08 2.93 1 9zm8 8l3 3 3-3c-1.65-1.66-4.34-1.66" +
                "-6 0zm-4-4l2 2c2.76-2.76 7.24-2.76 10 0l2-2C15.14 9.14 8.87 9.14 5 13z",
        )
    }
}
