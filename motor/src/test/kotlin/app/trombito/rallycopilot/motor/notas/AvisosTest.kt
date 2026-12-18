package app.trombito.rallycopilot.motor.notas

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.vias.DatosNotasVias
import app.trombito.rallycopilot.motor.vias.EtiquetasVia
import app.trombito.rallycopilot.motor.vias.GrafoVias
import app.trombito.rallycopilot.motor.vias.IndiceVias
import app.trombito.rallycopilot.motor.vias.NodoAviso
import app.trombito.rallycopilot.motor.vias.PerfilVia
import app.trombito.rallycopilot.motor.vias.SentidoUnico
import app.trombito.rallycopilot.motor.vias.Via
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.roundToInt

/** Extracción de avisos sobre una recta hacia el norte (x = 0) con vías falsas y etiquetas a medida. */
@Suppress("LargeClass") // un solo extractor y sus fixtures compartidos: partirlo obligaría a duplicarlos
class AvisosTest {
    private val ruta = TrazasDePrueba.recta(600.0)

    private fun p(
        este: Double,
        norte: Double,
    ): PuntoGeo = TrazasDePrueba.enPlano(listOf(este to norte)).single()

    /** Vía recta sobre la ruta entre [desde] y [hasta] metros (con vértices en [intermedios]). */
    private fun via(
        id: Long,
        desde: Double,
        hasta: Double,
        sentido: SentidoUnico = SentidoUnico.NO,
        intermedios: List<Double> = emptyList(),
    ): Via {
        val puntos = listOf(desde) + intermedios + hasta
        return Via(id, "secondary", null, null, null, sentido, null, null, puntos.map { p(0.0, it) })
    }

    private fun lateral(
        id: Long,
        clase: String,
        vararg puntos: PuntoGeo,
    ) = Via(id, clase, null, null, null, SentidoUnico.NO, null, null, puntos.toList())

    @Suppress("LongParameterList")
    private fun etiquetas(
        bridge: String? = null,
        tunnel: String? = null,
        junction: String? = null,
        lanes: Int? = null,
        width: Double? = null,
        hazard: String? = null,
    ) = EtiquetasVia(bridge, tunnel, junction, lanes, width, hazard, null)

    private fun contexto(
        vias: List<Via>,
        etiquetas: Map<Long, EtiquetasVia> = emptyMap(),
        nodos: List<NodoAviso> = emptyList(),
        perfiles: Map<Long, PerfilVia> = emptyMap(),
    ) = ContextoVias(IndiceVias(vias), GrafoVias(vias), DatosNotasVias(etiquetas, nodos, perfiles))

    private fun extraer(contexto: ContextoVias) = ExtractorAvisos(contexto).extraer(ruta)

    /** Tres vías consecutivas; la central (200–300 m) lleva [central]. */
    private fun conTramoCentral(
        central: EtiquetasVia,
        sentido: SentidoUnico = SentidoUnico.NO,
    ): ContextoVias {
        val vias = listOf(via(1, 0.0, 200.0), via(2, 200.0, 300.0, sentido), via(3, 300.0, 600.0))
        return contexto(vias, mapOf(2L to central))
    }

    private fun assertUno(
        esperado: TipoAviso,
        posicionM: Double,
        r: AvisosRuta,
    ) {
        assertEquals(listOf(esperado), r.avisos.map { it.tipo })
        assertEquals(posicionM, r.avisos.single().posicionM, 6.0)
    }

    @Test
    fun `una ruta sin etiquetas no da avisos`() {
        val r = extraer(contexto(listOf(via(1, 0.0, 600.0))))
        assertTrue(r.avisos.isEmpty())
        assertTrue(r.curvasPeligrosasM.isEmpty())
    }

    @Test
    fun `una ruta de menos de dos puntos no da avisos`() {
        val c = contexto(listOf(via(1, 0.0, 600.0)))
        assertTrue(ExtractorAvisos(c).extraer(emptyList()).avisos.isEmpty())
        assertTrue(ExtractorAvisos(c).extraer(listOf(p(0.0, 0.0))).avisos.isEmpty())
    }

    @Test
    fun `un puente avisa una vez al empezar`() {
        assertUno(TipoAviso.PUENTE, 200.0, extraer(conTramoCentral(etiquetas(bridge = "yes"))))
        assertUno(TipoAviso.PUENTE, 200.0, extraer(conTramoCentral(etiquetas(bridge = "viaduct"))))
    }

    @Test
    fun `bridge no o ausente no avisa`() {
        assertTrue(extraer(conTramoCentral(etiquetas(bridge = "no"))).avisos.isEmpty())
    }

    @Test
    fun `dos vias seguidas con puente son un solo aviso`() {
        val vias = listOf(via(1, 0.0, 200.0), via(2, 200.0, 250.0), via(3, 250.0, 300.0), via(4, 300.0, 600.0))
        val e = mapOf(2L to etiquetas(bridge = "yes"), 3L to etiquetas(bridge = "viaduct"))
        assertUno(TipoAviso.PUENTE, 200.0, extraer(contexto(vias, e)))
    }

    // --- Puentes notorios: la ruta va por el tablero y mide 40 m o más, o cruza agua (por el nombre de la vía) ---

    /** Ruta de 600 m con un único puente (etiquetado `bridge=yes`) entre [desde] y [hasta] metros. */
    private fun conPuente(
        desde: Double,
        hasta: Double,
        configurar: (Via) -> Via = { it },
    ): ContextoVias {
        val vias = listOf(via(1, 0.0, desde), configurar(via(2, desde, hasta)), via(3, hasta, 600.0))
        return contexto(vias, mapOf(2L to etiquetas(bridge = "yes")))
    }

