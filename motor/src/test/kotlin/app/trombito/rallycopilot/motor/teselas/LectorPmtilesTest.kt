package app.trombito.rallycopilot.motor.teselas

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class LectorPmtilesTest {
    private fun contenido(
        z: Int,
        x: Int,
        y: Int,
    ) = "tesela $z/$x/$y".toByteArray()

    /** Las 21 teselas de z0..z2, cada una con su propio contenido, ordenadas por id. */
    private fun todasHastaZ2(): List<TeselaFixture> =
        (0 until 21)
            .map { IdTesela.aZxy(it.toLong()) }
            .map { TeselaFixture(it.z, it.x, it.y, contenido(it.z, it.x, it.y)) }

    private fun comprobarTodas(lector: LectorPmtiles) {
        for (t in 0 until 21) {
            val (z, x, y) = IdTesela.aZxy(t.toLong())
            assertArrayEquals("$z/$x/$y", contenido(z, x, y), lector.tesela(z, x, y))
        }
    }

    private fun lectorDe(bytes: ByteArray) = LectorPmtiles(FuenteBytesMemoria(bytes))

    private fun hex(texto: String) =
        ByteArray(texto.length / 2) { texto.substring(2 * it, 2 * it + 2).toInt(16).toByte() }

    @Test
    fun `lee la cabecera de 127 bytes`() {
        val bytes = EscritorPmtiles.escribir(todasHastaZ2(), metadatos = """{"encoding":"terrarium"}""")
        val c = lectorDe(bytes).cabecera()
        assertEquals(3, c.version)
        assertEquals(127L, c.desplazamientoRaiz)
        assertEquals(c.desplazamientoRaiz + c.largoRaiz, c.desplazamientoMetadatos)
        assertEquals("""{"encoding":"terrarium"}""".length.toLong(), c.largoMetadatos)
        assertEquals(c.desplazamientoMetadatos + c.largoMetadatos, c.desplazamientoHojas)
        assertEquals(0L, c.largoHojas)
        assertEquals(c.desplazamientoHojas, c.desplazamientoDatos)
        assertEquals(bytes.size.toLong(), c.desplazamientoDatos + c.largoDatos)
        assertEquals(21L, c.teselasDireccionadas)
        assertEquals(21L, c.entradasDeTesela)
        assertEquals(21L, c.contenidosDeTesela)
        assertTrue(c.agrupado)
        assertEquals(CompresionPmtiles.GZIP, c.compresionInterna)
        assertEquals(CompresionPmtiles.NINGUNA, c.compresionTesela)
        assertEquals(CabeceraPmtiles.TIPO_PNG, c.tipoTesela)
        assertEquals(0, c.zoomMin)
        assertEquals(2, c.zoomMax)
        assertEquals(2.3, c.minLon, 1e-7)
        assertEquals(39.2, c.minLat, 1e-7)
        assertEquals(3.5, c.maxLon, 1e-7)
        assertEquals(39.97, c.maxLat, 1e-7)
        assertEquals(1, c.zoomCentro)
        assertEquals(2.9, c.centroLon, 1e-7)
        assertEquals(39.6, c.centroLat, 1e-7)
    }

    @Test
    fun `recupera todas las teselas con un solo directorio raiz`() {
        comprobarTodas(lectorDe(EscritorPmtiles.escribir(todasHastaZ2())))
    }

    @Test
    fun `recupera todas las teselas con directorios sin comprimir`() {
        comprobarTodas(lectorDe(EscritorPmtiles.escribir(todasHastaZ2(), compresionInterna = 1)))
    }

    @Test
    fun `recupera todas las teselas con un nivel de directorios hoja`() {
        val bytes = EscritorPmtiles.escribir(todasHastaZ2(), nivelesHoja = 1)
        val lector = lectorDe(bytes)
        assertTrue(lector.cabecera().largoHojas > 0)
        comprobarTodas(lector)
    }

    @Test
    fun `recupera todas las teselas con dos niveles de directorios hoja`() {
        val bytes = EscritorPmtiles.escribir(todasHastaZ2(), nivelesHoja = 2, compresionInterna = 1)
        comprobarTodas(lectorDe(bytes))
    }

    @Test
    fun `tres niveles de hojas son el limite tolerado y cuatro se rechazan`() {
        val tres = lectorDe(EscritorPmtiles.escribir(todasHastaZ2(), nivelesHoja = 3))
        comprobarTodas(tres)
        val cuatro = lectorDe(EscritorPmtiles.escribir(todasHastaZ2(), nivelesHoja = 4))
        val e = assertThrows(PmtilesException::class.java) { comprobarTodas(cuatro) }
        assertTrue(e.message!!.contains("niveles"))
    }

    @Test
    fun `una tesela que no esta devuelve null, antes, entre y despues de las existentes`() {
        // ids 3, 4, 10 y 14 presentes; el resto ausente.
        val presentes = listOf(3L, 4L, 10L, 14L)
        val teselas =
            presentes.map { id ->
                val t = IdTesela.aZxy(id)
                TeselaFixture(id, 1, contenido(t.z, t.x, t.y))
            }
        for (nivel in 0..1) {
            val lector = lectorDe(EscritorPmtiles.escribir(teselas, nivelesHoja = nivel))
            for (id in 0L until 21L) {
                val (z, x, y) = IdTesela.aZxy(id)
                val esperado = if (id in presentes) contenido(z, x, y) else null
                assertArrayEquals("id $id con $nivel niveles", esperado, lector.tesela(z, x, y))
            }
        }
    }

    @Test
    fun `coordenadas fuera del archivo o invalidas devuelven null`() {
        val lector = lectorDe(EscritorPmtiles.escribir(todasHastaZ2()))
        assertNull(lector.tesela(3, 0, 0))
        assertNull(lector.tesela(2, 4, 0))
        assertNull(lector.tesela(2, 0, -1))
        assertNull(lector.tesela(-1, 0, 0))
        assertNull(lector.tesela(40, 0, 0))
    }

    @Test
    fun `una corrida sirve el mismo contenido a todos sus ids`() {
        val x = "contenido repetido".toByteArray()
        val y = "otro".toByteArray()
        val bytes = EscritorPmtiles.escribir(listOf(TeselaFixture(5, 3, x), TeselaFixture(10, 1, y)))
        val lector = lectorDe(bytes)

        fun tesela(id: Long) = IdTesela.aZxy(id).let { lector.tesela(it.z, it.x, it.y) }
        assertNull(tesela(4))
        assertArrayEquals(x, tesela(5))
        assertArrayEquals(x, tesela(6))
        assertArrayEquals(x, tesela(7))
        assertNull(tesela(8))
        assertNull(tesela(9))
        assertArrayEquals(y, tesela(10))
        assertEquals(4L, lector.cabecera().teselasDireccionadas)
        assertEquals(2L, lector.cabecera().entradasDeTesela)
    }

    @Test
    fun `contenidos identicos comparten bytes y se leen por desplazamiento explicito`() {
        val repetido = ByteArray(40) { it.toByte() }
        val otro = ByteArray(25) { (100 + it).toByte() }
        val teselas = listOf(TeselaFixture(1, 1, repetido), TeselaFixture(2, 1, otro), TeselaFixture(3, 1, repetido))
        val lector = lectorDe(EscritorPmtiles.escribir(teselas))
        assertEquals(65L, lector.cabecera().largoDatos)
        assertEquals(2L, lector.cabecera().contenidosDeTesela)
        for ((id, esperado) in listOf(1L to repetido, 2L to otro, 3L to repetido)) {
            val t = IdTesela.aZxy(id)
            assertArrayEquals(esperado, lector.tesela(t.z, t.x, t.y))
        }
    }

    @Test
    fun `los directorios se cachean y la segunda lectura solo toca la tesela`() {
        val bytes = EscritorPmtiles.escribir(todasHastaZ2(), nivelesHoja = 1)
        val lecturas = mutableListOf<Long>()
        val espia =
            object : FuenteBytes {
                private val real = FuenteBytesMemoria(bytes)

                override fun leer(
                    desde: Long,
                    largo: Int,
                ): ByteArray {
                    lecturas += desde
                    return real.leer(desde, largo)
                }
            }
        val lector = LectorPmtiles(espia)
        assertArrayEquals(contenido(2, 3, 3), lector.tesela(2, 3, 3))
        assertEquals("cabecera, raiz, hoja y tesela", 4, lecturas.size)
        lecturas.clear()
        assertArrayEquals(contenido(2, 3, 3), lector.tesela(2, 3, 3))
        assertEquals("solo la tesela", 1, lecturas.size)
        lecturas.clear()
        lector.cabecera()
        assertTrue("la cabecera no se relee", lecturas.isEmpty())
    }

    @Test
    fun `la cache de directorios es LRU y se acota`() {
        val bytes = EscritorPmtiles.escribir(todasHastaZ2(), nivelesHoja = 1)
        val real = FuenteBytesMemoria(bytes)
        var lecturas = 0
        val espia = FuenteBytes { desde, largo -> real.leer(desde, largo).also { lecturas++ } }
        val lector = LectorPmtiles(espia, capacidadCacheBytes = 1)
        val ultima = IdTesela.aZxy(20)
        lector.tesela(0, 0, 0) // cabecera, raiz, hoja de la primera mitad y tesela
        lector.tesela(ultima.z, ultima.x, ultima.y) // la hoja de la segunda mitad expulsa a las anteriores
        val antes = lecturas
        lector.tesela(0, 0, 0)
        assertTrue("con capacidad 1 hay que releer directorios", lecturas - antes > 1)
    }

    @Test
    fun `descomprime las teselas si la cabecera declara gzip`() {
        val original = "contenido que se comprime".toByteArray()
        val comprimido = EscritorPmtiles.gzip(original)
        val lector =
            lectorDe(EscritorPmtiles.escribir(listOf(TeselaFixture(0, 1, comprimido)), compresionTesela = 2))
        assertArrayEquals(comprimido, lector.tesela(0, 0, 0))
        assertArrayEquals(original, lector.teselaDescomprimida(0, 0, 0))
        assertNull(lector.teselaDescomprimida(1, 0, 0))

        val sinComprimir = lectorDe(EscritorPmtiles.escribir(listOf(TeselaFixture(0, 1, original))))
        assertArrayEquals(original, sinComprimir.teselaDescomprimida(0, 0, 0))
    }

    @Test
    fun `compresiones de teselas no soportadas se rechazan al descomprimir`() {
        val lector =
            lectorDe(EscritorPmtiles.escribir(listOf(TeselaFixture(0, 1, byteArrayOf(1))), compresionTesela = 3))
        assertArrayEquals(byteArrayOf(1), lector.tesela(0, 0, 0))
        assertThrows(PmtilesException::class.java) { lector.teselaDescomprimida(0, 0, 0) }
    }

    @Test
    fun `un numero magico incorrecto no es un PMTiles`() {
        val bytes = EscritorPmtiles.escribir(todasHastaZ2())
        bytes[0] = 'X'.code.toByte()
        assertThrows(PmtilesException::class.java) { lectorDe(bytes).cabecera() }
    }

    @Test
    fun `una version distinta de la 3 se rechaza`() {
        val bytes = EscritorPmtiles.escribir(todasHastaZ2())
        bytes[7] = 2
        val e = assertThrows(PmtilesException::class.java) { lectorDe(bytes).cabecera() }
        assertTrue(e.message!!.contains("2"))
    }

    @Test
    fun `una cabecera truncada se rechaza`() {
        val bytes = EscritorPmtiles.escribir(todasHastaZ2()).copyOf(100)
        assertThrows(PmtilesException::class.java) { lectorDe(bytes).cabecera() }
    }

    @Test
    fun `una compresion interna no soportada se rechaza al leer el directorio`() {
        val bytes = EscritorPmtiles.escribir(todasHastaZ2())
        bytes[97] = 3 // brotli
        assertThrows(PmtilesException::class.java) { lectorDe(bytes).tesela(0, 0, 0) }
    }

    @Test
    fun `un directorio gzip corrupto se rechaza`() {
        val bytes = EscritorPmtiles.escribir(todasHastaZ2())
        bytes[127] = 0 // primer byte del directorio raiz: ya no es gzip
        assertThrows(PmtilesException::class.java) { lectorDe(bytes).tesela(0, 0, 0) }
    }

    @Test
    fun `un archivo cortado en los datos se detecta en vez de devolver bytes a medias`() {
        val bytes = EscritorPmtiles.escribir(todasHastaZ2())
        val cortado = bytes.copyOf(bytes.size - 5)
        val lector = lectorDe(cortado)
        val (z, x, y) = IdTesela.aZxy(20)
        assertArrayEquals(contenido(0, 0, 0), lector.tesela(0, 0, 0))
        assertThrows(PmtilesException::class.java) { lector.tesela(z, x, y) }
    }

    @Test
    fun `un directorio con entradas invalidas se rechaza`() {
        val vacio = byteArrayOf(0)
        assertThrows(PmtilesException::class.java) { DirectorioPmtiles.decodificar(vacio) }
        assertThrows(PmtilesException::class.java) { DirectorioPmtiles.decodificar(byteArrayOf(2, 1)) }
        assertThrows(PmtilesException::class.java) {
            DirectorioPmtiles.decodificar(ByteArray(12) { 0xFF.toByte() })
        }
        // una entrada con largo 0
        assertThrows(PmtilesException::class.java) {
            DirectorioPmtiles.decodificar(byteArrayOf(1, 0, 1, 0, 1))
        }
    }

    @Test
    fun `decodifica un directorio escrito a mano con varints de varios bytes (golden de la spec)`() {
        // Calculado fuera de este codigo, byte a byte segun la spec v3 (A.1):
        //   02                      numero de entradas
        //   ac02  a09c01            deltas de id: 300 y 20000 (ids 300 y 20300)
        //   01 01                   corridas
        //   a09c01  05              largos: 20000 y 5
        //   81e497d012  00          desplazamientos: 5000000000 + 1 y «contiguo» (= anterior + largo)
        val entradas = DirectorioPmtiles.decodificar(hex("02ac02a09c010101a09c010581e497d01200"))
        assertEquals(2, entradas.size)
        assertEquals(300L, entradas[0].idTesela)
        assertEquals(1L, entradas[0].corrida)
        assertEquals(20_000, entradas[0].largo)
        assertEquals(5_000_000_000L, entradas[0].desplazamiento)
        assertEquals(20_300L, entradas[1].idTesela)
        assertEquals(5, entradas[1].largo)
        assertEquals(5_000_020_000L, entradas[1].desplazamiento)
        assertEquals(300L, DirectorioPmtiles.buscar(entradas, 300)!!.idTesela)
        assertNull(DirectorioPmtiles.buscar(entradas, 301))
        assertEquals(20_300L, DirectorioPmtiles.buscar(entradas, 20_300)!!.idTesela)
    }

    @Test
    fun `lee una cabecera escrita a mano con desplazamientos mayores de 2 elevado a 31 (golden)`() {
        val c =
            CabeceraPmtiles.leer(
                hex(
                    "504d54696c6573037f000000000000004000000000000000bf000000000000000200000000000000" +
                        "005ed0b200000000640000000000000000f2052a0100000000bca06501000000003c534c10000000" +
                        "015ed0b20000000000f902950000000001020102070d401e1bff00725d17c00e160220f0d2170a40" +
                        "81ba01007b9a17",
                ),
            )
        assertEquals(127L, c.desplazamientoRaiz)
        assertEquals(64L, c.largoRaiz)
        assertEquals(191L, c.desplazamientoMetadatos)
        assertEquals(2L, c.largoMetadatos)
        assertEquals(3_000_000_000L, c.desplazamientoHojas)
        assertEquals(100L, c.largoHojas)
        assertEquals(5_000_000_000L, c.desplazamientoDatos)
        assertEquals(6_000_000_000L, c.largoDatos)
        assertEquals(70_000_000_000L, c.teselasDireccionadas)
        assertEquals(3_000_000_001L, c.entradasDeTesela)
        assertEquals(2_500_000_000L, c.contenidosDeTesela)
        assertTrue(c.agrupado)
        assertEquals(CompresionPmtiles.GZIP, c.compresionInterna)
        assertEquals(CompresionPmtiles.NINGUNA, c.compresionTesela)
        assertEquals(CabeceraPmtiles.TIPO_PNG, c.tipoTesela)
        assertEquals(7, c.zoomMin)
        assertEquals(13, c.zoomMax)
        assertEquals(-1.5, c.minLon, 1e-7)
        assertEquals(39.2, c.minLat, 1e-7)
        assertEquals(3.5, c.maxLon, 1e-7)
        assertEquals(39.97, c.maxLat, 1e-7)
        assertEquals(10, c.zoomCentro)
        assertEquals(2.9, c.centroLon, 1e-7)
        assertEquals(39.6, c.centroLat, 1e-7)
    }

    @Test
    fun `un directorio con una cuenta de entradas absurda se rechaza sin reservar memoria`() {
        // varint 2^31 en la cuenta de entradas
        assertThrows(PmtilesException::class.java) { DirectorioPmtiles.decodificar(hex("808080808001")) }
    }

    @Test
    fun `la primera entrada no puede heredar el desplazamiento`() {
        // 1 entrada: id 0, corrida 1, largo 1, desplazamiento 0 (= heredar)
        assertThrows(PmtilesException::class.java) { DirectorioPmtiles.decodificar(hex("0100010100")) }
    }

    @Test
    fun `un largo de directorio raiz absurdo en la cabecera se rechaza`() {
        val bytes = EscritorPmtiles.escribir(todasHastaZ2())
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).putLong(16, 1L shl 40)
        assertThrows(PmtilesException::class.java) { lectorDe(bytes).tesela(0, 0, 0) }
    }

    @Test
    fun `el proveedor descomprimido entrega teselas gzip ya expandidas`() {
        val original = "relieve".toByteArray()
        val comprimido = EscritorPmtiles.gzip(original)
        val bytes = EscritorPmtiles.escribir(listOf(TeselaFixture(0, 1, comprimido)), compresionTesela = 2)
        val proveedor = lectorDe(bytes).descomprimido()
        assertArrayEquals(original, proveedor.tesela(0, 0, 0))
        assertNull(proveedor.tesela(1, 0, 0))
    }

    @Test
    fun `una compresion de teselas desconocida se rechaza igual que en los directorios`() {
        val bytes = EscritorPmtiles.escribir(listOf(TeselaFixture(0, 1, byteArrayOf(1))), compresionTesela = 0)
        assertThrows(PmtilesException::class.java) { lectorDe(bytes).teselaDescomprimida(0, 0, 0) }
    }

    @Test
    fun `un gzip truncado conserva la causa`() {
        val completo = EscritorPmtiles.gzip(ByteArray(1000) { it.toByte() })
        val mitad = completo.copyOf(completo.size / 2)
        val e = assertThrows(PmtilesException::class.java) { DirectorioPmtiles.gunzip(mitad) }
        assertNotNull(e.cause)
    }

    @Test
    fun `FuenteBytesArchivo lee por desplazamiento y largo y funciona con el lector`() {
        val bytes = EscritorPmtiles.escribir(todasHastaZ2(), nivelesHoja = 1)
        val archivo = File.createTempFile("pmtiles-test", ".pmtiles")
        try {
            archivo.writeBytes(bytes)
            FuenteBytesArchivo.abrir(archivo).use { fuente ->
                assertArrayEquals(bytes.copyOfRange(10, 30), fuente.leer(10, 20))
                assertEquals("lectura corta al final del archivo", 4, fuente.leer(bytes.size - 4L, 100).size)
                assertEquals(0, fuente.leer(bytes.size + 10L, 5).size)
                assertEquals("un largo enorme no reserva memoria", bytes.size - 10, fuente.leer(10, Int.MAX_VALUE).size)
                comprobarTodas(LectorPmtiles(fuente))
            }
        } finally {
            assertTrue(archivo.delete())
        }
    }

    @Test
    fun `FuenteBytesMemoria acota las lecturas al contenido`() {
        val fuente = FuenteBytesMemoria(byteArrayOf(1, 2, 3, 4, 5))
        assertArrayEquals(byteArrayOf(2, 3), fuente.leer(1, 2))
        assertArrayEquals(byteArrayOf(4, 5), fuente.leer(3, 10))
        assertEquals(0, fuente.leer(5, 1).size)
        assertEquals(0, fuente.leer(-1, 1).size)
        assertFalse(fuente.leer(0, 5).isEmpty())
    }

    @Test
    fun `el lector es un ProveedorTeselas`() {
        val proveedor: ProveedorTeselas = lectorDe(EscritorPmtiles.escribir(todasHastaZ2()))
        assertArrayEquals(contenido(1, 1, 0), proveedor.tesela(1, 1, 0))
    }
}
