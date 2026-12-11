package app.trombito.rallycopilot.domain.repeticion

import app.trombito.rallycopilot.motor.repeticion.ZonaPrivada
import kotlinx.coroutines.flow.Flow

/** Radio mínimo, máximo y por defecto (m) de una zona privada. */
const val RADIO_ZONA_MIN_M = 200
const val RADIO_ZONA_MAX_M = 1_000
const val RADIO_ZONA_DEFECTO_M = 300

/**
 * Una zona privada guardada solo en el móvil: círculo de [radioM] metros alrededor de ([lat], [lon]) que no sale en
 * ningún vídeo de repetición. [semilla] fija el desfase secreto del centro (ver [aMotor]); se sortea una vez al crear
 * la zona y no se enseña.
 */
data class ZonaPrivadaGuardada(
    val id: String,
    val nombre: String,
    val lat: Double,
    val lon: Double,
    val radioM: Int = RADIO_ZONA_DEFECTO_M,
    val semilla: Long = 0L,
) {
    init {
        require(id.isNotBlank()) { "La zona privada necesita un id" }
        require(lat in -LATITUD_MAX..LATITUD_MAX) { "Latitud fuera de rango" }
        require(lon in -LONGITUD_MAX..LONGITUD_MAX) { "Longitud fuera de rango" }
        require(radioM in RADIO_ZONA_MIN_M..RADIO_ZONA_MAX_M) { "Radio fuera de $RADIO_ZONA_MIN_M..$RADIO_ZONA_MAX_M" }
    }

    /** La zona tal como la usa el motor: con el desfase secreto determinado por [semilla]. */
    fun aMotor(): ZonaPrivada = ZonaPrivada(lat, lon, radioM.toDouble()).conDesfaseSecreto(semilla)

    private companion object {
        const val LATITUD_MAX = 90.0
        const val LONGITUD_MAX = 180.0
    }
}

/** Las zonas privadas del usuario: persistencia local, sin Room y sin salir del móvil. */
interface RepositorioZonasPrivadas {
    val zonas: Flow<List<ZonaPrivadaGuardada>>

    /** Añade la zona, o sustituye la que tenga el mismo id. */
    suspend fun guardar(zona: ZonaPrivadaGuardada)

    suspend fun borrar(id: String)
}
