package app.trombito.rallycopilot.motor.alertas

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.vias.LocalizadorPk
import app.trombito.rallycopilot.motor.vias.MotivoSinUbicar
import app.trombito.rallycopilot.motor.vias.UbicacionPk

/**
 * Una situación vigente del feed que se descartó por no traer coordenadas y no poder situarse por carretera y PK.
 * Sin coordenadas a propósito: solo lo que sirve para el registro de depuración.
 */
data class SituacionSinUbicar(
    val id: String,
    val carretera: String?,
    val pkKm: List<Double>,
    val motivo: MotivoSinUbicar,
)

/** Situa los registros sin coordenadas (carretera y distancia al punto de referencia) con un [LocalizadorPk]. */
internal class UbicadorSinCoordenadas(
    private val localizador: LocalizadorPk?,
) {
    sealed interface Resultado {
        class Situados(
            val puntos: List<PuntoGeo>,
        ) : Resultado

        class Fallo(
            val carretera: String?,
            val pkKm: List<Double>,
            val motivo: MotivoSinUbicar,
        ) : Resultado
    }

    /**
     * Todos los PK de todos los registros deben situarse; si uno falla (o un registro no trae carretera o PK) se
     * descarta la situación entera. Los registros con coordenadas propias no cambian nada: este ubicador solo se usa
     * cuando ninguno las trae.
     */
    fun ubicar(registros: List<RegistroDatex>): Resultado {
        val peticiones = registros.map { r -> ClasificadorDatex.carretera(r.hojas) to DetallesDatex.kilometros(r) }
        val carretera = peticiones.firstNotNullOfOrNull { it.first }
        val pks = peticiones.flatMap { it.second }
        val ubicaciones = peticiones.flatMap { (via, kms) -> ubicacionesDe(via, kms) }
        val fallo = ubicaciones.filterIsInstance<UbicacionPk.NoSituada>().firstOrNull()
        return if (fallo != null) {
            Resultado.Fallo(carretera, pks, fallo.motivo)
        } else {
            Resultado.Situados(ubicaciones.filterIsInstance<UbicacionPk.Situada>().map { it.punto }.distinct())
        }
    }

    private fun ubicacionesDe(
        via: String?,
        kms: List<Double>,
    ): List<UbicacionPk> =
        when {
            via == null -> {
                listOf(UbicacionPk.NoSituada(MotivoSinUbicar.SIN_CARRETERA))
            }

            kms.isEmpty() -> {
                listOf(UbicacionPk.NoSituada(MotivoSinUbicar.SIN_PK))
            }

            else -> {
                kms.map { situar(via, it) }
            }
        }

    private fun situar(
        carretera: String?,
        km: Double,
    ): UbicacionPk =
        localizador?.situar(carretera, km)
            ?: UbicacionPk.NoSituada(MotivoSinUbicar.SIN_LOCALIZADOR)
}
