package app.trombito.rallycopilot.motor.comunidad

/**
 * Un puesto de la clasificación de una celda: [posicion] (1 = líder), la mejor [pasada] del autor y lo que le saca
 * el líder.
 */
data class PuestoGrupo(
    val posicion: Int,
    val pasada: PasadaCompartida,
    val distanciaAlLiderMs: Long,
) {
    val autor: String get() = pasada.autor
}

/**
 * Ranking de una celda (contrato v1): de las pasadas recibidas con la misma celda y [PasadaCompartida.huella], la
 * mejor de cada autor, ordenadas por `totalMs`. Los empates (mismo tiempo) se deshacen por el día más antiguo y
 * luego por el autor, para que todos los móviles ordenen igual; las posiciones son 1..n sin saltos.
 */
object ClasificacionGrupo {
    private val ORDEN_PASADAS =
        compareBy<PasadaCompartida>({ it.totalMs }, { it.dia }, { it.autor }, { it.cuerpoCanonico() })

    /**
     * Clasificación de [pasadas], todas de la misma celda y huella.
     * @throws IllegalArgumentException si mezclan celdas o huellas (una pasada de otra huella no es comparable).
     */
    fun clasificar(pasadas: Collection<PasadaCompartida>): List<PuestoGrupo> {
        require(pasadas.map { it.celda to it.huella }.distinct().size <= 1) {
            "Las pasadas son de celdas o huellas distintas"
        }
        val mejores =
            pasadas
                .groupBy { it.autor }
                .values
                .map { propias -> propias.minWith(ORDEN_PASADAS) }
                .sortedWith(ORDEN_PASADAS)
        val lider = mejores.firstOrNull()?.totalMs ?: return emptyList()
        return mejores.mapIndexed { i, p -> PuestoGrupo(i + 1, p, p.totalMs - lider) }
    }

    /** El puesto de [autor] en la clasificación de [pasadas], o null si no tiene ninguna. */
    fun puestoDe(
        pasadas: Collection<PasadaCompartida>,
        autor: String,
    ): PuestoGrupo? = clasificar(pasadas).firstOrNull { it.autor == autor }

    /** Milisegundos que [autor] pierde respecto al líder (0 si lidera), o null si no tiene pasada. */
    fun distanciaAlLiderMs(
        pasadas: Collection<PasadaCompartida>,
        autor: String,
    ): Long? = puestoDe(pasadas, autor)?.distanciaAlLiderMs
}
