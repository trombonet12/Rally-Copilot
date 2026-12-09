package app.trombito.rallycopilot.data.tramos

import app.trombito.rallycopilot.data.alertas.IncidenciasFalso
import app.trombito.rallycopilot.data.alertas.RadaresFalso
import app.trombito.rallycopilot.data.alertas.SesionAlertas
import app.trombito.rallycopilot.data.alertas.ViaFalsa
import app.trombito.rallycopilot.data.db.PasadaEntity
import app.trombito.rallycopilot.data.db.TramoEntity
import app.trombito.rallycopilot.data.escucha.EdicionesFalsas
import app.trombito.rallycopilot.data.navegacion.CopilotoVoz
import app.trombito.rallycopilot.data.navegacion.SesionNavegacion
import app.trombito.rallycopilot.data.navegacion.SolicitudNavegacion
import app.trombito.rallycopilot.data.recorridos.PuntoRecorrido
import app.trombito.rallycopilot.data.recorridos.Recorrido
import app.trombito.rallycopilot.data.recorridos.RepositorioRecorridos
import app.trombito.rallycopilot.domain.ajustes.AjustesConduccion
import app.trombito.rallycopilot.domain.ruta.Enrutador
import app.trombito.rallycopilot.domain.ruta.PerfilRuta
import app.trombito.rallycopilot.domain.ruta.ResultadoRuta
import app.trombito.rallycopilot.domain.tramos.CronoEnCurso
import app.trombito.rallycopilot.domain.tramos.EstadisticasPerfil
import app.trombito.rallycopilot.domain.tramos.FiltroTramos
import app.trombito.rallycopilot.domain.tramos.OrigenPasada
import app.trombito.rallycopilot.domain.tramos.PasadaDetallada
import app.trombito.rallycopilot.domain.tramos.RepositorioTramos
import app.trombito.rallycopilot.domain.tramos.ResumenTramo
import app.trombito.rallycopilot.domain.tramos.SubtramoGuardado
import app.trombito.rallycopilot.domain.tramos.TipoCorte
import app.trombito.rallycopilot.domain.tramos.TipoFantasma
import app.trombito.rallycopilot.domain.tramos.TramoCronometrable
import app.trombito.rallycopilot.domain.ubicacion.FuenteUbicacion
import app.trombito.rallycopilot.domain.vias.ViaActual
import app.trombito.rallycopilot.domain.voz.Locutor
import app.trombito.rallycopilot.domain.voz.PrioridadVoz
import app.trombito.rallycopilot.domain.voz.VozCopiloto
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.geo.distanciaRecorrido
import app.trombito.rallycopilot.motor.geo.longitudMetros
import app.trombito.rallycopilot.motor.ruta.FrenoRecalculo
import app.trombito.rallycopilot.motor.tramos.Pasada
import app.trombito.rallycopilot.motor.tramos.SubtramoHecho
import app.trombito.rallycopilot.motor.tramos.Tramo
import app.trombito.rallycopilot.motor.velocidad.Fijacion
import app.trombito.rallycopilot.motor.voz.ModoCopiloto
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.cos
import kotlin.math.hypot

private const val METROS_POR_GRADO = 111_194.9

/** La primera fijación llega a 1 s: dar la salida antes deja que se cronometre toda la conducción. */
private const val SALIDA_ANTES_DE_LA_PRIMERA_MS = 500L

