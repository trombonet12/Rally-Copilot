package app.trombito.rallycopilot.data.comunidad.wifi

import app.trombito.rallycopilot.domain.comunidad.ResultadoSync
import app.trombito.rallycopilot.motor.comunidad.PaqueteGrupo
import java.net.InetAddress
import java.security.MessageDigest

/**
 * Grupo de prueba: id de 16 hex y una clave de 32 bytes que depende del [id] y de [semilla]. Como en la app (cada grupo
 * tiene su clave aleatoria), dos grupos con id distinto nunca comparten clave: el protocolo reconoce por la clave.
 */
fun grupoDePrueba(
    id: String,
    semilla: Int = 1,
) = ClaveGrupoWifi(id, MessageDigest.getInstance("SHA-256").digest("$id/$semilla".toByteArray()))

const val GRUPO_A = "00112233445566aa"
const val GRUPO_B = "00112233445566bb"

/** Mensaje base64url de prueba (no hace falta que esté cifrado de verdad: el protocolo no lo abre). */
fun mensaje(texto: String): String = "m$texto".replace(Regex("[^A-Za-z0-9_-]"), "_")

/** Fuente en memoria: mensajes por grupo; [importar] los une como el repositorio real (sin duplicar). */
class FuenteFalsa(
    private val claves: List<ClaveGrupoWifi>,
    inicial: Map<String, Set<String>> = emptyMap(),
) : FuenteGruposWifi {
    val mensajes: MutableMap<String, MutableSet<String>> =
        inicial.mapValues { it.value.toMutableSet() }.toMutableMap()
    var importaciones = 0
        private set

    override suspend fun grupos(): List<ClaveGrupoWifi> = claves

    override suspend fun exportar(grupoId: String): String =
        synchronized(this) { PaqueteGrupo(grupoId, mensajes[grupoId].orEmpty()).json() }

    override suspend fun importar(paquete: String): ResultadoSync =
        synchronized(this) {
            importaciones++
            val leido = PaqueteGrupo.leer(paquete)
            val conjunto = mensajes.getOrPut(leido.grupo) { mutableSetOf() }
            ResultadoSync(nuevos = leido.mensajes.count { conjunto.add(it) }, rechazados = 0)
        }

    fun mensajesDe(grupo: String): Set<String> = synchronized(this) { mensajes[grupo].orEmpty().toSet() }
}

/** Descubrimiento en memoria: los que se anuncian en la misma [Red] se ven entre sí (con el puerto real del TCP). */
class Red {
    private val participantes = mutableMapOf<String, Pair<ParWifi, DescubrimientoWifi.Escucha>>()

    @Synchronized
    fun entra(
        par: ParWifi,
        escucha: DescubrimientoWifi.Escucha,
    ) {
        participantes.values.forEach { (otro, escuchaOtro) ->
            escuchaOtro.encontrado(par)
            escucha.encontrado(otro)
        }
        participantes[par.id] = par to escucha
    }

    @Synchronized
    fun sale(id: String) {
        participantes.remove(id)
        participantes.values.forEach { it.second.perdido(id) }
    }
}

class DescubrimientoFalso(
    private val red: Red,
) : DescubrimientoWifi {
    private var id: String? = null
    var iniciado = 0
        private set

    override fun iniciar(
        idSesion: String,
        puerto: Int,
        escucha: DescubrimientoWifi.Escucha,
    ) {
        iniciado++
        id = idSesion
        red.entra(ParWifi(idSesion, InetAddress.getLoopbackAddress(), puerto), escucha)
    }

    override fun detener() {
        id?.let(red::sale)
        id = null
    }
}
