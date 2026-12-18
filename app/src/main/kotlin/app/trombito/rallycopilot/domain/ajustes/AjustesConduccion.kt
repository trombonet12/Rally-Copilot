package app.trombito.rallycopilot.domain.ajustes

import app.trombito.rallycopilot.domain.datos.CapaMapa
import app.trombito.rallycopilot.domain.voz.VelocidadHabla
import app.trombito.rallycopilot.domain.voz.VozCopiloto
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.notas.NivelAnticipacion
import app.trombito.rallycopilot.motor.notas.TipoAviso
import app.trombito.rallycopilot.motor.voz.FiltroAvisos
import app.trombito.rallycopilot.motor.voz.FiltroIndicaciones
import app.trombito.rallycopilot.motor.voz.ModoCopiloto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

/** Estilo gráfico de los iconos de maniobra del guiado: chevron latón, placa roja inclinada o nota de rally. */
enum class EstiloManiobras { CHEVRON, PLACA, NOTA }

/**
 * Tamaño del texto de conducción (v31 de Room): cuánto crecen el cartel de la próxima maniobra y las notas del HUD.
 * [NORMAL] es el tamaño de la 2.5; [GRANDE] (por defecto desde la 2.6) y [MUY_GRANDE] lo suben. Los factores concretos
 * son de presentación (`ui/theme/TamanoTextoConduccion.kt`).
 */
enum class TamanoTextoConduccion {
    NORMAL,
    GRANDE,
    MUY_GRANDE,
    ;

    companion object {
        val PREDETERMINADO = GRANDE

        /** El paso que se guardó con ese nombre, o `null` si no existe (copia dañada o de otra versión). */
        fun desdeCodigo(codigo: String?): TamanoTextoConduccion? = entries.firstOrNull { it.name == codigo }
    }
}

/** Orientación del mapa al conducir: rumbo arriba (gira con el coche) o norte arriba. */
enum class Orientacion { RUMBO, NORTE }

/**
 * Preferencias de la pantalla de conducción. [nivelZoom] va de -2 (más lejos) a 2 (más cerca) y desplaza el zoom
 * automático por velocidad (`ZoomPorVelocidad` del motor). [anticipacion] es cuánto antes de la curva se canta la nota;
 * [notasSimplificadas] reduce las notas a las curvas relevantes. [modoCopiloto] es cuánto habla el copiloto y [voz] la
 * voz elegida (`null` = aún no se ha elegido: se pregunta en el primer uso y mientras tanto el copiloto no habla).
 * [activarConCopiloto] escucha sin parar, solo mientras se conduce, la palabra «Copiloto» para recibir una orden de voz
 * (activado por defecto desde la v15 de Room: mantiene el micrófono abierto y gasta batería). [volumenVoz] es la
 * ganancia propia del copiloto en porcentaje (50–150, 100 = sin cambio), aparte del volumen del móvil; [tema] es
 * oscuro, claro o el del sistema. [cronometrar] activa los tramos cronometrados (desactivado: no se crean tramos ni
 * pasadas ni se detectan los guardados, pero las notas y la navegación siguen); [notasGrandes] cambia la pantalla de
 * conducción al modo roadbook (notas enormes, casi sin mapa). [avisarCruces], [avisarSalidasAutopista] y
 * [avisarRotondas] dicen qué indicaciones se dicen y se ven (por defecto, las salidas de autopista y las rotondas; los
 * cruces están apagados de base desde la v19 de Room; ver `FiltroIndicaciones` del motor). [avisarPuentes] activa los
 * avisos de puentes (apagado de base). [avisarResaltos] y [avisarRasantes] (v23; activos de base) callan los
 * resaltos y las rasantes/saltos de la hoja, la voz y el mapa. [audioCasco] es «Audio por el casco»: automático (voz
 * y micrófono por el intercom Bluetooth si lo hay) o apagado (siempre por el móvil); [escuchaCascoSiempre] decide si,
 * con casco, «Copiloto» escucha sin parar (la música del intercom pasa a calidad de llamada) o solo al pulsar el
 * micrófono (por defecto). [casa] es el punto al que lleva «volver a casa» (`null` = aún no se ha fijado; se fija con
 * `fijarCasa`). [avisarRadares], [avisarIncidencias] y [avisarVelocidad] (exceso y
 * media del tramo) dicen qué familias de avisos se dicen por voz (todas por defecto; el banner y la píldora no
 * cambian; ver `FiltroAvisos` del motor) y [velocidadHabla] es lo deprisa que habla el copiloto. [trabajo] es el punto
 * de «ir al trabajo» (como [casa]; se fija con `fijarTrabajo`). [tiposAvisoOcultos] son los tipos de aviso que Joan
 * apaga (voz, hoja y mapa) además de los interruptores de arriba, que siguen valiendo; se cambia con
 * `fijarAvisoVisible` y se consulta con [avisoVisible]. [ocultarRadaresMapa] y [ocultarIncidenciasMapa] apagan esas dos
 * capas del mapa (que no son un [TipoAviso]); la voz de radares e incidencias sigue en [avisarRadares] y
 * [avisarIncidencias]. [mostrarExploracion] enseña la animación «buscando camino» (líneas que exploran las vías al
 * calcular una ruta y el camino probable en libre); activada por defecto. [tamanoTexto] es el tamaño del cartel de
 * maniobra y de las notas del HUD (v31; [TamanoTextoConduccion.GRANDE] por defecto, también para quien ya usaba la
 * app).
 */
