package app.trombito.rallycopilot.data.repeticion.corredor

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.precarga.Rectangulo
import app.trombito.rallycopilot.motor.precarga.Tesela
import app.trombito.rallycopilot.motor.region.ArchivoRegion
import app.trombito.rallycopilot.motor.region.IndiceRegiones
import app.trombito.rallycopilot.motor.region.ParteArchivo
import app.trombito.rallycopilot.motor.region.Region
import app.trombito.rallycopilot.motor.teselas.CorredorTeselas
import app.trombito.rallycopilot.motor.teselas.FuenteBytes
import app.trombito.rallycopilot.motor.teselas.FuenteBytesArchivo
import app.trombito.rallycopilot.motor.teselas.FuenteBytesMemoria
import app.trombito.rallycopilot.motor.teselas.LectorPmtiles
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

private class RedFalsa(
    var hay: Boolean = true,
    var medida: Boolean = false,
) : EstadoRed {
    override fun hayRed() = hay

    override fun esMedida() = medida
}

/** Una «release» falsa: el contenido de cada archivo por nombre, con rangos, y apunta las peticiones. */
private class ReleaseFalsa(
    val archivos: Map<String, ByteArray>,
) : AbridorRango {
    val peticiones = ArrayList<String>()
    var caida = false

    override fun pedir(
        url: String,
        desde: Long,
        largo: Int,
    ): RespuestaRango {
        if (caida) throw IOException("sin red")
        peticiones += "${url.substringAfterLast('/')}@$desde+$largo"
        val datos = archivos.getValue(url.substringAfterLast('/'))
        if (desde >= datos.size) return RespuestaRango(416, ByteArray(0))
        val fin = minOf(datos.size.toLong(), desde + largo).toInt()
        return RespuestaRango(206, datos.copyOfRange(desde.toInt(), fin))
    }
}

class RelieveCorredoresTest {
    @get:Rule
    val carpeta = TemporaryFolder()

    private lateinit var mapa: File
    private lateinit var cache: File
    private val red = RedFalsa()

    /** Ruta de ~12 km al norte de Girona (Cataluña), fuera de Mallorca. */
    private val ruta = List(25) { PuntoGeo(41.95 + it * 0.0045, 2.80 + it * 0.0012) }

    private val teselasDeLaRuta: List<Tesela> =
        CorredorTeselas.seleccionar(ruta, RelieveCorredores.NIVELES).teselas.toList()

    private fun png(t: Tesela) = "PNG-${t.z}/${t.x}/${t.y}".toByteArray()

    private fun relieveRemoto(extra: List<Tesela> = emptyList()): ByteArray {
        val f = File(carpeta.root, "remoto-${System.nanoTime()}.pmtiles")
        val teselas = (teselasDeLaRuta + extra).associateWith { png(it) }
        EscritorPmtilesCorredor.escribir(f, teselas, Rectangulo(0.15, 40.5, 3.4, 42.9))
        return f.readBytes()
    }

    private val cataluna =
        Region(
            "es-ct",
            "Cataluña",
            Rectangulo(0.15941, 40.52298, 3.32224, 42.86144),
            archivos = listOf(ArchivoRegion("relieve", "relieve-es-ct.pmtiles", 1L, "x", opcional = true)),
        )

    @Before
    fun preparar() {
        mapa = carpeta.newFolder("mapa")
        cache = carpeta.newFolder("cache")
    }

    private fun corredores(
        release: AbridorRango,
        regiones: List<Region> = listOf(cataluna),
    ) = RelieveCorredores(mapa, cache, { IndiceRegiones(emptyList(), regiones) }, release, "https://datos.test/", red)

    @Test
    fun `sin relieve instalado planifica un corredor z9 a z13 de unos pocos megas`() {
        val plan = checkNotNull(corredores(ReleaseFalsa(emptyMap())).planificar(ruta))
        assertEquals((9..13).toSet(), plan.teselas.map { it.z }.toSet())
        assertTrue("${plan.teselas.size} teselas", plan.teselas.size in 20..400)
        assertTrue(plan.bytesEstimados in 1_000_000L..50_000_000L)
        assertTrue(plan.fuentes.single().remota)
    }

