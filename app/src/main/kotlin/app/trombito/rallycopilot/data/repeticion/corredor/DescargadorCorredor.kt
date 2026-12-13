package app.trombito.rallycopilot.data.repeticion.corredor

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import app.trombito.rallycopilot.data.detalle.AlmacenDetalle
import app.trombito.rallycopilot.data.detalle.DescargadorDetalle
import app.trombito.rallycopilot.data.detalle.FuenteTeselas
import app.trombito.rallycopilot.data.detalle.NOMBRE_DETALLE
import app.trombito.rallycopilot.data.detalle.ResultadoDetalle
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.precarga.Rectangulo
import app.trombito.rallycopilot.motor.precarga.TeselasPrecarga
import kotlinx.coroutines.CancellationException
import java.io.File
import java.io.IOException

/** Estado de la red para decidir si se descarga: hay conexión y si es de datos móviles (medida). */
interface EstadoRed {
    fun hayRed(): Boolean

    fun esMedida(): Boolean
}

/** [EstadoRed] sobre `ConnectivityManager`: en modo avión no hay red activa. */
class RedAndroid(
    private val contexto: Context,
) : EstadoRed {
    private val gestor get() = contexto.getSystemService(ConnectivityManager::class.java)

    override fun hayRed(): Boolean {
        val g = gestor
        val caps = g?.getNetworkCapabilities(g.activeNetwork)
        return caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }

    override fun esMedida(): Boolean = gestor?.isActiveNetworkMetered ?: true
}

/** Cómo acabó la preparación del corredor; en todos los casos el render puede seguir con lo que haya. */
sealed interface ResultadoCorredor {
    /** No faltaba nada o se bajó todo ([descargadas] teselas con datos, [mar] sin cobertura anotadas). */
    data class Completo(
        val descargadas: Int,
        val mar: Int,
    ) : ResultadoCorredor

    /** No hay red: se genera con lo que haya. */
    data object SinRed : ResultadoCorredor

    /** Red de datos móviles y el usuario no confirmó el tamaño. */
    data class Rechazado(
        val bytes: Long,
    ) : ResultadoCorredor

    /** Se llegó al límite de espacio de Mapas offline. */
    data class Limite(
        val descargadas: Int,
    ) : ResultadoCorredor

    /** La red falló a medias: lo bajado hasta entonces se conserva. */
    data class Parcial(
        val motivo: String,
    ) : ResultadoCorredor
}

/**
 * Prepara el satélite de una ruta en el almacén de detalle que ya existe (`filesDir/mapa/satelite-detalle.mbtiles`):
 * [planificar] dice qué falta y [descargar] lo baja con las reglas de la repetición: solo con red que no sea de datos
 * móviles o con la confirmación del tamaño ([confirmarTamano]), 4 peticiones a la vez y el User-Agent del cliente del
 * IGN (los pone [DescargadorDetalle] y la [fuente]); sin red no hace nada y no falla. No lanza por problemas de red.
 */
class DescargadorCorredor(
    private val carpetaMapa: File,
    private val fuente: FuenteTeselas,
    private val red: EstadoRed,
    private val limite: Rectangulo = TeselasPrecarga.MALLORCA,
) {
    private val archivo: File get() = File(carpetaMapa, NOMBRE_DETALLE)

    /** Satélite z16 de la región instalado (entonces basta con el detalle z18). */
    fun hayPaqueteSatelite(): Boolean = File(carpetaMapa, "pnoa-mallorca-z16.pmtiles").isFile

    fun planificar(
        ruta: List<PuntoGeo>,
        destacados: List<PuntoGeo> = emptyList(),
    ): PlanCorredor {
        val resueltas = AlmacenDetalle(archivo, limite).use { it.resueltas() }
        return PlanificadorCorredor.planificar(ruta, hayPaqueteSatelite(), destacados) {
            AlmacenDetalle.clave(it) in resueltas
        }
    }

    /** Lo que se contesta sin bajar nada (plan vacío, sin red, datos móviles sin confirmar); null si hay que bajar. */
    private suspend fun previo(
        plan: PlanCorredor,
        confirmarTamano: suspend (bytes: Long) -> Boolean,
    ): ResultadoCorredor? =
        when {
            plan.vacio -> ResultadoCorredor.Completo(0, 0)
            !red.hayRed() -> ResultadoCorredor.SinRed
            red.esMedida() && !confirmarTamano(plan.bytesEstimados) -> ResultadoCorredor.Rechazado(plan.bytesEstimados)
            else -> null
        }

    @Suppress("LongParameterList") // plan, política de red, límite de espacio y progreso
    suspend fun descargar(
        plan: PlanCorredor,
        confirmarTamano: suspend (bytes: Long) -> Boolean = { false },
        bytesFuera: () -> Long = { 0L },
        limiteBytes: () -> Long = { Long.MAX_VALUE },
        alProgreso: suspend (hechas: Int, totales: Int) -> Unit = { _, _ -> },
    ): ResultadoCorredor {
        previo(plan, confirmarTamano)?.let { return it }
        return try {
            AlmacenDetalle(archivo, limite).use { almacen ->
                when (
                    val r =
                        DescargadorDetalle(
                            almacen,
                            fuente,
                            bytesFuera,
                            limiteBytes,
                        ).descargar(plan.faltantes, alProgreso)
                ) {
                    is ResultadoDetalle.Completo -> ResultadoCorredor.Completo(r.descargadas, r.sinCobertura)
                    is ResultadoDetalle.LimiteAlcanzado -> ResultadoCorredor.Limite(r.descargadas)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            ResultadoCorredor.Parcial(e.message ?: e.javaClass.simpleName)
        }
    }
}
