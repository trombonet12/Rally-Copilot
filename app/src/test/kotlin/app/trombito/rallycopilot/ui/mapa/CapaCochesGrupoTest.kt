package app.trombito.rallycopilot.ui.mapa

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.ui.comunidad.EjemploComunidad
import app.trombito.rallycopilot.ui.comunidad.EjemploSesion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.maplibre.geojson.Point
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class CapaCochesGrupoTest {
    private val recursos get() = RuntimeEnvironment.getApplication().resources

    @Suppress("LongParameterList") // fixture de prueba: cada parámetro tiene su valor por defecto
    private fun coche(
        autor: String = "a",
        lat: Double = 39.60,
        lon: Double = 2.90,
        rumbo: Float = 90f,
        estimada: Boolean = false,
        color: Int = 0xFFE5AB46.toInt(),
        etiqueta: String = autor,
    ) = CocheGrupoMapa(autor, etiqueta, color, PuntoGeo(lat, lon), rumbo, estimada)

    @Test
    fun `sin sesion o con sesion libre de coches no hay nada que pintar`() {
        assertTrue(cochesParaMapa(null, recursos).isEmpty())
        assertTrue(cochesParaMapa(EjemploSesion.activa(coches = emptyList()), recursos).isEmpty())
        assertTrue(cochesGeoJson(emptyList()).features().orEmpty().isEmpty())
    }

    @Test
    fun `los otros coches salen con su nombre, color, posicion, rumbo y estado estimado`() {
        val activa =
            EjemploSesion.activa(
                coches =
                    listOf(
                        EjemploSesion.coche(EjemploComunidad.ana, posicion = PuntoGeo(39.61, 2.91), rumbo = 270f),
                        EjemploSesion.coche(EjemploComunidad.luis, orden = 3, estimada = true),
                    ),
            )
        val coches = cochesParaMapa(activa, recursos)
        assertEquals(listOf("Ana", "Luis"), coches.map { it.etiqueta })
        assertEquals(listOf(EjemploComunidad.ana.color, EjemploComunidad.luis.color), coches.map { it.color })
        assertEquals(PuntoGeo(39.61, 2.91), coches[0].posicion)
        assertEquals(270f, coches[0].rumboGrados)
        assertEquals(listOf(false, true), coches.map { it.estimada })
    }

    @Test
    fun `un coche congelado lleva su nombre y hace cuanto en dos lineas`() {
        val congelado = EjemploSesion.coche(EjemploComunidad.ana, congelada = true, edadMs = 75_000L)
        assertEquals("Ana\nhace 75 s", etiquetaCoche(recursos, congelado))
        assertEquals("Ana\nhace 3 min", etiquetaCoche(recursos, congelado.copy(edadMs = 190_000L)))
        assertEquals("Ana", etiquetaCoche(recursos, congelado.copy(congelada = false, edadMs = 10_000L)))
    }

    @Test
    fun `el geojson lleva punto, imagen del color, rumbo, etiqueta y atenuado`() {
        val geo = cochesGeoJson(listOf(coche("a", 39.60, 2.90, 45f, estimada = true, etiqueta = "Ana\nhace 75 s")))
        val f = geo.features().orEmpty().single()
        val punto = f.geometry() as Point
        assertEquals(2.90, punto.longitude(), 1e-9)
        assertEquals(39.60, punto.latitude(), 1e-9)
        assertEquals(45f, f.getNumberProperty(PROPIEDAD_RUMBO_COCHE).toFloat())
        assertEquals("Ana\nhace 75 s", f.getStringProperty(PROPIEDAD_ETIQUETA_COCHE))
        assertEquals(true, f.getBooleanProperty(PROPIEDAD_ESTIMADA_COCHE))
        assertEquals(nombreImagenCoche(0xFFE5AB46.toInt()), f.getStringProperty(PROPIEDAD_IMAGEN_COCHE))
    }

    @Test
    fun `cada color tiene su propia imagen`() {
        assertTrue(nombreImagenCoche(0xFFE5AB46.toInt()) != nombreImagenCoche(0xFF7CC4FF.toInt()))
        assertEquals(nombreImagenCoche(0xFF7CC4FF.toInt()), nombreImagenCoche(0xFF7CC4FF.toInt()))
    }

    @Test
    fun `el deslizamiento interpola posicion y rumbo y deja nombre y atenuado del destino`() {
        val desde = listOf(coche(lat = 39.600, lon = 2.900, rumbo = 350f))
        val hasta = listOf(coche(lat = 39.601, lon = 2.901, rumbo = 10f, estimada = true, etiqueta = "otro"))
        val mitad = interpolarCoches(desde, hasta, 0.5).single()
        assertEquals(39.6005, mitad.posicion.lat, 1e-9)
        assertEquals(2.9005, mitad.posicion.lon, 1e-9)
        // 350 a 10 grados pasa por el norte (0), no por el sur.
        assertEquals(0f, mitad.rumboGrados, 1e-3f)
        assertEquals("otro", mitad.etiqueta)
        assertTrue(mitad.estimada)
        assertEquals(hasta, interpolarCoches(desde, hasta, 1.0))
        assertEquals(desde[0].posicion, interpolarCoches(desde, hasta, 0.0).single().posicion)
        assertEquals(hasta, interpolarCoches(desde, hasta, 7.0))
    }

    @Test
    fun `un coche nuevo o un salto grande aparecen directamente en su destino`() {
        val desde = listOf(coche("a", 39.60, 2.90))
        val saltoGrande = coche("a", 39.70, 2.90)
        val nuevo = coche("b", 39.65, 2.95)
        val resultado = interpolarCoches(desde, listOf(saltoGrande, nuevo), 0.3)
        assertEquals(listOf(saltoGrande, nuevo), resultado)
    }

    @Test
    fun `los coches se emparejan por autor y no por posicion en la lista`() {
        val desde = listOf(coche("a", 39.600, 2.900), coche("b", 39.610, 2.910))
        val hasta = listOf(coche("b", 39.611, 2.910), coche("a", 39.601, 2.900))
        val mitad = interpolarCoches(desde, hasta, 0.5)
        assertEquals(listOf("b", "a"), mitad.map { it.autor })
        assertEquals(39.6105, mitad[0].posicion.lat, 1e-9)
        assertEquals(39.6005, mitad[1].posicion.lat, 1e-9)
    }

    @Test
    fun `la flecha de un coche lleva su inicial, rotulo y datos de la tarjeta`() {
        val activa =
            EjemploSesion.activa(
                coches = listOf(EjemploSesion.coche(EjemploComunidad.ana, posicion = PuntoGeo(39.601, 2.900))),
            )
        val jugador = ReferenciaJugador(PuntoGeo(39.600, 2.900), 0.0)
        val coches = cochesParaMapa(activa, recursos, jugador)
        val f = cochesGeoJson(coches).features().orEmpty().single()
        assertEquals("A", f.getStringProperty(PROPIEDAD_INICIAL))
        assertEquals("Ana", f.getStringProperty(PROPIEDAD_TITULO))
        assertEquals(EjemploComunidad.ana.color, f.getNumberProperty(PROPIEDAD_COLOR_MARCADOR).toInt())
        assertEquals(50, f.getNumberProperty(PROPIEDAD_KMH).toInt())
        assertEquals(111.2, f.getNumberProperty(PROPIEDAD_DISTANCIA_M).toDouble(), 1.0)
        // Sin rótulo fijo sobre la flecha: lo mismo se ve en la tarjeta al tocarla.
        assertFalse(f.hasProperty(ROTULO_FIJO_ANTIGUO))
        // La etiqueta de siempre sigue ahí.
        assertEquals("Ana", f.getStringProperty(PROPIEDAD_ETIQUETA_COCHE))
        val ficha = fichaDeFeature(recursos, f)!!
        assertEquals(listOf("Distancia", "Diferencia", "Velocidad"), ficha.filas.map { it.etiqueta })
    }

    @Test
    fun `sin posicion del jugador el coche solo enseña su velocidad`() {
        val activa = EjemploSesion.activa(coches = listOf(EjemploSesion.coche(EjemploComunidad.luis)))
        val f = cochesGeoJson(cochesParaMapa(activa, recursos)).features().orEmpty().single()
        assertFalse(f.hasProperty(ROTULO_FIJO_ANTIGUO))
        assertEquals(50, f.getNumberProperty(PROPIEDAD_KMH).toInt())
        assertTrue(!f.hasProperty(PROPIEDAD_DISTANCIA_M))
    }

    @Test
    fun `sin rotulo la flecha lleva la inicial de la etiqueta y su tarjeta el nombre`() {
        val f = cochesGeoJson(listOf(coche(etiqueta = "pep"))).features().orEmpty().single()
        assertEquals("P", f.getStringProperty(PROPIEDAD_INICIAL))
        assertFalse(f.hasProperty(ROTULO_FIJO_ANTIGUO))
        assertEquals("pep", f.getStringProperty(PROPIEDAD_TITULO))
    }

    @Test
    fun `si solo cambian los datos de la tarjeta no hay nada que repintar`() {
        val antes = listOf(coche("a", 39.60, 2.90, 90f), coche("b", 39.61, 2.91, 10f))
        val rotulo = RotuloMarcador("x", 50, 100.0, null, "50 km/h", "X")
        val otrosDatos = antes.map { it.copy(rotulo = rotulo) }
        assertTrue(mismaImagen(antes, antes))
        val masDatos = rotulo.copy(kmh = 70, distanciaM = 5.0)
        assertTrue(mismaImagen(otrosDatos, otrosDatos.map { it.copy(rotulo = masDatos) }))
        // Lo que sí se ve obliga a repintar: posición, color, etiqueta, atenuado o la inicial.
        assertFalse(mismaImagen(antes, antes.map { it.copy(posicion = PuntoGeo(39.7, 2.9)) }))
        assertFalse(mismaImagen(antes, antes.map { it.copy(color = 1) }))
        assertFalse(mismaImagen(antes, antes.map { it.copy(etiqueta = "otro") }))
        assertFalse(mismaImagen(antes, antes.map { it.copy(estimada = !it.estimada) }))
        assertFalse(mismaImagen(otrosDatos, otrosDatos.map { it.copy(rotulo = rotulo.copy(inicial = "Y")) }))
    }

    @Test
    fun `las flechas de los coches son tocables por su capa`() {
        assertTrue("coches-grupo-capa" in IDS_CAPAS_MARCADORES_TOCABLES)
        assertTrue("fantasma-capa" in IDS_CAPAS_MARCADORES_TOCABLES)
    }

    @Test
    fun `solo cambia el rotulo no hay movimiento que animar`() {
        val antes = listOf(coche("a", 39.60, 2.90, 90f), coche("b", 39.61, 2.91, 10f))
        val soloRotulo = antes.map { it.copy(rotulo = RotuloMarcador("x", 50, 100.0, null, "50 km/h", "X")) }
        assertTrue(mismoMovimiento(antes, soloRotulo))
        assertTrue(!mismoMovimiento(antes, antes.map { it.copy(rumboGrados = 91f) }))
        assertTrue(!mismoMovimiento(antes, antes.map { it.copy(posicion = PuntoGeo(39.7, 2.9)) }))
        assertTrue(!mismoMovimiento(antes, antes.reversed()))
        assertTrue(!mismoMovimiento(antes, antes.take(1)))
    }

    @Test
    fun `la clave de un coche no choca con la de un fantasma y va en la feature`() {
        assertEquals("coche-abc", claveCoche("abc"))
        val f = cochesGeoJson(listOf(coche("abc"))).features().orEmpty().single()
        assertEquals("coche-abc", f.getStringProperty(PROPIEDAD_CLAVE))
    }
}
