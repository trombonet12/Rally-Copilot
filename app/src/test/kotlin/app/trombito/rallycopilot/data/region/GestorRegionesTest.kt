package app.trombito.rallycopilot.data.region

import app.trombito.rallycopilot.data.datosmapa.EntornoDatosMapa
import app.trombito.rallycopilot.data.datosmapa.PaqueteDePrueba
import app.trombito.rallycopilot.data.datosmapa.URL_ARCHIVOS_REGIONES
import app.trombito.rallycopilot.data.datosmapa.URL_REGIONES
import app.trombito.rallycopilot.motor.region.CapaRegion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.net.URL

/** Descarga, instalación, actualización y borrado de regiones contra un servidor local que imita a GitHub. */
@RunWith(RobolectricTestRunner::class)
class GestorRegionesTest {
    @get:Rule val carpeta = TemporaryFolder()

    private lateinit var entorno: EntornoDatosMapa
    private lateinit var activa: RegionActiva
    private lateinit var gestor: GestorRegiones
    private var redMedida = false
    private var cambios = 0

    private val rutaIndice = URL(URL_REGIONES).path
    private val rutaArchivos = URL(URL_ARCHIVOS_REGIONES).path

    /** Un archivo del índice: [bytes] enteros y, si va partido, sus [partes] (nombre y contenido). */
    private class Fich(
        val id: String,
        val nombre: String,
        val bytes: ByteArray,
        val opcional: Boolean = false,
        val partes: List<Pair<String, ByteArray>> = emptyList(),
    )

    private fun fich(
        id: String,
        nombre: String,
        semilla: Long,
        tamano: Int = 20_000,
        opcional: Boolean = false,
    ) = Fich(id, nombre, PaqueteDePrueba.aleatorio(semilla, tamano), opcional)

    private fun fichPartido(
        id: String,
        nombre: String,
        vararg partes: ByteArray,
    ) = Fich(
        id,
        nombre,
        partes.reduce { a, b -> a + b },
        partes = partes.mapIndexed { i, b -> "$nombre.part${i + 1}" to b },
    )

    private val vias = fich("vias", "vias-es-ib.tsv.gz", 1)
    private val mapaIb = fich("mapa", "mapa-es-ib.pmtiles", 2, 30_000)
    private val relieve = fich("relieve", "relieve-es-ib.pmtiles", 3, opcional = true)
    private val mapaBase = fich("mapa-base", "mapa-es-base.pmtiles", 4)

    @Before
    fun preparar() {
        entorno = EntornoDatosMapa(carpeta.newFolder("entorno"))
        activa = RegionActiva(entorno.mapa)
        gestor = nuevoGestor()
    }

    @After
    fun cerrar() = entorno.close()

    private fun nuevoGestor() =
        GestorRegiones(
            entorno.config,
            activa,
            CoroutineScope(Dispatchers.Unconfined),
            Dispatchers.Unconfined,
            { redMedida },
            { cambios++ },
            { AHORA },
        )

    private fun sha(bytes: ByteArray) = PaqueteDePrueba.sha256(bytes)

    private fun json(f: Fich): String {
        val partes =
            if (f.partes.isEmpty()) {
                ""
            } else {
                f.partes.joinToString(",", prefix = ""","partes":[""", postfix = "]") { (n, b) ->
                    """{"nombre":"$n","bytes":${b.size},"sha256":"${sha(b)}"}"""
                }
            }
        return """{"id":"${f.id}","nombre":"${f.nombre}","bytes":${f.bytes.size},"sha256":"${sha(f.bytes)}",""" +
            """"opcional":${f.opcional}$partes}"""
    }