    @Test
    fun `un puente de menos de 40 m no avisa`() {
        assertTrue(extraer(conPuente(200.0, 230.0)).avisos.isEmpty())
        assertTrue(extraer(conPuente(200.0, 220.0)).avisos.isEmpty())
    }

    @Test
    fun `un puente de 40 m o mas avisa al empezar`() {
        assertUno(TipoAviso.PUENTE, 200.0, extraer(conPuente(200.0, 260.0)))
        assertUno(TipoAviso.PUENTE, 200.0, extraer(conPuente(200.0, 245.0)))
    }

    @Test
    fun `dos tramos contiguos con puente que suman 40 m o mas son un solo aviso`() {
        val vias = listOf(via(1, 0.0, 200.0), via(2, 200.0, 225.0), via(3, 225.0, 250.0), via(4, 250.0, 600.0))
        val e = mapOf(2L to etiquetas(bridge = "yes"), 3L to etiquetas(bridge = "viaduct"))
        assertUno(TipoAviso.PUENTE, 200.0, extraer(contexto(vias, e)))
    }

    @Test
    fun `dos tramos contiguos con puente que suman menos de 40 m no avisan`() {
        val vias = listOf(via(1, 0.0, 200.0), via(2, 200.0, 215.0), via(3, 215.0, 230.0), via(4, 230.0, 600.0))
        val e = mapOf(2L to etiquetas(bridge = "yes"), 3L to etiquetas(bridge = "yes"))
        assertTrue(extraer(contexto(vias, e)).avisos.isEmpty())
    }

    @Test
    fun `dos puentes cortos separados por tierra no se suman`() {
        val vias =
            listOf(
                via(1, 0.0, 100.0),
                via(2, 100.0, 125.0),
                via(3, 125.0, 300.0),
                via(4, 300.0, 325.0),
                via(5, 325.0, 600.0),
            )
        val e = mapOf(2L to etiquetas(bridge = "yes"), 4L to etiquetas(bridge = "yes"))
        assertTrue(extraer(contexto(vias, e)).avisos.isEmpty())
    }

    @Test
    fun `la ruta bajo un puente ajeno no avisa de puente`() {
        // Viaducto largo (nivel 1) justo encima del túnel por el que va la ruta: la ruta no va por el tablero.
        val tunel = via(2, 200.0, 300.0).copy(tunnel = "yes", layer = -1)
        val viaducto = via(9, 150.0, 350.0).copy(bridge = "yes", layer = 1)
        val vias = listOf(via(1, 0.0, 200.0), tunel, via(3, 300.0, 600.0), viaducto)
        val e = mapOf(2L to etiquetas(tunnel = "yes"), 9L to etiquetas(bridge = "yes"))
        val r = extraer(contexto(vias, e))
        assertTrue("avisos: ${r.avisos}", r.avisos.none { it.tipo == TipoAviso.PUENTE })
    }

    @Test
    fun `una via con layer negativo no es el puente aunque lleve bridge`() {
        assertTrue(extraer(conPuente(200.0, 300.0) { it.copy(layer = -1) }).avisos.isEmpty())
    }

    @Test
    fun `un puente dibujado a mas de 15 m de la ruta no es por donde va la ruta`() {
        val aLaVera = lateral(2, "secondary", p(20.0, 200.0), p(20.0, 300.0))
        val vias = listOf(via(1, 0.0, 200.0), aLaVera, via(3, 300.0, 600.0))
        assertTrue(extraer(contexto(vias, mapOf(2L to etiquetas(bridge = "yes")))).avisos.isEmpty())
    }

    @Test
    fun `un puente corto que cruza agua segun los datos avisa`() {
        val vias = listOf(via(1, 0.0, 200.0), via(2, 200.0, 225.0), via(3, 225.0, 600.0))
        val ctx = contexto(vias, mapOf(2L to etiquetas(bridge = "yes").copy(cruzaAgua = true)))
        assertUno(TipoAviso.PUENTE, 200.0, extraer(ctx))
    }

    @Test
    fun `un puente corto sin cruce de agua o sin dato de agua no avisa`() {
        listOf(false, null).forEach { dato ->
            val ctx =
                conPuente(200.0, 225.0).let {
                    contexto(
                        listOf(via(1, 0.0, 200.0), via(2, 200.0, 225.0), via(3, 225.0, 600.0)),
                        mapOf(2L to etiquetas(bridge = "yes").copy(cruzaAgua = dato)),
                    )
                }
            assertTrue(extraer(ctx).avisos.isEmpty())
        }
    }

    @Test
    fun `un nombre de torrente sin dato de agua ya no basta para avisar`() {
        assertTrue(extraer(conPuente(200.0, 225.0) { it.copy(nombre = "Pont del Torrent") }).avisos.isEmpty())
    }

    @Test
    fun `un tunel avisa al empezar y una alcantarilla no`() {
        assertUno(TipoAviso.TUNEL, 200.0, extraer(conTramoCentral(etiquetas(tunnel = "yes"))))
        assertTrue(extraer(conTramoCentral(etiquetas(tunnel = "culvert"))).avisos.isEmpty())
    }

    @Test
    fun `una rotonda avisa al entrar`() {
        assertUno(TipoAviso.ROTONDA, 200.0, extraer(conTramoCentral(etiquetas(junction = "roundabout"))))
    }

    @Test
    fun `los cruces dentro de una rotonda no se avisan`() {
        val vias =
            listOf(
                via(1, 0.0, 200.0),
                via(2, 200.0, 300.0, intermedios = listOf(250.0)),
                via(3, 300.0, 600.0),
                lateral(4, "tertiary", p(0.0, 250.0), p(100.0, 250.0)),
            )
        val r = extraer(contexto(vias, mapOf(2L to etiquetas(junction = "roundabout"))))
        assertUno(TipoAviso.ROTONDA, 200.0, r)
    }

