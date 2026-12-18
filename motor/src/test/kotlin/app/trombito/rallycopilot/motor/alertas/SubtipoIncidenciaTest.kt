package app.trombito.rallycopilot.motor.alertas

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

/**
 * Subtipo y matiz de una incidencia a partir de los campos DATEX que ya lee [ClasificadorDatex]. El tipo
 * (`TipoIncidencia`) no cambia: el subtipo solo afina el icono y el título dentro de «meteo» y «otra».
 */
class SubtipoIncidenciaTest {
    private fun registro(vararg hojas: Pair<String, String>): RegistroDatex {
        val r = RegistroDatex("GenericSituationRecord")
        hojas.forEach { (nombre, valor) -> r.hoja(nombre, valor) }
        return r
    }

    private fun subtipo(vararg hojas: Pair<String, String>): SubtipoIncidencia? {
        val r = registro(*hojas)
        return SubtiposDatex.subtipo(r, ClasificadorDatex.tipo(r))
    }

    private fun matiz(vararg hojas: Pair<String, String>): MatizIncidencia? = SubtiposDatex.matiz(registro(*hojas))

    private val entorno = "causeType" to "environmentalObstruction"

    // ---- Meteo

    @Test
    fun `desprendimientos inundacion y aludes son subtipos de meteo`() {
        assertEquals(
            SubtipoIncidencia.DESPRENDIMIENTO,
            subtipo(entorno, "environmentalObstructionType" to "rockfalls"),
        )
        assertEquals(
            SubtipoIncidencia.INUNDACION,
            subtipo(entorno, "environmentalObstructionType" to "flooding"),
        )
        assertEquals(
            SubtipoIncidencia.NIEVE,
            subtipo(entorno, "environmentalObstructionType" to "avalanches"),
        )
    }

    @Test
    fun `niebla viento y nieve salen de las condiciones meteorologicas adversas`() {
        val adversas = "causeType" to "poorEnvironment"
        assertEquals(SubtipoIncidencia.NIEBLA, subtipo(adversas, "poorEnvironmentType" to "fog"))
        assertEquals(SubtipoIncidencia.VIENTO, subtipo(adversas, "poorEnvironmentType" to "strongWinds"))
        assertEquals(SubtipoIncidencia.NIEVE, subtipo(adversas, "poorEnvironmentType" to "heavySnowfall"))
        val calzada = "causeType" to "weatherRelatedRoadConditions"
        assertEquals(SubtipoIncidencia.NIEVE, subtipo(calzada, "weatherRelatedRoadConditionType" to "snowOnTheRoad"))
        assertEquals(SubtipoIncidencia.NIEVE, subtipo(calzada, "weatherRelatedRoadConditionType" to "ice"))
    }

    @Test
    fun `los valores reales de los feeds dan nieve, niebla y viento y la lluvia queda generica`() {
        val adversas = "causeType" to "poorEnvironment"
        assertEquals(SubtipoIncidencia.NIEVE, subtipo(adversas, "poorEnvironmentType" to "snowfall"))
        assertEquals(SubtipoIncidencia.NIEVE, subtipo(adversas, "poorEnvironmentType" to "frost"))
        assertEquals(SubtipoIncidencia.NIEBLA, subtipo(adversas, "poorEnvironmentType" to "visibilityReduced"))
        assertEquals(SubtipoIncidencia.VIENTO, subtipo(adversas, "poorEnvironmentType" to "gustyWinds"))
        assertNull(subtipo(adversas, "poorEnvironmentType" to "rain"))
        assertNull(subtipo(adversas, "poorEnvironmentType" to "heavyRain"))
        val lluvia = registro(adversas, "poorEnvironmentType" to "rain")
        assertEquals(TipoIncidencia.METEO, ClasificadorDatex.tipo(lluvia))
    }

    @Test
    fun `los vehiculos lentos y de mercancias peligrosas son vehiculo especial`() {
        assertEquals(SubtipoIncidencia.VEHICULO_ESPECIAL, subtipo("vehicleObstructionType" to "slowVehicle"))
        val peligrosas = "vehicleObstructionType" to "vehicleCarryingHazardousMaterials"
        assertEquals(SubtipoIncidencia.VEHICULO_ESPECIAL, subtipo(peligrosas))
        assertEquals(SubtipoIncidencia.INCENDIO, subtipo("vehicleObstructionType" to "vehicleOnFire"))
        assertNull(subtipo("vehicleObstructionType" to "vehicleOnWrongCarriageway"))
    }

