package app.trombito.rallycopilot.motor.alertas

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.geo.RANGO_LATITUD
import app.trombito.rallycopilot.motor.geo.RANGO_LONGITUD
import java.time.Instant
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException

/** Un `situationRecord` DATEX en construcción: solo se guardan las hojas que interesan (la primera de cada nombre). */
internal class RegistroDatex(
    val xsiTipo: String?,
) {
    val hojas = HashMap<String, String>()

    /** Valores de las hojas que pueden repetirse en un registro ([MULTIPLES]), en orden de aparición. */
    val listas = HashMap<String, MutableList<String>>()

    /** Comentarios públicos por idioma (`null` si no se indica); solo el primero de cada idioma. */
    val comentarios = LinkedHashMap<String?, String>()
    private val desde = ArrayList<PuntoGeo>()
    private val puntuales = ArrayList<PuntoGeo>()
    private val hasta = ArrayList<PuntoGeo>()

    /** Puntos en orden desde, puntuales, hasta (en el XML el `to` suele venir antes que el `from`). */
    val puntos: List<PuntoGeo> get() = desde + puntuales + hasta

    fun hoja(
        nombreOriginal: String,
        texto: String,
    ) {
        // El dialecto v1 (SCT, Trafikoa) llama distinto a lo mismo: se lleva a los nombres del v3.7.
        val nombre = ALIAS[nombreOriginal] ?: nombreOriginal
        // `roadOrCarriagewayOrLaneManagementType` sale dos veces: «other» en la causa y el real en el registro.
        val sustituible = nombre !in hojas || hojas[nombre] == "other"
        when {
            texto.isEmpty() -> Unit
            nombre in MULTIPLES -> listas.getOrPut(nombre) { ArrayList() }.add(valorDe(nombreOriginal, texto))
            nombre in HOJAS && sustituible -> hojas[nombre] = texto
        }
    }

    /** El destino del dialecto v1 (`directionNamed`) viene en mayúsculas; Trafikoa pone «AMBOS» si va en los dos. */
    private fun valorDe(
        nombreOriginal: String,
        texto: String,
    ) = when {
        nombreOriginal != "directionNamed" -> texto
        texto.equals("AMBOS", ignoreCase = true) -> "ambos sentidos"
        else -> aNombrePropio(texto)
    }

    fun comentario(
        idioma: String?,
        texto: String,
    ) {
        if (texto.isNotEmpty()) comentarios.putIfAbsent(idioma, texto)
    }

    fun punto(
        rol: String?,
        lat: Double?,
        lon: Double?,
    ) {
        if (lat == null || lon == null || !coordenadaValida(lat, lon)) return
        val punto = PuntoGeo(lat, lon)
        when (rol) {
            "from" -> desde.add(punto)
            "to" -> hasta.add(punto)
            else -> puntuales.add(punto)
        }
    }

    private fun coordenadaValida(
        lat: Double,
        lon: Double,
    ): Boolean = lat in RANGO_LATITUD && lon in RANGO_LONGITUD

    /** `false` si el registro no está vigente (solo se descarta `suspended`; sin estado se da por vigente). */
    val vigente: Boolean get() = hojas["validityStatus"] != "suspended"

    private companion object {
        val HOJAS =
            setOf(
                "validityStatus",
                "overallStartTime",
                "overallEndTime",
                "severity",
                "causeType",
                "roadOrCarriagewayOrLaneManagementType",
                "accidentType",
                "obstructionType",
                "vehicleObstructionType",
                "environmentalObstructionType",
                "infrastructureDamageType",
                "roadMaintenanceType",
                "abnormalTrafficType",
                "speedManagementType",
                "nonWeatherRelatedRoadConditionType",
                "generalInstructionToRoadUsersType",
                "roadName",
                "tpegDirection",
                "carriageway",
                "temporarySpeedLimit",
                // Dialecto v1 (SCT y Trafikoa).
                "roadNumber",
                "impactOnTraffic",
                "constructionWorkType",
                "trafficRestrictionType",
                "publicEventType",
                "roadsideAssistanceType",
                // Condiciones meteorológicas adversas (niebla, viento, nieve). VERIFICAR que los feeds las traen.
                "poorEnvironmentType",
                "weatherRelatedRoadConditionType",
            )

        /**
         * Hojas que pueden salir varias veces (un registro lineal trae un punto kilométrico por extremo). En el
         * dialecto v1 la distancia al punto de referencia (`referencePointDistance`, en metros) hace de PK.
         */
        val MULTIPLES =
            setOf("kilometerPoint", "municipality", "laneUsage", "roadDestination", "referencePointDistance")

        /** Nombres del dialecto v1 y su equivalente del v3.7. */
        val ALIAS =
            mapOf(
                "effectOnRoadLayout" to "roadOrCarriagewayOrLaneManagementType",
                "lanes" to "laneUsage",
                "directionNamed" to "roadDestination",
            )
    }
}

