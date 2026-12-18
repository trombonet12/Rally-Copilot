package app.trombito.rallycopilot.motor.notas

import app.trombito.rallycopilot.motor.vias.GrafoVias
import app.trombito.rallycopilot.motor.vias.IndiceVias
import app.trombito.rallycopilot.motor.vias.LectorVias
import app.trombito.rallycopilot.motor.vias.LectorViasNotas
import java.util.zip.GZIPInputStream

/** Recorte real de la Serra de Tramuntana (`src/test/resources/vias/`) cargado una sola vez para todos los tests. */
object FixturesVias {
    val contexto: ContextoVias by lazy {
        val vias = LectorVias.leer(lineas("/vias/vias-serra.tsv.gz")).vias
        ContextoVias(IndiceVias(vias), GrafoVias(vias), LectorViasNotas.leer(lineas("/vias/vias-notas-serra.tsv.gz")))
    }

    /**
     * Recorte real de la Ma-15 hacia Palma (de 3,9 a 4,9 km de `ma-20-via-cintura-tramo.gpx`, con ±200 m de margen), de
     * la release `datos-2026.12.11`: la autovía pasa bajo la rotonda elevada y los pasos superiores. Datos ©
     * OpenStreetMap contributors (ODbL 1.0); alturas MDT05 CC BY 4.0 scne.es.
     */
    val contextoMa15: ContextoVias by lazy {
        val vias = LectorVias.leer(lineas("/vias/vias-ma15.tsv.gz")).vias
        ContextoVias(IndiceVias(vias), GrafoVias(vias), LectorViasNotas.leer(lineas("/vias/vias-notas-ma15.tsv.gz")))
    }

    private fun lineas(recurso: String): Sequence<String> {
        val flujo = checkNotNull(FixturesVias::class.java.getResourceAsStream(recurso)) { "Falta $recurso" }
        return GZIPInputStream(flujo).bufferedReader(Charsets.UTF_8).readLines().asSequence()
    }
}
