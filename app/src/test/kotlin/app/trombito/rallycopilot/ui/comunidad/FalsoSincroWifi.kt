package app.trombito.rallycopilot.ui.comunidad

import app.trombito.rallycopilot.data.comunidad.wifi.EstadoSincroWifi
import app.trombito.rallycopilot.data.comunidad.wifi.SincroWifi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** [SincroWifi] de pruebas: pasa a Buscando al activar, vuelve a Inactivo al desactivar y cuenta las llamadas. */
class FalsoSincroWifi : SincroWifi {
    private val actual = MutableStateFlow<EstadoSincroWifi>(EstadoSincroWifi.Inactivo)
    override val estado: StateFlow<EstadoSincroWifi> = actual

    var activaciones = 0
        private set
    var desactivaciones = 0
        private set

    override fun activar() {
        activaciones++
        actual.value = EstadoSincroWifi.Buscando
    }

    override fun desactivar() {
        desactivaciones++
        actual.value = EstadoSincroWifi.Inactivo
    }

    /** Fuerza un estado (sincronizado, error…) como si lo hubiera dado la red. */
    fun poner(estado: EstadoSincroWifi) {
        actual.value = estado
    }
}
