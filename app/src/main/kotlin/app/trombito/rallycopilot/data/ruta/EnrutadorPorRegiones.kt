package app.trombito.rallycopilot.data.ruta

import app.trombito.rallycopilot.data.datosmapa.EsperaDatosSembrados
import app.trombito.rallycopilot.data.region.RegionActiva
import app.trombito.rallycopilot.data.vias.FuenteVias
import app.trombito.rallycopilot.di.DispatcherIo
import app.trombito.rallycopilot.domain.diagnostico.RegistroDiagnostico
import app.trombito.rallycopilot.domain.ritmo.ProveedorPerfilRitmo
import app.trombito.rallycopilot.domain.ruta.Enrutador
import app.trombito.rallycopilot.domain.ruta.PerfilRuta
import app.trombito.rallycopilot.domain.ruta.ResultadoRuta
import app.trombito.rallycopilot.domain.ruta.ViasConocidas
import app.trombito.rallycopilot.motor.geo.PuntoGeo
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

/** De dónde salen las regiones con datos de rutas. */
fun interface FuenteTarsRegionales {
    fun instalados(): List<TarRegional>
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
 * datos»).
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
    }

/**
 * Enrutador sobre varias regiones. valhalla-mobile 3.9.1 abre **un solo** `tile_extract` (y `tile_dir` solo si no hay
 * extract: ver `docs/investigacion/enrutado-offline.md` § Varias regiones), así que no se pueden cargar a la vez los
 * tar de dos regiones. Por eso hay un [EnrutadorValhalla] por tar y cada petición va al de la región que contiene todos
 * sus puntos; solo uno mantiene el motor abierto (al cambiar de región se libera el anterior).
 *
 * Si ningún tar encaja devuelve [ResultadoRuta.Error] con un texto claro: un punto fuera de las regiones instaladas, o
 * una ruta que cruza de una región a otra (aún sin soporte, hasta que el pipeline publique el pack base nacional y las
 * regionales como un conjunto de teselas coherente). Con una sola región instalada se comporta como antes: va siempre
 * a ese tar y deja que Valhalla diga si el punto no tiene vías cerca.
 */
@Singleton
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
    ): ResultadoRuta = elegir(origen, paradas, destino) { it.rutaConParadas(origen, paradas, destino, perfil) }

    override suspend fun rutaConParadas(
        origen: PuntoGeo,
        paradas: List<PuntoGeo>,
        destino: PuntoGeo,
        perfil: PerfilRuta,
        rumboOrigenGrados: Double?,
    ): ResultadoRuta =
        elegir(origen, paradas, destino) { it.rutaConParadas(origen, paradas, destino, perfil, rumboOrigenGrados) }

    override suspend fun rutaMedida(
        origen: PuntoGeo,
        paradas: List<PuntoGeo>,
        destino: PuntoGeo,
        perfil: PerfilRuta,
    ): ResultadoRuta = elegir(origen, paradas, destino) { it.rutaMedida(origen, paradas, destino, perfil) }

    override suspend fun rutaPorCamino(
        origen: PuntoGeo,
        pasoPor: List<PuntoGeo>,
        destino: PuntoGeo,
        rumboOrigenGrados: Double?,
    ): ResultadoRuta =
        elegir(origen, pasoPor, destino) { it.rutaPorCamino(origen, pasoPor, destino, rumboOrigenGrados) }

    private suspend fun elegir(
        origen: PuntoGeo,
        paradas: List<PuntoGeo>,
        destino: PuntoGeo,
        calcular: suspend (Enrutador) -> ResultadoRuta,
    ): ResultadoRuta {
        val puntos = listOf(origen) + paradas + destino
        return when (val eleccion = Seleccion.de(fuente.instalados().filter { it.tar.isFile }, puntos)) {
            is Seleccion.Tar -> calcular(delegado(eleccion.tar))
            Seleccion.SinTars -> ResultadoRuta.SinDatos
            is Seleccion.Aviso -> ResultadoRuta.Error(eleccion.texto)
        }
    }

    private suspend fun delegado(tar: File): EnrutadorValhalla =
        cerrojo.withLock {
            val anterior = activo
            if (anterior != null && anterior != tar) delegados[anterior]?.liberar()
            activo = tar
            delegados.getOrPut(tar) { crear(tar) }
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

        companion object {
            fun de(
                instaladas: List<TarRegional>,
                puntos: List<PuntoGeo>,
            ): Seleccion =
                when {
                    instaladas.isEmpty() -> SinTars
                    instaladas.size == 1 -> Tar(instaladas.first().tar)
                    else -> buscar(instaladas, puntos)
                }

            private fun buscar(
                instaladas: List<TarRegional>,
                puntos: List<PuntoGeo>,
            ): Seleccion {
                val exacta = instaladas.firstOrNull { c -> puntos.all(c.region::contiene) }
                // El contorno va simplificado: un punto de la costa puede quedar fuera pero dentro del recuadro.
                val holgada = instaladas.firstOrNull { c -> puntos.all { enRecuadro(c.region, it) } }
                return (exacta ?: holgada)?.let { Tar(it.tar) } ?: Aviso(aviso(instaladas, puntos))
            }

            private fun enRecuadro(
                region: RegionMotor,
                punto: PuntoGeo,
            ): Boolean =
                punto.lat in region.bbox.sur..region.bbox.norte && punto.lon in region.bbox.oeste..region.bbox.este

            private fun aviso(
                instaladas: List<TarRegional>,
                puntos: List<PuntoGeo>,
            ): String {
                val regiones =
                    puntos.map { p ->
                        instaladas.firstOrNull { it.region.contiene(p) }?.region
                            ?: instaladas.firstOrNull { enRecuadro(it.region, p) }?.region
                    }
                return if (regiones.any { it == null }) {
                    val nombres = instaladas.joinToString(", ") { it.region.nombre }
                    "Un punto de la ruta está fuera de las regiones con rutas instaladas ($nombres): " +
                        "descarga la región que falta"
                } else {
                    val cruzadas =
                        regiones
                            .filterNotNull()
                            .map { it.nombre }
                            .distinct()
                            .joinToString(" y ")
                    "La ruta cruza de una región a otra ($cruzadas) y de momento las rutas solo se calculan " +
                        "dentro de una región"
                }
            }
        }
    }
}
