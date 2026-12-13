package app.trombito.rallycopilot.data.repeticion.render

import android.graphics.Bitmap
import android.opengl.GLES30
import android.opengl.GLUtils

/**
 * Pone encima de la escena el mapa de bits de los rótulos (`RotulosVideo.bitmap`, del tamaño del vídeo): se sube
 * como textura (RGBA con alfa premultiplicado, que es como lo guarda Android) y se pinta con un triángulo a pantalla
 * completa, sin filtrado, para que el texto salga píxel a píxel como se dibujó. Vive en el contexto GL del render.
 */
internal class CapaRotulos {
    private var programa = 0
    private var vao = 0
    private var textura = 0
    private var subida = false

    fun inicializar() {
        programa = Shaders.programa(VERT, FRAG)
        val id = IntArray(1)
        GLES30.glGenVertexArrays(1, id, 0)
        vao = id[0]
        GLES30.glGenTextures(1, id, 0)
        textura = id[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textura)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
    }

    /** Sube [rotulos] y lo dibuja sobre el framebuffer enlazado (con su viewport ya puesto). */
    fun dibujar(rotulos: Bitmap) {
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textura)
        if (subida) {
            GLUtils.texSubImage2D(GLES30.GL_TEXTURE_2D, 0, 0, 0, rotulos)
        } else {
            GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, rotulos, 0)
            subida = true
        }
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glUseProgram(programa)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(programa, "uRotulos"), 0)
        GLES30.glBindVertexArray(vao)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
    }

    fun liberar() {
        GLES30.glDeleteProgram(programa)
        GLES30.glDeleteVertexArrays(1, intArrayOf(vao), 0)
        GLES30.glDeleteTextures(1, intArrayOf(textura), 0)
    }

    private companion object {
        // Triángulo que cubre la pantalla; la fila 0 del mapa de bits (arriba) cae arriba del vídeo.
        const val VERT = """#version 300 es
out vec2 vUv;
void main() {
    vec2 p = vec2(float((gl_VertexID << 1) & 2), float(gl_VertexID & 2));
    vUv = vec2(p.x, 1.0 - p.y);
    gl_Position = vec4(p * 2.0 - 1.0, 0.0, 1.0);
}
"""
        const val FRAG = """#version 300 es
precision mediump float;
uniform sampler2D uRotulos;
in vec2 vUv;
out vec4 color;
void main() {
    color = texture(uRotulos, vUv);
}
"""
    }
}
