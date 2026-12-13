package app.trombito.rallycopilot.ui.mapa

import androidx.core.graphics.ColorUtils
import app.trombito.rallycopilot.domain.tramos.AmigoFantasma
import app.trombito.rallycopilot.domain.tramos.FantasmaEnCurso
import app.trombito.rallycopilot.domain.tramos.TipoFantasma
import app.trombito.rallycopilot.motor.comunidad.PaletaMiembros
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.tramos.PosicionFantasma
import app.trombito.rallycopilot.ui.comunidad.EjemploComunidad
import app.trombito.rallycopilot.ui.comunidad.EjemploSesion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.maplibre.geojson.Feature
import org.maplibre.geojson.Point
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** El rótulo sobre la flecha (nombre, velocidad, distancia con signo), la inicial y la tarjeta del marcador. */
@RunWith(RobolectricTestRunner::class)
class EtiquetaMarcadorTest {
    private val recursos get() = RuntimeEnvironment.getApplication().resources
    private val yo = PuntoGeo(39.600, 2.900)

    private fun fantasma(
        tipo: TipoFantasma = TipoFantasma.RECORD,
        distanciaM: Double = 1_200.0,
        amigo: AmigoFantasma? = null,
    ) = FantasmaEnCurso(tipo, PosicionFantasma(PuntoGeo(39.61, 2.91), 90.0, distanciaM), amigo)

    @Suppress("LongParameterList") // fábrica de test: un parámetro por campo de DatosMarcador
    private fun datos(
        titulo: String,
        nombreVisible: String?,
        kmh: Double?,
        distanciaM: Double?,
        deltaS: Double?,
    ) = DatosMarcador(titulo, nombreVisible, kmh, distanciaM, deltaS)

    // --- Formato de la distancia -----------------------------------------------------------------------------------

    @Test
    fun `la distancia lleva signo mas delante y menos detras`() {
        assertEquals("+120 m", textoDistancia(recursos, 120.0))
        assertEquals("−80 m", textoDistancia(recursos, -80.0))
    }

    @Test
    fun `por debajo de 100 m se da al metro y despues de 10 en 10`() {
        assertEquals("+8 m", textoDistancia(recursos, 8.4))
        assertEquals("−99 m", textoDistancia(recursos, -99.2))
        assertEquals("+120 m", textoDistancia(recursos, 124.0))
        assertEquals("+130 m", textoDistancia(recursos, 126.0))
        assertEquals("−340 m", textoDistancia(recursos, -341.0))
    }

    @Test
    fun `desde el kilometro se da en km con coma y un decimal`() {
        assertEquals("+1,2 km", textoDistancia(recursos, 1_240.0))
        assertEquals("−1,5 km", textoDistancia(recursos, -1_500.0))
        // 995 m se redondea a 1000 m: ya es un kilómetro, no «1000 m».
        assertEquals("+1,0 km", textoDistancia(recursos, 995.0))
        assertEquals("+12,3 km", textoDistancia(recursos, 12_340.0))
    }

    @Test
    fun `la distancia sin signo es la misma en el rotulo y en la tarjeta`() {
        assertEquals("120 m", textoMetros(recursos, -124.0))
        assertEquals("1,2 km", textoMetros(recursos, 1_240.0))
        assertEquals("0 m", textoMetros(recursos, 0.2))
        assertEquals("+${textoMetros(recursos, 340.0)}", textoDistancia(recursos, 340.0))
    }

    @Test
    fun `una distancia que redondea a cero es 0 m sin signo`() {
        assertEquals("0 m", textoDistancia(recursos, 0.0))
        assertEquals("0 m", textoDistancia(recursos, 0.3))
        assertEquals("0 m", textoDistancia(recursos, -0.4))
    }

    // --- Rótulo ----------------------------------------------------------------------------------------------------

    @Test
    fun `los datos juntan velocidad y distancia o lo que haya`() {
        assertEquals("62 km/h · +120 m", textoDatos(recursos, 62, 120.0))
        assertEquals("62 km/h", textoDatos(recursos, 62, null))
        assertEquals("−80 m", textoDatos(recursos, null, -80.0))
        assertNull(textoDatos(recursos, null, null))
    }

    @Test
    fun `el rotulo lleva el nombre solo si es del grupo o amigo y la velocidad redondeada`() {
        val conNombre = rotuloMarcador(recursos, datos("Ana", "Ana", 61.6, 120.0, 4.3).copy(inicial = "A"))
        assertEquals("Ana\n62 km/h · +120 m", conNombre.texto)
        assertEquals(62, conNombre.kmh)
        assertEquals("A", conNombre.inicial)
        val sinNombre = rotuloMarcador(recursos, datos("Récord", null, 61.6, -80.0, null))
        assertEquals("62 km/h · −80 m", sinNombre.texto)
        assertEquals("Récord", sinNombre.titulo)
        assertEquals("Ana", rotuloMarcador(recursos, datos("Ana", "Ana", null, null, null)).texto)
        assertEquals("", rotuloMarcador(recursos, datos("Media", null, null, null, null)).texto)
    }

