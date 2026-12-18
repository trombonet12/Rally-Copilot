package app.trombito.rallycopilot.data.ruta

import app.trombito.rallycopilot.data.datosmapa.EsperaDatosSembrados
import app.trombito.rallycopilot.data.region.RegionActiva
import app.trombito.rallycopilot.data.region.RegistroRegiones
import app.trombito.rallycopilot.data.vias.FuenteVias
import app.trombito.rallycopilot.di.DispatcherIo
import app.trombito.rallycopilot.domain.diagnostico.RegistroDiagnostico
import app.trombito.rallycopilot.domain.ritmo.ProveedorPerfilRitmo
import app.trombito.rallycopilot.domain.ruta.Enrutador
import app.trombito.rallycopilot.domain.ruta.PerfilRuta
import app.trombito.rallycopilot.domain.ruta.ResultadoRuta
import app.trombito.rallycopilot.domain.ruta.ViasConocidas
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.precarga.Rectangulo
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import app.trombito.rallycopilot.motor.region.Region as RegionMotor

/** Una región con su tar de teselas de Valhalla (puede no existir aún en disco). */
data class TarRegional(
    val region: RegionMotor,
    val tar: File,
)

/**
 * De dónde salen las regiones con datos de rutas. [catalogo] (todas las regiones conocidas, instaladas o no) y [base]
 * (el tar de la red principal de España) solo hacen falta para las rutas que cruzan de una región a otra.
 */
fun interface FuenteTarsRegionales {
    fun instalados(): List<TarRegional>

    /** Todas las regiones que se pueden descargar (para decir cuál falta); por defecto, solo las instaladas. */
    fun catalogo(): List<RegionMotor> = instalados().map { it.region }

    /** El tar `valhalla-es-base.tar` (red principal de toda España) si está instalado, o null. */
    fun base(): File? = null
}

/** Una única región: la activa, con su `valhalla-<región>.tar` (o el heredado de Mallorca). */
class TarsDeRegionActiva
    @Inject
    constructor(
        private val regionActiva: RegionActiva,
    ) : FuenteTarsRegionales {
        override fun instalados(): List<TarRegional> =
            listOf(TarRegional(regionActiva.region(), regionActiva.archivo("valhalla", "tar")))
    }

/**
 * Todas las regiones instaladas, cada una con su `valhalla-<región>.tar` (o el heredado de Mallorca en `es-ib`). Los
 * tar se abren de uno en uno y solo el de la región de la ruta, así que no hay que limitar cuántas se listan. Sin
 * ninguna instalada devuelve la región activa, como [TarsDeRegionActiva] (su tar no existe y la ruta sale «sin
 * datos»). El catálogo son las regiones disponibles de `regiones.json` y la base, el `valhalla-es-base.tar` del pack
 * base nacional.
 */
class TarsDeRegionesInstaladas
    @Inject
    constructor(
        private val regionActiva: RegionActiva,
    ) : FuenteTarsRegionales {
        override fun instalados(): List<TarRegional> =
            regionActiva
                .instaladas()
                .map { TarRegional(it, regionActiva.archivo(it, "valhalla", "tar")) }
                .ifEmpty { listOf(TarRegional(regionActiva.region(), regionActiva.archivo("valhalla", "tar"))) }

        override fun catalogo(): List<RegionMotor> =
            (
                regionActiva.instaladas() +
                    regionActiva
                        .indice()
                        ?.regiones
                        .orEmpty()
                        .filter { it.disponible }
            ).distinctBy { it.id }

        override fun base(): File? {
            val packBase =
                RegionMotor(
                    id = RegistroRegiones.ID_BASE,
                    nombre = "España",
                    bbox = Rectangulo(oeste = -18.5, sur = 27.5, este = 4.5, norte = 44.0),
                    archivos = regionActiva.indice()?.base.orEmpty(),
                )
            return regionActiva.archivo(packBase, "valhalla", "tar").takeIf { it.isFile }
        }
    }

/** Cómo se calcula un trozo: enrutador, origen, paradas (o puntos de paso), destino y rumbo de salida. */
private typealias Calculo =
    suspend (Enrutador, PuntoGeo, List<PuntoGeo>, PuntoGeo, Double?) -> ResultadoRuta