data class AjustesConduccion(
    val nivelZoom: Int = 0,
    val icono: IconoPosicion = IconoPosicion.FLECHA,
    val orientacion: Orientacion = Orientacion.RUMBO,
    val capa: CapaMapa = CapaMapa.VECTORIAL,
    val relieve: Boolean = false,
    val estiloManiobras: EstiloManiobras = EstiloManiobras.PLACA,
    val anticipacion: NivelAnticipacion = NivelAnticipacion.NORMAL,
    val notasSimplificadas: Boolean = false,
    val modoCopiloto: ModoCopiloto = ModoCopiloto.POR_DEFECTO,
    val voz: VozCopiloto? = null,
    val activarConCopiloto: Boolean = true,
    val volumenVoz: Int = VOLUMEN_VOZ_NORMAL,
    val tema: Tema = Tema.PREDETERMINADO,
    val cronometrar: Boolean = true,
    val notasGrandes: Boolean = false,
    val avisarCruces: Boolean = false,
    val avisarSalidasAutopista: Boolean = true,
    val avisarRotondas: Boolean = true,
    val casa: PuntoGeo? = null,
    val avisarRadares: Boolean = true,
    val avisarIncidencias: Boolean = true,
    val avisarVelocidad: Boolean = true,
    val velocidadHabla: VelocidadHabla = VelocidadHabla.NORMAL,
    val avisarPuentes: Boolean = false,
    val avisarResaltos: Boolean = true,
    val avisarRasantes: Boolean = true,
    val audioCasco: Boolean = true,
    val escuchaCascoSiempre: Boolean = false,
    val trabajo: PuntoGeo? = null,
    val tiposAvisoOcultos: Set<TipoAviso> = emptySet(),
    val ocultarRadaresMapa: Boolean = false,
    val ocultarIncidenciasMapa: Boolean = false,
    val mostrarExploracion: Boolean = true,
    val tamanoTexto: TamanoTextoConduccion = TamanoTextoConduccion.PREDETERMINADO,
) {
    init {
        require(nivelZoom in NIVEL_MIN..NIVEL_MAX) { "nivelZoom fuera de rango: $nivelZoom" }
        require(volumenVoz in VOLUMEN_VOZ_MIN..VOLUMEN_VOZ_MAX) { "volumenVoz fuera de rango: $volumenVoz" }
    }

    /** Las preferencias de indicaciones como filtro del motor. */
    val filtroIndicaciones: FiltroIndicaciones
        get() =
            FiltroIndicaciones(
                avisarCruces,
                avisarSalidasAutopista,
                avisarRotondas,
                avisarPuentes,
                avisarResaltos,
                avisarRasantes,
                tiposAvisoOcultos,
            )

    /** `true` si los avisos de [tipo] se dicen y se ven: ni su interruptor ni [tiposAvisoOcultos] lo apagan. */
    fun avisoVisible(tipo: TipoAviso): Boolean = filtroIndicaciones.permite(tipo)

    /**
     * Estos ajustes con los avisos de [tipo] visibles u ocultos. Para los tipos que tienen interruptor propio (cruce,
     * rotonda, puente, resalto y los tres de rasante) mostrarlos enciende también el interruptor; si el interruptor
     * cubre varios tipos (rasantes) y estaba apagado, los hermanos que seguían ocultos por él pasan a
     * [tiposAvisoOcultos] para que no aparezcan sin pedirlo.
     */
    fun conAvisoVisible(
        tipo: TipoAviso,
        visible: Boolean,
    ): AjustesConduccion {
        if (!visible) return copy(tiposAvisoOcultos = tiposAvisoOcultos + tipo)
        val conjunto = tiposAvisoOcultos - tipo
        return when (tipo) {
            TipoAviso.CRUCE -> {
                copy(tiposAvisoOcultos = conjunto, avisarCruces = true)
            }

            TipoAviso.ROTONDA -> {
                copy(tiposAvisoOcultos = conjunto, avisarRotondas = true)
            }

            TipoAviso.PUENTE -> {
                copy(tiposAvisoOcultos = conjunto, avisarPuentes = true)
            }

            TipoAviso.BACHE -> {
                copy(tiposAvisoOcultos = conjunto, avisarResaltos = true)
            }

            TipoAviso.RASANTE, TipoAviso.CAMBIO_RASANTE, TipoAviso.SALTO -> {
                val hermanos = TIPOS_RASANTE - tipo
                copy(
                    tiposAvisoOcultos = if (avisarRasantes) conjunto else conjunto + hermanos,
                    avisarRasantes = true,
                )
            }

            else -> {
                copy(tiposAvisoOcultos = conjunto)
            }
        }
    }

    /** Las familias de avisos que se dicen, como filtro del motor. */
    val filtroAvisos: FiltroAvisos
        get() = FiltroAvisos(avisarRadares, avisarIncidencias, avisarVelocidad)

    companion object {
        const val NIVEL_MIN = -2
        const val NIVEL_MAX = 2
        const val VOLUMEN_VOZ_MIN = 50
        const val VOLUMEN_VOZ_NORMAL = 100
        const val VOLUMEN_VOZ_MAX = 150

        /** Los tipos de aviso que cubre el interruptor `avisarRasantes`. */
        private val TIPOS_RASANTE = setOf(TipoAviso.RASANTE, TipoAviso.CAMBIO_RASANTE, TipoAviso.SALTO)
    }
}

