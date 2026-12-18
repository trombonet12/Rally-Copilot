package app.trombito.rallycopilot.motor.teselas

/** Origen de teselas por coordenadas `z/x/y` (un PMTiles, un MBTiles, una caché…). */
fun interface ProveedorTeselas {
    /** Bytes de la tesela tal como están almacenados, o `null` si no existe. */
    fun tesela(
        z: Int,
        x: Int,
        y: Int,
    ): ByteArray?
}
