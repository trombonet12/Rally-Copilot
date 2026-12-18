package app.trombito.rallycopilot.data.repeticion.corredor

import app.trombito.rallycopilot.motor.precarga.Rectangulo
import app.trombito.rallycopilot.motor.precarga.Tesela
import app.trombito.rallycopilot.motor.teselas.FuenteBytesArchivo
import app.trombito.rallycopilot.motor.teselas.LectorPmtiles
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class EscritorPmtilesCorredorTest {
    @get:Rule
    val carpeta = TemporaryFolder()

    @Test
    fun `el archivo escrito se lee con el lector de PMTiles y declara sus zooms`() {
        val z13 =
            (0 until 40).associate { i ->
                Tesela(13, 4_000 + i % 7, 3_000 + i / 7) to ByteArray(10 + i) { b -> (i + b).toByte() }
            }
        val teselas = z13 + (Tesela(9, 250, 190) to byteArrayOf(9, 9, 9))
        val f = carpeta.newFile("c.pmtiles")
        EscritorPmtilesCorredor.escribir(f, teselas, Rectangulo(2.5, 41.5, 3.0, 42.0))
        FuenteBytesArchivo.abrir(f).use { fuente ->
            val lector = LectorPmtiles(fuente)
            val cabecera = lector.cabecera()
            assertEquals(9, cabecera.zoomMin)
            assertEquals(13, cabecera.zoomMax)
            assertEquals(2.5, cabecera.minLon, 1e-6)
            assertEquals(42.0, cabecera.maxLat, 1e-6)
            teselas.forEach { (t, bytes) -> assertArrayEquals(bytes, lector.teselaDescomprimida(t.z, t.x, t.y)) }
            assertNull(lector.teselaDescomprimida(13, 1, 1))
        }
        assertFalse(java.io.File(f.path + ".tmp").exists())
    }

    @Test(expected = IllegalArgumentException::class)
    fun `sin teselas no escribe nada`() {
        EscritorPmtilesCorredor.escribir(carpeta.newFile("v.pmtiles"), emptyMap(), Rectangulo(0.0, 0.0, 1.0, 1.0))
    }
}
