package app.trombito.rallycopilot.ui.mapa

import android.content.res.Resources
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.tramos.FantasmaEnCurso
import app.trombito.rallycopilot.domain.tramos.TipoFantasma

/** Nombre con el que se identifica a un fantasma en la tarjeta: «Récord», «Media» o el nombre corto del amigo. */
internal fun tituloDeFantasma(
    recursos: Resources,
    fantasma: FantasmaEnCurso,
): String =
    when (fantasma.tipo) {
        TipoFantasma.RECORD -> recursos.getString(R.string.fantasma_nombre_record)
        TipoFantasma.MEDIA -> recursos.getString(R.string.fantasma_nombre_media)
        TipoFantasma.AMIGO -> fantasma.amigo?.nombre.orEmpty()
    }

/** Letra dentro de la flecha: amigo = su inicial, récord = «R», media = «M». */
internal fun inicialDeFantasma(
    recursos: Resources,
    fantasma: FantasmaEnCurso,
): String =
    when (fantasma.tipo) {
        TipoFantasma.RECORD -> recursos.getString(R.string.fantasma_inicial_record)
        TipoFantasma.MEDIA -> recursos.getString(R.string.fantasma_inicial_media)
        TipoFantasma.AMIGO -> inicialDe(fantasma.amigo?.nombre.orEmpty())
    }

/**
 * Los datos de un [fantasma] con su velocidad estimada [kmh] y el [jugador] como referencia: no se pintan fijos sobre
 * la flecha, salen en su tarjeta al tocarla (ver [fichaMarcador]).
 */
internal fun rotuloDeFantasma(
    recursos: Resources,
    fantasma: FantasmaEnCurso,
    kmh: Double?,
    jugador: ReferenciaJugador?,
): RotuloMarcador {
    val distancia = metrosHastaFantasma(fantasma, jugador)
    val delta = segundosConFantasma(jugador?.deltaDe(fantasma), distancia, kmh)
    val titulo = tituloDeFantasma(recursos, fantasma)
    val datos =
        DatosMarcador(
            titulo = titulo,
            nombreVisible = if (fantasma.tipo == TipoFantasma.AMIGO) titulo else null,
            kmh = kmh,
            distanciaM = distancia,
            deltaS = delta,
            inicial = inicialDeFantasma(recursos, fantasma),
        )
    return rotuloMarcador(recursos, datos)
}
