package app.trombito.rallycopilot.motor.teselas

/**
 * Lector de archivos PMTiles v3 sobre una [FuenteBytes]. Solo lee lo que hace falta: la cabecera, el directorio raíz,
 * los directorios hoja del camino y la propia tesela. Los directorios (comprimidos con gzip o sin comprimir) se guardan
 * ya decodificados en una caché LRU acotada a unos [capacidadCacheBytes] bytes (estimados). Seguro entre hilos.
 *
 * Como [ProveedorTeselas] devuelve los bytes **tal como están almacenados**; si las teselas están comprimidas, usar
 * [descomprimido].
 */
class LectorPmtiles(
    private val fuente: FuenteBytes,
    capacidadCacheBytes: Long = CAPACIDAD_CACHE_BYTES_POR_DEFECTO,
) : ProveedorTeselas {
    private val cabeceraLeida: CabeceraPmtiles by lazy { leerCabecera() }
    private val cacheDirectorios =
        CacheLru<Long, List<EntradaDirectorio>>(capacidadCacheBytes) { it.size * BYTES_POR_ENTRADA + BYTES_BASE }

    /** Cabecera del archivo (se lee una vez). */
    fun cabecera(): CabeceraPmtiles = cabeceraLeida

    /**
     * Bytes de la tesela `z/x/y` tal como están en el archivo (con la compresión de teselas de la cabecera, ninguna
     * para PNG), o `null` si el archivo no la contiene o las coordenadas no son válidas.
     */
    override fun tesela(
        z: Int,
        x: Int,
        y: Int,
    ): ByteArray? {
        if (!coordenadasValidas(z, x, y)) return null
        val cab = cabecera()
        val id = IdTesela.deZxy(z, x, y)
        val entrada = localizar(cab, directorioRaiz(cab), id, 0)
        return entrada?.let { leerExacto(cab.desplazamientoDatos + it.desplazamiento, it.largo) }
    }

    /** Proveedor que entrega las teselas ya descomprimidas (ver [teselaDescomprimida]). */
    fun descomprimido(): ProveedorTeselas = ProveedorTeselas { z, x, y -> teselaDescomprimida(z, x, y) }

    /** Como [tesela], pero descomprime si la cabecera declara gzip para las teselas. */
    fun teselaDescomprimida(
        z: Int,
        x: Int,
        y: Int,
    ): ByteArray? {
        val bytes = tesela(z, x, y) ?: return null
        return when (cabecera().compresionTesela) {
            CompresionPmtiles.GZIP -> DirectorioPmtiles.gunzip(bytes)
            CompresionPmtiles.NINGUNA -> bytes
            else -> throw PmtilesException("Compresión de teselas no soportada: ${cabecera().compresionTesela}")
        }
    }

    private tailrec fun localizar(
        cab: CabeceraPmtiles,
        directorio: List<EntradaDirectorio>,
        id: Long,
        nivel: Int,
    ): EntradaDirectorio? {
        val entrada = DirectorioPmtiles.buscar(directorio, id)
        return when {
            entrada == null -> null
            entrada.corrida > 0 -> entrada
            nivel >= PROFUNDIDAD_HOJAS_MAX -> throw PmtilesException("Demasiados niveles de directorios hoja")
            else -> localizar(cab, directorioHoja(cab, entrada), id, nivel + 1)
        }
    }

    private fun directorioRaiz(cab: CabeceraPmtiles): List<EntradaDirectorio> =
        directorio(cab, cab.desplazamientoRaiz, largoSeguro(cab.largoRaiz))

    private fun directorioHoja(
        cab: CabeceraPmtiles,
        entrada: EntradaDirectorio,
    ): List<EntradaDirectorio> = directorio(cab, cab.desplazamientoHojas + entrada.desplazamiento, entrada.largo)

    private fun directorio(
        cab: CabeceraPmtiles,
        desde: Long,
        largo: Int,
    ): List<EntradaDirectorio> =
        cacheDirectorios.obtenerO(desde) {
            val comprimido = leerExacto(desde, largo)
            DirectorioPmtiles.decodificar(DirectorioPmtiles.descomprimir(comprimido, cab.compresionInterna))
        }

    private fun leerCabecera(): CabeceraPmtiles = CabeceraPmtiles.leer(fuente.leer(0, CabeceraPmtiles.TAMANO))

    private fun leerExacto(
        desde: Long,
        largo: Int,
    ): ByteArray {
        val bytes = fuente.leer(desde, largo)
        if (bytes.size != largo) throw PmtilesException("Lectura truncada en $desde: ${bytes.size} de $largo bytes")
        return bytes
    }

    private companion object {
        /** 4 MB: unos 80 000 entradas de directorio decodificadas. */
        const val CAPACIDAD_CACHE_BYTES_POR_DEFECTO = 4L * 1024 * 1024

        /** Peso estimado de una [EntradaDirectorio] en memoria (objeto, cabecera y referencia en la lista). */
        const val BYTES_POR_ENTRADA = 48L
        const val BYTES_BASE = 64L

        /** La spec desaconseja más de un nivel de hojas; se admiten hasta tres por tolerancia. */
        const val PROFUNDIDAD_HOJAS_MAX = 3
    }
}

private fun coordenadasValidas(
    z: Int,
    x: Int,
    y: Int,
): Boolean = z in 0..IdTesela.ZOOM_MAX && x >= 0 && y >= 0 && x < (1L shl z) && y < (1L shl z)

/** Un largo de directorio que no cabe en un `Int` o pasa de [LARGO_DIRECTORIO_MAX] es un archivo corrupto. */
private fun largoSeguro(largo: Long): Int {
    exigirPmtiles(largo in 1..LARGO_DIRECTORIO_MAX) { "Largo de directorio inválido: $largo" }
    return largo.toInt()
}

/** Ningún directorio legítimo se acerca a esto (la raíz cabe en 16 KB y las hojas rondan los KB). */
private const val LARGO_DIRECTORIO_MAX = 64L * 1024 * 1024