    /** Publica `regiones.json` y sirve todos los archivos. [corruptos] son nombres que se sirven alterados. */
    private fun publicar(
        regiones: Map<String, List<Fich>> = mapOf("es-ib" to listOf(vias, mapaIb, relieve)),
        base: List<Fich> = listOf(mapaBase),
        corruptos: Set<String> = emptySet(),
    ) {
        fun servir(
            nombre: String,
            bytes: ByteArray,
        ) {
            val servido = if (nombre in corruptos) bytes.copyOf().also { it[0] = (it[0] + 1).toByte() } else bytes
            entorno.servidor.servir(rutaArchivos + nombre, servido)
        }
        (regiones.values.flatten() + base).forEach { f ->
            if (f.partes.isEmpty()) servir(f.nombre, f.bytes) else f.partes.forEach { (n, b) -> servir(n, b) }
        }
        val listaRegiones =
            regiones.entries.joinToString(",") { (id, archivos) ->
                """{"id":"$id","nombre":"Region $id","bbox":[1.1,38.6,4.4,40.1],""" +
                    """"archivos":[${archivos.joinToString(",") { json(it) }}]}"""
            }
        val indice =
            """{"v":1,"base":{"archivos":[${base.joinToString(",") { json(it) }}]},"regiones":[$listaRegiones]}"""
        entorno.servidor.servir(rutaIndice, indice.toByteArray())
    }

    private fun peticiones(nombre: String) = entorno.servidor.peticionesA(rutaArchivos + nombre).size

    private fun leer(nombre: String) = File(entorno.mapa, nombre).readBytes()

    private fun instalar(
        id: String = "es-ib",
        conOpcionales: Boolean = false,
        reemplazarLegado: Boolean = false,
        permitirMedida: Boolean = false,
    ) = runBlocking {
        gestor.refrescarIndice()
        gestor.instalar(id, conOpcionales, reemplazarLegado, permitirMedida)
    }

    @Test
    fun `refrescar el indice lo guarda y lista las regiones con sus tamanos`() {
        publicar()

        assertTrue(runBlocking { gestor.refrescarIndice() })

        val estado = gestor.estado.value
        assertTrue(estado.hayIndice)
        val ib = estado.disponibles.single()
        assertEquals("es-ib", ib.id)
        assertEquals((vias.bytes.size + mapaIb.bytes.size).toLong(), ib.bytesObligatorios)
        assertEquals(relieve.bytes.size.toLong(), ib.bytesOpcionales)
        assertNull(ib.instalacion)
        assertTrue(File(entorno.mapa, ManifestRegiones.NOMBRE).isFile)
        assertEquals(
            (vias.bytes.size + mapaIb.bytes.size + mapaBase.bytes.size).toLong(),
            gestor.bytesADescargar("es-ib"),
        )
    }

    @Test
    fun `un indice invalido o un corte dejan el que hubiera y anotan el error`() {
        publicar()
        runBlocking { gestor.refrescarIndice() }

        entorno.servidor.servir(rutaIndice, "no es json".toByteArray())
        assertFalse(runBlocking { gestor.refrescarIndice() })
        assertEquals(ErrorRegiones.SIN_INDICE, gestor.estado.value.error)
        assertTrue("sigue con el índice bueno", gestor.estado.value.hayIndice)

        entorno.servidor.apagar()
        assertFalse(runBlocking { gestor.refrescarIndice() })
        assertEquals(ErrorRegiones.SIN_RED, gestor.estado.value.error)
    }

    @Test
    fun `instala la region y el pack base verificados y los registra`() {
        publicar()

        val resultado = instalar()

        assertEquals(ResultadoRegiones.Instalada(opcionalesOmitidos = false), resultado)
        assertArrayEquals(vias.bytes, leer("vias-es-ib.tsv.gz"))
        assertArrayEquals(mapaIb.bytes, leer("mapa-es-ib.pmtiles"))
        assertArrayEquals(mapaBase.bytes, leer("mapa-es-base.pmtiles"))
        assertFalse("lo opcional no se baja sin pedirlo", File(entorno.mapa, "relieve-es-ib.pmtiles").exists())
        assertEquals(0, peticiones("relieve-es-ib.pmtiles"))
        assertFalse(File(entorno.mapa, ".nuevo-regiones").exists())

        val estado = gestor.estado.value
        val instalacion = checkNotNull(estado.disponibles.single().instalacion)
        assertEquals((vias.bytes.size + mapaIb.bytes.size).toLong(), instalacion.bytes)
        assertEquals(AHORA, instalacion.instaladaEn)
        assertFalse(instalacion.actualizable)
        assertFalse(instalacion.legado)
        assertTrue(instalacion.opcionalesPendientes)
        assertNotNull(estado.base)
        assertNull(estado.descarga)
        assertNull(estado.error)
        assertEquals(1, cambios)
        assertEquals(listOf("es-ib"), activa.instaladas().map { it.id })
    }

