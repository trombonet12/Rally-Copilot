package app.trombito.rallycopilot.data.repeticion.render

import android.opengl.GLES30
import android.opengl.Matrix
import app.trombito.rallycopilot.motor.geo.ProyeccionPlana
import app.trombito.rallycopilot.motor.repeticion.Fotograma
import app.trombito.rallycopilot.motor.repeticion.GuionRepeticion
import app.trombito.rallycopilot.motor.repeticion.Vec3
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sinh
import kotlin.math.sqrt
import kotlin.math.tan

/** Ajustes de la escena (ver docs/investigacion/repeticion-3d.md § 2.3). */
internal data class AjustesEscena(
    val ancho: Int,
    val alto: Int,
    val exageracion: Double,
    val zoomRaiz: Int = 9,
    val zoomMax: Int = 18,
    /** Una tesela se subdivide si la cámara está a menos de `factorLod` lados de ella. */
    val factorLod: Double = 1.3,
    val nieblaPorMetro: Float = 1f / 13_000f,
    val alcanceMaxM: Double = 90_000.0,
)

/** Qué se dibujó en un fotograma (para medir). */
internal class EstadisticasEscena {
    var teselas = 0
    var triangulos = 0L
    var teselasConSatelite = 0
}

/**
 * Escena GLES 3.0: cielo, terreno por teselas Mercator de 65 × 65 vértices levantadas en el shader con el DEM Terrarium
 * (decodificado antes de interpolar), satélite como textura, mar, cinta de la ruta y marcador del coche. Todo se
 * calcula en metros **relativos a la cámara** (la resta se hace en `double` en CPU) para no perder precisión en `float`.
 */