interface RepositorioAjustesConduccion {
    val ajustes: Flow<AjustesConduccion>

    suspend fun guardar(ajustes: AjustesConduccion)

    /** Cambia solo el modo del copiloto. */
    suspend fun elegirModoCopiloto(modo: ModoCopiloto) {
        guardar(ajustes.first().copy(modoCopiloto = modo))
    }

    /** Activa o desactiva la escucha de la palabra «Copiloto» durante la conducción. */
    suspend fun elegirActivarConCopiloto(activar: Boolean) {
        guardar(ajustes.first().copy(activarConCopiloto = activar))
    }

    /** Fija (o, con `null`, borra) la casa a la que lleva «volver a casa»; el resto de ajustes no cambia. */
    suspend fun fijarCasa(punto: PuntoGeo?) {
        guardar(ajustes.first().copy(casa = punto))
    }

    /** Fija (o, con `null`, borra) el trabajo al que lleva «ir al trabajo»; el resto de ajustes no cambia. */
    suspend fun fijarTrabajo(punto: PuntoGeo?) {
        guardar(ajustes.first().copy(trabajo = punto))
    }

    /** Muestra u oculta los avisos de [tipo] (voz, hoja y mapa); el resto de ajustes no cambia. */
    suspend fun fijarAvisoVisible(
        tipo: TipoAviso,
        visible: Boolean,
    ) {
        guardar(ajustes.first().conAvisoVisible(tipo, visible))
    }

    /** Cambia solo la voz del copiloto. */
    suspend fun elegirVoz(voz: VozCopiloto) {
        guardar(ajustes.first().copy(voz = voz))
    }
}

/** Oculta o muestra la capa de radares del mapa; el resto de ajustes no cambia. */
suspend fun RepositorioAjustesConduccion.fijarOcultarRadaresMapa(ocultar: Boolean) {
    guardar(ajustes.first().copy(ocultarRadaresMapa = ocultar))
}

/** Oculta o muestra la capa de incidencias del mapa; el resto de ajustes no cambia. */
suspend fun RepositorioAjustesConduccion.fijarOcultarIncidenciasMapa(ocultar: Boolean) {
    guardar(ajustes.first().copy(ocultarIncidenciasMapa = ocultar))
}

/** Activa o apaga la animación «buscando camino» del mapa; el resto de ajustes no cambia. */
suspend fun RepositorioAjustesConduccion.fijarMostrarExploracion(mostrar: Boolean) {
    guardar(ajustes.first().copy(mostrarExploracion = mostrar))
}
