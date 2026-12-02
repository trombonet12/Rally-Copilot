package app.trombito.rallycopilot.data.region

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.region.Region

/**
 * La capital de cada comunidad autónoma (id `es-<ISO 3166-2>`), origen del punto kilométrico de las carreteras sin
 * hitos. `regiones.json` no la publica: se completa aquí para que la región del índice tenga capital como la de
 * reserva.
 */
internal object CapitalesRegion {
    private val capitales =
        mapOf(
            "es-an" to PuntoGeo(37.3891, -5.9845),
            "es-ar" to PuntoGeo(41.6488, -0.8891),
            "es-as" to PuntoGeo(43.3614, -5.8494),
            "es-cb" to PuntoGeo(43.4623, -3.8100),
            "es-cl" to PuntoGeo(41.6523, -4.7245),
            "es-cm" to PuntoGeo(39.8628, -4.0273),
            "es-cn" to PuntoGeo(28.4636, -16.2518),
            "es-ct" to PuntoGeo(41.3874, 2.1686),
            "es-ex" to PuntoGeo(38.9161, -6.3437),
            "es-ga" to PuntoGeo(42.8782, -8.5448),
            "es-ib" to PuntoGeo(39.5696, 2.6502),
            "es-mc" to PuntoGeo(37.9922, -1.1307),
            "es-md" to PuntoGeo(40.4168, -3.7038),
            "es-nc" to PuntoGeo(42.8125, -1.6458),
            "es-pv" to PuntoGeo(42.8467, -2.6716),
            "es-ri" to PuntoGeo(42.4627, -2.4449),
            "es-vc" to PuntoGeo(39.4699, -0.3763),
            "es-ce" to PuntoGeo(35.8894, -5.3213),
            "es-ml" to PuntoGeo(35.2923, -2.9381),
        )

    /** La capital de la región [id], o null si no es una comunidad conocida. */
    fun de(id: String): PuntoGeo? = capitales[id]

    /** La región con su capital: la que ya trae, la de la tabla o, sin ninguna, el centro del recuadro (como antes). */
    fun Region.conCapital(): Region = if (capital != null) this else de(id)?.let { copy(capital = it) } ?: this
}
