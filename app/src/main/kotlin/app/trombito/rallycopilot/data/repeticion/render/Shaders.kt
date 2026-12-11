package app.trombito.rallycopilot.data.repeticion.render

import android.opengl.GLES30

/** GLSL ES 3.00 de la escena. Todo en metros relativos a la cámara; z hacia arriba. */
internal object Shaders {
    private const val CIELO = """
uniform float uCalidez;   // 0 = mediodía, 1 = sol rasante (amanecer o atardecer)
uniform float uBrillo;    // 1 = día, hacia 0.25 = crepúsculo
const vec3 COLOR_HORIZONTE = vec3(0.80, 0.86, 0.92);
const vec3 COLOR_HORIZONTE_CALIDO = vec3(1.0, 0.66, 0.42);
const vec3 COLOR_CENIT = vec3(0.13, 0.33, 0.68);
const vec3 COLOR_SOL = vec3(1.0, 0.93, 0.78);
vec3 colorCielo(vec3 dir, vec3 sol) {
    float e = clamp(dir.z, 0.0, 1.0);
    vec3 horizonte = mix(COLOR_HORIZONTE, COLOR_HORIZONTE_CALIDO, uCalidez);
    vec3 c = mix(horizonte, COLOR_CENIT, pow(e, 0.45));
    float s = max(dot(dir, sol), 0.0);
    c += mix(COLOR_SOL, COLOR_HORIZONTE_CALIDO, uCalidez) * (0.35 * pow(s, 24.0) + 0.9 * pow(s, 600.0));
    return c * uBrillo;
}
"""

    /** Lectura del DEM con un píxel de borde (índices −1..lado) y normal analítica de la superficie bilineal. */
    private const val DEM = """
uniform sampler2D uDem;
uniform sampler2D uGrad;
uniform vec4 uDemRect;     // desplazamiento y escala UV dentro de la tesela DEM
uniform float uDemLado;    // píxeles de datos por lado (512)
float pxDem(ivec2 p) {
    return texelFetch(uDem, clamp(p + ivec2(2), ivec2(0), ivec2(int(uDemLado) + 3)), 0).r;
}
vec2 coordDem(vec2 uv) {
    return (uDemRect.xy + uv * uDemRect.zw) * uDemLado - 0.5;
}
float alturaDem(vec2 uv) {
    vec2 t = coordDem(uv);
    vec2 i0 = floor(t);
    vec2 f = t - i0;
    ivec2 a = ivec2(i0);
    return mix(mix(pxDem(a), pxDem(a + ivec2(1, 0)), f.x), mix(pxDem(a + ivec2(0, 1)), pxDem(a + ivec2(1, 1)), f.x), f.y);
}
vec3 normalDem(vec2 uv, vec2 tamanoM, float exag) {
    // Gradiente de la textura RG16F (diferencias centrales con filtro lineal): suave y de una sola lectura.
    vec2 t = coordDem(uv) + vec2(2.0 + 0.5);
    vec2 g = texture(uGrad, t / (uDemLado + 4.0)).rg;
    vec2 metrosPorPixel = tamanoM / (uDemRect.zw * uDemLado);
    return normalize(vec3(-g.x * exag / metrosPorPixel.x, g.y * exag / metrosPorPixel.y, 1.0));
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
$DEM
out vec2 vUv;
out vec3 vRel;
out float vAltura;

void main() {
    vec2 uv = aUv.xy;
    float h = alturaDem(uv);
    vAltura = h;
    float z = h * uExag - aUv.z * uFaldon;
    vRel = vec3(uEsquina.x + uv.x * uTamano.x, uEsquina.y - uv.y * uTamano.y, z - uZCam);
    vUv = uv;
    gl_Position = uVP * vec4(vRel, 1.0);
}
"""

    val TERRENO_FRAG = """#version 300 es
precision highp float;
precision highp int;
precision highp sampler2D;
in vec2 vUv;
in vec3 vRel;
in float vAltura;
uniform sampler2D uSat;
uniform vec4 uSatRect;
uniform float uTieneSat;
uniform float uNiebla;
uniform vec3 uSol;
uniform vec2 uTamano;
uniform float uExag;
$DEM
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
    vec3 n = normalDem(vUv, uTamano, uExag);
    float ndl = clamp(dot(n, uSol), 0.0, 1.0);
    vec3 base;
    if (uTieneSat > 0.5) {
        base = texture(uSat, uSatRect.xy + vUv * uSatRect.zw).rgb;
    } else {
        base = hipsometrico(vAltura, 1.0 - n.z);
    }
    base *= mix(1.0, ndl / max(uSol.z, 0.3), 0.35);
    base *= mix(vec3(1.0), vec3(1.0, 0.80, 0.62), uCalidez) * mix(0.35, 1.0, uBrillo);
    float mar = smoothstep(1.2, 0.2, vAltura);
    vec3 c = mix(base, COLOR_MAR * uBrillo, mar);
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
    vec3 c = mix(COLOR_MAR_CERCA, COLOR_MAR_LEJOS, rasante) * mix(0.35, 1.0, uBrillo);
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
layout(location = 2) in vec2 aVel;      // velocidad (m/s), tipo (0 normal, 1 puente, 2 túnel)
uniform mat4 uVP;
uniform vec3 uDesfase;                  // -posición de la cámara
uniform float uMedioAncho;              // m
uniform float uPxMundo;                 // m por píxel y por metro de distancia
uniform float uMinPx;
uniform float uElevar;
out float vS;
out vec2 vVel;
out float vLado;
out vec3 vRel;
void main() {
    vec3 p = aPos + uDesfase;
    float d = length(p);
    float medio = max(uMedioAncho, uMinPx * 0.5 * uPxMundo * d);
    p.xy += aDatos.xy * aDatos.z * medio;
    p.z += uElevar * d * 0.0004;
    vS = aDatos.w;
    vVel = aVel;
    vLado = aDatos.z;
    vRel = p;
    gl_Position = uVP * vec4(p, 1.0);
}
"""

