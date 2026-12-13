package app.trombito.rallycopilot.ui.mapa

import app.trombito.rallycopilot.domain.comunidad.MiembroEnCelda
import app.trombito.rallycopilot.domain.comunidad.MiembrosEnCelda
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.tramos.Charla
import app.trombito.rallycopilot.motor.tramos.CharlaFantasma
import app.trombito.rallycopilot.motor.tramos.EstimadorMarcha
import app.trombito.rallycopilot.motor.tramos.HistorialFrases
import app.trombito.rallycopilot.motor.tramos.SituacionCharla

/** El fantasma de un amigo «sale» (habla de la salida) si aparece en los primeros metros de la celda. */
internal const val DISTANCIA_SALIDA_M = 300.0

/** Tras retirarse un bocadillo, los miembros del grupo esperan esto antes de hablar (el mapa respira un momento). */
private const val RESPIRO_MS = 3_000L

private const val NS_POR_MS = 1_000_000L

/** El [texto] con la firma de quien lo dice: «¡Te espero en la meta! —Pep»; sin nombre, tal cual. */
internal fun conFirma(
    texto: String,
    nombre: String?,
): String = if (nombre.isNullOrBlank()) texto else "$texto —$nombre"

/** Lo que dice un miembro del grupo: de quién es ([autor], [nombre] y [color] de su flecha) y su [charla]. */
data class DichoDeMiembro(
    val autor: String,
    val nombre: String,
    val color: Int,
    val charla: Charla,
) {
    /** El texto del bocadillo, firmado con el nombre del miembro. */
    val texto: String get() = conFirma(charla.texto, nombre)
}

/**
 * La charla de los miembros del grupo con pasada en la celda en curso (el líder o el rival fijado lleva la suya aparte,
 * con su propio reloj, en [CharlaFantasmasViewModel]). Cada miembro tiene su [CharlaFantasma], con las frases de los
 * amigos y un historial común (dos amigos no dicen lo mismo seguidos). Nunca hablan dos a la vez: [hablar] devuelve
 * como mucho un [DichoDeMiembro] y, con [silencio], ninguno. Al no traer los miembros un reloj propio, el tiempo de la
 * celda se cuenta con el [reloj] (milisegundos monótonos) desde que se la ve por primera vez.
 */
class CharlaMiembros(
    private val reloj: () -> Long = { System.nanoTime() / NS_POR_MS },
    private val nuevoMotor: (HistorialFrases) -> CharlaFantasma = { CharlaFantasma(historial = it) },
) {
    private class Miembro(
        val motor: CharlaFantasma,
    ) {
        val estimador = EstimadorMarcha()
        var previa: SituacionCharla? = null
        var habloEnMs: Long = Long.MIN_VALUE
    }

    private val historial = HistorialFrases()
    private val miembros = LinkedHashMap<String, Miembro>()
    private val posiciones = HashMap<String, PuntoGeo>()
    private var celda: String? = null
    private var inicioCeldaMs = 0L
    private var libreDesdeMs = Long.MIN_VALUE

    /** Dónde se vio por última vez a cada miembro (por autor): ahí se ancla su bocadillo si ya no está en el mapa. */
    val anclas: Map<String, PuntoGeo> get() = posiciones

    /** Avisa de que un bocadillo se acaba de retirar: durante unos segundos nadie del grupo habla. */
    fun alRetirarseBocadillo() {
        libreDesdeMs = reloj() + RESPIRO_MS
    }

    /** Si aún dura el respiro tras el último bocadillo. */
    fun hayRespiro(): Boolean = reloj() < libreDesdeMs

    /** Olvida a todos los miembros (se acaba la celda o la conducción). */
    fun olvidar() {
        miembros.clear()
        posiciones.clear()
        celda = null
    }

    /**
     * Pone al día a los miembros de [grupo] (sin el [lider], que habla por su cuenta) y devuelve lo que dice uno de
     * ellos si le toca. Con [silencio] (ya hay un bocadillo en el mapa) nadie habla, pero todos siguen al día.
     */
    fun hablar(
        grupo: MiembrosEnCelda?,
        lider: String?,
        silencio: Boolean,
    ): DichoDeMiembro? {
        val activos = alinear(grupo, lider)
        val ahora = reloj() - inicioCeldaMs
        var dicho: DichoDeMiembro? = null
        for ((autor, miembro) in activos) {
            val comentario = comentar(autor, miembro, checkNotNull(grupo), ahora, silencio || dicho != null)
            if (dicho == null) dicho = comentario
        }
        return dicho
    }

    /** Cambia de celda si hace falta, olvida a los que ya no están y ordena a los vigentes: el más callado primero. */
    private fun alinear(
        grupo: MiembrosEnCelda?,
        lider: String?,
    ): List<Pair<String, MiembroEnCelda>> {
        if (grupo?.celdaId != celda) {
            olvidar()
            celda = grupo?.celdaId
            inicioCeldaMs = reloj()
        }
        val vigentes =
            grupo?.miembros.orEmpty().mapNotNull { m ->
                m.fantasma.amigo
                    ?.autor
                    ?.takeIf { it != lider }
                    ?.let { it to m }
            }
        val autores = vigentes.mapTo(HashSet()) { it.first }
        miembros.keys.retainAll(autores)
        posiciones.keys.retainAll(autores)
        return vigentes.sortedBy { miembros[it.first]?.habloEnMs ?: Long.MIN_VALUE }
    }

    private fun comentar(
        autor: String,
        miembro: MiembroEnCelda,
        grupo: MiembrosEnCelda,
        tiempoMs: Long,
        silencio: Boolean,
    ): DichoDeMiembro? {
        val amigo = miembro.fantasma.amigo ?: return null
        posiciones[autor] = miembro.fantasma.posicion.punto
        val nuevo = autor !in miembros
        val estado = miembros.getOrPut(autor) { Miembro(nuevoMotor(historial)) }
        val actual = situacionDe(grupo, miembro, tiempoMs, estado.estimador)
        var previa = estado.previa
        if (nuevo && grupo.distanciaM < DISTANCIA_SALIDA_M) {
            // La celda acaba de empezar: «lista» y luego «en marcha», para que el miembro salude en la salida.
            previa = actual.copy(enMarcha = false)
            estado.motor.decidir(null, previa)
        }
        val dicha = estado.motor.decidir(previa, actual, silencio)
        estado.previa = actual
        if (dicha != null) estado.habloEnMs = tiempoMs
        return dicha?.let { DichoDeMiembro(autor, amigo.nombre, amigo.color, it) }
    }

    private fun situacionDe(
        grupo: MiembrosEnCelda,
        miembro: MiembroEnCelda,
        tiempoMs: Long,
        estimador: EstimadorMarcha,
    ): SituacionCharla {
        val posicion = miembro.fantasma.posicion
        return SituacionCharla(
            clave = grupo.celdaId,
            enMarcha = true,
            tiempoMs = tiempoMs,
            recorridoM = grupo.distanciaM,
            hayRecord = false,
            hayMedia = false,
            deltaRecordMs = null,
            deltaMediaMs = null,
            hayAmigo = true,
            deltaAmigoMs = miembro.deltaMs,
            marchaAmigo = estimador.anotar(tiempoMs, posicion.distanciaM, posicion.rumboGrados),
        )
    }
}