    @Test
    fun `un carril sin sentido unico es estrecha`() {
        assertUno(TipoAviso.ESTRECHA, 200.0, extraer(conTramoCentral(etiquetas(lanes = 1))))
    }

    @Test
    fun `un carril en via de sentido unico no es estrecha`() {
        val r = extraer(conTramoCentral(etiquetas(lanes = 1), SentidoUnico.ADELANTE))
        assertTrue(r.avisos.isEmpty())
    }

    @Test
    fun `menos de cinco metros de ancho es estrecha y cinco o mas no`() {
        assertUno(TipoAviso.ESTRECHA, 200.0, extraer(conTramoCentral(etiquetas(width = 3.5))))
        assertTrue(extraer(conTramoCentral(etiquetas(width = 5.0))).avisos.isEmpty())
        assertTrue(extraer(conTramoCentral(etiquetas(lanes = 2, width = 6.5))).avisos.isEmpty())
    }

    @Test
    fun `un hueco sin via cercana no parte el tramo`() {
        // Entre las dos vías con puente hay 60 m sin vía a 25 m: sigue siendo el mismo puente.
        val vias = listOf(via(1, 0.0, 200.0), via(2, 200.0, 230.0), via(3, 290.0, 330.0), via(4, 330.0, 600.0))
        val e = mapOf(2L to etiquetas(bridge = "yes"), 3L to etiquetas(bridge = "yes"))
        assertUno(TipoAviso.PUENTE, 200.0, extraer(contexto(vias, e)))
    }

    private fun nodoA(
        tipo: String,
        norte: Double = 300.0,
        este: Double = 5.0,
    ) = NodoAviso(p(este, norte), tipo)

    @Test
    fun `cada tipo de nodo da su aviso`() {
        val esperado =
            mapOf(
                "bump" to TipoAviso.BACHE,
                "hump" to TipoAviso.BACHE,
                "table" to TipoAviso.BACHE,
                "cushion" to TipoAviso.BACHE,
                "chicane" to TipoAviso.BACHE,
                "choker" to TipoAviso.BACHE,
                "rumble_strip" to TipoAviso.BANDAS_SONORAS,
                "rumble_strips" to TipoAviso.BANDAS_SONORAS,
                "dip" to TipoAviso.BADEN,
                "ford" to TipoAviso.BADEN,
                "level_crossing" to TipoAviso.PASO_A_NIVEL,
                "stop" to TipoAviso.STOP,
                "give_way" to TipoAviso.CEDA,
                "traffic_signals" to TipoAviso.SEMAFORO,
                "crossing" to TipoAviso.PASO_PEATONES,
                "crossing:zebra" to TipoAviso.PASO_PEATONES,
                "crossing:uncontrolled" to TipoAviso.PASO_PEATONES,
                "crossing:traffic_signals" to TipoAviso.PASO_PEATONES,
                "hazard:animal_crossing" to TipoAviso.CUIDADO,
            )
        for ((tipo, aviso) in esperado) {
            val r = extraer(contexto(listOf(via(1, 0.0, 600.0)), nodos = listOf(nodoA(tipo))))
            assertUno(aviso, 300.0, r)
        }
    }

    @Test
    fun `un paso de peatones sin marcas o con crossing no se avisa`() {
        for (tipo in listOf("crossing:no", "crossing:unmarked")) {
            val r = extraer(contexto(listOf(via(1, 0.0, 600.0)), nodos = listOf(nodoA(tipo))))
            assertTrue("$tipo no avisa", r.avisos.none { it.tipo == TipoAviso.PASO_PEATONES })
        }
    }

    @Test
    fun `un paso de peatones de una calle lateral no cuenta y el de la ruta si`() {
        val vias = listOf(via(1, 0.0, 600.0), lateral(9, "residential", p(10.0, 300.0), p(100.0, 300.0)))
        val lateralNodo = extraer(contexto(vias, nodos = listOf(nodoA("crossing", este = 10.0))))
        assertTrue(lateralNodo.avisos.none { it.tipo == TipoAviso.PASO_PEATONES })
        val propio = extraer(contexto(listOf(via(1, 0.0, 600.0)), nodos = listOf(nodoA("crossing"))))
        assertUno(TipoAviso.PASO_PEATONES, 300.0, propio)
    }

    @Test
    fun `dos pasos de peatones a menos de 30 m son un aviso y a mas son dos`() {
        val vias = listOf(via(1, 0.0, 600.0))
        val cerca = listOf(nodoA("crossing", 300.0), nodoA("crossing", 320.0))
        val lejos = listOf(nodoA("crossing", 200.0), nodoA("crossing", 300.0))
        assertEquals(1, extraer(contexto(vias, nodos = cerca)).avisos.size)
        assertEquals(2, extraer(contexto(vias, nodos = lejos)).avisos.size)
    }

    @Test
    fun `un tipo de nodo desconocido se ignora`() {
        val r = extraer(contexto(listOf(via(1, 0.0, 600.0)), nodos = listOf(nodoA("street_lamp"))))
        assertTrue(r.avisos.isEmpty())
    }

