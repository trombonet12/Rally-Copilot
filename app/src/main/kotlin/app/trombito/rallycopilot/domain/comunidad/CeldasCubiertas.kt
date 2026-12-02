package app.trombito.rallycopilot.domain.comunidad

/**
 * Qué tramos de la rejilla cubre un tramo guardado o un viaje. Lo implementa la capa de datos (la rejilla y las
 * pasadas por celda viven allí); la interfaz solo necesita los ids de celda para pedir su clasificación al grupo.
 */
interface CeldasCubiertas {
    /**
     * Ids de las celdas que cubre el tramo guardado [tramoId] (un tramo de vía las recorre entero). Lista vacía si no
     * coincide con ninguna; null si la rejilla no está descargada.
     */
    suspend fun deTramo(tramoId: String): List<String>?

    /**
     * Ids de las celdas que el viaje [recorridoId] recorrió de principio a fin (las que tienen pasada propia). Lista
     * vacía si no recorrió ninguna; null si la rejilla no está descargada.
     */
    suspend fun deViaje(recorridoId: Long): List<String>?
}
