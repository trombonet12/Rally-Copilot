package app.trombito.rallycopilot.motor.vias

import app.trombito.rallycopilot.motor.geo.LATITUD_MAX_GRADOS
import app.trombito.rallycopilot.motor.geo.LONGITUD_MAX_GRADOS
import app.trombito.rallycopilot.motor.geo.PuntoGeo

/** Etiquetas OSM de una vía relevantes para las notas (texto crudo; vacío en el archivo = null). */
data class EtiquetasVia(
    val bridge: String?,
    val tunnel: String?,
    val junction: String?,
    val lanes: Int?,
    val width: Double?,
    val hazard: String?,
    val surface: String?,
    /**
     * El puente cruza agua (río, torrente, canal): `true`/`false` si el registro `V` trae la décima columna
     * `cruza_agua` (`1`/`0`); `null` si los datos son anteriores o la columna va vacía (desconocido).
     */
    val cruzaAgua: Boolean? = null,
)

/** Nodo con aviso (resalto, vado, paso a nivel, stop, semáforo…); [tipo] es el texto crudo del archivo. */
data class NodoAviso(
    val punto: PuntoGeo,
    val tipo: String,
)

/**
 * Perfil de altura de una vía: muestras cada [pasoM] metros desde el primer nodo más una final en el último nodo.
 * [alturasM] son metros absolutos.
 */
class PerfilVia(
    val pasoM: Double,
    val alturasM: List<Double>,
) {
    init {
        require(pasoM > 0.0) { "Paso inválido: $pasoM" }
        require(alturasM.size >= 2) { "Un perfil necesita al menos dos muestras" }
    }

    /**
     * Altura en [distanciaM] metros desde el primer nodo, por interpolación lineal; fuera de rango se satura. La
     * última muestra cae en [longitudViaM]; sin ese dato se supone en `(n - 1) * pasoM`.
     */
    fun alturaM(
        distanciaM: Double,
        longitudViaM: Double = (alturasM.size - 1) * pasoM,
    ): Double {
        val ultima = alturasM.lastIndex
        val inicioUltimoTramo = (ultima - 1) * pasoM
        return when {
            distanciaM <= 0.0 -> {
                alturasM.first()
            }

            distanciaM >= longitudViaM || longitudViaM <= inicioUltimoTramo -> {
                alturasM.last()
            }

            distanciaM >= inicioUltimoTramo -> {
                interpolar(ultima - 1, (distanciaM - inicioUltimoTramo) / (longitudViaM - inicioUltimoTramo))
            }

            else -> {
                val i = (distanciaM / pasoM).toInt()
                interpolar(i, (distanciaM - i * pasoM) / pasoM)
            }
        }
    }

    private fun interpolar(
        i: Int,
        t: Double,
    ): Double = alturasM[i] + t * (alturasM[i + 1] - alturasM[i])
}

/** Contenido de `vias-notas`: etiquetas por id de vía, nodos de aviso, perfiles y líneas descartadas. */
data class DatosNotasVias(
    val etiquetas: Map<Long, EtiquetasVia>,
    val nodos: List<NodoAviso>,
    val perfiles: Map<Long, PerfilVia>,
    val descartadas: Int = 0,
)

/**
 * Lee el TSV `vias-notas` v1 sin tocar disco: recibe las líneas ya descomprimidas. Registros: `V` (etiquetas de
 * vía), `N` (nodo de aviso, «lat_e6,lon_e6») y `P` (perfil: paso, altura inicial en dm y deltas en dm).
 */
object LectorViasNotas {
    const val CABECERA = "#vias-notas v1"
    private const val CAMPOS_V_ANTIGUO = 9
    private const val CAMPOS_V = 10
    private const val CAMPOS_N = 3
    private const val CAMPOS_P = 4
    private const val ESCALA_COORD = 1_000_000.0
    private const val DM_POR_M = 10.0
    private const val COL_V_BRIDGE = 2
    private const val COL_V_TUNNEL = 3
    private const val COL_V_JUNCTION = 4
    private const val COL_V_LANES = 5
    private const val COL_V_WIDTH = 6
    private const val COL_V_HAZARD = 7
    private const val COL_V_SURFACE = 8
    private const val COL_V_CRUZA_AGUA = 9
    private const val COL_P_ALTURAS = 3

    /** @throws IllegalArgumentException si falta la cabecera `#vias-notas v1` o es de otra versión. */
    fun leer(lineas: Sequence<String>): DatosNotasVias {
        val iterador = lineas.iterator()
        val primera = if (iterador.hasNext()) iterador.next().trimStart('\uFEFF').trimEnd() else null
        require(primera == CABECERA) { "Cabecera no válida: se esperaba «$CABECERA» y llegó «$primera»" }
        val etiquetas = HashMap<Long, EtiquetasVia>()
        val nodos = ArrayList<NodoAviso>()
        val perfiles = HashMap<Long, PerfilVia>()
        var descartadas = 0
        for (linea in iterador) {
            if (linea.isBlank()) continue
            val c = linea.trimEnd('\r', '\n').split('\t')
            val bien =
                when (c[0]) {
                    "V" -> analizarV(c)?.let { etiquetas[it.first] = it.second }
                    "N" -> analizarN(c)?.let { nodos.add(it) }
                    "P" -> analizarP(c)?.let { perfiles[it.first] = it.second }
                    else -> null
                }
            if (bien == null) descartadas++
        }
        return DatosNotasVias(etiquetas, nodos, perfiles, descartadas)
    }

