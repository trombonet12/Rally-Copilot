package app.trombito.rallycopilot.data.fuerzas

import app.trombito.rallycopilot.data.recorridos.Recorrido
import app.trombito.rallycopilot.data.recorridos.RepositorioRecorridos
import app.trombito.rallycopilot.domain.diagnostico.RegistroDiagnostico
import kotlinx.coroutines.CancellationException

/**
 * Observa el ciclo de vida de los recorridos sin tocar a quien los graba: delega todo en [base] y, al abrir un
 * recorrido ([empezar]) pide al [seguidor] que empiece a acumular su estilo y, al cerrarlo ([terminar]), guarda el
 * resumen en [estilos]. Si el recorrido se descarta (< 1 km) el estilo se tira. Un fallo al guardar el estilo se
 * anota en el [registro] y no impide cerrar el recorrido.
 */
class RepositorioRecorridosConEstilo(
    private val base: RepositorioRecorridos,
    private val seguidor: SeguidorFuerzas,
    private val estilos: RepositorioEstiloRoom,
    private val registro: RegistroDiagnostico,
) : RepositorioRecorridos by base {
    override suspend fun empezar(destinoNombre: String?): Long =
        base.empezar(destinoNombre).also { seguidor.abrirViaje(it) }

    @Suppress("TooGenericExceptionCaught") // guardar el estilo nunca debe romper el cierre del recorrido
    override suspend fun terminar(id: Long): Recorrido? {
        val recorrido = base.terminar(id)
        val resumen = seguidor.cerrarViaje(id)
        if (recorrido != null && resumen != null) {
            try {
                estilos.guardar(id, resumen)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                registro.error(ETIQUETA, "estilo no guardado recorrido=$id error=${e::class.simpleName}")
            }
        }
        return recorrido
    }

    private companion object {
        const val ETIQUETA = "Estilo"
    }
}
