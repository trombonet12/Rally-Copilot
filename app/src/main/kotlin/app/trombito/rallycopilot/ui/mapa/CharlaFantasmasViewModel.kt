package app.trombito.rallycopilot.ui.mapa

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.trombito.rallycopilot.domain.tramos.CronoEnCurso
import app.trombito.rallycopilot.domain.tramos.ProveedorCrono
import app.trombito.rallycopilot.domain.tramos.TipoCorte
import app.trombito.rallycopilot.domain.tramos.TipoFantasma
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.tramos.Charla
import app.trombito.rallycopilot.motor.tramos.CharlaFantasma
import app.trombito.rallycopilot.motor.tramos.QuienHabla
import app.trombito.rallycopilot.motor.tramos.SituacionCharla
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Lo que dice un fantasma ahora mismo, para su bocadillo en el mapa: de qué fantasma es ([tipo]) y el [texto]. [ancla]
 * es el último sitio donde se vio ese fantasma: el bocadillo solo la usa si el fantasma ya no está en el mapa (la meta)
 * o aún no ha salido; mientras esté, el bocadillo le sigue.
 */
data class CharlaEnMapa(
    val tipo: TipoFantasma,
    val texto: String,
    val ancla: PuntoGeo? = null,
)

/**
 * Hace «hablar» a los fantasmas del mapa: observa el cronómetro de la conducción, se lo pasa al motor
 * ([CharlaFantasma]) cada vez que cambia y expone el bocadillo vigente en [charla]. Un solo bocadillo a la vez, que se
 * retira solo al acabar su duración (el siguiente sustituye al anterior). Sin voz: es solo texto en el mapa.
 */
@HiltViewModel
class CharlaFantasmasViewModel(
    proveedor: ProveedorCrono,
    private val motor: CharlaFantasma,
) : ViewModel() {
    @Inject
    constructor(proveedor: ProveedorCrono) : this(proveedor, CharlaFantasma())

    private val _charla = MutableStateFlow<CharlaEnMapa?>(null)

    /** El bocadillo que se ve ahora; null = ninguno. */
    val charla: StateFlow<CharlaEnMapa?> = _charla.asStateFlow()

    private var previa: SituacionCharla? = null
    private val ultimas = mutableMapOf<TipoFantasma, PuntoGeo>()
    private var retirada: Job? = null

    init {
        viewModelScope.launch { proveedor.crono.collect(::alCambiarCrono) }
    }

    private fun alCambiarCrono(crono: CronoEnCurso?) {
        val situacion = crono?.let(::situacionDe)
        if (situacion == null) {
            previa = null
            ultimas.clear()
            retirarYa()
            return
        }
        if (previa?.clave != situacion.clave) ultimas.clear()
        segmentoFantasmas(crono).forEach { ultimas[it.tipo] = it.posicion.punto }
        val dicha = motor.decidir(previa, situacion)
        previa = situacion
        if (dicha != null) mostrar(dicha) else anclarPendiente()
    }

    private fun segmentoFantasmas(crono: CronoEnCurso) = crono.segmento?.fantasmas.orEmpty()

    private fun mostrar(dicha: Charla) {
        val tipo = if (dicha.quien == QuienHabla.RECORD) TipoFantasma.RECORD else TipoFantasma.MEDIA
        _charla.value = CharlaEnMapa(tipo, dicha.texto, ultimas[tipo])
        retirada?.cancel()
        // Cada bocadillo nuevo cancela la retirada del anterior, así que esta siempre es la del vigente.
        retirada =
            viewModelScope.launch {
                delay(dicha.duracionMs)
                _charla.value = null
            }
    }

    /** Un bocadillo que salió antes de que su fantasma apareciera recibe su ancla en cuanto se le ve. */
    private fun anclarPendiente() {
        val actual = _charla.value ?: return
        if (actual.ancla == null) ultimas[actual.tipo]?.let { _charla.value = actual.copy(ancla = it) }
    }

    private fun retirarYa() {
        retirada?.cancel()
        _charla.value = null
    }

    private fun situacionDe(crono: CronoEnCurso): SituacionCharla? {
        val segmento = crono.segmento ?: return null
        val resultado = crono.resultado
        return SituacionCharla(
            clave = crono.tramo?.id ?: CLAVE_SUBTRAMO,
            enMarcha = crono.enMarcha,
            tiempoMs = crono.transcurridoMs,
            recorridoM = segmento.progresoM,
            hayRecord = segmento.hayReferencia,
            hayMedia = segmento.hayReferencia && segmento.deltaMediaMs != null,
            deltaRecordMs = resultado?.deltaMs ?: segmento.deltaMs,
            deltaMediaMs = segmento.deltaMediaMs,
            sectoresCerrados = segmento.parciales.count { it.tipo == TipoCorte.SECTOR },
            meta = resultado != null,
        )
    }

    private companion object {
        const val CLAVE_SUBTRAMO = "subtramo"
    }
}
