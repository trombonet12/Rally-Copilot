package app.trombito.rallycopilot.data.ruta

import app.trombito.rallycopilot.data.datosmapa.EsperaDatosSembrados
import app.trombito.rallycopilot.data.diagnostico.ETIQUETA_DIAGNOSTICO
import app.trombito.rallycopilot.data.region.RegionActiva
import app.trombito.rallycopilot.data.vias.FuenteVias
import app.trombito.rallycopilot.di.DispatcherIo
import app.trombito.rallycopilot.domain.diagnostico.RegistroDiagnostico
import app.trombito.rallycopilot.domain.ritmo.ProveedorPerfilRitmo
import app.trombito.rallycopilot.domain.ritmo.SinPerfilRitmo
import app.trombito.rallycopilot.domain.ruta.Enrutador
import app.trombito.rallycopilot.domain.ruta.PerfilRuta
import app.trombito.rallycopilot.domain.ruta.ResultadoRuta
import app.trombito.rallycopilot.domain.ruta.ViasConocidas
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.ruta.ComparadorRutas
import app.trombito.rallycopilot.motor.ruta.CorrectorRotondas
import app.trombito.rallycopilot.motor.ruta.LectorRutaValhalla
import app.trombito.rallycopilot.motor.ruta.PerfilRitmo
import app.trombito.rallycopilot.motor.ruta.PuntuacionCurvas
import app.trombito.rallycopilot.motor.ruta.Ruta
import app.trombito.rallycopilot.motor.ruta.RutaInvalida
import app.trombito.rallycopilot.motor.ruta.TipoManiobra
import com.valhalla.valhalla.ValhallaException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.IdentityHashMap
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Enrutador offline con Valhalla sobre `filesDir/mapa/valhalla-<región>.tar` (`valhalla-mallorca.tar` en las releases
 * anteriores). El motor se abre en la primera petición y se reabre si el tar cambia (nueva versión de los datos); las
 * peticiones se atienden de una en una en IO. Antes de mirar el tar espera a que termine la siembra de los datos del
 * APK.
 */
