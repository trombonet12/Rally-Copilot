package app.trombito.rallycopilot.data.comunidad.nostr

import app.trombito.rallycopilot.domain.comunidad.RepositorioComunidad
import app.trombito.rallycopilot.domain.comunidad.ResultadoSync
import app.trombito.rallycopilot.domain.diagnostico.RegistroDiagnostico
import app.trombito.rallycopilot.motor.comunidad.PaqueteGrupo
import app.trombito.rallycopilot.motor.comunidad.nostr.EventoNostr
import app.trombito.rallycopilot.motor.comunidad.nostr.NostrDeGrupo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException

/** Un grupo con su identidad Nostr derivada de la clave del grupo. */
class GrupoNostr(
    val id: String,
    val nostr: NostrDeGrupo,
)

/** Lo que la sincronización por Nostr necesita de la comunidad; en la app lo cubre [FuenteGruposNostrRepositorio]. */
interface FuenteGruposNostr {
    /** Grupos a los que pertenezco (vacío si no se aceptaron las normas: entonces no sale nada del móvil). */
    suspend fun grupos(): List<GrupoNostr>

    /** Paquete `.rcgrupo` (JSON) con todo lo que conozco de [grupoId]. */
    suspend fun exportar(grupoId: String): String

    /** Importa un paquete `.rcgrupo`: descifra, verifica firmas y une sin duplicar. */
    suspend fun importar(paquete: String): ResultadoSync
}

/** [FuenteGruposNostr] sobre [RepositorioComunidad]: sin normas aceptadas no hay grupos. */
class FuenteGruposNostrRepositorio(
    private val repositorio: RepositorioComunidad,
) : FuenteGruposNostr {
    override suspend fun grupos(): List<GrupoNostr> {
        if (!repositorio.estado.first().normasAceptadas) return emptyList()
        return repositorio.grupos.first().map { GrupoNostr(it.id, NostrDeGrupo(it.invitacion.clave)) }
    }

    override suspend fun exportar(grupoId: String): String = repositorio.exportar(grupoId)

    override suspend fun importar(paquete: String): ResultadoSync = repositorio.importar(paquete)
}

/** Programa la sincronización periódica (cada 6 h con red; en la app, WorkManager). Idempotente. */
fun interface ProgramadorSincroNostr {
    fun programar()
}

/**
 * Totales de una sincronización. [publicados]: mensajes distintos que algún relay aceptó; [recibidos]: mensajes nuevos
 * incorporados al grupo; [fallos]: relays que no se pudieron usar más eventos que un relay rechazó o no contestó.
 */
data class ResultadoNostr(
    val publicados: Int,
    val recibidos: Int,
    val fallos: Int,
) {
    operator fun plus(otro: ResultadoNostr) =
        ResultadoNostr(publicados + otro.publicados, recibidos + otro.recibidos, fallos + otro.fallos)
}

/**
 * Sincronización de los grupos por Nostr sin servidor propio (H39). Por cada grupo: publica en todos los relays lo que
 * aún no tienen (los mensajes de `mensaje_grupo`, cada uno en un evento firmado con la identidad Nostr derivada del
 * grupo, ver [NostrDeGrupo]) y descarga lo nuevo desde lo último visto, que entra por el `importar` del repositorio
 * (descifrar + verificar firmas + deduplicar por contenido). Se llama al abrir la app, al cerrar un viaje y cada 6 h
 * ([ProgramadorSincroNostr]). Solo con normas aceptadas y grupos; un relay caído o que rechaza no frena a los demás ni
 * rompe a quien llama. Registra «Diagnostico nostr publicados=N recibidos=M fallos=K», sin datos personales.
 *
 * Los mensajes ya entregados a un relay no se repiten hasta [REPUBLICAR_S] (15 días, la mitad de la vida de un evento):
 * así lo que un relay olvida o caduca lo vuelve a poner algún móvil del grupo, y un miembro nuevo lo encuentra.
 */
