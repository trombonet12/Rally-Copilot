package app.trombito.rallycopilot.data.repeticion.render

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.opengl.GLES30
import android.opengl.GLUtils
import android.util.Half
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

/** Tesela DEM ya en la GPU: textura R32F de (lado + 4)² con las alturas **decodificadas** (metros) y su rango. */
internal class DemGl(
    val textura: Int,
    /** Lado de los datos de la tesela (512); la textura lleva además dos píxeles de borde copiados de las vecinas. */
    val lado: Int,
    val minM: Float,
    val maxM: Float,
    /** Textura RG16F con el gradiente (m por píxel, diferencias centrales) de cada píxel: normal en 1 lectura. */
    val gradiente: Int,
)

/**
 * Teselas Terrarium del PMTiles de relieve como texturas R32F. La altura se decodifica en CPU (`R·256+G+B/256−32768`)
 * antes de subirla, de modo que el shader interpola metros y nunca bytes RGB. Cada textura lleva **dos píxeles de borde
 * copiado de las teselas vecinas** (o repetido si no existen): así la altura y la normal en el borde de dos teselas
 * contiguas salen idénticas (sin grietas ni bandas). Las ausentes (mar) se cachean como `null`. Caché LRU acotada por
 * número de texturas (1 MB cada una); las usadas en el fotograma en curso no se expulsan. Las alturas en CPU de las
 * últimas [ALTURAS_CPU] teselas se guardan aparte para no decodificar un PNG varias veces como vecina.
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
    private val alturasCpu =
        object : LinkedHashMap<Long, FloatArray?>(ALTURAS_CPU, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, FloatArray?>?): Boolean =
                size > ALTURAS_CPU
        }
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

    /** Alturas (m) de la tesela, por filas desde el noroeste; `null` si no existe. */
    @Suppress("ReturnCount") // cláusulas de guarda: fuera de rango, ya en caché, o decodificar
    private fun alturas(
        z: Int,
        x: Int,
        y: Int,
    ): FloatArray? {
        val n = 1 shl z
        if (y < 0 || y >= n) return null
        val xx = Math.floorMod(x, n)
        val clave = claveTesela(z, xx, y)
        if (alturasCpu.containsKey(clave)) return alturasCpu[clave]
        val bytes = lector.teselaDescomprimida(z, xx, y)
        val imagen = bytes?.let(decodificador::decodificar)?.takeIf { it.ancho == it.alto }
        val h =
            imagen?.let { img ->
                decodificadas++
                FloatArray(img.argb.size) { MuestreadorTerrarium.decodificarTerrarium(img.argb[it]).toFloat() }
            }
        alturasCpu[clave] = h
        return h
    }

    @Suppress("ReturnCount") // cláusulas de guarda: sin tesela, y la textura R32F
    private fun cargar(
        z: Int,
        x: Int,
        y: Int,
    ): DemGl? {
        val propia = alturas(z, x, y) ?: return null
        val lado = kotlin.math.sqrt(propia.size.toDouble()).toInt()
        val ancho = lado + 2 * BORDE
        val vecinas = Array(9) { k -> if (k == CENTRO) propia else alturas(z, x + k % 3 - 1, y + k / 3 - 1) }
        val buffer = ByteBuffer.allocateDirect(ancho * ancho * 4).order(ByteOrder.nativeOrder())
        val floats = buffer.asFloatBuffer()
        val relleno = FloatArray(ancho * ancho)
        for (j in 0 until ancho) {
            for (i in 0 until ancho) {
                val h = alturaConBorde(vecinas, lado, i - BORDE, j - BORDE)
                relleno[j * ancho + i] = h
                floats.put(h)
            }
        }
        val (min, max) = rangoInterior(relleno, ancho, lado)
        floats.rewind()
        val id = IntArray(1)
        GLES30.glGenTextures(1, id, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id[0])
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D,
            0,
            GLES30.GL_R32F,
            ancho,
            ancho,
            0,
            GLES30.GL_RED,
            GLES30.GL_FLOAT,
            floats,
        )
        // texelFetch no filtra; los parámetros solo evitan una textura «incompleta» en algunos controladores.
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST)
        return DemGl(id[0], lado, min, max, subirGradiente(relleno, ancho))
    }

    /** Altura mínima y máxima de los datos propios de la tesela (sin los píxeles de borde copiados de las vecinas). */
    private fun rangoInterior(
        alturas: FloatArray,
        ancho: Int,
        lado: Int,
    ): Pair<Float, Float> {
        var min = Float.MAX_VALUE
        var max = -Float.MAX_VALUE
        for (j in BORDE until lado + BORDE) {
            for (i in BORDE until lado + BORDE) {
                val h = alturas[j * ancho + i]
                min = minOf(min, h)
                max = maxOf(max, h)
            }
        }
        return min to max
    }

    /** Gradiente por diferencias centrales de las alturas con borde, como RG16F con filtro lineal (normal suave). */
    @SuppressLint("HalfFloat") // `Half.toHalf` ya devuelve el short con el medio flotante que espera el buffer RG16F
    private fun subirGradiente(
        h: FloatArray,
        ancho: Int,
    ): Int {
        val buffer = ByteBuffer.allocateDirect(ancho * ancho * 2 * 2).order(ByteOrder.nativeOrder()).asShortBuffer()
        for (j in 0 until ancho) {
            for (i in 0 until ancho) {
                val i0 = maxOf(i - 1, 0)
                val i1 = minOf(i + 1, ancho - 1)
                val j0 = maxOf(j - 1, 0)
                val j1 = minOf(j + 1, ancho - 1)
                buffer.put(Half.toHalf((h[j * ancho + i1] - h[j * ancho + i0]) / (i1 - i0)))
                buffer.put(Half.toHalf((h[j1 * ancho + i] - h[j0 * ancho + i]) / (j1 - j0)))
            }
        }
        buffer.rewind()
        val id = IntArray(1)
        GLES30.glGenTextures(1, id, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id[0])
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D,
            0,
            GLES30.GL_RG16F,
            ancho,
            ancho,
            0,
            GLES30.GL_RG,
            GLES30.GL_HALF_FLOAT,
            buffer,
        )
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        return id[0]
    }

    /** Altura del píxel (px, py) de la tesela central; fuera de ella, de la vecina o del borde más cercano. */
    private fun alturaConBorde(
        vecinas: Array<FloatArray?>,
        lado: Int,
        px: Int,
        py: Int,
    ): Float {
        val dx =
            if (px < 0) {
                0
            } else if (px >= lado) {
                2
            } else {
                1
            }
        val dy =
            if (py < 0) {
                0
            } else if (py >= lado) {
                2
            } else {
                1
            }
        val v = vecinas[dy * 3 + dx]
        return if (v != null) {
            v[Math.floorMod(py, lado) * lado + Math.floorMod(px, lado)]
        } else {
            vecinas[CENTRO]!![px.coerceIn(0, lado - 1) + py.coerceIn(0, lado - 1) * lado]
        }
    }

    /** Libera las más antiguas que no se usaron en [fotograma]. */
    fun recortar(fotograma: Int) {
        if (mapa.size <= capacidad) return
        val it = mapa.entries.iterator()
        while (it.hasNext() && mapa.size > capacidad) {
            val e = it.next()
            if (e.value.fotograma < fotograma) {
                e.value.dem?.let { d -> GLES30.glDeleteTextures(2, intArrayOf(d.textura, d.gradiente), 0) }
                it.remove()
            }
        }
    }

    val enCache: Int get() = mapa.values.count { it.dem != null }

    fun liberar() {
        mapa.values.forEach { e -> e.dem?.let { GLES30.glDeleteTextures(2, intArrayOf(it.textura, it.gradiente), 0) } }
        mapa.clear()
        alturasCpu.clear()
    }

    companion object {
        const val CAPACIDAD = 48
        const val ALTURAS_CPU = 12

        /** Píxeles de borde copiados de las vecinas (la normal necesita dos). */
        private const val BORDE = 2
        private const val CENTRO = 4
    }
}

/** Textura de satélite en la GPU. */
internal class SatGl(
    val textura: Int,
    var fotograma: Int = 0,
)

/** Satélite elegido para una tesela de terreno: la textura (propia o de una antepasada) y su subrecuadro UV. */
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

    @Suppress("LoopWithTooManyJumpStatements") // recorre antepasadas hasta la primera con textura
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

    @Suppress("ReturnCount") // cláusulas de guarda: sin bytes o sin imagen decodificable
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

    private fun Bitmap.copiaRgba(): Bitmap =
        if (config ==
            Bitmap.Config.ARGB_8888
        ) {
            this
        } else {
            copy(Bitmap.Config.ARGB_8888, false)
        }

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
        const val CAPACIDAD = 256
        const val MAX_ANTEPASADOS = 6
        const val ZOOM_MIN = 7
    }
}
