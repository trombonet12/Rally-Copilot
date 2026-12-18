package app.trombito.rallycopilot.motor.voz

import app.trombito.rallycopilot.motor.notas.ElementoHoja
import app.trombito.rallycopilot.motor.notas.GruposAvisos
import app.trombito.rallycopilot.motor.notas.HojaNotas
import app.trombito.rallycopilot.motor.notas.NivelAnticipacion
import app.trombito.rallycopilot.motor.notas.NotaVisible
import kotlin.math.max

/**
 * Una [frase] de la hoja lista para cantar. [entradaM] es el inicio (m) de la última nota que canta: hasta llegar ahí
 * la siguiente llamada espera (ver [LlamadasNotas.de]). El que canta guarda el [entradaM] de la última llamada dicha.
 */
data class LlamadaNota(
    val frase: Frase,
    val entradaM: Double,
)

/**
 * Dónde está el coche y qué se cantó ya. [ultimaCantadaHastaM] es el [LlamadaNota.entradaM] de la última llamada
 * cantada (`null` si aún no se cantó ninguna). [vMs] y [nivel] (la velocidad y el nivel de anticipación en uso)
 * dan el [margenEsperaM]: la distancia dentro de la cual una llamada ya no espera a la entrada.
 */
data class EstadoLlamadas(
    val posicionM: Double,
    val simplificada: Boolean,
    val ultimaCantadaHastaM: Double? = null,
    val vMs: Double = 0.0,
    val nivel: NivelAnticipacion = NivelAnticipacion.NORMAL,
    /** `true` si la hoja es de una ruta guiada: decide el canal del aviso «rotonda» con salida ([CanalesHoja]). */
    val guiada: Boolean = false,
) {
    /** `max(80 m, v · T_nivel)`: a más velocidad, antes se canta la siguiente llamada. */
    val margenEsperaM: Double get() = max(LlamadasNotas.MARGEN_ESPERA_M, vMs.coerceAtLeast(0.0) * nivel.segundos)
}

/**
 * Llamadas del copiloto: las curvas encadenadas («izquierda tres y derecha cuatro») se cantan en una sola frase y la
 * siguiente no se canta hasta entrar en la última curva de la anterior. Lógica pura: el estado (la entrada de la
 * última llamada cantada) lo pasa quien llama.
 */
object LlamadasNotas {
    /** Notas que caben en una llamada; una cadena más larga se parte en llamadas de este tamaño. */
    const val MAX_NOTAS_POR_LLAMADA = 3

    /** Palabras que caben en una llamada (aprox.); si se pasa, se corta antes aunque no se llegue a 3 notas. */
    const val MAX_PALABRAS_POR_LLAMADA = 12

    /** Margen mínimo (m): dentro de esta distancia una llamada ya no espera (el doble de la anticipación mínima). */
    const val MARGEN_ESPERA_M = 80.0

    /** Conectores que no pueden ser lo último que se dice (minúsculas). */
    private val CONECTORES_COLGANTES = setOf("y", "e", "luego", "entonces", "después", "despues")

    /**
     * Salvaguarda antes de hablar: quita del final de [texto] los conectores colgantes («y», «e», «luego»…) y las
     * comas, repetidamente («… tres, y luego» → «… tres»). Una llamada que terminara en « y» solo valdría si la
     * siguiente suena justo detrás; si esa se descarta (llega tarde, el modo la calla) la voz acabaría en «y» y se
     * quedaría callada. Solo cuenta la palabra entera: «yeso» o «treinta y cuatro» no se tocan.
     */
    fun sinConectorColgante(texto: String): String {
        var actual = texto.trimEnd { it in SEPARADORES_FINALES }
        while (true) {
            val palabra = actual.substringAfterLast(' ')
            if (palabra.lowercase() !in CONECTORES_COLGANTES) return actual
            actual = actual.dropLast(palabra.length).trimEnd { it in SEPARADORES_FINALES }
        }
    }

    private const val SEPARADORES_FINALES = " ,;:"

