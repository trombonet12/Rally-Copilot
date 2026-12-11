package app.trombito.rallycopilot.motor.perfil

/**
 * Lo que la vitrina saca de una lista de [EstadoMedalla]: contadores sin denominador (los trofeos no se «completan»),
 * el orden de cada estante, lo que está cerca de subir y los mejores para el estante resumen del Perfil.
 */
object VitrinaMedallas {
    /** A partir de este progreso un trofeo está «cerca» de su siguiente nivel. */
    const val CERCA_DESDE = 0.6

    private const val PUNTOS_ORO = 4
    private const val PUNTOS_PLATA = 3
    private const val PUNTOS_BRONCE = 2

    /** Trofeos conseguidos (el «13 ★»): los de carácter no cuentan. */
    fun estrellas(estados: List<EstadoMedalla>): Int = estados.count { it.conseguida && !it.medalla.esCaracter }

    /** Etiquetas de carácter conseguidas, que se cuentan aparte. */
    fun etiquetas(estados: List<EstadoMedalla>): Int = estados.count { it.conseguida && it.medalla.esCaracter }

    /** Pasa del [CERCA_DESDE] hacia su siguiente nivel o umbral, y aún le falta algo. */
    fun cerca(estado: EstadoMedalla): Boolean =
        !estado.bloqueada && estado.progreso >= CERCA_DESDE && estado.progreso < 1.0

    /**
     * El trofeo (no etiqueta) con datos que está más cerca de subir de nivel o de conseguirse, o null si ninguno ha
     * empezado a avanzar. En un empate, el primero del catálogo.
     */
    fun casi(estados: List<EstadoMedalla>): EstadoMedalla? =
        estados
            .filter { !it.medalla.esCaracter && !it.bloqueada && it.progreso > 0.0 && it.progreso < 1.0 }
            .maxByOrNull { it.progreso }

    /** Los [n] mejores trofeos conseguidos (oro, plata, bronce y luego los sin niveles), sin etiquetas de carácter. */
    fun mejores(
        estados: List<EstadoMedalla>,
        n: Int,
    ): List<EstadoMedalla> =
        estados
            .filter { it.conseguida && !it.medalla.esCaracter }
            .sortedByDescending { puntos(it) }
            .take(n)

    /**
     * Orden de un estante: primero los conseguidos (de mayor a menor nivel), luego los que van avanzando (de más a
     * menos progreso) y al final los que no se pueden evaluar. Estable: en un empate manda el orden del catálogo.
     */
    fun ordenar(estados: List<EstadoMedalla>): List<EstadoMedalla> =
        estados.sortedWith(
            compareBy<EstadoMedalla> { grupo(it) }
                .thenByDescending { if (it.conseguida) puntos(it) else 0 }
                .thenByDescending { if (it.conseguida) 0.0 else it.progreso },
        )

    private fun grupo(estado: EstadoMedalla): Int =
        when {
            estado.conseguida -> 0
            estado.bloqueada -> 2
            else -> 1
        }

    private fun puntos(estado: EstadoMedalla): Int =
        when (estado.nivel) {
            NivelMedalla.ORO -> PUNTOS_ORO
            NivelMedalla.PLATA -> PUNTOS_PLATA
            NivelMedalla.BRONCE -> PUNTOS_BRONCE
            null -> 1
        }
}
