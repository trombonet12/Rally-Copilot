package app.trombito.rallycopilot.data.repeticion.rotulos

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import app.trombito.rallycopilot.motor.repeticion.Fotograma
import kotlin.math.max
import kotlin.math.roundToInt

private const val FRACCION_MARCA_TARJETA = 0.11f
private const val MARGEN_SUCIO = 8f

/**
 * Renderizador de los rótulos WRC (§ 1.3) que van encima del 3D: crono, delta, sectores, velocidad, nota, nombre del
 * tramo y placa de carretera, perfil de altitud animado, balizas, marca y tarjeta final, dibujados en 2D con
 * `android.graphics.Canvas` sobre un único [bitmap] transparente del tamaño del vídeo
 * (`formato.ancho × formato.alto × escala`) que el render GL sube como textura.
 *
 * Vertical y horizontal tienen cada uno su disposición ([geometria]) con márgenes seguros para redes sociales.
 * Se crea una vez por vídeo; [dibujar] reutiliza pinceles, trazados y mapa de bits y no crea objetos por fotograma.
 * Solo limpia y repinta las zonas de los rótulos (el perfil estático va en una capa cacheada), no el mapa entero.
 * No es seguro entre hilos: un renderizador por hilo de render.
 */
class RotulosVideo(
    private val datos: DatosRotulos,
    escala: Float = 1f,
) {
    /** Dónde cae cada rótulo (cajas en píxeles del [bitmap]). */
    val geometria: GeometriaRotulos = geometriaRotulos(datos.formato, escala)

    /** Mapa de bits transparente que se redibuja en cada [dibujar]: el mismo objeto siempre. */
    val bitmap: Bitmap =
        Bitmap.createBitmap(geometria.ancho.roundToInt(), geometria.alto.roundToInt(), Bitmap.Config.ARGB_8888)

    private val pizarra = Pizarra(Canvas(bitmap), escala)
    private val mascota: Bitmap? =
        mascotaABitmap(datos.estilo.logo, max(geometria.marca.alto, geometria.tarjeta.alto * FRACCION_MARCA_TARJETA))
    private val juego = RotulosJuego(pizarra, geometria, datos)
    private val perfil = RotuloPerfil(pizarra, geometria, datos.perfil, datos.textos)
    private val rotuloBalizas = RotuloBalizas(pizarra, geometria, datos.textos)
    private val marca = RotuloMarca(pizarra, geometria, datos.textos, mascota)
    private val tarjeta = RotuloTarjeta(pizarra, geometria, datos, mascota)

    // Zonas donde se pinta (cada rótulo dentro de su caja, algo ensanchada): solo se limpian estas, no los 8 MB.
    private val zonasSucias: Array<Caja> =
        (geometria.cajasDeJuego() + geometria.tarjeta).map { it.expandida(MARGEN_SUCIO * escala) }.toTypedArray()

    /** Cuántos textos no cupieron ni reducidos y se acortaron con «…» (0 en los casos normales). */
    val textosAcortados: Int get() = pizarra.textosAcortados

    /**
     * Dibuja los rótulos de [fotograma] (los de `fotograma.rotulos` y la hora de `fotograma.tiempoS`) y las [balizas]
     * ya proyectadas a píxeles, y devuelve el [bitmap] para subirlo como textura. Borra el fotograma anterior.
     * La velocidad solo sale si el estado la trae y `estilo.mostrarVelocidad`; la tarjeta final entra en fundido
     * desde `resumen.desdeS` y sustituye a los rótulos de juego.
     */
    fun dibujar(
        fotograma: Fotograma,
        balizas: BalizasPantalla = SIN_BALIZAS,
    ): Bitmap {
        limpiar()
        val estado = fotograma.rotulos
        val resumen = datos.resumen
        val fundidoTarjeta = if (resumen == null) 0f else opacidadTarjeta(fotograma.tiempoS, resumen.desdeS)
        val opacidadJuego = 1f - fundidoTarjeta
        if (opacidadJuego > 0f) {
            pizarra.alfa = opacidadJuego
            juego.dibujar(estado)
            perfil.dibujar(estado, fotograma.tiempoS)
            rotuloBalizas.dibujar(balizas)
            if (estado.mostrarLogo) marca.dibujar()
        }
        if (fundidoTarjeta > 0f) {
            pizarra.alfa = fundidoTarjeta
            tarjeta.dibujar(estado.mostrarLogo)
        }
        pizarra.alfa = 1f
        return bitmap
    }

    /** Deja todo el [bitmap] transparente (normalmente no hace falta: [dibujar] limpia solo lo que ensució). */
    fun borrarTodo() {
        bitmap.eraseColor(Color.TRANSPARENT)
    }

    /** Libera el [bitmap], las capas del perfil y la mascota; el renderizador no se puede usar después. */
    fun liberar() {
        bitmap.recycle()
        perfil.liberar()
        mascota?.recycle()
    }

    private fun limpiar() {
        rotuloBalizas.borrarAnteriores()
        for (i in zonasSucias.indices) {
            val z = zonasSucias[i]
            pizarra.zona.set(z.izq, z.arriba, z.der, z.abajo)
            pizarra.borrar(pizarra.zona)
        }
    }

    private companion object {
        val SIN_BALIZAS = BalizasPantalla(1)
    }
}