    /**
     * Llamadas que ya se pueden cantar entre las [visibles] de [hoja] según el [estado].
     *
     * - Cadena: notas consecutivas de la hoja con [app.trombito.rallycopilot.motor.notas.Nota.unidaConSiguiente]
     *   forman una llamada de como mucho [MAX_NOTAS_POR_LLAMADA] notas y [MAX_PALABRAS_POR_LLAMADA] palabras; una
     *   cadena más larga se parte desde su primera nota (la 4.ª abre la siguiente llamada), también si la ventana de
     *   [visibles] empieza a mitad de cadena. Una llamada cortada NO termina en « y»: la
     *   continuación es otra llamada que puede esperar, llegar tarde o descartarse. Un aviso suelto en medio también
     *   corta la cadena. El texto une las frases de cada nota con « y » (una nota idéntica a la anterior no se repite)
     *   y la distancia final; [sinConectorColgante] sigue siendo la salvaguarda al hablar.
     * - Con [EstadoLlamadas.simplificada] (y siempre con la casi recta, ver [CandidatasNotas.esCasiRecta]) las notas
     *   que no se cantan cortan la cadena: la nota cantada anterior da la distancia hasta la siguiente nota que sí se
     *   canta (nunca una «y» por encima de una curva callada ni la distancia hasta ella). Si queda una sola, es una
     *   nota normal.
     * - Id de la llamada = [idDe] de su primera nota; [Frase.cubre] = las de todas (vacío si es una sola).
     * - Se canta cuando su primera nota está activa.
     * - Espera: si hay [EstadoLlamadas.ultimaCantadaHastaM] y la posición aún no ha llegado, una llamada no sale
     *   mientras su primera nota quede a más de [EstadoLlamadas.margenEsperaM] m. Un aviso suelto no espera, pero
     *   tampoco se canta antes que una nota anterior que sí espera: se para en la primera visible que espera.
     */
    fun de(
        hoja: HojaNotas,
        visibles: List<NotaVisible>,
        estado: EstadoLlamadas,
        idDe: (ElementoHoja) -> String = { "nota-${it.posicionM}" },
    ): List<LlamadaNota> {
        val activas = visibles.filter { it.activa }.map { it.elemento }
        val bloqueo = activas.indexOfFirst { espera(it, estado) && bloquea(hoja, it, estado) }
        return (if (bloqueo < 0) activas else activas.take(bloqueo))
            .filterNot { espera(it, estado) }
            .mapNotNull { elemento ->
                llamadaDe(hoja.elementos, elemento, estado.simplificada)?.let {
                    llamada(it, elemento, estado.guiada, idDe)
                }
            }
    }

    /** `true` si [elemento] es una nota que aún no puede cantarse porque no se ha entrado en la curva anterior. */
    private fun espera(
        elemento: ElementoHoja,
        estado: EstadoLlamadas,
    ): Boolean {
        val hasta = estado.ultimaCantadaHastaM
        return elemento is ElementoHoja.DeNota &&
            hasta != null &&
            estado.posicionM < hasta &&
            elemento.posicionM - estado.posicionM > estado.margenEsperaM
    }

    /** La nota que espera bloquea lo que viene detrás si abre una llamada nueva (no una ya cantada). */
    private fun bloquea(
        hoja: HojaNotas,
        elemento: ElementoHoja,
        estado: EstadoLlamadas,
    ): Boolean =
        elemento.posicionM > (estado.ultimaCantadaHastaM ?: Double.MAX_VALUE) &&
            llamadaDe(hoja.elementos, elemento, estado.simplificada) != null

    private fun llamada(
        grupo: GrupoLlamada,
        primero: ElementoHoja,
        guiada: Boolean,
        idDe: (ElementoHoja) -> String,
    ): LlamadaNota {
        val ids = grupo.elementos.map(idDe)
        val frase =
            Frase(
                id = ids.first(),
                texto = grupo.texto,
                tipo = TipoFrase.NOTA,
                puntoM = primero.posicionM,
                cubre = if (ids.size > 1) ids else emptyList(),
                canalPropio = canalPropioDe(grupo, guiada),
            )
        return LlamadaNota(frase, grupo.elementos.last().posicionM)
    }

    /**
     * Un aviso suelto (puente, semáforo, resalto…) es de carretera: habla por Alertas aunque sea de la hoja; la salida
     * de una rotonda guiada, por Ruta ([CanalesHoja.canalDe]). Sin canal propio (`null`) habla por el de su tipo
     * (Notas).
     */
    private fun canalPropioDe(
        grupo: GrupoLlamada,
        guiada: Boolean,
    ): CanalVoz? {
        val avisos = grupo.elementos.filterIsInstance<ElementoHoja.DeAviso>()
        if (avisos.isEmpty() || avisos.size != grupo.elementos.size) return null
        return CanalesHoja.canalDe(avisos.first().aviso, guiada).takeIf { it != CanalVoz.NOTAS }
    }

    /** El grupo que abre [elemento], o `null` si no abre ninguno (es de otra llamada o no se canta). */
    private fun llamadaDe(
        elementos: List<ElementoHoja>,
        elemento: ElementoHoja,
        simplificada: Boolean,
    ): GrupoLlamada? =
        when {
            !CandidatasNotas.seCanta(elemento, simplificada) -> null
            elemento is ElementoHoja.DeAviso -> llamadaDeAviso(elementos, elemento)
            elemento is ElementoHoja.DeNota -> CadenasNotas.grupoDe(elementos, elemento, simplificada)
            else -> null
        }

    /**
     * El aviso suelto, o su grupo si es el primero de avisos del mismo tipo muy seguidos ([GruposAvisos]); los demás
     * avisos del grupo no abren llamada (los canta el primero).
     */
    private fun llamadaDeAviso(
        elementos: List<ElementoHoja>,
        aviso: ElementoHoja.DeAviso,
    ): GrupoLlamada? {
        val grupo = GruposAvisos.deAviso(elementos, aviso)
        return when {
            grupo == null -> GrupoLlamada(listOf(aviso), aviso.frase)
            grupo.primero == aviso -> GrupoLlamada(grupo.avisos, CandidatasNotas.fraseGrupo(grupo))
            else -> null
        }
    }
}
