package app.trombito.rallycopilot.ui.comunidad

import app.trombito.rallycopilot.domain.comunidad.ClasificacionCelda
import app.trombito.rallycopilot.domain.comunidad.EstadoComunidad
import app.trombito.rallycopilot.domain.comunidad.Grupo
import app.trombito.rallycopilot.domain.comunidad.Miembro
import app.trombito.rallycopilot.domain.comunidad.PuestoCelda
import app.trombito.rallycopilot.domain.comunidad.RepositorioComunidad
import app.trombito.rallycopilot.domain.comunidad.ResultadoSync
import app.trombito.rallycopilot.domain.comunidad.ResumenGrupo
import app.trombito.rallycopilot.motor.comunidad.Invitacion
import app.trombito.rallycopilot.motor.comunidad.PaletaMiembros
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import java.io.IOException

/** Datos de ejemplo de la comunidad para las pruebas de interfaz. */
object EjemploComunidad {
    val yo = Miembro("aaaaaaaaaaaaaaaa", "Joan", PaletaMiembros.colores[0])
    val ana = Miembro("bbbbbbbbbbbbbbbb", "Ana", PaletaMiembros.colores[3])
    val luis = Miembro("cccccccccccccccc", "Luis", PaletaMiembros.colores[5])
    val pepe = Miembro("dddddddddddddddd", "Pepe", PaletaMiembros.colores[6])

    fun invitacion(
        id: String = "0123456789abcdef",
        nombre: String = "Amigos",
    ) = Invitacion(id, nombre, ByteArray(Invitacion.LARGO_CLAVE) { it.toByte() })

    fun grupo(
        id: String = "0123456789abcdef",
        nombre: String = "Amigos",
        miembros: List<Miembro> = listOf(yo, ana),
    ) = Grupo(id, nombre, invitacion(id, nombre), miembros, creadoEnMs = 1_000L)

    fun puesto(
        puesto: Int,
        miembro: Miembro,
        totalMs: Long,
        lider: Long = 60_000L,
    ) = PuestoCelda(puesto, miembro, totalMs, totalMs - lider, "2026-11-20")

    fun clasificacion(
        celda: String,
        nombre: String?,
        vararg puestos: PuestoCelda,
    ) = ClasificacionCelda(celda, nombre, puestos.toList())
}

/** Repositorio de comunidad en memoria: cada llamada se anota y [fallo] hace que las operaciones lancen. */
class FalsoRepositorioComunidad(
    estadoInicial: EstadoComunidad = EstadoComunidad(normasAceptadas = false, yo = null),
    gruposIniciales: List<Grupo> = emptyList(),
) : RepositorioComunidad {
    val estadoMutable = MutableStateFlow(estadoInicial)
    val gruposMutable = MutableStateFlow(gruposIniciales)
    val resumenes = MutableStateFlow<Map<String, ResumenGrupo>>(emptyMap())
    val clasificaciones = MutableStateFlow<Map<String, Map<Grupo, ClasificacionCelda>>>(emptyMap())

    var fallo: Exception? = null
    var paquete = """{"v":1,"grupo":"0123456789abcdef","mensajes":[]}"""
    var resultadoSync = ResultadoSync(nuevos = 3, rechazados = 1)

    val aceptadas = mutableListOf<Pair<String, Int>>()
    val creados = mutableListOf<String>()
    val unidos = mutableListOf<Invitacion>()
    val salidos = mutableListOf<String>()
    val importados = mutableListOf<String>()
    val regenerados = mutableListOf<String>()
    val bloqueadosMutable = MutableStateFlow<Set<String>>(emptySet())

    override val estado: Flow<EstadoComunidad> = estadoMutable
    override val grupos: Flow<List<Grupo>> = gruposMutable
    override val bloqueados: Flow<Set<String>> = bloqueadosMutable

    private fun comprobar() {
        fallo?.let { throw it }
    }

    override suspend fun aceptarNormas(
        seudonimo: String,
        color: Int,
    ): Miembro {
        comprobar()
        aceptadas += seudonimo to color
        val yo = Miembro(EjemploComunidad.yo.autor, seudonimo, color)
        estadoMutable.value = EstadoComunidad(normasAceptadas = true, yo = yo)
        return yo
    }

    override suspend fun cambiarIdentidad(
        seudonimo: String,
        color: Int,
    ): Miembro = aceptarNormas(seudonimo, color)

    override suspend fun crearGrupo(nombre: String): Grupo {
        comprobar()
        creados += nombre
        val grupo = EjemploComunidad.grupo(id = "%016x".format(creados.size), nombre = nombre)
        gruposMutable.value += grupo
        return grupo
    }

    override suspend fun unirse(invitacion: Invitacion): Grupo {
        comprobar()
        unidos += invitacion
        val grupo = EjemploComunidad.grupo(invitacion.grupo, invitacion.nombre)
        gruposMutable.value += grupo
        return grupo
    }

    override suspend fun salir(grupoId: String) {
        comprobar()
        salidos += grupoId
        gruposMutable.value = gruposMutable.value.filterNot { it.id == grupoId }
        resumenes.value -= grupoId
    }

    override suspend fun bloquear(autor: String) {
        comprobar()
        bloqueadosMutable.value += autor
    }

    override suspend fun desbloquear(autor: String) {
        comprobar()
        bloqueadosMutable.value -= autor
    }

    override suspend fun regenerarInvitacion(grupoId: String): Grupo {
        comprobar()
        regenerados += grupoId
        val viejo = gruposMutable.value.first { it.id == grupoId }
        return crearGrupo(viejo.nombre)
    }

    override fun resumen(grupoId: String): Flow<ResumenGrupo?> = resumenes.map { it[grupoId] }

    override fun clasificacion(celdaId: String): Flow<Map<Grupo, ClasificacionCelda>> =
        clasificaciones.map { it[celdaId].orEmpty() }

    override suspend fun publicarRecords(): Int = 0

    override suspend fun exportar(grupoId: String): String {
        comprobar()
        return paquete
    }

    override suspend fun importar(paquete: String): ResultadoSync {
        comprobar()
        importados += paquete
        return resultadoSync
    }

    /** Hace que la siguiente operación falle como falla un disco. */
    fun fallarConDisco() {
        fallo = IOException("disco")
    }
}
