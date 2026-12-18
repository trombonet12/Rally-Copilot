package app.trombito.rallycopilot.data.navegacion

import app.trombito.rallycopilot.data.alertas.SesionAlertas
import app.trombito.rallycopilot.data.comunidad.vivo.SeguidorDelLider
import app.trombito.rallycopilot.data.diagnostico.ETIQUETA_DIAGNOSTICO
import app.trombito.rallycopilot.data.notas.EdicionEnMapa
import app.trombito.rallycopilot.data.notas.FabricaNotasSesion
import app.trombito.rallycopilot.data.notas.NotasSesion
import app.trombito.rallycopilot.data.recorridos.PuntoRecorrido
import app.trombito.rallycopilot.data.recorridos.Recorrido
import app.trombito.rallycopilot.data.recorridos.RepositorioRecorridos
import app.trombito.rallycopilot.data.ruta.SinViaPorDelante
import app.trombito.rallycopilot.data.ruta.TiempoRuta
import app.trombito.rallycopilot.data.ruta.ValoradorRuta
import app.trombito.rallycopilot.data.ruta.ViaPorDelante
import app.trombito.rallycopilot.data.tramos.SesionCrono
import app.trombito.rallycopilot.domain.diagnostico.RegistroDiagnostico
import app.trombito.rallycopilot.domain.escucha.RepositorioEdiciones
import app.trombito.rallycopilot.domain.navegacion.Destino
import app.trombito.rallycopilot.domain.navegacion.EstadoNavegacion
import app.trombito.rallycopilot.domain.navegacion.OrdenParadas
import app.trombito.rallycopilot.domain.navegacion.aplicar
import app.trombito.rallycopilot.domain.notas.OrigenNotas
import app.trombito.rallycopilot.domain.ritmo.ProveedorPerfilRitmo
import app.trombito.rallycopilot.domain.ritmo.SinPerfilRitmo
import app.trombito.rallycopilot.domain.ritmo.factorAcotado
import app.trombito.rallycopilot.domain.ritmo.tiempoEstimadoS
import app.trombito.rallycopilot.domain.ruta.Enrutador
import app.trombito.rallycopilot.domain.ruta.PerfilRuta
import app.trombito.rallycopilot.domain.ruta.ProveedorParadasRuta
import app.trombito.rallycopilot.domain.ruta.ResultadoRuta
import app.trombito.rallycopilot.domain.ruta.RumboDeSalida
import app.trombito.rallycopilot.domain.ruta.SinParadasRuta
import app.trombito.rallycopilot.domain.tramos.RepositorioTramos
import app.trombito.rallycopilot.domain.ubicacion.FuenteUbicacion
import app.trombito.rallycopilot.domain.ubicacion.PosicionEstimada
import app.trombito.rallycopilot.motor.geo.AcumuladorRecorrido
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.notas.FrasesNota
import app.trombito.rallycopilot.motor.notas.RutaMedida
import app.trombito.rallycopilot.motor.ruta.EstadoRuta
import app.trombito.rallycopilot.motor.ruta.EstimadorLlegada
import app.trombito.rallycopilot.motor.ruta.FrasesParada
import app.trombito.rallycopilot.motor.ruta.FrenoRecalculo
import app.trombito.rallycopilot.motor.ruta.PenalizacionIncidencias
import app.trombito.rallycopilot.motor.ruta.PenalizacionParadas
import app.trombito.rallycopilot.motor.ruta.PerfilRitmo
import app.trombito.rallycopilot.motor.ruta.RitmoViaje
import app.trombito.rallycopilot.motor.ruta.Ruta
import app.trombito.rallycopilot.motor.tramos.Tramo
import app.trombito.rallycopilot.motor.velocidad.Fijacion
import app.trombito.rallycopilot.motor.velocidad.PrecisionGps
import app.trombito.rallycopilot.motor.voz.Frase
import app.trombito.rallycopilot.motor.voz.TipoFrase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Lo que el usuario pidió al pulsar «Empezar»: modo libre o guiado hacia un destino con la ruta ya calculada. En el
 * guiado, [Guiada.paradas] son las intermedias en el orden en que se añadieron y la [Guiada.ruta] las lleva en
 * `indicesParadas` (una por parada; las que la ruta no incluya se ignoran).
 */
sealed interface SolicitudNavegacion {
    data object Libre : SolicitudNavegacion

    /**
     * Modo libre desde la bandera verde de «Conducir»: como [Libre] pero con el cronómetro «listo» y la cuenta atrás de
     * salida sola (como en un guiado).
     */
    data object LibreConBandera : SolicitudNavegacion

    /** Pasada de reconocimiento del tramo [tramoId]: lee sus notas fusionadas y no cuenta para tiempos. */
    data class Reconocimiento(
        val tramoId: String,
    ) : SolicitudNavegacion

