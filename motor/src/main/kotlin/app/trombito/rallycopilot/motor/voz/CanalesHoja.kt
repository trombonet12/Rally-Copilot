package app.trombito.rallycopilot.motor.voz

import app.trombito.rallycopilot.motor.notas.Aviso
import app.trombito.rallycopilot.motor.notas.ElementoHoja
import app.trombito.rallycopilot.motor.notas.HojaNotas
import app.trombito.rallycopilot.motor.notas.TipoAviso

/**
 * Por qué canal de voz habla cada aviso de la hoja de notas, y la hoja reducida a lo que un [ModoCopiloto] deja decir.
 *
 * - La nota de curva es del canal Notas, con su «sobre puente» y «sobre rasante» (son parte de la nota).
 * - El aviso «rotonda» de la hoja en conducción libre, o sin salida, es del canal Notas.
 * - La salida de una rotonda ([Aviso.salidaRotonda], «rotonda, tercera salida») en una ruta guiada es una indicación de
 *   navegación: canal Ruta. La hoja nunca la canta: la canta la maniobra de la ruta (una sola vez), con Ruta activo
 *   o no.
 * - Todo lo demás (stop, ceda, cruce, semáforo, resalto, puente, rasante, estrecha…) es de la carretera: canal
 *   Alertas, vaya suelto o unido a una curva («cuidado, resalto, izquierda tres»).
 */
object CanalesHoja {
    /** El canal del [aviso] de la hoja; [guiada] es `true` si la hoja es de una ruta guiada (no libre). */
    fun canalDe(
        aviso: Aviso,
        guiada: Boolean,
    ): CanalVoz =
        when {
            aviso.tipo != TipoAviso.ROTONDA -> CanalVoz.ALERTAS
            guiada && aviso.salidaRotonda != null -> CanalVoz.RUTA
            else -> CanalVoz.NOTAS
        }

    /** `true` si la hoja puede cantar el [aviso]: su canal está activo y no es el de la maniobra de ruta. */
    private fun canta(
        aviso: Aviso,
        modo: ModoCopiloto,
        guiada: Boolean,
    ): Boolean = canalDe(aviso, guiada).let { it != CanalVoz.RUTA && modo.permite(it) }

    /**
     * La [hoja] sin lo que el [modo] calla:
     * - los avisos sueltos de un canal apagado desaparecen, y la salida de una rotonda guiada siempre (la canta la
     *   maniobra);
     * - de una curva se quitan los avisos unidos de un canal apagado (con el «cuidado» que aportaban), de modo que su
     *   frase solo lleva palabras de canales activos; el «sobre puente» y el «sobre rasante» se quedan (son de la
     *   nota);
     * - con Notas apagado, los avisos unidos de una curva que el modo sí deja decir pasan a ser avisos sueltos en su
     *   punto («cuidado, resalto»), y la curva se conserva sin ellos (el planificador la calla entera).
     *
     * Sin nada que quitar devuelve la misma instancia.
     */
    fun aplicar(
        hoja: HojaNotas,
        modo: ModoCopiloto,
        guiada: Boolean,
    ): HojaNotas {
        if (hoja.elementos.none { afectado(it, modo, guiada) }) return hoja
        var sueltos = false
        val elementos =
            hoja.elementos.flatMap { elemento ->
                when (elemento) {
                    is ElementoHoja.DeAviso -> {
                        listOfNotNull(elemento.takeIf { canta(it.aviso, modo, guiada) })
                    }

                    is ElementoHoja.DeNota -> {
                        val unidos = elemento.avisosUnidos.filter { canta(it, modo, guiada) }
                        val nota = elemento.takeIf { unidos.size == it.avisosUnidos.size }
                        if (modo.activo(CanalVoz.NOTAS)) {
                            listOf(nota ?: elemento.copy(avisosUnidos = unidos))
                        } else {
                            sueltos = sueltos || unidos.isNotEmpty()
                            unidos.map { ElementoHoja.DeAviso(it) } + elemento.copy(avisosUnidos = emptyList())
                        }
                    }
                }
            }
        return HojaNotas(if (sueltos) elementos.sortedBy { it.posicionM } else elementos)
    }

    private fun afectado(
        elemento: ElementoHoja,
        modo: ModoCopiloto,
        guiada: Boolean,
    ): Boolean =
        when (elemento) {
            is ElementoHoja.DeAviso -> {
                !canta(elemento.aviso, modo, guiada)
            }

            is ElementoHoja.DeNota -> {
                elemento.avisosUnidos.any { !canta(it, modo, guiada) } ||
                    (!modo.activo(CanalVoz.NOTAS) && elemento.avisosUnidos.isNotEmpty())
            }
        }
}

/**
 * Recuerda la última hoja reducida por canales (como [HojaFiltrada]): se consulta una vez por fijación y la hoja, el
 * modo y el tipo de ruta cambian muy rara vez. Uno por consumidor; no es concurrente.
 */
class HojaPorCanales {
    private var origen: HojaNotas? = null
    private var modoUsado: ModoCopiloto? = null
    private var guiadaUsada: Boolean? = null
    private var resultado: HojaNotas? = null

    private fun esLaMisma(
        hoja: HojaNotas,
        modo: ModoCopiloto,
        guiada: Boolean,
    ): Boolean = origen === hoja && modoUsado == modo && guiadaUsada == guiada

    /** [hoja] sin lo que calla [modo] (ver [CanalesHoja.aplicar]); la misma instancia mientras nada cambie. */
    fun de(
        hoja: HojaNotas,
        modo: ModoCopiloto,
        guiada: Boolean,
    ): HojaNotas {
        val guardada = resultado
        if (guardada != null && esLaMisma(hoja, modo, guiada)) return guardada
        return CanalesHoja.aplicar(hoja, modo, guiada).also {
            origen = hoja
            modoUsado = modo
            guiadaUsada = guiada
            resultado = it
        }
    }
}