    @Test
    fun `lo que ya esta al dia no se vuelve a bajar`() {
        publicar()
        instalar()
        val antes = peticiones("vias-es-ib.tsv.gz")

        val resultado = instalar()

        assertEquals(ResultadoRegiones.Instalada(), resultado)
        assertEquals(antes, peticiones("vias-es-ib.tsv.gz"))
        assertEquals(0L, gestor.bytesADescargar("es-ib"))
    }

    @Test
    fun `un archivo corrupto falla con hash incorrecto y no instala nada`() {
        publicar(corruptos = setOf("mapa-es-ib.pmtiles"))

        val resultado = instalar()

        assertEquals(ResultadoRegiones.Fallo(ErrorRegiones.HASH_INCORRECTO), resultado)
        assertEquals(ErrorRegiones.HASH_INCORRECTO, gestor.estado.value.error)
        assertEquals("es-ib", gestor.estado.value.errorEnRegion)
        assertFalse(File(entorno.mapa, "mapa-es-ib.pmtiles").exists())
        assertFalse("nada se instala hasta tenerlo todo verificado", File(entorno.mapa, "vias-es-ib.tsv.gz").exists())
        assertTrue(activa.registro().leer().isEmpty())
        assertEquals(0, cambios)
    }

    @Test
    fun `un parcial viejo con hash malo se descarta y se reintenta desde cero`() {
        publicar()
        val parcial = File(entorno.mapa, ".nuevo-regiones/vias-es-ib.tsv.gz.part")
        parcial.parentFile!!.mkdirs()
        parcial.writeBytes(ByteArray(5_000) { 7 })

        val resultado = instalar()

        assertEquals(ResultadoRegiones.Instalada(), resultado)
        assertArrayEquals(vias.bytes, leer("vias-es-ib.tsv.gz"))
        val ranges = entorno.servidor.peticionesA(rutaArchivos + "vias-es-ib.tsv.gz").map { it.range }
        assertEquals(listOf("bytes=5000-", null), ranges)
    }

    @Test
    fun `un archivo en partes se baja parte a parte y se reensambla`() {
        val partido =
            fichPartido(
                "mapa",
                "mapa-es-ib.pmtiles",
                PaqueteDePrueba.aleatorio(11, 12_000),
                PaqueteDePrueba.aleatorio(12, 9_000),
                PaqueteDePrueba.aleatorio(13, 4_000),
            )
        publicar(regiones = mapOf("es-ib" to listOf(vias, partido)))

        val resultado = instalar()

        assertEquals(ResultadoRegiones.Instalada(), resultado)
        assertArrayEquals(partido.bytes, leer("mapa-es-ib.pmtiles"))
        assertEquals(1, peticiones("mapa-es-ib.pmtiles.part2"))
        assertFalse("las partes no quedan instaladas", File(entorno.mapa, "mapa-es-ib.pmtiles.part1").exists())
        assertEquals(
            partido.bytes.size.toLong(),
            activa
                .registro()
                .leer()
                .getValue("es-ib")
                .archivos
                .first { it.id == "mapa" }
                .bytes,
        )
    }

    @Test
    fun `una parte corrupta falla con hash incorrecto y no deja el archivo`() {
        val partido =
            fichPartido(
                "mapa",
                "mapa-es-ib.pmtiles",
                PaqueteDePrueba.aleatorio(21, 8_000),
                PaqueteDePrueba.aleatorio(22, 8_000),
            )
        publicar(regiones = mapOf("es-ib" to listOf(partido)), corruptos = setOf("mapa-es-ib.pmtiles.part2"))

        val resultado = instalar()

        assertEquals(ResultadoRegiones.Fallo(ErrorRegiones.HASH_INCORRECTO), resultado)
        assertFalse(File(entorno.mapa, "mapa-es-ib.pmtiles").exists())
    }