    @Test
    fun `un nodo de la via de la ruta a mas de 12 m no cuenta y a menos si`() {
        // Vértice de la propia vía (una curva de la vía alejada de la ruta): el radio es el de proyección, 12 m.
        val ancha = lateral(1, "secondary", p(0.0, 0.0), p(0.0, 290.0), p(11.0, 300.0), p(0.0, 310.0), p(0.0, 600.0))
        val lejana = lateral(2, "secondary", p(0.0, 290.0), p(14.0, 300.0), p(0.0, 310.0))
        assertUno(TipoAviso.STOP, 300.0, extraer(contexto(listOf(ancha), nodos = listOf(nodoA("stop", este = 11.0)))))
        val r = extraer(contexto(listOf(via(1, 0.0, 600.0), lejana), nodos = listOf(nodoA("stop", este = 14.0))))
        assertTrue(r.avisos.none { it.tipo == TipoAviso.STOP })
    }

    @Test
    fun `un nodo que no es vertice de ninguna via cuenta pegado a la ruta y no a mas de 6 m`() {
        val vias = listOf(via(1, 0.0, 600.0))
        assertUno(TipoAviso.STOP, 300.0, extraer(contexto(vias, nodos = listOf(nodoA("stop", este = 5.0)))))
        assertTrue(extraer(contexto(vias, nodos = listOf(nodoA("stop", este = 8.0)))).avisos.isEmpty())
    }

    @Test
    fun `un nodo que solo es vertice de una calle lateral no cuenta`() {
        val vias = listOf(via(1, 0.0, 600.0), lateral(9, "residential", p(10.0, 300.0), p(100.0, 300.0)))
        val r = extraer(contexto(vias, nodos = listOf(nodoA("stop", este = 10.0))))
        assertTrue(r.avisos.none { it.tipo == TipoAviso.STOP })
    }

    @Test
    fun `dos nodos del mismo tipo a menos de 30 m son un aviso y a mas son dos`() {
        val vias = listOf(via(1, 0.0, 600.0))
        val cerca = listOf(nodoA("bump", 300.0), nodoA("bump", 320.0))
        val lejos = listOf(nodoA("bump", 300.0), nodoA("bump", 335.0))
        assertEquals(1, extraer(contexto(vias, nodos = cerca)).avisos.size)
        assertEquals(2, extraer(contexto(vias, nodos = lejos)).avisos.size)
    }

    @Test
    fun `tipos distintos en el mismo sitio se conservan`() {
        val nodos = listOf(nodoA("bump", 300.0), nodoA("stop", 300.0))
        val r = extraer(contexto(listOf(via(1, 0.0, 600.0)), nodos = nodos))
        assertEquals(setOf(TipoAviso.BACHE, TipoAviso.STOP), r.avisos.map { it.tipo }.toSet())
    }

    @Test
    fun `un nodo hazard curve se devuelve aparte y no como aviso`() {
        val r = extraer(contexto(listOf(via(1, 0.0, 600.0)), nodos = listOf(nodoA("hazard:curve", 250.0))))
        assertTrue(r.avisos.isEmpty())
        assertEquals(250.0, r.curvasPeligrosasM.single(), 3.0)
    }

    @Test
    fun `un hazard de via que no es curva avisa con cuidado al empezar`() {
        assertUno(TipoAviso.CUIDADO, 200.0, extraer(conTramoCentral(etiquetas(hazard = "school_zone"))))
    }

    @Test
    fun `un hazard curve de via se devuelve aparte`() {
        val r = extraer(conTramoCentral(etiquetas(hazard = "curve")))
        assertTrue(r.avisos.isEmpty())
        assertEquals(200.0, r.curvasPeligrosasM.single(), 6.0)
    }

    @Test
    fun `una interseccion sobre la ruta es un cruce`() {
        val vias =
            listOf(
                via(1, 0.0, 600.0, intermedios = listOf(300.0)),
                lateral(9, "tertiary", p(0.0, 300.0), p(100.0, 300.0)),
            )
        assertUno(TipoAviso.CRUCE, 300.0, extraer(contexto(vias)))
    }

    @Test
    fun `un cruce de la via de debajo bajo el puente de la ruta no es un cruce de la ruta`() {
        // La ruta va por un puente (vía 1) sobre una carretera E-O con un ramal; el nodo cae justo bajo la ruta.
        val debajo = lateral(5, "secondary", p(-100.0, 300.0), p(0.0, 300.0), p(100.0, 300.0))
        val vias =
            listOf(
                via(1, 0.0, 600.0),
                debajo,
                lateral(9, "tertiary", p(0.0, 300.0), p(50.0, 360.0)),
            )
        assertTrue(extraer(contexto(vias)).avisos.none { it.tipo == TipoAviso.CRUCE })
    }

    @Test
    fun `una cresta del perfil es una rasante`() {
        val alturas = (0..120).map { k -> 100.0 + if (k <= 60) 0.08 * k * 5 else 0.08 * (120 - k) * 5 }
        val r = extraer(contexto(listOf(via(1, 0.0, 600.0)), perfiles = mapOf(1L to PerfilVia(5.0, alturas))))
        assertUno(TipoAviso.RASANTE, 300.0, r)
    }

    @Test
    fun `los avisos salen ordenados por posicion`() {
        val nodos = listOf(nodoA("stop", 500.0), nodoA("bump", 100.0), nodoA("give_way", 300.0))
        val r = extraer(contexto(listOf(via(1, 0.0, 600.0)), nodos = nodos))
        assertEquals(listOf(TipoAviso.BACHE, TipoAviso.CEDA, TipoAviso.STOP), r.avisos.map { it.tipo })
    }

    @Test
    fun `los avisos de bache y ceda usan las frases nuevas`() {
        assertEquals("cuidado, resalto", TipoAviso.BACHE.frase)
        assertEquals("ceda el paso", TipoAviso.CEDA.frase)
    }

