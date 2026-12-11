package app.trombito.rallycopilot.ui.mapa

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.trombito.rallycopilot.domain.comunidad.AmigoEnCelda
import app.trombito.rallycopilot.domain.comunidad.ProveedorFantasmaAmigo
import app.trombito.rallycopilot.domain.tramos.CronoEnCurso
import app.trombito.rallycopilot.domain.tramos.FantasmaEnCurso
import app.trombito.rallycopilot.domain.tramos.ProveedorCrono
import app.trombito.rallycopilot.domain.tramos.TipoCorte
import app.trombito.rallycopilot.domain.tramos.TipoFantasma
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.tramos.Charla
import app.trombito.rallycopilot.motor.tramos.CharlaFantasma
import app.trombito.rallycopilot.motor.tramos.MotivoCharla
import app.trombito.rallycopilot.motor.tramos.QuienHabla
import app.trombito.rallycopilot.motor.tramos.SituacionCharla
import app.trombito.rallycopilot.motor.tramos.duracionCharlaMs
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
 * o aún no ha salido; mientras esté, el bocadillo le sigue. [color] es el del miembro si habla un amigo (borde del
 * bocadillo) y [autor] quién es ese amigo (con varios miembros del grupo en el mapa, solo habla el suyo; null = todos
 * los del [tipo]).
 *
 * En el modo caos ([coro] no vacío, con el [texto] vacío) no hay un solo bocadillo sino uno por fantasma: ver [deCaos].
 */
data class CharlaEnMapa(
    val tipo: TipoFantasma,
    val texto: String,
    val ancla: PuntoGeo? = null,
    val color: Int? = null,
    val autor: String? = null,
    val coro: List<ParlaCaos> = emptyList(),
) {
    /** El bocadillo único de siempre; null si esto es solo el coro del modo caos. */
    val principal: CharlaEnMapa? get() = if (texto.isEmpty()) null else this

    /** Si este bocadillo único lo dice [fantasma]: es de su tipo y, si se sabe quién habla, de su autor. */
    fun esDe(fantasma: FantasmaEnCurso): Boolean =
        tipo == fantasma.tipo && (autor == null || autor == fantasma.amigo?.autor)

    companion object {
        /** El coro de los fantasmas del caos: cada [ParlaCaos] sale en el fantasma de su número. */
        fun deCaos(coro: List<ParlaCaos>): CharlaEnMapa? =
            if (coro.isEmpty()) null else CharlaEnMapa(TipoFantasma.AMIGO, "", coro = coro)
    }
}

/** Lo que dice el fantasma del caos número [numero] (desde 1: ver [fantasmaCaos]). */
data class ParlaCaos(
    val numero: Int,
    val texto: String,
)

/** Sin amigos (pruebas y valor por defecto): nunca hay fantasma de amigo. */
private object SinFantasmaAmigo : ProveedorFantasmaAmigo {
    override val amigo: StateFlow<AmigoEnCelda?> = MutableStateFlow(null)
}

/** El fantasma del amigo «sale» (habla de la salida) si aparece en los primeros metros de la celda. */
private const val DISTANCIA_SALIDA_M = 300.0

/** Si la celda en curso acaba a menos de esto de su longitud, se da por cruzada la meta (y el amigo habla). */
private const val METROS_META = 80.0

/**
 * Hace «hablar» a los fantasmas del mapa: observa el cronómetro de la conducción, se lo pasa al motor
 * ([CharlaFantasma]) cada vez que cambia y expone el bocadillo vigente en [charla]. Un solo bocadillo a la vez, que se
 * retira solo al acabar su duración (4,5 s más 60 ms por carácter, con tope de 8 s; el siguiente sustituye al
 * anterior). Sin voz: es solo texto en el mapa.
 *
 * El fantasma de un amigo (celda de la rejilla en curso, H46) habla con otro motor de las mismas reglas, con su propio
 * reloj (el de la celda), y firma con su nombre corto: «¡Te espero en la meta! —Pep». Si ya hay un bocadillo en el mapa
 * se calla (salvo en la meta).
 */