    /**
     * [pasoPor] son los puntos de paso con que se calculó [ruta] si va por «Tu camino» o su aproximación al destino
     * (vacío si no): un recálculo los conserva, los que queden por delante.
     */
    data class Guiada(
        val destino: Destino,
        val perfil: PerfilRuta,
        val ruta: Ruta,
        val paradas: List<Destino> = emptyList(),
        val pasoPor: List<PuntoGeo> = emptyList(),
    ) : SolicitudNavegacion
}

/**
 * Lógica de una conducción, sin Android: recoge las fijaciones, sigue la ruta, recalcula al salirse de ella y graba el
 * recorrido por lotes. Todo el estado se toca desde una sola corrutina (o un dispatcher de un hilo). [reloj] da ms
 * epoch (hora de pared: llegada prevista y marcas del recorrido) y [publicar] recibe cada cambio de estado. La
 * detección de salida de ruta y el reintento del recálculo usan el reloj monótono de la fijación, que no salta con
 * cambios de hora. Nunca registra coordenadas en logs. Si hay [fabricaNotas], genera y publica las notas de rally
 * de la conducción (guiada: hoja de la ruta; libre: hoja de la carretera prevista); sin ella, no hay notas. Ignora las
 * fijaciones con `precisionM` > [PrecisionGps.FIJACION_UTIL_M] (posición aproximada de interior): ni se graban ni
 * cuentan. Recibe de la fuente compartida las posiciones con velocidad y rumbo ya estimados. Si hay [copiloto],
 * en cada fijación válida le pasa las notas vigentes y el progreso de la ruta para que hable. Si hay
 * [alertas] (radares, tramos, exceso de velocidad, incidencias), en cada fijación válida calcula las suyas, las publica
 * y se las suma al copiloto como candidatas. Con [ediciones] aplica a la hoja las notas editadas del tramo activo (y
 * las
 * dictadas sin tramo); en [SolicitudNavegacion.Reconocimiento] la hoja es la del tramo (de [tramos]) y no hay crono.
 * Si hay [crono] y [cronometrar] da verdadero al empezar, cronometra la conducción: detecta los tramos guardados,
 * publica el cronómetro, le pasa al copiloto el delta de sectores y meta y, al cerrar, guarda las pasadas y el tramo.
 *
 * Recálculo ([EleccionRutaRecalculo]): conserva «Tu camino» (o su aproximación al destino) con los puntos de paso que
 * queden por delante y, si el coche va en marcha, prueba también la ruta que sigue la vía actual ([viaPorDelante]);
 * gana la de menor tiempo personal. La voz solo dice «recalculando» si hay un recálculo de verdad: no si el freno
 * ([frenoRecalculo]) descarta el aviso de salida de ruta.
 *
 * Paradas: al alcanzar la próxima (a ≤ 30 m o al pasarla) la siguiente pasa a ser el objetivo y el copiloto lo dice
 * («parada alcanzada, siguiente …»); un recálculo conserva solo las paradas pendientes. Las [ordenes] de edición
 * (añadir, quitar, mover) de la UI recalculan la ruta desde la posición actual.
 *
 * Hora de llegada realista: el tiempo que queda sale de [EstimadorLlegada] con el [perfilRitmo] aprendido de los
 * recorridos (se carga sin bloquear el guiado; hasta que llega vale el de partida, Valhalla × 1,12) y se corrige en
 * vivo con el ritmo del viaje ([RitmoViaje]): real / estimado de lo ya conducido, sin repetir el factor personal. El
 * ritmo no se reinicia al recalcular la ruta (es de Joan y del día, no de la ruta) y vive lo que la sesión. Al
 * empezar a guiar se guarda en el recorrido el tiempo de Valhalla puro de la ruta inicial, para aprender el factor, y,
 * en cuanto llega el perfil, el tiempo total estimado con él (lo que se enseñó al salir; el resumen compara con ese).
 * Si el guiado llega al destino sin que se cambiaran el destino ni las paradas, el recorrido se marca como llegado:
 * solo esos viajes enseñan el factor personal.
 *
 * Semáforos, stops, cedas y rotondas ([paradasRuta], [PenalizacionParadas]): la espera esperada de los que quedan por
 * delante se suma (por el factor personal) al tiempo restante, antes de la corrección en vivo; al pasar uno, su espera
 * se quita. Llegan en segundo plano (hasta entonces el restante no las lleva) y se piden de nuevo en cada recálculo.
 * El tiempo previsto del recorrido pasa a ser Valhalla + esperas en cuanto se conocen: el factor personal se aprende
 * sobre ese previsto, así que no cuenta dos veces los semáforos.
 *
 * Incidencias de tráfico de la DGT ([valorador]): las que tiene la ruta por delante suman su tiempo al restante (sin
 * multiplicarlo por el ritmo) y desaparecen de él al pasarlas; así la ETA en vivo es la misma cifra que la vista previa
 * y que `previsto_s` del registro.
 */
