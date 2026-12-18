package app.trombito.rallycopilot.ui.ajustes

import app.trombito.rallycopilot.domain.repeticion.RADIO_ZONA_DEFECTO_M
import app.trombito.rallycopilot.domain.repeticion.RADIO_ZONA_MAX_M
import app.trombito.rallycopilot.domain.repeticion.RADIO_ZONA_MIN_M
import app.trombito.rallycopilot.domain.repeticion.ZonaPrivadaGuardada
import java.util.UUID

/** Id de la zona creada desde la sugerencia «Casa»; con él la sugerencia deja de ofrecerse. */
const val ID_ZONA_CASA = "sugerida-casa"

/** Id de la zona creada desde la sugerencia «Trabajo». */
const val ID_ZONA_TRABAJO = "sugerida-trabajo"

/** Lo que hay escrito en el formulario de una zona; [id] es null si es nueva. */
data class BorradorZona(
    val id: String? = null,
    val nombre: String = "",
    val latitud: String = "",
    val longitud: String = "",
    val radioM: Int = RADIO_ZONA_DEFECTO_M,
)

/** Por qué no se puede guardar el borrador. */
enum class ErrorZona {
    NOMBRE,
    COORDENADAS,
}

/** Resultado de validar un [BorradorZona]. */
sealed interface ResultadoZona {
    data class Valida(
        val zona: ZonaPrivadaGuardada,
    ) : ResultadoZona

    data class Invalida(
        val error: ErrorZona,
    ) : ResultadoZona
}

/**
 * Valida el [borrador] y arma la zona: nombre no vacío, coordenadas decimales (con punto o coma) dentro de rango y
 * radio acotado a 200–1 000 m. Una zona nueva toma el [id] y la [semilla] dados (la semilla fija su desfase secreto);
 * una existente conserva los suyos.
 */
fun validarZona(
    borrador: BorradorZona,
    semilla: Long,
    existente: ZonaPrivadaGuardada? = null,
    id: String = UUID.randomUUID().toString(),
): ResultadoZona {
    val nombre = borrador.nombre.trim()
    val lat = decimal(borrador.latitud)
    val lon = decimal(borrador.longitud)
    return when {
        nombre.isEmpty() -> {
            ResultadoZona.Invalida(ErrorZona.NOMBRE)
        }

        lat == null || lon == null || lat !in -90.0..90.0 || lon !in -180.0..180.0 -> {
            ResultadoZona.Invalida(ErrorZona.COORDENADAS)
        }

        else -> {
            ResultadoZona.Valida(
                ZonaPrivadaGuardada(
                    id = existente?.id ?: borrador.id ?: id,
                    nombre = nombre,
                    lat = lat,
                    lon = lon,
                    radioM = borrador.radioM.coerceIn(RADIO_ZONA_MIN_M, RADIO_ZONA_MAX_M),
                    semilla = existente?.semilla ?: semilla,
                ),
            )
        }
    }
}

private fun decimal(texto: String): Double? =
    texto
        .trim()
        .replace(',', '.')
        .toDoubleOrNull()
        ?.takeIf { it.isFinite() }