    @Test
    fun `las bandas sonoras tienen aviso propio, sin cuidado y distinto del resalto`() {
        val t = TipoAviso.BANDAS_SONORAS
        assertEquals("bandas sonoras", t.frase)
        assertEquals("bandas sonoras", t.palabra)
        assertTrue(!t.esCuidado)
        assertEquals("bandas sonoras", t.plural)
        val nodos = listOf(nodoA("rumble_strip"), nodoA("bump", 100.0))
        val r = extraer(contexto(listOf(via(1, 0.0, 600.0)), nodos = nodos))
        assertEquals(listOf(TipoAviso.BACHE, TipoAviso.BANDAS_SONORAS), r.avisos.map { it.tipo })
    }

    @Test
    fun `un cruce con solo una calle de servicio y la ruta recta no es un cruce`() {
        val vias =
            listOf(
                via(1, 0.0, 600.0, intermedios = listOf(300.0)),
                lateral(9, "service", p(0.0, 300.0), p(100.0, 300.0)),
            )
        assertTrue(extraer(contexto(vias)).avisos.none { it.tipo == TipoAviso.CRUCE })
    }

    private fun autoviaConEnlace(
        claseRuta: String,
        claseEnlace: String,
    ) = listOf(
        Via(1, claseRuta, null, null, null, SentidoUnico.NO, null, null, listOf(0.0, 300.0, 600.0).map { p(0.0, it) }),
        lateral(9, claseEnlace, p(0.0, 300.0), p(100.0, 400.0)),
    )

    @Test
    fun `en autovia no se canta cruce en la entrada ni en la salida`() {
        assertTrue(
            extraer(contexto(autoviaConEnlace("motorway", "motorway_link"))).avisos.none {
                it.tipo ==
                    TipoAviso.CRUCE
            },
        )
        assertTrue(extraer(contexto(autoviaConEnlace("trunk", "tertiary"))).avisos.none { it.tipo == TipoAviso.CRUCE })
        assertTrue(
            extraer(contexto(autoviaConEnlace("primary_link", "tertiary"))).avisos.none {
                it.tipo ==
                    TipoAviso.CRUCE
            },
        )
    }

    @Test
    fun `si todas las demas ramas son enlaces no se canta cruce`() {
        val vias = autoviaConEnlace("secondary", "primary_link")
        assertTrue(extraer(contexto(vias)).avisos.none { it.tipo == TipoAviso.CRUCE })
    }

    @Test
    fun `en carretera convencional el cruce con una calle sigue avisando`() {
        assertUno(TipoAviso.CRUCE, 300.0, extraer(contexto(autoviaConEnlace("secondary", "tertiary"))))
    }

    // --- STOP y CEDA de la otra via ---------------------------------------------------------------------------------

    private fun viaConRef(
        id: Long,
        clase: String,
        ref: String?,
        nortes: List<Double>,
    ) = Via(id, clase, null, null, null, SentidoUnico.NO, ref, null, nortes.map { p(0.0, it) })

    private fun avisosDelNodo(
        tipo: String,
        vias: List<Via>,
    ) = extraer(contexto(vias, nodos = listOf(nodoA(tipo, 300.0, 0.0)))).avisos.map { it.tipo }

    @Test
    fun `un stop o ceda en un cruce al que la ruta llega por la via de mayor rango no se avisa`() {
        val vias =
            listOf(
                viaConRef(1, "secondary", "Ma-1", listOf(0.0, 300.0, 600.0)),
                lateral(9, "residential", p(0.0, 300.0), p(100.0, 300.0)),
            )
        assertTrue(avisosDelNodo("stop", vias).none { it == TipoAviso.STOP })
        assertTrue(avisosDelNodo("give_way", vias).none { it == TipoAviso.CEDA })
    }

    @Test
    fun `un stop en un cruce al que la ruta llega por la via de menor rango si se avisa`() {
        val vias =
            listOf(
                viaConRef(1, "residential", null, listOf(0.0, 300.0, 600.0)),
                lateral(9, "secondary", p(0.0, 300.0), p(100.0, 300.0)),
            )
        assertTrue(TipoAviso.STOP in avisosDelNodo("stop", vias))
        assertTrue(TipoAviso.CEDA in avisosDelNodo("give_way", vias))
    }

    @Test
    fun `con rangos iguales y sin ref el stop de un cruce se avisa y con ref no`() {
        fun vias(ref: String?) =
            listOf(
                viaConRef(1, "residential", ref, listOf(0.0, 300.0, 600.0)),
                lateral(9, "residential", p(0.0, 300.0), p(100.0, 300.0)),
            )
        assertTrue(TipoAviso.STOP in avisosDelNodo("stop", vias(null)))
        assertTrue(TipoAviso.STOP !in avisosDelNodo("stop", vias("Ma-1")))
    }

    @Test
    fun `un stop en un cruce donde la ruta sigue por la misma ref no se avisa`() {
        fun vias(ref: String?) =
            listOf(
                viaConRef(1, "residential", ref, listOf(0.0, 300.0)),
                viaConRef(2, "residential", ref, listOf(300.0, 600.0)),
                lateral(9, "residential", p(0.0, 300.0), p(100.0, 300.0)),
            )
        assertTrue(avisosDelNodo("stop", vias("Ma-10")).none { it == TipoAviso.STOP })
        assertTrue(TipoAviso.STOP in avisosDelNodo("stop", vias(null)))
    }

    @Test
    fun `un stop sin cruce se avisa siempre`() {
        val vias = listOf(viaConRef(1, "secondary", "Ma-1", listOf(0.0, 600.0)))
        assertTrue(TipoAviso.STOP in avisosDelNodo("stop", vias))
    }

    // --- Rasantes junto a puentes y tuneles --------------------------------------------------------------------------

