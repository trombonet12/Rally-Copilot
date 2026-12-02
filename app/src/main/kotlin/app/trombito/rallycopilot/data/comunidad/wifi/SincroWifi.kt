package app.trombito.rallycopilot.data.comunidad.wifi

import app.trombito.rallycopilot.domain.comunidad.RepositorioComunidad
import app.trombito.rallycopilot.domain.comunidad.ResultadoSync
import kotlinx.coroutines.flow.first
import java.net.InetAddress

/** Un compañero descubierto en la red: su id de sesión (opaco, aleatorio) y dónde conectar. */
data class ParWifi(
    val id: String,
    val host: InetAddress,
    val puerto: Int,
)

/** Anuncio y descubrimiento del servicio `_rallycopilot._tcp` en la red local (en la app, `NsdManager`). */
interface DescubrimientoWifi {
    /** Eventos del descubrimiento; se llaman desde cualquier hilo. */
    interface Escucha {
        fun encontrado(par: ParWifi)

        fun perdido(id: String)

        fun fallo(mensaje: String)
    }

    /** Anuncia [puerto] bajo el id opaco [idSesion] y empieza a descubrir a los demás. */
    fun iniciar(
        idSesion: String,
        puerto: Int,
        escucha: Escucha,
    )

    /** Deja de anunciar y de descubrir. Se puede llamar sin haber iniciado. */
    fun detener()
}

/** [FuenteGruposWifi] sobre [RepositorioComunidad]: sin normas aceptadas no hay grupos y no sale nada del móvil. */
class FuenteGruposRepositorio(
    private val repositorio: RepositorioComunidad,
) : FuenteGruposWifi {
    override suspend fun grupos(): List<ClaveGrupoWifi> {
        if (!repositorio.estado.first().normasAceptadas) return emptyList()
        return repositorio.grupos.first().map { ClaveGrupoWifi(it.id, it.invitacion.clave) }
    }

    override suspend fun exportar(grupoId: String): String = repositorio.exportar(grupoId)

    override suspend fun importar(paquete: String): ResultadoSync = repositorio.importar(paquete)
}
