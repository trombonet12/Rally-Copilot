package app.trombito.rallycopilot.data.ruta

import app.trombito.rallycopilot.domain.ruta.PerfilRuta
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PeticionRutaTest {
    private val palma = PuntoGeo(39.5696, 2.6502)
    private val soller = PuntoGeo(39.7667, 2.7150)

    private fun json(
        perfil: PerfilRuta,
        excluirTuneles: Boolean = false,
    ): JsonObject =
        Json
            .parseToJsonElement(
                PeticionRuta.json(palma, soller, perfil, OpcionesPeticion(excluirTuneles = excluirTuneles)),
            ).jsonObject

    private fun auto(peticion: JsonObject): JsonObject =
        peticion
            .getValue("costing_options")
            .jsonObject
            .getValue("auto")
            .jsonObject

    @Test
    fun `petición base en español y kilómetros con instrucciones`() {
        val p = json(PerfilRuta.MAS_RAPIDA)
        assertEquals("auto", p.getValue("costing").jsonPrimitive.content)
        assertEquals("es-ES", p.getValue("language").jsonPrimitive.content)
        assertEquals("kilometers", p.getValue("units").jsonPrimitive.content)
        assertEquals("instructions", p.getValue("directions_type").jsonPrimitive.content)
    }

    @Test
    fun `origen y destino van por orden`() {
        val puntos = json(PerfilRuta.MAS_RAPIDA).getValue("locations").jsonArray.map { it.jsonObject }
        assertEquals(2, puntos.size)
        assertEquals(39.5696, puntos[0].getValue("lat").jsonPrimitive.double, 1e-9)
        assertEquals(2.6502, puntos[0].getValue("lon").jsonPrimitive.double, 1e-9)
        assertEquals(39.7667, puntos[1].getValue("lat").jsonPrimitive.double, 1e-9)
        assertEquals(2.7150, puntos[1].getValue("lon").jsonPrimitive.double, 1e-9)
    }

    @Test
    fun `las paradas van entre el origen y el destino en el orden en que se dan`() {
        val primera = PuntoGeo(39.60, 2.70)
        val segunda = PuntoGeo(39.70, 2.65)
        val p =
            Json
                .parseToJsonElement(
                    PeticionRuta.json(
                        palma,
                        soller,
                        PerfilRuta.MAS_RAPIDA,
                        OpcionesPeticion(paradas = listOf(primera, segunda)),
                    ),
                ).jsonObject
        val lats =
            p.getValue("locations").jsonArray.map {
                it.jsonObject
                    .getValue("lat")
                    .jsonPrimitive.double
            }
        assertEquals(listOf(39.5696, 39.60, 39.70, 39.7667), lats)
    }

    @Test
    fun `la más rápida solo añade un poco de distancia para desempatar`() {
        val auto = auto(json(PerfilRuta.MAS_RAPIDA))
        assertEquals(setOf("use_distance"), auto.keys)
        assertEquals(0.2, auto.getValue("use_distance").jsonPrimitive.double, 0.0)
        assertEquals(VarianteRuta.USE_DISTANCE_DESEMPATE, 0.2, 0.0)
    }

    @Test
    fun `una variante sin ninguna opción no lleva costing_options y use_distance solo va si se da`() {
        val sin = VarianteRuta()
        assertTrue(sin.sinOpciones)
        assertFalse(VarianteRuta.RAPIDA.sinOpciones)
        val peticionSin = Json.parseToJsonElement(PeticionRuta.json(palma, soller, sin)).jsonObject
        assertNull(peticionSin["costing_options"])
        val conDistancia =
            Json
                .parseToJsonElement(PeticionRuta.json(palma, soller, VarianteRuta(useDistance = 0.5)))
                .jsonObject
        assertEquals(0.5, auto(conDistancia).getValue("use_distance").jsonPrimitive.double, 0.0)
    }

    @Test
    fun `las variantes que fijan use_highways no llevan use_distance`() {
        listOf(PerfilRuta.EQUILIBRADA, PerfilRuta.SINUOSA).forEach {
            assertFalse("use_distance" in auto(json(it)))
        }
        val muySinuosa =
            Json.parseToJsonElement(PeticionRuta.json(palma, soller, VarianteRuta.MUY_SINUOSA)).jsonObject
        assertFalse("use_distance" in auto(muySinuosa))
    }

    @Test
    fun `la sinuosa evita autopistas y peajes y limita la velocidad`() {
        val auto = auto(json(PerfilRuta.SINUOSA))
        assertEquals(0.0, auto.getValue("use_highways").jsonPrimitive.double, 0.0)
        assertEquals(0.0, auto.getValue("use_tolls").jsonPrimitive.double, 0.0)
        assertEquals(70.0, auto.getValue("top_speed").jsonPrimitive.double, 0.0)
        assertFalse("exclude_tunnels" in auto)
    }

    @Test
    fun `la equilibrada deja las autovias a medio gas, sin peajes ni limite de velocidad`() {
        val auto = auto(json(PerfilRuta.EQUILIBRADA))
        assertEquals(0.3, auto.getValue("use_highways").jsonPrimitive.double, 0.0)
        assertEquals(0.0, auto.getValue("use_tolls").jsonPrimitive.double, 0.0)
        assertFalse("top_speed" in auto)
    }

    @Test
    fun `cada variante envia solo las opciones que tiene`() {
        fun auto(variante: VarianteRuta) =
            Json
                .parseToJsonElement(PeticionRuta.json(palma, soller, variante))
                .jsonObject["costing_options"]
                ?.jsonObject
                ?.getValue("auto")
                ?.jsonObject
        assertEquals(setOf("use_distance"), auto(VarianteRuta.RAPIDA)!!.keys)
        assertEquals(50.0, auto(VarianteRuta.MUY_SINUOSA)!!.getValue("top_speed").jsonPrimitive.double, 0.0)
        assertEquals(setOf("use_highways", "use_tolls"), auto(VarianteRuta.POCAS_AUTOVIAS)!!.keys)
        assertEquals(setOf("use_highways", "use_tolls", "top_speed"), auto(VarianteRuta.SINUOSA)!!.keys)
    }

    @Test
    fun `excluir túneles se añade solo si se pide`() {
        val sinuosa = auto(json(PerfilRuta.SINUOSA, excluirTuneles = true))
        assertTrue(
            sinuosa
                .getValue("exclude_tunnels")
                .jsonPrimitive.content
                .toBoolean(),
        )
        val rapida = auto(json(PerfilRuta.MAS_RAPIDA, excluirTuneles = true))
        assertTrue(
            rapida
                .getValue("exclude_tunnels")
                .jsonPrimitive.content
                .toBoolean(),
        )
        assertFalse("use_highways" in rapida)
        assertTrue("use_distance" in rapida)
    }

    private fun locations(rumbo: Double?): List<JsonObject> =
        Json
            .parseToJsonElement(
                PeticionRuta.json(palma, soller, PerfilRuta.MAS_RAPIDA, OpcionesPeticion(rumboOrigenGrados = rumbo)),
            ).jsonObject
            .getValue("locations")
            .jsonArray
            .map { it.jsonObject }

    @Test
    fun `el origen lleva el rumbo y la tolerancia y el destino no`() {
        val puntos = locations(123.6)
        assertEquals(
            124,
            puntos[0]
                .getValue("heading")
                .jsonPrimitive.content
                .toInt(),
        )
        assertEquals(
            45,
            puntos[0]
                .getValue("heading_tolerance")
                .jsonPrimitive.content
                .toInt(),
        )
        assertFalse(puntos[1].containsKey("heading"))
        assertFalse(puntos[1].containsKey("heading_tolerance"))
    }

    @Test
    fun `el rumbo se normaliza a 0-359 y sin rumbo no hay heading`() {
        assertEquals(
            0,
            locations(359.7)[0]
                .getValue("heading")
                .jsonPrimitive.content
                .toInt(),
        )
        assertEquals(
            350,
            locations(-10.0)[0]
                .getValue("heading")
                .jsonPrimitive.content
                .toInt(),
        )
        assertFalse(locations(null)[0].containsKey("heading"))
        assertFalse(locations(Double.NaN)[0].containsKey("heading"))
        assertFalse(locations(null)[0].containsKey("heading_tolerance"))
    }

    @Test
    fun `los puntos de paso van entre origen y destino como through y el rumbo se queda en el origen`() {
        val paso = listOf(PuntoGeo(39.62, 2.66), PuntoGeo(39.70, 2.69))
        val peticion =
            Json
                .parseToJsonElement(
                    PeticionRuta.json(
                        palma,
                        soller,
                        PerfilRuta.MAS_RAPIDA,
                        OpcionesPeticion(rumboOrigenGrados = 90.0, pasoPor = paso),
                    ),
                ).jsonObject
        val puntos = peticion.getValue("locations").jsonArray.map { it.jsonObject }
        assertEquals(4, puntos.size)
        assertEquals(39.62, puntos[1].getValue("lat").jsonPrimitive.double, 1e-9)
        assertEquals(39.70, puntos[2].getValue("lat").jsonPrimitive.double, 1e-9)
        assertEquals(39.7667, puntos[3].getValue("lat").jsonPrimitive.double, 1e-9)
        assertEquals(listOf(null, "through", "through", null), puntos.map { it["type"]?.jsonPrimitive?.content })
        assertTrue(puntos[0].containsKey("heading"))
        assertFalse(puntos[1].containsKey("heading"))
    }

    @Test
    fun `cada punto de paso lleva su rumbo si se da y los demas no`() {
        val paso = listOf(PuntoGeo(39.62, 2.66), PuntoGeo(39.70, 2.69))
        val peticion =
            Json
                .parseToJsonElement(
                    PeticionRuta.json(
                        palma,
                        soller,
                        PerfilRuta.MAS_RAPIDA,
                        OpcionesPeticion(pasoPor = paso, rumbosPaso = listOf(45.4, null)),
                    ),
                ).jsonObject
        val puntos = peticion.getValue("locations").jsonArray.map { it.jsonObject }
        assertEquals(45, puntos[1].getValue("heading").jsonPrimitive.int)
        assertEquals(PeticionRuta.TOLERANCIA_RUMBO_GRADOS, puntos[1].getValue("heading_tolerance").jsonPrimitive.int)
        assertEquals("through", puntos[1].getValue("type").jsonPrimitive.content)
        assertFalse(puntos[2].containsKey("heading"))
        assertFalse(puntos[0].containsKey("heading"))
        assertFalse(puntos[3].containsKey("heading"))
    }
}