    /**
     * Solo los perfiles de altura (`P`) de las vías de [ids], sin guardar etiquetas ni nodos de aviso: para quien solo
     * necesita las alturas de unas pocas vías (el vídeo de la repetición) y no puede tener en memoria los perfiles de
     * toda la región. Las líneas de otras vías no se analizan siquiera.
     * @throws IllegalArgumentException si falta la cabecera `#vias-notas v1` o es de otra versión.
     */
    fun leerPerfiles(
        lineas: Sequence<String>,
        ids: Set<Long>,
    ): Map<Long, PerfilVia> {
        val iterador = lineas.iterator()
        val primera = if (iterador.hasNext()) iterador.next().trimStart('\uFEFF').trimEnd() else null
        require(primera == CABECERA) { "Cabecera no válida: se esperaba «$CABECERA» y llegó «$primera»" }
        val perfiles = HashMap<Long, PerfilVia>()
        for (linea in iterador) {
            if (!linea.startsWith("P\t")) continue
            val c = linea.trimEnd('\r', '\n').split('\t')
            val id = c.getOrNull(1)?.trim()?.toLongOrNull()
            if (id != null && id in ids) analizarP(c)?.let { perfiles[it.first] = it.second }
        }
        return perfiles
    }

    private fun analizarV(c: List<String>): Pair<Long, EtiquetasVia>? {
        val id = c.getOrNull(1)?.trim()?.toLongOrNull()
        return if ((c.size != CAMPOS_V && c.size != CAMPOS_V_ANTIGUO) || id == null) {
            null
        } else {
            id to
                EtiquetasVia(
                    bridge = campo(c[COL_V_BRIDGE]),
                    tunnel = campo(c[COL_V_TUNNEL]),
                    junction = campo(c[COL_V_JUNCTION]),
                    lanes = campo(c[COL_V_LANES])?.toIntOrNull(),
                    width = campo(c[COL_V_WIDTH])?.toDoubleOrNull()?.takeIf { it.isFinite() },
                    hazard = campo(c[COL_V_HAZARD]),
                    surface = campo(c[COL_V_SURFACE]),
                    cruzaAgua = if (c.size == CAMPOS_V) booleano(c[COL_V_CRUZA_AGUA]) else null,
                )
        }
    }

    private fun analizarN(c: List<String>): NodoAviso? {
        val partes = c.getOrNull(1)?.split(',')
        val lat = coordenada(partes?.getOrNull(0), LATITUD_MAX_GRADOS)
        val lon = coordenada(partes?.getOrNull(1), LONGITUD_MAX_GRADOS)
        val tipo = c.getOrNull(2)?.trim().orEmpty()
        val punto = if (lat != null && lon != null) PuntoGeo(lat, lon) else null
        if (c.size != CAMPOS_N || partes?.size != 2 || tipo.isEmpty()) return null
        return punto?.let { NodoAviso(it, tipo) }
    }

    /** Grados a partir de millonésimas enteras; null si no es entero o supera ±[limite]. */
    private fun coordenada(
        texto: String?,
        limite: Double,
    ): Double? =
        texto
            ?.trim()
            ?.toLongOrNull()
            ?.let { it / ESCALA_COORD }
            ?.takeIf { it in -limite..limite }

    private fun analizarP(c: List<String>): Pair<Long, PerfilVia>? {
        val id = c.getOrNull(1)?.trim()?.toLongOrNull()
        val paso =
            c
                .getOrNull(2)
                ?.trim()
                ?.toIntOrNull()
                ?.takeIf { it > 0 }
        val alturas = c.getOrNull(COL_P_ALTURAS)?.let { alturas(it) }?.takeIf { it.size >= 2 }
        if (c.size != CAMPOS_P || paso == null || alturas == null) return null
        return id?.let { it to PerfilVia(paso.toDouble(), alturas) }
    }

    /** Alturas en metros a partir de «z0_dm,d1,d2,…»; null si algún valor no es entero. */
    private fun alturas(texto: String): List<Double>? {
        var acumulado = 0
        val alturas = ArrayList<Double>()
        for (valor in texto.split(',')) {
            acumulado += valor.trim().toIntOrNull() ?: return null
            alturas.add(acumulado / DM_POR_M)
        }
        return alturas
    }

    private fun campo(texto: String): String? = texto.trim().ifEmpty { null }

    /** `1`/`yes`/`true` → true; `0`/`no`/`false` → false; vacío o cualquier otra cosa → null (desconocido). */
    private fun booleano(texto: String): Boolean? =
        when (texto.trim().lowercase()) {
            "1", "yes", "true" -> true
            "0", "no", "false" -> false
            else -> null
        }
}
