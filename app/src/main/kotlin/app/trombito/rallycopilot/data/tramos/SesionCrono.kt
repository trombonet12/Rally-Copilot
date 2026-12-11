package app.trombito.rallycopilot.data.tramos

import android.database.sqlite.SQLiteException
import app.trombito.rallycopilot.data.recorridos.PuntoRecorrido
import app.trombito.rallycopilot.data.recorridos.Recorrido
import app.trombito.rallycopilot.data.rejilla.SeguimientoCeldas
import app.trombito.rallycopilot.domain.tramos.ClaseCrono
import app.trombito.rallycopilot.domain.tramos.CronoEnCurso
import app.trombito.rallycopilot.domain.tramos.FantasmaEnCurso
import app.trombito.rallycopilot.domain.tramos.OrigenPasada
import app.trombito.rallycopilot.domain.tramos.ParcialCrono
import app.trombito.rallycopilot.domain.tramos.PasadaDeSeccion
import app.trombito.rallycopilot.domain.tramos.RepositorioTramos
import app.trombito.rallycopilot.domain.tramos.ResultadoCrono
import app.trombito.rallycopilot.domain.tramos.SubtramoResultado
import app.trombito.rallycopilot.domain.tramos.SubtramoVivo
import app.trombito.rallycopilot.domain.tramos.TipoCorte
import app.trombito.rallycopilot.domain.tramos.TipoFantasma
import app.trombito.rallycopilot.domain.tramos.TipoTramo
import app.trombito.rallycopilot.domain.tramos.TramoCronometrado
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.geo.distanciaRecorrido
import app.trombito.rallycopilot.motor.tramos.Cobertura
import app.trombito.rallycopilot.motor.tramos.Cronometro
import app.trombito.rallycopilot.motor.tramos.Delta
import app.trombito.rallycopilot.motor.tramos.DetectorSubtramo
import app.trombito.rallycopilot.motor.tramos.DetectorTramo
import app.trombito.rallycopilot.motor.tramos.EventoCrono
import app.trombito.rallycopilot.motor.tramos.EventoTramo
import app.trombito.rallycopilot.motor.tramos.Fantasma
import app.trombito.rallycopilot.motor.tramos.Pasada
import app.trombito.rallycopilot.motor.tramos.PasadaMedia
import app.trombito.rallycopilot.motor.tramos.SubtramoHecho
import app.trombito.rallycopilot.motor.tramos.Tramo
import app.trombito.rallycopilot.motor.tramos.TramoDesdeRecorrido
import app.trombito.rallycopilot.motor.velocidad.Fijacion
import app.trombito.rallycopilot.motor.voz.Frase
import app.trombito.rallycopilot.motor.voz.TipoFrase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.abs

/** El coche de la [pasada]; null sin ella o si sus marcas no sirven (no debe romper el cronómetro). */
private fun fantasmaDe(
    tramo: Tramo,
    pasada: Pasada?,
): Fantasma? = pasada?.takeIf { it.tramoId == tramo.id && it.tiempos.size >= 2 }?.let { Fantasma(tramo, it) }

/**
 * El cronometraje de una conducción (libre o guiada). Al [arrancar] carga una vez los tramos guardados con su mejor
 * pasada (en segundo plano: hasta entonces no se detecta nada) y en cada fijación ([alFijar]) alimenta al
 * [DetectorTramo], publica un [CronoEnCurso] y devuelve las frases CRONO que tocan (delta acumulado al cerrar cada
 * sector y en meta, solo del tramo más reciente en que se entró y solo si tiene mejor pasada con la que comparar).
 * La salida es siempre manual (decisión H33): al [arrancar] la sesión queda «lista» ([CronoEnCurso.enMarcha] false, sin
 * tiempo, [CronoEnCurso.esperaSalidaManual] true) y hasta que [darSalida] fija la salida (tras la cuenta atrás de
 * luces y voz) no se detectan tramos ni subtramos (ni, por tanto, hay fantasmas ni pasadas), el cronómetro no cuenta y
 * [conSalida] es false (la sesión de navegación no graba el recorrido). Sin tramo conocido publica entonces el
 * cronómetro de la conducción desde la salida; el tramo que se crea del recorrido tampoco incluye nada anterior. No es
 * concurrente: se usa desde la corrutina de la sesión (salvo [darSalida], que viene de la UI). Nunca registra
 * coordenadas.
 *
 * Cada pasada completada se guarda en cuanto se cruza la meta (en segundo plano, ligada al recorrido de la
 * conducción en curso y a su intervalo de puntos) y el resultado se republica con el `tramoId` y el `pasadaId` para
 * abrir su análisis; si el guardado falla se queda sin ids y la conducción sigue (al [cerrar] se reintenta). Al
 * [cerrar] espera a esos guardados y, si el recorrido mide un kilómetro o más (regla de los recorridos), crea con él un
 * tramo nuevo y su primera pasada, salvo que ya coincida más de [UMBRAL_COINCIDENCIA] con un tramo completado durante
 * la conducción (su pasada ya queda guardada: no se duplica el tramo).
 *
 * Además cronometra cualquier trozo de un kilómetro o más de un tramo guardado, en su sentido ([DetectorSubtramo]):
 * publica el subtramo en marcha ([CronoEnCurso.subtramo], solo si no hay un tramo completo vivo) y, al cerrarse cada
 * trozo, lo guarda (en segundo plano, como las pasadas), publica [CronoEnCurso.ultimoSubtramo] y, si tiene referencia,
 * dice una frase CRONO corta («subtramo, menos tres»). Al [cerrar] cierra el detector y guarda lo que quedaba abierto.
 *
 * Los tramos de vía ([TipoTramo.VIA], trozos de carretera de otros viajes) se detectan y cronometran como los demás;
 * si hay varios en marcha, el panel muestra el de vía cuya meta queda más cerca por delante y, sin ninguno, el último
 * en que se entró (el tramo-viaje sigue cronometrando y guardando su pasada). Los subtramos solo se cronometran sobre
 * tramos-viaje. Al [cerrar], tras crear el tramo del viaje, [trocear] lo trocea en tramos de vía en segundo plano
 * (sin esperarlo).
 *
 * Por debajo, y solo desde la salida, [celdas] sigue por qué celda de la rejilla del grupo se va (H41: puesto
 * provisional del HUD y sesión en vivo); no afecta al cronómetro ni al estado publicado.
 *
 * En guiado ([fijarRuta]) siempre hay fantasma si se conoce algo de la ruta: lo conocido de ella, de la primera a la
 * última parte (tu mejor viaje anterior que la cubra, combinado por trozos con los tramos de vía conocidos; los
 * huecos entre conocidos se rellenan a la velocidad media vecina), forma una sección ([SeccionViva]): un tramo virtual
 * («ruta») que se detecta al cruzar su salida y se cronometra como cualquier tramo. Su pasada real se guarda al
 * cruzar su meta ([RepositorioTramos.guardarPasadaDeSeccion], tabla aparte: no es pasada de ningún tramo). Un solo
 * cronómetro, un solo panel y un solo «Fin de tramo» (al cruzar su meta), con dos fantasmas: el récord (la pasada real
 * más rápida de la sección si se completó entera alguna vez y, si no, lo mejor de cada trozo: el ideal) y la media.
 * Por debajo cada tramo de vía se sigue cronometrando y guardando por su cuenta al cruzar su meta (récords sueltos)
 * y, dentro de la sección, solo anota un parcial de ella. Al [cerrar], un viaje guiado que
 * repite al menos [UMBRAL_COINCIDENCIA] de un viaje anterior en su sentido suma su pasada a ese viaje. Un tramo de vía
 * que ha crecido y aún no tiene pasada completa usa como referencia el fantasma ideal de sus trozos
 * ([RepositorioTramos.pasadasDeSector]). En libre solo se cronometran los tramos conocidos de vía.
 */
