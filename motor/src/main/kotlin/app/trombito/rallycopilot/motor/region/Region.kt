package app.trombito.rallycopilot.motor.region

import app.trombito.rallycopilot.motor.alertas.CajaGeo
import app.trombito.rallycopilot.motor.geo.ProyeccionPlana
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.precarga.Rectangulo
import java.time.ZoneId

/** Una parte de un archivo que supera 2 GiB (`<nombre>.part1…N`), con su propio tamaño y SHA-256. */
data class ParteArchivo(
    val nombre: String,
    val bytes: Long,
    val sha256: String,
)

/**
 * Un archivo de datos de una región (o del pack base) tal como lo lista `regiones.json`. Si va en [partes] (en
 * orden), [bytes] es el tamaño del archivo ya reensamblado y [sha256] el de todo el archivo; cada parte se verifica
 * por su cuenta.
 */
data class ArchivoRegion(
    val id: String,
    val nombre: String,
    val bytes: Long,
    val sha256: String,
    val opcional: Boolean = false,
    val partes: List<ParteArchivo> = emptyList(),
)

/**
 * Una comunidad autónoma (id `es-<ISO 3166-2 en minúsculas>`: `es-ib`, `es-an`, `es-cn`...), con su recuadro
 * [bbox] (oeste, sur, este, norte), sus [anillos] de contorno simplificados (uno por isla o parte; vacío si no se
 * conoce) y los [archivos] de datos que publica. [capital] es el punto de origen de los PK sin hitos (por defecto
 * el centro del recuadro).
 *
 * Todo lo que antes suponía Mallorca (escala del plano, filtro de incidencias, límite de teselas, zona horaria)
 * sale de aquí. Sin Android.
 */
data class Region(
    val id: String,
    val nombre: String,
    val bbox: Rectangulo,
    val anillos: List<List<PuntoGeo>> = emptyList(),
    val archivos: List<ArchivoRegion> = emptyList(),
    val capital: PuntoGeo? = null,
    /** false si el índice la lista pero aún no tiene datos publicados («Pronto»; sin [archivos]). */
    val disponible: Boolean = true,
) {
    /** Centro del recuadro. */
    val centro: PuntoGeo get() = PuntoGeo((bbox.sur + bbox.norte) / 2.0, (bbox.oeste + bbox.este) / 2.0)

    /** Latitud con la que se fija la escala este-oeste de los planos locales de esta región. */
    val latReferencia: Double get() = centro.lat

    /** Origen de PK para las carreteras sin hitos: la [capital] o, si no hay, el [centro]. */
    val origenPk: PuntoGeo get() = capital ?: centro

    /** Zona horaria civil de la región (Canarias va una hora por detrás de la península y las Baleares). */
    val zona: ZoneId get() = if (id == ID_CANARIAS) ZONA_CANARIAS else ZONA_PENINSULA

    /** Plano local centrado en la región, con la escala de su latitud. */
    fun plano(): ProyeccionPlana = ProyeccionPlana(centro, latReferencia)

    /** El recuadro como [CajaGeo] (lat/lon). */
    fun cajaGeo(): CajaGeo = CajaGeo(latMin = bbox.sur, lonMin = bbox.oeste, latMax = bbox.norte, lonMax = bbox.este)

    /** Archivo de la región con ese id de dato (`vias`, `mapa`...), o null si no lo lista. */
    fun archivo(idDato: String): ArchivoRegion? = archivos.firstOrNull { it.id == idDato }

    /**
     * Si [punto] está dentro: primero el recuadro y, si hay algún anillo de al menos tres puntos, que caiga dentro de
     * alguno de ellos (par-impar; una región de varias islas se compone de varios anillos). Sin anillos válidos
     * vale el recuadro.
     */
    fun contiene(punto: PuntoGeo): Boolean {
        val enCaja = punto.lat in bbox.sur..bbox.norte && punto.lon in bbox.oeste..bbox.este
        if (!enCaja) return false
        val validos = anillos.filter { it.size >= MIN_PUNTOS_CONTORNO }
        return validos.isEmpty() || validos.any { dentroDelAnillo(it, punto) }
    }

    private fun dentroDelAnillo(
        contorno: List<PuntoGeo>,
        punto: PuntoGeo,
    ): Boolean {
        var dentro = false
        var j = contorno.size - 1
        for (i in contorno.indices) {
            val a = contorno[i]
            val b = contorno[j]
            if ((a.lat > punto.lat) != (b.lat > punto.lat) &&
                punto.lon < (b.lon - a.lon) * (punto.lat - a.lat) / (b.lat - a.lat) + a.lon
            ) {
                dentro = !dentro
            }
            j = i
        }
        return dentro
    }

    companion object {
        const val ID_ES_IB = "es-ib"
        const val ID_CANARIAS = "es-cn"
        private const val MIN_PUNTOS_CONTORNO = 3
        private val ZONA_CANARIAS: ZoneId = ZoneId.of("Atlantic/Canary")
        private val ZONA_PENINSULA: ZoneId = ZoneId.of("Europe/Madrid")

        /**
         * La región de reserva mientras no haya `regiones.json`: Illes Balears con el recuadro de Mallorca (la única
         * isla con datos publicados hasta H44) y Palma como origen de PK. Es el comportamiento de antes de H42.
         */
        val ES_IB_MALLORCA =
            Region(
                id = ID_ES_IB,
                nombre = "Illes Balears",
                bbox = Rectangulo(oeste = 2.30, sur = 39.26, este = 3.50, norte = 39.97),
                capital = PuntoGeo(39.5696, 2.6502),
            )
    }
}