/**
 * Enrutador sobre varias regiones. valhalla-mobile 3.9.1 abre **un solo** `tile_extract` (y `tile_dir` solo si no hay
 * extract: ver `docs/investigacion/enrutado-offline.md` § Varias regiones), así que no se pueden cargar a la vez los
 * tar de dos regiones. Por eso hay un [EnrutadorValhalla] por tar; solo uno mantiene el motor abierto (al cambiar de
 * región se libera el anterior).
 *
 * - Si una región contiene todos los puntos, la petición va a su tar, como siempre.
 * - Si cruzan de una región a otra (y todas están descargadas) la ruta se encadena: primero se calcula el camino por la
 *   red principal de toda España (`valhalla-es-base.tar`, el pack base) solo para ver por dónde cruza cada frontera, y
 *   después cada región calcula su trozo con su tar, de origen al cruce, de cruce a cruce y del último cruce al
 *   destino ([CruceDeRegiones]). Los trozos se unen en una sola ruta ([UnirRutas]); cada uno hace su elección por
 *   tiempo personal, su recálculo y el resto de lo que hace [EnrutadorValhalla]. Solo hay un tar abierto a la vez.
 * - Si falta alguna región por la que pasa la ruta (de origen, destino o en medio) devuelve [ResultadoRuta.Error] con
 *   su nombre; sin el pack base, otro aviso. Con una sola región instalada se comporta como antes: va siempre a ese
 *   tar y deja que Valhalla diga si el punto no tiene vías cerca.
 */
