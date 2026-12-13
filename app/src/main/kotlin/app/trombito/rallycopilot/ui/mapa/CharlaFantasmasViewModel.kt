package app.trombito.rallycopilot.ui.mapa

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.trombito.rallycopilot.domain.comunidad.AmigoEnCelda
import app.trombito.rallycopilot.domain.comunidad.MiembrosEnCelda
import app.trombito.rallycopilot.domain.comunidad.ProveedorFantasmaAmigo
import app.trombito.rallycopilot.domain.comunidad.ProveedorFantasmasGrupo
import app.trombito.rallycopilot.domain.tramos.CronoEnCurso
import app.trombito.rallycopilot.domain.tramos.FantasmaEnCurso
import app.trombito.rallycopilot.domain.tramos.ProveedorCrono
import app.trombito.rallycopilot.domain.tramos.TipoCorte
import app.trombito.rallycopilot.domain.tramos.TipoFantasma
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.tramos.Charla
import app.trombito.rallycopilot.motor.tramos.CharlaFantasma
import app.trombito.rallycopilot.motor.tramos.EstimadorMarcha
import app.trombito.rallycopilot.motor.tramos.FrasesCharla
import app.trombito.rallycopilot.motor.tramos.MarchaFantasma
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

/** Sin grupo (pruebas y valor por defecto): nunca hay miembros con pasada en la celda. */
private object SinGrupoParaCharla : ProveedorFantasmasGrupo {
    override val miembros: StateFlow<MiembrosEnCelda?> = MutableStateFlow(null)
}

/** Si la celda en curso acaba a menos de esto de su longitud, se da por cruzada la meta (y el amigo habla). */
private const val METROS_META = 80.0

/** Clave de las anclas del líder o rival cuando su fantasma no trae autor (no debería pasar). */
private const val SIN_AUTOR = ""

/**
 * Hace «hablar» a los fantasmas del mapa: observa el cronómetro de la conducción, se lo pasa al motor
 * ([CharlaFantasma]) cada vez que cambia y expone el bocadillo vigente en [charla]. Un solo bocadillo a la vez (nunca
 * se solapan: eso es solo del modo caos), que se retira solo al acabar su duración (4,5 s más 60 ms por carácter, con
 * tope de 8 s; el siguiente sustituye al anterior). Sin voz: es solo texto en el mapa. Además de salida, meta,
 * adelantamientos, sectores y relleno, comentan la carretera (curvas, rectas, frenadas fuertes y velocidad, deducidas
 * de sus posiciones) y que vas un rato por delante o por detrás, con una enorme variedad de frases que no se repiten
 * en un rato (ver [FrasesCharla]).
 *
 * Los fantasmas de los amigos hablan con otros motores de las mismas reglas y firman con su nombre corto: «¡Te espero
 * en la meta! —Pep». El del líder o el rival fijado (celda de la rejilla en curso, H46) lleva el reloj de la celda; los
 * demás miembros del grupo con pasada en la celda, cada uno su motor, ver [CharlaMiembros]. Ninguno pisa un bocadillo
 * que ya esté en el mapa (salvo en la meta) ni habla justo al retirarse otro.
 */