/** Convierte los registros DATEX de una situación en una [Incidencia] (tipo, descripción corta, gravedad, fechas). */
internal object ClasificadorDatex {
    private val DETALLES =
        listOf(
            "accidentType",
            "obstructionType",
            "vehicleObstructionType",
            "environmentalObstructionType",
            "infrastructureDamageType",
            "abnormalTrafficType",
            "speedManagementType",
            "nonWeatherRelatedRoadConditionType",
            "generalInstructionToRoadUsersType",
            "publicEventType",
            "roadsideAssistanceType",
        )

    /** De más a menos grave: el tipo de una situación con varios registros es el primero de esta lista que aparezca. */
    private val PRIORIDAD =
        listOf(
            TipoIncidencia.CORTE,
            TipoIncidencia.ACCIDENTE,
            TipoIncidencia.METEO,
            TipoIncidencia.RETENCION,
            TipoIncidencia.OBRAS,
            TipoIncidencia.OTRA,
        )

    /**
     * Causas de meteo que no son un obstáculo del entorno, y hojas que por sí solas delatan una condición adversa.
     * `weatherRelatedRoadConditionType` solo es compatibilidad con el perfil genérico: ningún feed lo emite.
     */
    private val CAUSAS_METEO = setOf("poorEnvironment", "weatherRelatedRoadConditions")
    private val HOJAS_METEO = listOf("poorEnvironmentType", "weatherRelatedRoadConditionType")

    private val GESTION =
        mapOf(
            "laneClosures" to "carril cortado",
            "carriagewayClosures" to "calzada cortada",
            "narrowLanes" to "carril estrecho",
            "singleAlternateLineTraffic" to "circulación alterna",
            "lanesDeviated" to "carril desviado",
            "newRoadworksLayout" to "nueva disposición",
            "intermittentShortTermClosures" to "cortes intermitentes",
            "doNotUseSpecifiedLanesOrCarriageways" to "carriles cerrados",
            "weightRestrictionInOperation" to "limitación de peso",
        )

    private val BASE_OTRA =
        mapOf(
            "vehicleStuck" to "Vehículo detenido",
            "brokenDownVehicle" to "Vehículo averiado",
            "vehicleRecovery" to "Retirada de vehículo",
            "athleticsMeeting" to "Prueba atlética",
            "motorSportRaceMeeting" to "Prueba de motor",
            "vehicleOnFire" to "Vehículo en llamas",
            "vehicleWithOverwideLoad" to "Vehículo con carga ancha",
            "objectOnTheRoad" to "Objeto en la calzada",
            "spillageOnTheRoad" to "Vertido en la calzada",
            "damagedRoadSurface" to "Firme en mal estado",
            "forestFire" to "Incendio forestal",
        )

    private val BASE_METEO =
        mapOf(
            "rockfalls" to "Desprendimientos",
            "flooding" to "Inundación",
            "avalanches" to "Aludes",
        )

    private val BASE_RETENCION =
        mapOf(
            "queuingTraffic" to "Cola",
            "stationaryTraffic" to "Tráfico detenido",
            "heavyTraffic" to "Tráfico denso",
            "stopAndGo" to "Tráfico con paradas",
        )

    /** Dialecto v1 (Trafikoa): qué parte de la calzada queda inutilizada. */
    private val RESTRICCION =
        mapOf(
            "lanesBlocked" to "carriles cortados",
            "roadPartiallyObstructed" to "calzada parcialmente obstruida",
        )

