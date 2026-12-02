package app.trombito.rallycopilot.ui.comunidad

import app.trombito.rallycopilot.domain.comunidad.AvisoSesion
import app.trombito.rallycopilot.domain.comunidad.CocheVivo
import app.trombito.rallycopilot.domain.comunidad.Convocatoria
import app.trombito.rallycopilot.domain.comunidad.EstadoSesion
import app.trombito.rallycopilot.domain.comunidad.Grupo
import app.trombito.rallycopilot.domain.comunidad.Miembro
import app.trombito.rallycopilot.domain.comunidad.SesionVivo
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.IOException

/** Datos de ejemplo de la salida en vivo para las pruebas de interfaz. */
object EjemploSesion {
    @Suppress("LongParameterList") // fixture de prueba: cada parámetro tiene su valor por defecto
    fun coche(
        miembro: Miembro,
        orden: Int? = 2,
        intervaloMs: Long? = 12_300L,
        estimada: Boolean = false,
        congelada: Boolean = false,
        edadMs: Long = 1_000L,
        posicion: PuntoGeo = PuntoGeo(39.60, 2.90),
        rumbo: Float = 90f,
    ) = CocheVivo(miembro, posicion, rumbo, kmh = 50f, edadMs, estimada, congelada, orden, intervaloMs)

    @Suppress("LongParameterList") // fixture de prueba: cada parámetro tiene su valor por defecto
    fun activa(
        coches: List<CocheVivo> = listOf(coche(EjemploComunidad.ana)),
        lider: Miembro = EjemploComunidad.yo,
        conRuta: Boolean = true,
        aviso: AvisoSesion? = null,
        sinConexion: Boolean = false,
        grupo: Grupo = EjemploComunidad.grupo(),
    ) = EstadoSesion.Activa(
        sesionId = "sesion-1",
        grupo = grupo,
        lider = lider,
        yo = EjemploComunidad.yo,
        coches = coches,
        rutaPolyline = if (conRuta) "polilinea" else null,
        aviso = aviso,
        sinConexion = sinConexion,
    )

    fun convocatoria(
        grupoId: String = EjemploComunidad.grupo().id,
        lider: Miembro = EjemploComunidad.ana,
        conRuta: Boolean = false,
        sesionId: String = "sesion-1",
    ) = Convocatoria(sesionId, grupoId, lider, conRuta, recibidaEnMs = 0L)
}

/** [SesionVivo] en memoria: anota cada orden y [fallo] hace que las operaciones lancen. */
class FalsoSesionVivo(
    inicial: EstadoSesion = EstadoSesion.Inactiva,
) : SesionVivo {
    val estadoMutable = MutableStateFlow(inicial)
    val convocatoriasMutable = MutableStateFlow<List<Convocatoria>>(emptyList())

    override val estado: StateFlow<EstadoSesion> = estadoMutable
    override val convocatorias: StateFlow<List<Convocatoria>> = convocatoriasMutable

    var fallo: Exception? = null

    val convocadas = mutableListOf<Pair<String, String?>>()
    val unidas = mutableListOf<Convocatoria>()
    val reordenadas = mutableListOf<List<String>>()
    var terminadas = 0

    override suspend fun convocar(
        grupoId: String,
        rutaPolyline: String?,
    ) {
        fallo?.let { throw it }
        convocadas += grupoId to rutaPolyline
    }

    override suspend fun unirse(convocatoria: Convocatoria) {
        fallo?.let { throw it }
        unidas += convocatoria
    }

    override suspend fun reordenar(autoresEnOrden: List<String>) {
        fallo?.let { throw it }
        reordenadas += autoresEnOrden
    }

    override suspend fun terminar() {
        fallo?.let { throw it }
        terminadas++
    }

    fun fallarConRed() {
        fallo = IOException("red")
    }
}