@HiltViewModel
class CharlaFantasmasViewModel(
    proveedor: ProveedorCrono,
    private val motor: CharlaFantasma,
    amigos: ProveedorFantasmaAmigo = SinFantasmaAmigo,
    private val motorAmigo: CharlaFantasma = CharlaFantasma(),
    grupo: ProveedorFantasmasGrupo = SinGrupoParaCharla,
    private val miembros: CharlaMiembros = CharlaMiembros(),
) : ViewModel() {
    @Inject
    constructor(
        proveedor: ProveedorCrono,
        amigos: ProveedorFantasmaAmigo,
        grupo: ProveedorFantasmasGrupo,
    ) : this(proveedor, CharlaFantasma(), amigos, CharlaFantasma(), grupo)

    private val _charla = MutableStateFlow<CharlaEnMapa?>(null)

    /** El bocadillo que se ve ahora; null = ninguno. */
    val charla: StateFlow<CharlaEnMapa?> = _charla.asStateFlow()

    private var previa: SituacionCharla? = null
    private val ultimas = mutableMapOf<TipoFantasma, PuntoGeo>()
    private val estimadores = mapOf(TipoFantasma.RECORD to EstimadorMarcha(), TipoFantasma.MEDIA to EstimadorMarcha())
    private var retirada: Job? = null
    private var previaAmigo: SituacionCharla? = null
    private var ultimoAmigo: AmigoEnCelda? = null
    private val estimadorAmigo = EstimadorMarcha()
    private val anclasAmigo = mutableMapOf<String, PuntoGeo>()
    private var autorLider: String? = null

    init {
        viewModelScope.launch { proveedor.crono.collect(::alCambiarCrono) }
        viewModelScope.launch { amigos.amigo.collect(::alCambiarAmigo) }
        viewModelScope.launch { grupo.miembros.collect(::alCambiarGrupo) }
    }

    private fun alCambiarCrono(crono: CronoEnCurso?) {
        val situacion = crono?.comoSituacion()
        if (situacion == null) {
            previa = null
            olvidarDeCrono()
            retirarYa()
            return
        }
        if (previa?.clave != situacion.clave) olvidarDeCrono()
        val fantasmas = crono.segmento?.fantasmas.orEmpty()
        fantasmas.forEach { ultimas[it.tipo] = it.posicion.punto }
        val conMarcha = situacion.conMarcha(fantasmas, estimadores)
        val dicha = motor.decidir(previa, conMarcha)
        previa = conMarcha
        if (dicha != null) mostrar(dicha) else anclarPendiente()
    }

    /** Olvida dónde se vio el récord y la media (cambia el tramo o acaba la conducción); el amigo va por su cuenta. */
    private fun olvidarDeCrono() {
        ultimas.remove(TipoFantasma.RECORD)
        ultimas.remove(TipoFantasma.MEDIA)
        estimadores.values.forEach { it.reiniciar() }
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
        val ancla = if (tipo == TipoFantasma.AMIGO) anclaDeAmigo(autor) else ultimas[tipo]
        _charla.value = CharlaEnMapa(tipo, texto, ancla, color, autor)
        retirada?.cancel()
        // Cada bocadillo nuevo cancela la retirada del anterior, así que esta siempre es la del vigente.
        retirada =
            viewModelScope.launch {
                delay(duracionMs)
                _charla.value = null
                miembros.alRetirarseBocadillo()
            }
    }

    /** Dónde se vio por última vez al amigo [autor] (el líder o rival, o un miembro del grupo). */
    private fun anclaDeAmigo(autor: String?): PuntoGeo? =
        anclasAmigo[autor ?: SIN_AUTOR] ?: autor?.let { miembros.anclas[it] }

    /** Si hay que callarse: ya hay un bocadillo en el mapa o acaba de retirarse otro. */
    private val hayQueCallar: Boolean get() = _charla.value != null || miembros.hayRespiro()

    /**
     * El amigo de la celda en curso: cada cambio es una situación del motor del amigo. Al desaparecer la celda tras
     * haber llegado casi al final se da por cruzada la meta (el amigo habla desde donde se le vio por última vez).
     */
    private fun alCambiarAmigo(amigo: AmigoEnCelda?) {
        val anterior = ultimoAmigo
        ultimoAmigo = amigo
        autorLider = amigo?.fantasma?.amigo?.autor
        when {
            amigo != null -> {
                anclasAmigo[autorLider ?: SIN_AUTOR] = amigo.fantasma.posicion.punto
                hablaAmigo(amigo, meta = false)
            }

            anterior != null && anterior.distanciaM >= anterior.longitudM - METROS_META -> {
                hablaAmigo(anterior, meta = true)
                anclasAmigo.remove(anterior.fantasma.amigo?.autor ?: SIN_AUTOR)
            }

            else -> {
                previaAmigo = null
                estimadorAmigo.reiniciar()
                anclasAmigo.remove(anterior?.fantasma?.amigo?.autor ?: SIN_AUTOR)
            }
        }
    }

    private fun hablaAmigo(
        amigo: AmigoEnCelda,
        meta: Boolean,
    ) {
        val actual = amigo.comoSituacion(meta)
        var anterior = previaAmigo
        val celdaNueva = anterior == null || anterior.clave != actual.clave
        if (celdaNueva) estimadorAmigo.reiniciar()
        if (celdaNueva && !meta && amigo.distanciaM < DISTANCIA_SALIDA_M) {
            // La celda acaba de empezar: «lista» y luego «en marcha», para que el amigo salude en la salida.
            anterior = actual.copy(enMarcha = false)
            motorAmigo.decidir(null, anterior)
        }
        // Un solo bocadillo a la vez: el amigo no pisa a otro (salvo en la meta) ni habla justo después de uno.
        val dicha = motorAmigo.decidir(anterior, actual.conMarcha(amigo, estimadorAmigo), silencio = hayQueCallar)
        previaAmigo = if (meta) null else actual
        if (dicha != null) {
            val nombre =
                amigo.fantasma.amigo
                    ?.nombre
                    .orEmpty()
            val texto = conFirma(dicha.texto, nombre)
            mostrar(
                TipoFantasma.AMIGO,
                texto,
                duracionCharlaMs(texto),
                amigo.fantasma.amigo?.color,
                amigo.fantasma.amigo?.autor,
            )
        }
    }

    /**
     * Los demás miembros del grupo con pasada en la celda: cada uno comenta con su propio motor, de uno en uno y sin
     * pisar el bocadillo del mapa (ver [CharlaMiembros]).
     */
    private fun alCambiarGrupo(grupo: MiembrosEnCelda?) {
        val dicho = miembros.hablar(grupo, autorLider, silencio = hayQueCallar)
        if (dicho != null) {
            mostrar(TipoFantasma.AMIGO, dicho.texto, duracionCharlaMs(dicho.texto), dicho.color, dicho.autor)
        }
    }

    /** Un bocadillo que salió antes de que su fantasma apareciera recibe su ancla en cuanto se le ve. */
    private fun anclarPendiente() {
        val actual = _charla.value ?: return
        if (actual.ancla != null) return
        val ancla = if (actual.tipo == TipoFantasma.AMIGO) anclaDeAmigo(actual.autor) else ultimas[actual.tipo]
        if (ancla != null) _charla.value = actual.copy(ancla = ancla)
    }

    private fun retirarYa() {
        retirada?.cancel()
        _charla.value = null
    }
}

