package app.trombito.rallycopilot.data.ruta

import app.trombito.rallycopilot.domain.ruta.PerfilRuta
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.ruta.ComparadorRutas
import app.trombito.rallycopilot.motor.ruta.Ruta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SelectorPerfilesTest {
    /** Cada [marca] distinta es una geometría distinta (0,001° de latitud ≈ 111 m); la misma [marca], la misma ruta. */
    private fun cand(
        tiempoMin: Double,
        curvasKm: Double,
        marca: Double = tiempoMin,
        conocidosKm: Double = 0.0,
        personalMin: Double = tiempoMin,
    ) = Candidata(
        Ruta(
            puntos = listOf(PuntoGeo(39.5 + marca * 0.001, 2.6), PuntoGeo(39.6 + marca * 0.001, 2.7)),
            maniobras = emptyList(),
            longitudM = 10_000.0 + marca,
            tiempoS = tiempoMin * 60.0,
        ),
        curvasKm * 1_000.0,
        conocidosKm * 1_000.0,
        personalMin * 60.0,
    )

    /** [c] con una carretera cortada en la ruta. */
    private fun cortada(c: Candidata) =
        c.copy(valoracion = TiempoRuta(c.tiempoPersonalS, 1.0, 0.0, 0.0, cortada = true))

    private val rapida = cand(tiempoMin = 20.0, curvasKm = 2.0)

    private fun elegir(
        perfil: PerfilRuta,
        vararg otras: Candidata,
    ) = SelectorPerfiles.elegir(perfil, rapida, otras.toList())

    @Test
    fun `la rapida es siempre la de referencia`() {
        assertSame(rapida, elegir(PerfilRuta.MAS_RAPIDA, cand(21.0, 9.0)))
    }

    @Test
    fun `curvas coge la de mas km de curvas dentro de 1,6 veces la duracion de la rapida`() {
        val dentro = cand(31.0, 8.0)
        val justo = cand(32.0, 9.0) // 1,6 × 20 = 32 min: entra
        val fuera = cand(32.1, 15.0)
        assertSame(justo, elegir(PerfilRuta.SINUOSA, dentro, justo, fuera))
    }

    @Test
    fun `curvas a igualdad de curvas prefiere la mas rapida`() {
        val lenta = cand(30.0, 8.0, marca = 1.0)
        val veloz = cand(24.0, 8.0, marca = 2.0)
        assertSame(veloz, elegir(PerfilRuta.SINUOSA, lenta, veloz))
    }

    @Test
    fun `curvas sin ninguna candidata mejor devuelve la rapida`() {
        assertSame(rapida, elegir(PerfilRuta.SINUOSA, cand(41.0, 20.0), cand(22.0, 1.0)))
        assertSame(rapida, elegir(PerfilRuta.SINUOSA))
    }

    @Test
    fun `equilibrada coge la mejor relacion de curvas ganadas por minuto extra`() {
        val modesta = cand(21.0, 3.0) // +1 km en +1 min: 1,0 km/min
        val grande = cand(24.0, 8.0) // +6 km en +4 min: 1,5 km/min
        val muyLenta = cand(26.0, 20.0) // pasa de 1,25 × 20 = 25 min
        assertSame(grande, elegir(PerfilRuta.EQUILIBRADA, modesta, grande, muyLenta))
    }

    @Test
    fun `equilibrada prefiere una pequena ganancia barata a una grande cara`() {
        val barata = cand(20.5, 3.0) // +1 km en +0,5 min: 2 km/min
        val cara = cand(25.0, 9.0) // +7 km en +5 min: 1,4 km/min
        assertSame(barata, elegir(PerfilRuta.EQUILIBRADA, barata, cara))
    }

    @Test
    fun `equilibrada con una candidata igual de rapida y mas curvosa no divide por cero`() {
        val gratis = cand(20.0, 4.0, marca = 7.0)
        val otra = cand(22.0, 5.0)
        assertSame(gratis, elegir(PerfilRuta.EQUILIBRADA, gratis, otra))
    }

    @Test
    fun `equilibrada sin ninguna que gane curvas devuelve la rapida`() {
        assertSame(rapida, elegir(PerfilRuta.EQUILIBRADA, cand(21.0, 2.0), cand(22.0, 1.0)))
        assertSame(rapida, elegir(PerfilRuta.EQUILIBRADA))
    }

    @Test
    fun `curvas nunca tiene menos curvas que equilibrada y esta que la rapida`() {
        val otras = listOf(cand(21.0, 3.0), cand(24.0, 8.0), cand(30.0, 12.0), cand(35.0, 18.0))
        val r = SelectorPerfiles.elegir(PerfilRuta.MAS_RAPIDA, rapida, otras).curvasM
        val e = SelectorPerfiles.elegir(PerfilRuta.EQUILIBRADA, rapida, otras).curvasM
        val c = SelectorPerfiles.elegir(PerfilRuta.SINUOSA, rapida, otras).curvasM
        assertEquals(true, c >= e && e >= r)
    }

    // --- Carreteras conocidas: puntuación por fracción conocida con topes de desvío ---

    /** Una candidata de [km] km (la geometría la da [marca]), con [conocidosKm] km sobre vías conducidas. */
    private fun larga(
        tiempoMin: Double,
        km: Double,
        marca: Double,
        conocidosKm: Double,
        curvasKm: Double = 4.0,
    ) = Candidata(
        Ruta(
            puntos = listOf(PuntoGeo(39.5 + marca * 0.001, 2.6), PuntoGeo(39.6 + marca * 0.001, 2.7)),
            maniobras = emptyList(),
            longitudM = km * 1_000.0,
            tiempoS = tiempoMin * 60.0,
        ),
        curvasKm * 1_000.0,
        conocidosKm * 1_000.0,
        tiempoMin * 60.0,
    )

    /** La rápida de referencia, ya muy conocida: ninguna candidata la sustituye y Equilibrada/Curvas no la repiten. */
    private val rapidaK = Candidata(rapida.ruta, rapida.curvasM, 9_000.0)

    private fun elegirK(
        perfil: PerfilRuta,
        vararg otras: Candidata,
    ) = SelectorPerfiles.elegir(perfil, rapidaK, otras.toList())

    @Test
    fun `sin vias conocidas elige exactamente como antes en los tres perfiles`() {
        val otras = listOf(cand(21.0, 3.0), cand(24.0, 8.0), cand(30.0, 12.0), cand(35.0, 18.0))
        assertSame(rapida, SelectorPerfiles.elegir(PerfilRuta.MAS_RAPIDA, rapida, otras))
        assertSame(otras[1], SelectorPerfiles.elegir(PerfilRuta.EQUILIBRADA, rapida, otras))
        assertSame(otras[2], SelectorPerfiles.elegir(PerfilRuta.SINUOSA, rapida, otras))
    }

    @Test
    fun `equilibrada prefiere la mas conocida si cuesta poco mas de tiempo`() {
        val hoy = cand(21.0, 6.0, marca = 1.0) // la que elegiría hoy
        val conocida = cand(22.0, 4.0, marca = 2.0, conocidosKm = 8.0) // +4,8 % con el 80 % conocido
        assertSame(hoy, elegirK(PerfilRuta.EQUILIBRADA, hoy))
        assertSame(conocida, elegirK(PerfilRuta.EQUILIBRADA, hoy, conocida))
    }

    @Test
    fun `curvas prefiere la mas conocida si cuesta poco mas de tiempo`() {
        val hoy = cand(25.0, 9.0, marca = 1.0)
        val conocida = cand(26.0, 9.0, marca = 2.0, conocidosKm = 8.0) // mismas curvas
        assertSame(conocida, elegirK(PerfilRuta.SINUOSA, hoy, conocida))
    }

    @Test
    fun `una conocida que apenas se conoce no compensa un desvio`() {
        // El 10 % conocido vale un 1,2 % de tiempo; costar un 5 % más no sale a cuenta.
        val hoy = cand(21.0, 6.0, marca = 1.0)
        val casiDesconocida = cand(22.05, 4.0, marca = 2.0, conocidosKm = 1.0)
        assertSame(hoy, elegirK(PerfilRuta.EQUILIBRADA, hoy, casiDesconocida))
    }

    @Test
    fun `tope de tiempo del 15 por ciento sobre la de siempre en los tres perfiles`() {
        val hoy = cand(21.0, 6.0, marca = 1.0)
        val dentro = cand(24.1, 4.0, marca = 2.0, conocidosKm = 9.0) // +14,8 %, dentro de 1,25 × 20
        val fuera = cand(24.3, 4.0, marca = 3.0, conocidosKm = 9.5) // +15,7 %
        assertSame(dentro, elegirK(PerfilRuta.EQUILIBRADA, hoy, dentro))
        assertSame(hoy, elegirK(PerfilRuta.EQUILIBRADA, hoy, fuera))
        val hoyC = cand(25.0, 9.0, marca = 4.0)
        val dentroC = cand(28.7, 9.0, marca = 5.0, conocidosKm = 9.0) // +14,8 %
        val fueraC = cand(28.9, 9.0, marca = 6.0, conocidosKm = 9.5) // +15,6 %
        assertSame(dentroC, elegirK(PerfilRuta.SINUOSA, hoyC, dentroC))
        assertSame(hoyC, elegirK(PerfilRuta.SINUOSA, hoyC, fueraC))
        val dentroR = cand(22.9, 5.0, marca = 7.0, conocidosKm = 9.0)
        val fueraR = cand(23.1, 5.0, marca = 8.0, conocidosKm = 9.5)
        assertSame(dentroR, elegir(PerfilRuta.MAS_RAPIDA, dentroR, fueraR))
        assertSame(rapida, elegir(PerfilRuta.MAS_RAPIDA, fueraR))
    }

    @Test
    fun `tope de 8 minutos manda cuando el trayecto es largo`() {
        // 60 min: el 15 % serían 9 min, pero el tope son 8.
        val base = larga(60.0, 50.0, marca = 0.0, conocidosKm = 0.0)
        val dentro = larga(67.9, 50.0, marca = 1.0, conocidosKm = 45.0)
        val fuera = larga(68.1, 50.0, marca = 2.0, conocidosKm = 50.0)
        assertSame(dentro, SelectorPerfiles.elegir(PerfilRuta.MAS_RAPIDA, base, listOf(dentro, fuera)))
        assertSame(base, SelectorPerfiles.elegir(PerfilRuta.MAS_RAPIDA, base, listOf(fuera)))
    }

    @Test
    fun `tope de distancia del 25 por ciento sobre la de siempre`() {
        val base = larga(21.0, 10.0, marca = 0.0, conocidosKm = 0.0, curvasKm = 6.0)
        val dentro = larga(22.0, 12.4, marca = 1.0, conocidosKm = 11.0) // +24 % de km
        val fuera = larga(22.0, 12.6, marca = 2.0, conocidosKm = 12.6) // +26 % de km, toda conocida
        assertSame(dentro, SelectorPerfiles.elegir(PerfilRuta.EQUILIBRADA, rapidaK, listOf(base, dentro)))
        assertSame(base, SelectorPerfiles.elegir(PerfilRuta.EQUILIBRADA, rapidaK, listOf(base, fuera)))
        assertSame(rapida, SelectorPerfiles.elegir(PerfilRuta.MAS_RAPIDA, rapida, listOf(fuera)))
    }

    @Test
    fun `el tope mira el tiempo real y no el bonificado`() {
        // 24,3 min con el 100 % conocido puntuaría 19,4 (menos que 21), pero el tope real (+15 %) la deja fuera.
        val hoy = cand(21.0, 6.0, marca = 1.0)
        val fuera = larga(24.3, 10.0, marca = 2.0, conocidosKm = 10.0)
        assertSame(hoy, elegirK(PerfilRuta.EQUILIBRADA, hoy, fuera))
    }

    @Test
    fun `caso de 30 minutos frente a una vuelta de 100 minutos toda conocida`() {
        val rapida30 = larga(30.0, 25.0, marca = 0.0, conocidosKm = 0.0, curvasKm = 2.0)
        val vuelta = larga(100.0, 80.0, marca = 1.0, conocidosKm = 80.0, curvasKm = 20.0)
        PerfilRuta.entries.forEach {
            val elegida = SelectorPerfiles.elegir(it, rapida30, listOf(vuelta))
            assertTrue("$it no puede elegir la vuelta", elegida.ruta.tiempoS <= 48 * 60.0)
        }
    }

    @Test
    fun `gana la de mayor fraccion conocida y no la de mas metros conocidos`() {
        val hoy = larga(21.0, 10.0, marca = 0.0, conocidosKm = 0.0, curvasKm = 6.0)
        val fraccion = larga(21.5, 10.0, marca = 1.0, conocidosKm = 4.0) // 40 %, 4 km
        val metros = larga(21.5, 12.4, marca = 2.0, conocidosKm = 4.8) // 38,7 %, 4,8 km
        // La rápida es conocida para no ceder su sitio en Equilibrada.
        val rapidaConocida = Candidata(rapida.ruta, rapida.curvasM, 9_000.0)
        assertSame(
            fraccion,
            SelectorPerfiles.elegir(PerfilRuta.EQUILIBRADA, rapidaConocida, listOf(hoy, metros, fraccion)),
        )
    }

    @Test
    fun `una ruta larga no gana por sumar mas metros conocidos`() {
        val hoy = cand(21.0, 6.0, marca = 1.0, conocidosKm = 5.0) // 50 % de 10 km
        val larga = larga(22.0, 12.0, marca = 2.0, conocidosKm = 5.5) // más metros, 46 %
        val rapidaConocida = Candidata(rapida.ruta, rapida.curvasM, 9_000.0)
        assertSame(hoy, SelectorPerfiles.elegir(PerfilRuta.EQUILIBRADA, rapidaConocida, listOf(hoy, larga)))
    }

    @Test
    fun `la conocida respeta el tope del chip aunque este dentro del tope de desvio`() {
        // Curvas: la elegida hoy dura 31,9 min; la conocida 34,9 (+9,4 %) pasa de 1,6 × 20 = 32 min.
        val hoy = cand(31.9, 9.0, marca = 1.0)
        val fuera = cand(34.9, 8.0, marca = 2.0, conocidosKm = 9.0)
        assertSame(hoy, elegirK(PerfilRuta.SINUOSA, hoy, fuera))
        // Equilibrada: la elegida hoy dura 24 min; la conocida 26 (+8 %) pasa de 1,25 × 20 = 25 min.
        val hoyE = cand(24.0, 8.0, marca = 3.0)
        val fueraE = cand(26.0, 9.0, marca = 4.0, conocidosKm = 9.0)
        assertSame(hoyE, elegirK(PerfilRuta.EQUILIBRADA, hoyE, fueraE))
    }

    @Test
    fun `equilibrada no cambia por una conocida que no gana curvas a la rapida`() {
        val hoy = cand(21.0, 6.0, marca = 1.0)
        val sinCurvas = cand(21.5, 1.0, marca = 2.0, conocidosKm = 9.0)
        assertSame(hoy, elegirK(PerfilRuta.EQUILIBRADA, hoy, sinCurvas))
    }

    @Test
    fun `a igual fraccion conocida se queda la de hoy aunque otra sea mas rapida`() {
        val hoy = cand(21.0, 6.0, marca = 1.0, conocidosKm = 4.0)
        val empate = cand(20.5, 4.0, marca = 2.0, conocidosKm = 4.0)
        val rapidaConocida = Candidata(rapida.ruta, rapida.curvasM, 9_000.0)
        assertSame(hoy, SelectorPerfiles.elegir(PerfilRuta.EQUILIBRADA, rapidaConocida, listOf(hoy, empate)))
    }

    @Test
    fun `rapida prefiere una conocida dentro del tope y no una que pasa`() {
        val dentro = cand(21.8, 5.0, marca = 1.0, conocidosKm = 8.0)
        val fuera = cand(23.5, 5.0, marca = 2.0, conocidosKm = 10.0) // +17,5 %
        assertSame(dentro, elegir(PerfilRuta.MAS_RAPIDA, dentro, fuera))
        assertSame(rapida, elegir(PerfilRuta.MAS_RAPIDA, fuera))
    }

    @Test
    fun `el detalle dice la de siempre y si un tope recorto a una conocida`() {
        val hoy = cand(21.0, 6.0, marca = 1.0)
        val dentro = cand(22.0, 4.0, marca = 2.0, conocidosKm = 8.0)
        val fuera = cand(24.4, 4.0, marca = 3.0, conocidosKm = 10.0)
        val sin = SelectorPerfiles.elegirConDetalle(PerfilRuta.EQUILIBRADA, rapidaK, listOf(hoy, dentro))
        assertSame(dentro, sin.elegida)
        assertSame(hoy, sin.base)
        assertFalse(sin.topeRecorto)
        val con = SelectorPerfiles.elegirConDetalle(PerfilRuta.EQUILIBRADA, rapidaK, listOf(hoy, fuera))
        assertSame(hoy, con.elegida)
        assertTrue(con.topeRecorto)
        val rapidaDetalle = SelectorPerfiles.elegirConDetalle(PerfilRuta.MAS_RAPIDA, rapida, listOf(fuera))
        assertSame(rapida, rapidaDetalle.base)
        assertTrue(rapidaDetalle.topeRecorto)
    }

    @Test
    fun `la linea del registro lleva rapida, base, elegida, fraccion y tope sin coordenadas`() {
        val hoy = cand(21.0, 6.0, marca = 1.0)
        val dentro = cand(22.0, 4.0, marca = 2.0, conocidosKm = 8.0)
        val medidas = listOf(rapidaK, hoy, dentro)
        val eleccion = SelectorPerfiles.elegirConDetalle(PerfilRuta.EQUILIBRADA, rapidaK, listOf(hoy, dentro))
        assertEquals(
            "conocidas rapida_s=1200 rapida_m=10020 base_s=1260 base_m=10001 elegida_s=1320 elegida_m=10002 " +
                "fraccion_conocida=0.80 tope_recorto=0 historial=1 use_distance=0.2 peso=0.2 tope_tiempo=0.15 " +
                "tope_min=8 tope_km=0.25 paso=0",
            lineaConocidas(medidas, eleccion, historial = true),
        )
        assertEquals(
            "candidata i=1 elegida=0 valhalla_s=1260 valhalla_m=10001 personal_s=1260 curvas_m=6000 conocidos_m=0 " +
                "fraccion_conocida=0.00",
            lineasCandidatas(medidas, eleccion.elegida)[1],
        )
    }

    // --- Elección por tiempo personal (v2.4) ---

    @Test
    fun `rapida elige la que Joan hace en menos tiempo aunque Valhalla la de por mas lenta`() {
        // Valhalla: 20 vs 22 min; Joan, que conoce esa carretera y la rueda más deprisa: 24 vs 19 min.
        val mia = cand(22.0, 5.0, marca = 1.0, personalMin = 19.0)
        val miRapida = cand(20.0, 2.0, personalMin = 24.0)
        assertSame(mia, SelectorPerfiles.elegir(PerfilRuta.MAS_RAPIDA, miRapida, listOf(mia)))
    }

    @Test
    fun `rapida entre varias coge la de menor tiempo personal`() {
        val a = cand(21.0, 5.0, marca = 1.0, personalMin = 22.0)
        val b = cand(23.0, 5.0, marca = 2.0, personalMin = 18.0)
        val c = cand(24.0, 5.0, marca = 3.0, personalMin = 19.0)
        assertSame(b, elegir(PerfilRuta.MAS_RAPIDA, a, b, c))
    }

    @Test
    fun `rapida no se aparta de la de referencia por menos de un 2 por ciento de tiempo personal`() {
        val casiIgual = cand(21.0, 5.0, marca = 1.0, personalMin = 19.7) // 1,5 % menos que 20 min
        val mejor = cand(21.0, 5.0, marca = 2.0, personalMin = 19.5) // 2,5 % menos
        assertSame(rapida, elegir(PerfilRuta.MAS_RAPIDA, casiIgual))
        assertSame(mejor, elegir(PerfilRuta.MAS_RAPIDA, casiIgual, mejor))
    }

    @Test
    fun `rapida no coge una de mas de 1,6 veces la duracion de Valhalla por buena que sea para Joan`() {
        val lejana = cand(32.1, 9.0, marca = 1.0, personalMin = 10.0)
        assertSame(rapida, elegir(PerfilRuta.MAS_RAPIDA, lejana))
        val limite = cand(32.0, 9.0, marca = 2.0, personalMin = 10.0)
        assertSame(limite, elegir(PerfilRuta.MAS_RAPIDA, lejana, limite))
    }

    @Test
    fun `rapida ya no se limita a 1,25 veces Valhalla si para Joan es claramente mejor`() {
        val lenta = cand(28.0, 9.0, marca = 1.0, personalMin = 15.0) // 1,4 veces la de Valhalla
        assertSame(lenta, elegir(PerfilRuta.MAS_RAPIDA, lenta))
    }

    @Test
    fun `una ruta con carretera cortada se descarta aunque sea la mas rapida`() {
        val cortadaRapida = cortada(cand(10.0, 2.0, marca = 1.0, personalMin = 10.0))
        val libre = cand(22.0, 3.0, marca = 2.0, personalMin = 22.0)
        // La de referencia es la de 20 min; la cortada, de 10, no puede ganarle.
        assertSame(rapida, elegir(PerfilRuta.MAS_RAPIDA, cortadaRapida, libre))
    }

    @Test
    fun `si la de referencia esta cortada gana la mejor libre en tiempo personal`() {
        val cortadaRapida = cortada(cand(tiempoMin = 20.0, curvasKm = 2.0, personalMin = 20.0))
        val a = cand(22.0, 3.0, marca = 1.0, personalMin = 24.0)
        val b = cand(23.0, 3.0, marca = 2.0, personalMin = 21.0)
        assertSame(b, SelectorPerfiles.elegir(PerfilRuta.MAS_RAPIDA, cortadaRapida, listOf(a, b)))
    }

    @Test
    fun `si todas estan cortadas sale la de siempre`() {
        val cortadaRapida = cortada(cand(tiempoMin = 20.0, curvasKm = 2.0, personalMin = 20.0))
        val otra = cortada(cand(22.0, 3.0, marca = 1.0, personalMin = 15.0))
        assertSame(otra, SelectorPerfiles.elegir(PerfilRuta.MAS_RAPIDA, cortadaRapida, listOf(otra)))
    }

    @Test
    fun `curvas y equilibrada tampoco enseñan una ruta cortada`() {
        val sinuosaCortada = cortada(cand(30.0, 15.0, marca = 1.0))
        val libre = cand(25.0, 6.0, marca = 2.0)
        assertSame(libre, elegir(PerfilRuta.SINUOSA, sinuosaCortada, libre))
    }

    @Test
    fun `el tiempo extra por incidencias hace perder a la de siempre`() {
        // Con 5 min de retención la de referencia (20 + 5) pierde contra la alternativa de 22 min.
        val retenida = cand(20.0, 2.0, personalMin = 25.0)
        val alternativa = cand(22.0, 3.0, marca = 1.0, personalMin = 22.0)
        assertSame(alternativa, SelectorPerfiles.elegir(PerfilRuta.MAS_RAPIDA, retenida, listOf(alternativa)))
    }

    @Test
    fun `rapida conocida compite por tiempo personal dentro del tope de desvio`() {
        // Con su ritmo, la de Joan es de 18 min; la conocida tarda 19 (+5,6 %) y gana por conocer sus vías.
        val mia = cand(21.0, 5.0, marca = 1.0, personalMin = 18.0)
        val conocida = cand(21.5, 5.0, marca = 2.0, conocidosKm = 8.0, personalMin = 19.0)
        val lejos = cand(22.0, 5.0, marca = 3.0, conocidosKm = 9.0, personalMin = 20.8) // +15,6 % sobre 18
        assertSame(conocida, elegir(PerfilRuta.MAS_RAPIDA, mia, conocida, lejos))
        assertSame(mia, elegir(PerfilRuta.MAS_RAPIDA, mia, lejos))
    }

    @Test
    fun `equilibrada no repite la ruta que ya enseña la rapida personal`() {
        // La mejor relación de curvas es `mia`, pero esa ya es la Rápida de Joan: Equilibrada enseña la otra.
        val mia = cand(22.0, 8.0, marca = 1.0, personalMin = 18.0)
        val otra = cand(23.0, 4.0, marca = 2.0)
        assertSame(mia, elegir(PerfilRuta.MAS_RAPIDA, mia, otra))
        assertSame(otra, elegir(PerfilRuta.EQUILIBRADA, mia, otra))
    }

    @Test
    fun `rapida sin vias conocidas devuelve la rapida`() {
        assertSame(rapida, elegir(PerfilRuta.MAS_RAPIDA, cand(21.0, 9.0), cand(20.5, 1.0)))
    }

    @Test
    fun `curvas no cambia a una conocida con menos curvas que la de siempre`() {
        val hoy = cand(25.0, 9.0, marca = 1.0)
        val menosCurvas = cand(26.0, 7.0, marca = 2.0, conocidosKm = 5.0) // +4 %, pero con menos curvas
        val igualCurvas = cand(26.0, 9.0, marca = 3.0, conocidosKm = 6.0)
        assertSame(hoy, elegir(PerfilRuta.SINUOSA, hoy, menosCurvas))
        assertSame(igualCurvas, elegir(PerfilRuta.SINUOSA, hoy, menosCurvas, igualCurvas))
    }

    @Test
    fun `curvas no cambia a la rapida conocida porque tiene menos curvas`() {
        val hoy = cand(25.0, 9.0, marca = 1.0)
        val conocidaRapida = cand(22.0, 8.0, marca = 2.0, conocidosKm = 5.0)
        val rapidaConocida = Candidata(rapida.ruta, rapida.curvasM, 9_000.0)
        assertSame(hoy, SelectorPerfiles.elegir(PerfilRuta.SINUOSA, rapidaConocida, listOf(hoy, conocidaRapida)))
    }

    // --- Nunca la misma ruta dos veces (2026-11-23) ---

    private fun mismaRuta(
        a: Candidata,
        b: Candidata,
    ) = ComparadorRutas.sonIguales(a.ruta, b.ruta)

    private fun todas(vararg otras: Candidata) =
        PerfilRuta.entries.map { SelectorPerfiles.elegir(it, rapida, otras.toList()) }

    @Test
    fun `equilibrada que solo encuentra la misma geometria que la rapida se queda sin ruta distinta`() {
        val copia = cand(21.0, 5.0, marca = 20.0) // la geometría de la rápida con otra longitud y otro tiempo
        assertTrue(mismaRuta(rapida, elegir(PerfilRuta.EQUILIBRADA, copia)))
        assertTrue(mismaRuta(rapida, elegir(PerfilRuta.SINUOSA, copia)))
    }

    @Test
    fun `equilibrada repetida de la rapida se reintenta con hasta 1,6 veces la duracion`() {
        val copia = cand(21.0, 5.0, marca = 20.0)
        val distinta = cand(27.0, 9.0, marca = 1.0) // pasa de 1,25 × 20 = 25 min, no de 1,6 × 20 = 32 min
        assertSame(distinta, elegir(PerfilRuta.EQUILIBRADA, copia, distinta))
        val demasiado = cand(32.5, 12.0, marca = 2.0)
        assertTrue(mismaRuta(rapida, elegir(PerfilRuta.EQUILIBRADA, copia, demasiado)))
    }

    @Test
    fun `curvas igual a la rapida se reintenta hasta 2,0 veces y se queda con la de mas curvas`() {
        val menos = cand(36.0, 10.0, marca = 1.0)
        val mas = cand(39.0, 14.0, marca = 2.0)
        val fuera = cand(40.5, 20.0, marca = 3.0) // pasa de 2,0 × 20 = 40 min
        assertSame(mas, elegir(PerfilRuta.SINUOSA, menos, mas, fuera))
    }

    @Test
    fun `equilibrada y curvas reintentadas dan rutas distintas entre si y de la rapida`() {
        val copia = cand(21.0, 5.0, marca = 20.0) // la elegida hoy repite la rápida
        val cabe = cand(31.0, 4.0, marca = 1.0)
        val lejana = cand(38.0, 14.0, marca = 2.0)
        assertSame(cabe, elegir(PerfilRuta.EQUILIBRADA, copia, cabe, lejana))
        assertSame(lejana, elegir(PerfilRuta.SINUOSA, copia, cabe, lejana))
    }

    @Test
    fun `curvas repetida de equilibrada busca otra con al menos sus curvas`() {
        val comun = cand(24.0, 8.0, marca = 1.0)
        val masCurvosa = cand(38.0, 12.0, marca = 2.0)
        val menosCurvosa = cand(39.0, 5.0, marca = 3.0)
        assertSame(comun, elegir(PerfilRuta.EQUILIBRADA, comun))
        assertSame(masCurvosa, elegir(PerfilRuta.SINUOSA, comun, masCurvosa, menosCurvosa))
        // Sin una más curvosa, Curvas queda repetida (la vista previa la oculta) en vez de ser una con menos curvas.
        assertSame(comun, elegir(PerfilRuta.SINUOSA, comun, menosCurvosa))
    }

    @Test
    fun `no se fuerza una ruta distinta con menos curvas que la rapida`() {
        assertSame(rapida, elegir(PerfilRuta.SINUOSA, cand(25.0, 1.0)))
    }

    @Test
    fun `con una sola candidata distinta salen dos rutas distintas y con varias salen las que dan sus margenes`() {
        val rutas = todas(cand(40.0, 20.0, marca = 1.0))
        assertEquals(2, rutas.indices.count { i -> (0 until i).none { j -> mismaRuta(rutas[i], rutas[j]) } })
        val varias = todas(cand(21.0, 3.0), cand(24.0, 8.0), cand(30.0, 12.0))
        assertEquals(3, varias.indices.count { i -> (0 until i).none { j -> mismaRuta(varias[i], varias[j]) } })
    }

    @Test
    fun `una candidata con otra geometria nunca cuenta como repetida`() {
        assertFalse(mismaRuta(cand(21.0, 3.0, marca = 1.0), cand(21.0, 3.0, marca = 2.0)))
    }

    // Topes absolutos (2.6.x): como mucho +15 min Equilibrada y +30 min Curvas sobre la rápida de Valhalla, además
    // de sus factores (×1,25 y ×1,6). En 120 min los factores darían +30 y +72 min.
    private val larga = cand(tiempoMin = 120.0, curvasKm = 2.0, marca = 500.0)

    private fun enLarga(
        perfil: PerfilRuta,
        vararg otras: Candidata,
    ) = SelectorPerfiles.elegir(perfil, larga, otras.toList())

    @Test
    fun `equilibrada en un trayecto largo no pasa de 15 minutos extra aunque el factor deje mas`() {
        val justo = cand(135.0, 6.0, marca = 1.0) // +15 min: entra
        val pasa = cand(136.0, 12.0, marca = 2.0) // ×1,13 pero +16 min: fuera
        assertSame(justo, enLarga(PerfilRuta.EQUILIBRADA, justo, pasa))
    }

    @Test
    fun `curvas en un trayecto largo no pasa de 30 minutos extra aunque el factor deje mas`() {
        val justo = cand(150.0, 9.0, marca = 1.0) // +30 min: entra
        val pasa = cand(151.0, 15.0, marca = 2.0) // ×1,26 pero +31 min: fuera
        assertSame(justo, enLarga(PerfilRuta.SINUOSA, justo, pasa))
    }

    @Test
    fun `en trayectos cortos manda el factor y los topes absolutos no cambian nada`() {
        val equilibradaOk = cand(25.0, 8.0, marca = 1.0) // ×1,25 de 20 = 25 min: entra
        assertSame(equilibradaOk, elegir(PerfilRuta.EQUILIBRADA, equilibradaOk, cand(25.1, 20.0, marca = 2.0)))
        val curvasOk = cand(32.0, 9.0, marca = 3.0) // ×1,6 de 20 = 32 min: entra
        val equilibrada = cand(22.0, 3.0, marca = 5.0) // la que ocupa el chip de Equilibrada
        assertSame(curvasOk, elegir(PerfilRuta.SINUOSA, equilibrada, curvasOk, cand(32.1, 20.0, marca = 4.0)))
    }

    @Test
    fun `los reintentos por ruta repetida tambien respetan los topes absolutos`() {
        val copia = cand(121.0, 5.0, marca = 500.0) // repite la geometría de la rápida
        val dentro = cand(135.0, 9.0, marca = 1.0)
        val fuera = cand(140.0, 14.0, marca = 2.0) // dentro de ×1,6 pero +20 min
        assertSame(dentro, enLarga(PerfilRuta.EQUILIBRADA, copia, dentro, fuera))
        val curvasFuera = cand(160.0, 20.0, marca = 3.0) // dentro de ×2,0 pero +40 min
        assertTrue(mismaRuta(larga, enLarga(PerfilRuta.SINUOSA, copia, curvasFuera)))
    }

    @Test
    fun `la conocida de equilibrada y curvas tampoco rompe el tope absoluto`() {
        val base = cand(130.0, 6.0, marca = 1.0)
        val conocidaFuera =
            cand(137.5, 7.0, marca = 2.0, conocidosKm = 10.0) // +8 min sobre la base, +17,5 sobre la rápida
        assertSame(base, enLarga(PerfilRuta.EQUILIBRADA, base, conocidaFuera))
    }

    @Test
    fun `los topes de minutos son personales, con factor 1,25 el de equilibrada es 12 min`() {
        val lenta = cand(120.0, 2.0, marca = 500.0, personalMin = 150.0) // Valhalla 120 min, Joan 150 (×1,25)
        val dentro = cand(132.0, 6.0, marca = 1.0, personalMin = 165.0) // +12 de Valhalla = +15 personales: entra
        val fuera = cand(133.0, 12.0, marca = 2.0, personalMin = 166.25) // +13 de Valhalla = +16,25 personales: fuera
        assertSame(dentro, SelectorPerfiles.elegir(PerfilRuta.EQUILIBRADA, lenta, listOf(dentro, fuera)))
    }
}
