package app.trombito.rallycopilot.motor.rejilla

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.ruta.Polyline6

/** Celdas leídas y número de líneas descartadas por estar malformadas o repetidas. */
data class ResultadoRejilla(
    val celdas: List<CeldaRejilla>,
    val descartadas: Int,
)

/**
 * Lee el TSV de la rejilla de tramos compartidos (`rejilla-mallorca.tsv.gz`, formato v1) sin tocar disco: recibe las
 * líneas ya descomprimidas. Primera línea `#rejilla-mallorca v1`; después, por línea y separados por tabulador: `id`,
 * `ref`, `sentido` (`c` o `d`), `nombre`, `pkDesde`, `pkHasta` (vacíos si no hay), `longitudM`, `huella` y la traza
 * como polyline de 6 decimales. Una línea malformada (campos de más o de menos, sentido desconocido, número ilegible,
 * traza que no decodifica o con menos de dos puntos distintos, id repetido) se salta y se cuenta; una cabecera
 * distinta es un error de todo el archivo.
 */
object LectorRejilla {
    /** Cabecera de los datos publicados hasta H42 (`rejilla-mallorca.tsv.gz`). */
    const val CABECERA = "#rejilla-mallorca v1"

    /** Cabecera de cualquier región: `#rejilla-<región> v1`. */
    private val CABECERA_REGION = Regex("^#rejilla-[a-z0-9-]+ v1$")
    private const val CAMPOS = 9
    private const val COL_ID = 0
    private const val COL_REF = 1
    private const val COL_SENTIDO = 2
    private const val COL_NOMBRE = 3
    private const val COL_PK_DESDE = 4
    private const val COL_PK_HASTA = 5
    private const val COL_LONGITUD = 6
    private const val COL_HUELLA = 7
    private const val COL_TRAZA = 8

    /** @throws IllegalArgumentException si falta la cabecera `#rejilla-mallorca v1` o es de otra versión. */
    fun leer(lineas: Sequence<String>): ResultadoRejilla {
        val iterador = lineas.iterator()
        val primera = if (iterador.hasNext()) iterador.next().trimStart('﻿').trimEnd() else null
        require(primera != null && CABECERA_REGION.matches(primera)) {
            "Cabecera de la rejilla no válida: se esperaba «$CABECERA» y llegó «$primera»"
        }
        val celdas = LinkedHashMap<String, CeldaRejilla>()
        var descartadas = 0
        for (linea in iterador) {
            if (linea.isBlank()) continue
            val celda = analizar(linea.trimEnd('\r', '\n'))
            if (celda == null || celdas.containsKey(celda.id)) descartadas++ else celdas[celda.id] = celda
        }
        return ResultadoRejilla(celdas.values.toList(), descartadas)
    }

    private fun analizar(linea: String): CeldaRejilla? {
        val c = linea.split('\t')
        if (c.size != CAMPOS) return null
        val sentido = SentidoCelda.deCodigo(c[COL_SENTIDO].trim())
        val longitud = c[COL_LONGITUD].trim().toDoubleOrNull()
        val pkLegibles = pkLegible(c[COL_PK_DESDE]) && pkLegible(c[COL_PK_HASTA])
        val traza = trazaDe(c[COL_TRAZA])
        return if (sentido == null || longitud == null || !pkLegibles || traza == null) {
            null
        } else {
            crear(c, sentido, longitud, traza)
        }
    }

    private fun crear(
        c: List<String>,
        sentido: SentidoCelda,
        longitud: Double,
        traza: List<PuntoGeo>,
    ): CeldaRejilla? =
        try {
            CeldaRejilla(
                id = c[COL_ID].trim(),
                ref = c[COL_REF].trim(),
                sentido = sentido,
                nombre = c[COL_NOMBRE].trim().ifEmpty { null },
                pkDesde = pk(c[COL_PK_DESDE]),
                pkHasta = pk(c[COL_PK_HASTA]),
                longitudM = longitud,
                huella = c[COL_HUELLA].trim().also { require(it.isNotEmpty()) { "Celda sin huella" } },
                traza = traza,
            )
        } catch (e: IllegalArgumentException) {
            // id vacío, sin huella, longitud no positiva…
            null
        }

    /** La traza decodificada, o null si la polyline no decodifica o no tiene dos puntos distintos. */
    private fun trazaDe(texto: String): List<PuntoGeo>? =
        try {
            Polyline6.decodificar(texto.trim()).takeIf { it.distinct().size >= 2 }
        } catch (e: IllegalArgumentException) {
            // polyline truncada, carácter inválido o coordenada fuera de rango
            null
        }

    /** Un pk es legible si está vacío (no hay hitos) o es un número finito. */
    private fun pkLegible(texto: String): Boolean = texto.isBlank() || pk(texto) != null

    private fun pk(texto: String): Double? = texto.trim().toDoubleOrNull()?.takeIf { it.isFinite() }
}