    @Test
    fun `lo opcional solo se baja con wifi y lo instalado se actualiza con el resto`() {
        publicar()
        redMedida = true

        val omitido = instalar(conOpcionales = true)

        assertEquals(ResultadoRegiones.Instalada(opcionalesOmitidos = true), omitido)
        assertFalse(File(entorno.mapa, "relieve-es-ib.pmtiles").exists())

        redMedida = false
        assertEquals(ResultadoRegiones.Instalada(), instalar(conOpcionales = true))
        assertArrayEquals(relieve.bytes, leer("relieve-es-ib.pmtiles"))
        assertFalse(
            gestor.estado.value.disponibles
                .single()
                .instalacion!!
                .opcionalesPendientes,
        )

        // Sale otro relieve: el índice lo marca actualizable y una actualización normal (sin pedir opcionales) lo baja.
        val nuevoRelieve = fich("relieve", "relieve-es-ib.pmtiles", 33, opcional = true)
        publicar(regiones = mapOf("es-ib" to listOf(vias, mapaIb, nuevoRelieve)))
        runBlocking { gestor.refrescarIndice() }
        assertTrue(
            gestor.estado.value.disponibles
                .single()
                .instalacion!!
                .actualizable,
        )
        redMedida = true // aunque sea con datos: lo opcional instalado se actualiza, no es un estreno
        assertEquals(ResultadoRegiones.Instalada(), instalar())
        assertArrayEquals(nuevoRelieve.bytes, leer("relieve-es-ib.pmtiles"))
    }

    @Test
    fun `los datos de Mallorca de antes son es-ib instalada y no se redescargan`() {
        entorno.mapa.mkdirs()
        File(entorno.mapa, "vias-mallorca.tsv.gz").writeBytes(ByteArray(100))
        publicar()
        runBlocking { gestor.refrescarIndice() }

        val ib =
            gestor.estado.value.disponibles
                .single()
                .instalacion!!
        assertTrue(ib.legado)
        assertEquals("anterior", ib.version)
        assertEquals(100L, ib.bytes)
        assertEquals(mapaBase.bytes.size.toLong(), gestor.bytesADescargar("es-ib"))

        assertEquals(ResultadoRegiones.Instalada(), instalar())

        assertEquals(0, peticiones("vias-es-ib.tsv.gz"))
        assertEquals(0, peticiones("mapa-es-ib.pmtiles"))
        assertArrayEquals(mapaBase.bytes, leer("mapa-es-base.pmtiles"))
        assertEquals(setOf(RegistroRegiones.ID_BASE), activa.registro().leer().keys)
        assertEquals(listOf("es-ib"), activa.instaladas().map { it.id })

        // Actualizar a propósito sí baja los archivos de la región.
        assertEquals(ResultadoRegiones.Instalada(), instalar(reemplazarLegado = true))
        assertArrayEquals(vias.bytes, leer("vias-es-ib.tsv.gz"))
        assertTrue(File(entorno.mapa, "vias-mallorca.tsv.gz").isFile)
    }

    @Test
    fun `sin espacio libre no empieza a bajar`() {
        publicar()
        entorno.bytesLibres = 1_000

        val resultado = instalar()

        assertEquals(ResultadoRegiones.Fallo(ErrorRegiones.SIN_ESPACIO), resultado)
        assertEquals(0, peticiones("vias-es-ib.tsv.gz"))
    }

    @Test
    fun `sin indice o con una region que no existe falla sin tocar nada`() {
        assertEquals(
            ResultadoRegiones.Fallo(ErrorRegiones.SIN_INDICE),
            runBlocking { gestor.instalar("es-ib") },
        )
        publicar()
        assertEquals(ResultadoRegiones.Fallo(ErrorRegiones.REGION_DESCONOCIDA), instalar("es-zz"))
    }

