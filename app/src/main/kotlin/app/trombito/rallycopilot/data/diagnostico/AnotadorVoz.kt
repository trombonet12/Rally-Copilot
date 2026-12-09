package app.trombito.rallycopilot.data.diagnostico

import app.trombito.rallycopilot.domain.ajustes.AjustesConduccion
import app.trombito.rallycopilot.domain.diagnostico.RegistroDiagnostico
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Anota en el registro los canales de voz activos ([ajustesVoz] da los ajustes vigentes; `null` si no se pueden
 * leer), el volumen y la voz elegida: sin eso no se distingue un copiloto callado por ajuste de uno que falla.
 */
internal class AnotadorVoz(
    private val registro: RegistroDiagnostico,
    private val alcance: CoroutineScope,
    private val ajustesVoz: suspend () -> AjustesConduccion?,
) {
    /** Anota los canales de voz activos (o `ninguno`: silencio por ajuste), el volumen y la voz elegida. */
    fun anotar() {
        alcance.launch {
            val ajustes = ajustesVoz()
            if (ajustes == null) {
                registro.aviso(ETIQUETA_DIAGNOSTICO, "navegacion voz ajustes no disponibles")
            } else {
                val modo = ajustes.modoCopiloto
                val canales = modo.codigo().ifEmpty { "ninguno" }
                registro.info(
                    ETIQUETA_DIAGNOSTICO,
                    "navegacion voz canales=$canales silencio=${modo.silencio} " +
                        "volumen=${ajustes.volumenVoz} voz=${ajustes.voz?.name ?: "por_defecto"} " +
                        "avisos_apagados=${avisosApagados(ajustes).ifEmpty { "ninguno" }}",
                )
            }
        }
    }

    /** Familias de avisos apagadas en los ajustes (silencio voluntario aunque el canal Alertas esté activo). */
    private fun avisosApagados(ajustes: AjustesConduccion): String =
        listOf(
            "radares" to ajustes.avisarRadares,
            "incidencias" to ajustes.avisarIncidencias,
            "velocidad" to ajustes.avisarVelocidad,
            "puentes" to ajustes.avisarPuentes,
            "resaltos" to ajustes.avisarResaltos,
            "rasantes" to ajustes.avisarRasantes,
            "rotondas" to ajustes.avisarRotondas,
            "salidas" to ajustes.avisarSalidasAutopista,
        ).filterNot { it.second }.joinToString(",") { it.first }
}

/** Etiqueta de las anotaciones de diagnóstico de la navegación y la voz. */
internal const val ETIQUETA_DIAGNOSTICO = "Diagnostico"