    @Test
    fun `construye el corredor pidiendo solo rangos y lo deja legible sin red`() {
        val release = ReleaseFalsa(mapOf("relieve-es-ct.pmtiles" to relieveRemoto()))
        val c = corredores(release)
        val plan = checkNotNull(c.planificar(ruta))
        val avances = ArrayList<Pair<Int, Int>>()
        val r = runBlocking { c.construir(plan, permitirDatosMoviles = false) { h, t -> avances += h to t } }
        assertEquals(ResultadoCorredor.Completo(plan.teselas.size, 0), r)
        assertEquals(plan.teselas.size to plan.teselas.size, avances.last())
        // Solo cabecera, directorio y las teselas: nunca el archivo entero.
        assertTrue(release.peticiones.size <= plan.teselas.size + 3)
        // El archivo es un PMTiles normal con exactamente esas teselas.
        FuenteBytesArchivo.abrir(plan.archivo).use { f ->
            val lector = LectorPmtiles(f)
            plan.teselas.forEach { assertArrayEquals(png(it), lector.teselaDescomprimida(it.z, it.x, it.y)) }
            assertNull(lector.teselaDescomprimida(9, 0, 0))
        }
        // Ya construido: se reconoce, y se usa aunque se caiga la red.
        release.caida = true
        red.hay = false
        assertEquals(plan.archivo, c.corredor(ruta))
        assertEquals(ResultadoCorredor.Completo(0, 0), runBlocking { c.construir(plan, false) { _, _ -> } })
    }

    @Test
    fun `sin red no descarga y con datos moviles sin permiso pregunta antes`() {
        val release = ReleaseFalsa(mapOf("relieve-es-ct.pmtiles" to relieveRemoto()))
        val c = corredores(release)
        val plan = checkNotNull(c.planificar(ruta))
        red.hay = false
        assertEquals(ResultadoCorredor.SinRed, runBlocking { c.construir(plan, true) { _, _ -> } })
        red.hay = true
        red.medida = true
        assertTrue(runBlocking { c.construir(plan, false) { _, _ -> } } is ResultadoCorredor.Rechazado)
        assertTrue(release.peticiones.isEmpty())
        assertTrue(runBlocking { c.construir(plan, true) { _, _ -> } } is ResultadoCorredor.Completo)
    }

    @Test
    fun `si la red falla a medias no deja ningun archivo`() {
        val release = ReleaseFalsa(mapOf("relieve-es-ct.pmtiles" to relieveRemoto()))
        val c = corredores(release)
        val plan = checkNotNull(c.planificar(ruta))
        var llamadas = 0
        val r =
            runBlocking {
                c.construir(plan, true) { _, _ -> if (++llamadas == 5) release.caida = true }
            }
        assertTrue(r is ResultadoCorredor.Parcial)
        assertTrue(!plan.archivo.exists())
        assertNull(c.corredor(ruta))
    }

    @Test
    fun `una region con el relieve instalado y que cubre la ruta no necesita corredor`() {
        // Cabecera con el recuadro de Cataluña: se genera con el escritor.
        EscritorPmtilesCorredor.escribir(
            File(mapa, "relieve-es-ct.pmtiles"),
            mapOf(Tesela(13, 4100, 3000) to byteArrayOf(1, 2, 3)),
            Rectangulo(0.15941, 40.52298, 3.32224, 42.86144),
        )
        val c = corredores(ReleaseFalsa(emptyMap()))
        assertEquals("relieve-es-ct.pmtiles", c.instalado(ruta)?.name)
        assertNull(c.planificar(ruta))
        // Una ruta fuera de ese recuadro (Madrid) no la cubre.
        assertNull(c.instalado(listOf(PuntoGeo(40.4, -3.7), PuntoGeo(40.5, -3.6))))
    }

    @Test
    fun `el relieve de Mallorca de siempre sigue sirviendo a las rutas de la isla`() {
        EscritorPmtilesCorredor.escribir(
            File(mapa, "relieve-mallorca.pmtiles"),
            mapOf(Tesela(13, 4100, 3000) to byteArrayOf(1)),
            Rectangulo(0.0, 0.0, 1.0, 1.0), // cabecera sin el recuadro real
        )
        val c = corredores(ReleaseFalsa(emptyMap()))
        assertNotNull(c.instalado(listOf(PuntoGeo(39.7, 2.9), PuntoGeo(39.8, 2.95))))
        assertNull(c.instalado(ruta))
    }