    @Test
    fun `borrar quita los archivos de la region y el pack base cuando no queda ninguna`() {
        val otra = fich("vias", "vias-es-an.tsv.gz", 5)
        publicar(regiones = mapOf("es-ib" to listOf(vias), "es-an" to listOf(otra)))
        instalar("es-ib")
        instalar("es-an")

        assertTrue(runBlocking { gestor.borrar("es-ib") })

        assertFalse(File(entorno.mapa, "vias-es-ib.tsv.gz").exists())
        assertTrue("el pack base sigue mientras quede otra región", File(entorno.mapa, "mapa-es-base.pmtiles").isFile)
        assertEquals(listOf("es-an"), activa.instaladas().map { it.id })

        assertTrue(runBlocking { gestor.borrar("es-an") })

        assertFalse(File(entorno.mapa, "mapa-es-base.pmtiles").exists())
        assertTrue(activa.registro().leer().isEmpty())
        assertNull(gestor.estado.value.base)
        assertFalse("no hay nada que borrar", runBlocking { gestor.borrar("es-an") })
    }

    @Test
    fun `borrar no toca los datos de Mallorca de antes`() {
        entorno.mapa.mkdirs()
        File(entorno.mapa, "vias-mallorca.tsv.gz").writeBytes(ByteArray(100))
        publicar()
        instalar(reemplazarLegado = true)

        assertTrue(runBlocking { gestor.borrar("es-ib") })

        assertTrue(File(entorno.mapa, "vias-mallorca.tsv.gz").isFile)
        assertFalse(File(entorno.mapa, "vias-es-ib.tsv.gz").exists())
        assertEquals("es-ib sigue instalada por los datos de antes", listOf("es-ib"), activa.instaladas().map { it.id })
    }

    @Test
    fun `la actualizacion automatica solo actua con wifi`() {
        publicar()
        instalar()
        val nuevaVias = fich("vias", "vias-es-ib.tsv.gz", 99)
        publicar(regiones = mapOf("es-ib" to listOf(nuevaVias, mapaIb, relieve)))

        redMedida = true
        assertTrue(runBlocking { gestor.actualizarInstaladas(automatico = true) }.isEmpty())
        assertArrayEquals(vias.bytes, leer("vias-es-ib.tsv.gz"))

        redMedida = false
        val resultados = runBlocking { gestor.actualizarInstaladas(automatico = true) }
        assertEquals(mapOf("es-ib" to ResultadoRegiones.Instalada()), resultados)
        assertArrayEquals(nuevaVias.bytes, leer("vias-es-ib.tsv.gz"))
    }

    @Test
    fun `al abrir con datos moviles solo baja el indice y con wifi pone al dia lo instalado`() {
        publicar()
        instalar()
        val nuevaVias = fich("vias", "vias-es-ib.tsv.gz", 99)
        publicar(regiones = mapOf("es-ib" to listOf(nuevaVias, mapaIb, relieve)))

        redMedida = true
        assertTrue(runBlocking { gestor.alAbrir() }.isEmpty())
        assertArrayEquals("con datos no se baja lo grande", vias.bytes, leer("vias-es-ib.tsv.gz"))
        val instalacion =
            checkNotNull(
                gestor.estado.value.disponibles
                    .single()
                    .instalacion,
            )
        assertTrue("pero el indice nuevo si", instalacion.actualizable)

        redMedida = false
        assertEquals(mapOf("es-ib" to ResultadoRegiones.Instalada()), runBlocking { gestor.alAbrir() })
        assertArrayEquals(nuevaVias.bytes, leer("vias-es-ib.tsv.gz"))
    }

    @Test
    fun `la URL del indice es la del regiones json de la release de datos y la usa el gestor`() {
        assertEquals(
            "https://github.com/trombonet12/rally-copilot-data/releases/latest/download/regiones.json",
            URL_REGIONES,
        )
        assertEquals(URL_REGIONES, entorno.config.urlRegiones)
    }