@Singleton
@Suppress("TooManyFunctions") // una función por tipo de ruta y una por paso del encadenado entre regiones
class EnrutadorPorRegiones internal constructor(
    private val fuente: FuenteTarsRegionales,
    private val crear: (File) -> EnrutadorValhalla,
) : Enrutador {
    @Inject
    @Suppress("LongParameterList") // los colaboradores que reciben los enrutadores por región
    constructor(
        fuente: FuenteTarsRegionales,
        fabrica: FabricaMotorRutas,
        @DispatcherIo dispatcher: CoroutineDispatcher,
        siembra: EsperaDatosSembrados,
        vias: FuenteVias,
        conocidas: ViasConocidas,
        perfilRitmo: ProveedorPerfilRitmo,
        valorador: ValoradorRuta,
        registro: RegistroDiagnostico,
    ) : this(
        fuente,
        { tar ->
            EnrutadorValhalla(
                tar,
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
        },
    )

    private val cerrojo = Mutex()
    private val delegados = HashMap<File, EnrutadorValhalla>()
    private var activo: File? = null

    /** Un viaje entre regiones a la vez: sus trozos van uno tras otro y no se pelean por el tar abierto. */
    private val cerrojoCadena = Mutex()
    private val caminosBase = LinkedHashMap<ClaveCamino, List<PuntoGeo>>()

    override suspend fun ruta(
        origen: PuntoGeo,
        destino: PuntoGeo,
        perfil: PerfilRuta,
    ): ResultadoRuta = rutaConParadas(origen, emptyList(), destino, perfil)

    override suspend fun rutaConParadas(
        origen: PuntoGeo,
        paradas: List<PuntoGeo>,
        destino: PuntoGeo,
        perfil: PerfilRuta,
    ): ResultadoRuta = elegir(origen, paradas, destino, null) { e, a, m, b, _ -> e.rutaConParadas(a, m, b, perfil) }

    override suspend fun rutaConParadas(
        origen: PuntoGeo,
        paradas: List<PuntoGeo>,
        destino: PuntoGeo,
        perfil: PerfilRuta,
        rumboOrigenGrados: Double?,
    ): ResultadoRuta =
        elegir(origen, paradas, destino, rumboOrigenGrados) { e, a, m, b, r -> e.rutaConParadas(a, m, b, perfil, r) }

    override suspend fun rutaMedida(
        origen: PuntoGeo,
        paradas: List<PuntoGeo>,
        destino: PuntoGeo,
        perfil: PerfilRuta,
    ): ResultadoRuta = elegir(origen, paradas, destino, null) { e, a, m, b, _ -> e.rutaMedida(a, m, b, perfil) }

    override suspend fun rutaPorCamino(
        origen: PuntoGeo,
        pasoPor: List<PuntoGeo>,
        destino: PuntoGeo,
        rumboOrigenGrados: Double?,
    ): ResultadoRuta =
        elegir(origen, pasoPor, destino, rumboOrigenGrados) { e, a, m, b, r -> e.rutaPorCamino(a, m, b, r) }

    private suspend fun elegir(
        origen: PuntoGeo,
        paradas: List<PuntoGeo>,
        destino: PuntoGeo,
        rumbo: Double?,
        calcular: Calculo,
    ): ResultadoRuta {
        val puntos = listOf(origen) + paradas + destino
        val instaladas = fuente.instalados().filter { it.tar.isFile }
        return when (val eleccion = Seleccion.de(instaladas, fuente.catalogo(), puntos)) {
            is Seleccion.Tar -> calcular(delegado(eleccion.tar), origen, paradas, destino, rumbo)
            Seleccion.SinTars -> ResultadoRuta.SinDatos
            is Seleccion.Aviso -> ResultadoRuta.Error(eleccion.texto)
            is Seleccion.Cruce -> cerrojoCadena.withLock { encadenar(eleccion, instaladas, puntos, rumbo, calcular) }
        }
    }

    private suspend fun delegado(tar: File): EnrutadorValhalla =
        cerrojo.withLock {
            val anterior = activo
            if (anterior != null && anterior != tar) delegados[anterior]?.liberar()
            activo = tar
            delegados.getOrPut(tar) { crear(tar) }
        }

    /** Un trozo de la ruta: lo que calcula una sola región. Los puntos de en medio son paradas (o puntos de paso). */
    private class Trozo(
        val region: RegionMotor,
        val puntos: MutableList<PuntoGeo>,
        val rumbo: Double?,
    )

    @Suppress("ReturnCount") // cada salida temprana es un aviso o un fallo distinto
    private suspend fun encadenar(
        cruce: Seleccion.Cruce,
        instaladas: List<TarRegional>,
        puntos: List<PuntoGeo>,
        rumbo: Double?,
        calcular: Calculo,
    ): ResultadoRuta {
        val base = fuente.base()?.takeIf { it.isFile }
        val faltanDePuntos = sinInstalar(cruce.regiones, instaladas)
        if (base == null) {
            val texto = if (faltanDePuntos.isEmpty()) Avisos.sinBase(cruce.regiones) else Avisos.faltan(faltanDePuntos)
            return ResultadoRuta.Error(texto)
        }
        val trozos =
            when (val plan = planificar(base, cruce, puntos, rumbo)) {
                is Plan.Trozos -> plan.trozos
                is Plan.Fallo -> return sinCruce(plan.resultado, faltanDePuntos)
            }
        val faltan = sinInstalar(trozos.map { it.region }, instaladas)
        if (faltan.isNotEmpty()) return ResultadoRuta.Error(Avisos.faltan(faltan))
        val resultados = ArrayList<ResultadoRuta.Ok>(trozos.size)
        for (trozo in trozos) {
            val tar = instaladas.first { it.region.id == trozo.region.id }.tar
            val interiores = trozo.puntos.subList(1, trozo.puntos.lastIndex)
            val enrutador = delegado(tar)
            when (val r = calcular(enrutador, trozo.puntos.first(), interiores, trozo.puntos.last(), trozo.rumbo)) {
                is ResultadoRuta.Ok -> resultados += r
                is ResultadoRuta.Error -> return ResultadoRuta.Error("Tramo por ${trozo.region.nombre}: ${r.motivo}")
                ResultadoRuta.SinDatos -> return r
            }
        }
        val curvas = resultados.map { it.curvasM }
        return ResultadoRuta.Ok(
            UnirRutas.unir(resultados.map { it.ruta }),
            resultados.sumOf { it.calculoMs },
            if (curvas.all { it != null }) curvas.filterNotNull().sum() else null,
        )
    }

    /** De [regiones], las que no tienen tar instalado, sin repetir y en el orden en que se atraviesan. */
    private fun sinInstalar(
        regiones: List<RegionMotor>,
        instaladas: List<TarRegional>,
    ): List<RegionMotor> = regiones.distinctBy { it.id }.filter { r -> instaladas.none { it.region.id == r.id } }

    /** Si el camino por la red principal falla, lo más útil es decir qué región falta (si falta alguna). */
    private fun sinCruce(
        fallo: ResultadoRuta,
        faltan: List<RegionMotor>,
    ): ResultadoRuta =
        when {
            faltan.isNotEmpty() -> ResultadoRuta.Error(Avisos.faltan(faltan))
            fallo is ResultadoRuta.Error -> ResultadoRuta.Error(Avisos.sinCamino(fallo.motivo))
            else -> fallo
        }

    private sealed interface Plan {
        data class Trozos(
            val trozos: List<Trozo>,
        ) : Plan

        data class Fallo(
            val resultado: ResultadoRuta,
        ) : Plan
    }

    /**
     * Reparte los [puntos] en trozos de una región. Los pares de puntos consecutivos de una misma región siguen en su
     * trozo; en los que cruzan, el camino por la red principal dice por dónde se pasa de una región a otra.
     */
    private suspend fun planificar(
        base: File,
        cruce: Seleccion.Cruce,
        puntos: List<PuntoGeo>,
        rumbo: Double?,
    ): Plan {
        val trozos = ArrayList<Trozo>()
        var actual = Trozo(cruce.regiones.first(), mutableListOf(puntos.first()), rumbo)
        for (i in 0 until puntos.lastIndex) {
            val siguiente = puntos[i + 1]
            val regionSiguiente = cruce.regiones[i + 1]
            if (regionSiguiente.id == actual.region.id) {
                actual.puntos += siguiente
                continue
            }
            val camino =
                when (val c = caminoBase(base, puntos[i], siguiente)) {
                    is Camino.Puntos -> c.puntos
                    is Camino.Fallo -> return Plan.Fallo(c.resultado)
                }
            val partes = CruceDeRegiones.dividir(camino, cruce.regiones[i], regionSiguiente, cruce.todas)
            actual.puntos += checkNotNull(partes.first().salida) { "El primer trozo cruza sin salida" }
            trozos += actual
            for ((k, parte) in partes.withIndex().drop(1)) {
                val trozo = Trozo(parte.region, mutableListOf(checkNotNull(parte.entrada)), parte.rumboEntradaGrados)
                if (k == partes.lastIndex) {
                    trozo.puntos += siguiente
                    actual = trozo
                } else {
                    trozo.puntos += checkNotNull(parte.salida)
                    trozos += trozo
                }
            }
        }
        trozos += actual
        return Plan.Trozos(trozos)
    }

    private data class ClaveCamino(
        val origen: PuntoGeo,
        val destino: PuntoGeo,
        val modificado: Long,
    )

    private sealed interface Camino {
        data class Puntos(
            val puntos: List<PuntoGeo>,
        ) : Camino

        data class Fallo(
            val resultado: ResultadoRuta,
        ) : Camino
    }

    /** El camino rápido por la red principal de [origen] a [destino]; se guardan los últimos (cada perfil lo pide). */
    private suspend fun caminoBase(
        base: File,
        origen: PuntoGeo,
        destino: PuntoGeo,
    ): Camino {
        val clave = ClaveCamino(origen, destino, base.lastModified())
        val guardado = caminosBase[clave]
        if (guardado != null) return Camino.Puntos(guardado)
        val enrutador = delegado(base)
        val r = enrutador.calcular(origen, destino, VarianteRuta.RAPIDA, excluirTuneles = false, conRotondas = false)
        return if (r is ResultadoRuta.Ok) {
            if (caminosBase.size >= CAMINOS_GUARDADOS) caminosBase.remove(caminosBase.keys.first())
            caminosBase[clave] = r.ruta.puntos
            Camino.Puntos(r.ruta.puntos)
        } else {
            Camino.Fallo(r)
        }
    }

    /** Qué tar atiende una petición. */
    internal sealed interface Seleccion {
        data class Tar(
            val tar: File,
        ) : Seleccion

        data object SinTars : Seleccion

        data class Aviso(
            val texto: String,
        ) : Seleccion

        /**
         * Los puntos están en regiones distintas, todas conocidas: [regiones] es la de cada punto y [todas] las
         * regiones conocidas (las instaladas primero).
         */
        data class Cruce(
            val regiones: List<RegionMotor>,
            val todas: List<RegionMotor>,
        ) : Seleccion

        companion object {
            @Suppress("ReturnCount") // sin tars, un tar que encaja, o qué falta
            fun de(
                instaladas: List<TarRegional>,
                catalogo: List<RegionMotor>,
                puntos: List<PuntoGeo>,
            ): Seleccion {
                if (instaladas.isEmpty()) return SinTars
                val exacta = instaladas.firstOrNull { c -> puntos.all(c.region::contiene) }
                // El contorno va simplificado: un punto de la costa puede quedar fuera pero dentro del recuadro.
                val holgada = instaladas.firstOrNull { c -> puntos.all { enRecuadro(c.region, it) } }
                (exacta ?: holgada)?.let { return Tar(it.tar) }
                val todas = (instaladas.map { it.region } + catalogo).distinctBy { it.id }
                val regiones = puntos.map { regionDe(todas, it) }
                val ids = instaladas.map { it.region.id }.toSet()
                return when {
                    // Con una sola región, un punto sin región conocida lo juzga Valhalla (no hay vías cerca).
                    instaladas.size == 1 && regiones.none { it != null && it.id !in ids } -> {
                        Tar(instaladas.first().tar)
                    }

                    regiones.any { it == null } -> {
                        Aviso(Avisos.fuera(instaladas.map { it.region }))
                    }

                    else -> {
                        Cruce(regiones.filterNotNull(), todas)
                    }
                }
            }

            /** La región que contiene [punto]: por contorno y, si ninguno lo contiene, por recuadro. */
            private fun regionDe(
                regiones: List<RegionMotor>,
                punto: PuntoGeo,
            ): RegionMotor? =
                regiones.firstOrNull { it.contiene(punto) } ?: regiones.firstOrNull { enRecuadro(it, punto) }

            private fun enRecuadro(
                region: RegionMotor,
                punto: PuntoGeo,
            ): Boolean =
                punto.lat in region.bbox.sur..region.bbox.norte && punto.lon in region.bbox.oeste..region.bbox.este
        }
    }

    /** Los avisos que ve Joan cuando una ruta no se puede calcular por faltarle datos. */
    internal object Avisos {
        fun fuera(instaladas: List<RegionMotor>): String =
            "Un punto de la ruta está fuera de las regiones con rutas instaladas " +
                "(${instaladas.joinToString(", ") { it.nombre }}): descarga la región que falta"

        fun faltan(regiones: List<RegionMotor>): String {
            val nombres = enumerar(regiones.map { it.nombre })
            return if (regiones.size == 1) {
                "La ruta pasa por $nombres, que no tienes descargada: descárgala en Mapas offline para calcularla"
            } else {
                "La ruta pasa por $nombres, que no tienes descargadas: descárgalas en Mapas offline para calcularla"
            }
        }

        fun sinBase(regiones: List<RegionMotor>): String {
            val nombres = enumerar(regiones.distinctBy { it.id }.map { it.nombre })
            return "La ruta cruza de una región a otra ($nombres) y falta el pack base de España: " +
                "actualiza los mapas en Mapas offline para calcularla"
        }

        fun sinCamino(motivo: String): String =
            "No se encontró cómo cruzar entre las regiones de la ruta por la red principal: $motivo"

        private fun enumerar(nombres: List<String>): String =
            if (nombres.size < 2) {
                nombres.joinToString("")
            } else {
                nombres.dropLast(1).joinToString(", ") + " y " + nombres.last()
            }
    }

    private companion object {
        const val CAMINOS_GUARDADOS = 4
    }
}
