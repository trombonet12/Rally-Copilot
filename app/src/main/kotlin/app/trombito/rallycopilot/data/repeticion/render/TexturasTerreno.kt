package app.trombito.rallycopilot.data.repeticion.render

import android.graphics.Bitmap
import android.opengl.GLES30
import android.opengl.GLUtils
import app.trombito.rallycopilot.motor.teselas.DecodificadorImagen
import app.trombito.rallycopilot.motor.teselas.LectorPmtiles
import app.trombito.rallycopilot.motor.teselas.MuestreadorTerrarium
import app.trombito.rallycopilot.motor.teselas.ProveedorTeselas
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Clave única de una tesela z/x/y. */
internal fun claveTesela(
    z: Int,
    x: Int,
    y: Int,
): Long = (z.toLong() shl 50) or (x.toLong() shl 25) or y.toLong()

/** Tesela DEM ya en la GPU: textura R32F con las alturas **decodificadas** (metros) y su rango. */
internal class DemGl(
    val textura: Int,
    val lado: Int,
    val minM: Float,
    val maxM: Float,
)

/**
 * Teselas Terrarium del PMTiles de relieve como texturas R32F. La altura se decodifica en CPU (`R·256+G+B/256−32768`)
 * antes de subirla, de modo que el shader interpola metros y nunca bytes RGB. Las ausentes (mar) se cachean como `null`.
 * Caché LRU acotada por número de texturas (1 MB cada una a 512 px); las usadas en el fotograma en curso no se expulsan.
 */
internal class CacheDem(
    private val lector: LectorPmtiles,
    private val decodificador: DecodificadorImagen,
    private val capacidad: Int = CAPACIDAD,
) {
    private class Entrada(
        val dem: DemGl?,
        var fotograma: Int,
    )

    private val mapa = LinkedHashMap<Long, Entrada>(CAPACIDAD, 0.75f, true)
    var decodificadas = 0
        private set

    fun obtener(
        z: Int,
        x: Int,
        y: Int,
        fotograma: Int,
    ): DemGl? {
        val clave = claveTesela(z, x, y)
        mapa[clave]?.let {
            it.fotograma = fotograma
            return it.dem
        }
        val dem = cargar(z, x, y)
        mapa[clave] = Entrada(dem, fotograma)
        return dem
    }

    private fun cargar(
        z: Int,
        x: Int,
        y: Int,
    ): DemGl? {
        val bytes = lector.teselaDescomprimida(z, x, y) ?: return null
        val imagen = decodificador.decodificar(bytes) ?: return null
        if (imagen.ancho != imagen.alto) return null
        decodificadas++
        val buffer = ByteBuffer.allocateDirect(imagen.argb.size * 4).order(ByteOrder.nativeOrder())
        val floats = buffer.asFloatBuffer()
        var min = Float.MAX_VALUE
        var max = -Float.MAX_VALUE
        for (p in imagen.argb) {
            val h = MuestreadorTerrarium.decodificarTerrarium(p).toFloat()
            floats.put(h)
            if (h < min) min = h
            if (h > max) max = h
        }
        floats.rewind()
        val id = IntArray(1)
        GLES30.glGenTextures(1, id, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id[0])
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D,
            0,
            GLES30.GL_R32F,
            imagen.ancho,
            imagen.alto,
            0,
            GLES30.GL_RED,
            GLES30.GL_FLOAT,
            floats,
        )
        // texelFetch no filtra; los parámetros solo evitan una textura «incompleta» en algunos controladores.
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST)
        return DemGl(id[0], imagen.ancho, min, max)
    }

    /** Libera las más antiguas que no se usaron en [fotograma]. */
    fun recortar(fotograma: Int) {
        if (mapa.size <= capacidad) return
        val it = mapa.entries.iterator()
        while (it.hasNext() && mapa.size > capacidad) {
            val e = it.next()
            if (e.value.fotograma < fotograma) {
                e.value.dem?.let { d -> GLES30.glDeleteTextures(1, intArrayOf(d.textura), 0) }
                it.remove()
            }
        }
    }

    val enCache: Int get() = mapa.values.count { it.dem != null }

    fun liberar() {
        mapa.values.forEach { e -> e.dem?.let { GLES30.glDeleteTextures(1, intArrayOf(it.textura), 0) } }
        mapa.clear()
    }

    companion object {
        const val CAPACIDAD = 72
    }
}

