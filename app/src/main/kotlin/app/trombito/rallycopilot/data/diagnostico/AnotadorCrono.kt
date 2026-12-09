package app.trombito.rallycopilot.data.diagnostico

import app.trombito.rallycopilot.domain.diagnostico.RegistroDiagnostico
import app.trombito.rallycopilot.domain.tramos.CronoEnCurso
import app.trombito.rallycopilot.domain.tramos.ResultadoCrono
import app.trombito.rallycopilot.domain.tramos.TramoCronometrado
import java.util.Locale

/**
 * Anota en el registro los cambios del cronómetro (tramo iniciado, sectores, tramo y subtramos completados).
 *
 * El inicio y el fin de tramo llevan `id`, `tipo` (via, viaje o seccion) y `largo_m`, sin coordenadas ni nombre, para
 * poder vincularlos. La clave es `largo_m` y no `longitud_m`: `FiltroRegistro` descarta como posible coordenada toda
 * línea con `longitud…=<número>`.
 */
class AnotadorCrono(
    private val registro: RegistroDiagnostico,
) {
    fun anotar(
        antes: CronoEnCurso?,
        ahora: CronoEnCurso?,
    ) {
        if (ahora == null) return
        anotarInicio(antes, ahora)
        anotarMarca(antes, ahora)
        anotarResultado(antes, ahora)
        anotarSubtramo(antes, ahora)
    }

    private fun anotarInicio(
        antes: CronoEnCurso?,
        ahora: CronoEnCurso,
    ) {
        val tramo = ahora.tramo ?: return
        if (tramo.id != antes?.tramo?.id) {
            registro.info(ETIQUETA, "tramo iniciado ${datos(tramo)}")
        }
    }

    private fun anotarMarca(
        antes: CronoEnCurso?,
        ahora: CronoEnCurso,
    ) {
        val marca = ahora.ultimaMarca ?: return
        if (marca == antes?.ultimaMarca) return
        registro.info(
            ETIQUETA,
            "tramo ${marca.tipo.name.lowercase(Locale.ROOT)} n=${marca.numero} tiempo_ms=${marca.tiempoMs} " +
                "delta_acumulado_ms=${marca.deltaAcumuladoMs ?: "n/d"}",
        )
    }

    private fun anotarResultado(
        antes: CronoEnCurso?,
        ahora: CronoEnCurso,
    ) {
        val resultado = ahora.resultado ?: return
        // Al guardarse la pasada se republica el mismo resultado con `tramoId` y `pasadaId`: no es otro completado.
        val previo = antes?.resultado
        if (previo != null && resultado.sinIds() == previo.sinIds()) return
        val datos = ahora.tramo?.let(::datos) ?: "id=${resultado.tramoId ?: "n/d"} tipo=n/d largo_m=n/d"
        registro.info(
            ETIQUETA,
            "tramo completado $datos tiempo_ms=${resultado.totalMs} " +
                "delta_ms=${resultado.deltaMs ?: "n/d"} nuevo_mejor=${resultado.nuevoMejor}",
        )
    }

    private fun anotarSubtramo(
        antes: CronoEnCurso?,
        ahora: CronoEnCurso,
    ) {
        val subtramo = ahora.ultimoSubtramo ?: return
        if (subtramo == antes?.ultimoSubtramo) return
        val delta = subtramo.mejorMs?.let { subtramo.tiempoMs - it }
        registro.info(
            ETIQUETA,
            "subtramo completado largo_m=${subtramo.longitudM.toLong()} tiempo_ms=${subtramo.tiempoMs} " +
                "delta_ms=${delta ?: "n/d"}",
        )
    }

    private fun datos(tramo: TramoCronometrado): String {
        val tipo = tramo.clase?.name?.lowercase(Locale.ROOT) ?: "n/d"
        return "id=${tramo.id} tipo=$tipo largo_m=${tramo.longitudM.toLong()}"
    }

    private fun ResultadoCrono.sinIds() = copy(tramoId = null, pasadaId = null)

    private companion object {
        const val ETIQUETA = "Diagnostico"
    }
}
