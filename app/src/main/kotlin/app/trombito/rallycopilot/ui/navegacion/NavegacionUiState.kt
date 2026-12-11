package app.trombito.rallycopilot.ui.navegacion

import app.trombito.rallycopilot.domain.busqueda.ResultadoBusqueda
import app.trombito.rallycopilot.domain.navegacion.Destino
import app.trombito.rallycopilot.domain.navegacion.EdicionParadas
import app.trombito.rallycopilot.domain.navegacion.EstadoNavegacion
import app.trombito.rallycopilot.domain.ruta.PerfilRuta
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.ruta.ComparadorRutas
import app.trombito.rallycopilot.motor.ruta.Ruta
import java.util.Locale

/** Lo que la barra «¿A dónde?» muestra bajo el campo de texto. */
sealed interface BusquedaDestino {
    /** Texto vacío o demasiado corto: no hay lista. */
    data object Inactiva : BusquedaDestino

    /** Resultados del índice offline; vacío = sin coincidencias. */
    data class Resultados(
        val items: List<ResultadoBusqueda>,
        /** Distancia en línea recta (m) de cada resultado a la posición del usuario; vacía si no hay fijación. */
        val distanciasM: List<Double> = emptyList(),
    ) : BusquedaDestino

    /** El texto es un enlace o unas coordenadas: ese punto es el destino. */
    data class Ubicacion(
        val destino: Destino,
        /** El enlace no traía nombre: [destino] usa las coordenadas como nombre. */
        val sinNombre: Boolean,
    ) : BusquedaDestino

    /** Enlace corto de Google Maps: se está siguiendo su redirección por red. */
    data object Resolviendo : BusquedaDestino

    /** Enlace corto sin conexión a internet. */
    data object SinRed : BusquedaDestino

    /** El enlace corto no se pudo abrir (error, destino no permitido o sin coordenadas). */
    data object EnlaceNoAbierto : BusquedaDestino
}

/** Resultado del cálculo de una ruta para un perfil, en la vista previa. */
sealed interface OpcionRuta {
    data object Cargando : OpcionRuta

    data class Lista(
        val ruta: Ruta,
        /** Metros «de curvas» de la ruta; null si no se han medido (no se muestra «X km de curvas»). */
        val curvasM: Double? = null,
        /** Tiempo estimado con el ritmo aprendido de Joan; null si no se ha estimado (se enseña el de Valhalla). */
        val tiempoEstimadoS: Double? = null,
    ) : OpcionRuta {
        /** El tiempo que se enseña: el estimado y, sin él, el de Valhalla de la ruta. */
        val tiempoS: Double get() = tiempoEstimadoS ?: ruta.tiempoS
        val distanciaM: Double get() = ruta.longitudM
    }

    /** El paquete de datos no incluye (o aún no se ha instalado) el archivo de rutas. */
    data object SinDatos : OpcionRuta

    data class Error(
        val motivo: String,
    ) : OpcionRuta
}

/**
 * Punto elegido manteniendo pulsado el mapa. [nombre] es el del lugar o la calle bajo el dedo (lo lee el mapa de las
 * teselas, sin red); null si no hay nada con nombre, y entonces [destino] usa las coordenadas cortas.
 */
data class PuntoElegido(
    val punto: PuntoGeo,
    val nombre: String? = null,
) {
    /** El destino que se calcula al pulsar «Ir aquí» o «Añadir parada». */
    val destino: Destino get() = Destino(nombre ?: coordenadasCortas(punto), punto)
}

/** «39,5696, 2,6502»: latitud y longitud con 4 decimales (≈ 10 m), para rotular un punto sin nombre. */
fun coordenadasCortas(punto: PuntoGeo): String = String.format(Locale.ROOT, "%.4f, %.4f", punto.lat, punto.lon)

/** Un marcador numerado de parada en el mapa. */
data class MarcadorParada(
    val punto: PuntoGeo,
    val numero: Int,
)

/**
 * Las tres rutas candidatas (rápida, equilibrada y con curvas) hacia [destino] pasando por las [paradas] intermedias,
 * en orden; [perfil] es la elegida (por defecto, la más rápida). Si hay un camino habitual hacia [destino] ([habitual],
 * «Tu camino»), se ofrece el primero y es el elegido ([habitualElegida]) mientras Joan no toque otro chip
 * ([elegidaAMano]).
 */
