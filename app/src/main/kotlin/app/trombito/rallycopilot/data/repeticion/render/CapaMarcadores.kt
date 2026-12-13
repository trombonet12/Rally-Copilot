package app.trombito.rallycopilot.data.repeticion.render

import android.graphics.Bitmap
import android.opengl.GLES30
import android.opengl.GLUtils

/**
 * Los dos marcadores de la escena (el coche y el fantasma del récord) como imágenes: cada uno es el bitmap del icono
 * de posición que el usuario tiene elegido en la app, subido como textura y pintado como un cuadrado de píxeles de
 * pantalla centrado en el punto y girado según el rumbo. Va encima de todo lo demás (sin prueba de profundidad), con
 * alfa premultiplicado. Vive en el contexto GL del render.
 */
internal class CapaMarcadores(
    private val coche: Bitmap,
    private val fantasma: Bitmap,
    private val anchoVideo: Float,
    private val altoVideo: Float,
) {
    private var programa = 0
    private var vao = 0
    private var texCoche = 0
    private var texFantasma = 0

    fun inicializar() {
        programa = Shaders.programa(VERT, FRAG)
        val id = IntArray(1)
        GLES30.glGenVertexArrays(1, id, 0)
        vao = id[0]
        texCoche = subir(coche)
        texFantasma = subir(fantasma)
    }

    private fun subir(bitmap: Bitmap): Int {
        val id = IntArray(1)
        GLES30.glGenTextures(1, id, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id[0])
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
        return id[0]
    }

    /** Dibuja el marcador del [fantasma] (o del coche) centrado en ([x], [y]) px, girado [anguloRad] y con [alfa]. */
    fun dibujar(
        esFantasma: Boolean,
        x: Float,
        y: Float,
        anguloRad: Float,
        alfa: Float,
    ) {
        val imagen = if (esFantasma) fantasma else coche
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glUseProgram(programa)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, if (esFantasma) texFantasma else texCoche)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(programa, "uImagen"), 0)
        GLES30.glUniform2f(GLES30.glGetUniformLocation(programa, "uCentro"), x, y)
        GLES30.glUniform2f(
            GLES30.glGetUniformLocation(programa, "uMedio"),
            imagen.width / 2f,
            imagen.height / 2f,
        )
        GLES30.glUniform2f(GLES30.glGetUniformLocation(programa, "uPantalla"), anchoVideo, altoVideo)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(programa, "uAngulo"), anguloRad)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(programa, "uAlfa"), alfa)
        GLES30.glBindVertexArray(vao)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
    }

    fun liberar() {
        GLES30.glDeleteProgram(programa)
        GLES30.glDeleteVertexArrays(1, intArrayOf(vao), 0)
        GLES30.glDeleteTextures(2, intArrayOf(texCoche, texFantasma), 0)
    }

    private companion object {
        // Cuadrado de 4 vértices (tira de triángulos); y crece hacia abajo como los píxeles, y el icono apunta arriba.
        const val VERT = """#version 300 es
precision highp float;
uniform vec2 uCentro;      // px, origen arriba a la izquierda
uniform vec2 uMedio;       // medio lado del cuadrado, px
uniform vec2 uPantalla;    // ancho y alto del vídeo, px
uniform float uAngulo;     // giro en sentido horario, rad
out vec2 vUv;
void main() {
    vec2 q = vec2(float(gl_VertexID & 1), float((gl_VertexID >> 1) & 1)) * 2.0 - 1.0;
    vUv = q * 0.5 + 0.5;
    vec2 l = q * uMedio;
    float c = cos(uAngulo);
    float s = sin(uAngulo);
    vec2 p = uCentro + vec2(l.x * c - l.y * s, l.x * s + l.y * c);
    gl_Position = vec4(p.x / uPantalla.x * 2.0 - 1.0, 1.0 - p.y / uPantalla.y * 2.0, 0.0, 1.0);
}
"""
        const val FRAG = """#version 300 es
precision mediump float;
uniform sampler2D uImagen;
uniform float uAlfa;
in vec2 vUv;
out vec4 color;
void main() {
    color = texture(uImagen, vUv) * uAlfa;
}
"""
    }
}