    @Test
    fun `una condicion adversa que no se conoce se queda sin subtipo y sigue siendo meteo`() {
        val adversas = "causeType" to "poorEnvironment"
        assertNull(subtipo(adversas, "poorEnvironmentType" to "algoRaro"))
        assertNull(subtipo(adversas))
        val r = registro(adversas, "poorEnvironmentType" to "algoRaro")
        assertEquals(TipoIncidencia.METEO, ClasificadorDatex.tipo(r))
    }

    @Test
    fun `un registro con un campo de condiciones adversas es meteo aunque no traiga la causa`() {
        val r = registro("poorEnvironmentType" to "fog")
        assertEquals(TipoIncidencia.METEO, ClasificadorDatex.tipo(r))
        assertEquals(SubtipoIncidencia.NIEBLA, SubtiposDatex.subtipo(r, TipoIncidencia.METEO))
    }

    // ---- Otra

    @Test
    fun `cada detalle de otra tiene su subtipo`() {
        val casos =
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
                "damagedRoadSurface" to SubtipoIncidencia.FIRME_DETERIORADO,
            )
        casos.forEach { (valor, esperado) ->
            val r = registro("obstructionType" to valor)
            assertEquals(valor, esperado, SubtiposDatex.subtipo(r, TipoIncidencia.OTRA))
        }
    }

    @Test
    fun `el incendio forestal es otra y no meteo y lleva el subtipo de incendio`() {
        val r = registro(entorno, "environmentalObstructionType" to "forestFire")
        val tipo = ClasificadorDatex.tipo(r)
        assertEquals(TipoIncidencia.OTRA, tipo)
        assertEquals(SubtipoIncidencia.INCENDIO, SubtiposDatex.subtipo(r, tipo))
    }

    @Test
    fun `una otra sin detalle conocido no tiene subtipo`() {
        assertNull(subtipo("causeType" to "other"))
        assertNull(subtipo("vehicleObstructionType" to "algoNuevo"))
    }

    // ---- Los demas tipos no llevan subtipo

    @Test
    fun `obras accidentes retenciones y cortes no tienen subtipo`() {
        assertNull(subtipo("causeType" to "roadMaintenance"))
        assertNull(subtipo("causeType" to "accident", "accidentType" to "accident"))
        assertNull(subtipo("abnormalTrafficType" to "queuingTraffic"))
        assertNull(subtipo("roadOrCarriagewayOrLaneManagementType" to "roadClosed"))
    }

    @Test
    fun `un subtipo solo vale en su tipo y un corte por desprendimientos queda en corte sin subtipo`() {
        val r =
            registro(
                entorno,
                "environmentalObstructionType" to "rockfalls",
                "roadOrCarriagewayOrLaneManagementType" to "roadClosed",
            )
        val tipo = ClasificadorDatex.tipo(r)
        assertEquals(TipoIncidencia.CORTE, tipo)
        assertNull(SubtiposDatex.subtipo(r, tipo))
    }

    @Test
    fun `cada subtipo declara el tipo al que pertenece`() {
        val meteo =
            setOf(
                SubtipoIncidencia.DESPRENDIMIENTO,
                SubtipoIncidencia.INUNDACION,
                SubtipoIncidencia.NIEVE,
                SubtipoIncidencia.NIEBLA,
                SubtipoIncidencia.VIENTO,
            )
        SubtipoIncidencia.entries.forEach {
            val esperado = if (it in meteo) TipoIncidencia.METEO else TipoIncidencia.OTRA
            assertEquals(it.name, esperado, it.tipo)
        }
        assertTrue(SubtipoIncidencia.entries.size == 12)
    }

    // ---- Matices

    @Test
    fun `los matices de gestion de carriles se agrupan en cuatro`() {
        val gestion = "roadOrCarriagewayOrLaneManagementType"
        assertEquals(MatizIncidencia.CARRIL_CORTADO, matiz(gestion to "laneClosures"))
        assertEquals(MatizIncidencia.CARRIL_CORTADO, matiz(gestion to "doNotUseSpecifiedLanesOrCarriageways"))
        assertEquals(MatizIncidencia.CARRIL_CORTADO, matiz("trafficRestrictionType" to "lanesBlocked"))
        assertEquals(MatizIncidencia.CIRCULACION_ALTERNA, matiz(gestion to "singleAlternateLineTraffic"))
        assertEquals(MatizIncidencia.CIRCULACION_ALTERNA, matiz(gestion to "intermittentShortTermClosures"))
        assertEquals(MatizIncidencia.DESVIO, matiz(gestion to "lanesDeviated"))
        assertEquals(MatizIncidencia.DESVIO, matiz(gestion to "newRoadworksLayout"))
        assertEquals(MatizIncidencia.CARRIL_ESTRECHO, matiz(gestion to "narrowLanes"))
    }

    @Test
    fun `sin gestion de carriles o con una que no es matiz no hay matiz`() {
        assertNull(matiz())
        assertNull(matiz("roadOrCarriagewayOrLaneManagementType" to "weightRestrictionInOperation"))
        assertNull(matiz("roadOrCarriagewayOrLaneManagementType" to "carriagewayClosures"))
        assertNull(matiz("roadOrCarriagewayOrLaneManagementType" to "roadClosed"))
    }

    // ---- De punta a punta, con el lector

    private val cabecera =
        """<?xml version="1.0" encoding="UTF-8"?>
        <d2:payload xmlns:com="http://levelC/schema/3/common" xmlns:loc="http://levelC/schema/3/locationReferencing"
          xmlns:d2="http://levelC/schema/3/d2Payload" xmlns:sit="http://levelC/schema/3/situation"
          xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance">
        <com:publicationTime>2026-11-01T14:19:18.632+01:00</com:publicationTime>"""

    private fun etiqueta(
        nombre: String,
        valor: String?,
    ) = valor?.let { "<$nombre>$it</$nombre>" } ?: ""

    private fun leer(
        causa: String,
        detalle: String,
        gestion: String? = null,
        limite: Int? = null,
    ): Incidencia {
        val xml =
            """$cabecera<sit:situation id="1">
            <sit:headerInformation><com:informationStatus>real</com:informationStatus></sit:headerInformation>
            <sit:situationRecord xsi:type="sit:GenericSituationRecord" id="r" version="1">
              <sit:validity><com:validityStatus>active</com:validityStatus>
                <com:validityTimeSpecification>
                  <com:overallStartTime>2026-11-01T10:00:00.000+01:00</com:overallStartTime>
                </com:validityTimeSpecification></sit:validity>
              <sit:cause><sit:causeType>$causa</sit:causeType></sit:cause>
              <sit:locationReference xsi:type="loc:PointLocation">
                <loc:supplementaryPositionalDescription><loc:roadInformation><loc:roadName>Ma-10</loc:roadName>
                </loc:roadInformation></loc:supplementaryPositionalDescription>
                <loc:tpegPointLocation><loc:point><loc:pointCoordinates>
                  <loc:latitude>39.70</loc:latitude><loc:longitude>2.90</loc:longitude>
                </loc:pointCoordinates></loc:point></loc:tpegPointLocation>
              </sit:locationReference>
              $detalle
              ${etiqueta("sit:roadOrCarriagewayOrLaneManagementType", gestion)}
              ${etiqueta("sit:temporarySpeedLimit", limite?.toString())}
            </sit:situationRecord></sit:situation></d2:payload>"""
        val ok = LectorDatex.leer(LectorXmlStax(ByteArrayInputStream(xml.toByteArray()))) as ResultadoDatex.Ok
        return ok.incidencias.single()
    }

    @Test
    fun `el lector pone el subtipo en la incidencia de desprendimientos`() {
        val i =
            leer(
                "environmentalObstruction",
                "<sit:environmentalObstructionType>rockfalls</sit:environmentalObstructionType>",
            )
        assertEquals(TipoIncidencia.METEO, i.tipo)
        assertEquals(SubtipoIncidencia.DESPRENDIMIENTO, i.subtipo)
        assertNull(i.matiz)
    }

    @Test
    fun `el lector pone el subtipo de vehiculo averiado y el matiz de unas obras con circulacion alterna`() {
        val roto = "<sit:vehicleObstructionType>brokenDownVehicle</sit:vehicleObstructionType>"
        val averiado = leer("vehicleObstruction", roto)
        assertEquals(TipoIncidencia.OTRA, averiado.tipo)
        assertEquals(SubtipoIncidencia.AVERIADO, averiado.subtipo)

        val obras = leer("roadMaintenance", "", gestion = "singleAlternateLineTraffic")
        assertEquals(TipoIncidencia.OBRAS, obras.tipo)
        assertNull(obras.subtipo)
        assertEquals(MatizIncidencia.CIRCULACION_ALTERNA, obras.matiz)
    }

    @Test
    fun `un limite temporal de velocidad es un matiz cuando no hay otro`() {
        val obras = leer("roadMaintenance", "", limite = 60)
        assertEquals(60, obras.limiteTemporalKmh)
        assertEquals(MatizIncidencia.LIMITE_TEMPORAL, obras.matiz)

        val conGestion = leer("roadMaintenance", "", gestion = "laneClosures", limite = 60)
        assertEquals(MatizIncidencia.CARRIL_CORTADO, conGestion.matiz)
    }

    @Test
    fun `una incidencia hecha a mano sin subtipo ni matiz los lleva a null`() {
        val i = Incidencia("x", TipoIncidencia.OBRAS, emptyList(), null, "Obras", null, null, null)
        assertNull(i.subtipo)
        assertNull(i.matiz)
    }
}
