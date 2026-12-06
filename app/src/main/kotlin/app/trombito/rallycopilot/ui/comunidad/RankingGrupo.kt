package app.trombito.rallycopilot.ui.comunidad

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import app.trombito.rallycopilot.domain.comunidad.Miembro
import app.trombito.rallycopilot.domain.comunidad.ResumenGrupo
import app.trombito.rallycopilot.motor.comunidad.PasadaCompartida
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min

// Lo que cuenta el ranking de un grupo, sin pintar nada: quién lidera cuántos tramos, cuántos récords tiene cada uno y
// qué celdas se pintan de qué color en el mapa. Todo sale del resumen que da el repositorio.

private const val GRADOS_A_RADIANES = Math.PI / 180.0

/** Cuántos tramos con tiempos tiene el grupo. */
val ResumenGrupo.tramosConTiempos: Int get() = lideres.size

/** Lo que cuenta de un miembro en el grupo: sus [records] (tramos en los que tiene tiempo) y en cuántos [lidera]. */
@Immutable
data class EstadisticaMiembro(
    val miembro: Miembro,
    val records: Int,
    val lidera: Int,
    val bloqueado: Boolean,
)

private val ORDEN_MIEMBROS =
    compareBy<EstadisticaMiembro>(
        { it.bloqueado },
        { -it.lidera },
        { -it.records },
        { it.miembro.seudonimo.lowercase() },
    )

/**
 * Estadística de cada miembro del grupo: primero los que no están bloqueados, por tramos liderados, luego por récords y
 * por nombre. Un miembro bloqueado no cuenta nada (sus tiempos ya vienen ocultos del repositorio).
 */
fun estadisticasMiembros(
    resumen: ResumenGrupo,
    bloqueados: Set<String>,
): List<EstadisticaMiembro> {
    val records = HashMap<String, Int>()
    val lidera = HashMap<String, Int>()
    resumen.lideres.forEach { celda ->
        celda.puestos.forEach { records.merge(it.miembro.autor, 1, Int::plus) }
        celda.puestos.firstOrNull()?.let { lidera.merge(it.miembro.autor, 1, Int::plus) }
    }
    return resumen.grupo.miembros
        .map { EstadisticaMiembro(it, records[it.autor] ?: 0, lidera[it.autor] ?: 0, it.autor in bloqueados) }
        .sortedWith(ORDEN_MIEMBROS)
}

/** El líder de un grupo: quien más tramos lidera, de [tramos] con tiempos. */
@Immutable
data class LiderGrupo(
    val miembro: Miembro,
    val lidera: Int,
    val tramos: Int,
)

/** Quien lidera más tramos del grupo; null si aún no hay tiempos. */
fun liderDelGrupo(resumen: ResumenGrupo?): LiderGrupo? {
    if (resumen == null || resumen.lideres.isEmpty()) return null
    val mejor = estadisticasMiembros(resumen, emptySet()).firstOrNull { it.lidera > 0 }
    return mejor?.let { LiderGrupo(it.miembro, it.lidera, resumen.tramosConTiempos) }
}

/** Una celda de la rejilla para el mapa: su traza y el [color] (ARGB) de su líder, o null si nadie tiene tiempo. */
@Immutable
class CeldaMapa(
    val id: String,
    val puntos: List<PuntoGeo>,
    val color: Int?,
)

/** Todas las celdas de la rejilla, cada una con el color de su líder (las que no tienen tiempos, sin color). */
fun celdasDelMapa(resumen: ResumenGrupo): List<CeldaMapa> {
    val colores = HashMap<String, Int>()
    resumen.lideres.forEach { c -> c.puestos.firstOrNull()?.let { colores[c.celdaId] = it.miembro.color } }
    return resumen.rejilla.map { CeldaMapa(it.celdaId, it.puntos, colores[it.celdaId]) }
}

