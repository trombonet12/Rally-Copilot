package app.trombito.rallycopilot.data.repeticion.render

import android.opengl.GLES30

/** GLSL ES 3.00 de la escena. Todo en metros relativos a la cámara; z hacia arriba. */
internal object Shaders {
    private const val CIELO = """
const vec3 COLOR_HORIZONTE = vec3(0.80, 0.86, 0.92);
const vec3 COLOR_CENIT = vec3(0.13, 0.33, 0.68);
const vec3 COLOR_SOL = vec3(1.0, 0.93, 0.78);
vec3 colorCielo(vec3 dir, vec3 sol) {
    float e = clamp(dir.z, 0.0, 1.0);
    vec3 c = mix(COLOR_HORIZONTE, COLOR_CENIT, pow(e, 0.45));
    float s = max(dot(dir, sol), 0.0);
    c += COLOR_SOL * (0.35 * pow(s, 24.0) + 0.9 * pow(s, 600.0));
    return c;
}
"""

    const val CIELO_VERT = """#version 300 es
out vec2 vNdc;
void main() {
    // Triángulo que cubre la pantalla.
    vec2 p = vec2(float((gl_VertexID << 1) & 2), float(gl_VertexID & 2));
    vNdc = p * 2.0 - 1.0;
    gl_Position = vec4(vNdc, 1.0, 1.0);
}
"""

    val CIELO_FRAG = """#version 300 es
precision highp float;
in vec2 vNdc;
uniform vec3 uDerecha;
uniform vec3 uArriba;
uniform vec3 uAdelante;
uniform vec2 uTanMedio;
uniform vec3 uSol;
out vec4 color;
$CIELO
void main() {
    vec3 dir = normalize(uAdelante + vNdc.x * uTanMedio.x * uDerecha + vNdc.y * uTanMedio.y * uArriba);
    color = vec4(colorCielo(dir, uSol), 1.0);
}
"""

    val TERRENO_VERT = """#version 300 es
precision highp float;
precision highp int;
precision highp sampler2D;
layout(location = 0) in vec3 aUv;          // u (este), v (sur), faldón
uniform mat4 uVP;
uniform vec2 uEsquina;                      // esquina noroeste respecto a la cámara (x, y)
uniform vec2 uTamano;                       // ancho (este) y alto (norte) de la tesela, m
uniform float uZCam;
uniform float uExag;
uniform float uFaldon;
uniform sampler2D uDem;
uniform vec4 uDemRect;                      // desplazamiento y escala UV dentro de la tesela DEM
uniform float uDemLado;
out vec2 vUvSat;
out vec3 vRel;
out vec3 vNormal;
out float vAltura;

float altura(vec2 uv) {
    vec2 t = (uDemRect.xy + uv * uDemRect.zw) * uDemLado - 0.5;
    vec2 i0 = floor(t);
    vec2 f = t - i0;
    ivec2 a = clamp(ivec2(i0), ivec2(0), ivec2(int(uDemLado) - 1));
    ivec2 b = clamp(ivec2(i0) + ivec2(1), ivec2(0), ivec2(int(uDemLado) - 1));
    float h00 = texelFetch(uDem, ivec2(a.x, a.y), 0).r;
    float h10 = texelFetch(uDem, ivec2(b.x, a.y), 0).r;
    float h01 = texelFetch(uDem, ivec2(a.x, b.y), 0).r;
    float h11 = texelFetch(uDem, ivec2(b.x, b.y), 0).r;
    return mix(mix(h00, h10, f.x), mix(h01, h11, f.x), f.y);
}

void main() {
    vec2 uv = aUv.xy;
    float h = altura(uv);
    float paso = 1.0 / 64.0;
    float hE = altura(vec2(min(uv.x + paso, 1.0), uv.y));
    float hW = altura(vec2(max(uv.x - paso, 0.0), uv.y));
    float hS = altura(vec2(uv.x, min(uv.y + paso, 1.0)));
    float hN = altura(vec2(uv.x, max(uv.y - paso, 0.0)));
    float dx = (min(uv.x + paso, 1.0) - max(uv.x - paso, 0.0)) * uTamano.x;
    float dy = (min(uv.y + paso, 1.0) - max(uv.y - paso, 0.0)) * uTamano.y;
    vNormal = normalize(vec3(-(hE - hW) * uExag / dx, (hS - hN) * uExag / dy, 1.0));
    vAltura = h;
    float z = h * uExag - aUv.z * uFaldon;
    vRel = vec3(uEsquina.x + uv.x * uTamano.x, uEsquina.y - uv.y * uTamano.y, z - uZCam);
    vUvSat = uv;
    gl_Position = uVP * vec4(vRel, 1.0);
}
"""

