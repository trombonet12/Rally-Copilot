package app.trombito.rallycopilot.domain.perfil

import kotlinx.coroutines.flow.Flow
import java.time.ZoneId

/** Cálculo del perfil de conducción (resumen y medallas) a partir de la temporada del piloto. */
interface CalculoMedallas {
    /** Emite al empezar y cada vez que cambia la [temporada], el estilo o los recorridos. */
    fun observar(
        temporada: Flow<TemporadaPiloto>,
        zona: () -> ZoneId = ZoneId::systemDefault,
    ): Flow<ConduccionPerfil>
}
