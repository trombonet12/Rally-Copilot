package app.trombito.rallycopilot.ui

import app.trombito.rallycopilot.ui.ajustes.SeccionAjustes
import app.trombito.rallycopilot.ui.miscarreteras.PestanaCarreteras
import kotlinx.serialization.Serializable

/** Pantalla de mapa (modo libre provisional hasta que existan los tramos). */
@Serializable
data object RutaMapa

@Serializable
data object RutaMapasOffline

/** Elegir una zona del mapa para descargarla a z18-19. */
@Serializable
data object RutaZonaDetalle

/** Portada de Ajustes: una tarjeta por sección con su valor actual. */
@Serializable
data object RutaAjustes

/**
 * Subpantalla de una sección de Ajustes: vista previa fija arriba y los controles debajo. [previa] es la clave del
 * grupo cuya vista previa se enseña al abrir (null = la del primero).
 */
@Serializable
data class RutaAjustesSeccion(
    val seccion: SeccionAjustes,
    val previa: String? = null,
)

/** Bienvenida del primer arranque (y «Ver el tutorial otra vez» de Ajustes > Ayuda). */
@Serializable
data object RutaBienvenida

/** Ajustes > Ayuda > Qué significan las notas. */
@Serializable
data object RutaAyudaNotas

/** Ajustes > Ayuda > Qué le puedes decir. */
@Serializable
data object RutaAyudaVoz

@Serializable
data object RutaAcercaDe

/**
 * «Mis carreteras», con las pestañas Mapa (mapa de calor y ficha de cada carretera), Tramos y Viajes; [pestana] es la
 * que se abre. Sustituye a las antiguas pantallas «Mis tramos» y «Mis carreteras».
 */
@Serializable
data class RutaMisCarreteras(
    val pestana: PestanaCarreteras = PestanaCarreteras.MAPA,
)

/**
 * Ficha de una carretera conducida: [ref] es su identidad estable (`FichaCarretera.id`, p. ej. `MA10`, o el nombre
 * normalizado con prefijo `~` si no tiene ref), la misma que `DatosVia.viaRef` de sus tramos de vía.
 */
@Serializable
data class RutaFichaCarretera(
    val ref: String,
)

/** Mapa en modo dibujo: tocar puntos y guardar la ruta como tramo. */
@Serializable
data object RutaDibujar

/** Detalle de un tramo guardado. */
@Serializable
data class RutaTramo(
    val tramoId: String,
)

/** Edición de las notas y los sectores de un tramo guardado. */
@Serializable
data class RutaEditarTramo(
    val tramoId: String,
)

/** Análisis de una pasada de un tramo. */
@Serializable
data class RutaAnalisis(
    val tramoId: String,
    val pasadaId: Long,
)

/** Perfil del piloto. */
@Serializable
data object RutaPerfil

/** Resumen de un viaje (recorrido terminado de más de 1 km), al acabarlo o desde la lista de viajes. */
@Serializable
data class RutaResumenViaje(
    val recorridoId: Long,
)

/** Repetición en vídeo de un viaje: opciones, generación con progreso y vídeos ya generados de [idRecorrido]. */
@Serializable
data class RutaRepeticion(
    val idRecorrido: Long,
)

/** Ajustes > Datos > Zonas privadas: los círculos que no salen en los vídeos de repetición. */
@Serializable
data object RutaZonasPrivadas

/** Ajustes > Mapa > Icono de posición: elegir el marcador del mapa y personalizarlo, con vista previa en vivo. */
@Serializable
data object RutaIconoPosicion

/** Normas de la comunidad y elección de seudónimo y color: pantalla única al activar los grupos. */
@Serializable
data object RutaNormasComunidad

/** Lista de grupos de amigos, con «Crear grupo» y «Unirse». */
@Serializable
data object RutaGrupos

/** Un grupo: miembros, líderes por tramo, últimos récords, invitar y sincronizar. */
@Serializable
data class RutaGrupo(
    val grupoId: String,
)

/** Escáner de QR de invitación a un grupo. */
@Serializable
data object RutaEscanearInvitacion
