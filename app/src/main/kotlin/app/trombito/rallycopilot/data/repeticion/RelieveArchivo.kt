package app.trombito.rallycopilot.data.repeticion

import android.content.Context
import android.util.Log
import app.trombito.rallycopilot.data.datosmapa.ClienteHttp
import app.trombito.rallycopilot.data.datosmapa.ConfigDatosMapa
import app.trombito.rallycopilot.data.region.ManifestRegiones
import app.trombito.rallycopilot.data.repeticion.corredor.AbridorRangoHttp
import app.trombito.rallycopilot.data.repeticion.corredor.RedAndroid
import app.trombito.rallycopilot.data.repeticion.corredor.RelieveCorredores
import app.trombito.rallycopilot.data.repeticion.corredor.ResultadoCorredor
import app.trombito.rallycopilot.data.repeticion.render.DecodificadorBitmap
import app.trombito.rallycopilot.motor.geo.FuenteAltura
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.region.IndiceRegiones
import app.trombito.rallycopilot.motor.region.LectorRegiones
import app.trombito.rallycopilot.motor.region.RegionesInvalidas
import app.trombito.rallycopilot.motor.teselas.FuenteBytesArchivo
import app.trombito.rallycopilot.motor.teselas.LectorPmtiles
import app.trombito.rallycopilot.motor.teselas.MuestreadorTerrarium
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject

/**
 * [RelieveViaje] real: el `relieve-*.pmtiles` instalado que cubre la ruta (el de Mallorca o el de otra región) o,
 * fuera de lo instalado, un corredor de solo unos MB bajado por rangos HTTP de la release de datos
 * ([RelieveCorredores]). Terrarium * z13; null si no hay ni lo uno ni lo otro.
 */
class RelieveArchivo
    @Inject
    constructor(
        @ApplicationContext private val contexto: Context,
        private val config: ConfigDatosMapa,
    ) : RelieveViaje {
        private val mapa = File(contexto.filesDir, "mapa")
        private val cache = File(contexto.cacheDir, "relieve-corredor")
        private val corredores by lazy {
            RelieveCorredores(
                carpetaMapa = mapa,
                carpetaCache = cache,
                indice = ::indiceRegiones,
                abridor = AbridorRangoHttp(config.userAgent),
                urlBase = config.urlArchivosRegiones,
                red = RedAndroid(contexto),
            )
        }

        override fun abrir(ruta: List<PuntoGeo>): RelieveAbierto? {
            val archivo = corredores.instalado(ruta) ?: corredores.corredor(ruta) ?: return null
            val fuente = FuenteBytesArchivo.abrir(archivo)
            val dem = LectorPmtiles(fuente).descomprimido()
            val altura: FuenteAltura = MuestreadorTerrarium(dem, ZOOM_DEM, DecodificadorBitmap())
            return object : RelieveAbierto {
                override val altura: FuenteAltura = altura
                override val archivo: File = archivo

                override fun close() = fuente.close()
            }
        }

        override suspend fun bytesFaltantes(ruta: List<PuntoGeo>): Long =
            withContext(Dispatchers.IO) {
                corredores.planificar(ruta)?.takeUnless { it.archivo.isFile }?.bytesEstimados ?: 0L
            }

        override suspend fun descargar(
            ruta: List<PuntoGeo>,
            permitirDatosMoviles: Boolean,
            alProgreso: suspend (hechas: Int, totales: Int) -> Unit,
        ): ResultadoCorredor? {
            val plan = withContext(Dispatchers.IO) { corredores.planificar(ruta) } ?: return null
            return corredores.construir(plan, permitirDatosMoviles, alProgreso)
        }

        /** `regiones.json` instalado o, si no, el de la release (en la caché una semana, o más si no hay red). */
        @Suppress("ReturnCount")
        private fun indiceRegiones(): IndiceRegiones? {
            ManifestRegiones(File(mapa, ManifestRegiones.NOMBRE)).indice()?.let { return it }
            val copia = File(cache, ManifestRegiones.NOMBRE)
            val fresca = copia.isFile && System.currentTimeMillis() - copia.lastModified() < SEMANA_MS
            if (fresca) leer(copia)?.let { return it }
            return try {
                val texto = ClienteHttp(config).texto(config.urlRegiones)
                val indice = LectorRegiones.leer(texto)
                cache.mkdirs()
                copia.writeText(texto, Charsets.UTF_8)
                indice
            } catch (e: IOException) {
                Log.w(TAG, "No se pudo bajar regiones.json: ${e.javaClass.simpleName}")
                leer(copia)
            } catch (e: RegionesInvalidas) {
                Log.w(TAG, "regiones.json no válido: ${e.message}")
                leer(copia)
            }
        }

        private fun leer(archivo: File): IndiceRegiones? =
            try {
                if (archivo.isFile) LectorRegiones.leer(archivo.readText(Charsets.UTF_8)) else null
            } catch (e: RegionesInvalidas) {
                Log.w(TAG, "regiones.json de la caché no válido: ${e.message}")
                null
            } catch (e: IOException) {
                Log.w(TAG, "regiones.json de la caché ilegible: ${e.javaClass.simpleName}")
                null
            }

        private companion object {
            const val TAG = "RelieveArchivo"
            const val ZOOM_DEM = 13
            const val SEMANA_MS = 7L * 24 * 60 * 60 * 1000
        }
    }