    /** Vias 0-200 (rampa del 8 %), 200-400 con [central] y 400-600; la central sube hasta el metro [cimaM] y baja. */
    private fun contextoConCima(
        central: EtiquetasVia?,
        cimaM: Double,
        layerCentral: Int? = null,
    ): ContextoVias {
        val vias = listOf(via(1, 0.0, 200.0), via(2, 200.0, 400.0).copy(layer = layerCentral), via(3, 400.0, 600.0))
        val rampa = PerfilVia(5.0, (0..40).map { 100.0 + 0.4 * it })
        val k0 = (cimaM / 5.0).toInt()
        val cima = PerfilVia(5.0, (0..40).map { 116.0 + 0.4 * (if (it <= k0) it else 2 * k0 - it) })
        val etiquetas = if (central == null) emptyMap() else mapOf(2L to central)
        return contexto(vias, etiquetas, perfiles = mapOf(1L to rampa, 2L to cima))
    }

    private fun rasantes(r: AvisosRuta) = r.avisos.filter { it.tipo == TipoAviso.RASANTE }

    @Test
    fun `una cresta junto a la entrada o la salida de un puente o tunel largo se conserva`() {
        // El puente de 200 m no es corto: su perfil es el de la carretera y la cresta cercana a sus extremos es real.
        assertEquals(1, rasantes(extraer(contextoConCima(null, 25.0))).size)
        assertEquals(1, rasantes(extraer(contextoConCima(etiquetas(bridge = "yes"), 25.0))).size)
        assertEquals(1, rasantes(extraer(contextoConCima(etiquetas(tunnel = "yes"), 25.0))).size)
        assertEquals(1, rasantes(extraer(contextoConCima(etiquetas(bridge = "yes"), 175.0))).size)
        assertEquals(1, rasantes(extraer(contextoConCima(etiquetas(bridge = "yes"), 40.0))).size)
    }

    @Test
    fun `una cresta junto a una via con layer se conserva si la estructura es larga`() {
        assertEquals(1, rasantes(extraer(contextoConCima(null, 25.0, layerCentral = 0))).size)
        assertEquals(1, rasantes(extraer(contextoConCima(null, 25.0, layerCentral = 1))).size)
        assertEquals(1, rasantes(extraer(contextoConCima(null, 175.0, layerCentral = -1))).size)
    }

    /**
     * Ruta 0-600 m en tres vías: 0-[desde], el tablero [desde]-[hasta] (con [etiquetasTablero]) y [hasta]-600. [alturaM]
     * da la altura de la carretera a `s` metros; el perfil del tablero lleva [alturaTablero] en su lugar.
     */
    private fun contextoConTablero(
        desde: Double,
        hasta: Double,
        etiquetasTablero: EtiquetasVia?,
        alturaM: (Double) -> Double,
        alturaTablero: (Double) -> Double = alturaM,
    ): ContextoVias {
        fun perfil(
            a: Double,
            b: Double,
            f: (Double) -> Double,
        ) = PerfilVia(5.0, (0..((b - a) / 5.0).toInt()).map { f(a + it * 5.0) })
        val vias = listOf(via(1, 0.0, desde), via(2, desde, hasta), via(3, hasta, 600.0))
        return contexto(
            vias,
            if (etiquetasTablero == null) emptyMap() else mapOf(2L to etiquetasTablero),
            perfiles =
                mapOf(
                    1L to perfil(0.0, desde, alturaM),
                    2L to perfil(desde, hasta, alturaTablero),
                    3L to perfil(hasta, 600.0, alturaM),
                ),
        )
    }

    @Test
    fun `una cresta real pegada a un puente corto sale`() {
        // Sube al 8 % hasta los 170 m y baja; el puente (200-260 m, tablero lineal entre sus orillas) empieza a 30 m
        // de la cresta. Antes se descartaba por estar a menos de 45 m de la entrada.
        val carretera = { s: Double -> if (s <= 170.0) 100.0 + 0.08 * s else 113.6 - 0.08 * (s - 170.0) }
        val tablero = { s: Double -> carretera(200.0) + (carretera(260.0) - carretera(200.0)) * (s - 200.0) / 60.0 }
        val c = contextoConTablero(200.0, 260.0, etiquetas(bridge = "yes"), carretera, tablero)
        val r = rasantes(extraer(c))
        assertEquals(1, r.size)
        assertEquals(170.0, r.single().posicionM, 15.0)
    }

    @Test
    fun `la compresion en el fondo de una bajada a un torrente con puente sale`() {
        // Baja al 12 %, el puente plano (200-220 m) cruza el torrente y sube al 10 %: la compresión típica de Mallorca.
        val carretera = { s: Double ->
            when {
                s <= 200.0 -> 134.0 - 0.12 * s
                s <= 220.0 -> 110.0
                else -> 110.0 + 0.1 * (s - 220.0)
            }
        }
        val c = contextoConTablero(200.0, 220.0, etiquetas(bridge = "yes"), carretera)
        val compresiones = extraer(c).avisos.filter { it.tipo == TipoAviso.COMPRESION }
        assertEquals(1, compresiones.size)
        assertEquals(210.0, compresiones.single().posicionM, 30.0)
    }

    @Test
    fun `el perfil de un tablero corto no es el terreno y se interpola entre sus orillas`() {
        // El tablero (200-240 m) trae 4,4 m de más en su centro (el MDT lee el terreno o el puente de arriba): sin
        // tablero corto saldrían rasantes; con él, la carretera es una recta.
        val recta = { s: Double -> 100.0 + 0.02 * s }
        val joroba = { s: Double -> recta(s) + 4.4 * (1.0 - Math.abs(s - 220.0) / 20.0).coerceAtLeast(0.0) }
        val tipos = setOf(TipoAviso.RASANTE, TipoAviso.CAMBIO_RASANTE, TipoAviso.SALTO, TipoAviso.COMPRESION)
        val conPuente = extraer(contextoConTablero(200.0, 240.0, etiquetas(bridge = "yes"), recta, joroba))
        assertTrue(conPuente.avisos.none { it.tipo in tipos })
        val sinPuente = extraer(contextoConTablero(200.0, 240.0, null, recta, joroba))
        assertTrue(sinPuente.avisos.any { it.tipo in tipos })
    }

