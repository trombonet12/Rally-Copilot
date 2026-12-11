package app.trombito.rallycopilot.motor.teselas

/** Imagen cuadrada o rectangular ya decodificada: un entero ARGB por píxel, por filas desde arriba a la izquierda. */
class ImagenPixeles(
    val ancho: Int,
    val alto: Int,
    val argb: IntArray,
) {
    init {
        require(ancho > 0 && alto > 0) { "Imagen vacía: ${ancho}x$alto" }
        require(argb.size == ancho * alto) { "Píxeles (${argb.size}) distintos de ${ancho}x$alto" }
    }
}

/**
 * Decodifica un PNG (o lo que sea) a píxeles. El motor no decodifica imágenes: en Android lo hace `BitmapFactory` y en
 * los tests `javax.imageio`. Debe devolver los canales sin conversión de color ni premultiplicado (Terrarium guarda
 * datos).
 */
fun interface DecodificadorImagen {
    /** Píxeles de la imagen, o `null` si los bytes no son una imagen válida. */
    fun decodificar(bytes: ByteArray): ImagenPixeles?
}
