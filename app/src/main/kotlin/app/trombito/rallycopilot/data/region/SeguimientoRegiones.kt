package app.trombito.rallycopilot.data.region

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.region.Region
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Una región de `regiones.json` a la que se refiere un aviso. */
data class RegionAvisada(
    val id: String,
    val nombre: String,
)

/**
 * Aviso de que la posición o una ruta entra en regiones que no están descargadas. [regiones] son las no instaladas,
 * en el orden en que se atraviesan. La interfaz compone el texto («Esta ruta pasa por Andalucía y no la tienes
 * descargada»).
 */
data class AvisoRegion(
    val regiones: List<RegionAvisada>,
    /** true si es por una ruta; false si es por la posición actual. */
    val deRuta: Boolean,
)

/**
 * Región activa y avisos de regiones sin descargar, a partir de la posición ([alPosicion]) y de la ruta ([alRuta]).
 *
 * - [regionActiva]: la región instalada que contiene la posición (por contorno); null si ninguna.
 * - [regionesDeRuta]: las instaladas que atraviesa la ruta activa, en orden.
 * - [aviso]: la ruta pasa por regiones no instaladas, o la posición está en una (solo si hay `regiones.json`).
 *
 * La posición solo se reevalúa tras moverse [PASO_POSICION_M] metros (o tras [refrescar], p. ej. al instalar o borrar
 * una región). Sin Android; los estados son seguros entre hilos.
 */
@Singleton
@Suppress("TooManyFunctions") // un evento y una consulta por función sobre un solo estado
class SeguimientoRegiones
    @Inject
    constructor(
        private val activa: RegionActiva,
    ) {
        private val _regionActiva = MutableStateFlow<Region?>(null)
        val regionActiva: StateFlow<Region?> = _regionActiva

        private val _regionesDeRuta = MutableStateFlow<List<Region>>(emptyList())
        val regionesDeRuta: StateFlow<List<Region>> = _regionesDeRuta

        private val _aviso = MutableStateFlow<AvisoRegion?>(null)
        val aviso: StateFlow<AvisoRegion?> = _aviso

        private var ultimaPosicion: PuntoGeo? = null
        private var ultimaRuta: List<PuntoGeo>? = null
        private var avisoPosicion: AvisoRegion? = null
        private var avisoRuta: AvisoRegion? = null

        /** Región de la que ya se avisó por la posición (no se repite hasta que cambie la región en que se está). */
        private var posicionAvisada: String? = null
        private var rutaDescartada = false

        /** La última posición evaluada (tras moverse lo bastante), o null si aún no hubo ninguna. */
        @Synchronized
        fun ultimaPosicion(): PuntoGeo? = ultimaPosicion

        /** Los puntos de la ruta guiada en curso, o null si no hay ninguna. */
        @Synchronized
        fun rutaActual(): List<PuntoGeo>? = ultimaRuta

        /** Una fijación nueva. Barata: solo evalúa si se movió lo bastante desde la última vez. */
        @Synchronized
        fun alPosicion(punto: PuntoGeo) {
            val previa = ultimaPosicion
            if (previa != null && previa.distanciaA(punto) < PASO_POSICION_M) return
            evaluarPosicion(punto)
        }

        /** Una ruta nueva (los puntos de su trazado): las regiones que atraviesa y el aviso si falta alguna. */
        @Synchronized
        fun alRuta(puntos: List<PuntoGeo>) {
            ultimaRuta = puntos
            rutaDescartada = false
            evaluarRuta(puntos)
        }

        /** La ruta terminó o se canceló. */
        @Synchronized
        fun sinRuta() {
            ultimaRuta = null
            avisoRuta = null
            _regionesDeRuta.value = emptyList()
            publicarAviso()
        }

        /** Las regiones instaladas cambiaron: se vuelve a evaluar con la última posición y la última ruta. */
        @Synchronized
        fun refrescar() {
            ultimaPosicion?.let(::evaluarPosicion)
            ultimaRuta?.let { evaluarRuta(it) }
        }

        /** El usuario cerró el aviso: no vuelve hasta que cambie la región o la ruta. */
        @Synchronized
        fun descartarAviso() {
            if (avisoRuta != null) rutaDescartada = true
            avisoRuta = null
            avisoPosicion = null
            publicarAviso()
        }

        private fun evaluarPosicion(punto: PuntoGeo) {
            ultimaPosicion = punto
            val instalada = activa.regionEn(punto)
            _regionActiva.value = instalada
            val indice = activa.indice()
            val desconocida =
                if (instalada ==
                    null
                ) {
                    indice?.regiones?.firstOrNull { it.disponible && it.contiene(punto) }
                } else {
                    null
                }
            if (desconocida == null) {
                posicionAvisada = null
                avisoPosicion = null
            } else if (posicionAvisada != desconocida.id) {
                posicionAvisada = desconocida.id
                avisoPosicion = AvisoRegion(listOf(desconocida.aviso()), deRuta = false)
            }
            publicarAviso()
        }

        private fun evaluarRuta(puntos: List<PuntoGeo>) {
            val instaladas = activa.instaladas()
            val ids = instaladas.map { it.id }.toSet()
            _regionesDeRuta.value = regionesQueCruza(instaladas, puntos)
            val todas =
                activa
                    .indice()
                    ?.regiones
                    .orEmpty()
                    .filter { it.disponible }
            val faltan = regionesQueCruza(todas, puntos).filter { it.id !in ids }
            avisoRuta =
                if (faltan.isEmpty() || rutaDescartada) null else AvisoRegion(faltan.map { it.aviso() }, deRuta = true)
            publicarAviso()
        }

        private fun publicarAviso() {
            _aviso.value = avisoRuta ?: avisoPosicion
        }

        private fun Region.aviso() = RegionAvisada(id, nombre)

        companion object {
            /** Metros que hay que moverse para volver a mirar en qué región se está. */
            const val PASO_POSICION_M = 500.0
        }
    }