    /** Gravedad según el impacto en el tráfico del dialecto v1 (`freeFlow` y `unknown` no dicen nada). */
    fun gravedadDelImpacto(texto: String?): GravedadIncidencia? =
        when (texto) {
            "heavy" -> GravedadIncidencia.BAJA
            "congested" -> GravedadIncidencia.MEDIA
            "impossible" -> GravedadIncidencia.ALTA
            else -> null
        }

    /** La carretera: `roadName` (v3.7) o, en el dialecto v1, `roadNumber`. */
    fun carretera(hojas: Map<String, String>): String? = hojas["roadName"] ?: hojas["roadNumber"]

    /** Tipo de un registro. */
    fun tipo(registro: RegistroDatex): TipoIncidencia {
        val h = registro.hojas
        val causa = h["causeType"]
        return when {
            h["roadOrCarriagewayOrLaneManagementType"] == "roadClosed" -> {
                TipoIncidencia.CORTE
            }

            h["trafficRestrictionType"] == "roadBlocked" -> {
                TipoIncidencia.CORTE
            }

            registro.xsiTipo == "AbnormalTraffic" || "abnormalTrafficType" in h -> {
                TipoIncidencia.RETENCION
            }

            causa == "accident" || "accidentType" in h -> {
                TipoIncidencia.ACCIDENTE
            }

            esMeteo(h) -> {
                TipoIncidencia.METEO
            }

            causa == "roadMaintenance" || "roadMaintenanceType" in h || "constructionWorkType" in h -> {
                TipoIncidencia.OBRAS
            }

            else -> {
                TipoIncidencia.OTRA
            }
        }
    }

    private fun esMeteo(h: Map<String, String>): Boolean {
        val causa = h["causeType"]
        val entorno = causa == "environmentalObstruction" && h["environmentalObstructionType"] != "forestFire"
        return entorno || causa in CAUSAS_METEO || HOJAS_METEO.any { it in h }
    }

    /** Texto corto en español: «Obras en Ma-15, calzada cortada», «Accidente», «Carretera cortada en Ma-1131». */
    fun descripcion(
        registro: RegistroDatex,
        tipo: TipoIncidencia,
    ): String {
        val h = registro.hojas
        val via = carretera(h)?.let { " en $it" } ?: ""
        val matiz = if (tipo == TipoIncidencia.CORTE) null else matiz(h)
        return base(h, tipo) + via + (matiz?.let { ", $it" } ?: "")
    }

    private fun base(
        h: Map<String, String>,
        tipo: TipoIncidencia,
    ): String =
        when (tipo) {
            TipoIncidencia.CORTE -> "Carretera cortada"
            TipoIncidencia.ACCIDENTE -> "Accidente"
            TipoIncidencia.OBRAS -> "Obras"
            TipoIncidencia.RETENCION -> BASE_RETENCION[h["abnormalTrafficType"]] ?: "Tráfico lento"
            TipoIncidencia.METEO -> BASE_METEO[h["environmentalObstructionType"]] ?: "Condiciones adversas"
            TipoIncidencia.OTRA -> BASE_OTRA[DETALLES.firstNotNullOfOrNull { h[it] }] ?: "Incidencia"
        }

    private fun matiz(h: Map<String, String>): String? =
        GESTION[h["roadOrCarriagewayOrLaneManagementType"]]
            ?: RESTRICCION[h["trafficRestrictionType"]]
            ?: if ("speedManagementType" in h) "limitación de velocidad" else null

    /** El tipo más grave de entre los [tipos]. */
    fun masGrave(tipos: Collection<TipoIncidencia>): TipoIncidencia = PRIORIDAD.first { it in tipos }

    fun gravedad(texto: String?): GravedadIncidencia? =
        when (texto) {
            "lowest", "low" -> GravedadIncidencia.BAJA
            "medium" -> GravedadIncidencia.MEDIA
            "high", "highest" -> GravedadIncidencia.ALTA
            else -> null
        }

    /** Fecha ISO-8601 con zona a instante; `null` si no se entiende. */
    fun instante(texto: String?): Instant? =
        try {
            texto?.let { OffsetDateTime.parse(it).toInstant() }
        } catch (_: DateTimeParseException) {
            null
        }
}
