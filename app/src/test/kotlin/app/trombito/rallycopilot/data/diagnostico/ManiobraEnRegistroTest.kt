package app.trombito.rallycopilot.data.diagnostico

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.ruta.EstadoRuta
import app.trombito.rallycopilot.motor.ruta.Maniobra
import app.trombito.rallycopilot.motor.ruta.Ruta
import app.trombito.rallycopilot.motor.ruta.TipoManiobra
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ManiobraEnRegistroTest {
    private fun maniobra(
        tipo: TipoManiobra,
        texto: String,
        vias: List<String> = emptyList(),
        longitudM: Double = 1_000.0,
    ) = Maniobra(tipo, texto, vias, 0, 1, longitudM, 60.0, null)

    private fun ruta(vararg maniobras: Maniobra) =
        Ruta(listOf(PuntoGeo(39.6, 2.6), PuntoGeo(39.7, 2.7)), maniobras.toList(), 5_000.0, 300.0)

    private fun progreso(
        actual: Maniobra?,
        distanciaM: Double,
        siguiente: Maniobra?,
    ) = EstadoRuta(0.0, 5_000.0, 300.0, 0L, actual, distanciaM, siguiente, 0.0, false)

    @Test
    fun `con progreso anota la maniobra actual, su distancia, vias y la siguiente`() {
        val salida =
            maniobra(TipoManiobra.ROTONDA_SALIDA, "Toma la salida hacia Montuïri", listOf("Ma-15", "Sortida 30"))
        val recto = maniobra(TipoManiobra.RECTO, "Sigue recto")
        val linea = ManiobraEnRegistro.linea(ruta(salida, recto), progreso(salida, 1_234.7, recto))
        assertEquals(
            "navegacion maniobra_siguiente tipo=ROTONDA_SALIDA dist_m=1234 vias=Ma-15|Sortida 30 despues=RECTO " +
                "texto=Toma la salida hacia Montuïri",
            linea,
        )
    }

    @Test
    fun `sin progreso toma la primera maniobra que no es la salida con la distancia de las anteriores`() {
        val inicio = maniobra(TipoManiobra.SALIDA, "Sal hacia el norte", longitudM = 250.0)
        val giro = maniobra(TipoManiobra.DERECHA, "Gira a la derecha", listOf("Carrer Major"))
        val linea = ManiobraEnRegistro.linea(ruta(inicio, giro), null)
        assertTrue(linea, "tipo=DERECHA dist_m=250 vias=Carrer Major despues=- " in linea)
    }

    @Test
    fun `una ruta sin maniobras utiles lo dice y nunca falla`() {
        assertEquals(
            "navegacion maniobra_siguiente ninguna",
            ManiobraEnRegistro.linea(ruta(maniobra(TipoManiobra.SALIDA, "Sal")), null),
        )
        assertEquals("navegacion maniobra_siguiente ninguna", ManiobraEnRegistro.linea(ruta(), null))
    }

    @Test
    fun `no escribe coordenadas aunque vengan en el texto y acota la longitud`() {
        val texto = "Sigue hasta 39.571234, 2.650987 " + "x".repeat(200)
        val raro = maniobra(TipoManiobra.RECTO, texto, listOf("39.571234"))
        val linea = ManiobraEnRegistro.linea(ruta(raro), progreso(raro, 10.0, null))
        assertFalse(linea, "39.571234" in linea || "2.650987" in linea)
        assertFalse(linea, FiltroRegistro.sospechosa(linea))
        assertTrue(linea, linea.length < 260)
    }
}