    @Test
    fun `una rotonda elevada sobre la ruta no da puente, rotonda ni rasante`() {
        // La ruta (x = 0) va por la carretera de debajo, dibujada 15 m al oeste; el tablero de la rotonda (nivel 1,
        // +6 m) cae en planta sobre la ruta entre 250 y 350 m y estaba más cerca que la carretera.
        val carretera =
            Via(1, "motorway", null, null, null, SentidoUnico.NO, null, null, listOf(p(-15.0, 0.0), p(-15.0, 600.0)))
        val tablero =
            Via(
                2,
                "secondary",
                null,
                null,
                null,
                SentidoUnico.NO,
                null,
                null,
                listOf(p(0.0, 250.0), p(0.0, 350.0)),
                junction = "roundabout",
                bridge = "yes",
                layer = 1,
            )
        val c =
            contexto(
                listOf(carretera, tablero),
                mapOf(2L to etiquetas(bridge = "yes", junction = "roundabout")),
                perfiles =
                    mapOf(
                        1L to PerfilVia(5.0, List(121) { 100.0 }),
                        2L to PerfilVia(5.0, List(21) { 106.0 }),
                    ),
            )
        assertTrue(extraer(c).avisos.isEmpty())
    }

    @Test
    fun `una cresta en mitad de un puente se conserva`() {
        val r = rasantes(extraer(contextoConCima(etiquetas(bridge = "yes"), 100.0)))
        assertEquals(1, r.size)
        assertEquals(300.0, r.single().posicionM, 10.0)
    }

    // --- Nodos de aviso: solo cuentan si son de una vía que la ruta sigue en ese tramo (no de otro nivel ni ajena) ---

    private fun nodoEn(
        tipo: String,
        este: Double,
        norte: Double,
    ) = NodoAviso(p(este, norte), tipo)

    @Test
    fun `los resaltos de la rotonda elevada no son de la autovia que pasa por debajo si esta se parte bajo ella`() {
        // Causa del falso «grupo de resaltos» de la Ma-15: la autovía (nivel 0) está partida en dos vías justo bajo el
        // tablero de la rotonda (nivel 1, dibujado sobre la ruta). Al acabar la primera, la muestra siguiente caía en
        // la rotonda, más cerca que la continuación, y el seguidor la daba por la vía de la ruta.
        val autoviaA = lateral(1, "motorway", p(-3.0, 0.0), p(-3.0, 300.0))
        val autoviaB = lateral(2, "motorway", p(-3.0, 300.0), p(-3.0, 600.0))
        val rotonda =
            Via(
                3,
                "secondary",
                null,
                null,
                null,
                SentidoUnico.NO,
                null,
                null,
                listOf(p(0.0, 250.0), p(0.0, 290.0), p(0.0, 310.0), p(0.0, 350.0)),
                junction = "roundabout",
                bridge = "yes",
                layer = 1,
            )
        val c =
            contexto(
                listOf(autoviaA, autoviaB, rotonda),
                mapOf(3L to etiquetas(bridge = "yes", junction = "roundabout")),
                nodos = listOf(nodoEn("table", 0.0, 290.0), nodoEn("table", 0.0, 310.0)),
            )
        assertTrue(extraer(c).avisos.isEmpty())
    }

    @Test
    fun `los resaltos de una via paralela que la ruta solo toca al principio no se avisan en otro tramo`() {
        // La ruta empieza por la vía de servicio (x = 8), pasa a la autovía (x = 0) y sigue por ella; los resaltos de
        // la vía de servicio, a 8 m de la ruta, estaban dentro del radio y la vía figuraba «de la ruta» en todo el
        // recorrido.
        val servicio = lateral(9, "residential", p(8.0, 0.0), p(8.0, 300.0), p(8.0, 360.0), p(8.0, 600.0))
        val autovia = lateral(1, "motorway", p(0.0, 100.0), p(0.0, 600.0))
        val trazaEmpalme = listOf(p(8.0, 0.0), p(8.0, 80.0), p(0.0, 100.0), p(0.0, 600.0))
        val bumps = listOf(nodoEn("bump", 8.0, 300.0), nodoEn("bump", 8.0, 360.0))
        val c = contexto(listOf(servicio, autovia), nodos = bumps)
        val r = ExtractorAvisos(c).extraer(trazaEmpalme)
        assertTrue(r.avisos.none { it.tipo == TipoAviso.BACHE })
    }

    @Test
    fun `un resalto de la propia via sigue avisandose y tambien el de un vertice entre dos vias de la ruta`() {
        val vias = listOf(via(1, 0.0, 300.0), via(2, 300.0, 600.0))
        val r = extraer(contexto(vias, nodos = listOf(nodoEn("table", 0.0, 120.0), nodoEn("bump", 0.0, 300.0))))
        assertEquals(listOf(TipoAviso.BACHE, TipoAviso.BACHE), r.avisos.map { it.tipo })
        assertEquals(listOf(120.0, 300.0), r.avisos.map { it.posicionM.roundToInt().toDouble() })
    }