/** Textura de satélite en la GPU. */
internal class SatGl(
    val textura: Int,
    var fotograma: Int = 0,
)

/** Satélite elegido para una tesela de terreno: la textura (de la propia tesela o de una antepasada) y su subrecuadro UV. */
internal class SatResuelto(
    val sat: SatGl,
    val offU: Float,
    val offV: Float,
    val escala: Float,
    val niveles: Int,
)

/**
 * Teselas de satélite (JPEG de 256 px) como texturas RGBA con mipmaps. Si la tesela del zoom pedido no existe, cae a la
 * antepasada más cercana (hasta [MAX_ANTEPASADOS] niveles) y devuelve el subrecuadro UV que le corresponde.
 */
internal class CacheSatelite(
    private val proveedor: ProveedorTeselas,
    private val capacidad: Int = CAPACIDAD,
) {
    private val mapa = LinkedHashMap<Long, SatGl?>(CAPACIDAD, 0.75f, true)
    private val resueltos = HashMap<Long, SatResuelto?>()
    var decodificadas = 0
        private set

    fun resolver(
        z: Int,
        x: Int,
        y: Int,
        fotograma: Int,
    ): SatResuelto? {
        val clave = claveTesela(z, x, y)
        if (resueltos.containsKey(clave)) {
            // Hay que mantener viva la textura aunque la resolución esté memorizada.
            return resueltos[clave]?.also { it.sat.fotograma = fotograma }
        }
        var resultado: SatResuelto? = null
        for (k in 0..MAX_ANTEPASADOS) {
            val zz = z - k
            if (zz < ZOOM_MIN) break
            val sat = obtener(zz, x shr k, y shr k, fotograma)
            if (sat != null) {
                val escala = 1f / (1 shl k)
                val mascaraX = (x and ((1 shl k) - 1)).toFloat()
                val mascaraY = (y and ((1 shl k) - 1)).toFloat()
                resultado = SatResuelto(sat, mascaraX * escala, mascaraY * escala, escala, k)
                break
            }
        }
        resueltos[clave] = resultado
        return resultado
    }

    private fun obtener(
        z: Int,
        x: Int,
        y: Int,
        fotograma: Int,
    ): SatGl? {
        val clave = claveTesela(z, x, y)
        if (mapa.containsKey(clave)) return mapa[clave]?.also { it.fotograma = fotograma }
        val sat = cargar(z, x, y)
        sat?.fotograma = fotograma
        mapa[clave] = sat
        return sat
    }

    private fun cargar(
        z: Int,
        x: Int,
        y: Int,
    ): SatGl? {
        val bytes = proveedor.tesela(z, x, y) ?: return null
        val bitmap = decodificarBitmap(bytes) ?: return null
        decodificadas++
        val id = IntArray(1)
        GLES30.glGenTextures(1, id, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id[0])
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap.copiaRgba(), 0)
        bitmap.recycle()
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        return SatGl(id[0])
    }

    private fun Bitmap.copiaRgba(): Bitmap = if (config == Bitmap.Config.ARGB_8888) this else copy(Bitmap.Config.ARGB_8888, false)

    fun recortar(fotograma: Int) {
        if (mapa.size <= capacidad) return
        val it = mapa.entries.iterator()
        var borradas = false
        while (it.hasNext() && mapa.size > capacidad) {
            val e = it.next()
            val sat = e.value
            if (sat == null || sat.fotograma < fotograma) {
                sat?.let { s -> GLES30.glDeleteTextures(1, intArrayOf(s.textura), 0) }
                it.remove()
                borradas = true
            }
        }
        if (borradas) resueltos.clear()
    }

    val enCache: Int get() = mapa.values.count { it != null }

    fun liberar() {
        mapa.values.forEach { e -> e?.let { GLES30.glDeleteTextures(1, intArrayOf(it.textura), 0) } }
        mapa.clear()
        resueltos.clear()
    }

    companion object {
        const val CAPACIDAD = 320
        const val MAX_ANTEPASADOS = 6
        const val ZOOM_MIN = 7
    }
}
