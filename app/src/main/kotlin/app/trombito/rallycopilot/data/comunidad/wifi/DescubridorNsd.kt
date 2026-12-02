package app.trombito.rallycopilot.data.comunidad.wifi

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import java.net.Inet4Address
import java.net.InetAddress

/**
 * [DescubrimientoWifi] con `NsdManager` (sin Google Play Services): registra y descubre `_rallycopilot._tcp`. El
 * nombre del servicio es `rc-<id opaco de 16 hex>`: nunca seudónimo ni grupo. Mientras está activo tiene el bloqueo
 * multicast de Wi-Fi, que se suelta en [detener]. Las resoluciones se encolan porque, antes de Android 14, el sistema
 * solo admite una a la vez.
 */
class DescubridorNsd(
    private val contexto: Context,
) : DescubrimientoWifi {
    private val cerrojo = Any()
    private var nsd: NsdManager? = null
    private var registro: NsdManager.RegistrationListener? = null
    private var busqueda: NsdManager.DiscoveryListener? = null
    private var bloqueo: WifiManager.MulticastLock? = null
    private var miNombre = ""
    private var escucha: DescubrimientoWifi.Escucha? = null
    private val pendientes = ArrayDeque<NsdServiceInfo>()
    private var resolviendo = false

    override fun iniciar(
        idSesion: String,
        puerto: Int,
        escucha: DescubrimientoWifi.Escucha,
    ) {
        val manager =
            contexto.getSystemService(NsdManager::class.java)
                ?: error("Este móvil no tiene descubrimiento en red local")
        synchronized(cerrojo) {
            detenerLocked()
            this.nsd = manager
            this.escucha = escucha
            miNombre = NOMBRE + idSesion
            bloqueo = tomarBloqueoMulticast()
            val info =
                NsdServiceInfo().apply {
                    serviceName = miNombre
                    serviceType = TIPO
                    port = puerto
                }
            val nuevoRegistro = listenerRegistro(escucha)
            registro = nuevoRegistro
            manager.registerService(info, NsdManager.PROTOCOL_DNS_SD, nuevoRegistro)
            val nuevaBusqueda = listenerBusqueda(escucha)
            busqueda = nuevaBusqueda
            manager.discoverServices(TIPO, NsdManager.PROTOCOL_DNS_SD, nuevaBusqueda)
        }
    }

    override fun detener() {
        synchronized(cerrojo) { detenerLocked() }
    }

    private fun detenerLocked() {
        val manager = nsd
        if (manager != null) {
            registro?.let { quitar { manager.unregisterService(it) } }
            busqueda?.let { quitar { manager.stopServiceDiscovery(it) } }
        }
        registro = null
        busqueda = null
        nsd = null
        escucha = null
        pendientes.clear()
        resolviendo = false
        bloqueo?.takeIf { it.isHeld }?.release()
        bloqueo = null
    }

    /** El sistema lanza `IllegalArgumentException` si el listener ya no estaba registrado: ya está parado. */
    private inline fun quitar(accion: () -> Unit) {
        try {
            accion()
        } catch (_: IllegalArgumentException) {
            // ya parado
        }
    }

    private fun tomarBloqueoMulticast(): WifiManager.MulticastLock? =
        contexto.applicationContext
            .getSystemService(WifiManager::class.java)
            ?.createMulticastLock(BLOQUEO)
            ?.apply {
                setReferenceCounted(false)
                acquire()
            }

    private fun listenerRegistro(escucha: DescubrimientoWifi.Escucha) =
        object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) = Unit

            override fun onRegistrationFailed(
                info: NsdServiceInfo,
                codigo: Int,
            ) = escucha.fallo("No se pudo anunciar el móvil en la red local (código $codigo)")

            override fun onServiceUnregistered(info: NsdServiceInfo) = Unit

            override fun onUnregistrationFailed(
                info: NsdServiceInfo,
                codigo: Int,
            ) = Unit
        }

    private fun listenerBusqueda(escucha: DescubrimientoWifi.Escucha) =
        object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(tipo: String) = Unit

            override fun onStartDiscoveryFailed(
                tipo: String,
                codigo: Int,
            ) = escucha.fallo("No se pudo buscar compañeros en la red local (código $codigo)")

            override fun onStopDiscoveryFailed(
                tipo: String,
                codigo: Int,
            ) = Unit

            override fun onDiscoveryStopped(tipo: String) = Unit

            override fun onServiceFound(info: NsdServiceInfo) {
                if (idDe(info.serviceName) == null || info.serviceName == miNombre) return
                synchronized(cerrojo) {
                    pendientes.addLast(info)
                    siguienteLocked()
                }
            }

            override fun onServiceLost(info: NsdServiceInfo) {
                idDe(info.serviceName)?.let(escucha::perdido)
            }
        }

    /** Lanza la siguiente resolución si no hay otra en marcha. Con [cerrojo] tomado. */
    private fun siguienteLocked() {
        val manager = nsd
        val info = if (manager != null && !resolviendo) pendientes.removeFirstOrNull() else null
        if (manager != null && info != null) resolver(manager, info)
    }

    @Suppress("DEPRECATION") // resolveService(info, listener) es la única opción con minSdk 26
    private fun resolver(
        manager: NsdManager,
        info: NsdServiceInfo,
    ) {
        resolviendo = true
        try {
            manager.resolveService(
                info,
                object : NsdManager.ResolveListener {
                    override fun onResolveFailed(
                        fallido: NsdServiceInfo,
                        codigo: Int,
                    ) = terminarResolucion(null)

                    override fun onServiceResolved(resuelto: NsdServiceInfo) = terminarResolucion(resuelto)
                },
            )
        } catch (_: IllegalArgumentException) {
            resolviendo = false // listener repetido o servicio ya no válido: se pasa al siguiente
        }
    }

    private fun terminarResolucion(resuelto: NsdServiceInfo?) {
        val destino =
            synchronized(cerrojo) {
                resolviendo = false
                escucha.also { siguienteLocked() }
            }
        if (destino == null || resuelto == null) return
        val id = idDe(resuelto.serviceName)
        val host = direccionDe(resuelto)
        if (id != null && host != null && resuelto.port > 0) destino.encontrado(ParWifi(id, host, resuelto.port))
    }

    private companion object {
        const val TIPO = "_rallycopilot._tcp."
        const val NOMBRE = "rc-"
        const val BLOQUEO = "rallycopilot-grupo"
        val ID = Regex("^[0-9a-f]{16}$")

        /** IPv4 si la hay (la IPv6 de enlace local necesitaría ámbito); desde Android 14 hay lista de direcciones. */
        @Suppress("DEPRECATION") // getHost() para Android 8–13
        fun direccionDe(info: NsdServiceInfo): InetAddress? =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                info.hostAddresses.let { lista -> lista.firstOrNull { it is Inet4Address } ?: lista.firstOrNull() }
            } else {
                info.host
            }

        fun idDe(nombre: String): String? =
            nombre.takeIf { it.startsWith(NOMBRE) }?.removePrefix(NOMBRE)?.takeIf { ID.matches(it) }
    }
}
