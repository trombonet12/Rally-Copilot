package app.trombito.rallycopilot.ui.mapa

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.trombito.rallycopilot.di.DispatcherDefault
import app.trombito.rallycopilot.domain.region.EstadoRegion
import app.trombito.rallycopilot.domain.region.GestorRegiones
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.ui.comun.PARADA_MS
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** Las comunidades por las que pasa la ruta y que aún no están instaladas (en descarga o sin descargar). */
data class AvisoRegiones(
    val sinDescargar: List<EstadoRegion>,
) {
    /** Identidad del aviso: si la ruta cambia a otras comunidades, un aviso cerrado vuelve a salir. */
    val clave: String get() = sinDescargar.joinToString(",") { it.id }

    val nombres: String get() = sinDescargar.joinToString(", ") { it.nombre }

    /** Con todas bajando no hay nada que pedir: solo se muestra el progreso medio (0..100). */
    val descargando: Boolean get() = sinDescargar.all { it.descargando }

    val porcentaje: Int
        get() =
            sinDescargar
                .map { (it.progreso ?: 0f).coerceIn(0f, 1f) }
                .average()
                .let { (it * PORCIENTO).toInt() }

    private companion object {
        const val PORCIENTO = 100
    }
}

/**
 * Las comunidades de la ruta del mapa (vista previa o guiado) sin mapas descargados, para el banner discreto con
 * «Descargar». Sin ruta, sin regiones publicadas o con todas instaladas, [aviso] es null.
 */
@HiltViewModel
class AvisoRegionesViewModel
    @Inject
    constructor(
        private val gestor: GestorRegiones,
        @DispatcherDefault private val calculos: CoroutineDispatcher,
    ) : ViewModel() {
        private val ruta = MutableStateFlow<List<PuntoGeo>>(emptyList())

        val aviso: StateFlow<AvisoRegiones?> =
            combine(ruta, gestor.estado) { puntos, estado ->
                regionesSinDescargarEnRuta(puntos, estado.regiones)
                    .takeIf { it.isNotEmpty() }
                    ?.let(::AvisoRegiones)
            }.flowOn(calculos)
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(PARADA_MS), null)

        /** La ruta que se está viendo o siguiendo; vacía sin ruta. */
        fun onRuta(puntos: List<PuntoGeo>) {
            ruta.value = puntos
        }

        /** Descarga todas las comunidades del aviso que aún no están bajando. */
        fun onDescargar() {
            aviso.value
                ?.sinDescargar
                ?.filterNot { it.descargando }
                ?.forEach { gestor.descargar(it.id) }
        }
    }

private const val MAX_MUESTRAS = 400

/**
 * Las comunidades sin instalar que cruza [ruta], en el orden en que se entra en ellas. Se muestrean hasta
 * [MAX_MUESTRAS] puntos de la ruta (una ruta larga tiene miles) y se prueba cada uno contra el contorno de las
 * comunidades que aún no están instaladas; ya instaladas no se miran, ni las que aún no se pueden descargar («Pronto»).
 */
internal fun regionesSinDescargarEnRuta(
    ruta: List<PuntoGeo>,
    regiones: List<EstadoRegion>,
): List<EstadoRegion> {
    val pendientes = regiones.filter { !it.instalada && it.disponible }
    if (ruta.isEmpty() || pendientes.isEmpty()) return emptyList()
    val paso = (ruta.size / MAX_MUESTRAS).coerceAtLeast(1)
    val formas = pendientes.map { it to it.region() }
    val encontradas = LinkedHashMap<String, EstadoRegion>()
    val muestras = ruta.filterIndexed { i, _ -> i % paso == 0 } + ruta.last()
    for (punto in muestras) {
        for ((estado, forma) in formas) {
            if (estado.id !in encontradas && forma.contiene(punto)) encontradas[estado.id] = estado
        }
        if (encontradas.size == pendientes.size) break
    }
    return encontradas.values.toList()
}