    /** Paleta de la velocidad de la app (`PaletaVelocidad`): violeta, magenta, naranja, amarillo. */
    val CINTA_FRAG = """#version 300 es
precision highp float;
in float vS;
in vec2 vVel;
in float vLado;
in vec3 vRel;
uniform float uS;          // distancia de arco del coche
uniform float uAlfaDetras;
uniform float uAlfaDelante;
uniform float uFactor;
uniform float uNiebla;
uniform vec3 uSol;
uniform vec2 uEscalaVel;   // velocidad mínima y máxima de la escala (m/s)
out vec4 color;
$CIELO
vec3 paleta(float f) {
    vec3 a = vec3(0.482, 0.380, 1.0);
    vec3 b = vec3(0.851, 0.275, 0.714);
    vec3 c = vec3(1.0, 0.478, 0.239);
    vec3 d = vec3(1.0, 0.882, 0.302);
    if (f < 0.33) return mix(a, b, f / 0.33);
    if (f < 0.66) return mix(b, c, (f - 0.33) / 0.33);
    return mix(c, d, (f - 0.66) / 0.34);
}
void main() {
    if (vVel.y > 1.5 && fract(vS / 30.0) > 0.5) discard;   // túnel: discontinua
    float f = clamp((vVel.x - uEscalaVel.x) / max(uEscalaVel.y - uEscalaVel.x, 0.1), 0.0, 1.0);
    vec3 c = paleta(f);
    float pasado = step(vS, uS);
    float borde = 1.0 - smoothstep(0.55, 1.0, abs(vLado));
    c = mix(c * 0.62, c * 1.12 + 0.08, pasado);
    float a = mix(uAlfaDelante, uAlfaDetras, pasado) * uFactor;
    float d = length(vRel);
    vec3 dir = vRel / max(d, 0.001);
    vec3 horizonte = colorCielo(vec3(dir.xy / max(length(dir.xy), 0.001) * 0.999, 0.0), uSol);
    c = mix(c, horizonte, clamp(1.0 - exp(-d * uNiebla * 0.7), 0.0, 1.0));
    color = vec4(c, a * (0.55 + 0.45 * borde));
}
"""

    val CAJA_VERT = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aPos;      // cubo unidad: x, y en −0,5..0,5 y z en 0..1
layout(location = 1) in vec3 aNormal;
uniform mat4 uVP;
uniform vec3 uCentro;     // base de la estructura respecto a la cámara
uniform vec2 uYaw;        // cos y sin del giro alrededor de z
uniform vec3 uDesplaza;   // desplazamiento local (antes de girar)
uniform vec3 uEscala;     // tamaño de la caja, m
out vec3 vNormal;
out vec3 vRel;
void main() {
    vec3 l = aPos * uEscala + uDesplaza;
    vec3 p = vec3(uYaw.x * l.x - uYaw.y * l.y, uYaw.y * l.x + uYaw.x * l.y, l.z) + uCentro;
    vNormal = vec3(uYaw.x * aNormal.x - uYaw.y * aNormal.y, uYaw.y * aNormal.x + uYaw.x * aNormal.y, aNormal.z);
    vRel = p;
    gl_Position = uVP * vec4(p, 1.0);
}
"""

    val CAJA_FRAG = """#version 300 es
precision highp float;
in vec3 vNormal;
in vec3 vRel;
uniform vec4 uColor;
uniform float uBrilla;     // 1 = sin sombreado (luz)
uniform float uNiebla;
uniform vec3 uSol;
out vec4 color;
$CIELO
void main() {
    float ndl = clamp(dot(normalize(vNormal), uSol), 0.0, 1.0);
    vec3 c = uColor.rgb * mix(0.55 + 0.6 * ndl, 1.0, uBrilla);
    float d = length(vRel);
    vec3 dir = vRel / max(d, 0.001);
    vec3 horizonte = colorCielo(vec3(dir.xy / max(length(dir.xy), 0.001) * 0.999, 0.0), uSol);
    c = mix(c, horizonte, clamp(1.0 - exp(-d * uNiebla * 0.5), 0.0, 0.8));
    color = vec4(c, uColor.a);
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
