package app.trombito.rallycopilot.domain.comunidad

import app.trombito.rallycopilot.motor.comunidad.Invitacion
import app.trombito.rallycopilot.motor.comunidad.PasadaCompartida
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.tramos.Pasada
import kotlinx.coroutines.flow.Flow

// Funciones de grupo (H38–H41, contrato v1 en docs/investigacion/colaborativo.md). Todo vive en el móvil: no hay
// servidor. Con la comunidad desactivada (o sin aceptar las normas) no sale nada del móvil.

/** Estado de la comunidad en este móvil: si ya se aceptaron las normas y la identidad propia (null si aún no hay). */
data class EstadoComunidad(
    val normasAceptadas: Boolean,
    val yo: Miembro?,
)

/** Un piloto del grupo tal como lo conocemos: su [autor] (16 hex), seudónimo y color ARGB. */
data class Miembro(
    val autor: String,
    val seudonimo: String,
    val color: Int,
)

/** Un grupo al que pertenezco. [invitacion] permite invitar a otros (lleva la clave: no se muestra ni se registra). */
data class Grupo(
    val id: String,
    val nombre: String,
    val invitacion: Invitacion,
    val miembros: List<Miembro>,
    val creadoEnMs: Long,
)

/**
 * Puesto de un piloto en una celda de la rejilla dentro de un grupo. [curva] es su mejor pasada (distancia-tiempo, para
 * el puesto provisional en vivo y los fantasmas); null si no se conoce.
 */
data class PuestoCelda(
    val puesto: Int,
    val miembro: Miembro,
    val totalMs: Long,
    val distanciaAlLiderMs: Long,
    val dia: String,
    val curva: Pasada? = null,
)

/** Clasificación de una celda en un grupo, con el nombre de la celda si la rejilla está descargada. */
data class ClasificacionCelda(
    val celdaId: String,
    val nombre: String?,
    val puestos: List<PuestoCelda>,
)

/** Geometría de una celda de la rejilla (puntos en el sentido de la marcha), para pintarla en el mapa del grupo. */
data class TrazaCelda(
    val celdaId: String,
    val puntos: List<PuntoGeo>,
)

/**
 * Resumen de un grupo para su pantalla: líderes por celda y los últimos récords recibidos o enviados, sin los de los
 * miembros bloqueados en este móvil. [rejilla] es la geometría de todas las celdas de la región (vacía si la rejilla
 * no está descargada): el mapa pinta cada celda con tiempos del color de su líder.
 */
data class ResumenGrupo(
    val grupo: Grupo,
    val lideres: List<ClasificacionCelda>,
    val ultimos: List<PasadaCompartida>,
    val rejilla: List<TrazaCelda> = emptyList(),
)

/** Resultado de importar un paquete `.rcgrupo` o de una sincronización. */
data class ResultadoSync(
    val nuevos: Int,
    val rechazados: Int,
)

@Suppress("TooManyFunctions") // el contrato de la comunidad: identidad, grupos, bloqueos, ranking y paquetes
interface RepositorioComunidad {
    val estado: Flow<EstadoComunidad>

    /** Acepta las normas (pantalla única) y crea o actualiza la identidad propia. */
    suspend fun aceptarNormas(
        seudonimo: String,
        color: Int,
    ): Miembro

    suspend fun cambiarIdentidad(
        seudonimo: String,
        color: Int,
    ): Miembro

    val grupos: Flow<List<Grupo>>

    suspend fun crearGrupo(nombre: String): Grupo

    /** Une a este móvil al grupo de [invitacion] (si ya estaba, no hace nada) y publica su miembro y sus récords. */
    suspend fun unirse(invitacion: Invitacion): Grupo

    suspend fun salir(grupoId: String)

    /**
     * Autores (16 hex) que he bloqueado en este móvil. Su clasificación, su actividad, su coche en la sesión en vivo y
     * su radio se ocultan SOLO aquí: no sale nada hacia el grupo.
     */
    val bloqueados: Flow<Set<String>>

    /** Bloquea a [autor] en este móvil (no se puede bloquear a uno mismo). */
    suspend fun bloquear(autor: String)

    suspend fun desbloquear(autor: String)

    /**
     * «Regenerar invitación»: crea un grupo NUEVO con el mismo nombre, otra clave y otra invitación, para dársela
     * solo a quien se elija. El grupo viejo no cambia (se abandona con [salir] cuando todos hayan pasado al nuevo).
     */
    suspend fun regenerarInvitacion(grupoId: String): Grupo

    fun resumen(grupoId: String): Flow<ResumenGrupo?>

    /** Clasificación de [celdaId] en cada grupo al que pertenezco (pestaña «Grupo» de la ficha). */
    fun clasificacion(celdaId: String): Flow<Map<Grupo, ClasificacionCelda>>

    /**
     * Como [clasificacion] pero con la curva REAL (distancia-tiempo) de cada [PuestoCelda.curva]: la de [clasificacion]
     * es solo un par ficticio (la lista no carga curvas). Sirve para colocar coches en la celda que se recorre (los
     * fantasmas del grupo y el puesto provisional): una sola celda, así que son pocas filas. Por defecto, lo mismo que
     * [clasificacion].
     */
    fun clasificacionConCurvas(celdaId: String): Flow<Map<Grupo, ClasificacionCelda>> = clasificacion(celdaId)

    /** Firma y encola mis récords por celda que aún no se han publicado en mis grupos. Devuelve cuántos nuevos. */
    suspend fun publicarRecords(): Int

    /** Paquete `.rcgrupo` (JSON) con todo lo que conozco de [grupoId], para compartir por archivo o Wi-Fi local. */
    suspend fun exportar(grupoId: String): String

    /** Importa un paquete `.rcgrupo`: valida, descifra, verifica firmas y une sin duplicar. */
    suspend fun importar(paquete: String): ResultadoSync
}
