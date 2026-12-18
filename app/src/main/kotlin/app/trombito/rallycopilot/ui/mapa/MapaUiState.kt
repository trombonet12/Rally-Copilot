package app.trombito.rallycopilot.ui.mapa

import androidx.compose.runtime.Immutable
import app.trombito.rallycopilot.domain.ajustes.EstiloManiobras
import app.trombito.rallycopilot.domain.ajustes.IconoPosicion
import app.trombito.rallycopilot.domain.ajustes.OpcionesMarcador
import app.trombito.rallycopilot.domain.ajustes.Orientacion
import app.trombito.rallycopilot.domain.datos.CapaMapa
import app.trombito.rallycopilot.domain.datos.EstadoDatosMapa
import app.trombito.rallycopilot.domain.datos.EstilosMapa
import app.trombito.rallycopilot.domain.vias.ViaActual
import app.trombito.rallycopilot.motor.velocidad.Fijacion

/** Centro y zoom de la cámara del mapa. */
data class CamaraMapa(
    val latitud: Double,
    val longitud: Double,
    val zoom: Double,
)

/** Estado inmutable de la pantalla de mapa (solo `val` inmutables: Compose se salta lo que no cambia). */
@Immutable
data class MapaUiState(
    /** Mientras no se ha resuelto si hay datos instalados. */
    val cargando: Boolean = true,
    val datos: EstadoDatosMapa = EstadoDatosMapa(),
    val estilos: EstilosMapa? = null,
    val capaElegida: CapaMapa = CapaMapa.VECTORIAL,
    /** Fijación cruda del GPS (la que usan la navegación y las notas). */
    val posicion: Fijacion? = null,
    /** [posicion] ajustada al camino (ruta o vía): punto proyectado y rumbo del camino. Null si no hay fijación. */
    val posicionAjustada: Fijacion? = null,
    /** Null cuando no se conoce (sin permiso, sin fijación o velocidad caducada). */
    val velocidadKmh: Int? = null,
    val via: ViaActual? = null,
    /** [via] es el camino al que se ajustó la posición; si no coincide, el panel no enseña su placa. */
    val viaCoincide: Boolean = true,
    /** Tras ~10 s sin fijación útil (error de 30 m o menos): banda «Sin señal GPS»; vuelve tras 3 fijaciones útiles. */
    val sinSenalGps: Boolean = false,
    /** La cámara sigue al coche (se pierde al mover el mapa; sobrevive al giro de pantalla). */
    val siguiendo: Boolean = true,
    /** Interruptor de relieve y curvas de nivel (persistido en los ajustes de conducción). */
    val relieve: Boolean = false,
    val orientacion: Orientacion = Orientacion.RUMBO,
    val icono: IconoPosicion = IconoPosicion.FLECHA,
    /** Cómo se dibuja el marcador de posición (colores, contorno, halo, tamaño, dorsal): preferencias del móvil. */
    val opcionesMarcador: OpcionesMarcador = OpcionesMarcador(),
    /** Estilo guardado de los iconos de maniobra: desde H14c el banner usa siempre el ámbar y lo ignora. */
    val estiloManiobras: EstiloManiobras = EstiloManiobras.PLACA,
    /** Zoom automático (por velocidad y ajuste de Joan, suavizado); null mientras no hay velocidad conocida. */
    val zoomObjetivo: Double? = null,
    /** El tema de la interfaz es oscuro (lo pone la ruta desde el tema aplicado). */
    val temaOscuro: Boolean = true,
    /** Interruptor, modo y ficha de la capa de calor (lo pone la ruta desde [CalorViewModel]). */
    val calor: CalorUi = CalorUi(),
    /** La tarjeta del fantasma o del coche del grupo tocado en el mapa; null = ninguna (lo pone la ruta). */
    val marcador: FichaMarcador? = null,
) {
    val hayDatos: Boolean get() = estilos != null

    /** Lo que pinta el mapa: la posición ajustada al camino o, sin ajuste, la cruda. */
    val posicionMostrada: Fijacion? get() = posicionAjustada ?: posicion

    /** Hay datos instalados pero su estilo no se pudo cargar (rechazado o ilegible). */
    val datosDanados: Boolean get() = !cargando && estilos == null && datos.instalados != null

    val puedeSatelite: Boolean get() = estilos?.satelite != null

    /** La capa que se dibuja: el satélite solo si está instalado. */
    val capa: CapaMapa
        get() = if (capaElegida == CapaMapa.SATELITE && puedeSatelite) CapaMapa.SATELITE else CapaMapa.VECTORIAL

    /**
     * El estilo que se dibuja: el satélite, el vectorial claro si el tema es claro y los datos lo traen, o el vectorial
     * (oscuro). Sin estilo claro en los datos el mapa se queda oscuro también con el tema claro.
     */
    val estiloJson: String?
        get() =
            when {
                capa == CapaMapa.SATELITE -> estilos?.satelite
                !temaOscuro -> estilos?.vectorialClaro ?: estilos?.vectorial
                else -> estilos?.vectorial
            }

    /** La vía que enseña el panel (placa y nombre): solo si coincide con el camino al que se ajustó la posición. */
    val viaDelPanel: ViaActual? get() = via.takeIf { viaCoincide }

    /** Sin `maxspeed` en OSM no hay límite que mostrar. */
    val limiteKmh: Int? get() = via?.limiteKmh

    /** Se va por una vía conocida pero sin límite en los datos: la píldora lo dice con una señal gris «?». */
    val limiteDesconocido: Boolean get() = via != null && via.limiteKmh == null && !sinSenalGps
}