    val TERRENO_FRAG = """#version 300 es
precision highp float;
in vec2 vUvSat;
in vec3 vRel;
in vec3 vNormal;
in float vAltura;
uniform sampler2D uSat;
uniform vec4 uSatRect;
uniform float uTieneSat;
uniform float uNiebla;
uniform vec3 uSol;
uniform float uZCam;
out vec4 color;
$CIELO
const vec3 COLOR_MAR = vec3(0.04, 0.22, 0.36);

vec3 hipsometrico(float h, float pendiente) {
    vec3 bajo = vec3(0.30, 0.38, 0.20);
    vec3 medio = vec3(0.42, 0.38, 0.27);
    vec3 alto = vec3(0.62, 0.60, 0.55);
    vec3 c = mix(bajo, medio, smoothstep(50.0, 500.0, h));
    c = mix(c, alto, smoothstep(600.0, 1300.0, h));
    return mix(c, vec3(0.50, 0.47, 0.42), smoothstep(0.35, 0.9, pendiente));
}

void main() {
    vec3 n = normalize(vNormal);
    float ndl = clamp(dot(n, uSol), 0.0, 1.0);
    vec3 base;
    if (uTieneSat > 0.5) {
        base = texture(uSat, uSatRect.xy + vUvSat * uSatRect.zw).rgb;
    } else {
        base = hipsometrico(vAltura, 1.0 - n.z);
    }
    base *= mix(1.0, ndl / max(uSol.z, 0.3), 0.35);
    float mar = smoothstep(1.2, 0.2, vAltura);
    vec3 c = mix(base, COLOR_MAR, mar);
    float d = length(vRel);
    float espesor = 1.0 + 0.8 * exp(-max(vAltura, 0.0) / 450.0);
    float niebla = 1.0 - exp(-d * uNiebla * espesor);
    vec3 dir = vRel / max(d, 0.001);
    vec3 horizonte = colorCielo(vec3(dir.xy / max(length(dir.xy), 0.001) * 0.999, 0.0), uSol);
    color = vec4(mix(c, horizonte, clamp(niebla, 0.0, 1.0)), 1.0);
}
"""

    val MAR_VERT = """#version 300 es
precision highp float;
uniform mat4 uVP;
uniform float uZMar;      // altura del mar respecto a la cámara
uniform float uRadio;
out vec3 vRel;
void main() {
    vec2 c = vec2(float((gl_VertexID & 1) * 2 - 1), float(((gl_VertexID >> 1) & 1) * 2 - 1));
    vRel = vec3(c * uRadio, uZMar);
    gl_Position = uVP * vec4(vRel, 1.0);
}
"""

    val MAR_FRAG = """#version 300 es
precision highp float;
in vec3 vRel;
uniform float uNiebla;
uniform vec3 uSol;
out vec4 color;
$CIELO
const vec3 COLOR_MAR_CERCA = vec3(0.03, 0.20, 0.34);
const vec3 COLOR_MAR_LEJOS = vec3(0.10, 0.36, 0.52);
void main() {
    float d = length(vRel);
    vec3 dir = vRel / d;
    float rasante = 1.0 - clamp(abs(dir.z) * 4.0, 0.0, 1.0);
    vec3 c = mix(COLOR_MAR_CERCA, COLOR_MAR_LEJOS, rasante);
    c += colorCielo(vec3(dir.xy / max(length(dir.xy), 0.001) * 0.2, abs(dir.z)), uSol) * 0.18 * rasante;
    float niebla = 1.0 - exp(-d * uNiebla * 1.8);
    vec3 horizonte = colorCielo(vec3(dir.xy / max(length(dir.xy), 0.001) * 0.999, 0.0), uSol);
    color = vec4(mix(c, horizonte, clamp(niebla, 0.0, 1.0)), 1.0);
}
"""