@Suppress("LongParameterList") // colaboradores de la sesión: fuente, enrutador, grabación, reloj, salidas y notas
class SesionNavegacion(
    private val fuente: FuenteUbicacion,
    private val enrutador: Enrutador,
    private val recorridos: RepositorioRecorridos,
    private val reloj: () -> Long,
    private val publicar: (EstadoNavegacion) -> Unit,
    private val motivoSinGps: String,
    private val fabricaNotas: FabricaNotasSesion? = null,
    private val copiloto: CopilotoVoz? = null,
    private val alertas: SesionAlertas? = null,
    private val ordenes: ReceiveChannel<OrdenParadas>? = null,
    private val crono: SesionCrono? = null,
    private val ediciones: RepositorioEdiciones? = null,
    private val tramos: RepositorioTramos? = null,
    private val cronometrar: suspend () -> Boolean = { true },
    private val alPausarNotas: (Boolean) -> Unit = {},
    private val alGuardarRecorrido: () -> Unit = {},
    private val alTerminarViaje: (Recorrido) -> Unit = {},
    internal val perfilRitmo: ProveedorPerfilRitmo = SinPerfilRitmo,
    private val paradasRuta: ProveedorParadasRuta = SinParadasRuta,
    /** Freno de los recálculos automáticos de un guiado (las pruebas de otros asuntos lo sueltan). */
    private val frenoRecalculo: () -> FrenoRecalculo = { FrenoRecalculo() },
    /** La vía por la que va el coche, por delante: el recálculo prueba también la ruta que no la abandona. */
    viaPorDelante: ViaPorDelante = SinViaPorDelante,
    private val registro: RegistroDiagnostico = RegistroDiagnostico.Nulo,
    /** El tiempo personal de cada candidata de un recálculo: ritmo, paradas e incidencias (por defecto, solo ritmo). */
    private val valorador: ValoradorRuta = ValoradorRuta.SOLO_RITMO,
) {
    private val eleccionRecalculo = EleccionRutaRecalculo(enrutador, viaPorDelante, registro, valorador)

    /** Cierra con la regla de siempre (descarta < 1 km) los recorridos que quedaron abiertos al cerrarse la app. */
    suspend fun cerrarHuerfanos() {
        for (id in recorridos.idsEnCurso()) recorridos.terminar(id)
    }

    /**
     * Conduce hasta que se cancele, llegue al destino (y pasen [ESPERA_LLEGADA_MS]) o el GPS deje de dar posiciones.
     * Al salir, por cualquier motivo, vuelca los puntos pendientes y cierra el recorrido.
     *
     * El recorrido se abre y se graba desde que se da la salida (cuenta atrás de la UI) cuando hay cronometraje: antes
     * solo funcionan el mapa, el GPS, el copiloto y los avisos, y si la conducción acaba sin salida no se guarda viaje
     * (ni resumen, ni llegada aprendida, ni pasadas). Sin cronometraje (ajuste apagado o reconocimiento) no hay salida
     * que esperar y se graba desde el principio, como siempre.
     */
    suspend fun correr(solicitud: SolicitudNavegacion) {
        val destinoNombre =
            (solicitud as? SolicitudNavegacion.Guiada)?.destino?.nombre
                ?: NOMBRE_RECONOCIMIENTO.takeIf { solicitud is SolicitudNavegacion.Reconocimiento }
        // Valhalla puro de la ruta inicial (sin factor personal): con él, al cerrar, se aprende el factor personal.
        val grabacion = Grabacion(destinoNombre, (solicitud as? SolicitudNavegacion.Guiada)?.ruta?.tiempoS)
        // Todo lo que sigue va dentro del try: una cancelación al leer el ajuste (o al montar la ejecución)
        // también cierra el recorrido, si ya se abrió.
        var cronometra = false
        var ejecucion: Ejecucion? = null
        try {
            // «Cronometrar trayectos» se lee una vez al empezar: sin él, esta conducción no crea ni detecta tramos.
            cronometra = crono != null && solicitud !is SolicitudNavegacion.Reconocimiento && cronometrar()
            if (!cronometra) grabacion.abrir()
            ejecucion = Ejecucion(grabacion, solicitud, crono.takeIf { cronometra })
            ejecucion.ejecutar()
        } finally {
            ejecucion?.cerrarNotas()
            alPausarNotas(false)
            copiloto?.cerrar()
            alertas?.cerrar()
            withContext(NonCancellable) { cerrarConduccion(grabacion, ejecucion, solicitud, cronometra) }
        }
    }

    /** Vuelca lo pendiente, cierra el recorrido y el cronometraje y avisa de lo guardado. */
    private suspend fun cerrarConduccion(
        grabacion: Grabacion,
        ejecucion: Ejecucion?,
        solicitud: SolicitudNavegacion,
        cronometra: Boolean,
    ) {
        ejecucion?.volcar()
        val id = grabacion.id
        var recorrido: Recorrido? = null
        if (id != null) {
            // Llegó al destino pedido sin cambiar de destino ni de paradas: este viaje enseña el factor.
            if (ejecucion?.llegoSinCambios() == true) recorridos.marcarLlegado(id)
            recorrido = recorridos.terminar(id)
        }
        val reconocimiento = solicitud is SolicitudNavegacion.Reconocimiento
        if (cronometra) {
            crono?.cerrar(recorrido) { id?.let { recorridos.puntos(it) }.orEmpty() }
        } else if (ejecucion != null && crono != null && !reconocimiento) {
            // Sin cronometraje no hay tramo al que anclar lo dictado: se descarta.
            ediciones?.anclarPendientes(null)
        }
        // Recorrido guardado (con sus pasadas y tramo ya cerrados): la copia automática lo recoge.
        if (recorrido != null) alGuardarRecorrido()
        // Guiado o libre de al menos 1 km (terminar ya descarta menos): el mapa enseña su resumen.
        if (recorrido != null && !reconocimiento) alTerminarViaje(recorrido)
    }

    /**
     * El recorrido de la conducción, que se abre al empezar a grabar ([abrir]): al principio sin cronometraje y, con
     * él, al dar la salida. Lo que se guarda sobre el recorrido antes de abrirlo (la llegada estimada, que llega con el
     * perfil de ritmo) espera a que exista.
     */
    private inner class Grabacion(
        private val destinoNombre: String?,
        tiempoPrevistoInicialS: Double?,
    ) {
        private var tiempoPrevistoS = tiempoPrevistoInicialS

        /** Id del recorrido abierto; null mientras no se grabe. */
        var id: Long? = null
            private set
        private var llegadaEstimadaS: Double? = null

        suspend fun abrir(): Long {
            id?.let { return it }
            val nuevo = recorridos.empezar(destinoNombre)
            id = nuevo
            tiempoPrevistoS?.let { recorridos.guardarTiempoPrevisto(nuevo, it) }
            llegadaEstimadaS?.let { recorridos.guardarLlegadaEstimada(nuevo, it) }
            return nuevo
        }

        /** Cambia el tiempo previsto (Valhalla más las esperas de las paradas, que llegan más tarde). */
        suspend fun guardarTiempoPrevisto(segundos: Double) {
            tiempoPrevistoS = segundos
            id?.let { recorridos.guardarTiempoPrevisto(it, segundos) }
        }

        suspend fun guardarLlegadaEstimada(segundos: Double) {
            llegadaEstimadaS = segundos
            id?.let { recorridos.guardarLlegadaEstimada(it, segundos) }
        }
    }

    @Suppress("TooManyFunctions") // el estado de la conducción es uno: fijaciones, recálculo y paradas lo comparten
    private inner class Ejecucion(
        private val grabacion: Grabacion,
        solicitud: SolicitudNavegacion,
        private val cronometro: SesionCrono?,
    ) {
        private val inicioMs = reloj()
        private val guia: Guia? = (solicitud as? SolicitudNavegacion.Guiada)?.let { Guia(it, frenoRecalculo()) }
        private val lote = ArrayList<PuntoRecorrido>(TAMANO_LOTE)
        private val acumulador = AcumuladorRecorrido()
        private val notas = fabricaNotas?.crear()
        private val reconocimiento = solicitud as? SolicitudNavegacion.Reconocimiento

        /** Modo libre de la bandera de «Conducir»: su cronómetro pide la cuenta atrás de salida sola. */
        private val conBandera = solicitud is SolicitudNavegacion.LibreConBandera
        private val rutaInicial = guia?.ruta
        private var alcanceEjecucion: CoroutineScope? = null
        private var perfilCargado: PerfilRitmo? = null

        /** Espera total (s) de las paradas de la ruta inicial, cuando se conoce y no es 0. */
        private var esperaInicialS: Double? = null

        /** Tiempo extra (s) por las incidencias de la DGT en la ruta inicial, al salir. */
        private var incidenciasInicialS = 0.0

        /** Tramo reconocido (cargado al empezar) o, conduciendo, el tramo actual: ahí se anclan las ediciones. */
        private val tramoActivo = MutableStateFlow<Tramo?>(null)
        private var tramoReconocido: Tramo? = null
        private var llegado = false

        /** Se cambió el destino o las paradas durante la conducción (aunque el recálculo no llegara a salir). */
        private var editada = false
        private var ultimaFijacionMs = 0L
        private var ultimaPosicion: PuntoGeo? = null

        /** Rumbo del coche en la última fijación si iba en marcha (ver [RumboDeSalida]); null parado o sin rumbo. */
        private var ultimoRumbo: Double? = null

        /** Tramo recién entrado (id y reloj de la fijación) cuyo límite de vía aún no se ha anunciado. */
        private var entradaEnTramo: Pair<String, Long>? = null

        suspend fun ejecutar() =
            coroutineScope {
                alcanceEjecucion = this
                tramoReconocido = reconocimiento?.let { tramos?.tramo(it.tramoId) }
                tramoActivo.value = tramoReconocido
                iniciarNotas()
                val vigiladas =
                    if (notas != null && ediciones != null) launch { vigilarEdiciones(notas, ediciones) } else null
                val ajustesCopiloto = copiloto?.let { launch { it.seguirAjustes() } }
                val pausaNotas = copiloto?.let { launch { it.notasEnPausa.collect { pausa -> alPausarNotas(pausa) } } }
                val datosAlertas = alertas?.arrancar(this, guia?.ruta?.puntos)
                val cuentaAtras = guia != null || conBandera
                val cargaTramos = cronometro?.arrancar(this, grabacion.id, cuentaAtrasAlEmpezar = cuentaAtras)
                if (guia != null) cronometro?.fijarRuta(guia.ruta.puntos)
                val edicion =
                    if (guia != null && ordenes != null) {
                        launch { for (orden in ordenes) editar(guia, orden, this@coroutineScope) }
                    } else {
                        null
                    }
                val cargaPerfil = guia?.let { cargarPerfil(it, this) }
                guia?.let { cargarParadas(it, this) }
                publicar(estadoActual())
                fuente.posiciones().takeWhile { procesar(it, this) }.collect()
                val trabajos =
                    listOfNotNull(
                        edicion,
                        vigiladas,
                        guia?.recalculo,
                        ajustesCopiloto,
                        pausaNotas,
                        datosAlertas,
                        cargaTramos,
                        cargaPerfil,
                        guia?.paradasJob,
                    )
                terminar(trabajos)
            }

        /** Cancela los [trabajos], cierra notas, copiloto y alertas y publica la llegada o el error. */
        private suspend fun terminar(trabajos: List<Job>) {
            trabajos.forEach { it.cancel() }
            cerrarNotas()
            copiloto?.cerrar()
            alertas?.cerrar()
            if (llegado && guia != null) {
                publicar(EstadoNavegacion.Llegada(guia.destino))
                delay(ESPERA_LLEGADA_MS)
            } else {
                publicar(EstadoNavegacion.Error(motivoSinGps))
            }
        }

        /** Guiado que llegó al destino y en el que nadie tocó el destino ni las paradas desde el inicio. */
        fun llegoSinCambios() = llegado && guia != null && !editada

        /** Las notas de la conducción: la hoja de la ruta, la del tramo reconocido o la de la carretera prevista. */
        private fun iniciarNotas() {
            val reconocido = tramoReconocido
            when {
                guia != null -> notas?.iniciarGuiado(guia.ruta.puntos)
                reconocido != null -> notas?.iniciarReconocimiento(reconocido.id, reconocido.traza)
                else -> notas?.iniciarLibre()
            }
        }

        /**
         * El perfil aprendido llega en cuanto está: inmediato si ya estaba calculado; si tarda más de
         * [PLAZO_PERFIL_MS] se empieza con el de partida y se cambia al llegar (el ritmo del viaje se conserva).
         */
        private suspend fun cargarPerfil(
            guia: Guia,
            alcance: CoroutineScope,
        ): Job {
            val rutaInicial = guia.ruta
            val carga =
                alcance.launch {
                    val perfil = perfilRitmo.perfil()
                    guia.fijarPerfil(perfil)
                    perfilCargado = perfil
                    guardarEstimacionInicial()
                }
            withTimeoutOrNull(PLAZO_PERFIL_MS) { carga.join() }
            return carga
        }

        /**
         * Lo que la vista previa enseñó al salir (con el ritmo aprendido y las esperas de las paradas): el resumen
         * compara con ello. Se llama cuando llega el perfil y cuando llegan las paradas de la ruta inicial.
         */
        private suspend fun guardarEstimacionInicial() {
            val ruta = rutaInicial ?: return
            val perfil = perfilCargado ?: return
            val factor = perfil.factorAcotado()
            val paradasS = (esperaInicialS ?: 0.0) * factor
            val previsto = TiempoRuta(ruta.tiempoEstimadoS(perfil), factor, paradasS, incidenciasInicialS)
            grabacion.guardarLlegadaEstimada(previsto.totalS)
            val total = previsto.totalS.toLong()
            registro.info(ETIQUETA_DIAGNOSTICO, "navegacion previsto_s=$total ${previsto.enRegistro()}")
        }

        /**
         * Pide en segundo plano las paradas de la ruta vigente de [guia] (la ruta se sigue con ellas en cuanto llegan).
         * Si, mientras tanto, la ruta cambió, el resultado se descarta: el recálculo ya pidió las de la nueva.
         */
        private fun cargarParadas(
            guia: Guia,
            alcance: CoroutineScope,
        ) {
            guia.paradasJob?.cancel()
            val ruta = guia.ruta
            guia.paradasJob =
                alcance.launch {
                    val paradas = paradasRuta.paradas(ruta)
                    val incidencias = valorador.incidenciasEnRuta(ruta)
                    if (guia.ruta !== ruta) return@launch
                    guia.fijarEsperas(paradas, incidencias)
                    val espera = PenalizacionParadas.segundos(paradas, 0.0)
                    if (ruta === rutaInicial) {
                        incidenciasInicialS = PenalizacionIncidencias.segundosDesde(incidencias, 0.0)
                        if (espera > 0.0) esperaInicialS = espera
                        // El previsto con que se aprende el factor personal lleva las esperas (ver la doc de la clase),
                        // no las incidencias: son de ese día.
                        if (espera > 0.0) grabacion.guardarTiempoPrevisto(ruta.tiempoS + espera)
                        // Sin esperas ni incidencias la estimación ya se guardó al llegar el perfil: no se repite.
                        if (espera > 0.0 || incidenciasInicialS > 0.0) guardarEstimacionInicial()
                    }
                }
        }

        /** Devuelve false cuando hay que dejar de recoger posiciones (llegada). */
        private suspend fun procesar(
            posicion: PosicionEstimada,
            alcance: CoroutineScope,
        ): Boolean {
            val cruda = posicion.cruda
            // Posición aproximada (fused/red bajo techo): sirve para pintar, no para grabar, sumar ni seguir la ruta.
            if (!posicion.precisa) return true
            // Velocidad y rumbo ya estimados por la fuente compartida; sin rumbo fiable, el del movimiento (lo usan
            // la predicción en libre y el sentido contrario). La velocidad estimada también va a la fijación: sin ella
            // (fused/red tras un túnel) notas y copiloto verían 0 y anticiparían lo mínimo.
            val velocidadEstimada = posicion.velocidadMs
            val fijacion =
                cruda.copy(rumboGrados = posicion.rumboGrados, velocidadMs = velocidadEstimada ?: cruda.velocidadMs)
            val ahora = reloj()
            ultimaFijacionMs = fijacion.tiempoMs
            ultimaPosicion = fijacion.punto
            ultimoRumbo = RumboDeSalida.de(fijacion.velocidadMs, fijacion.rumboGrados)
            abrirSiHaySalida()
            registrar(fijacion, ahora)
            cronometro?.alFijar(fijacion)?.forEach { copiloto?.anunciarCrono(it) }
            cronometro?.tramoActivo().let {
                if (cronometro != null &&
                    it?.id != tramoActivo.value?.id
                ) {
                    // De «sin tramo» a uno: el copiloto dice el límite de la vía en la salida (ver `hablar`).
                    if (it != null && tramoActivo.value == null) entradaEnTramo = it.id to fijacion.tiempoMs
                    tramoActivo.value = it
                }
            }
            if (guia != null) {
                val progreso = guia.situar(fijacion.punto, ahora, fijacion.tiempoMs)
                guia.vias.alcanzada(fijacion.punto)
                paradasAlcanzadas(guia, progreso, alcance)
                // Siguiendo al coche del líder, llegar a su última posición no acaba la guía: queda esperando a que el
                // seguidor recalcule hacia donde está ahora.
                llegado = progreso.llegado && !guia.destino.nombre.startsWith(SeguidorDelLider.PREFIJO_DESTINO)
                if (!llegado) {
                    notas?.posicionGuiada(progreso.progresoM, fijacion.velocidadMs)
                    vigilarSalida(guia, fijacion, alcance)
                }
            } else if (tramoReconocido != null) {
                notas?.posicionReconocimiento(fijacion)
            } else {
                notas?.posicionLibre(fijacion)
            }
            if (!llegado) {
                hablar(fijacion, velocidadEstimada)
                publicar(estadoActual())
            }
            return !llegado
        }

        /** Calcula las alertas de la fijación y le pasa al copiloto, con ellas, lo que toca decir. */
        private suspend fun hablar(
            fijacion: Fijacion,
            velocidadEstimada: Double?,
        ) {
            val vigentes = notas?.instantanea
            val progresoM = guia?.progreso?.progresoM
            val frases =
                alertas
                    ?.alFijar(
                        fijacion,
                        velocidadEstimada ?: fijacion.velocidadMs,
                        progresoM,
                        vigentes?.posicionM,
                        vigentes?.takeIf { it.origen == OrigenNotas.LIBRE }?.traza,
                    ).orEmpty()
            anunciarLimiteDeSalida()
            val calidad = CalidadPosicion(fijacion.precisionM, guia?.progreso?.distanciaALaRutaM, fijacion.tiempoMs)
            copiloto?.alFijar(vigentes, guia?.rutaVoz, progresoM, fijacion.velocidadMs, frases, calidad)
        }

        /** Al entrar en un tramo, «límite noventa» con el límite de la vía de ahora; sin límite conocido, nada. */
        private fun anunciarLimiteDeSalida() {
            val (tramoId, tInicio) = entradaEnTramo ?: return
            entradaEnTramo = null
            val limite = alertas?.limiteViaKmh ?: return
            val texto = "límite ${FrasesNota.enPalabras(limite)}"
            copiloto?.anunciarCrono(Frase("crono:limite:$tramoId:$tInicio", texto, TipoFrase.CRONO, null))
        }

        private fun vigilarSalida(
            guia: Guia,
            fijacion: Fijacion,
            alcance: CoroutineScope,
        ) {
            val progreso = checkNotNull(guia.progreso)
            val fuera =
                guia.detector.actualizar(
                    progreso.distanciaALaRutaM,
                    fijacion.tiempoMs,
                    progreso.sentidoContrario,
                )
            // Freno: 20 s entre recálculos y, en el arranque, solo con desvío claro (ver FrenoRecalculo).
            guia.freno.observar(fijacion.punto, progreso.distanciaALaRutaM, fijacion.tiempoMs)
            val lanzar = fuera && puedeRecalcular(guia, fijacion.tiempoMs)
            if (lanzar) {
                guia.freno.alRecalcular(fijacion.tiempoMs)
                val rumbo = RumboDeSalida.de(fijacion.velocidadMs, fijacion.rumboGrados)
                guia.recalculo = alcance.launch { recalcular(guia, fijacion.punto, rumbo) }
            }
            // «Recalculando» por voz solo si se recalcula de verdad más de 5 s (lo mide el copiloto): si el freno
            // descarta el aviso de salida de ruta no hay recálculo y no se dice.
            copiloto?.alRecalcular(fuera && (lanzar || guia.recalculo?.isActive == true), fijacion.tiempoMs)
        }

        /** Sin recálculo en curso, pasado el reintento y con el freno abierto. */
        private fun puedeRecalcular(
            guia: Guia,
            tiempoMs: Long,
        ): Boolean = guia.recalculo?.isActive != true && tiempoMs >= guia.reintentoMs && guia.freno.permite(tiempoMs)

        /**
         * Recalcula desde [origen] hacia el destino pasando por las paradas que [guia] tiene pendientes y se queda con
         * la ruta que elige [elegirRuta]. Si se cancela (otra edición o una parada alcanzada mientras tanto) no toca
         * el estado: quien cancela relanza.
         */
        private suspend fun recalcular(
            guia: Guia,
            origen: PuntoGeo,
            rumbo: Double?,
        ) {
            guia.recalculando = true
            publicar(estadoActual())
            val paradas = guia.paradas
            val destino = guia.destino
            val elegida = elegirRuta(guia, origen, rumbo, paradas, destino)
            if (elegida != null) {
                // Se proyecta ya la última posición: sin progreso el banner enseñaría la salida de la ruta nueva (0 m).
                guia.usar(elegida, paradas, destino, ultimaPosicion, reloj())
                notas?.nuevaRuta(elegida.puntos)
                alertas?.nuevaRuta(elegida.puntos)
                cronometro?.fijarRuta(elegida.puntos)
                alcanceEjecucion?.let { cargarParadas(guia, it) }
            } else {
                guia.reintentoMs = ultimaFijacionMs + REINTENTO_MS
                // La ruta vigente sigue sin las paradas ni el destino pedidos: vuelven a ser los de esa ruta.
                guia.paradas = guia.paradasEnRuta
                guia.destino = guia.destinoEnRuta
            }
            guia.recalculando = false
            guia.progreso?.let { paradasAlcanzadas(guia, it, null) }
            publicar(estadoActual())
        }

        /**
         * La ruta del recálculo (ver [EleccionRutaRecalculo]): la de siempre, con «Tu camino» (los puntos de paso que
         * queden por delante) si lo hay, o la que sigue la vía actual; gana la de menor tiempo personal.
         */
        private suspend fun elegirRuta(
            guia: Guia,
            origen: PuntoGeo,
            rumbo: Double?,
            paradas: List<Destino>,
            destino: Destino,
        ): Ruta? {
            val vias = if (paradas.isEmpty()) guia.vias.porDelante(origen, rumbo) else emptyList()
            val ritmo = perfilCargado ?: PerfilRitmo()
            val peticion = PeticionRecalculo(origen, rumbo, destino, paradas, guia.perfil, vias, ritmo)
            return eleccionRecalculo.elegir(peticion)
        }

        /** Aplica una orden de la UI sobre las paradas o el destino y recalcula desde la posición actual. */
        private fun editar(
            guia: Guia,
            orden: OrdenParadas,
            alcance: CoroutineScope,
        ) {
            val cambio =
                if (orden is OrdenParadas.CambiarDestino) {
                    (orden.destino != guia.destino).also { if (it) guia.destino = orden.destino }
                } else {
                    val nuevas = orden.aplicar(guia.paradas)
                    (nuevas != guia.paradas).also { if (it) guia.paradas = nuevas }
                }
            if (cambio) {
                editada = true
                // Otro destino o paradas: «Tu camino» ya no vale.
                guia.vias.puntos = emptyList()
                relanzarRecalculo(guia, alcance)
            }
        }

        private fun relanzarRecalculo(
            guia: Guia,
            alcance: CoroutineScope,
        ) {
            guia.recalculo?.cancel()
            val origen = ultimaPosicion ?: guia.ruta.puntos.first()
            val rumbo = if (ultimaPosicion != null) ultimoRumbo else null
            // Ya, sin esperar al enrutador: la UI enseña la lista nueva y «recalculando».
            guia.recalculando = true
            publicar(estadoActual())
            guia.recalculo = alcance.launch { recalcular(guia, origen, rumbo) }
        }

        /**
         * Registra las paradas que [progreso] da por alcanzadas desde la última vez: las quita de las pendientes, se lo
         * dice al copiloto y, si había un recálculo en marcha (con esa parada dentro), lo relanza. [alcance] es null
         * cuando se llama desde el propio recálculo (la ruta nueva ya parte de las pendientes).
         */
        private fun paradasAlcanzadas(
            guia: Guia,
            progreso: EstadoRuta,
            alcance: CoroutineScope?,
        ) {
            val nuevas = progreso.paradasAlcanzadas - guia.alcanzadasEnRuta
            if (nuevas <= 0) return
            repeat(nuevas) {
                val numero = guia.alcanzadasEnRuta
                guia.alcanzadasEnRuta++
                guia.paradaAlcanzada()
                copiloto?.let {
                    val frase = FrasesParada.alcanzada(guia.ruta, numero, conCruce = it.conCruce)
                    it.anunciarParada(guia.paradasHechas, frase)
                }
            }
            if (alcance != null && guia.recalculo?.isActive == true) relanzarRecalculo(guia, alcance)
        }

        /** Con cronometraje, el recorrido se abre en la primera fijación tras dar la salida (antes del cronómetro). */
        private suspend fun abrirSiHaySalida() {
            if (cronometro != null && grabacion.id == null && cronometro.conSalida) {
                cronometro.fijarRecorrido(grabacion.abrir())
            }
        }

        private suspend fun registrar(
            fijacion: Fijacion,
            ahora: Long,
        ) {
            // Sin recorrido abierto (esperando la salida) no se graba ni se suma distancia.
            if (grabacion.id == null || !acumulador.anadir(fijacion.punto)) return
            lote += PuntoRecorrido(fijacion.punto.lat, fijacion.punto.lon, ahora, fijacion.velocidadMs)
            if (lote.size >= TAMANO_LOTE) volcar()
        }

        /** Publica «sin notas» y cancela su trabajo en segundo plano; se puede llamar más de una vez. */
        fun cerrarNotas() {
            notas?.terminar()
        }

        suspend fun volcar() {
            if (lote.isEmpty()) return
            val id = grabacion.id ?: return
            val pendientes = lote.toList()
            lote.clear()
            recorridos.anadirPuntos(id, pendientes)
        }

        private fun estadoActual(): EstadoNavegacion =
            guia?.estado() ?: EstadoNavegacion.Libre(inicioMs, acumulador.distanciaM, tramoReconocido?.id)

        /**
         * Lleva a las notas las ediciones que valen ahora: las del tramo activo (en metros de su traza, convertidas a
         * coordenada) y las dictadas sin tramo (ya con la suya), en el orden en que se hicieron.
         */
        @OptIn(ExperimentalCoroutinesApi::class)
        private suspend fun vigilarEdiciones(
            notas: NotasSesion,
            ediciones: RepositorioEdiciones,
        ) {
            tramoActivo
                .flatMapLatest { tramo ->
                    val trazado = tramo?.let { RutaMedida(it.traza) }
                    val delTramo = tramo?.let { ediciones.observarDeTramo(it.id) } ?: flowOf(emptyList())
                    combine(delTramo, ediciones.observarPendientes()) { guardadas, sinTramo ->
                        val ancladas =
                            guardadas.mapNotNull { e ->
                                trazado?.let { EdicionEnMapa(it.puntoEn(e.posicionM), e.accion, e.marcaTiempoMs) }
                            }
                        ancladas +
                            sinTramo.mapNotNull { e ->
                                e.posicion?.let { EdicionEnMapa(it, e.accion, e.marcaTiempoMs) }
                            }
                    }
                }.collect { notas.fijarEdiciones(it) }
        }
    }

    companion object {
        /** Puntos por escritura en Room (~30 s): menos transacciones con la pantalla apagada. */
        const val TAMANO_LOTE = 30

        /** Nombre con que se graba el recorrido de una pasada de reconocimiento. */
        const val NOMBRE_RECONOCIMIENTO = "Reconocimiento"

        const val ESPERA_LLEGADA_MS = 10_000L
        const val REINTENTO_MS = 10_000L

        /** Lo máximo que se espera, al empezar a guiar, al perfil de ritmo antes de seguir sin él. */
        const val PLAZO_PERFIL_MS = 300L
    }
}