data class VistaPrevia(
    val destino: Destino,
    val perfil: PerfilRuta = PerfilRuta.MAS_RAPIDA,
    val opciones: Map<PerfilRuta, OpcionRuta> = PerfilRuta.entries.associateWith { OpcionRuta.Cargando },
    /** No hay fijación GPS: no se puede calcular hasta que llegue una. */
    val sinPosicion: Boolean = false,
    /** Paradas intermedias, en el orden del viaje. */
    val paradas: List<Destino> = emptyList(),
    /** La ruta por el camino habitual de Joan; null si no hay (o aún no se ha calculado). */
    val habitual: OpcionRuta.Lista? = null,
    /**
     * Los puntos de paso con que se calculó [habitual] (el camino habitual o su aproximación): al empezar a guiar se
     * guardan para que un recálculo los conserve, con los que queden por delante.
     */
    val habitualPasoPor: List<PuntoGeo> = emptyList(),
    /** La ruta elegida es [habitual], no la de [perfil]. */
    val habitualElegida: Boolean = false,
    /** Joan ha tocado un chip: la ruta habitual, si llega después, no le cambia la elección. */
    val elegidaAMano: Boolean = false,
) {
    val rutaElegida: Ruta?
        get() = if (habitualElegida) habitual?.ruta else (opciones[perfil] as? OpcionRuta.Lista)?.ruta

    val puedeEmpezar: Boolean get() = rutaElegida != null

    /**
     * Por cada perfil con ruta, el perfil anterior (en el orden de los chips) cuya ruta es la misma por geometría
     * ([ComparadorRutas]); se calcula una sola vez por vista previa, que es inmutable.
     */
    private val repetidas: Map<PerfilRuta, PerfilRuta> by lazy {
        val resultado = LinkedHashMap<PerfilRuta, PerfilRuta>()
        PerfilRuta.entries.forEach { perfil ->
            val propia = (opciones[perfil] as? OpcionRuta.Lista)?.ruta ?: return@forEach
            val anterior =
                PerfilRuta.entries
                    .takeWhile { it != perfil }
                    .firstOrNull { previo ->
                        val ruta = (opciones[previo] as? OpcionRuta.Lista)?.ruta
                        ruta != null && ComparadorRutas.sonIguales(ruta, propia)
                    }
            if (anterior != null) resultado[perfil] = anterior
        }
        resultado
    }

    /**
     * El perfil anterior (en el orden de los chips) cuya ruta es la de [perfil] (misma geometría), o null si es
     * distinta o aún no hay ruta. Esos chips no se muestran: nunca se enseña la misma ruta dos veces.
     */
    fun igualA(perfil: PerfilRuta): PerfilRuta? = repetidas[perfil]

    /** Los perfiles cuya ruta es la misma (por geometría) que la del camino habitual: «Tu camino» ya la ofrece. */
    private val comoElHabitual: Set<PerfilRuta> by lazy {
        val ruta = habitual?.ruta ?: return@lazy emptySet()
        PerfilRuta.entries
            .filter { p ->
                (opciones[p] as? OpcionRuta.Lista)?.ruta?.let { ComparadorRutas.sonIguales(it, ruta) } == true
            }.toSet()
    }

    /**
     * Los perfiles que se muestran como chip: todos menos los que repiten la ruta de uno anterior o la del camino
     * habitual, que va delante de todos.
     */
    val perfilesVisibles: List<PerfilRuta>
        get() = PerfilRuta.entries.filter { it !in repetidas && it !in comoElHabitual }

    /** Hay «Tu camino» para elegir. */
    val hayHabitual: Boolean get() = habitual != null

    /** Elige [perfil] (a mano): deja de ser «Tu camino» la elegida. */
    fun conPerfil(perfil: PerfilRuta): VistaPrevia = copy(perfil = perfil, habitualElegida = false, elegidaAMano = true)

    /** Elige «Tu camino» (a mano). */
    fun conHabitualElegido(): VistaPrevia =
        if (habitual == null) this else copy(habitualElegida = true, elegidaAMano = true)

    /**
     * Guarda el camino habitual calculado. Es la elegida si Joan aún no ha tocado nada o si la que tenía elegida es
     * la misma ruta (su chip desaparece detrás de «Tu camino»).
     */
    fun conHabitual(
        ruta: OpcionRuta.Lista,
        pasoPor: List<PuntoGeo> = emptyList(),
    ): VistaPrevia {
        val nueva = copy(habitual = ruta, habitualPasoPor = pasoPor)
        val laMismaQueLaElegida = perfil in nueva.comoElHabitual
        return nueva.copy(habitualElegida = !elegidaAMano || laMismaQueLaElegida)
    }

    /**
     * Guarda el resultado de [de]. Si la ruta elegida no existe (sin datos o con error) y otra sí, se elige esa: el
     * usuario no se queda con «Empezar» desactivado teniendo una ruta buena.
     */
    fun conOpcion(
        de: PerfilRuta,
        opcion: OpcionRuta,
    ): VistaPrevia {
        val nuevas = opciones + (de to opcion)
        val actual = nuevas[perfil]
        val fallida = actual is OpcionRuta.SinDatos || actual is OpcionRuta.Error
        val alternativa = nuevas.entries.firstOrNull { it.value is OpcionRuta.Lista }?.key
        return copy(opciones = nuevas, perfil = if (fallida && alternativa != null) alternativa else perfil)
    }
}

/** En qué punto está «Seguir a <destino>». */
enum class FaseSeguir {
    /** Esperando el toque. */
    LISTA,

    /** Calculando la ruta desde la posición actual. */
    CALCULANDO,

