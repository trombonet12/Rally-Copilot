package app.trombito.rallycopilot.motor.alertas

/**
 * Subtipo y matiz de una incidencia a partir de los campos DATEX de un registro (los que ya lee [ClasificadorDatex]).
 * El tipo no cambia: esto solo afina el icono y el título dentro de «meteo» y «otra», y añade el matiz de carriles.
 */
internal object SubtiposDatex {
    /** Hojas de «otra» que dan el subtipo, las mismas que usa [ClasificadorDatex.descripcion]. */
    private val DETALLES_OTRA =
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

    /** Valores de `poorEnvironmentType` y de obstáculos del entorno de los feeds reales (la lluvia no tiene propio). */
    private val SUBTIPO_METEO =
        mapOf(
            "rockfalls" to SubtipoIncidencia.DESPRENDIMIENTO,
            "flooding" to SubtipoIncidencia.INUNDACION,
            "avalanches" to SubtipoIncidencia.NIEVE,
            "snowDrifts" to SubtipoIncidencia.NIEVE,
            "snowfall" to SubtipoIncidencia.NIEVE,
            "heavySnowfall" to SubtipoIncidencia.NIEVE,
            "frost" to SubtipoIncidencia.NIEVE,
            "ice" to SubtipoIncidencia.NIEVE,
            "blackIce" to SubtipoIncidencia.NIEVE,
            "snowOnTheRoad" to SubtipoIncidencia.NIEVE,
            "fog" to SubtipoIncidencia.NIEBLA,
            "visibilityReduced" to SubtipoIncidencia.NIEBLA,
            "smokeHazard" to SubtipoIncidencia.NIEBLA,
            "freezingFog" to SubtipoIncidencia.NIEBLA,
            "denseFog" to SubtipoIncidencia.NIEBLA,
            "moderateFog" to SubtipoIncidencia.NIEBLA,
            "patchyFog" to SubtipoIncidencia.NIEBLA,
            "strongWinds" to SubtipoIncidencia.VIENTO,
            "gustyWinds" to SubtipoIncidencia.VIENTO,
            "stormForceWinds" to SubtipoIncidencia.VIENTO,
            "crosswinds" to SubtipoIncidencia.VIENTO,
            "gales" to SubtipoIncidencia.VIENTO,
        )

    private val SUBTIPO_OTRA =
        mapOf(
            "brokenDownVehicle" to SubtipoIncidencia.AVERIADO,
            "vehicleStuck" to SubtipoIncidencia.AVERIADO,
            "vehicleRecovery" to SubtipoIncidencia.AVERIADO,
            "vehicleOnFire" to SubtipoIncidencia.INCENDIO,
            "forestFire" to SubtipoIncidencia.INCENDIO,
            "objectOnTheRoad" to SubtipoIncidencia.OBJETO,
            "spillageOnTheRoad" to SubtipoIncidencia.VERTIDO,
            "athleticsMeeting" to SubtipoIncidencia.EVENTO,
            "motorSportRaceMeeting" to SubtipoIncidencia.EVENTO,
            "publicEvent" to SubtipoIncidencia.EVENTO,
            "vehicleWithOverwideLoad" to SubtipoIncidencia.VEHICULO_ESPECIAL,
            "slowVehicle" to SubtipoIncidencia.VEHICULO_ESPECIAL,
            "vehicleCarryingHazardousMaterials" to SubtipoIncidencia.VEHICULO_ESPECIAL,
            "damagedRoadSurface" to SubtipoIncidencia.FIRME_DETERIORADO,
        )

    /** Hojas de meteo que dan el subtipo, de las que se lee la primera que aparezca. */
    private val DETALLES_METEO =
        listOf("environmentalObstructionType", "poorEnvironmentType", "weatherRelatedRoadConditionType")

    private val MATIZ_GESTION =
        mapOf(
            "laneClosures" to MatizIncidencia.CARRIL_CORTADO,
            "doNotUseSpecifiedLanesOrCarriageways" to MatizIncidencia.CARRIL_CORTADO,
            "singleAlternateLineTraffic" to MatizIncidencia.CIRCULACION_ALTERNA,
            "intermittentShortTermClosures" to MatizIncidencia.CIRCULACION_ALTERNA,
            "lanesDeviated" to MatizIncidencia.DESVIO,
            "newRoadworksLayout" to MatizIncidencia.DESVIO,
            "narrowLanes" to MatizIncidencia.CARRIL_ESTRECHO,
        )

    /**
     * Subtipo de un registro de [tipo] meteo u otra (nada para los demás tipos ni si el detalle no se reconoce).
     * El detalle de «otra» es el mismo que usa [ClasificadorDatex.descripcion].
     */
    fun subtipo(
        registro: RegistroDatex,
        tipo: TipoIncidencia,
    ): SubtipoIncidencia? {
        val h = registro.hojas
        val subtipo =
            when (tipo) {
                TipoIncidencia.METEO -> DETALLES_METEO.firstNotNullOfOrNull { h[it]?.let(SUBTIPO_METEO::get) }
                TipoIncidencia.OTRA -> subtipoDeOtra(h)
                else -> null
            }
        return subtipo?.takeIf { it.tipo == tipo }
    }

    private fun subtipoDeOtra(h: Map<String, String>): SubtipoIncidencia? =
        DETALLES_OTRA.firstNotNullOfOrNull { h[it]?.let(SUBTIPO_OTRA::get) }
            ?: if (h["causeType"] == "publicEvent") SubtipoIncidencia.EVENTO else null

    /** Matiz de la gestión de carriles de un registro (nada si no hay o no es de los que tienen icono). */
    fun matiz(registro: RegistroDatex): MatizIncidencia? {
        val h = registro.hojas
        return MATIZ_GESTION[h["roadOrCarriagewayOrLaneManagementType"]]
            ?: if (h["trafficRestrictionType"] == "lanesBlocked") MatizIncidencia.CARRIL_CORTADO else null
    }
}