@Singleton
@Suppress("LongParameterList", "TooManyFunctions") // colaboradores del motor; una función por paso del cálculo
class EnrutadorValhalla internal constructor(
    private val ubicacionTar: () -> File,
    private val fabrica: FabricaMotorRutas,
    private val dispatcher: CoroutineDispatcher,
    private val reloj: () -> Long,
    private val siembra: EsperaDatosSembrados = EsperaDatosSembrados.Ninguna,
    private val vias: FuenteVias? = null,
    private val conocidas: ViasConocidas = ViasConocidas.Ninguna,
    private val perfilRitmo: ProveedorPerfilRitmo = SinPerfilRitmo,
    private val valorador: ValoradorRuta = ValoradorRuta.SOLO_RITMO,
    private val registro: RegistroDiagnostico = RegistroDiagnostico.Nulo,
) : Enrutador {
    @Suppress("LongParameterList") // los mismos colaboradores, con el tar como archivo fijo (tests)
    internal constructor(
        tar: File,
        fabrica: FabricaMotorRutas,
        dispatcher: CoroutineDispatcher,
        reloj: () -> Long,
        siembra: EsperaDatosSembrados = EsperaDatosSembrados.Ninguna,
        vias: FuenteVias? = null,
        conocidas: ViasConocidas = ViasConocidas.Ninguna,
        perfilRitmo: ProveedorPerfilRitmo = SinPerfilRitmo,
        valorador: ValoradorRuta = ValoradorRuta.SOLO_RITMO,
        registro: RegistroDiagnostico = RegistroDiagnostico.Nulo,
    ) : this({ tar }, fabrica, dispatcher, reloj, siembra, vias, conocidas, perfilRitmo, valorador, registro)

    @Inject
    constructor(
        region: RegionActiva,
        fabrica: FabricaMotorRutas,
        @DispatcherIo dispatcher: CoroutineDispatcher,
        siembra: EsperaDatosSembrados,
        vias: FuenteVias,
        conocidas: ViasConocidas,
        perfilRitmo: ProveedorPerfilRitmo,
        valorador: ValoradorRuta,
        registro: RegistroDiagnostico,
    ) : this(
        { region.archivo("valhalla", "tar") },
        fabrica,
        dispatcher,
        System::nanoTime,
        siembra,
        vias,
        conocidas,
        perfilRitmo,
        valorador,
        registro,
    )

    private val tar: File get() = ubicacionTar()

    private val cerrojo = Mutex()
    private var motor: MotorRutas? = null
    private var modificadoDelMotor = 0L
    private val cerrojoCache = Any()
    private var ultima: Pair<Solicitud, Candidatas>? = null

    override suspend fun ruta(
        origen: PuntoGeo,
        destino: PuntoGeo,
        perfil: PerfilRuta,
    ): ResultadoRuta = rutaConParadas(origen, emptyList(), destino, perfil)

    /** Igual que [ruta] con las [paradas] intermedias como locations de tipo break (una leg por tramo). */
    override suspend fun rutaConParadas(
        origen: PuntoGeo,
        paradas: List<PuntoGeo>,
        destino: PuntoGeo,
        perfil: PerfilRuta,
    ): ResultadoRuta = resolver(origen, paradas, destino, perfil, medirSiempre = false, rumbo = null)

    /** Como [rutaConParadas] saliendo hacia [rumboOrigenGrados] (heading de Valhalla en el primer location). */
    override suspend fun rutaConParadas(
        origen: PuntoGeo,
        paradas: List<PuntoGeo>,
        destino: PuntoGeo,
        perfil: PerfilRuta,
        rumboOrigenGrados: Double?,
    ): ResultadoRuta = resolver(origen, paradas, destino, perfil, medirSiempre = false, rumbo = rumboOrigenGrados)

    override suspend fun rutaMedida(
        origen: PuntoGeo,
        paradas: List<PuntoGeo>,
        destino: PuntoGeo,
        perfil: PerfilRuta,
    ): ResultadoRuta = resolver(origen, paradas, destino, perfil, medirSiempre = true, rumbo = null)

    /**
     * Una sola petición rápida con los [pasoPor] como locations `through`; sin variantes ni selector. La usa el
     * recálculo para la ruta que sigue la vía actual. Mide las curvas.
     */
    override suspend fun rutaPorCamino(
        origen: PuntoGeo,
        pasoPor: List<PuntoGeo>,
        destino: PuntoGeo,
        rumboOrigenGrados: Double?,
    ): ResultadoRuta {
        val resultado =
            calcular(
                origen,
                destino,
                VarianteRuta.RAPIDA,
                excluirTuneles = false,
                rumbo = rumboOrigenGrados,
                pasoPor = pasoPor,
            )
        if (resultado !is ResultadoRuta.Ok) return resultado
        val curvasM = withContext(dispatcher) { PuntuacionCurvas.medir(resultado.ruta.puntos).curvasM }
        return resultado.copy(curvasM = curvasM)
    }

    /**
     * Valhalla no tiene coste de curvatura, así que [PerfilRuta.EQUILIBRADA] y [PerfilRuta.SINUOSA] salen de calcular
     * varias [VarianteRuta] y elegir con [SelectorPerfiles] según los metros de curvas de cada una. Las candidatas de
     * una misma petición se calculan una vez y se comparten entre los tres perfiles (la última petición queda en
     * memoria): si dos perfiles eligen la misma ruta devuelven la misma, sin recalcular ni remedir. La rápida es un
     * único cálculo, sin esperar a las demás. `calculoMs` es el de todos los cálculos hechos hasta ese momento.
     * Sin la rápida (sin datos o sin camino) no hay referencia y se devuelve su resultado.
     */
    private suspend fun resolver(
        origen: PuntoGeo,
        paradas: List<PuntoGeo>,
        destino: PuntoGeo,
        perfil: PerfilRuta,
        medirSiempre: Boolean,
        rumbo: Double?,
    ): ResultadoRuta {
        val candidatas = candidatasDe(Solicitud(origen, paradas, destino, tar.lastModified(), rumbo))
        val rapida = candidatas.rapida()
        return when {
            rapida !is ResultadoRuta.Ok -> {
                rapida
            }

            perfil != PerfilRuta.MAS_RAPIDA || conocidas.hayHistorial() || candidatas.penalizada(rapida.ruta) -> {
                elegirVariante(perfil, candidatas, rapida)
            }

            medirSiempre -> {
                rapida.copy(curvasM = candidatas.curvasDe(rapida.ruta))
            }

            else -> {
                rapida
            }
        }
    }

    private suspend fun elegirVariante(
        perfil: PerfilRuta,
        candidatas: Candidatas,
        rapida: ResultadoRuta.Ok,
    ): ResultadoRuta {
        // Cada candidata se valora a la vez: las paradas y las incidencias de una no esperan a las de otra.
        val medidas =
            coroutineScope {
                (listOf(rapida.ruta) + candidatas.otras()).map { async { candidatas.medida(it) } }.awaitAll()
            }
        val eleccion = SelectorPerfiles.elegirConDetalle(perfil, medidas.first(), medidas.drop(1))
        val elegida = eleccion.elegida
        registro.info(
            ETIQUETA_DIAGNOSTICO,
            "eleccion candidatas=${medidas.size} elegida=${medidas.indexOf(elegida)} perfil=${perfil.name} " +
                (elegida.valoracion?.enRegistro() ?: "personal_s=${elegida.tiempoPersonalS.toLong()}"),
        )
        lineasCandidatas(medidas, elegida).forEach { registro.info(ETIQUETA_DIAGNOSTICO, it) }
        registro.info(ETIQUETA_DIAGNOSTICO, lineaConocidas(medidas, eleccion, conocidas.hayHistorial()))
        return ResultadoRuta.Ok(elegida.ruta, candidatas.calculoMs(), elegida.curvasM)
    }

    private fun candidatasDe(solicitud: Solicitud): Candidatas =
        synchronized(cerrojoCache) {
            ultima?.takeIf { it.first == solicitud }?.second
                ?: Candidatas(solicitud).also { ultima = solicitud to it }
        }

    private data class Solicitud(
        val origen: PuntoGeo,
        val paradas: List<PuntoGeo>,
        val destino: PuntoGeo,
        val modificadoDelTar: Long,
        val rumbo: Double? = null,
    )

    /**
     * Las rutas candidatas de una [Solicitud], calculadas bajo demanda y guardadas solo si salieron bien (un error se
     * reintenta en la siguiente llamada). Cada cálculo y cada medida van bajo su propio cerrojo para que pedir la
     * rápida no espere a las demás variantes.
     */
    private inner class Candidatas(
        private val s: Solicitud,
    ) {
        private val cerrojoRapida = Mutex()
        private val cerrojoOtras = Mutex()
        private val cerrojoMedidas = Mutex()
        private var rapidaOk: ResultadoRuta.Ok? = null
        private var otrasRutas: List<Ruta>? = null
        private val medidas = HashMap<Ruta, Double>()
        private val cerrojoConocidos = Mutex()
        private val conocidosMedidos = HashMap<Ruta, Double>()

        private val totalMs = AtomicLong()

        fun calculoMs(): Long = totalMs.get()

        /** Un cálculo de la solicitud: mismos puntos, paradas y rumbo de salida; solo cambia la variante. */
        private suspend fun pedir(variante: VarianteRuta): ResultadoRuta =
            calcular(s.origen, s.destino, variante, excluirTuneles = false, paradas = s.paradas, rumbo = s.rumbo)

        suspend fun rapida(): ResultadoRuta =
            cerrojoRapida.withLock {
                rapidaOk ?: pedir(VarianteRuta.RAPIDA).also {
                    if (it is ResultadoRuta.Ok) {
                        totalMs.addAndGet(it.calculoMs)
                        rapidaOk = it
                    }
                }
            }

        /**
         * Las variantes que han dado ruta, sin la rápida y sin repetir rutas iguales entre sí ni a la rápida; iguales
         * por geometría ([ComparadorRutas]), no solo por tener los mismos puntos.
         */
        suspend fun otras(): List<Ruta> =
            cerrojoOtras.withLock {
                otrasRutas ?: calcularOtras().also { otrasRutas = it }
            }

        private suspend fun calcularOtras(): List<Ruta> {
            val rutaRapida = rapidaOk?.ruta
            val resultados =
                (
                    listOf(
                        pedir(VarianteRuta.POCAS_AUTOVIAS),
                        calcularConTuneles(s.origen, s.destino, VarianteRuta.SINUOSA, s.paradas, s.rumbo),
                        pedir(VarianteRuta.MUY_SINUOSA),
                    ) + porConocidas(rutaRapida)
                ).filterIsInstance<ResultadoRuta.Ok>()
            totalMs.addAndGet(resultados.sumOf { it.calculoMs })
            val distintas = ArrayList<Ruta>()
            for (ruta in resultados.map { it.ruta }) {
                val repetida = rutaRapida?.let { ComparadorRutas.sonIguales(ruta, it) } == true
                if (!repetida && distintas.none { ComparadorRutas.sonIguales(ruta, it) }) distintas += ruta
            }
            return distintas
        }

        /**
         * Rutas rápidas forzadas por vías que Joan conoce junto a la [rapida] (decisión de Joan, 2026-12-20): una por
         * cada paso de [ViasConocidas.pasosPorConocidas], con su rumbo. Solo sin paradas (con ellas el orden de los
         * puntos de paso no está claro). Son candidatas más: el selector las valora y las limita con sus topes.
         */
        private suspend fun porConocidas(rapida: Ruta?): List<ResultadoRuta> {
            val pasos =
                if (rapida == null || s.paradas.isNotEmpty()) {
                    emptyList()
                } else {
                    withContext(dispatcher) { conocidas.pasosPorConocidas(rapida.puntos) }
                }
            return pasos.map {
                calcular(
                    s.origen,
                    s.destino,
                    VarianteRuta.RAPIDA,
                    excluirTuneles = false,
                    rumbo = s.rumbo,
                    pasoPor = listOf(it.punto),
                    rumbosPaso = listOf(it.rumboGrados),
                )
            }
        }

        /** [ruta] con sus metros de curvas y de vías ya conducidas y el tiempo que Joan tardaría en hacerla. */
        suspend fun medida(ruta: Ruta): Candidata {
            val valoracion = valoracionDe(ruta)
            return Candidata(ruta, curvasDe(ruta), conocidosDe(ruta), valoracion.totalS, valoracion)
        }

        /**
         * Si a [ruta] le pesa algo que Valhalla no ve (esperas de semáforos y stops, incidencias, una carretera
         * cortada): entonces vale la pena mirar otras candidatas aunque Joan no tenga historial.
         */
        suspend fun penalizada(ruta: Ruta): Boolean =
            valoracionDe(ruta).let { it.paradasS > 0.0 || it.incidenciasS > 0.0 || it.cortada }

        private val cerrojoValoraciones = Mutex()
        private val valoraciones = IdentityHashMap<Ruta, TiempoRuta>()

        /**
         * El tiempo personal de [ruta] con sus partes; se valora una sola vez por ruta y solicitud. El cerrojo solo
         * protege el mapa: valorar (paradas, incidencias) va fuera, para que no se hagan cola las candidatas.
         */
        private suspend fun valoracionDe(ruta: Ruta): TiempoRuta {
            cerrojoValoraciones.withLock { valoraciones[ruta] }?.let { return it }
            val valorada = valorador.valorar(ruta, perfil())
            cerrojoValoraciones.withLock { valoraciones[ruta] = valorada }
            return valorada
        }

        private val cerrojoPerfil = Mutex()
        private var perfilAprendido: PerfilRitmo? = null

        /**
         * El perfil de ritmo de Joan, el mismo para todas las candidatas de la solicitud. La primera vez puede tardar
         * (analiza todos los recorridos): pasado [ESPERA_PERFIL_MS] se mide con el de partida y la solicitud se queda
         * con él.
         */
        private suspend fun perfil(): PerfilRitmo =
            cerrojoPerfil.withLock {
                perfilAprendido ?: (withTimeoutOrNull(ESPERA_PERFIL_MS) { perfilRitmo.perfil() } ?: PerfilRitmo())
                    .also { perfilAprendido = it }
            }

        /** Metros de [ruta] sobre vías conducidas; como las curvas, se miden una sola vez por ruta. */
        private suspend fun conocidosDe(ruta: Ruta): Double =
            cerrojoConocidos.withLock {
                conocidosMedidos[ruta]
                    ?: withContext(dispatcher) { conocidas.metrosConocidos(ruta.puntos) }
                        .also { conocidosMedidos[ruta] = it }
            }

        /** Metros de curvas de [ruta]; una ruta ya medida (o igual a otra) no se mide otra vez. */
        suspend fun curvasDe(ruta: Ruta): Double =
            cerrojoMedidas.withLock {
                medidas[ruta] ?: withContext(dispatcher) { PuntuacionCurvas.medir(ruta.puntos).curvasM }.also {
                    medidas[ruta] = it
                }
            }
    }

    /**
     * [calcular] con `exclude_tunnels` primero (sube por el Coll de Sóller, no por el túnel). Si esa ruta falla (p. ej.
     * 442 «no path» por los túneles de la Ma-10) o mide más de [FACTOR_MAXIMO_RODEO] veces la de sin exclusión, se
     * devuelve la de sin exclusión. Coste: con la exclusión correcta se calculan dos rutas (la normal solo para
     * comparar longitudes) y `calculoMs` suma ambas.
     */
    internal suspend fun calcularConTuneles(
        origen: PuntoGeo,
        destino: PuntoGeo,
        variante: VarianteRuta,
        paradas: List<PuntoGeo> = emptyList(),
        rumbo: Double? = null,
    ): ResultadoRuta {
        val excluida = calcular(origen, destino, variante, excluirTuneles = true, paradas = paradas, rumbo = rumbo)
        if (excluida !is ResultadoRuta.Ok) {
            return calcular(origen, destino, variante, excluirTuneles = false, paradas = paradas, rumbo = rumbo)
        }
        val normal = calcular(origen, destino, variante, excluirTuneles = false, paradas = paradas, rumbo = rumbo)
        val total = excluida.calculoMs + ((normal as? ResultadoRuta.Ok)?.calculoMs ?: 0L)
        return when {
            normal !is ResultadoRuta.Ok -> excluida
            excluida.ruta.longitudM > FACTOR_MAXIMO_RODEO * normal.ruta.longitudM -> normal.copy(calculoMs = total)
            else -> excluida.copy(calculoMs = total)
        }
    }

    /**
     * Un único cálculo; [excluirTuneles] es la hard exclusion de Valhalla y puede dejar la ruta sin solución.
     * [conRotondas] false se salta el ordinal de las rotondas (el camino por el pack base solo se usa para ver por
     * dónde cruza de una región a otra y no necesita el grafo de vías).
     */
    internal suspend fun calcular(
        origen: PuntoGeo,
        destino: PuntoGeo,
        variante: VarianteRuta,
        excluirTuneles: Boolean,
        paradas: List<PuntoGeo> = emptyList(),
        rumbo: Double? = null,
        pasoPor: List<PuntoGeo> = emptyList(),
        conRotondas: Boolean = true,
        rumbosPaso: List<Double?> = emptyList(),
    ): ResultadoRuta =
        withContext(dispatcher) {
            siembra.esperar()
            if (!tar.isFile) return@withContext ResultadoRuta.SinDatos
            val opciones = OpcionesPeticion(excluirTuneles, paradas, rumbo, pasoPor, rumbosPaso)
            val peticion = PeticionRuta.json(origen, destino, variante, opciones)
            cerrojo.withLock {
                val inicio = reloj()
                try {
                    val json = motorActual().rutaJson(peticion)
                    val leida = LectorRutaValhalla.leer(json)
                    val ruta = if (conRotondas) conOrdinalesDeRotonda(leida) else leida
                    ResultadoRuta.Ok(ruta, (reloj() - inicio) / NANOS_POR_MS)
                } catch (e: ValhallaException) {
                    ResultadoRuta.Error(e.message ?: "Valhalla no pudo calcular la ruta")
                } catch (e: RutaInvalida) {
                    ResultadoRuta.Error(e.message ?: "Respuesta de ruta no válida")
                } catch (e: IllegalStateException) {
                    ResultadoRuta.Error("No se pudo abrir el motor de rutas: ${e.message}")
                } catch (e: UnsatisfiedLinkError) {
                    ResultadoRuta.Error("Motor de rutas no disponible en este dispositivo: ${e.message}")
                }
            }
        }

    /**
     * Valhalla 3.9.1 da siempre 2 en `roundabout_exit_count`: el número de salida de cada rotonda se cuenta sobre el
     * grafo local de vías (ver [CorrectorRotondas]). Sin vías instaladas o si la rotonda no se resuelve queda sin
     * ordinal y se canta sin él.
     */
    private suspend fun conOrdinalesDeRotonda(ruta: Ruta): Ruta {
        val hayRotondas = ruta.maniobras.any { it.tipo == TipoManiobra.ROTONDA_ENTRADA }
        val grafo = if (hayRotondas) grafoDeLaRuta(ruta) else null
        return if (grafo == null) ruta else CorrectorRotondas.aplicar(ruta, grafo)
    }

    /**
     * El grafo de las vías del pasillo de [ruta] ([FuenteVias.datosParaRuta]: con varias regiones instaladas solo las
     * teselas que toca, no todas las regiones en RAM). Causa raíz de los cierres de la 2.4 al buscar una ruta con
     * rotonda: `datos()` cargaba e indexaba todas las vías instaladas y agotaba el heap de 256 MB (OutOfMemoryError,
     * que no es `Exception`). Si aun así falta memoria, la ruta sale sin ordinal de rotonda en vez de cerrar la app.
     */
    @Suppress("SwallowedException")
    private suspend fun grafoDeLaRuta(ruta: Ruta) =
        try {
            vias?.datosParaRuta(ruta.puntos, MARGEN_ROTONDAS_M)?.grafo
        } catch (e: OutOfMemoryError) {
            registro.aviso(ETIQUETA_DIAGNOSTICO, "ruta sin ordinal de rotonda: sin memoria para las vias")
            null
        }

    /**
     * Cierra el motor y suelta el tar mapeado (otra región pasa a ser la activa). La siguiente petición lo reabre. Va
     * bajo el cerrojo: espera a que termine el cálculo en curso.
     */
    internal suspend fun liberar() {
        cerrojo.withLock {
            motor?.close()
            motor = null
        }
    }

    /** Abre el motor o lo reabre si el tar ha cambiado desde que se abrió. Llamar con el cerrojo tomado. */
    private fun motorActual(): MotorRutas {
        val modificado = tar.lastModified()
        motor?.let { abierto ->
            if (modificado == modificadoDelMotor) return abierto
            motor = null
            abierto.close()
        }
        return fabrica.crear(tar).also {
            motor = it
            modificadoDelMotor = modificado
        }
    }

    companion object {
        private const val NANOS_POR_MS = 1_000_000L
        internal const val FACTOR_MAXIMO_RODEO = 1.6

        /** Margen (m) a cada lado de la ruta de las vías con las que se numeran las rotondas. */
        private const val MARGEN_ROTONDAS_M = 300.0

        /** Lo máximo que se espera al perfil de ritmo para medir el tiempo personal; pasado, el de partida. */
        private const val ESPERA_PERFIL_MS = 1_500L
    }
}