    @Test
    fun `al abrir sin indice lo baja de esa URL tanto con wifi como con datos moviles`() {
        publicar()
        listOf(false, true).forEach { medida ->
            File(entorno.mapa, ManifestRegiones.NOMBRE).delete()
            val peticionesAntes = entorno.servidor.peticionesA(rutaIndice).size
            redMedida = medida
            val nuevo = nuevoGestor()
            assertFalse(nuevo.estado.value.hayIndice)

            runBlocking { nuevo.alAbrir() }

            assertTrue("índice bajado (red medida=$medida)", nuevo.estado.value.hayIndice)
            val disponibles = nuevo.estado.value.disponibles
            assertEquals(listOf("es-ib"), disponibles.map { it.id })
            assertTrue(entorno.servidor.peticionesA(rutaIndice).size > peticionesAntes)
            assertFalse(nuevo.estado.value.buscandoIndice)
            assertNull(nuevo.estado.value.error)
        }
    }

    @Test
    fun `al abrir sin red no hay indice y queda el error de red sin seguir buscando`() {
        publicar()
        entorno.servidor.apagar()
        runBlocking { gestor.alAbrir() }
        assertFalse(gestor.estado.value.hayIndice)
        assertEquals(ErrorRegiones.SIN_RED, gestor.estado.value.error)
        assertFalse(gestor.estado.value.buscandoIndice)
    }

    @Test
    fun `el relieve pedido con el tamano a la vista se baja tambien con datos moviles`() {
        publicar()
        redMedida = true

        val resultado = instalar(conOpcionales = true, permitirMedida = true)

        assertEquals(ResultadoRegiones.Instalada(opcionalesOmitidos = false), resultado)
        assertArrayEquals(relieve.bytes, leer("relieve-es-ib.pmtiles"))
        val instalacion =
            checkNotNull(
                gestor.estado.value.disponibles
                    .single()
                    .instalacion,
            )
        assertTrue(instalacion.relieveInstalado)
        assertFalse(instalacion.opcionalesPendientes)
    }

    @Test
    fun `sin relieve instalado la region no cuenta con relieve y con el si`() {
        publicar()
        instalar()
        assertFalse(
            checkNotNull(
                gestor.estado.value.disponibles
                    .single()
                    .instalacion,
            ).relieveInstalado,
        )

        // Añadir el relieve después baja solo el relieve.
        val antes = peticiones("mapa-es-ib.pmtiles")
        assertEquals(relieve.bytes.size.toLong(), gestor.bytesADescargar("es-ib", conOpcionales = true))
        assertEquals(ResultadoRegiones.Instalada(), instalar(conOpcionales = true, permitirMedida = true))
        assertEquals(antes, peticiones("mapa-es-ib.pmtiles"))
        assertTrue(
            checkNotNull(
                gestor.estado.value.disponibles
                    .single()
                    .instalacion,
            ).relieveInstalado,
        )
    }

    @Test
    fun `quitar el relieve libera solo el relieve y se puede volver a bajar`() {
        publicar()
        instalar(conOpcionales = true)
        val cambiosAntes = cambios

        assertTrue(runBlocking { gestor.quitarOpcionales("es-ib") })

        assertFalse(File(entorno.mapa, "relieve-es-ib.pmtiles").exists())
        assertTrue("los datos siguen", File(entorno.mapa, "mapa-es-ib.pmtiles").isFile)
        assertTrue(File(entorno.mapa, "vias-es-ib.tsv.gz").isFile)
        val instalacion =
            checkNotNull(
                gestor.estado.value.disponibles
                    .single()
                    .instalacion,
            )
        assertFalse(instalacion.relieveInstalado)
        assertTrue(instalacion.opcionalesPendientes)
        assertFalse("sin relieve la región no queda actualizable", instalacion.actualizable)
        assertEquals(cambiosAntes + 1, cambios)
        assertEquals(listOf("es-ib"), activa.instaladas().map { it.id })
        assertFalse("ya no hay nada que quitar", runBlocking { gestor.quitarOpcionales("es-ib") })

        assertEquals(ResultadoRegiones.Instalada(), instalar(conOpcionales = true))
        assertArrayEquals(relieve.bytes, leer("relieve-es-ib.pmtiles"))
    }

