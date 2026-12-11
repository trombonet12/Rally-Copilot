package app.trombito.rallycopilot.motor.perfil

import app.trombito.rallycopilot.motor.analisis.UsoVia
import java.time.Instant
import java.time.ZoneId

/**
 * Tipo de vía para el perfil, agrupando la clase `highway` de OSM (los `*_link` valen como su base): [AUTOVIA]
 * (`motorway`, `trunk`), [PRINCIPAL] (`primary`), [SECUNDARIA] (`secondary`, `tertiary`: las carreteras de montaña y
 * comarcales de Mallorca), [URBANA] (`residential`, `living_street`, `service`) y [OTRAS] (`unclassified`, caminos y
 * lo desconocido).
 */
enum class TipoVia {
    AUTOVIA,
    PRINCIPAL,
    SECUNDARIA,
    URBANA,
    OTRAS,
    ;

    companion object {
        fun de(clase: String): TipoVia =
            when (clase.trim().lowercase().removeSuffix("_link")) {
                "motorway", "trunk" -> AUTOVIA
                "primary" -> PRINCIPAL
                "secondary", "tertiary" -> SECUNDARIA
                "residential", "living_street", "service" -> URBANA
                else -> OTRAS
            }
    }
}

/**
 * Una carretera (por `ref` o, sin él, por nombre) con los [km] que se han conducido por ella y su [tipo] dominante.
 * [conReferencia] es false para las calles que solo tienen nombre.
 */
data class CarreteraUsada(
    val nombre: String,
    val km: Double,
    val tipo: TipoVia,
    val conReferencia: Boolean = true,
)

/**
 * Por dónde se conduce: los [kmPorTipo] y las [carreteras] más usadas primero. [kmTotales] es la suma por tipo (la
 * distancia sobre vías conocidas, no la del GPS).
 */
data class ResumenVias(
    val kmPorTipo: Map<TipoVia, Double>,
    val carreteras: List<CarreteraUsada>,
) {
    val kmTotales: Double get() = kmPorTipo.values.sum()

    /** Cuántas carreteras distintas tienen referencia (Ma-10…): las calles con solo nombre no cuentan. */
    val carreterasConReferencia: Int get() = carreteras.count { it.conReferencia }

    /** Fracción 0..1 de los kilómetros de [tipo]; 0 sin kilómetros. */
    fun fraccion(tipo: TipoVia): Double = if (kmTotales > 0.0) (kmPorTipo[tipo] ?: 0.0) / kmTotales else 0.0

    /** Fracción 0..1 de los kilómetros en la carretera más usada; 0 sin carreteras con nombre. */
    val fraccionMasUsada: Double
        get() = carreteras.firstOrNull()?.takeIf { kmTotales > 0.0 }?.let { it.km / kmTotales } ?: 0.0

    companion object {
        private const val M_POR_KM = 1000.0

        /**
         * Agrega los usos de vía de todos los viajes (una lista por viaje). Una carretera es la misma por `ref` sin
         * distinguir mayúsculas o, sin `ref`, por nombre (como el carné de «Mis carreteras»); las vías sin ninguno de
         * los dos cuentan en el tipo pero no en la lista. Null si no hay ningún metro sobre vías conocidas.
         */
        fun de(usosPorViaje: List<List<UsoVia>>): ResumenVias? {
            val porTipo = LinkedHashMap<TipoVia, Double>()
            val nombres = LinkedHashMap<String, String>()
            val metrosPorCarretera = HashMap<String, Double>()
            val metrosPorTipoEnCarretera = HashMap<String, MutableMap<TipoVia, Double>>()
            for (uso in usosPorViaje.flatten()) {
                val tipo = TipoVia.de(uso.via.clase)
                porTipo.merge(tipo, uso.metros / M_POR_KM, Double::plus)
                val ref =
                    uso.via.ref
                        ?.trim()
                        ?.takeIf { it.isNotEmpty() }
                val nombre =
                    uso.via.nombre
                        ?.trim()
                        ?.takeIf { it.isNotEmpty() }
                val clave = ref?.let { "ref:${it.uppercase()}" } ?: nombre?.let { "nombre:${it.lowercase()}" }
                val visible = ref ?: nombre
                if (clave != null && visible != null) {
                    nombres.getOrPut(clave) { visible }
                    metrosPorCarretera.merge(clave, uso.metros, Double::plus)
                    metrosPorTipoEnCarretera.getOrPut(clave) { HashMap() }.merge(tipo, uso.metros, Double::plus)
                }
            }
            if (porTipo.values.sum() <= 0.0) return null
            val carreteras =
                nombres
                    .map { (clave, nombre) ->
                        val tipo = metrosPorTipoEnCarretera.getValue(clave).maxBy { it.value }.key
                        val km = metrosPorCarretera.getValue(clave) / M_POR_KM
                        CarreteraUsada(nombre, km, tipo, conReferencia = clave.startsWith("ref:"))
                    }.sortedWith(compareByDescending<CarreteraUsada> { it.km }.thenBy { it.nombre.lowercase() })
            return ResumenVias(porTipo, carreteras)
        }
    }
}

/** Franjas del día de un viaje según su hora local de salida. */
object HorarioViaje {
    private const val MADRUGADA_DESDE = 5
    private const val MADRUGADA_HASTA = 8
    private const val NOCHE_DESDE = 22
    private const val NOCHE_HASTA = 5

    private fun hora(
        inicioMs: Long,
        zona: ZoneId,
    ): Int = Instant.ofEpochMilli(inicioMs).atZone(zona).hour

    /** Sale entre las 05:00 y las 07:59. */
    fun esMadrugada(
        inicioMs: Long,
        zona: ZoneId,
    ): Boolean = hora(inicioMs, zona) in MADRUGADA_DESDE until MADRUGADA_HASTA

    /** Sale entre las 22:00 y las 04:59. */
    fun esNocturno(
        inicioMs: Long,
        zona: ZoneId,
    ): Boolean = hora(inicioMs, zona).let { it >= NOCHE_DESDE || it < NOCHE_HASTA }
}