    @Test
    fun `sin indice de regiones o fuera de toda region no hay nada que planificar`() {
        assertNull(RelieveCorredores(mapa, cache, { null }, ReleaseFalsa(emptyMap()), "u/", red).planificar(ruta))
        assertNull(corredores(ReleaseFalsa(emptyMap()), regiones = emptyList()).planificar(ruta))
    }

    @Test
    fun `usa el archivo local de la region si esta instalado aunque no cubra por cabecera, sin tocar la red`() {
        // Cabecera con un recuadro mínimo: no «cubre» la ruta, pero tiene las teselas, así que se lee de disco.
        val local = File(mapa, "relieve-es-ct.pmtiles")
        val teselas = teselasDeLaRuta.associateWith { png(it) }
        EscritorPmtilesCorredor.escribir(local, teselas, Rectangulo(0.0, 0.0, 0.1, 0.1))
        val release = ReleaseFalsa(emptyMap())
        val c = corredores(release)
        assertNull(c.instalado(ruta))
        val plan = checkNotNull(c.planificar(ruta))
        assertTrue(!plan.fuentes.single().remota)
        assertEquals(0L, plan.bytesEstimados)
        red.hay = false
        assertTrue(runBlocking { c.construir(plan, false) { _, _ -> } } is ResultadoCorredor.Completo)
        assertTrue(release.peticiones.isEmpty())
    }

    @Test
    fun `un archivo partido en trozos se lee como uno solo`() {
        val datos = ByteArray(1000) { it.toByte() }
        val partes = listOf(datos.copyOfRange(0, 400), datos.copyOfRange(400, 700), datos.copyOfRange(700, 1000))
        val fuente = FuenteBytesPartes(partes.map { FuenteBytesMemoria(it) as FuenteBytes to it.size.toLong() })
        assertArrayEquals(datos.copyOfRange(390, 710), fuente.leer(390, 320))
        assertArrayEquals(datos.copyOfRange(0, 1000), fuente.leer(0, 1000))
        assertArrayEquals(datos.copyOfRange(990, 1000), fuente.leer(990, 50))
        assertEquals(0, fuente.leer(1000, 10).size)
    }

    @Test
    fun `las regiones con archivos partidos se piden por trozos`() {
        val remoto = relieveRemoto()
        val mitad = remoto.size / 2
        val release =
            ReleaseFalsa(
                mapOf(
                    "relieve-es-ct.pmtiles.part1" to remoto.copyOfRange(0, mitad),
                    "relieve-es-ct.pmtiles.part2" to remoto.copyOfRange(mitad, remoto.size),
                ),
            )
        val partida =
            cataluna.copy(
                archivos =
                    listOf(
                        ArchivoRegion(
                            "relieve",
                            "relieve-es-ct.pmtiles",
                            remoto.size.toLong(),
                            "x",
                            opcional = true,
                            partes =
                                listOf(
                                    ParteArchivo("relieve-es-ct.pmtiles.part1", mitad.toLong(), "a"),
                                    ParteArchivo("relieve-es-ct.pmtiles.part2", (remoto.size - mitad).toLong(), "b"),
                                ),
                        ),
                    ),
            )
        val c = corredores(release, listOf(partida))
        val plan = checkNotNull(c.planificar(ruta))
        val r = runBlocking { c.construir(plan, false) { _, _ -> } }
        assertEquals(ResultadoCorredor.Completo(plan.teselas.size, 0), r)
    }

    @Test
    fun `solo se guardan unos pocos corredores y se borran los mas antiguos`() {
        val release = ReleaseFalsa(mapOf("relieve-es-ct.pmtiles" to relieveRemoto()))
        val indice = { IndiceRegiones(emptyList(), listOf(cataluna)) }
        val c = RelieveCorredores(mapa, cache, indice, release, "https://datos.test/", red, maxCorredores = 2)
        val dir = File(cache, "corredores")
        dir.mkdirs()
        repeat(3) {
            val viejo = File(dir, "viejo$it.pmtiles")
            viejo.writeBytes(byteArrayOf(1))
            viejo.setLastModified(1_000L + it)
        }
        val plan = checkNotNull(c.planificar(ruta))
        runBlocking { c.construir(plan, false) { _, _ -> } }
        val quedan =
            dir
                .listFiles()
                .orEmpty()
                .map { it.name }
                .toSet()
        assertEquals(setOf("viejo2.pmtiles", plan.archivo.name), quedan)
    }
}