/** La traza real de Sa Calobra (docs/rutas); los tests de `app` corren con el directorio de trabajo en `app/`. */
private val CALOBRA: List<PuntoGeo> =
    Regex("""<trkpt\s+lat="(-?[\d.]+)"\s+lon="(-?[\d.]+)"""")
        .findAll(File("../docs/rutas/ma-2141-sa-calobra.gpx").readText())
        .map { PuntoGeo(it.groupValues[1].toDouble(), it.groupValues[2].toDouble()) }
        .toList()

/** Mueve [p] [metros] en la dirección de [desde] a [hacia] (plano local; de sobra para un par de cientos de metros). */
private fun desplazar(
    p: PuntoGeo,
    desde: PuntoGeo,
    hacia: PuntoGeo,
    metros: Double,
): PuntoGeo {
    val norte = (hacia.lat - desde.lat) * METROS_POR_GRADO
    val este = (hacia.lon - desde.lon) * METROS_POR_GRADO * cos(Math.toRadians(desde.lat))
    val largo = hypot(norte, este)
    return PuntoGeo(
        p.lat + metros * norte / largo / METROS_POR_GRADO,
        p.lon + metros * este / largo / (METROS_POR_GRADO * cos(Math.toRadians(p.lat))),
    )
}

/** Punto de la traza a [d] metros de su inicio; antes o después de ella prolonga el primer o el último tramo. */
private fun puntoA(
    traza: List<PuntoGeo>,
    d: Double,
): PuntoGeo =
    if (d <= 0.0) {
        desplazar(traza.first(), traza[0], traza[1], d)
    } else {
        puntoInterior(traza, d)
            ?: desplazar(traza.last(), traza[traza.size - 2], traza.last(), d - traza.longitudMetros())
    }

private fun puntoInterior(
    traza: List<PuntoGeo>,
    d: Double,
): PuntoGeo? {
    var resto = d
    for (i in 0 until traza.lastIndex) {
        val largo = traza[i].distanciaA(traza[i + 1])
        if (resto <= largo) {
            val t = resto / largo
            return PuntoGeo(
                traza[i].lat + t * (traza[i + 1].lat - traza[i].lat),
                traza[i].lon + t * (traza[i + 1].lon - traza[i].lon),
            )
        }
        resto -= largo
    }
    return null
}

/** Una conducción a [kmh] constante con una fijación por segundo, con [margenM] de carretera antes y después. */
private fun conduccion(
    kmh: Double,
    margenM: Double = 0.0,
    hastaM: Double = CALOBRA.longitudMetros(),
    base: Long = 5_000_000L,
): List<Fijacion> {
    val v = kmh / 3.6
    val pasos = ((hastaM + 2 * margenM) / v).toInt()
    return (0..pasos).map { k -> Fijacion(puntoA(CALOBRA, -margenM + v * k), base + k * 1000L, v, null, 5.0) }
}

/**
 * Conducción a [kmh] constante por el trozo de [desdeM] a [hastaM] de la carretera, una fijación por segundo. Con
 * [salir] acaba apartándose 400 m de la carretera (cierra el subtramo en vivo, sin esperar al final de la conducción).
 */
private fun trozo(
    kmh: Double,
    desdeM: Double,
    hastaM: Double,
    base: Long = 9_000_000L,
    salir: Boolean = false,
): List<Fijacion> {
    val v = kmh / 3.6
    val pasos = ((hastaM - desdeM) / v).toInt()
    val enCarretera = (0..pasos).map { k -> Fijacion(puntoA(CALOBRA, desdeM + v * k), base + k * 1000L, v, null, 5.0) }
    if (!salir) return enCarretera
    val norte = PuntoGeo(1.0, 0.0)
    val fuera =
        (1..5).map { k ->
            val p = desplazar(puntoA(CALOBRA, hastaM), PuntoGeo(0.0, 0.0), norte, 400.0)
            Fijacion(p, base + (pasos + k) * 1000L, v, null, 5.0)
        }
    return enCarretera + fuera
}

/** Fuente que da las fijaciones a 1 Hz de tiempo virtual (la primera tras 1 s: la sesión ya ha cargado los tramos). */
private class FuenteDeRuta(
    private val fijaciones: List<Fijacion>,
) : FuenteUbicacion {
    override fun fijaciones(): Flow<Fijacion> =
        flow {
            delay(1000)
            for (f in fijaciones) {
                emit(f)
                delay(1000)
            }
        }

    override fun tienePermiso() = true
}

private object EnrutadorNulo : Enrutador {
    override suspend fun ruta(
        origen: PuntoGeo,
        destino: PuntoGeo,
        perfil: PerfilRuta,
    ): ResultadoRuta = error("el modo libre no calcula rutas")
}

/** Recorridos en memoria con la regla real: menos de 1 km se descarta. */
private class RecorridosEnMemoria(
    private val alTerminar: () -> Unit = {},
) : RepositorioRecorridos {
    private val puntosPorId = HashMap<Long, MutableList<PuntoRecorrido>>()
    private var siguiente = 1L

    /** Los recorridos que se abrieron (con la salida; antes de darla no hay ninguno). */
    val abiertos = mutableListOf<Long>()

    override suspend fun empezar(destinoNombre: String?): Long =
        siguiente++.also {
            abiertos += it
            puntosPorId[it] = mutableListOf()
        }

    override suspend fun anadirPuntos(
        id: Long,
        puntos: List<PuntoRecorrido>,
    ) {
        puntosPorId.getValue(id) += puntos
    }

    override suspend fun terminar(id: Long): Recorrido? {
        alTerminar()
        val puntos = puntosPorId.getValue(id)
        val distancia = puntos.map { PuntoGeo(it.lat, it.lon) }.distanciaRecorrido()
        return if (distancia < RepositorioRecorridos.DISTANCIA_MINIMA_M) {
            puntosPorId.remove(id)
            null
        } else {
            Recorrido(id, puntos.first().tiempoMs, puntos.last().tiempoMs, distancia, null)
        }
    }

    override suspend fun idsEnCurso() = emptyList<Long>()

    override fun listar() = emptyFlow<List<Recorrido>>()

    override suspend fun puntos(id: Long) = puntosPorId[id].orEmpty()

    override suspend fun borrar(id: Long) = Unit
}

/** Tramos en memoria que guardan lo mismo que Room (con el mismo codec), para probar el viaje de ida y vuelta. */
private class TramosEnMemoria : RepositorioTramos {
    val tramos = LinkedHashMap<String, TramoEntity>()
    val pasadas = ArrayList<PasadaEntity>()

    /** Simula el redondeo al milímetro de Room hacia abajo en la meta de las pasadas de [pasadasParaSubtramos]. */
    var marcasUnMilimetroCortas = false

    /** Cuántos guardados de pasada fallan aún (simula la base caída). */
    var fallosDeGuardado = 0

    /** Subtramos guardados: recorrido, hecho y epoch de inicio. */
    val subtramos = ArrayList<Triple<Long?, SubtramoHecho, Long>>()

    override fun observarResumenes(filtro: FiltroTramos): Flow<List<ResumenTramo>> = emptyFlow()

    override fun observarPerfil(): Flow<EstadisticasPerfil> = emptyFlow()

    override suspend fun tramo(tramoId: String): Tramo? = tramos[tramoId]?.aTramo()

    override suspend fun pasadasParaSubtramos(): Map<String, List<Pasada>> =
        pasadas
            .sortedBy { it.totalMs }
            // Como Room (`todasLasMarcasDePasadas`): sin tramo a mano, las marcas no se ajustan
            // a cortes ni meta.
            .mapNotNull { fila -> fila.aPasada(emptyList())?.let(::redondeada) }
            .groupBy { it.tramoId }

    /**
     * Si [marcasUnMilimetroCortas], la última marca (la meta) queda 1 mm antes, como cuando el redondeo al milímetro de
     * Room la deja por debajo de la meta (a veces cae por encima, según la longitud del tramo).
     */
    private fun redondeada(pasada: Pasada): Pasada {
        if (!marcasUnMilimetroCortas) return pasada
        val meta = pasada.tiempos.last()
        val marcas = pasada.tiempos.dropLast(1) + meta.copy(distanciaM = meta.distanciaM - 0.001)
        return pasada.copy(tiempos = marcas)
    }

    override suspend fun guardarSubtramo(
        recorridoId: Long?,
        hecho: SubtramoHecho,
        inicioEpochMs: Long,
    ) {
        subtramos += Triple(recorridoId, hecho, inicioEpochMs)
    }

    override fun observarSubtramosDeRecorrido(recorridoId: Long): Flow<List<SubtramoGuardado>> = emptyFlow()

    override fun observarSubtramosDeTramo(tramoId: String): Flow<List<SubtramoGuardado>> = emptyFlow()

    override suspend fun pasadasDetalladas(tramoId: String): List<PasadaDetallada> = emptyList()

    override suspend fun mejorPasadaDetallada(tramoId: String): PasadaDetallada? = null

    override suspend fun renombrar(
        tramoId: String,
        nombre: String?,
    ) = Unit

    override suspend fun marcarFavorito(
        tramoId: String,
        favorito: Boolean,
    ) = Unit

    override fun observarMejorPasada(tramoId: String): Flow<Pasada?> = emptyFlow()

    override suspend fun cronometrables(): List<TramoCronometrable> =
        tramos.values.mapNotNull { fila -> fila.aTramo()?.let { TramoCronometrable(it, mejorPasada(fila.id)) } }

    override suspend fun mejorPasada(tramoId: String): Pasada? {
        val tramo = tramos[tramoId]?.aTramo() ?: return null
        return pasadas.filter { it.tramoId == tramoId }.minByOrNull { it.totalMs }?.aPasada(tramo.cortesExactosM())
    }

    override suspend fun crear(
        tramo: Tramo,
        nombre: String?,
        nombreAutomatico: String?,
        creadoEnMs: Long,
        primera: Pasada,
        origen: OrigenPasada,
    ) {
        tramos[tramo.id] = tramo.aEntidad(nombre, creadoEnMs, nombreAutomatico)
        guardarPasada(primera, origen)
    }

    override suspend fun crearSinPasadas(
        tramo: Tramo,
        nombre: String?,
        nombreAutomatico: String?,
        creadoEnMs: Long,
    ) {
        tramos[tramo.id] = tramo.aEntidad(nombre, creadoEnMs, nombreAutomatico)
    }

    override suspend fun guardarPasada(
        pasada: Pasada,
        origen: OrigenPasada,
    ): Long {
        if (fallosDeGuardado > 0) {
            fallosDeGuardado--
            error("base caída")
        }
        val tramo = checkNotNull(tramos[pasada.tramoId]?.aTramo())
        pasadas += pasada.aEntidad(origen, tramo.cortesExactosM()).copy(id = pasadas.size + 1L)
        return pasadas.size.toLong()
    }

    override suspend fun guardarCortes(
        tramoId: String,
        sectores: List<Double>,
        microsectores: List<Double>,
    ) = Unit

    override suspend fun borrar(tramoId: String) {
        tramos.remove(tramoId)
        pasadas.removeAll { it.tramoId == tramoId }
    }
}

private class LocutorAnotador : Locutor {
    override val hablando: StateFlow<Boolean> = MutableStateFlow(false)
    val dichas = mutableListOf<String>()

    override fun usarVoz(v: VozCopiloto) = Unit

    override fun preparar(textos: List<String>) = Unit

    override fun decir(
        texto: String,
        prioridad: PrioridadVoz,
        caducaMs: Long?,
    ) {
        dichas += texto
    }

    override fun duracionEstimadaS(texto: String) = 1.0

    override fun probar(v: VozCopiloto) = Unit

    override fun cerrar() = Unit
}

private class Conducida(
    val publicados: List<CronoEnCurso?>,
    val dichas: List<String>,
) {
    /** Lo publicado mientras duró la conducción (sin el `null` final). */
    val estados: List<CronoEnCurso> get() = publicados.filterNotNull()
}

class SesionCronoTest {
    private val tramos = TramosEnMemoria()
    private var pasadasAlTerminar = -1
    private val recorridos = RecorridosEnMemoria { pasadasAlTerminar = tramos.pasadas.size }
    private var idsNuevos = 0
    private val anclado = mutableListOf<String?>()
    private val ediciones = EdicionesFalsas()

    /**
     * Conduce una sesión libre completa con las [fijaciones]; [modo] da voz al copiloto (null: sin copiloto). La salida
     * es siempre manual: se da a los [darSalidaEnMs] de tiempo virtual (por defecto, antes de la primera fijación) o
     * nunca con null.
     */
    @Suppress("LongParameterList") // un parámetro por escenario: modo, solicitud, cronometrar y salida
    private suspend fun TestScope.conducir(
        fijaciones: List<Fijacion>,
        modo: ModoCopiloto? = null,
        solicitud: SolicitudNavegacion = SolicitudNavegacion.Libre,
        cronometrar: Boolean = true,
        darSalidaEnMs: Long? = SALIDA_ANTES_DE_LA_PRIMERA_MS,
        via: ViaActual? = null,
    ): Conducida {
        val publicados = mutableListOf<CronoEnCurso?>()
        val locutor = LocutorAnotador()
        val crono =
            SesionCrono(
                tramos,
                { publicados += it },
                { testScheduler.currentTime },
                { "tramo-${++idsNuevos}" },
                nombrar = { "Ma-2141 · Escorca" },
                anclarEdiciones = { anclado += it?.id },
            )
        // La salida la da Joan con la cuenta atrás: aquí, a los [darSalidaEnMs] de tiempo virtual.
        darSalidaEnMs?.let {
            launch {
                delay(it)
                crono.darSalida(testScheduler.currentTime)
            }
        }
        val copiloto =
            modo?.let { CopilotoVoz(locutor, flowOf(AjustesConduccion(modoCopiloto = it, voz = VozCopiloto.DAVEFX))) }
        SesionNavegacion(
            FuenteDeRuta(fijaciones),
            EnrutadorNulo,
            recorridos,
            reloj = { testScheduler.currentTime },
            publicar = {},
            motivoSinGps = "sin GPS",
            copiloto = copiloto,
            alertas =
                via?.let { SesionAlertas(RadaresFalso(emptyList()), IncidenciasFalso(), ViaFalsa(it), {}, { 0L }) },
            crono = crono,
            tramos = tramos,
            cronometrar = { cronometrar },
            ediciones = ediciones,
            frenoRecalculo = { FrenoRecalculo(0, 0, 0.0) },
        ).correr(solicitud)
        return Conducida(publicados, locutor.dichas)
    }

    @Test
    fun `una primera conduccion de mas de un kilometro crea un tramo con su primera pasada`() =
        runTest {
            val c = conducir(conduccion(40.0))

            assertEquals(listOf("tramo-1"), tramos.tramos.keys.toList())
            assertEquals(1, tramos.pasadas.size)
            val pasada = checkNotNull(tramos.mejorPasada("tramo-1"))
            val esperadoMs = (CALOBRA.longitudMetros() - Tramo.META_ANTES_M) / (40.0 / 3.6) * 1000.0
            assertEquals(esperadoMs, pasada.totalMs.toDouble(), 3_000.0)
            // Sin tramo conocido solo hay un cronómetro de la conducción, y al cerrar no publica nada más.
            assertTrue(c.estados.all { it.tramo == null && !it.hayMejorPasada && it.deltaMs == null })
            assertTrue(c.estados.last().transcurridoMs > 1_000_000L)
            assertNull(c.publicados.last())
        }

    @Test
    fun `al cerrar la conduccion las ediciones sin tramo se anclan al tramo nuevo`() =
        runTest {
            conducir(conduccion(40.0))

            assertEquals(listOf<String?>("tramo-1"), anclado)
        }

    @Test
    fun `una pasada de reconocimiento no crea tramos ni guarda pasadas ni ancla ediciones`() =
        runTest {
            conducir(conduccion(40.0))
            val tramosAntes = tramos.tramos.size
            val pasadasAntes = tramos.pasadas.size
            anclado.clear()

            val c = conducir(conduccion(10.0), solicitud = SolicitudNavegacion.Reconocimiento("tramo-1"))

            assertEquals(tramosAntes, tramos.tramos.size)
            assertEquals(pasadasAntes, tramos.pasadas.size)
            assertTrue(anclado.isEmpty())
            assertTrue(c.estados.isEmpty())
        }

    @Test
    fun `el tramo nuevo guarda su nombre automatico y cada pasada su recorrido y su intervalo de puntos`() =
        runTest {
            conducir(conduccion(40.0))
            val primera = tramos.pasadas.single()
            val tramo = checkNotNull(tramos.tramos["tramo-1"])

            assertEquals("Ma-2141 · Escorca", tramo.nombreAutomatico)
            assertNull(tramo.nombre)
            assertEquals(1L, primera.recorridoId)
            val desde = checkNotNull(primera.puntosDesdeMs)
            val hasta = checkNotNull(primera.puntosHastaMs)
            assertEquals(primera.totalMs, hasta - desde)
            val puntos = recorridos.puntos(1L)
            assertTrue(desde >= puntos.first().tiempoMs && hasta <= puntos.last().tiempoMs)
            assertTrue(puntos.last().tiempoMs - hasta <= 15_000L)

            // Una segunda pasada (completada en vivo) también guarda de qué conducción sale.
            conducir(conduccion(60.0, margenM = 100.0, base = 9_000_000L))
            val segunda = tramos.pasadas.last()
            assertEquals(2L, segunda.recorridoId)
            assertEquals(segunda.totalMs, checkNotNull(segunda.puntosHastaMs) - checkNotNull(segunda.puntosDesdeMs))
            // El intervalo va en epoch, como los puntos del recorrido (no en el reloj de las fijaciones).
            val puntos2 = recorridos.puntos(2L)
            assertTrue(checkNotNull(segunda.puntosDesdeMs) >= puntos2.first().tiempoMs)
            assertTrue(checkNotNull(segunda.puntosHastaMs) <= puntos2.last().tiempoMs)
            // Sin crear otro tramo, el nombre del primero no se toca.
            assertEquals(listOf("tramo-1"), tramos.tramos.keys.toList())
        }

    @Test
    fun `la pasada en vivo solapa con la que saldria de trocear los puntos grabados y no se guarda otra`() =
        runTest {
            conducir(conduccion(40.0))
            conducir(conduccion(60.0, margenM = 100.0, base = 9_000_000L))
            val viva = tramos.pasadas.last()
            val tramo = checkNotNull(tramos.tramo("tramo-1"))

            // Lo que reconstruiría `GuardadorTramosVia` de los puntos del recorrido: el mismo intervalo (±) que la
            // viva.
            val repetida = checkNotNull(RepeticionPasada.repetir(tramo, recorridos.puntos(2L)))

            val comun =
                minOf(checkNotNull(viva.puntosHastaMs), repetida.hastaMs) -
                    maxOf(checkNotNull(viva.puntosDesdeMs), repetida.desdeMs)
            val corto = minOf(viva.totalMs, repetida.pasada.totalMs)
            assertTrue("solape $comun de $corto", comun > 0 && comun >= corto * GuardadorTramosVia.UMBRAL_SOLAPE)
        }

    @Test
    fun `al cruzar la meta la pasada queda guardada antes de cerrar y el resultado trae sus ids`() =
        runTest {
            conducir(conduccion(40.0))

            val c = conducir(conduccion(60.0, margenM = 100.0, base = 9_000_000L))

            // Al cerrar el recorrido (antes de cerrar el cronómetro) las dos pasadas ya estaban en la base.
            assertEquals(2, pasadasAlTerminar)
            val guardada = tramos.pasadas.last()
            assertEquals(2L, guardada.recorridoId)
            val resultados = c.estados.mapNotNull { it.resultado }
            // Primero se publica la meta sin ids y en cuanto se guarda, con ellos.
            assertNull(resultados.first().pasadaId)
            val ultimo = resultados.last()
            assertEquals("tramo-1", ultimo.tramoId)
            assertEquals(guardada.id, ultimo.pasadaId)
            assertEquals(guardada.totalMs, ultimo.totalMs)
        }

    @Test
    fun `cerrar no duplica la pasada ya guardada al cruzar la meta`() =
        runTest {
            conducir(conduccion(40.0))

            conducir(conduccion(60.0, margenM = 100.0, base = 9_000_000L))

            assertEquals(2, tramos.pasadas.size)
            assertEquals(1, tramos.pasadas.count { it.recorridoId == 2L })
            val ids = tramos.pasadas.map { it.id }
            assertEquals(ids.size, ids.toSet().size)
        }

    @Test
    fun `si falla el guardado al cruzar la meta el resultado va sin ids, la conduccion sigue y cerrar la reintenta`() =
        runTest {
            conducir(conduccion(40.0))
            tramos.fallosDeGuardado = 1

            val c = conducir(conduccion(60.0, margenM = 100.0, base = 9_000_000L))

            val resultado = checkNotNull(c.estados.last { it.resultado != null }.resultado)
            assertNull(resultado.tramoId)
            assertNull(resultado.pasadaId)
            assertNull(c.publicados.last())
            assertEquals(1, pasadasAlTerminar)
            assertEquals(2, tramos.pasadas.size)
        }

    @Test
    fun `si la base no se recupera no se guarda la pasada pero la conduccion termina sin ids`() =
        runTest {
            conducir(conduccion(40.0))
            tramos.fallosDeGuardado = 99

            val c = conducir(conduccion(60.0, margenM = 100.0, base = 9_000_000L))

            val resultado = checkNotNull(c.estados.last { it.resultado != null }.resultado)
            assertNull(resultado.pasadaId)
            assertEquals(1, tramos.pasadas.size)
            assertNull(c.publicados.last())
        }

    @Test
    fun `una conduccion de menos de un kilometro no crea tramo`() =
        runTest {
            conducir(conduccion(40.0, hastaM = 800.0))

            assertTrue(tramos.tramos.isEmpty())
            assertTrue(tramos.pasadas.isEmpty())
        }

    @Test
    fun `la segunda conduccion por el tramo lo detecta, publica el delta y guarda la pasada sin duplicarlo`() =
        runTest {
            conducir(conduccion(40.0))
            val lenta = checkNotNull(tramos.mejorPasada("tramo-1"))

            val c = conducir(conduccion(60.0, margenM = 100.0, base = 9_000_000L))

            assertEquals(listOf("tramo-1"), tramos.tramos.keys.toList())
            assertEquals(2, tramos.pasadas.size)
            val rapida = checkNotNull(tramos.mejorPasada("tramo-1"))
            assertTrue(rapida.totalMs < lenta.totalMs)

            // Tramo conocido: HUD con delta negativo en vivo, parciales de sectores y microsectores y la marca.
            val enTramo = c.estados.filter { it.tramo != null && it.resultado == null }
            assertTrue(enTramo.isNotEmpty())
            assertTrue(enTramo.all { it.hayMejorPasada && it.tramo?.id == "tramo-1" })
            val deltas = enTramo.mapNotNull { it.deltaMs }
            assertTrue(deltas.size > 50)
            assertTrue("delta ${deltas.last()}", deltas.last() < -10_000L)
            val ultimo = enTramo.last()
            assertEquals(3, ultimo.parciales.count { it.tipo == TipoCorte.SECTOR })
            assertTrue(ultimo.parciales.count { it.tipo == TipoCorte.MICROSECTOR } >= 10)
            assertEquals(ultimo.parciales.last(), ultimo.ultimaMarca)
            assertTrue(ultimo.parciales.all { (it.deltaAcumuladoMs ?: 0L) < 0L })
            assertTrue(ultimo.progresoM > 1_000.0)

            // Al cruzar la meta: resultado con el total, el delta final y nuevo mejor.
            val resultado = checkNotNull(c.estados.last { it.resultado != null }.resultado)
            assertEquals(rapida.totalMs, resultado.totalMs)
            assertEquals(rapida.totalMs - lenta.totalMs, resultado.deltaMs)
            assertTrue(resultado.nuevoMejor)
            assertEquals(lenta.totalMs, resultado.mejorAnteriorMs)
            assertNull(c.publicados.last())
        }

    @Test
    fun `con tramo vivo y mejor pasada se publica el fantasma y va por detras de un coche mas rapido`() =
        runTest {
            val primera = conducir(conduccion(40.0))
            assertTrue(primera.estados.all { it.fantasma == null })

            val c = conducir(conduccion(60.0, margenM = 100.0, base = 9_000_000L))

            val vivos = c.estados.filter { it.tramo != null && it.resultado == null }
            val conFantasma = vivos.filter { it.fantasma != null }
            assertTrue(conFantasma.size > 50)
            val ultimo = conFantasma.last()
            val fantasma = checkNotNull(ultimo.fantasma)
            val detras = fantasma.distanciaM < ultimo.progresoM
            assertTrue("fantasma ${fantasma.distanciaM} y coche ${ultimo.progresoM}", detras)
            // Avanza con el cronómetro: nunca retrocede.
            val distancias = conFantasma.map { checkNotNull(it.fantasma).distanciaM }
            assertEquals(distancias.sorted(), distancias)
            // Sin tramo vivo (antes de entrar o tras la meta) no hay fantasma.
            assertTrue(c.estados.filter { it.tramo == null || it.resultado != null }.all { it.fantasma == null })
            // Con una sola pasada la media sería el propio récord: solo hay fantasma y delta del récord.
            assertTrue(conFantasma.all { e -> e.fantasmas.map { it.tipo } == listOf(TipoFantasma.RECORD) })
            assertTrue(vivos.all { it.deltaMediaMs == null })
        }

    @Test
    fun `con tres pasadas se publican el fantasma del record y el de la media y sus dos deltas`() =
        runTest {
            conducir(conduccion(40.0))
            conducir(conduccion(60.0, margenM = 100.0, base = 9_000_000L))
            assertEquals(2, tramos.pasadas.size)

            // 50 km/h constantes: más lento que el récord (60) pero más rápido que la media de 40 y 60 (~48).
            val c = conducir(conduccion(50.0, margenM = 100.0, base = 9_000_000L))

            assertEquals(3, tramos.pasadas.size)
            val vivos = c.estados.filter { it.tramo != null && it.resultado == null }
            val conDos = vivos.filter { it.fantasmas.size == 2 }
            assertTrue(conDos.size > 50)
            val tipos = listOf(TipoFantasma.RECORD, TipoFantasma.MEDIA)
            assertTrue(conDos.all { e -> e.fantasmas.map { it.tipo } == tipos })
            val ultimo = conDos.last()
            val record = checkNotNull(ultimo.fantasmas.first { it.tipo == TipoFantasma.RECORD }).posicion
            val media = checkNotNull(ultimo.fantasmas.first { it.tipo == TipoFantasma.MEDIA }).posicion
            // Orden en el tramo: el récord va por delante, luego el coche (50 km/h) y detrás la media (~48 km/h).
            assertTrue("record ${record.distanciaM}, coche ${ultimo.progresoM}", record.distanciaM > ultimo.progresoM)
            assertTrue("coche ${ultimo.progresoM}, media ${media.distanciaM}", ultimo.progresoM > media.distanciaM)
            // Delta principal contra el récord (más lento: positivo); el de la media (más rápido: negativo).
            val conDeltas = vivos.filter { it.progresoM > 500.0 && it.deltaMs != null && it.deltaMediaMs != null }
            assertTrue(conDeltas.size > 50)
            assertTrue(conDeltas.all { checkNotNull(it.deltaMs) > 0L })
            assertTrue(conDeltas.all { checkNotNull(it.deltaMediaMs) < 0L })
            // Tras la meta no quedan fantasmas ni delta de media.
            val tras = c.estados.filter { it.resultado != null }
            assertTrue(tras.all { it.fantasmas.isEmpty() && it.deltaMediaMs == null })
            // El resumen final lleva los parciales por sector y el delta contra la media.
            val resultado = checkNotNull(tras.last().resultado)
            // Los sectores cerrados en vivo más el último, que cierra la meta.
            val sectoresEnVivo = vivos.last().parciales.count { it.tipo == TipoCorte.SECTOR }
            assertEquals(sectoresEnVivo + 1, resultado.parcialesSector.size)
            assertTrue(resultado.parcialesSector.all { it.tipo == TipoCorte.SECTOR })
            assertEquals(resultado.totalMs, resultado.parcialesSector.last().tiempoMs)
            assertTrue(checkNotNull(resultado.deltaMediaMs) < 0L)
            assertEquals(resultado.totalMs - checkNotNull(resultado.mediaMs), resultado.deltaMediaMs)
        }

    @Test
    fun `la media sale aunque las pasadas leidas de la base acaben un milimetro antes de la meta`() =
        runTest {
            // Regresión (Ma-15 creciente): la media se descartaba y solo salía el fantasma del récord.
            conducir(conduccion(40.0))
            conducir(conduccion(60.0, margenM = 100.0, base = 9_000_000L))
            tramos.marcasUnMilimetroCortas = true

            val c = conducir(conduccion(50.0, margenM = 100.0, base = 9_000_000L))

            val vivos = c.estados.filter { it.tramo != null && it.resultado == null }
            assertTrue(vivos.count { it.fantasmas.size == 2 } > 50)
            assertTrue(vivos.any { it.progresoM > 500.0 && it.deltaMediaMs != null })
        }

    @Test
    fun `un trayecto que solo recorre parte de un tramo guardado no lo completa y crea un tramo nuevo`() =
        runTest {
            conducir(conduccion(40.0))

            val c = conducir(conduccion(60.0, margenM = 100.0, hastaM = 6_000.0, base = 9_000_000L))

            assertEquals(listOf("tramo-1", "tramo-2"), tramos.tramos.keys.toList())
            assertEquals(1, tramos.pasadas.count { it.tramoId == "tramo-1" })
            assertEquals(1, tramos.pasadas.count { it.tramoId == "tramo-2" })
            assertTrue(c.estados.none { it.resultado != null })
            assertTrue(c.estados.any { it.tramo != null && it.hayMejorPasada })
        }

    @Test
    fun `una tercera conduccion mas lenta no es mejor pero se guarda y se compara con la mejor`() =
        runTest {
            conducir(conduccion(60.0))
            val mejor = checkNotNull(tramos.mejorPasada("tramo-1"))

            val c = conducir(conduccion(40.0, margenM = 100.0, base = 9_000_000L))

            assertEquals(1, tramos.tramos.size)
            assertEquals(2, tramos.pasadas.size)
            assertEquals(mejor.totalMs, checkNotNull(tramos.mejorPasada("tramo-1")).totalMs)
            val resultado = checkNotNull(c.estados.last { it.resultado != null }.resultado)
            assertFalse(resultado.nuevoMejor)
            assertTrue(checkNotNull(resultado.deltaMs) > 10_000L)
            assertEquals(mejor.totalMs, resultado.mejorAnteriorMs)
        }

    @Test
    fun `las frases de delta suenan en modo completo y no con solo dos canales`() =
        runTest {
            conducir(conduccion(40.0))

            val completo = conducir(conduccion(60.0, margenM = 100.0, base = 9_000_000L), ModoCopiloto.COMPLETO)
            val notas =
                conducir(conduccion(60.0, margenM = 100.0, base = 9_500_000L), ModoCopiloto.ALERTAS_Y_RUTA)

            // Tres sectores y la meta, todos más rápidos que la mejor pasada guardada (la de 40 km/h)...
            assertEquals(4, completo.dichas.size)
            assertTrue(completo.dichas.all { it.startsWith("menos") })
            // ...y en la tercera conducción la mejor ya es la de 60 km/h, pero sin voz de crono sin los tres canales.
            assertEquals(emptyList<String>(), notas.dichas)
            assertEquals(1, tramos.tramos.size)
            assertEquals(3, tramos.pasadas.size)
        }

    @Test
    fun `al entrar en un tramo el copiloto dice el limite de la via antes de los deltas`() =
        runTest {
            conducir(conduccion(40.0))

            val c =
                conducir(
                    conduccion(60.0, margenM = 100.0, base = 9_000_000L),
                    ModoCopiloto.COMPLETO,
                    via = ViaActual("Ma-2141", "Ma-2141", 90),
                )

            assertEquals(5, c.dichas.size)
            assertEquals("límite noventa", c.dichas.first())
            assertEquals(1, c.dichas.count { it.startsWith("límite") })
        }

    @Test
    fun `sin limite conocido en la salida del tramo no se dice nada del limite`() =
        runTest {
            conducir(conduccion(40.0))

            val c =
                conducir(
                    conduccion(60.0, margenM = 100.0, base = 9_000_000L),
                    ModoCopiloto.COMPLETO,
                    via = ViaActual("Ma-2141", "Ma-2141", null),
                )

            assertEquals(4, c.dichas.size)
            assertTrue(c.dichas.none { it.startsWith("límite") })
        }

    @Test
    fun `el cronometro de una conduccion sin tramo cuenta desde el inicio de la sesion`() =
        runTest {
            val c = conducir(conduccion(40.0, hastaM = 800.0))

            val tiempos = c.estados.map { it.transcurridoMs }
            assertEquals(tiempos.sorted(), tiempos)
            assertTrue(tiempos.last() >= 20_000L)
            assertTrue(c.estados.all { it.tramo == null })
            assertNotNull(c.publicados.lastOrNull { it != null })
        }

    @Test
    fun `con cronometrar desactivado no se crean tramos ni pasadas ni se publica cronometro`() =
        runTest {
            val c = conducir(conduccion(40.0), cronometrar = false)

            assertTrue(tramos.tramos.isEmpty())
            assertTrue(tramos.pasadas.isEmpty())
            assertTrue(c.publicados.isEmpty())
            assertTrue(anclado.isEmpty())
        }

    @Test
    fun `con cronometrar desactivado lo dictado sin tramo se descarta al cerrar`() =
        runTest {
            conducir(conduccion(40.0), cronometrar = false)

            assertEquals(listOf<String?>(null), ediciones.anclajes)
        }

    @Test
    fun `con cronometrar activado lo dictado sin tramo se ancla al tramo nuevo`() =
        runTest {
            conducir(conduccion(40.0))

            assertEquals(listOf<String?>("tramo-1"), anclado)
        }

    @Test
    fun `con cronometrar desactivado no se detectan los tramos guardados`() =
        runTest {
            conducir(conduccion(40.0))
            val antes = tramos.pasadas.size

            val c = conducir(conduccion(40.0), cronometrar = false)

            assertEquals(1, tramos.tramos.size)
            assertEquals(antes, tramos.pasadas.size)
            assertTrue(c.publicados.isEmpty())
        }

    @Test
    fun `el cronometro no cuenta hasta darSalida y despues cuenta desde ella`() =
        runTest {
            val parado = (0 until 30).map { Fijacion(CALOBRA.first(), 5_000_000L + it * 1000L, 0.0, null, 5.0) }
            val movimiento = conduccion(40.0, hastaM = 800.0, base = 5_030_000L)
            val c = conducir(parado + movimiento, darSalidaEnMs = 30_500L)

            // Mientras no se da la salida no hay cronómetro; después cuenta desde ella.
            assertTrue(c.estados.first().transcurridoMs == 0L)
            assertFalse(c.estados.first().enMarcha)
            assertTrue(c.estados.last().enMarcha)
            val duracionMs = (movimiento.size - 1) * 1000L
            assertEquals(
                duracionMs.toDouble(),
                c.estados
                    .last()
                    .transcurridoMs
                    .toDouble(),
                3_000.0,
            )
        }

    @Test
    fun `antes de darSalida la sesion publica listo sin tiempo y al darla pasa a en marcha`() =
        runTest {
            val parado = (0 until 30).map { Fijacion(CALOBRA.first(), 5_000_000L + it * 1000L, 0.0, null, 5.0) }
            val c = conducir(parado + conduccion(40.0, hastaM = 800.0, base = 5_030_000L), darSalidaEnMs = 30_500L)

            val listos = c.estados.takeWhile { !it.enMarcha }
            assertTrue(listos.size >= 29)
            assertTrue(listos.all { it.tramo == null && it.transcurridoMs == 0L && it.resultado == null })
            assertTrue(listos.all { it.esperaSalidaManual })
            assertTrue(c.estados.drop(listos.size).all { it.enMarcha && !it.esperaSalidaManual })
            assertTrue(c.estados.drop(listos.size).isNotEmpty())
        }

    @Test
    fun `el tramo nuevo empieza en la salida y no en el rato parado`() =
        runTest {
            val parado = (0 until 40).map { Fijacion(CALOBRA.first(), 5_000_000L + it * 1000L, 0.0, null, 5.0) }
            val c = conducir(parado + conduccion(40.0, base = 5_040_000L), darSalidaEnMs = 40_500L)

            val pasada = checkNotNull(tramos.mejorPasada("tramo-1"))
            val esperadoMs = (CALOBRA.longitudMetros() - Tramo.META_ANTES_M) / (40.0 / 3.6) * 1000.0
            assertEquals(esperadoMs, pasada.totalMs.toDouble(), 3_000.0)
            // El tramo creado arranca donde se dio la salida, sin cientos de puntos repetidos del aparcamiento.
            val traza = checkNotNull(tramos.tramo("tramo-1")).traza
            assertTrue(traza.first().distanciaA(CALOBRA.first()) < 30.0)
            assertNull(c.publicados.last())
        }

    @Test
    fun `sin darSalida el movimiento no cronometra, no detecta tramos ni graba el recorrido`() =
        runTest {
            val c = conducir(conduccion(40.0, hastaM = 800.0), darSalidaEnMs = null)

            assertTrue(c.estados.isNotEmpty())
            assertTrue(c.estados.none { it.enMarcha })
            assertTrue(c.estados.all { it.esperaSalidaManual && it.transcurridoMs == 0L })
            // Sin salida no hay recorrido abierto, ni tramo ni pasada, aunque el coche se haya movido.
            assertTrue(recorridos.abiertos.isEmpty())
            assertTrue(tramos.tramos.isEmpty())
            assertTrue(tramos.pasadas.isEmpty())
        }

    @Test
    fun `sin darSalida un tramo guardado no se detecta y no hay fantasma ni pasada`() =
        runTest {
            conducir(conduccion(40.0))
            val pasadasAntes = tramos.pasadas.size

            val c = conducir(conduccion(60.0, margenM = 100.0, base = 9_000_000L), darSalidaEnMs = null)

            assertTrue(c.estados.all { it.tramo == null && it.fantasma == null && it.resultado == null })
            assertTrue(c.estados.all { it.esperaSalidaManual && !it.enMarcha })
            assertEquals(pasadasAntes, tramos.pasadas.size)
            // Solo se abrió el recorrido de la primera conducción (con salida).
            assertEquals(1, recorridos.abiertos.size)
        }

    @Test
    fun `tras darSalida se abre el recorrido y se cronometra`() =
        runTest {
            val c = conducir(conduccion(40.0, hastaM = 1_800.0), darSalidaEnMs = 10_500L)

            assertEquals(1, recorridos.abiertos.size)
            val primeros = c.estados.takeWhile { !it.enMarcha }
            assertTrue(primeros.all { it.esperaSalidaManual })
            assertTrue(c.estados.last().enMarcha)
            // El recorrido empieza con la salida: su primera marca es posterior a los 10,5 s.
            assertTrue(recorridos.puntos(1L).first().tiempoMs >= 10_500L)
        }

    @Test
    fun `arrancar publica ya el estado listo y pide la cuenta atras solo en el guiado`() =
        runTest {
            val publicados = mutableListOf<CronoEnCurso?>()
            val libre = SesionCrono(tramos, { publicados += it }, { 10_000L })
            libre.arrancar(this)
            val guiado = SesionCrono(tramos, { publicados += it }, { 10_000L })
            guiado.arrancar(this, cuentaAtrasAlEmpezar = true)
            testScheduler.runCurrent()

            val (a, b) = publicados.filterNotNull()
            assertTrue(a.esperaSalidaManual && !a.enMarcha && !a.cuentaAtrasAlEmpezar)
            assertTrue(b.esperaSalidaManual && !b.enMarcha && b.cuentaAtrasAlEmpezar)
            assertFalse(guiado.conSalida)

            guiado.darSalida(10_000L)
            assertTrue(guiado.conSalida)
            val tras = checkNotNull(publicados.last())
            assertTrue(tras.enMarcha && !tras.esperaSalidaManual && !tras.cuentaAtrasAlEmpezar)
        }

    @Test
    fun `darSalida sin arrancar la sesion no publica nada`() =
        runTest {
            val publicados = mutableListOf<CronoEnCurso?>()
            val crono = SesionCrono(tramos, { publicados += it }, { 10_000L })

            crono.darSalida(10_000L)

            assertTrue(publicados.isEmpty())
            assertTrue(crono.conSalida)
        }

    @Test
    fun `darSalida pone en marcha el cronometro desde ese instante y el tramo nuevo empieza ahi`() =
        runTest {
            val c = conducir(conduccion(40.0), darSalidaEnMs = 30_000L)

            val esperando = c.estados.takeWhile { !it.enMarcha }
            assertTrue(esperando.size >= 25)
            assertTrue(esperando.all { it.esperaSalidaManual && it.transcurridoMs == 0L })
            val enMarcha = c.estados.drop(esperando.size)
            assertTrue(enMarcha.isNotEmpty())
            assertTrue(enMarcha.none { it.esperaSalidaManual })
            // Cuenta desde la salida (a los 30 s), no desde que empezó la conducción.
            val duracionMs = c.estados.size * 1000L
            assertTrue(enMarcha.last().transcurridoMs in 1L until duracionMs - 25_000L)
            // El tramo creado arranca donde estaba el coche a los 30 s (unos 320 m de carretera), no en el inicio.
            val inicio = checkNotNull(tramos.tramo("tramo-1")).traza.first()
            val cercano = CALOBRA.indices.minBy { CALOBRA[it].distanciaA(inicio) }
            val saltadoM = CALOBRA.take(cercano + 1).longitudMetros()
            assertTrue("el tramo arranca a $saltadoM m del inicio de la carretera", saltadoM in 250.0..400.0)
        }

    @Test
    fun `darSalida publica en marcha al momento y una segunda salida no cambia la primera`() =
        runTest {
            val publicados = mutableListOf<CronoEnCurso?>()
            var ahora = 10_000L
            val crono = SesionCrono(tramos, { publicados += it }, { ahora })
            crono.arrancar(this)
            testScheduler.runCurrent()
            for (k in 0 until 5) {
                crono.alFijar(Fijacion(CALOBRA.first(), 1_000L + k * 1000L, 12.0, null, 5.0))
            }
            assertFalse(checkNotNull(publicados.last()).enMarcha)
            assertTrue(checkNotNull(publicados.last()).esperaSalidaManual)

            ahora = 12_000L
            crono.darSalida(11_000L)
            val en = checkNotNull(publicados.last())
            assertTrue(en.enMarcha)
            assertFalse(en.esperaSalidaManual)
            assertEquals(1_000L, en.transcurridoMs)

            ahora = 15_000L
            crono.darSalida(14_000L)
            crono.alFijar(Fijacion(CALOBRA.first(), 7_000L, 12.0, null, 5.0))
            assertEquals(4_000L, checkNotNull(publicados.last()).transcurridoMs)
        }

    @Test
    fun `un trozo de mas de un kilometro de un tramo guardado se guarda con su referencia y suena con su signo`() =
        runTest {
            conducir(conduccion(40.0))

            val rapido = conducir(trozo(60.0, 1_000.0, 3_000.0, salir = true), ModoCopiloto.COMPLETO)

            val (recorrido, hecho, _) = tramos.subtramos.single()
            assertEquals(2L, recorrido)
            assertEquals("tramo-1", hecho.tramoRefId)
            assertTrue("longitud ${hecho.longitudM}", hecho.longitudM > 1_000.0)
            val mejor = checkNotNull(hecho.mejorMs)
            assertTrue(hecho.tiempoMs < mejor)
            val frasesRapido = rapido.dichas.filter { it.startsWith("subtramo") }
            assertEquals(1, frasesRapido.size)
            assertTrue(frasesRapido.single(), frasesRapido.single().startsWith("subtramo, menos"))
            assertEquals(mejor, checkNotNull(rapido.estados.last().ultimoSubtramo).mejorMs)
            assertTrue(rapido.estados.any { it.subtramo?.deltaMs != null && it.tramo == null })

            tramos.subtramos.clear()
            val lento = conducir(trozo(30.0, 1_000.0, 3_000.0, base = 12_000_000L, salir = true), ModoCopiloto.COMPLETO)

            val guardado = tramos.subtramos.first().second
            assertTrue(guardado.tiempoMs > checkNotNull(guardado.mejorMs))
            assertTrue(lento.dichas.single { it.startsWith("subtramo") }.startsWith("subtramo, más"))
        }

    @Test
    fun `el subtramo en marcha publica el fantasma de la referencia, sus cortes y los parciales con signo`() =
        runTest {
            conducir(conduccion(40.0))

            val c = conducir(trozo(60.0, 1_000.0, 3_000.0, salir = true))

            val vivos = c.estados.mapNotNull { it.subtramo }
            val conFantasma = vivos.filter { it.fantasma != null }
            assertTrue("hubo fantasma de subtramo", conFantasma.isNotEmpty())
            val ultimo = conFantasma.last()
            // La referencia va a 40 km/h desde el inicio del trozo (~1 km): su cronómetro marca 0 ahí.
            val esperadoM = 1_000.0 + 40.0 / 3.6 * ultimo.transcurridoMs / 1000.0
            assertEquals(esperadoM, checkNotNull(ultimo.fantasma).distanciaM, 150.0)
            assertTrue(ultimo.recorridoM > ultimo.fantasma!!.distanciaM - 1_000.0)
            // Cortes del tramo de la referencia dentro del trozo, relativos a su inicio y con el trozo como barra.
            assertTrue(ultimo.microsectoresM.isNotEmpty())
            assertTrue(ultimo.microsectoresM.all { it > 0.0 && it < ultimo.longitudM })
            assertTrue(ultimo.longitudM > ultimo.recorridoM)
            // Los parciales cerrados van numerados desde 1, a favor (60 km/h contra 40 km/h) y en orden de distancia.
            val micros = ultimo.parciales.filter { it.tipo == TipoCorte.MICROSECTOR }
            assertTrue(micros.isNotEmpty())
            assertEquals((1..micros.size).toList(), micros.map { it.numero })
            assertTrue(micros.all { it.distanciaM <= ultimo.recorridoM })
            assertTrue(micros.mapNotNull { it.diferenciaMs }.all { it < 0L })
            assertTrue(micros.mapNotNull { it.deltaAcumuladoMs }.all { it < 0L })
            assertEquals(ultimo.parciales.lastOrNull(), ultimo.ultimaMarca)
        }

    @Test
    fun `un trozo de menos de un kilometro no se cronometra`() =
        runTest {
            conducir(conduccion(40.0))
            val largo = CALOBRA.longitudMetros()

            val c = conducir(trozo(60.0, largo - 800.0, largo + 100.0), ModoCopiloto.COMPLETO)

            assertTrue(tramos.subtramos.isEmpty())
            assertTrue(c.dichas.none { it.startsWith("subtramo") })
            assertTrue(c.estados.all { it.ultimoSubtramo == null })
        }

    @Test
    fun `con un tramo completo vivo no se publica subtramo ni se guarda el tramo completo como subtramo`() =
        runTest {
            conducir(conduccion(40.0))

            val c = conducir(conduccion(60.0, margenM = 100.0, base = 9_000_000L), ModoCopiloto.COMPLETO)

            assertTrue(c.estados.filter { it.tramo != null && it.resultado == null }.all { it.subtramo == null })
            assertTrue(tramos.subtramos.isEmpty())
            assertTrue(c.dichas.none { it.startsWith("subtramo") })
        }

    @Test
    fun `cerrar la conduccion guarda el subtramo que seguia abierto`() =
        runTest {
            conducir(conduccion(40.0))

            val c = conducir(trozo(60.0, 1_000.0, 3_200.0), ModoCopiloto.COMPLETO)

            val (recorrido, hecho, _) = tramos.subtramos.single()
            assertEquals(2L, recorrido)
            assertEquals("tramo-1", hecho.tramoRefId)
            assertEquals(2_200.0, hecho.longitudM, 100.0)
            assertNotNull(hecho.mejorMs)
            // Cerrado al terminar: no hubo frase en vivo.
            assertTrue(c.dichas.none { it.startsWith("subtramo") })
        }
}
