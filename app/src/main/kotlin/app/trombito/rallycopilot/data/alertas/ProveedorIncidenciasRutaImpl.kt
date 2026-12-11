package app.trombito.rallycopilot.data.alertas

import app.trombito.rallycopilot.domain.alertas.RepositorioIncidencias
import app.trombito.rallycopilot.domain.ruta.ProveedorIncidenciasRuta
import app.trombito.rallycopilot.motor.alertas.Incidencia
import javax.inject.Inject

/** Las incidencias que el [RepositorioIncidencias] tiene ahora en memoria (la última copia buena de cada fuente). */
class ProveedorIncidenciasRutaImpl
    @Inject
    constructor(
        private val repositorio: RepositorioIncidencias,
    ) : ProveedorIncidenciasRuta {
        override fun vigentes(): List<Incidencia> = repositorio.incidencias.value.incidencias
    }
