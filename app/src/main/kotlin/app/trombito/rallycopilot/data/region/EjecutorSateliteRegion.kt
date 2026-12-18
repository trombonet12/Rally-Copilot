package app.trombito.rallycopilot.data.region

import app.trombito.rallycopilot.data.datosmapa.ConfigDatosMapa
import app.trombito.rallycopilot.data.datosmapa.aDominio
import app.trombito.rallycopilot.data.db.AjustesMapasDao
import app.trombito.rallycopilot.data.detalle.AlmacenDetalle
import app.trombito.rallycopilot.data.detalle.DescargadorDetalle
import app.trombito.rallycopilot.data.detalle.FuenteTeselas
import app.trombito.rallycopilot.data.detalle.ResultadoDetalle
import app.trombito.rallycopilot.domain.datos.AjustesMapas
import app.trombito.rallycopilot.motor.precarga.Tesela
import app.trombito.rallycopilot.motor.region.EstimacionSatelite
import app.trombito.rallycopilot.motor.region.NivelSatelite
import app.trombito.rallycopilot.motor.region.Region
import java.io.File
import javax.inject.Inject

/** Cómo acabó una descarga de satélite de una comunidad. */
enum class ResultadoSateliteRegion {
    /** Todo el nivel pedido está en el MBTiles. */
    HECHO,

    /** Se llegó al límite de espacio de Mapas offline; lo bajado hasta entonces se conserva (sin marcar el nivel). */
    LIMITE,

    /** La comunidad ya no está en `regiones.json`. */
    SIN_REGION,
}

/**
 * Baja el satélite PNOA de una comunidad al nivel pedido y lo guarda en `satelite-<id>.mbtiles`. Las teselas son las de
 * z8 hasta el zoom del nivel que caen dentro del contorno de la comunidad ([EstimacionSatelite.teselasDeZoom]); se
 * piden con la misma cortesía con el IGN que el detalle (4 a la vez, User-Agent identificable, sin repetir nunca una
 * tesela) y cuentan contra el límite de espacio de Mapas offline junto con todo lo que ya hay en la carpeta del mapa.
 * Al terminar anota el nivel (`.nivel`): sin él, el MBTiles es una descarga a medias y no se pinta.
 */
class EjecutorSateliteRegion
    @Inject
    constructor(
        private val config: ConfigDatosMapa,
        private val ajustesDao: AjustesMapasDao,
        private val fuente: FuenteTeselas,
        private val activa: RegionActiva,
    ) {
        private val carpeta: File get() = config.directorioMapa

        suspend fun ejecutar(
            id: String,
            nivel: NivelSatelite,
            alProgreso: suspend (Int, Int) -> Unit = { _, _ -> },
        ): ResultadoSateliteRegion {
            val region = activa.indice()?.region(id)
            val zoomMaximo = nivel.zoomMaximo
            return when {
                region == null -> ResultadoSateliteRegion.SIN_REGION
                zoomMaximo == null -> ResultadoSateliteRegion.HECHO
                else -> descargar(id, region, nivel, zoomMaximo, alProgreso)
            }
        }

        private suspend fun descargar(
            id: String,
            region: Region,
            nivel: NivelSatelite,
            zoomMaximo: Int,
            alProgreso: suspend (Int, Int) -> Unit,
        ): ResultadoSateliteRegion {
            val teselas = ArrayList<Tesela>()
            for (zoom in EstimacionSatelite.ZOOM_MINIMO..zoomMaximo) {
                teselas += EstimacionSatelite.teselasDeZoom(region, zoom).sortedWith(compareBy({ it.x }, { it.y }))
            }
            val fuera = bytesFuera(id)
            val limite = (ajustesDao.ajustes()?.aDominio() ?: AjustesMapas()).limiteBytes
            val previo = SateliteRegionArchivos.nivelInstalado(carpeta, id)
            // Los metadatos del MBTiles dicen el zoom más alto que ya tiene, aunque ahora se pida un nivel menor.
            val zoomAlmacen = maxOf(zoomMaximo, previo.zoomMaximo ?: 0)
            val almacen =
                AlmacenDetalle(
                    SateliteRegionArchivos.mbtiles(carpeta, id),
                    region.bbox,
                    "PNOA ${region.nombre}",
                    EstimacionSatelite.ZOOM_MINIMO,
                    zoomAlmacen,
                )
            return almacen.use {
                val resultado = DescargadorDetalle(it, fuente, { fuera }, { limite }).descargar(teselas, alProgreso)
                if (resultado is ResultadoDetalle.LimiteAlcanzado) {
                    ResultadoSateliteRegion.LIMITE
                } else {
                    SateliteRegionArchivos.escribirNivel(carpeta, id, maxOf(previo, nivel))
                    ResultadoSateliteRegion.HECHO
                }
            }
        }

        /** Lo que ya ocupa la carpeta del mapa sin contar el satélite de [id] (el propio almacén suma el suyo). */
        private fun bytesFuera(id: String): Long {
            val propio = SateliteRegionArchivos.mbtiles(carpeta, id)
            val ajenos = listOf(propio, File(propio.path + "-journal")).map { it.name }
            return carpeta
                .listFiles { f -> f.isFile && f.name !in ajenos && !f.name.endsWith(".part") }
                .orEmpty()
                .sumOf { it.length() }
        }
    }