    /** Se tocó sin fijación GPS: empieza en cuanto llegue una. */
    SIN_POSICION,

    /** No se pudo calcular la ruta (sin datos o error): se puede reintentar. */
    ERROR,
}

/** Oferta «Seguir a <destino>»: el guiado que quedó a medias al morir el proceso. */
data class OfertaSeguir(
    val destino: Destino,
    val fase: FaseSeguir = FaseSeguir.LISTA,
)

/** Lo que se ha tardado y recorrido en un trayecto guiado, para la tarjeta de llegada. */
data class ResumenTrayecto(
    val tiempoS: Double,
    val distanciaM: Double,
)

/** Estado inmutable de la navegación sobre el mapa (búsqueda, vista previa y conducción). */
data class NavegacionUiState(
    /** Texto del campo «¿A dónde?». */
    val texto: String = "",
    val busqueda: BusquedaDestino = BusquedaDestino.Inactiva,
    val vistaPrevia: VistaPrevia? = null,
    /** El estado de la conducción, tal cual lo publica el servicio. */
    val control: EstadoNavegacion = EstadoNavegacion.Inactiva,
    /** Guiando, la lupa del panel abrió la búsqueda encima del mapa (con [texto] y [busqueda]). */
    val buscando: Boolean = false,
    /** «Seguir a <destino>»: solo en reposo, sin búsqueda ni vista previa abiertas. */
    val seguir: OfertaSeguir? = null,
    /** El punto elegido manteniendo pulsado el mapa (tarjeta «Ir aquí» / «Añadir parada»). */
    val puntoElegido: PuntoElegido? = null,
    /** Tiempo y kilómetros del trayecto recién acabado (solo con el aviso de llegada). */
    val resumenLlegada: ResumenTrayecto? = null,
    /** La casa fijada en los ajustes (null sin fijar): «Ir a casa» bajo la barra «¿A dónde?». */
    val casa: PuntoGeo? = null,
    /** El trabajo fijado en los ajustes (null sin fijar): «Ir al trabajo» junto a «Ir a casa». */
    val trabajo: PuntoGeo? = null,
    /** Últimos destinos con los que se empezó una ruta (el más reciente primero, sin la casa): chips bajo la barra. */
    val recientes: List<Destino> = emptyList(),
) {
    /** Sin destino en marcha (parado o en modo libre): se puede buscar destino y ver rutas. */
    val enReposo: Boolean get() = control is EstadoNavegacion.Inactiva || control is EstadoNavegacion.Libre

    /** Guiando hacia un destino: hay una bandera para terminar. En modo libre no hay botón (para al salir del mapa). */
    val conduciendo: Boolean get() = control is EstadoNavegacion.Guiando

    /** La ruta que se dibuja en el mapa: la elegida en la vista previa o la del guiado. */
    val rutaEnMapa: Ruta?
        get() =
            when (control) {
                is EstadoNavegacion.Guiando -> control.ruta
                is EstadoNavegacion.Inactiva, is EstadoNavegacion.Libre -> vistaPrevia?.rutaElegida
                else -> null
            }

    /** El punto de destino que marca el mapa: el de la vista previa o el del guiado. */
    val destinoEnMapa: PuntoGeo?
        get() =
            when (control) {
                is EstadoNavegacion.Guiando -> control.destino.punto
                is EstadoNavegacion.Inactiva, is EstadoNavegacion.Libre -> vistaPrevia?.destino?.punto
                else -> null
            }

    /** Paradas intermedias que se ven: las que faltan del guiado o las de la vista previa, en orden. */
    val paradas: List<Destino>
        get() =
            when (control) {
                is EstadoNavegacion.Guiando -> control.paradas
                is EstadoNavegacion.Inactiva, is EstadoNavegacion.Libre -> vistaPrevia?.paradas.orEmpty()
                else -> emptyList()
            }

    /** Hay una ruta (en vista previa o en marcha) a la que añadir una parada. */
    val puedeAnadirParada: Boolean get() = conduciendo || (enReposo && vistaPrevia != null)

    /** No caben más paradas. */
    val paradasLlenas: Boolean get() = paradas.size >= EdicionParadas.MAX_PARADAS

    /** Marcadores numerados de las paradas: al guiar, la numeración sigue contando las ya alcanzadas. */
    val marcadoresParada: List<MarcadorParada>
        get() {
            val hechas = (control as? EstadoNavegacion.Guiando)?.paradasHechas ?: 0
            return paradas.mapIndexed { i, d -> MarcadorParada(d.punto, hechas + i + 1) }
        }

    /** Planificando: búsqueda abierta, tarjeta de un punto o vista previa de ruta, sin guiar. */
    val planificando: Boolean
        get() =
            enReposo &&
                (
                    texto.isNotEmpty() || busqueda !is BusquedaDestino.Inactiva || vistaPrevia != null ||
                        puntoElegido != null
                )

    /** Durante la vista previa el mapa encuadra la ruta en vez de seguir al coche. */
    val encuadrar: Boolean get() = enReposo && vistaPrevia != null
}