    val CINTA_VERT = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aPos;      // metros respecto al origen de la proyección
layout(location = 1) in vec4 aDatos;    // normal izquierda (x, y), lado (-1/+1), distancia de arco
layout(location = 2) in float aVel;
uniform mat4 uVP;
uniform vec3 uDesfase;                  // -posición de la cámara
uniform float uMedioAncho;              // m
uniform float uPxMundo;                 // m por píxel y por metro de distancia
uniform float uMinPx;
uniform float uElevar;
out float vS;
out float vVel;
out float vLado;
void main() {
    vec3 p = aPos + uDesfase;
    float d = length(p);
    float medio = max(uMedioAncho, uMinPx * 0.5 * uPxMundo * d);
    p.xy += aDatos.xy * aDatos.z * medio;
    p.z += uElevar * d * 0.0004;
    vS = aDatos.w;
    vVel = aVel;
    vLado = aDatos.z;
    gl_Position = uVP * vec4(p, 1.0);
}
"""

    val CINTA_FRAG = """#version 300 es
precision highp float;
in float vS;
in float vVel;
in float vLado;
uniform float uS;          // distancia de arco del coche
uniform float uAlfaDetras;
uniform float uAlfaDelante;
uniform float uFactor;
out vec4 color;
void main() {
    vec3 lento = vec3(1.0, 0.86, 0.12);
    vec3 rapido = vec3(1.0, 0.16, 0.10);
    vec3 c = mix(lento, rapido, smoothstep(8.0, 32.0, vVel));
    float pasado = step(vS, uS);
    float borde = 1.0 - smoothstep(0.55, 1.0, abs(vLado));
    c = mix(c * 0.7, c * 1.15 + 0.1, pasado);
    c = mix(c, vec3(1.0), (1.0 - smoothstep(0.0, 0.35, abs(vLado))) * 0.0);
    float a = mix(uAlfaDelante, uAlfaDetras, pasado) * uFactor;
    color = vec4(c, a * (0.55 + 0.45 * borde));
}
"""

    val PUNTO_VERT = """#version 300 es
precision highp float;
uniform mat4 uVP;
uniform vec3 uPos;           // respecto a la cámara
uniform float uPx;
void main() {
    gl_Position = uVP * vec4(uPos, 1.0);
    gl_PointSize = uPx;
}
"""

    val PUNTO_FRAG = """#version 300 es
precision highp float;
out vec4 color;
void main() {
    vec2 p = gl_PointCoord * 2.0 - 1.0;
    float r = length(p);
    if (r > 1.0) discard;
    vec3 c = mix(vec3(1.0), vec3(1.0, 0.12, 0.08), smoothstep(0.45, 0.7, r));
    color = vec4(c, 1.0);
}
"""

    fun programa(
        vert: String,
        frag: String,
    ): Int {
        val v = compilar(GLES30.GL_VERTEX_SHADER, vert)
        val f = compilar(GLES30.GL_FRAGMENT_SHADER, frag)
        val p = GLES30.glCreateProgram()
        GLES30.glAttachShader(p, v)
        GLES30.glAttachShader(p, f)
        GLES30.glLinkProgram(p)
        val ok = IntArray(1)
        GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, ok, 0)
        check(ok[0] != 0) { "Enlace de shaders: ${GLES30.glGetProgramInfoLog(p)}" }
        GLES30.glDeleteShader(v)
        GLES30.glDeleteShader(f)
        return p
    }

    private fun compilar(
        tipo: Int,
        fuente: String,
    ): Int {
        val s = GLES30.glCreateShader(tipo)
        GLES30.glShaderSource(s, fuente)
        GLES30.glCompileShader(s)
        val ok = IntArray(1)
        GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, ok, 0)
        check(ok[0] != 0) { "Shader: ${GLES30.glGetShaderInfoLog(s)}\n$fuente" }
        return s
    }
}