    @Test
    fun `quitar el relieve de una region que no esta instalada no hace nada`() {
        publicar()
        runBlocking { gestor.refrescarIndice() }
        assertFalse(runBlocking { gestor.quitarOpcionales("es-ib") })
        assertFalse(runBlocking { gestor.quitarOpcionales(RegistroRegiones.ID_BASE) })
    }

    @Test
    fun `pedir el relieve de los datos de Mallorca de antes baja solo el relieve y el pack base`() {
        entorno.mapa.mkdirs()
        File(entorno.mapa, "vias-mallorca.tsv.gz").writeBytes(ByteArray(100))
        publicar()
        runBlocking { gestor.refrescarIndice() }
        assertEquals(
            (relieve.bytes.size + mapaBase.bytes.size).toLong(),
            gestor.bytesADescargar("es-ib", conOpcionales = true),
        )

        assertEquals(ResultadoRegiones.Instalada(), instalar(conOpcionales = true))

        assertEquals("los datos de antes no se redescargan", 0, peticiones("vias-es-ib.tsv.gz"))
        assertEquals(0, peticiones("mapa-es-ib.pmtiles"))
        assertArrayEquals(relieve.bytes, leer("relieve-es-ib.pmtiles"))
        assertTrue(File(entorno.mapa, "vias-mallorca.tsv.gz").isFile)
        assertTrue(
            checkNotNull(
                gestor.estado.value.disponibles
                    .single()
                    .instalacion,
            ).relieveInstalado,
        )
        assertEquals(listOf("es-ib"), activa.instaladas().map { it.id })
    }

    @Test
    fun `el relieve de Mallorca de antes cuenta como instalado y no se vuelve a ofrecer`() {
        entorno.mapa.mkdirs()
        File(entorno.mapa, "vias-mallorca.tsv.gz").writeBytes(ByteArray(100))
        File(entorno.mapa, "relieve-mallorca.pmtiles").writeBytes(ByteArray(50))
        publicar()
        runBlocking { gestor.refrescarIndice() }

        val ib =
            checkNotNull(
                gestor.estado.value.disponibles
                    .single()
                    .instalacion,
            )

        assertTrue(ib.legado)
        assertTrue(ib.relieveInstalado)
        assertFalse(ib.opcionalesPendientes)
    }

    @Test
    fun `descargarCapas baja el relieve en segundo plano con cualquier red`() {
        publicar()
        redMedida = true
        runBlocking { gestor.refrescarIndice() }

        assertTrue(gestor.descargarCapas("es-ib", conOpcionales = true))
        esperarA {
            gestor.estado.value.disponibles
                .single()
                .instalacion
                ?.relieveInstalado == true
        }

        assertArrayEquals(relieve.bytes, leer("relieve-es-ib.pmtiles"))
    }

    /** La descarga corre en segundo plano (hilos reales del servidor): se espera a que se cumpla [condicion]. */
    private fun esperarA(condicion: () -> Boolean) {
        val limite = System.nanoTime() + ESPERA_MAXIMA_NS
        while (!condicion() && System.nanoTime() < limite) Thread.sleep(PAUSA_MS)
        assertTrue("la descarga en segundo plano no terminó a tiempo", condicion())
    }

    @Test
    fun `el progreso se desglosa por capa`() {
        val totales = linkedMapOf(CapaRegion.DATOS to 300L, CapaRegion.RELIEVE to 100L)

        val a = progresoPorCapa(totales, mapOf(CapaRegion.DATOS to 300L), CapaRegion.RELIEVE, 25L)

        assertEquals(
            listOf(ProgresoCapa(CapaRegion.DATOS, 300L, 300L), ProgresoCapa(CapaRegion.RELIEVE, 25L, 100L)),
            a,
        )
        val sinEmpezar = progresoPorCapa(totales, emptyMap(), null, 0L)
        assertEquals(listOf(0L, 0L), sinEmpezar.map { it.hechos })
        assertEquals(listOf(CapaRegion.DATOS, CapaRegion.RELIEVE), sinEmpezar.map { it.capa })
    }

    private companion object {
        const val AHORA = 1_700_000_000_000L
        const val ESPERA_MAXIMA_NS = 10_000_000_000L
        const val PAUSA_MS = 20L
    }
}