    @Test
    fun `una velocidad negativa o no finita se toma por desconocida`() {
        assertNull(rotuloMarcador(recursos, datos("x", null, -3.0, null, null)).kmh)
        assertNull(rotuloMarcador(recursos, datos("x", null, Double.NaN, null, null)).kmh)
        assertEquals(0, rotuloMarcador(recursos, datos("x", null, 0.2, null, null)).kmh)
    }

    // --- Inicial ---------------------------------------------------------------------------------------------------

    @Test
    fun `la inicial es R en el record, M en la media y la del nombre en el amigo`() {
        assertEquals("R", inicialDeFantasma(recursos, fantasma(TipoFantasma.RECORD)))
        assertEquals("M", inicialDeFantasma(recursos, fantasma(TipoFantasma.MEDIA)))
        val pep = fantasma(TipoFantasma.AMIGO, amigo = AmigoFantasma("b", "pep", 0xFF3366CC.toInt()))
        assertEquals("P", inicialDeFantasma(recursos, pep))
        assertEquals("A", inicialDe("  ana"))
        assertEquals("", inicialDe("   "))
    }

    @Test
    fun `una flecha oscura lleva letra blanca y una clara letra carbon, siempre con contraste`() {
        val colores =
            listOf(
                COLOR_FANTASMA_RECORD,
                COLOR_FANTASMA_MEDIA,
                0xFF1F3A93.toInt(),
                0xFFCC3333.toInt(),
                0xFF3366CC.toInt(),
                0xFFE5AB46.toInt(),
                0xFF7CC4FF.toInt(),
                0xFF2E7D32.toInt(),
            ) + PaletaMiembros.colores
        colores.forEach { color ->
            val letra = android.graphics.Color.parseColor(colorTextoInicial(color))
            val contraste = ColorUtils.calculateContrast(letra, color)
            assertTrue("contraste ${"%.1f".format(contraste)} con ${Integer.toHexString(color)}", contraste >= 3.9)
        }
        assertEquals("#FFFFFF", colorTextoInicial(0xFF1F3A93.toInt()))
        assertEquals("#14161A", colorTextoInicial(COLOR_FANTASMA_RECORD))
    }

    // --- Distancia al jugador --------------------------------------------------------------------------------------

    @Test
    fun `con el progreso del jugador la distancia es la diferencia de posicionM`() {
        val record = fantasma(distanciaM = 1_200.0)
        val referencia = ReferenciaJugador(progresoM = mapOf(TipoFantasma.RECORD to 1_080.0))
        assertEquals(120.0, metrosHastaFantasma(record, referencia)!!, 1e-9)
        val detras = ReferenciaJugador(progresoM = mapOf(TipoFantasma.RECORD to 1_280.0))
        assertEquals(-80.0, metrosHastaFantasma(record, detras)!!, 1e-9)
        assertNull(metrosHastaFantasma(record, null))
        assertNull(metrosHastaFantasma(record, ReferenciaJugador()))
    }

    @Test
    fun `sin progreso se usa la distancia real con el signo del rumbo`() {
        val norte = PuntoGeo(39.601, 2.900)
        val sur = PuntoGeo(39.599, 2.900)
        val este = PuntoGeo(39.600, 2.901)
        assertEquals(111.2, metrosConSigno(yo, 0.0, norte)!!, 1.0)
        assertEquals(-111.2, metrosConSigno(yo, 0.0, sur)!!, 1.0)
        assertEquals(85.0, metrosConSigno(yo, 90.0, este)!!, 1.0)
        assertEquals(-85.0, metrosConSigno(yo, 270.0, este)!!, 1.0)
        assertNull(metrosConSigno(yo, null, norte))
        assertNull(metrosConSigno(null, 0.0, norte))
    }

    @Test
    fun `la referencia suma las del tramo y las del amigo`() {
        val tramo = ReferenciaJugador(yo, 45.0, mapOf(TipoFantasma.RECORD to 10.0), mapOf(TipoFantasma.RECORD to 100L))
        val amigo =
            ReferenciaJugador(progresoM = mapOf(TipoFantasma.AMIGO to 20.0), deltaMs = mapOf(TipoFantasma.AMIGO to 5L))
        val junta = tramo.mas(amigo)
        assertEquals(yo, junta.punto)
        assertEquals(45.0, junta.rumboGrados!!, 0.0)
        assertEquals(setOf(TipoFantasma.RECORD, TipoFantasma.AMIGO), junta.progresoM.keys)
        assertEquals(setOf(TipoFantasma.RECORD, TipoFantasma.AMIGO), junta.deltaMs.keys)
        assertEquals(tramo, tramo.mas(null))
    }

