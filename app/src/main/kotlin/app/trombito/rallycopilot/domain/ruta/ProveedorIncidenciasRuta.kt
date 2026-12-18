package app.trombito.rallycopilot.domain.ruta

import app.trombito.rallycopilot.motor.alertas.Incidencia

/**
 * Las incidencias de tráfico vigentes (DGT y demás fuentes activas) que se miran al valorar una ruta
 * ([app.trombito.rallycopilot.motor.ruta.PenalizacionIncidencias]). Es una lectura de lo que ya hay en memoria: no
 * descarga nada ni espera.
 */
fun interface ProveedorIncidenciasRuta {
    fun vigentes(): List<Incidencia>
}

/** Sin incidencias: ninguna ruta se penaliza. */
object SinIncidenciasRuta : ProveedorIncidenciasRuta {
    override fun vigentes(): List<Incidencia> = emptyList()
}
