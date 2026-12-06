package app.trombito.rallycopilot.ui.comunidad

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

// Iconos de Material (Apache 2.0) y alguno propio, como vectores: no se añade material-icons por unos trazados.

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

/** Iconos de los grupos: sin texto en los controles, cada uno lleva su descripción para TalkBack. */
internal object IconosComunidad {
    /** Varias personas (Material «people»): el grupo. */
    val Grupo: ImageVector by lazy {
        icono(
            "Grupo",
            "M16 11c1.66 0 2.99-1.34 2.99-3S17.66 5 16 5c-1.66 0-3 1.34-3 3s1.34 3 3 3zm-8 0c1.66 0 2.99-1.34 " +
                "2.99-3S9.66 5 8 5C6.34 5 5 6.34 5 8s1.34 3 3 3zm0 2c-2.33 0-7 1.17-7 3.5V19h14v-2.5c0-2.33-4.67-3.5" +
                "-7-3.5zm8 0c-.29 0-.62.02-.97.05 1.16.84 1.97 1.97 1.97 3.45V19h6v-2.5c0-2.33-4.67-3.5-7-3.5z",
        )
    }

    /** Código QR: tres marcas de esquina y unos módulos. Dibujo propio. */
    val Qr: ImageVector by lazy {
        icono(
            "Qr",
            "M3,3 H10 V10 H3Z M5,5 V8 H8 V5Z M14,3 H21 V10 H14Z M16,5 V8 H19 V5Z M3,14 H10 V21 H3Z M5,16 V19 " +
                "H8 V16Z M14,14 H17 V17 H14Z M18,18 H21 V21 H18Z M18,14 H21 V16 H18Z M14,19 H17 V21 H14Z",
        )
    }

    /** Cámara (Material «photo_camera»). */
    val Camara: ImageVector by lazy {
        icono(
            "Camara",
            "M12 12m-3.2 0a3.2 3.2 0 1 0 6.4 0a3.2 3.2 0 1 0 -6.4 0M9 2L7.17 4H4c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 " +
                "2h16c1.1 0 2-.9 2-2V6c0-1.1-.9-2-2-2h-3.17L15 2H9zm3 15c-2.76 0-5-2.24-5-5s2.24-5 5-5 5 2.24 5 " +
                "5-2.24 5-5 5z",
        )
    }

    /** Wi-Fi (Material «wifi»): tres arcos y un punto. */
    val Wifi: ImageVector by lazy {
        icono(
            "Wifi",
            "M1 9l2 2c4.97-4.97 13.03-4.97 18 0l2-2C16.93 2.93 7.08 2.93 1 9zm8 8l3 3 3-3c-1.65-1.66-4.34-1.66-6 0z" +
                " m-4-4l2 2c2.76-2.76 7.24-2.76 10 0l2-2C15.14 9.14 8.87 9.14 5 13z",
        )
    }

    /** Compartir (Material «share»): tres nodos unidos. */
    val Compartir: ImageVector by lazy {
        icono(
            "Compartir",
            "M18 16.08c-.76 0-1.44.3-1.96.77L8.91 12.7c.05-.23.09-.46.09-.7s-.04-.47-.09-.7l7.05-4.11c.54.5 " +
                "1.25.81 2.04.81 1.66 0 3-1.34 3-3s-1.34-3-3-3-3 1.34-3 3c0 .24.04.47.09.7L8.04 9.81C7.5 9.31 6.79 9 " +
                "6 9c-1.66 0-3 1.34-3 3s1.34 3 3 3c.79 0 1.5-.31 2.04-.81l7.12 4.16c-.05.21-.08.43-.08.65 0 1.61 " +
                "1.31 2.92 2.92 2.92s2.92-1.31 2.92-2.92-1.31-2.92-2.92-2.92z",
        )
    }

    /** Enlace (Material «link»). */
    val Enlace: ImageVector by lazy {
        icono(
            "Enlace",
            "M3.9 12c0-1.71 1.39-3.1 3.1-3.1h4V7H7c-2.76 0-5 2.24-5 5s2.24 5 5 5h4v-1.9H7c-1.71 0-3.1-1.39-3.1-3.1" +
                "zM8 13h8v-2H8v2zm9-6h-4v1.9h4c1.71 0 3.1 1.39 3.1 3.1s-1.39 3.1-3.1 3.1h-4V17h4c2.76 0 5-2.24 5-5" +
                "s-2.24-5-5-5z",
        )
    }

    /** Salir (Material «exit_to_app»). */
    val Salir: ImageVector by lazy {
        icono(
            "Salir",
            "M10.09 15.59L11.5 17l5-5-5-5-1.41 1.41L12.67 11H3v2h9.67l-2.58 2.59zM19 3H5c-1.11 0-2 .9-2 2v4h2V5h14" +
                "v14H5v-4H3v4c0 1.1.89 2 2 2h14c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2z",
        )
    }

    /** Bandera de salida (Material «flag», monocromo para teñirla): «Salir juntos», como la bandera del cronómetro. */
    val Bandera: ImageVector by lazy {
        icono("Bandera", "M14.4 6L14 4H5v17h2v-7h5.6l.4 2h7V6z")
    }

    /** Candado (Material «lock»): lo que se queda en los móviles. */
    val Candado: ImageVector by lazy {
        icono(
            "Candado",
            "M18 8h-1V6c0-2.76-2.24-5-5-5S7 3.24 7 6v2H6c-1.1 0-2 .9-2 2v10c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V10" +
                "c0-1.1-.9-2-2-2zm-6 9c-1.1 0-2-.9-2-2s.9-2 2-2 2 .9 2 2-.9 2-2 2zm3.1-9H8.9V6c0-1.71 1.39-3.1 3.1" +
                "-3.1 1.71 0 3.1 1.39 3.1 3.1v2z",
        )
    }

    /** Prohibido (Material «block»): bloquear a un miembro en este móvil. */
    val Bloquear: ImageVector by lazy {
        icono(
            "Bloquear",
            "M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zM4 12c0-4.42 3.58-8 8-8 1.85 0 " +
                "3.55.63 4.9 1.69L5.69 16.9C4.63 15.55 4 13.85 4 12zm8 8c-1.85 0-3.55-.63-4.9-1.69L18.31 7.1C19.37 " +
                "8.45 20 10.15 20 12c0 4.42-3.58 8-8 8z",
        )
    }
}