internal class EscenaGl(
    private val guion: GuionRepeticion,
    private val ajustes: AjustesEscena,
    private val dem: CacheDem,
    private val satelite: CacheSatelite,
) {
    private val proy: ProyeccionPlana = guion.proyeccion
    private val stats = EstadisticasEscena()
    val estadisticas: EstadisticasEscena get() = stats

    // Programas y uniformes
    private var pCielo = 0
    private var pTerreno = 0
    private var pMar = 0
    private var pCinta = 0
    private var pPunto = 0
    private val u = HashMap<String, Int>()

    // Geometría
    private var vboMalla = 0
    private var iboMalla = 0
    private var indicesMalla = 0
    private var vboCinta = 0
    private var verticesCinta = 0
    private var texVacia = 0
    private var vaoVacio = 0
    private var vaoMalla = 0
    private var vaoCinta = 0

    // Cámara del fotograma
    private val vp = FloatArray(MATRIZ)
    private val vista = FloatArray(MATRIZ)
    private val proyeccion = FloatArray(MATRIZ)
    private var camX = 0.0
    private var camY = 0.0
    private var camZ = 0.0
    private var indiceFotograma = 0
    private val limitesCache = HashMap<Long, DoubleArray>()

    fun inicializar() {
        pCielo = Shaders.programa(Shaders.CIELO_VERT, Shaders.CIELO_FRAG)
        pTerreno = Shaders.programa(Shaders.TERRENO_VERT, Shaders.TERRENO_FRAG)
        pMar = Shaders.programa(Shaders.MAR_VERT, Shaders.MAR_FRAG)
        pCinta = Shaders.programa(Shaders.CINTA_VERT, Shaders.CINTA_FRAG)
        pPunto = Shaders.programa(Shaders.PUNTO_VERT, Shaders.PUNTO_FRAG)
        val id = IntArray(1)
        GLES30.glGenVertexArrays(1, id, 0)
        vaoVacio = id[0]
        crearMalla()
        crearCinta()
        // Textura 1×1 para cuando una tesela no tiene satélite (el sampler no puede quedar sin textura).
        GLES30.glGenTextures(1, id, 0)
        texVacia = id[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texVacia)
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA, 1, 1, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE,
            ByteBuffer.allocateDirect(4),
        )
    }

    fun liberar() {
        listOf(pCielo, pTerreno, pMar, pCinta, pPunto).forEach { GLES30.glDeleteProgram(it) }
        GLES30.glDeleteBuffers(3, intArrayOf(vboMalla, iboMalla, vboCinta), 0)
        GLES30.glDeleteVertexArrays(3, intArrayOf(vaoVacio, vaoMalla, vaoCinta), 0)
        GLES30.glDeleteTextures(1, intArrayOf(texVacia), 0)
    }

    private fun loc(
        prog: Int,
        nombre: String,
    ): Int = u.getOrPut("$prog/$nombre") { GLES30.glGetUniformLocation(prog, nombre) }

    // ---------------------------------------------------------------- Mallas

    /** Rejilla de 65 × 65 vértices más un anillo de faldón: 67 × 67 (los extremos repiten el borde, bajados). */
    private fun crearMalla() {
        val n = LADO_MALLA
        val v = FloatBuffer.allocate(n * n * 3)
        for (j in 0 until n) {
            for (i in 0 until n) {
                val pi = (i - 1).coerceIn(0, CELDAS)
                val pj = (j - 1).coerceIn(0, CELDAS)
                val faldon = if (i == 0 || j == 0 || i == n - 1 || j == n - 1) 1f else 0f
                v.put(pi.toFloat() / CELDAS).put(pj.toFloat() / CELDAS).put(faldon)
            }
        }
        v.rewind()
        val idx = ShortBuffer.allocate((n - 1) * (n - 1) * 6)
        for (j in 0 until n - 1) {
            for (i in 0 until n - 1) {
                val a = (j * n + i).toShort()
                val b = (j * n + i + 1).toShort()
                val c = ((j + 1) * n + i).toShort()
                val d = ((j + 1) * n + i + 1).toShort()
                idx.put(a).put(c).put(b).put(b).put(c).put(d)
            }
        }
        idx.rewind()
        indicesMalla = (n - 1) * (n - 1) * 6
        val ids = IntArray(3)
        GLES30.glGenBuffers(2, ids, 0)
        vboMalla = ids[0]
        iboMalla = ids[1]
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboMalla)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, v.capacity() * 4, v, GLES30.GL_STATIC_DRAW)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, iboMalla)
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, idx.capacity() * 2, idx, GLES30.GL_STATIC_DRAW)
        val vao = IntArray(1)
        GLES30.glGenVertexArrays(1, vao, 0)
        vaoMalla = vao[0]
        GLES30.glBindVertexArray(vaoMalla)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboMalla)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 12, 0)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, iboMalla)
        GLES30.glBindVertexArray(0)
    }

    /** Cinta: tira de triángulos con dos vértices por punto (lado −1 y +1); la anchura se resuelve en el shader. */
    private fun crearCinta() {
        val ruta = guion.ruta
        val n = ruta.size
        verticesCinta = n * 2
        val buf = ByteBuffer.allocateDirect(verticesCinta * FLOATS_CINTA * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        for (i in 0 until n) {
            val a = ruta[max(i - 1, 0)]
            val b = ruta[min(i + 1, n - 1)]
            val tx = b.x - a.x
            val ty = b.y - a.y
            val l = hypot(tx, ty).coerceAtLeast(1e-6)
            val nx = (-ty / l).toFloat()
            val ny = (tx / l).toFloat()
            val p = ruta[i]
            for (lado in floatArrayOf(-1f, 1f)) {
                buf.put(p.x.toFloat()).put(p.y.toFloat()).put(p.z.toFloat())
                buf.put(nx).put(ny).put(lado).put(p.distanciaM.toFloat())
                buf.put(p.velocidadMs.toFloat())
            }
        }
        buf.rewind()
        val id = IntArray(1)
        GLES30.glGenBuffers(1, id, 0)
        vboCinta = id[0]
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboCinta)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, buf.capacity() * 4, buf, GLES30.GL_STATIC_DRAW)
        GLES30.glGenVertexArrays(1, id, 0)
        vaoCinta = id[0]
        GLES30.glBindVertexArray(vaoCinta)
        val paso = FLOATS_CINTA * 4
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, paso, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 4, GLES30.GL_FLOAT, false, paso, 12)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 1, GLES30.GL_FLOAT, false, paso, 28)
        GLES30.glBindVertexArray(0)
    }

    // ---------------------------------------------------------------- Fotograma

    /** Dibuja [f] en el framebuffer enlazado actualmente (viewport ya puesto). */
    fun dibujar(
        f: Fotograma,
        indice: Int,
    ) {
        indiceFotograma = indice
        stats.teselas = 0
        stats.triangulos = 0
        stats.teselasConSatelite = 0
        val cam = f.camara
        camX = cam.posicion.x
        camY = cam.posicion.y
        camZ = cam.posicion.z
        val base = base(f)
        GLES30.glClearColor(0.8f, 0.86f, 0.92f, 1f)
        GLES30.glClearDepthf(1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        dibujarCielo(base)
        val seleccion = seleccionar()
        dibujarTerreno(seleccion)
        dibujarMar()
        dibujarCinta(f)
        dibujarCoche(f.coche)
        dem.recortar(indice)
        satelite.recortar(indice)
    }

    private class BaseCamara(
        val adelante: DoubleArray,
        val derecha: DoubleArray,
        val arriba: DoubleArray,
        val tanMedio: Double,
    )

    private fun base(f: Fotograma): BaseCamara {
        val c = f.camara
        var fx = c.objetivo.x - c.posicion.x
        var fy = c.objetivo.y - c.posicion.y
        var fz = c.objetivo.z - c.posicion.z
        val l = sqrt(fx * fx + fy * fy + fz * fz).coerceAtLeast(1e-6)
        fx /= l
        fy /= l
        fz /= l
        // derecha = adelante × Z; arriba = derecha × adelante
        var rx = fy
        var ry = -fx
        var rz = 0.0
        val lr = hypot(rx, ry).coerceAtLeast(1e-6)
        rx /= lr
        ry /= lr
        rz /= lr
        val ux0 = ry * fz - rz * fy
        val uy0 = rz * fx - rx * fz
        val uz0 = rx * fy - ry * fx
        val a = Math.toRadians(c.alabeoGrados)
        val ca = cos(a)
        val sa = kotlin.math.sin(a)
        val ux = ux0 * ca + rx * sa
        val uy = uy0 * ca + ry * sa
        val uz = uz0 * ca + rz * sa
        val rx2 = rx * ca - ux0 * sa
        val ry2 = ry * ca - uy0 * sa
        val rz2 = rz * ca - uz0 * sa
        Matrix.setLookAtM(vista, 0, 0f, 0f, 0f, fx.toFloat(), fy.toFloat(), fz.toFloat(), ux.toFloat(), uy.toFloat(), uz.toFloat())
        val aspecto = ajustes.ancho.toFloat() / ajustes.alto
        Matrix.perspectiveM(proyeccion, 0, c.campoVisionGrados.toFloat(), aspecto, NEAR, FAR)
        Matrix.multiplyMM(vp, 0, proyeccion, 0, vista, 0)
        val tanMedio = tan(Math.toRadians(c.campoVisionGrados) / 2)
        return BaseCamara(doubleArrayOf(fx, fy, fz), doubleArrayOf(rx2, ry2, rz2), doubleArrayOf(ux, uy, uz), tanMedio)
    }

    private fun dibujarCielo(b: BaseCamara) {
        GLES30.glUseProgram(pCielo)
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthMask(false)
        v3(loc(pCielo, "uAdelante"), b.adelante)
        v3(loc(pCielo, "uDerecha"), b.derecha)
        v3(loc(pCielo, "uArriba"), b.arriba)
        GLES30.glUniform2f(
            loc(pCielo, "uTanMedio"),
            (b.tanMedio * ajustes.ancho / ajustes.alto).toFloat(),
            b.tanMedio.toFloat(),
        )
        GLES30.glUniform3f(loc(pCielo, "uSol"), SOL_X, SOL_Y, SOL_Z)
        GLES30.glBindVertexArray(vaoVacio)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)
        GLES30.glDepthMask(true)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
    }

    private fun v3(
        l: Int,
        v: DoubleArray,
    ) = GLES30.glUniform3f(l, v[0].toFloat(), v[1].toFloat(), v[2].toFloat())

    // ---------------------------------------------------------------- Selección de teselas

    private class Sel(
        val z: Int,
        val x: Int,
        val y: Int,
        val lim: DoubleArray,
        val demGl: DemGl,
        val demRect: FloatArray,
    )

    /** Límites locales de una tesela: x0, x1 (este), ySur, yNorte. */
    private fun limites(
        z: Int,
        x: Int,
        y: Int,
    ): DoubleArray =
        limitesCache.getOrPut(claveTesela(z, x, y)) {
            val n = (1L shl z).toDouble()
            fun lon(tx: Int) = tx / n * 360.0 - 180.0

            fun lat(ty: Int) = Math.toDegrees(atan(sinh(PI * (1.0 - 2.0 * ty / n))))
            doubleArrayOf(
                proy.xDeLon(lon(x)),
                proy.xDeLon(lon(x + 1)),
                proy.yDeLat(lat(y + 1)),
                proy.yDeLat(lat(y)),
            )
        }

    private fun seleccionar(): List<Sel> {
        val resultado = ArrayList<Sel>()
        val p = proy.aPunto(camX, camY)
        val n = (1 shl ajustes.zoomRaiz).toDouble()
        val cx = ((p.lon + 180.0) / 360.0 * n).toInt()
        val rad = Math.toRadians(p.lat)
        val cy = ((1.0 - Math.log(tan(rad) + 1.0 / cos(rad)) / PI) / 2.0 * n).toInt()
        val lado = limites(ajustes.zoomRaiz, cx, cy).let { it[1] - it[0] }
        val r = kotlin.math.ceil(ajustes.alcanceMaxM / lado).toInt()
        for (ty in (cy - r)..(cy + r)) {
            for (tx in (cx - r)..(cx + r)) {
                if (tx >= 0 && ty >= 0 && tx < n && ty < n) visitar(ajustes.zoomRaiz, tx, ty, resultado)
            }
        }
        return resultado
    }

    private fun visitar(
        z: Int,
        x: Int,
        y: Int,
        destino: MutableList<Sel>,
    ) {
        val lim = limites(z, x, y)
        val ex = ajustes.exageracion
        // Recorte barato con el rango vertical de toda la isla antes de cargar nada.
        if (fueraDePantalla(lim, Z_MIN_ISLA * ex, Z_MAX_ISLA * ex)) return
        val demZ = min(z, ZOOM_DEM)
        val sh = z - demZ
        val d = dem.obtener(demZ, x shr sh, y shr sh, indiceFotograma) ?: return
        val zMin = min(d.minM.toDouble(), 0.0) * ex
        val zMax = d.maxM.toDouble() * ex
        if (fueraDePantalla(lim, zMin, zMax)) return
        val dist = distanciaCaja(lim, zMin, zMax)
        if (dist > ajustes.alcanceMaxM) return
        val ladoM = lim[1] - lim[0]
        if (z < ajustes.zoomMax && dist < ajustes.factorLod * ladoM) {
            for (dy in 0..1) for (dx in 0..1) visitar(z + 1, x * 2 + dx, y * 2 + dy, destino)
        } else {
            val k = 1f / (1 shl sh)
            val rect =
                floatArrayOf(
                    (x and ((1 shl sh) - 1)) * k,
                    (y and ((1 shl sh) - 1)) * k,
                    k,
                    k,
                )
            destino += Sel(z, x, y, lim, d, rect)
        }
    }

    private fun distanciaCaja(
        lim: DoubleArray,
        zMin: Double,
        zMax: Double,
    ): Double {
        val dx = max(max(lim[0] - camX, camX - lim[1]), 0.0)
        val dy = max(max(lim[2] - camY, camY - lim[3]), 0.0)
        val dz = max(max(zMin - camZ, camZ - zMax), 0.0)
        return sqrt(dx * dx + dy * dy + dz * dz)
    }

    private val esquinas = FloatArray(4)
    private val clip = FloatArray(4)

    /** `true` si las 8 esquinas de la caja quedan fuera de un mismo plano del frustum. */
    private fun fueraDePantalla(
        lim: DoubleArray,
        zMin: Double,
        zMax: Double,
    ): Boolean {
        var todasFuera = 63
        for (i in 0 until 8) {
            esquinas[0] = ((if (i and 1 == 0) lim[0] else lim[1]) - camX).toFloat()
            esquinas[1] = ((if (i and 2 == 0) lim[2] else lim[3]) - camY).toFloat()
            esquinas[2] = ((if (i and 4 == 0) zMin else zMax) - camZ).toFloat()
            esquinas[3] = 1f
            Matrix.multiplyMV(clip, 0, vp, 0, esquinas, 0)
            val w = clip[3]
            var codigo = 0
            if (clip[0] < -w) codigo = codigo or 1
            if (clip[0] > w) codigo = codigo or 2
            if (clip[1] < -w) codigo = codigo or 4
            if (clip[1] > w) codigo = codigo or 8
            if (clip[2] < -w) codigo = codigo or 16
            if (clip[2] > w) codigo = codigo or 32
            todasFuera = todasFuera and codigo
        }
        return todasFuera != 0
    }

    // ---------------------------------------------------------------- Terreno y mar

    private fun dibujarTerreno(seleccion: List<Sel>) {
        GLES30.glUseProgram(pTerreno)
        GLES30.glBindVertexArray(vaoMalla)
        GLES30.glUniformMatrix4fv(loc(pTerreno, "uVP"), 1, false, vp, 0)
        GLES30.glUniform1f(loc(pTerreno, "uZCam"), camZ.toFloat())
        GLES30.glUniform1f(loc(pTerreno, "uExag"), ajustes.exageracion.toFloat())
        GLES30.glUniform1f(loc(pTerreno, "uNiebla"), ajustes.nieblaPorMetro)
        GLES30.glUniform3f(loc(pTerreno, "uSol"), SOL_X, SOL_Y, SOL_Z)
        GLES30.glUniform1i(loc(pTerreno, "uDem"), 0)
        GLES30.glUniform1i(loc(pTerreno, "uSat"), 1)
        for (s in seleccion) {
            val lim = s.lim
            val ancho = lim[1] - lim[0]
            val alto = lim[3] - lim[2]
            GLES30.glUniform2f(loc(pTerreno, "uEsquina"), (lim[0] - camX).toFloat(), (lim[3] - camY).toFloat())
            GLES30.glUniform2f(loc(pTerreno, "uTamano"), ancho.toFloat(), alto.toFloat())
            GLES30.glUniform1f(loc(pTerreno, "uFaldon"), max(FALDON_MIN_M, (ancho * FALDON_REL).toFloat()))
            GLES30.glUniform4f(loc(pTerreno, "uDemRect"), s.demRect[0], s.demRect[1], s.demRect[2], s.demRect[3])
            GLES30.glUniform1f(loc(pTerreno, "uDemLado"), s.demGl.lado.toFloat())
            // Resolver el satélite antes de enlazar: cargar una textura nueva enlaza en la unidad activa.
            val sat = satelite.resolver(s.z, s.x, s.y, indiceFotograma)
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, s.demGl.textura)
            GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
            if (sat != null) {
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, sat.sat.textura)
                val inset = INSET_TEXEL / TEXELS_SAT
                GLES30.glUniform4f(
                    loc(pTerreno, "uSatRect"),
                    sat.offU + inset,
                    sat.offV + inset,
                    sat.escala - 2 * inset,
                    sat.escala - 2 * inset,
                )
                GLES30.glUniform1f(loc(pTerreno, "uTieneSat"), 1f)
                stats.teselasConSatelite++
            } else {
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texVacia)
                GLES30.glUniform1f(loc(pTerreno, "uTieneSat"), 0f)
            }
            GLES30.glDrawElements(GLES30.GL_TRIANGLES, indicesMalla, GLES30.GL_UNSIGNED_SHORT, 0)
            stats.teselas++
            stats.triangulos += indicesMalla / 3
        }
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
    }

    private fun dibujarMar() {
        GLES30.glUseProgram(pMar)
        GLES30.glUniformMatrix4fv(loc(pMar, "uVP"), 1, false, vp, 0)
        GLES30.glUniform1f(loc(pMar, "uZMar"), (-0.6 - camZ).toFloat())
        GLES30.glUniform1f(loc(pMar, "uRadio"), ajustes.alcanceMaxM.toFloat() * 1.3f)
        GLES30.glUniform1f(loc(pMar, "uNiebla"), ajustes.nieblaPorMetro)
        GLES30.glUniform3f(loc(pMar, "uSol"), SOL_X, SOL_Y, SOL_Z)
        GLES30.glBindVertexArray(vaoVacio)
        // El plano se centra en la cámara: el desplazamiento horizontal es cero porque vRel ya es relativo.
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
    }

    // ---------------------------------------------------------------- Cinta y coche

    private fun dibujarCinta(f: Fotograma) {
        val s = (f.progreso * guion.ruta.last().distanciaM).toFloat()
        GLES30.glUseProgram(pCinta)
        GLES30.glBindVertexArray(vaoCinta)
        GLES30.glUniformMatrix4fv(loc(pCinta, "uVP"), 1, false, vp, 0)
        // Los vértices de la cinta están en coordenadas de la proyección; la cámara también.
        GLES30.glUniform3f(loc(pCinta, "uDesfase"), (-camX).toFloat(), (-camY).toFloat(), (-camZ).toFloat())
        GLES30.glUniform1f(loc(pCinta, "uMedioAncho"), MEDIO_ANCHO_CINTA_M)
        val pxMundo = (2.0 * tan(Math.toRadians(f.camara.campoVisionGrados) / 2) / ajustes.alto).toFloat()
        GLES30.glUniform1f(loc(pCinta, "uPxMundo"), pxMundo)
        GLES30.glUniform1f(loc(pCinta, "uMinPx"), MIN_PX_CINTA * ajustes.alto / REF_ALTO)
        GLES30.glUniform1f(loc(pCinta, "uS"), s)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        // Pasada visible.
        GLES30.glDepthFunc(GLES30.GL_LESS)
        GLES30.glUniform1f(loc(pCinta, "uElevar"), 1f)
        GLES30.glUniform1f(loc(pCinta, "uAlfaDetras"), 0.97f)
        GLES30.glUniform1f(loc(pCinta, "uAlfaDelante"), 0.62f)
        GLES30.glUniform1f(loc(pCinta, "uFactor"), 1f)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, verticesCinta)
        // Pasada tapada por una montaña: fantasma tenue.
        GLES30.glDepthFunc(GLES30.GL_GREATER)
        GLES30.glDepthMask(false)
        GLES30.glUniform1f(loc(pCinta, "uElevar"), 0f)
        GLES30.glUniform1f(loc(pCinta, "uFactor"), 0.30f)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, verticesCinta)
        GLES30.glDepthMask(true)
        GLES30.glDepthFunc(GLES30.GL_LESS)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    private fun dibujarCoche(coche: Vec3) {
        GLES30.glUseProgram(pPunto)
        GLES30.glUniformMatrix4fv(loc(pPunto, "uVP"), 1, false, vp, 0)
        GLES30.glUniform3f(
            loc(pPunto, "uPos"),
            (coche.x - camX).toFloat(),
            (coche.y - camY).toFloat(),
            (coche.z - camZ + 4.0).toFloat(),
        )
        GLES30.glUniform1f(loc(pPunto, "uPx"), PX_COCHE * ajustes.alto / REF_ALTO)
        GLES30.glBindVertexArray(vaoVacio)
        GLES30.glDrawArrays(GLES30.GL_POINTS, 0, 1)
    }

    private companion object {
        const val MATRIZ = 16
        const val CELDAS = 64
        const val LADO_MALLA = CELDAS + 3
        const val FLOATS_CINTA = 8
        const val NEAR = 6f
        const val FAR = 150_000f
        const val SOL_X = 0.45f
        const val SOL_Y = -0.55f
        const val SOL_Z = 0.70f
        const val ZOOM_DEM = 13
        const val Z_MIN_ISLA = -20.0
        const val Z_MAX_ISLA = 1_500.0
        const val FALDON_MIN_M = 12f
        const val FALDON_REL = 0.04
        const val INSET_TEXEL = 0.5f
        const val TEXELS_SAT = 256f
        const val MEDIO_ANCHO_CINTA_M = 4.0f
        const val MIN_PX_CINTA = 9f
        const val PX_COCHE = 26f
        const val REF_ALTO = 1920f
    }
}
