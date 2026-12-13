package app.trombito.rallycopilot.data.repeticion.render

import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import app.trombito.rallycopilot.motor.teselas.DecodificadorImagen
import app.trombito.rallycopilot.motor.teselas.FuenteBytesArchivo
import app.trombito.rallycopilot.motor.teselas.ImagenPixeles
import app.trombito.rallycopilot.motor.teselas.LectorPmtiles
import app.trombito.rallycopilot.motor.teselas.ProveedorTeselas
import java.io.Closeable
import java.io.File

/** Decodifica PNG/JPEG con `BitmapFactory` sin premultiplicar (Terrarium guarda datos, no color). */
class DecodificadorBitmap : DecodificadorImagen {
    override fun decodificar(bytes: ByteArray): ImagenPixeles? {
        val bitmap = decodificarBitmap(bytes, premultiplicado = false) ?: return null
        val pixeles = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixeles, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        val imagen = ImagenPixeles(bitmap.width, bitmap.height, pixeles)
        bitmap.recycle()
        return imagen
    }
}

internal fun decodificarBitmap(
    bytes: ByteArray,
    premultiplicado: Boolean = true,
): Bitmap? {
    val opciones =
        BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inPremultiplied = premultiplicado
        }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opciones)
}

/** Teselas de un MBTiles (solo lectura): `tile_row` en TMS, como lo guarda `AlmacenDetalle`. */
class ProveedorMbtiles(
    archivo: File,
) : ProveedorTeselas,
    Closeable {
    private val base = SQLiteDatabase.openDatabase(archivo.path, null, SQLiteDatabase.OPEN_READONLY)

    override fun tesela(
        z: Int,
        x: Int,
        y: Int,
    ): ByteArray? =
        base
            .rawQuery(
                "SELECT tile_data FROM tiles WHERE zoom_level = ? AND tile_column = ? AND tile_row = ?",
                arrayOf(z.toString(), x.toString(), ((1 shl z) - 1 - y).toString()),
            ).use { c -> if (c.moveToFirst()) c.getBlob(0) else null }

    /** Teselas XYZ (x, y) con datos del zoom [z], sin leer los blobs. */
    fun teselasDeZoom(z: Int): List<Pair<Int, Int>> =
        base
            .rawQuery("SELECT tile_column, tile_row FROM tiles WHERE zoom_level = ?", arrayOf(z.toString()))
            .use { c ->
                val lista = ArrayList<Pair<Int, Int>>(c.count)
                while (c.moveToNext()) lista += c.getInt(0) to ((1 shl z) - 1 - c.getInt(1))
                lista
            }

    override fun close() = base.close()
}

/**
 * Qué teselas tienen detalle (zoom [ZOOM_DETALLE]) por debajo: el árbol de teselas lo usa para bajar a z18 cerca del
 * corredor aunque la cámara esté a cientos de metros (el satélite de z16 se ve borroso a esa distancia).
 */
internal class IndiceDetalle(
    private val ancestros: Set<Long>,
) {
    fun tieneDetalle(
        z: Int,
        x: Int,
        y: Int,
    ): Boolean = claveTesela(z, x, y) in ancestros

    companion object {
        const val ZOOM_DETALLE = 18
        const val ZOOM_DETALLE_MAX = 19
        private const val ZOOM_MIN = 10
        val VACIO = IndiceDetalle(emptySet())

        /** Índice de las teselas (x, y) del zoom [zoom] (por defecto [ZOOM_DETALLE]) y de todas sus ancestras. */
        fun de(
            teselas: List<Pair<Int, Int>>,
            zoom: Int = ZOOM_DETALLE,
        ): IndiceDetalle = IndiceDetalle(ancestrosDe(teselas, zoom))

        /** Une índices: una tesela tiene detalle si lo tiene en cualquiera. */
        fun unir(indices: List<IndiceDetalle>): IndiceDetalle =
            IndiceDetalle(indices.flatMapTo(HashSet()) { it.ancestros })

        private fun ancestrosDe(
            teselas: List<Pair<Int, Int>>,
            zoom: Int,
        ): Set<Long> {
            val claves = HashSet<Long>()
            for ((x, y) in teselas) {
                for (z in ZOOM_MIN until zoom) {
                    val k = zoom - z
                    claves += claveTesela(z, x shr k, y shr k)
                }
            }
            return claves
        }
    }
}

/** Varios orígenes de teselas en orden de preferencia: el primero que tenga la tesela gana. */
class ProveedorConjunto(
    private val proveedores: List<ProveedorTeselas>,
    private val cierres: List<Closeable> = emptyList(),
) : ProveedorTeselas,
    Closeable {
    /** Índice de las teselas z18 de los MBTiles del conjunto. */
    internal fun indiceDetalle(): IndiceDetalle {
        val mbtiles = proveedores.filterIsInstance<ProveedorMbtiles>()
        val indices =
            listOf(IndiceDetalle.ZOOM_DETALLE, IndiceDetalle.ZOOM_DETALLE_MAX).mapNotNull { z ->
                mbtiles.flatMap { it.teselasDeZoom(z) }.takeIf { it.isNotEmpty() }?.let { IndiceDetalle.de(it, z) }
            }
        return if (indices.isEmpty()) IndiceDetalle.VACIO else IndiceDetalle.unir(indices)
    }

    override fun tesela(
        z: Int,
        x: Int,
        y: Int,
    ): ByteArray? {
        for (p in proveedores) p.tesela(z, x, y)?.let { return it }
        return null
    }

    override fun close() = cierres.forEach { runCatching { it.close() } }.let { }

    companion object {
        /**
         * Satélite que la app descarga en `filesDir/mapa/` (paquetes PNOA z16/z17 en PMTiles y el detalle z18–19 en
         * MBTiles) más, si existen, los MBTiles extra de [extras] (solo para pruebas). Mejor resolución primero.
         */
        fun satelite(
            carpetaMapa: File,
            extras: List<File> = emptyList(),
        ): ProveedorConjunto {
            val proveedores = ArrayList<ProveedorTeselas>()
            val cierres = ArrayList<Closeable>()
            extras.filter { it.isFile }.forEach {
                ProveedorMbtiles(it).also { p ->
                    proveedores += p
                    cierres += p
                }
            }
            File(carpetaMapa, "satelite-detalle.mbtiles").takeIf { it.isFile }?.let {
                ProveedorMbtiles(it).also { p ->
                    proveedores += p
                    cierres += p
                }
            }
            for (nombre in listOf("pnoa-mallorca-z17.pmtiles", "pnoa-mallorca-z16.pmtiles")) {
                File(carpetaMapa, nombre).takeIf { it.isFile }?.let {
                    val fuente = FuenteBytesArchivo.abrir(it)
                    proveedores += LectorPmtiles(fuente).descomprimido()
                    cierres += fuente
                }
            }
            return ProveedorConjunto(proveedores, cierres)
        }
    }
}