@Suppress("LongParameterList") // cada pieza de la sincronización llega inyectada y se sustituye en las pruebas
class SincroNostr(
    private val fuente: FuenteGruposNostr,
    private val relays: FuenteRelays,
    private val cliente: ClienteRelay,
    private val almacen: AlmacenNostr,
    private val programador: ProgramadorSincroNostr,
    private val registro: RegistroDiagnostico,
    private val dispatcher: CoroutineDispatcher,
    private val ahoraS: () -> Long = { System.currentTimeMillis() / MS_POR_S },
) {
    private val cerrojo = Mutex()

    /** Nunca lanza (salvo cancelación): es un accesorio de otros flujos. */
    @Suppress("TooGenericExceptionCaught") // accesorio: ni un fallo inesperado debe romper el cierre del viaje
    suspend fun sincronizar(): ResultadoNostr =
        cerrojo.withLock {
            withContext(dispatcher) {
                try {
                    sincronizarGrupos()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    registro.aviso(ETIQUETA, "Sincronización por Nostr interrumpida: ${e.javaClass.simpleName}")
                    ResultadoNostr(0, 0, 1)
                }
            }
        }

    private suspend fun sincronizarGrupos(): ResultadoNostr {
        val grupos = fuente.grupos()
        if (grupos.isEmpty()) return ResultadoNostr(0, 0, 0)
        programador.programar()
        val urls = relays.urls()
        var total = ResultadoNostr(0, 0, 0)
        for (grupo in grupos) total += sincronizarGrupo(grupo, urls)
        registro.info(
            ETIQUETA,
            "Diagnostico nostr publicados=${total.publicados} recibidos=${total.recibidos} fallos=${total.fallos}",
        )
        return total
    }

    private class SalidaRelay(
        val url: String,
        val eventos: List<EventoNostr>,
        val resultado: Result<ResultadoRelay>,
    )

    private suspend fun sincronizarGrupo(
        grupo: GrupoNostr,
        urls: List<String>,
    ): ResultadoNostr {
        val ahora = ahoraS()
        val textos = PaqueteGrupo.leer(fuente.exportar(grupo.id)).mensajes
        val porD = textos.associateBy { grupo.nostr.etiquetaD(it) }
        // Cada mensaje se firma una sola vez aunque haya que entregarlo a varios relays.
        val pendientes = urls.associateWith { pendientesDe(it, grupo.id, porD.keys, ahora) }
        val firmados =
            pendientes.values
                .flatten()
                .toSet()
                .associateWith { grupo.nostr.evento(porD.getValue(it), ahora) }
        val salidas =
            coroutineScope {
                urls
                    .map { url ->
                        async {
                            val eventos = pendientes.getValue(url).map { firmados.getValue(it) }
                            val desde = almacen.visto(url, grupo.id)?.let { (it - MARGEN_LECTURA_S).coerceAtLeast(0) }
                            val filtros = listOf(grupo.nostr.filtro(desde))
                            val resultado =
                                try {
                                    Result.success(cliente.sincronizar(url, eventos, filtros))
                                } catch (e: IOException) {
                                    Result.failure(e)
                                }
                            SalidaRelay(url, eventos, resultado)
                        }
                    }.awaitAll()
            }
        val nuevosTextos = linkedSetOf<String>()
        val entregados = mutableSetOf<String>()
        var fallos = 0
        for (salida in salidas) {
            val resultado = salida.resultado.getOrNull()
            if (resultado == null) {
                fallos++
                registro.info(
                    ETIQUETA,
                    "Relay sin respuesta: ${salida.resultado.exceptionOrNull()?.javaClass?.simpleName}",
                )
                continue
            }
            fallos += resultado.rechazados
            entregados += anotarEntregados(grupo, salida, resultado, ahora)
            nuevosTextos += procesarRecibidos(grupo, salida, resultado, porD, ahora)
        }
        val recibidos =
            if (nuevosTextos.isEmpty()) 0 else fuente.importar(PaqueteGrupo(grupo.id, nuevosTextos).json()).nuevos
        return ResultadoNostr(entregados.size, recibidos, fallos)
    }

    private fun pendientesDe(
        relay: String,
        grupoId: String,
        etiquetas: Set<String>,
        ahora: Long,
    ): List<String> {
        val hechos = almacen.publicados(relay, grupoId)
        return etiquetas
            .filter { d -> hechos[d]?.let { ahora - it >= REPUBLICAR_S } ?: true }
            .sorted()
            .take(MAX_PUBLICAR)
    }

    /** Anota en el almacén lo que el relay aceptó y devuelve las etiquetas `d` entregadas. */
    private fun anotarEntregados(
        grupo: GrupoNostr,
        salida: SalidaRelay,
        resultado: ResultadoRelay,
        ahora: Long,
    ): Set<String> {
        val aceptadas =
            salida.eventos
                .filter { it.id in resultado.aceptados }
                .mapNotNull { it.etiqueta("d") }
        almacen.marcarPublicados(salida.url, grupo.id, aceptadas.associateWith { ahora })
        return aceptadas.toSet()
    }

    /**
     * Mira lo que el relay entregó. Lo que ya tenemos (misma etiqueta `d`, mismo contenido) solo se anota como
     * entregado a ese relay, sin verificar la firma (es caro y no aporta: no lo vamos a importar). Lo desconocido se
     * verifica entero (id y firma) y, si vale, se devuelve para importar. Guarda hasta dónde se ha leído solo si el
     * relay terminó (`EOSE`), sin pasar de «ahora» para que un relay hostil no pueda adelantar la lectura.
     */
    private fun procesarRecibidos(
        grupo: GrupoNostr,
        salida: SalidaRelay,
        resultado: ResultadoRelay,
        conocidos: Map<String, String>,
        ahora: Long,
    ): List<String> {
        val nuevos = mutableListOf<String>()
        val vistos = mutableMapOf<String, Long>()
        var mayor = 0L
        for (evento in resultado.recibidos) {
            val contenido = grupo.nostr.contenido(evento, ahora, verificarFirma = false)
            val d = evento.etiqueta("d")
            val esConocido = d != null && conocidos[d] == contenido
            if (contenido != null && d != null && aceptable(esConocido, evento)) {
                if (!esConocido) nuevos += contenido
                vistos[d] = evento.createdAt
                mayor = maxOf(mayor, minOf(evento.createdAt, ahora))
            }
        }
        almacen.marcarPublicados(salida.url, grupo.id, vistos)
        if (resultado.completo && mayor > 0) {
            almacen.guardarVisto(salida.url, grupo.id, maxOf(mayor, almacen.visto(salida.url, grupo.id) ?: 0))
        }
        return nuevos
    }

    /** Un evento ya conocido no se vuelve a verificar; uno nuevo solo entra con la firma válida. */
    private fun aceptable(
        esConocido: Boolean,
        evento: EventoNostr,
    ): Boolean = esConocido || evento.valido()

    companion object {
        /** Los mensajes entregados a un relay se vuelven a entregar a los 15 días (los eventos duran 30). */
        const val REPUBLICAR_S = 15L * 24 * 3600

        /** Margen al leer: relojes de los móviles desfasados; lo repetido se descarta por la etiqueta `d`. */
        const val MARGEN_LECTURA_S = 24L * 3600

        /** Tope de mensajes por relay y sincronización: el resto, en la siguiente (no saturar relays con límites). */
        const val MAX_PUBLICAR = 100
        private const val MS_POR_S = 1000L
        private const val ETIQUETA = "SincroNostr"
    }
}
