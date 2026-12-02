package app.trombito.rallycopilot.ui.comunidad

import android.graphics.Bitmap
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/** Módulos de un código QR (true = oscuro) en un cuadrado de [lado] × [lado] que ya incluye el margen blanco. */
class MatrizQr(
    val lado: Int,
    private val modulos: BooleanArray,
) {
    init {
        require(modulos.size == lado * lado) { "La matriz debe ser cuadrada" }
    }

    fun oscuro(
        x: Int,
        y: Int,
    ): Boolean = modulos[y * lado + x]

    /** Un píxel por módulo: negro sobre blanco, para escalarlo sin suavizar. */
    fun comoBitmap(): Bitmap {
        val pixeles = IntArray(modulos.size) { if (modulos[it]) NEGRO else BLANCO }
        return Bitmap.createBitmap(pixeles, lado, lado, Bitmap.Config.ARGB_8888)
    }

    private companion object {
        const val NEGRO = 0xFF000000.toInt()
        const val BLANCO = 0xFFFFFFFF.toInt()
    }
}

/** Genera el QR de una invitación con zxing (núcleo, sin Play Services). */
object GeneradorQr {
    private const val MARGEN_MODULOS = 2

    /** La matriz del QR de [texto] (UTF-8, corrección de errores M); lanza si no cabe en un QR. */
    fun matriz(texto: String): MatrizQr {
        val pistas =
            mapOf(
                EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
                EncodeHintType.MARGIN to MARGEN_MODULOS,
                EncodeHintType.CHARACTER_SET to "UTF-8",
            )
        val bits = QRCodeWriter().encode(texto, BarcodeFormat.QR_CODE, 0, 0, pistas)
        require(bits.width == bits.height) { "El QR debe ser cuadrado" }
        val modulos = BooleanArray(bits.width * bits.height) { bits.get(it % bits.width, it / bits.width) }
        return MatrizQr(bits.width, modulos)
    }
}

/** Lee un QR de la luminancia (plano Y) de un fotograma con zxing. */
object LectorQr {
    private val pistas =
        mapOf(
            DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
            DecodeHintType.TRY_HARDER to true,
        )

    /**
     * El texto del QR que haya en [luminancia] (un byte por píxel, filas de [anchoDatos] bytes, [alto] filas), o null
     * si no hay ninguno legible. La imagen útil mide [ancho] × [alto]: [anchoDatos] es mayor si las filas llevan
     * relleno.
     */
    fun decodificar(
        luminancia: ByteArray,
        anchoDatos: Int,
        alto: Int,
        ancho: Int = anchoDatos,
    ): String? {
        val fuente = PlanarYUVLuminanceSource(luminancia, anchoDatos, alto, 0, 0, ancho, alto, false)
        val lector = MultiFormatReader().apply { setHints(pistas) }
        return try {
            lector.decodeWithState(BinaryBitmap(HybridBinarizer(fuente))).text
        } catch (_: ReaderException) {
            null
        } finally {
            lector.reset()
        }
    }
}

/**
 * Analizador de CameraX: cada fotograma se lee con [LectorQr] y, si trae un QR, entrega su texto a [alLeer] (en el hilo
 * del analizador). Siempre cierra el fotograma.
 */
class AnalizadorQr(
    private val alLeer: (String) -> Unit,
) : ImageAnalysis.Analyzer {
    override fun analyze(image: ImageProxy) {
        try {
            val plano = image.planes[0]
            val buffer = plano.buffer
            val datos = ByteArray(buffer.remaining())
            buffer.get(datos)
            LectorQr.decodificar(datos, plano.rowStride, image.height, image.width)?.let(alLeer)
        } finally {
            image.close()
        }
    }
}
