package app.trombito.rallycopilot.data.ruta

import app.trombito.rallycopilot.domain.ruta.PerfilRuta
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Una forma de pedir la ruta a Valhalla, que no tiene coste de curvatura: se prueban varias combinaciones de las
 * opciones de `costing_options.auto` y se elige entre los resultados (ver [SelectorPerfiles]). `null` = valor por
 * defecto de Valhalla (no se envía): [useHighways] y [useTolls] van de 0 a 1 y [topSpeedKmh] de 10 a 252 km/h (evita
 * vías más rápidas); [useDistance] va de 0 (solo tiempo, el valor de Valhalla) a 1 (solo distancia).
 */
internal data class VarianteRuta(
    val useHighways: Double? = null,
    val useTolls: Double? = null,
    val topSpeedKmh: Int? = null,
    val useDistance: Double? = null,
) {
    /** Ninguna opción de coste: la petición no lleva `costing_options` (salvo que se excluyan túneles). */
    val sinOpciones: Boolean get() = this == VarianteRuta()

    companion object {
        /**
         * Peso de la distancia (`use_distance`) en la ruta rápida: solo desempata. Valhalla elige por tiempo y entre
         * rutas casi empatadas (Ma-15 hacia casa: la salida de siempre frente a la siguiente, 2 km más larga) se iba
         * a la más larga; con un poco de distancia gana la corta sin dejar de ser la más rápida.
         */
        const val USE_DISTANCE_DESEMPATE = 0.2

        /** La ruta más rápida de Valhalla, con la distancia solo para desempatar ([USE_DISTANCE_DESEMPATE]). */
        val RAPIDA = VarianteRuta(useDistance = USE_DISTANCE_DESEMPATE)

        /** Autovías a medio gas (0,3) y sin peajes. */
        val POCAS_AUTOVIAS = VarianteRuta(useHighways = 0.3, useTolls = 0.0)

        /** Sin autovías ni peajes y sin vías de más de 70 km/h: la sinuosa de siempre. */
        val SINUOSA = VarianteRuta(useHighways = 0.0, useTolls = 0.0, topSpeedKmh = 70)

        /** Como [SINUOSA] pero evitando vías de más de 50 km/h: baja a las carreteras más pequeñas. */
        val MUY_SINUOSA = VarianteRuta(useHighways = 0.0, useTolls = 0.0, topSpeedKmh = 50)

        /** La variante «de toda la vida» de cada perfil, para pedir una ruta suelta. */
        fun de(perfil: PerfilRuta): VarianteRuta =
            when (perfil) {
                PerfilRuta.MAS_RAPIDA -> RAPIDA
                PerfilRuta.EQUILIBRADA -> POCAS_AUTOVIAS
                PerfilRuta.SINUOSA -> SINUOSA
            }
    }
}

/**
 * Lo opcional de una petición: [excluirTuneles], las [paradas] (entre el origen y el destino, en orden), el
 * [rumboOrigenGrados] del coche (para que la ruta salga hacia delante) y los puntos [pasoPor] por los que se fuerza la
 * ruta (la vía actual por delante, una vía conocida), cada uno con su rumbo de marcha en [rumbosPaso] (mismo índice;
 * sin rumbo si falta o es null) para que Valhalla no pida una media vuelta.
 */
internal data class OpcionesPeticion(
    val excluirTuneles: Boolean = false,
    val paradas: List<PuntoGeo> = emptyList(),
    val rumboOrigenGrados: Double? = null,
    val pasoPor: List<PuntoGeo> = emptyList(),
    val rumbosPaso: List<Double?> = emptyList(),
)

/**
 * Petición `route` de Valhalla (docs: valhalla/docs/api/turn-by-turn/api-reference.md, Valhalla 3.6+). Las [paradas]
 * van entre el origen y el destino, en orden. Las opciones de `costing_options.auto` salen de la [VarianteRuta].
 * `exclude_tunnels` es una «hard exclusion» experimental que el motor solo acepta con
 * `service_limits.allow_hard_exclusions`; `FabricaMotorValhalla` lo activa. No se usa `alternates`: solo vale con dos
 * locations y [LectorRutaValhalla] lee una única ruta.
 */
internal object PeticionRuta {
    /** Margen del `heading` del origen: calles que salgan a menos de 45° del rumbo del coche. */
    const val TOLERANCIA_RUMBO_GRADOS = 45
    private const val GRADOS = 360

    fun json(
        origen: PuntoGeo,
        destino: PuntoGeo,
        perfil: PerfilRuta,
        opciones: OpcionesPeticion = OpcionesPeticion(),
    ): String = json(origen, destino, VarianteRuta.de(perfil), opciones)

    fun json(
        origen: PuntoGeo,
        destino: PuntoGeo,
        variante: VarianteRuta,
        opciones: OpcionesPeticion = OpcionesPeticion(),
    ): String =
        buildJsonObject {
            // Origen, paradas y destino son break (por defecto): cada parada cierra una leg con su «has llegado».
            // Los [pasoPor] son `through`: la ruta pasa por ellos sin cerrar leg ni anunciar llegada, con su rumbo si
            // lo hay. El origen lleva el rumbo del coche (si va en marcha) para que la ruta salga hacia delante.
            val pasos = opciones.pasoPor.mapIndexed { i, p -> p to opciones.rumbosPaso.getOrNull(i) }
            val locations =
                listOf(punto(origen, opciones.rumboOrigenGrados)) +
                    pasos.map { (p, rumbo) -> punto(p, rumbo, through = true) } +
                    opciones.paradas.map { punto(it) } + punto(destino)
            put("locations", JsonArray(locations))
            put("costing", "auto")
            costingOptions(variante, opciones.excluirTuneles)?.let { put("costing_options", it) }
            put("units", "kilometers")
            put("language", "es-ES")
            put("directions_type", "instructions")
        }.toString()

    private fun punto(
        p: PuntoGeo,
        rumboGrados: Double? = null,
        through: Boolean = false,
    ): JsonObject =
        buildJsonObject {
            put("lat", p.lat)
            put("lon", p.lon)
            if (through) put("type", "through")
            rumboValido(rumboGrados)?.let {
                put("heading", it)
                put("heading_tolerance", TOLERANCIA_RUMBO_GRADOS)
            }
        }

    /** Rumbo en grados enteros [0, 360) o null si no es finito (Valhalla lo toma como entero 0-360). */
    private fun rumboValido(rumboGrados: Double?): Int? =
        rumboGrados?.takeIf { it.isFinite() }?.let { (Math.round(it).toInt() % GRADOS + GRADOS) % GRADOS }

    private fun costingOptions(
        variante: VarianteRuta,
        excluirTuneles: Boolean,
    ): JsonObject? {
        if (variante.sinOpciones && !excluirTuneles) return null
        val auto =
            buildJsonObject {
                variante.useHighways?.let { put("use_highways", it) }
                variante.useTolls?.let { put("use_tolls", it) }
                variante.topSpeedKmh?.let { put("top_speed", it) }
                variante.useDistance?.let { put("use_distance", it) }
                if (excluirTuneles) put("exclude_tunnels", JsonPrimitive(true))
            }
        return buildJsonObject { put("auto", auto) }
    }
}