private const val CLAVE_SUBTRAMO = "subtramo"

/** La [SituacionCharla] del cronómetro (récord y media); null si no hay trozo vivo que comentar. */
private fun CronoEnCurso.comoSituacion(): SituacionCharla? {
    val segmento = segmento ?: return null
    val resultado = resultado
    return SituacionCharla(
        clave = tramo?.id ?: CLAVE_SUBTRAMO,
        enMarcha = enMarcha,
        tiempoMs = transcurridoMs,
        recorridoM = segmento.progresoM,
        hayRecord = segmento.hayReferencia,
        hayMedia = segmento.hayReferencia && segmento.deltaMediaMs != null,
        deltaRecordMs = resultado?.deltaMs ?: segmento.deltaMs,
        deltaMediaMs = segmento.deltaMediaMs,
        sectoresCerrados = segmento.parciales.count { it.tipo == TipoCorte.SECTOR },
        meta = resultado != null,
    )
}

/** La situación del amigo de la celda en curso, con el reloj de la celda; [meta] si ya se cruzó. */
private fun AmigoEnCelda.comoSituacion(meta: Boolean) =
    SituacionCharla(
        clave = celdaId,
        enMarcha = true,
        tiempoMs = parcialMs,
        recorridoM = distanciaM,
        hayRecord = false,
        hayMedia = false,
        deltaRecordMs = null,
        deltaMediaMs = null,
        meta = meta,
        hayAmigo = true,
        deltaAmigoMs = deltaMs,
    )

/** Esta situación con cómo va el amigo (su marcha, estimada por [estimador] con su posición). */
private fun SituacionCharla.conMarcha(
    amigo: AmigoEnCelda,
    estimador: EstimadorMarcha,
): SituacionCharla {
    val posicion = amigo.fantasma.posicion
    return copy(marchaAmigo = estimador.anotar(tiempoMs, posicion.distanciaM, posicion.rumboGrados))
}

/** Esta situación con cómo van el récord y la media entre los [fantasmas] (sin fantasma, sin marcha). */
private fun SituacionCharla.conMarcha(
    fantasmas: List<FantasmaEnCurso>,
    estimadores: Map<TipoFantasma, EstimadorMarcha>,
): SituacionCharla {
    fun marchaDe(tipo: TipoFantasma): MarchaFantasma? {
        val estimador = estimadores.getValue(tipo)
        val posicion = fantasmas.firstOrNull { it.tipo == tipo }?.posicion
        if (posicion == null) estimador.reiniciar()
        return posicion?.let { estimador.anotar(tiempoMs, it.distanciaM, it.rumboGrados) }
    }
    return copy(marchaRecord = marchaDe(TipoFantasma.RECORD), marchaMedia = marchaDe(TipoFantasma.MEDIA))
}
