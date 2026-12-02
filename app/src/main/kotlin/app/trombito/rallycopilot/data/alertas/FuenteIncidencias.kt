package app.trombito.rallycopilot.data.alertas

import app.trombito.rallycopilot.motor.alertas.CajaGeo
import app.trombito.rallycopilot.motor.alertas.LectorDatex
import app.trombito.rallycopilot.motor.region.Region

/** Feed DATEX II v3.7 de situaciones de tráfico del NAP de la DGT (sin autenticación). */
const val URL_DATEX_DGT = "https://nap.dgt.es/datex2/v3/dgt/SituationPublication/datex2_v37.xml"

/** Feed DATEX II v1.0 de incidencias del Servei Català de Trànsit, publicado en el NAP (refresco de 5 min). */
const val URL_DATEX_SCT = "https://nap.dgt.es/datex2/sct/SituationPublication/all/content.xml"

/** Feed DATEX II v1.0 de incidencias de Trafikoa (Gobierno Vasco), publicado en el NAP (refresco de 9 min). */
const val URL_DATEX_TRAFIKOA = "https://nap.dgt.es/datex2/dt-gv/SituationPublication/all/content.xml"

/**
 * De dónde salen las incidencias. [nombre] es lo que ve el usuario («SCT hace 3 min»); [clave] da el nombre de la copia
 * en disco; [prefijoId] se antepone al id de cada incidencia (vacío en la DGT, que ya lo tenía así). [idRegion] es la
 * región (`es-ct`, `es-pv`) cuya presencia activa la fuente; `null` si va siempre (la DGT cubre el resto de España, con
 * Navarra y Baleares).
 */
enum class FuenteIncidencias(
    val nombre: String,
    val clave: String,
    val url: String,
    val prefijoId: String,
    val idRegion: String?,
) {
    DGT("DGT", "dgt", URL_DATEX_DGT, "", null),
    SCT("SCT", "sct", URL_DATEX_SCT, "sct:", "es-ct"),
    TRAFIKOA("Trafikoa", "trafikoa", URL_DATEX_TRAFIKOA, "trafikoa:", "es-pv"),
    ;

    /** `true` si hay que pedir esta fuente con las [regiones] instaladas. */
    fun activaPara(regiones: List<Region>): Boolean = idRegion == null || regiones.any { it.id == idRegion }

    /**
     * Cajas en las que se aceptan sus incidencias con las [regiones] instaladas: las de todas para la DGT (cubre
     * cualquiera) y solo la de su región para las autonómicas. Sin regiones, Mallorca (el comportamiento de siempre).
     */
    fun zonasPara(regiones: List<Region>): List<CajaGeo> {
        val propias = if (idRegion == null) regiones else regiones.filter { it.id == idRegion }
        return propias.map { it.cajaGeo() }.ifEmpty { listOf(LectorDatex.MALLORCA) }
    }
}