@Suppress("TooManyFunctions", "LongParameterList", "LargeClass") // el estado de una conducción y sus colaboradores
class SesionCrono(
    private val repositorio: RepositorioTramos,
    private val publicar: (CronoEnCurso?) -> Unit,
    private val ahoraMs: () -> Long,
    private val nuevoId: () -> String = { UUID.randomUUID().toString() },
    private val alFallar: (Throwable) -> Unit = {},
    private val nombrar: suspend (List<PuntoGeo>) -> String? = { null },
    private val anclarEdiciones: suspend (Tramo?) -> Unit = {},
    private val trocear: suspend (Long, List<PuntoRecorrido>) -> Unit = { _, _ -> },
    private val celdas: SeguimientoCeldas? = null,
) {
    /** Un tramo en que se ha entrado y aún no se ha completado ni abandonado. */
    private class Vivo(
        val tramo: Tramo,
        val inicioFijacionMs: Long,
        val inicioMs: Long,
        val mejor: Pasada?,
        /** La pasada media de las del tramo; null con menos de dos pasadas completas (sería el propio récord). */
        val media: Pasada? = null,
    ) {
        /** El coche de la mejor pasada; null sin ella o si sus marcas no sirven (no debe romper el cronómetro). */
        val fantasma: Fantasma? = fantasmaDe(tramo, mejor)

        /** El coche de la pasada media; null sin ella o si sus marcas no sirven. */
        val fantasmaMedia: Fantasma? = fantasmaDe(tramo, media)
        val parciales = ArrayList<ParcialCrono>()
        val idPasada: String get() = inicioFijacionMs.toString()
    }

    /**
     * Una pasada hecha: [inicioMs] epoch de su salida y [desdeMs] el inicio de su intervalo de puntos, también en epoch
     * (el reloj de `PuntoRecorrido.tiempoMs`, contra el que se compara al trocear), no en el de las fijaciones.
     */
    private class Completada(
        val pasada: Pasada,
        val inicioMs: Long,
        val desdeMs: Long,
    ) {
        val hastaMs: Long get() = desdeMs + pasada.totalMs

        /** Id de la pasada en la base una vez guardada; null mientras no (o si el guardado falló). */
        @Volatile var idGuardada: Long? = null
        var guardado: Job? = null
    }

    /** Lo último que se cerró: un tramo suelto o, con [completada] null, una sección entera (sin id de pasada). */
    private class Terminado(
        val completada: Completada?,
        val tramo: TramoCronometrado,
        val resultado: ResultadoCrono,
        val parciales: List<ParcialCrono>,
    )

    /** Epoch de la salida (la fija [darSalida]); null mientras la sesión espera la cuenta atrás. */
    @Volatile private var salidaEpochMs: Long? = null

    /** Si el estado «listo» pide la cuenta atrás sola (conducción guiada); ver [CronoEnCurso.cuentaAtrasAlEmpezar]. */
    private var cuentaAtrasAlEmpezar = false
    private var ultimaFijacion: Fijacion? = null
    private var detector: DetectorTramo? = null

    @Volatile private var detectorSubtramos: DetectorSubtramo? = null
    private var subtramoVivo: SubtramoVivo? = null

    /** Fantasma y parciales del subtramo en marcha (los del trozo de la referencia). */
    private val seguimientoSubtramo = SeguimientoSubtramo { catalogo[it] }
    private var ultimoSubtramo: SubtramoResultado? = null
    private val guardadosSubtramo = ArrayList<Job>()
    private val guardadosSeccion = CopyOnWriteArrayList<Job>()

    /** Pasadas reales de secciones completas por clave (la más rápida primero); la de esta conducción se les suma. */
    @Volatile private var pasadasSeccion: Map<String, List<PasadaDeSeccion>> = emptyMap()

    /** Epoch en que se recibió la última fijación: referencia para fechar los inicios de los subtramos. */
    private var ultimoEpochMs = 0L

    @Volatile private var catalogo: Map<String, Tramo> = emptyMap()
    private var tipos: Map<String, TipoTramo> = emptyMap()
    private val mejores = HashMap<String, Pasada>()

    /** Fantasma ideal (lo mejor de cada trozo) de los tramos crecidos que aún no tienen pasada completa. */
    private val ideales = HashMap<String, Pasada>()

    /** La ruta guiada (null en libre) y su sección: el tramo virtual con lo conocido de ella (a lo sumo una). */
    @Volatile private var rutaGuiada: List<PuntoGeo>? = null
    private var planes: List<PlanSeccion> = emptyList()
    private var seccionViva: SeccionViva? = null

    /**
     * La sección que acaba de cruzar su meta y cuándo (reloj de las fijaciones): sus tramos de vía aún abiertos
     * callan.
     */
    private var seccionCerradaId: String? = null
    private var seccionCerradaMs = 0L

    /** Los tramos-viaje (historial): referencia de la ruta guiada y viajes que un viaje repetido no duplica. */
    @Volatile private var viajes: List<Tramo> = emptyList()

    /** Detector de los tramos virtuales (la sección de la ruta); sus tramos no están en [catalogo] ni se guardan. */
    private var detectorRuta: DetectorTramo? = null

    @Volatile private var virtuales: Map<String, Tramo> = emptyMap()

    /** Todas las pasadas guardadas por tramo (más las de esta conducción): de ellas sale la media de cada tramo. */
    @Volatile private var pasadasPorTramo: Map<String, List<Pasada>> = emptyMap()

    /** Media ya calculada de cada tramo en que se ha entrado; se invalida al completar una pasada. */
    private val medias = HashMap<String, Pasada?>()
    private val vivos = LinkedHashMap<String, Vivo>()
    private val completadas = ArrayList<Completada>()
    private val cerrojo = Any()
    private var terminado: Terminado? = null
    private var ultimaFijacionMs = 0L
    private var alcance: CoroutineScope? = null

    @Volatile private var recorridoId: Long? = null

    /** Hay salida dada: desde ahí se cronometra y la sesión de navegación graba el recorrido. */
    val conSalida: Boolean get() = salidaEpochMs != null

    /**
     * Fija el recorrido de la conducción en curso (se abre al dar la salida): lo usan las pasadas y los subtramos que
     * se guardan desde entonces.
     */
    fun fijarRecorrido(id: Long) {
        recorridoId = id
    }

    /**
     * Carga los tramos guardados en [alcance] sin bloquear las fijaciones; devuelve el trabajo para cancelarlo, y
     * publica ya el estado «listo» (sin esperar a la primera fijación) para que se pueda dar la salida de inmediato.
     * [recorridoId] es el recorrido de la conducción en curso si ya está abierto (normalmente null: se abre con la
     * salida y llega por [fijarRecorrido]). Con [cuentaAtrasAlEmpezar] (guiado) el estado «listo» pide a la UI la
     * cuenta atrás sola.
     */
    fun arrancar(
        alcance: CoroutineScope,
        recorridoId: Long? = null,
        cuentaAtrasAlEmpezar: Boolean = false,
    ): Job {
        this.alcance = alcance
        this.recorridoId = recorridoId
        this.cuentaAtrasAlEmpezar = cuentaAtrasAlEmpezar
        synchronized(cerrojo) { publicar(sinTramo(ahoraMs())) }
        return alcance.launch {
            try {
                val lista = repositorio.cronometrables()
                catalogo = lista.associate { it.tramo.id to it.tramo }
                tipos = lista.associate { it.tramo.id to it.tipo }
                lista.forEach { c -> c.mejor?.let { mejores[c.tramo.id] = it } }
                cargarIdeales(lista.filter { it.mejor == null }.map { it.tramo })
                val pasadas = repositorio.pasadasParaSubtramos()
                pasadasPorTramo = pasadas
                detector = DetectorTramo(lista.map { it.tramo }, reloj = { ultimaFijacionMs })
                val deViaje = lista.filter { it.tipo == TipoTramo.VIAJE }.map { it.tramo }
                detectorSubtramos = DetectorSubtramo(deViaje, pasadas)
                viajes = repositorio.viajes()
                cargarPasadasDeSeccion()
                recalcularSecciones()
            } catch (e: SQLiteException) {
                alFallar(e)
            } catch (e: IllegalArgumentException) {
                alFallar(e)
            }
            celdas?.preparar()
        }
    }

    /**
     * Lee las pasadas reales de sección. Es opcional (sin ellas la referencia es el ideal): un fallo de lectura se
     * avisa pero no impide calcular las secciones.
     */
    private suspend fun cargarPasadasDeSeccion() {
        val leidas =
            try {
                repositorio.pasadasDeSeccion()
            } catch (e: SQLiteException) {
                alFallar(e)
                emptyMap()
            } catch (e: IllegalArgumentException) {
                alFallar(e)
                emptyMap()
            }
        synchronized(cerrojo) { pasadasSeccion = leidas }
    }

    /** La referencia de un tramo: su mejor pasada completa o, mientras no la tenga, su fantasma ideal por sectores. */
    private fun referencia(tramoId: String): Pasada? = mejores[tramoId] ?: ideales[tramoId]

    /** Tramos crecidos sin pasada completa: su referencia es lo mejor de cada trozo (`pasada_sector`) encadenado. */
    private suspend fun cargarIdeales(sinPasada: List<Tramo>) {
        for (tramo in sinPasada) {
            ReferenciaIdealSectores.de(tramo, repositorio.pasadasDeSector(tramo.id))?.let { ideales[tramo.id] = it }
        }
    }

    /**
     * Fija la ruta de la conducción guiada (también al recalcularla): lo conocido de ella (tu mejor viaje anterior que
     * la cubra y los tramos de vía) forma una sección que se cronometra como un solo tramo con su fantasma. Si aún no
     * hay tramos cargados, la sección se calcula al cargarlos.
     */
    fun fijarRuta(ruta: List<PuntoGeo>) {
        rutaGuiada = ruta
        recalcularSecciones()
    }

    private fun recalcularSecciones() {
        val ruta = rutaGuiada ?: return
        val deVia = catalogo.values.filter { tipos[it.id] == TipoTramo.VIA }
        // Las referencias se leen aquí (copia bajo el cerrojo): el cálculo es largo y no debe bloquear las fijaciones.
        val vistas = synchronized(cerrojo) { HashMap(mejores) to HashMap(ideales) }
        val pasadas =
            PasadasDeRuta(
                referenciaVia = { id -> vistas.first[id] ?: vistas.second[id] },
                mejorViaje = ::mejorCompleta,
                media = { tramo -> calcularMedia(tramo, vistas.first[tramo.id] ?: vistas.second[tramo.id]) },
                reales = { clave -> pasadasSeccion[clave].orEmpty() },
            )
        val nuevo =
            try {
                planDeRuta(deVia, viajes, ruta, pasadas)
            } catch (e: IllegalArgumentException) {
                alFallar(e)
                null
            }
        synchronized(cerrojo) {
            virtuales.keys.forEach { vivos.remove(it) }
            seccionViva = null
            seccionCerradaId = null
            planes = listOfNotNull(nuevo)
            virtuales = planes.associate { it.tramoVirtual.id to it.tramoVirtual }
            val tramos = planes.map { it.tramoVirtual }
            detectorRuta = if (tramos.isEmpty()) null else DetectorTramo(tramos, reloj = { ultimaFijacionMs })
        }
    }

    /** La mejor pasada de [tramo] que cubre de su salida a su meta; null si no tiene ninguna. */
    private fun mejorCompleta(tramo: Tramo): Pasada? =
        pasadasPorTramo[tramo.id]
            .orEmpty()
            .filter { PasadaMedia.cubreTodoElTramo(tramo, it) }
            .minByOrNull { it.totalMs }

    /** Una fijación válida (en orden temporal). Devuelve las frases CRONO nuevas. */
    fun alFijar(f: Fijacion): List<Frase> =
        synchronized(cerrojo) {
            ultimaFijacionMs = f.tiempoMs
            ultimaFijacion = f
            ultimoEpochMs = ahoraMs()
            val frases = ArrayList<Frase>()
            // Antes de la salida no se cronometra: ni tramos ni subtramos (y por tanto ni fantasmas ni pasadas).
            if (salidaEpochMs != null) {
                detector?.alFijar(f)?.forEach { procesar(it, f, frases) }
                detectorRuta?.alFijar(f)?.forEach { procesar(it, f, frases) }
                soltarSeccionCaducada(f)
                detectorSubtramos?.alFijar(f)?.let { r ->
                    subtramoVivo = seguimientoSubtramo.actualizar(r.enCurso)
                    r.hechos.forEach { cerrarSubtramo(it, frases) }
                }
                celdas?.alFijar(f)
            }
            publicar(estado(f))
            frases
        }

    /** Un subtramo cerrado en vivo: se guarda sin bloquear, se anota para la tarjeta y, con referencia, se dice. */
    private fun cerrarSubtramo(
        hecho: SubtramoHecho,
        frases: MutableList<Frase>,
    ) {
        ultimoSubtramo = SubtramoResultado(hecho.longitudM, hecho.tiempoMs, hecho.mejorMs, ultimoEpochMs)
        hecho.mejorMs?.let { frases += fraseSubtramo(hecho, it) }
        val alcance = alcance ?: return
        val inicioMs = epochDeInicio(hecho)
        // Fuera de la cancelación de la conducción: el cierre espera a este trabajo (join) y no se pierde.
        guardadosSubtramo +=
            alcance.launch(NonCancellable) { guardar { repositorio.guardarSubtramo(recorridoId, hecho, inicioMs) } }
    }

    private fun epochDeInicio(hecho: SubtramoHecho): Long = ultimoEpochMs - (ultimaFijacionMs - hecho.inicioFijacionMs)

    private fun fraseSubtramo(
        hecho: SubtramoHecho,
        mejorMs: Long,
    ): Frase {
        val segundos = Math.round((hecho.tiempoMs - mejorMs) / MS_POR_SEGUNDO) * MS_POR_SEGUNDO.toLong()
        val texto = Delta.texto(segundos).removeSuffix(" segundos")
        val id = "crono:subtramo:${hecho.tramoRefId}:${hecho.inicioFijacionMs}:${hecho.desdeM.toLong()}"
        return Frase(id, "subtramo, $texto", TipoFrase.CRONO, null)
    }

    /**
     * Fija la salida en [epochMs] (por defecto ahora) si aún no la hay: el cronómetro de la conducción y el tramo
     * que se crea del recorrido cuentan desde ahí. Republica el estado al momento, sin esperar a otra fijación.
     */
    fun darSalida(epochMs: Long = ahoraMs()) {
        synchronized(cerrojo) {
            if (salidaEpochMs != null) return
            salidaEpochMs = epochMs
            // Una sesión que no se arrancó no publica nada (la de un reconocimiento o sin cronometraje).
            if (alcance == null) return
            val f = ultimaFijacion
            publicar(if (f != null) estado(f) else sinTramo(ahoraMs()).conSubtramos())
        }
    }

    /**
     * El tramo en que se está ahora (entrado y sin completar ni abandonar), el último que sea un viaje o, si solo hay
     * tramos de vía, el último; null si no hay ninguno. A él se anclan las ediciones.
     */
    fun tramoActivo(): Tramo? =
        synchronized(cerrojo) {
            val reales = vivos.values.filter { it.tramo.id !in virtuales }
            (reales.lastOrNull { tipos[it.tramo.id] != TipoTramo.VIA } ?: reales.lastOrNull())?.tramo
        }

    /**
     * El tramo que muestra el panel: el de vía cuya meta queda más cerca por delante y, sin ninguno de vía, el último
     * en que se entró.
     */
    private fun activo(): Vivo? {
        val visibles = vivos.values.filter { !cubiertoPorRutaTerminada(it.tramo.id) }
        val deVia = visibles.filter { tipos[it.tramo.id] == TipoTramo.VIA }
        return if (deVia.isEmpty()) visibles.lastOrNull() else deVia.minByOrNull { restanteM(it) }
    }

    /**
     * Si [tramoId] es un tramo de vía de la sección de la ruta que acaba de terminar (su meta cae unos metros después
     * de la de la sección): ya no manda en el panel ni dice su delta, la tarjeta de meta es la de la sección.
     */
    private fun cubiertoPorRutaTerminada(tramoId: String): Boolean {
        val cerrada = seccionCerradaId ?: return false
        return ultimaFijacionMs - seccionCerradaMs <= RUTA_TERMINADA_MS &&
            planes.any { it.seccion.id == cerrada && it.incluyeVia(tramoId) }
    }

    /** Una sección que lleva demasiado en un hueco sin entrar en su siguiente tramo se da por perdida. */
    private fun soltarSeccionCaducada(f: Fijacion) {
        val seccion = seccionViva ?: return
        if (seccion.caducada(f.tiempoMs, vivos.keys.any(seccion::contiene))) seccionViva = null
    }

    private fun restanteM(vivo: Vivo): Double = vivo.tramo.metaM - (cronometroDe(vivo.tramo.id)?.progresoM ?: 0.0)

    /** El cronómetro del tramo en curso [tramoId], sea de la base o virtual (la sección de la ruta). */
    private fun cronometroDe(tramoId: String) = detector?.cronometro(tramoId) ?: detectorRuta?.cronometro(tramoId)

    private fun procesar(
        evento: EventoTramo,
        f: Fijacion,
        frases: MutableList<Frase>,
    ) {
        when (evento) {
            is EventoTramo.Entrada -> entrar(evento, f)
            is EventoTramo.Corte -> cortar(evento, frases)
            is EventoTramo.Completado -> completar(evento, frases)
            is EventoTramo.Abandono -> abandonar(evento.tramoId)
        }
    }

    /** Un tramo abandonado no tiene pasada; si era de la sección en marcha, esta ya no es continua y se descarta. */
    private fun abandonar(tramoId: String) {
        vivos.remove(tramoId)
        if (seccionViva?.contiene(tramoId) == true) seccionViva = null
    }

    private fun entrar(
        evento: EventoTramo.Entrada,
        f: Fijacion,
    ) {
        val tramo = catalogo[evento.tramoId] ?: virtuales[evento.tramoId] ?: return
        val inicioMs = ahoraMs() - (f.tiempoMs - evento.tInicioMs)
        vivos.remove(tramo.id)
        vivos[tramo.id] = Vivo(tramo, evento.tInicioMs, inicioMs, referencia(tramo.id), mediaDe(tramo))
        terminado = null
        entrarEnSeccion(tramo.id, evento.tInicioMs)
    }

    /**
     * Entrar en un tramo de una sección de la ruta: continúa la sección en marcha si es su siguiente tramo; si no,
     * empieza una (con su propio cronómetro y su fantasma ideal).
     */
    private fun entrarEnSeccion(
        tramoId: String,
        tInicioMs: Long,
    ) {
        val plan = planes.firstOrNull { p -> p.seccion.tramos.any { it.tramoId == tramoId } }
        val actual = seccionViva
        seccionViva =
            when {
                plan == null -> {
                    actual?.takeUnless { it.contiene(tramoId) }
                }

                actual != null && actual.id == plan.seccion.id && actual.indiceDe(tramoId) > actual.indice -> {
                    actual.also { it.entrar(tramoId, tInicioMs) }
                }

                else -> {
                    SeccionViva(plan, tramoId, tInicioMs)
                }
            }
    }

    /**
     * La pasada media del [tramo] (la de [PasadaMedia]), calculada al entrar y guardada hasta que se complete otra
     * pasada. Null con menos de dos pasadas completas (con una sola la media sería el propio récord y no se muestra) o
     * si la media coincide con el récord (todas las pasadas son iguales: un segundo fantasma encima del primero).
     * Una pasada cuenta si cubre de la salida a la meta con la holgura de [PasadaMedia.cubreTodoElTramo]: leídas de la
     * base, sus marcas se quedan a veces a un milímetro de la meta.
     */
    private fun mediaDe(tramo: Tramo): Pasada? =
        medias.getOrPut(tramo.id) { calcularMedia(tramo, referencia(tramo.id)) }

    /** La media de [tramo] (sin guardarla), distinta del [record]; ver [mediaDe]. */
    private fun calcularMedia(
        tramo: Tramo,
        record: Pasada?,
    ): Pasada? {
        val pasadas = pasadasPorTramo[tramo.id].orEmpty()
        val completas = pasadas.count { PasadaMedia.cubreTodoElTramo(tramo, it) }
        val media = if (completas >= 2) PasadaMedia.de(tramo, pasadas) else null
        return media?.takeUnless { igualARecord(it, record) }
    }

    /** La [media] no se distingue del [record]: en cada una de sus marcas el récord marca el mismo tiempo (± 1 ms). */
    private fun igualARecord(
        media: Pasada,
        record: Pasada?,
    ): Boolean =
        record != null &&
            media.tiempos.all { m -> tiempoEn(record, m.distanciaM)?.let { abs(it - m.tMs) <= 1.0 } == true }

    private fun cortar(
        evento: EventoTramo.Corte,
        frases: MutableList<Frase>,
    ) {
        val vivo = vivos[evento.tramoId] ?: return
        val corte = evento.corte
        val parcial =
            when (corte) {
                is EventoCrono.CorteSector -> {
                    parcial(vivo, TipoCorte.SECTOR, corte.numero, corte.distanciaM, corte.tMs)
                }

                is EventoCrono.CorteMicro -> {
                    parcial(vivo, TipoCorte.MICROSECTOR, corte.numero, corte.distanciaM, corte.tMs)
                }

                else -> {
                    return
                }
            }
        vivo.parciales += parcial
        val delta = parcial.deltaAcumuladoMs
        // Dentro de una sección los avisos de delta los da la sección (al cerrar cada tramo), no cada sector.
        // Los tramos de vía de la ruta no son «de la sección» (solo lo es su tramo virtual) pero la sección los cierra.
        val enSeccion = seccionViva?.let { it.contiene(vivo.tramo.id) || it.incluyeVia(vivo.tramo.id) } == true
        if (parcial.tipo == TipoCorte.SECTOR && !enSeccion && esReciente(vivo)) {
            delta?.let { frases += Delta.fraseSector(vivo.tramo.id, vivo.idPasada, parcial.numero, it) }
        }
    }

    private fun completar(
        evento: EventoTramo.Completado,
        frases: MutableList<Frase>,
    ) {
        val id = evento.tramoId
        val pasada = evento.pasada
        val vivo = vivos[id]
        if (vivo != null) {
            val tramo = vivo.tramo
            vivo.parciales += parcial(vivo, TipoCorte.SECTOR, tramo.sectores.size + 1, tramo.metaM, pasada.totalMs)
            vivo.parciales +=
                parcial(vivo, TipoCorte.MICROSECTOR, tramo.microsectores.size + 1, tramo.metaM, pasada.totalMs)
            // El intervalo de puntos de la pasada va en epoch, el reloj de `PuntoRecorrido.tiempoMs`: así el troceado
            // reconoce que es la misma pasada y no la guarda otra vez.
            val hecha = Completada(pasada, vivo.inicioMs, vivo.inicioMs)
            val seccion = seccionViva?.takeIf { it.contiene(id) }
            val deLaRuta = seccionViva?.takeIf { it.incluyeVia(id) }
            // El tramo de una sección no muestra su «Fin de tramo»: lo cierra la sección al llegar a su meta.
            when {
                seccion != null -> cerrarEnSeccion(seccion, vivo, pasada, frases)
                deLaRuta != null -> cerrarCorteVia(deLaRuta, vivo, pasada, frases)
                cubiertoPorRutaTerminada(id) -> Unit
                else -> cerrarSuelto(vivo, hecha, frases)
            }
            vivos.remove(id)
            // La sección de la ruta es un tramo virtual: no es de la base, su pasada real se guarda aparte.
            if (id in virtuales) {
                planes.firstOrNull { it.tramoVirtual.id == id }?.let { guardarSeccion(it, hecha) }
            } else {
                completadas += hecha
                guardarYa(hecha)
            }
        }
        if (id in virtuales) return
        if (mejores[id].let { it == null || pasada.totalMs < it.totalMs }) mejores[id] = pasada
        // Cuenta para la media de la próxima vez que se entre en el tramo.
        pasadasPorTramo = pasadasPorTramo + (id to pasadasPorTramo[id].orEmpty() + pasada)
        medias.remove(id)
    }

    /**
     * Guarda la pasada real de la sección completa de [plan], bajo su clave estable, sin bloquear las fijaciones. Desde
     * ya cuenta en memoria: si la ruta se recalcula en esta conducción, la referencia de la sección es la más rápida
     * de las reales. Los tramos de vía que contiene siguen guardando sus pasadas por su cuenta.
     */
    private fun guardarSeccion(
        plan: PlanSeccion,
        hecha: Completada,
    ) {
        val clave = plan.clave
        val pasada = hecha.pasada.copy(tramoId = clave)
        val seccion = PasadaDeSeccion(clave, plan.tramoVirtual.longitudM, pasada)
        val previas = pasadasSeccion[clave].orEmpty()
        pasadasSeccion = pasadasSeccion + (clave to (previas + seccion).sortedBy { it.pasada.totalMs })
        val alcance = alcance ?: return
        // Fuera de la cancelación de la conducción: el cierre espera a este trabajo (join) y no se pierde la pasada.
        guardadosSeccion +=
            alcance.launch(NonCancellable) { guardar { repositorio.guardarPasadaDeSeccion(seccion, hecha.inicioMs) } }
    }

    /** Un tramo que no es de ninguna sección en marcha: su delta, su resultado y su tarjeta de meta. */
    private fun cerrarSuelto(
        vivo: Vivo,
        hecha: Completada,
        frases: MutableList<Frase>,
    ) {
        val id = vivo.tramo.id
        val mejor = vivo.mejor
        val delta = mejor?.let { hecha.pasada.totalMs - it.totalMs }
        val nuevoMejor = mejor == null || hecha.pasada.totalMs < mejor.totalMs
        if (delta != null && esReciente(vivo)) frases += Delta.fraseMeta(id, vivo.idPasada, delta)
        val media = vivo.media
        val resultado =
            ResultadoCrono(
                totalMs = hecha.pasada.totalMs,
                deltaMs = delta,
                nuevoMejor = nuevoMejor,
                mejorAnteriorMs = mejor?.totalMs,
                parcialesSector = vivo.parciales.filter { it.tipo == TipoCorte.SECTOR },
                mediaMs = media?.totalMs,
                deltaMediaMs = media?.let { hecha.pasada.totalMs - it.totalMs },
            )
        terminado = Terminado(hecha, descripcion(vivo.tramo), resultado, vivo.parciales.toList())
    }

    /**
     * Un tramo de la sección en marcha cruza su meta: la sección anota su parcial (y dice el delta acumulado) y, si era
     * el último, acaba con su tarjeta de meta. La pasada del tramo se guarda igualmente por su cuenta (récord suelto).
     */
    private fun cerrarEnSeccion(
        seccion: SeccionViva,
        vivo: Vivo,
        pasada: Pasada,
        frases: MutableList<Frase>,
    ) {
        val id = vivo.tramo.id
        val parcial = seccion.cerrarTramo(id, vivo.inicioFijacionMs, pasada.totalMs, ultimaFijacionMs)
        val ultimo = seccion.esUltimo(id)
        parcial.deltaAcumuladoMs?.let { delta ->
            frases +=
                if (ultimo) {
                    Delta.fraseMeta(seccion.id, seccion.idPasada, delta)
                } else {
                    Delta.fraseSector(seccion.id, seccion.idPasada, parcial.numero, delta)
                }
        }
        if (ultimo) {
            terminado = Terminado(null, seccion.descripcion, seccion.resultado(parcial), seccion.parciales.toList())
            seccionViva = null
            seccionCerradaId = seccion.id
            seccionCerradaMs = ultimaFijacionMs
        }
    }

    /**
     * Un tramo de vía de la ruta cruza su meta dentro de la sección: la sección anota su parcial en ese punto (y dice
     * el delta acumulado). La pasada del tramo se guarda por su cuenta (récord suelto) y no muestra su «Fin de tramo».
     */
    private fun cerrarCorteVia(
        seccion: SeccionViva,
        vivo: Vivo,
        pasada: Pasada,
        frases: MutableList<Frase>,
    ) {
        val corteM = seccion.corteDe(vivo.tramo.id) ?: return
        val tMs = (vivo.inicioFijacionMs - seccion.inicioFijacionMs) + pasada.totalMs
        val parcial = seccion.cerrarCorte(corteM, tMs, ultimaFijacionMs) ?: return
        parcial.deltaAcumuladoMs?.let { delta ->
            frases += Delta.fraseSector(seccion.id, seccion.idPasada, parcial.numero, delta)
        }
    }

    /** Guarda la pasada ya, sin bloquear las fijaciones, y republica el resultado con sus ids si sale bien. */
    private fun guardarYa(hecha: Completada) {
        val alcance = alcance ?: return
        // Fuera de la cancelación de la conducción: el cierre espera a este trabajo (join) y no se pierde la pasada.
        hecha.guardado =
            alcance.launch(NonCancellable) {
                guardar {
                    val id = repositorio.guardarPasada(hecha.pasada, hecha.origen(recorridoId))
                    hecha.idGuardada = id
                    publicarIds(hecha, id)
                }
            }
    }

    private fun publicarIds(
        hecha: Completada,
        id: Long,
    ) = synchronized(cerrojo) {
        val actual = terminado?.takeIf { it.completada === hecha } ?: return@synchronized
        val resultado = actual.resultado.copy(tramoId = hecha.pasada.tramoId, pasadaId = id)
        val nuevo = Terminado(hecha, actual.tramo, resultado, actual.parciales)
        terminado = nuevo
        if (vivos.isEmpty()) publicar(estadoTerminado(nuevo, ahoraMs()).conSubtramos())
    }

    private fun esReciente(vivo: Vivo): Boolean = activo() === vivo

    @Suppress("LongParameterList") // los datos de un corte: tipo, número, dónde y cuándo
    private fun parcial(
        vivo: Vivo,
        tipo: TipoCorte,
        numero: Int,
        hastaM: Double,
        tMs: Long,
    ): ParcialCrono {
        val previo = vivo.parciales.lastOrNull { it.tipo == tipo }
        val desdeM = previo?.distanciaM ?: 0.0
        val tDesdeMs = previo?.tiempoMs ?: 0L
        val mejorHasta = vivo.mejor?.let { tiempoEn(it, hastaM) }
        val mejorDesde = vivo.mejor?.let { tiempoEn(it, desdeM) }
        val diferencia =
            if (mejorHasta != null && mejorDesde != null) {
                Math.round((tMs - tDesdeMs) - (mejorHasta - mejorDesde))
            } else {
                null
            }
        return ParcialCrono(
            tipo,
            numero,
            hastaM,
            tMs,
            tMs - tDesdeMs,
            diferencia,
            mejorHasta?.let { Math.round(tMs - it) },
        )
    }

    /** Tiempo de [pasada] en [distanciaM], acotado a lo que cubre (las marcas guardadas redondean al milímetro). */
    private fun tiempoEn(
        pasada: Pasada,
        distanciaM: Double,
    ): Double? {
        val primera = pasada.tiempos.firstOrNull() ?: return null
        val ultima = pasada.tiempos.last()
        return pasada.tiempoEn(distanciaM.coerceIn(primera.distanciaM, ultima.distanciaM))
    }

    private fun estado(f: Fijacion): CronoEnCurso? = estadoBase(f).conSubtramos()

    /** El subtramo en marcha solo se publica sin tramo completo vivo (manda el tramo); el último, siempre. */
    private fun CronoEnCurso.conSubtramos() =
        copy(subtramo = if (vivos.isEmpty()) subtramoVivo else null, ultimoSubtramo = this@SesionCrono.ultimoSubtramo)

    private fun estadoBase(f: Fijacion): CronoEnCurso {
        val ahora = ahoraMs()
        val activo = activo()
        val cerrado = terminado
        val seccion = seccionViva
        return when {
            seccion != null -> {
                estadoSeccion(seccion, f, ahora)
            }

            activo != null -> {
                estadoVivo(activo, f, ahora)
            }

            cerrado != null -> {
                estadoTerminado(cerrado, ahora)
            }

            else -> {
                sinTramo(ahora)
            }
        }
    }

    /** Sin tramo: el cronómetro de la conducción desde la salida o, sin ella, el estado «listo» que la espera. */
    private fun sinTramo(ahora: Long): CronoEnCurso {
        val salida = salidaEpochMs
        return CronoEnCurso(
            tramo = null,
            transcurridoMs = if (salida != null) ahora - salida else 0L,
            actualizadoEnMs = ahora,
            enMarcha = salida != null,
            esperaSalidaManual = salida == null,
            cuentaAtrasAlEmpezar = cuentaAtrasAlEmpezar && salida == null,
        )
    }

    private fun estadoTerminado(
        cerrado: Terminado,
        ahora: Long,
    ) = CronoEnCurso(
        tramo = cerrado.tramo,
        transcurridoMs = cerrado.resultado.totalMs,
        actualizadoEnMs = ahora,
        progresoM = cerrado.tramo.metaM,
        deltaMs = cerrado.resultado.deltaMs,
        parciales = cerrado.parciales,
        ultimaMarca = cerrado.parciales.lastOrNull(),
        hayMejorPasada = cerrado.resultado.mejorAnteriorMs != null,
        resultado = cerrado.resultado,
    )

    private fun estadoVivo(
        vivo: Vivo,
        f: Fijacion,
        ahora: Long,
    ): CronoEnCurso {
        val cronometro = cronometroDe(vivo.tramo.id)
        val transcurrido = cronometro?.transcurridoMs() ?: (f.tiempoMs - vivo.inicioFijacionMs)
        val progreso = cronometro?.progresoM ?: 0.0
        val delta = vivo.mejor?.let { m -> tiempoEn(m, progreso)?.let { Math.round(transcurrido - it) } }
        val deltaMedia = vivo.media?.let { m -> tiempoEn(m, progreso)?.let { Math.round(transcurrido - it) } }
        val fantasmas =
            listOfNotNull(
                vivo.fantasma?.posicionEn(transcurrido)?.let { FantasmaEnCurso(TipoFantasma.RECORD, it) },
                vivo.fantasmaMedia?.posicionEn(transcurrido)?.let { FantasmaEnCurso(TipoFantasma.MEDIA, it) },
            )
        return CronoEnCurso(
            tramo = descripcion(vivo.tramo),
            transcurridoMs = transcurrido,
            actualizadoEnMs = ahora,
            progresoM = progreso,
            deltaMs = delta,
            parciales = vivo.parciales.toList(),
            ultimaMarca = vivo.parciales.lastOrNull(),
            hayMejorPasada = vivo.mejor != null,
            fantasmas = fantasmas,
            deltaMediaMs = deltaMedia,
        )
    }

    /**
     * El panel de la sección en marcha: un solo cronómetro desde su salida, el progreso sobre la sección entera y el
     * delta contra sus fantasmas (récord y media).
     */
    private fun estadoSeccion(
        seccion: SeccionViva,
        f: Fijacion,
        ahora: Long,
    ): CronoEnCurso {
        val transcurrido = f.tiempoMs - seccion.inicioFijacionMs
        val miembro = vivos.values.lastOrNull { seccion.contiene(it.tramo.id) }
        val progreso =
            if (miembro == null) {
                seccion.progresoBaseM
            } else {
                seccion.inicioDe(miembro.tramo.id) + (cronometroDe(miembro.tramo.id)?.progresoM ?: 0.0)
            }
        val delta = if (miembro == null) seccion.deltaCongeladoMs else seccion.deltaEn(transcurrido, progreso)
        return CronoEnCurso(
            tramo = seccion.descripcion,
            transcurridoMs = transcurrido,
            actualizadoEnMs = ahora,
            progresoM = progreso,
            deltaMs = delta,
            parciales = seccion.parciales.toList(),
            ultimaMarca = seccion.parciales.lastOrNull(),
            hayMejorPasada = seccion.ideal != null,
            fantasmas =
                listOfNotNull(
                    seccion.posicionFantasma(transcurrido)?.let { FantasmaEnCurso(TipoFantasma.RECORD, it) },
                    seccion.posicionFantasmaMedia(transcurrido)?.let { FantasmaEnCurso(TipoFantasma.MEDIA, it) },
                ),
            deltaMediaMs = if (miembro == null) null else seccion.deltaMediaEn(transcurrido, progreso),
        )
    }

    private fun descripcion(tramo: Tramo) =
        TramoCronometrado(
            tramo.id,
            null,
            tramo.longitudM,
            tramo.metaM,
            tramo.sectores,
            tramo.microsectores,
            when (tipos[tramo.id]) {
                TipoTramo.VIA -> ClaseCrono.VIA
                TipoTramo.VIAJE -> ClaseCrono.VIAJE
                null -> null
            },
        )

    /**
     * Fin de la conducción: espera los guardados en curso, deja de publicar, reintenta las pasadas sin guardar y crea
     * el tramo del [recorrido] (null si no llegó a un kilómetro; [puntos] lo lee solo si hace falta). Un fallo de la
     * base no se propaga.
     */
    suspend fun cerrar(
        recorrido: Recorrido?,
        puntos: suspend () -> List<PuntoRecorrido>,
    ) {
        completadas.forEach { it.guardado?.join() }
        val abiertos = synchronized(cerrojo) { detectorSubtramos?.cerrar().orEmpty() }
        guardadosSubtramo.toList().forEach { it.join() }
        guardadosSeccion.toList().forEach { it.join() }
        publicar(null)
        celdas?.cerrar()
        val recorridoId = recorrido?.id
        // Los subtramos que seguían abiertos al terminar (antes de crear el tramo nuevo).
        for (hecho in abiertos) guardar { repositorio.guardarSubtramo(recorridoId, hecho, epochDeInicio(hecho)) }
        // Las que no se pudieron guardar al cruzar la meta se reintentan; las ya guardadas no se repiten.
        for (c in completadas.filter { it.idGuardada == null }) {
            guardar { repositorio.guardarPasada(c.pasada, c.origen(recorridoId)) }
        }
        var creado: Tramo? = null
        if (recorrido != null) {
            guardar {
                val todos = puntos()
                creado = crearTramoNuevo(recorrido.id, todos, recorrido.llegado)
                trocearEnSegundoPlano(recorrido.id, todos)
            }
        }
        // Las ediciones dictadas sin tramo activo pasan al tramo recién creado; sin él se descartan.
        guardar { anclarEdiciones(creado) }
    }

    /**
     * Lanza el troceado sin esperarlo: comparte candado con [MigradorTramosVia] (que puede estar troceando viajes
     * antiguos) y el cierre del viaje no debe quedar a su espera. Fuera de la cancelación de la conducción; si el
     * proceso muere antes, el recorrido queda sin marcar y el migrador lo troceará en el próximo arranque. Sin
     * alcance (la sesión no se arrancó) se hace aquí mismo.
     */
    private suspend fun trocearEnSegundoPlano(
        recorridoId: Long,
        todos: List<PuntoRecorrido>,
    ) {
        val alcance = alcance
        if (alcance == null) {
            trocearSinPropagar(recorridoId, todos)
        } else {
            alcance.launch(NonCancellable) { trocearSinPropagar(recorridoId, todos) }
        }
    }

    /**
     * Trocea el viaje en tramos de vía sin que un fallo (también del motor: `require`, índices) impida el resto del
     * cierre. El recorrido queda sin marcar y [MigradorTramosVia] lo marcará en el próximo arranque.
     */
    @Suppress("TooGenericExceptionCaught") // el troceado es accesorio: no puede romper el cierre de la conducción
    private suspend fun trocearSinPropagar(
        recorridoId: Long,
        todos: List<PuntoRecorrido>,
    ) {
        try {
            trocear(recorridoId, todos)
        } catch (e: CancellationException) {
            throw e
        } catch (e: RuntimeException) {
            alFallar(e)
        }
    }

    private suspend fun guardar(accion: suspend () -> Unit) {
        try {
            accion()
        } catch (e: SQLiteException) {
            alFallar(e)
        } catch (e: IllegalStateException) {
            alFallar(e)
        }
    }

    private fun Completada.origen(recorridoId: Long?) =
        OrigenPasada(inicioMs, recorridoId, recorridoId?.let { desdeMs }, recorridoId?.let { hastaMs })

    private suspend fun crearTramoNuevo(
        recorridoId: Long,
        todos: List<PuntoRecorrido>,
        llegado: Boolean,
    ): Tramo? {
        // El tramo empieza en la salida (el recorrido se graba desde ella); sin salida no hay tramo.
        val salida = salidaEpochMs
        val puntos = if (salida == null) emptyList() else todos.filter { it.tiempoMs >= salida }
        val traza = puntos.map { PuntoGeo(it.lat, it.lon) }
        // Un viaje abortado (corto y sin llegar al destino) no deja tramo-viaje basura en el historial.
        if (!llegado && traza.distanciaRecorrido() < LONGITUD_MIN_VIAJE_SIN_LLEGADA_M) return null
        return guardarTramoNuevo(recorridoId, puntos, traza)
    }

    /** Crea el tramo del recorrido salvo que repita uno guardado o se sume a un viaje anterior (entonces `null`). */
    private suspend fun guardarTramoNuevo(
        recorridoId: Long,
        puntos: List<PuntoRecorrido>,
        traza: List<PuntoGeo>,
    ): Tramo? {
        val repetido =
            completadas.any { c ->
                val guardado = catalogo[c.pasada.tramoId]?.takeIf { tipos[it.id] != TipoTramo.VIA }
                guardado != null && Cobertura.fraccion(traza, guardado.traza) > UMBRAL_COINCIDENCIA
            }
        if (!repetido && sumarAViajeAnterior(recorridoId, puntos, traza)) return null
        val tramo = if (repetido || puntos.isEmpty()) null else TramoDesdeRecorrido.crear(nuevoId(), traza)
        val primera = tramo?.let { pasadaDelRecorrido(it, puntos) }
        return if (tramo != null && primera != null) {
            repositorio.crear(tramo, null, nombrar(tramo.traza), ahoraMs(), primera.pasada, primera.origen(recorridoId))
            tramo
        } else {
            null
        }
    }

    /**
     * Un viaje guiado que repite al menos [UMBRAL_COINCIDENCIA] de un viaje anterior (y a la inversa) en su sentido no
     * crea otro viaje: su pasada se suma al anterior. Devuelve si lo hizo; si el recorrido no cruza la salida y la
     * meta del viaje (la repetición es parcial) no hay pasada que sumar y se crea un viaje nuevo como siempre.
     */
    private suspend fun sumarAViajeAnterior(
        recorridoId: Long,
        puntos: List<PuntoRecorrido>,
        traza: List<PuntoGeo>,
    ): Boolean {
        val hecha = if (rutaGuiada == null || traza.size < 2) null else repeticionDeViajeAnterior(puntos, traza)
        if (hecha != null) repositorio.guardarPasada(hecha.pasada, hecha.origen(recorridoId))
        return hecha != null
    }

    /** La pasada de [puntos] por el primer viaje anterior que cubre [traza] (y a la inversa); null si ninguno. */
    private fun repeticionDeViajeAnterior(
        puntos: List<PuntoRecorrido>,
        traza: List<PuntoGeo>,
    ): Completada? {
        val largoM = traza.distanciaRecorrido()
        return viajes
            .filter { v ->
                v.longitudM in largoM * RAZON_LONGITUD_MIN..largoM * RAZON_LONGITUD_MAX &&
                    Cobertura.fraccion(traza, v.traza) >= UMBRAL_COINCIDENCIA &&
                    Cobertura.fraccion(v.traza, traza) >= UMBRAL_COINCIDENCIA
            }.firstNotNullOfOrNull { viaje -> pasadaDelRecorrido(viaje, puntos) }
    }

    /** Repite el recorrido por el cronómetro del [tramo] recién creado: los tiempos salen de los puntos grabados. */
    private fun pasadaDelRecorrido(
        tramo: Tramo,
        puntos: List<PuntoRecorrido>,
    ): Completada? {
        // Los puntos van en el reloj de la sesión (el de ahoraMs): la salida epoch es ahora menos lo que falta
        // hasta el último.
        val ultimaMs = puntos.lastOrNull()?.tiempoMs ?: return null
        return RepeticionPasada.repetir(tramo, puntos)?.let {
            Completada(it.pasada, ahoraMs() - (ultimaMs - it.desdeMs), it.desdeMs)
        }
    }

    companion object {
        /** Fracción del recorrido sobre un tramo completado a partir de la cual no se crea otro tramo. */
        const val UMBRAL_COINCIDENCIA = 0.9

        /** Un viaje coincide con otro solo si sus longitudes se parecen: entre estas razones de la del recorrido. */
        private const val RAZON_LONGITUD_MIN = 0.8
        private const val RAZON_LONGITUD_MAX = 1.25
        private const val MS_POR_SEGUNDO = 1000.0

        /** Sin llegada al destino, un viaje de menos de esta longitud (m) no crea tramo-viaje. */
        const val LONGITUD_MIN_VIAJE_SIN_LLEGADA_M = 2_000.0

        /** Tiempo (ms) tras la meta de la sección en que sus tramos de vía aún abiertos no toman el panel. */
        private const val RUTA_TERMINADA_MS = 30_000L
    }
}