@HiltViewModel
class CharlaFantasmasViewModel(
    proveedor: ProveedorCrono,
    private val motor: CharlaFantasma,
    amigos: ProveedorFantasmaAmigo = SinFantasmaAmigo,
    private val motorAmigo: CharlaFantasma = CharlaFantasma(),
) : ViewModel() {
    @Inject
    constructor(proveedor: ProveedorCrono, amigos: ProveedorFantasmaAmigo) : this(proveedor, CharlaFantasma(), amigos)

    private val _charla = MutableStateFlow<CharlaEnMapa?>(null)

    /** El bocadillo que se ve ahora; null = ninguno. */
    val charla: StateFlow<CharlaEnMapa?> = _charla.asStateFlow()

    private var previa: SituacionCharla? = null
    private val ultimas = mutableMapOf<TipoFantasma, PuntoGeo>()
    private var retirada: Job? = null
    private var previaAmigo: SituacionCharla? = null
    private var ultimoAmigo: AmigoEnCelda? = null

    init {
        viewModelScope.launch { proveedor.crono.collect(::alCambiarCrono) }
        viewModelScope.launch { amigos.amigo.collect(::alCambiarAmigo) }
    }

    private fun alCambiarCrono(crono: CronoEnCurso?) {
        val situacion = crono?.let(::situacionDe)
        if (situacion == null) {
            previa = null
            olvidarDeCrono()
            retirarYa()
            return
        }
        if (previa?.clave != situacion.clave) olvidarDeCrono()
        crono.segmento
            ?.fantasmas
            .orEmpty()
            .forEach { ultimas[it.tipo] = it.posicion.punto }
        val dicha = motor.decidir(previa, situacion)
        previa = situacion
        if (dicha != null) mostrar(dicha) else anclarPendiente()
    }

    /** Olvida dónde se vio el récord y la media (cambia el tramo o acaba la conducción); el amigo va por su cuenta. */
    private fun olvidarDeCrono() {
        ultimas.remove(TipoFantasma.RECORD)
        ultimas.remove(TipoFantasma.MEDIA)
    }

    private fun mostrar(dicha: Charla) {
        val tipo = if (dicha.quien == QuienHabla.RECORD) TipoFantasma.RECORD else TipoFantasma.MEDIA
        mostrar(tipo, dicha.texto, dicha.duracionMs, color = null, autor = null)
    }

    private fun mostrar(
        tipo: TipoFantasma,
        texto: String,
        duracionMs: Long,
        color: Int?,
        autor: String?,
    ) {
        _charla.value = CharlaEnMapa(tipo, texto, ultimas[tipo], color, autor)
        retirada?.cancel()
        // Cada bocadillo nuevo cancela la retirada del anterior, así que esta siempre es la del vigente.
        retirada =
            viewModelScope.launch {
                delay(duracionMs)
                _charla.value = null
            }
    }

    /**
     * El amigo de la celda en curso: cada cambio es una situación del motor del amigo. Al desaparecer la celda tras
     * haber llegado casi al final se da por cruzada la meta (el amigo habla desde donde se le vio por última vez).
     */
    private fun alCambiarAmigo(amigo: AmigoEnCelda?) {
        val anterior = ultimoAmigo
        ultimoAmigo = amigo
        when {
            amigo != null -> {
                ultimas[TipoFantasma.AMIGO] = amigo.fantasma.posicion.punto
                hablaAmigo(amigo, meta = false)
            }

            anterior != null && anterior.distanciaM >= anterior.longitudM - METROS_META -> {
                hablaAmigo(anterior, meta = true)
                ultimas.remove(TipoFantasma.AMIGO)
            }

            else -> {
                previaAmigo = null
                ultimas.remove(TipoFantasma.AMIGO)
            }
        }
    }

    private fun hablaAmigo(
        amigo: AmigoEnCelda,
        meta: Boolean,
    ) {
        val actual = situacionDeAmigo(amigo, meta)
        var anterior = previaAmigo
        val celdaNueva = anterior == null || anterior.clave != actual.clave
        if (celdaNueva && !meta && amigo.distanciaM < DISTANCIA_SALIDA_M) {
            // La celda acaba de empezar: «lista» y luego «en marcha», para que el amigo salude en la salida.
            anterior = actual.copy(enMarcha = false)
            motorAmigo.decidir(null, anterior)
        }
        val dicha = motorAmigo.decidir(anterior, actual)
        previaAmigo = if (meta) null else actual
        // Un solo bocadillo a la vez: el amigo no pisa a otro, salvo en la meta.
        val calla = dicha == null || (_charla.value != null && dicha.motivo != MotivoCharla.META)
        if (dicha != null && !calla) {
            val nombre =
                amigo.fantasma.amigo
                    ?.nombre
                    .orEmpty()
            val texto = if (nombre.isBlank()) dicha.texto else "${dicha.texto} —$nombre"
            mostrar(
                TipoFantasma.AMIGO,
                texto,
                duracionCharlaMs(texto),
                amigo.fantasma.amigo?.color,
                amigo.fantasma.amigo?.autor,
            )
        }
    }

    private fun situacionDeAmigo(
        amigo: AmigoEnCelda,
        meta: Boolean,
    ) = SituacionCharla(
        clave = amigo.celdaId,
        enMarcha = true,
        tiempoMs = amigo.parcialMs,
        recorridoM = amigo.distanciaM,
        hayRecord = false,
        hayMedia = false,
        deltaRecordMs = null,
        deltaMediaMs = null,
        meta = meta,
        hayAmigo = true,
        deltaAmigoMs = amigo.deltaMs,
    )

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