    // --- Diferencia en segundos ------------------------------------------------------------------------------------

    @Test
    fun `la diferencia sale del cronometro y, sin el, de la distancia a la velocidad del otro`() {
        assertEquals(4.3, segundosConFantasma(4_300L, 120.0, 60.0)!!, 1e-9)
        // 120 m a 36 km/h (10 m/s) son 12 s.
        assertEquals(12.0, segundosConFantasma(null, 120.0, 36.0)!!, 1e-9)
        assertEquals(-8.0, segundosConFantasma(null, -80.0, 36.0)!!, 1e-9)
        assertNull(segundosConFantasma(null, 120.0, null))
        assertNull(segundosConFantasma(null, 120.0, 2.0))
        assertNull(segundosConFantasma(null, null, 36.0))
    }

    // --- Rótulo de un fantasma y de un coche ----------------------------------------------------------------------

    @Test
    fun `el record y la media no escriben su nombre sobre la flecha pero el amigo si`() {
        val referencia =
            ReferenciaJugador(progresoM = mapOf(TipoFantasma.RECORD to 1_080.0, TipoFantasma.AMIGO to 1_300.0))
        val record = rotuloDeFantasma(recursos, fantasma(TipoFantasma.RECORD), 60.0, referencia)
        assertEquals("60 km/h · +120 m", record.texto)
        assertEquals("Récord", record.titulo)
        assertEquals("R", record.inicial)
        val amigo =
            rotuloDeFantasma(
                recursos,
                fantasma(TipoFantasma.AMIGO, 1_220.0, AmigoFantasma("b", "Pep", 0xFF3366CC.toInt())),
                72.0,
                referencia,
            )
        assertEquals("Pep\n72 km/h · −80 m", amigo.texto)
        assertEquals("P", amigo.inicial)
    }

    @Test
    fun `sin velocidad ni referencia el rotulo del fantasma queda vacio y no estorba`() {
        val rotulo = rotuloDeFantasma(recursos, fantasma(TipoFantasma.MEDIA), null, null)
        assertEquals("", rotulo.texto)
        assertEquals("Media", rotulo.titulo)
    }

    @Test
    fun `el rotulo de un coche trae su nombre, su velocidad y su distancia con signo`() {
        val ana = EjemploSesion.coche(EjemploComunidad.ana, posicion = PuntoGeo(39.601, 2.900))
        val rotulo = rotuloDeCoche(recursos, ana, ReferenciaJugador(yo, 0.0))
        assertEquals("A", rotulo.inicial)
        assertTrue(rotulo.texto, rotulo.texto.startsWith("Ana\n50 km/h · +11"))
        assertNotNull(rotulo.deltaS)
        // 111 m a 50 km/h (13,9 m/s) son ~8 s.
        assertEquals(8.0, rotulo.deltaS!!, 0.2)
        // Sin la posición del jugador solo se sabe la velocidad.
        assertEquals("Ana\n50 km/h", rotuloDeCoche(recursos, ana, null).texto)
    }

    @Test
    fun `un coche congelado no da velocidad y dice hace cuanto`() {
        val congelado = EjemploSesion.coche(EjemploComunidad.ana, congelada = true, edadMs = 75_000L)
        val rotulo = rotuloDeCoche(recursos, congelado, null)
        assertNull(rotulo.kmh)
        assertEquals("Ana\nhace 75 s", rotulo.texto)
    }

    // --- Tarjeta ---------------------------------------------------------------------------------------------------

    private fun rotulo(
        titulo: String,
        inicial: String,
        kmh: Int?,
        distanciaM: Double?,
        deltaS: Double?,
    ) = RotuloMarcador(titulo, kmh, distanciaM, deltaS, "", inicial)

    @Test
    fun `la tarjeta lleva distancia en metros, diferencia en segundos y velocidad`() {
        val ficha = fichaMarcador(recursos, rotulo("Récord", "R", 62, 120.4, 4.3), COLOR_FANTASMA_RECORD, "RECORD")
        assertEquals(
            listOf(
                FilaFicha("Distancia", "120 m por delante"),
                FilaFicha("Diferencia", "+4,3 s"),
                FilaFicha("Velocidad", "62 km/h"),
            ),
            ficha.filas,
        )
        assertEquals("RECORD", ficha.clave)
        val detras = fichaMarcador(recursos, rotulo("Pep", "P", 80, -1_240.0, -2.46), 0xFF3366CC.toInt(), "x")
        // Mismo formato que el rótulo: desde el kilómetro, en km.
        assertEquals("1,2 km por detrás", detras.filas[0].valor)
        assertEquals("−2,5 s", detras.filas[1].valor)
    }