    @Test
    fun `un resalto de una via que cruza por debajo no se avisa aunque la ruta pase sobre su vertice`() {
        // Puente de la ruta (nivel 1) sobre una carretera E-O cuyo vértice cae justo bajo la ruta.
        val debajo = lateral(5, "secondary", p(-100.0, 300.0), p(0.0, 300.0), p(100.0, 300.0))
        val tablero = listOf(p(0.0, 200.0), p(0.0, 400.0))
        val puente =
            Via(1, "secondary", null, null, null, SentidoUnico.NO, null, null, tablero, bridge = "yes", layer = 1)
        val c =
            contexto(
                listOf(via(2, 0.0, 200.0), puente, via(3, 400.0, 600.0), debajo),
                mapOf(1L to etiquetas(bridge = "yes")),
                nodos = listOf(nodoEn("bump", 0.0, 300.0)),
            )
        assertTrue(extraer(c).avisos.none { it.tipo == TipoAviso.BACHE })
    }

    @Test
    fun `un nodo que no es vertice de ninguna via solo cuenta si esta pegado a la ruta`() {
        val vias = listOf(via(1, 0.0, 600.0))
        val pegado = extraer(contexto(vias, nodos = listOf(nodoEn("hump", 4.0, 300.0))))
        assertEquals(listOf(TipoAviso.BACHE), pegado.avisos.map { it.tipo })
        val lejos = extraer(contexto(vias, nodos = listOf(nodoEn("hump", 10.0, 300.0))))
        assertTrue(lejos.avisos.isEmpty())
    }

    @Test
    fun `traffic_calming sin valor concreto es un resalto`() {
        val r = extraer(contexto(listOf(via(1, 0.0, 600.0)), nodos = listOf(nodoA("yes"))))
        assertEquals(listOf(TipoAviso.BACHE), r.avisos.map { it.tipo })
    }

    @Test
    fun `un escalon imposible en el perfil del MDT se interpola y no da rasantes ni compresiones`() {
        // 5 m de desnivel en una muestra (100 % de pendiente): es un fallo del MDT (hueco, borde de un desmonte), no
        // una rasante. Antes salían de él una cresta, un cambio de rasante y una compresión; ahora se reparte en rampa.
        val escalon = PerfilVia(5.0, List(121) { if (it < 60) 100.0 else 105.0 })
        val liso = PerfilVia(5.0, List(121) { 100.0 + 0.2 * it })

        fun avisos(perfil: PerfilVia) =
            extraer(contexto(listOf(via(1, 0.0, 600.0)), perfiles = mapOf(1L to perfil))).avisos
        assertTrue(avisos(escalon).isEmpty())
        assertTrue(avisos(liso).isEmpty())
    }

    @Test
    fun `una compresion real de una vaguada se conserva`() {
        // Bajada del 10 % que pasa a subida del 5 % en 300 m: 15 puntos de cambio en pocos metros (sin escalones).
        val vaguada = PerfilVia(5.0, List(121) { if (it <= 60) 130.0 - 0.5 * it else 100.0 + 0.25 * (it - 60) })
        val r = extraer(contexto(listOf(via(1, 0.0, 600.0)), perfiles = mapOf(1L to vaguada)))
        assertEquals(listOf(TipoAviso.COMPRESION), r.avisos.map { it.tipo })
        assertEquals(300.0, r.avisos.single().posicionM, 15.0)
    }

    @Test
    fun `un resalto en el anillo de una rotonda que la ruta recorre se avisa`() {
        val puntos = listOf(p(0.0, 0.0), p(0.0, 300.0), p(0.0, 600.0))
        val anillo = Via(1, "secondary", null, null, null, SentidoUnico.NO, null, null, puntos, junction = "roundabout")
        val etiquetasAnillo = mapOf(1L to etiquetas(junction = "roundabout"))
        val c = contexto(listOf(anillo), etiquetasAnillo, nodos = listOf(nodoEn("table", 0.0, 300.0)))
        assertTrue(TipoAviso.BACHE in extraer(c).avisos.map { it.tipo })
    }

    @Test
    fun `en una doble calzada el resalto de la otra calzada no se avisa y el de la propia si`() {
        val ida = listOf(p(0.0, 0.0), p(0.0, 150.0), p(0.0, 600.0))
        val vuelta = listOf(p(-10.0, 0.0), p(-10.0, 400.0), p(-10.0, 600.0))
        val propia = Via(1, "motorway", null, null, null, SentidoUnico.ADELANTE, null, null, ida)
        val otra = Via(2, "motorway", null, null, null, SentidoUnico.ATRAS, null, null, vuelta)
        val nodos = listOf(nodoEn("bump", -10.0, 400.0), nodoEn("bump", 0.0, 150.0))
        val r = extraer(contexto(listOf(propia, otra), nodos = nodos))
        val baches = r.avisos.filter { it.tipo == TipoAviso.BACHE }
        assertEquals(listOf(150.0), baches.map { it.posicionM.roundToInt().toDouble() })
    }

    @Test
    fun `un cambio de rasante pegado a un resalto no se canta aparte`() {
        // Ma-10, 8157/8158: el MDT lee el resalto como cambio de rasante y salían las dos frases a 1 m una de otra.
        val perfil = PerfilVia(5.0, List(121) { 100.0 + 0.75 * minOf(it, 60) })

        fun avisos(nodos: List<NodoAviso>) =
            extraer(contexto(listOf(via(1, 0.0, 600.0)), nodos = nodos, perfiles = mapOf(1L to perfil)))
                .avisos
                .map { it.tipo }
        assertTrue(TipoAviso.CAMBIO_RASANTE in avisos(emptyList()))
        assertEquals(listOf(TipoAviso.BANDAS_SONORAS), avisos(listOf(nodoEn("rumble_strip", 0.0, 300.0))))
    }
}