/** Caja que encierra todas las celdas, para ponerlas en un lienzo sin deformarlas (norte arriba). */
class CajaMapa private constructor(
    private val minX: Double,
    private val minY: Double,
    private val ancho: Double,
    private val alto: Double,
    private val factorLon: Double,
) {
    /** Convierte puntos geográficos en píxeles de un lienzo de [anchoPx] x [altoPx] con [margenPx] alrededor. */
    inner class Proyector(
        anchoPx: Float,
        altoPx: Float,
        private val margenPx: Float,
    ) {
        private val utilX = (anchoPx - 2 * margenPx).coerceAtLeast(1f)
        private val utilY = (altoPx - 2 * margenPx).coerceAtLeast(1f)
        private val escala: Float =
            min(
                if (ancho > 0.0) utilX / ancho.toFloat() else Float.MAX_VALUE,
                if (alto > 0.0) utilY / alto.toFloat() else Float.MAX_VALUE,
            ).takeIf { it != Float.MAX_VALUE } ?: 1f
        private val sobraX = (utilX - ancho.toFloat() * escala) / 2f
        private val sobraY = (utilY - alto.toFloat() * escala) / 2f

        fun offset(punto: PuntoGeo): Offset =
            Offset(
                margenPx + sobraX + ((punto.lon * factorLon - minX).toFloat() * escala),
                margenPx + sobraY + ((-punto.lat - minY).toFloat() * escala),
            )
    }

    fun proyector(
        anchoPx: Float,
        altoPx: Float,
        margenPx: Float,
    ) = Proyector(anchoPx, altoPx, margenPx)

    companion object {
        /** La caja de [celdas], o null si no hay ningún punto. */
        fun de(celdas: List<CeldaMapa>): CajaMapa? {
            var n = 0
            var sumaLat = 0.0
            celdas.forEach { c ->
                c.puntos.forEach {
                    n++
                    sumaLat += it.lat
                }
            }
            if (n == 0) return null
            val factorLon = cos(sumaLat / n * GRADOS_A_RADIANES)
            var minX = Double.MAX_VALUE
            var maxX = -Double.MAX_VALUE
            var minY = Double.MAX_VALUE
            var maxY = -Double.MAX_VALUE
            celdas.forEach { c ->
                c.puntos.forEach {
                    val x = it.lon * factorLon
                    val y = -it.lat
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
            return CajaMapa(minX, minY, maxX - minX, maxY - minY, factorLon)
        }
    }
}

/** Una celda ya puesta en el lienzo: sus puntos en píxeles (sin los que quedan pegados al anterior). */
class CeldaProyectada(
    val id: String,
    val color: Int?,
    val puntos: List<Offset>,
)

private const val SEPARACION_MINIMA_PX = 1.5f

/** Pone [celdas] en píxeles con [proyector], quitando los puntos a menos de 1,5 px del anterior (siempre el último). */
fun proyectarCeldas(
    celdas: List<CeldaMapa>,
    proyector: CajaMapa.Proyector,
): List<CeldaProyectada> =
    celdas.mapNotNull { celda ->
        val resultado = ArrayList<Offset>(celda.puntos.size)
        celda.puntos.forEach { p ->
            val o = proyector.offset(p)
            val ultimo = resultado.lastOrNull()
            if (ultimo == null || hypot(o.x - ultimo.x, o.y - ultimo.y) >= SEPARACION_MINIMA_PX) resultado += o
        }
        if (resultado.size == 1) resultado += resultado[0] + Offset(SEPARACION_MINIMA_PX, 0f)
        if (resultado.size >= 2) CeldaProyectada(celda.id, celda.color, resultado) else null
    }

/** Distancia de [p] al segmento [a]-[b]. */
private fun distanciaASegmento(
    p: Offset,
    a: Offset,
    b: Offset,
): Float {
    val dx = b.x - a.x
    val dy = b.y - a.y
    val largo2 = dx * dx + dy * dy
    val t = if (largo2 == 0f) 0f else (((p.x - a.x) * dx + (p.y - a.y) * dy) / largo2).coerceIn(0f, 1f)
    return hypot(p.x - (a.x + t * dx), p.y - (a.y + t * dy))
}

/** La celda con tiempos más cercana al [toque] a menos de [umbralPx]; null si el toque cae lejos de todas. */
fun celdaMasCercana(
    celdas: List<CeldaProyectada>,
    toque: Offset,
    umbralPx: Float,
): String? {
    var mejor: String? = null
    var distanciaMejor = umbralPx
    celdas.forEach { celda ->
        if (celda.color == null) return@forEach
        for (i in 0 until celda.puntos.lastIndex) {
            val d = distanciaASegmento(toque, celda.puntos[i], celda.puntos[i + 1])
            if (d <= distanciaMejor) {
                distanciaMejor = d
                mejor = celda.id
            }
        }
    }
    return mejor
}

/** ¿Esta pasada es el tiempo líder de su celda? Sirve para marcarla en la actividad. */
fun esTiempoLider(
    pasada: PasadaCompartida,
    resumen: ResumenGrupo,
): Boolean {
    val lider =
        resumen.lideres
            .firstOrNull { it.celdaId == pasada.celda }
            ?.puestos
            ?.firstOrNull() ?: return false
    return lider.miembro.autor == pasada.autor && lider.totalMs == pasada.totalMs
}