    @Test
    fun `la tarjeta solo trae las filas que se conocen y un empate no lleva signo`() {
        val soloVelocidad = fichaMarcador(recursos, rotulo("Ana", "A", 50, null, null), 0xFFE5AB46.toInt(), "x")
        assertEquals(listOf("Velocidad"), soloVelocidad.filas.map { it.etiqueta })
        val empate = fichaMarcador(recursos, rotulo("Media", "M", null, 0.2, 0.02), COLOR_FANTASMA_MEDIA, "x")
        assertEquals(listOf("A tu altura", "0,0 s"), empate.filas.map { it.valor })
        assertTrue(fichaMarcador(recursos, rotulo("x", "X", null, null, null), 0, "x").filas.isEmpty())
    }

    @Test
    fun `una feature de marcador se convierte en su tarjeta y una cualquiera no`() {
        val rotulo = rotuloMarcador(recursos, datos("Ana", "Ana", 50.0, 120.0, 8.6).copy(inicial = "A"))
        val punto = Feature.fromGeometry(Point.fromLngLat(2.9, 39.6))
        punto.conDatosMarcador("coche-b", 0xFFE5AB46.toInt(), rotulo)
        val ficha = fichaDeFeature(recursos, punto)!!
        assertEquals("Ana", ficha.titulo)
        assertEquals("A", ficha.inicial)
        assertEquals("coche-b", ficha.clave)
        assertEquals(0xFFE5AB46.toInt(), ficha.color)
        assertEquals(listOf("Distancia", "Diferencia", "Velocidad"), ficha.filas.map { it.etiqueta })
        assertEquals("120 m por delante", ficha.filas[0].valor)
        assertEquals("+8,6 s", ficha.filas[1].valor)
        assertEquals("50 km/h", ficha.filas[2].valor)
        assertNull(fichaDeFeature(recursos, Feature.fromGeometry(Point.fromLngLat(2.9, 39.6))))
    }

    @Test
    fun `la feature lleva inicial, color de la letra y datos de la tarjeta, sin rotulo`() {
        val rotulo = rotuloMarcador(recursos, datos("Récord", null, 60.0, 120.0, null).copy(inicial = "R"))
        val punto = Feature.fromGeometry(Point.fromLngLat(2.9, 39.6))
        punto.conDatosMarcador("RECORD", COLOR_FANTASMA_RECORD, rotulo)
        assertEquals("R", punto.getStringProperty(PROPIEDAD_INICIAL))
        assertEquals("#14161A", punto.getStringProperty(PROPIEDAD_COLOR_INICIAL))
        // Sin rótulo fijo: los datos van solo a la tarjeta que sale al tocar.
        assertEquals(60, punto.getNumberProperty(PROPIEDAD_KMH).toInt())
        assertTrue(!punto.hasProperty(ROTULO_FIJO_ANTIGUO))
        assertTrue(!punto.hasProperty(PROPIEDAD_DELTA_S))
        // Tampoco un marcador sin datos lleva rótulo.
        val vacio = Feature.fromGeometry(Point.fromLngLat(2.9, 39.6))
        val sinDatos = rotuloMarcador(recursos, datos("Media", null, null, null, null).copy(inicial = "M"))
        vacio.conDatosMarcador("MEDIA", COLOR_FANTASMA_MEDIA, sinDatos)
        assertTrue(!vacio.hasProperty(ROTULO_FIJO_ANTIGUO))
    }

    @Test
    fun `un nombre largo se acota para no envolver a una tercera linea sobre el globo`() {
        val largo = "Joan Lopez Ferrer de Mallorca con mucho nombre"
        val rotulo = rotuloMarcador(recursos, datos(largo, largo, 60.0, 120.0, null))
        val lineas = rotulo.texto.lines()
        assertEquals(2, lineas.size)
        assertEquals(MAX_NOMBRE_ROTULO, lineas[0].length)
        assertTrue(lineas[0].endsWith("…"))
        assertEquals("60 km/h · +120 m", lineas[1])
        // La tarjeta conserva el título completo.
        assertEquals(largo, rotulo.titulo)
        // Un nombre dentro del tope, o con la línea de «hace N s», no se toca.
        assertEquals("Ana", nombreAcotado("Ana"))
        assertEquals("Ana\nhace 70 s", nombreAcotado("Ana\nhace 70 s"))
        assertEquals("a".repeat(MAX_NOMBRE_ROTULO), nombreAcotado("a".repeat(MAX_NOMBRE_ROTULO)))
        // Un emoji (dos unidades UTF-16) no se parte.
        val cohete = "🚀"
        assertEquals(cohete.repeat(MAX_NOMBRE_ROTULO - 1) + "…", nombreAcotado(cohete.repeat(MAX_NOMBRE_ROTULO + 3)))
    }
}
