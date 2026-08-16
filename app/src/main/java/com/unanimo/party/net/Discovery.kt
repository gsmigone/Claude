package com.unanimo.party.net

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import com.unanimo.party.game.Protocol
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class FoundRoom(val name: String, val host: String, val port: Int)

/**
 * Anuncia y encuentra salas en la red WiFi local vía mDNS/NSD.
 * Es una comodidad: si el router bloquea multicast siempre queda el
 * camino manual de escribir la IP del anfitrión.
 */
class Discovery(context: Context) {

    private val nsd = context.applicationContext
        .getSystemService(Context.NSD_SERVICE) as? NsdManager

    private var registration: NsdManager.RegistrationListener? = null
    private var discovery: NsdManager.DiscoveryListener? = null

    private val _rooms = MutableStateFlow<List<FoundRoom>>(emptyList())
    val rooms: StateFlow<List<FoundRoom>> = _rooms

    fun register(roomName: String, port: Int = Protocol.PORT) {
        val manager = nsd ?: return
        unregister()
        val info = NsdServiceInfo().apply {
            serviceName = roomName.take(30).ifBlank { "Unanimo" }
            serviceType = "${Protocol.SERVICE_TYPE}."
            setPort(port)
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onRegistrationFailed(si: NsdServiceInfo?, code: Int) = Unit
            override fun onUnregistrationFailed(si: NsdServiceInfo?, code: Int) = Unit
            override fun onServiceRegistered(si: NsdServiceInfo?) = Unit
            override fun onServiceUnregistered(si: NsdServiceInfo?) = Unit
        }
        registration = listener
        runCatching { manager.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener) }
    }

    fun unregister() {
        val manager = nsd ?: return
        registration?.let { runCatching { manager.unregisterService(it) } }
        registration = null
    }

    fun startDiscovery() {
        val manager = nsd ?: return
        stopDiscovery()
        _rooms.value = emptyList()

        val listener = object : NsdManager.DiscoveryListener {
            override fun onStartDiscoveryFailed(type: String?, code: Int) = Unit
            override fun onStopDiscoveryFailed(type: String?, code: Int) = Unit
            override fun onDiscoveryStarted(type: String?) = Unit
            override fun onDiscoveryStopped(type: String?) = Unit

            override fun onServiceFound(info: NsdServiceInfo) {
                if (!info.serviceType.contains("unanimo")) return
                resolve(manager, info)
            }

            override fun onServiceLost(info: NsdServiceInfo) {
                _rooms.value = _rooms.value.filterNot { it.name == info.serviceName }
            }
        }
        discovery = listener
        runCatching {
            manager.discoverServices(
                "${Protocol.SERVICE_TYPE}.",
                NsdManager.PROTOCOL_DNS_SD,
                listener
            )
        }
    }

    private fun resolve(manager: NsdManager, info: NsdServiceInfo) {
        val listener = object : NsdManager.ResolveListener {
            override fun onResolveFailed(si: NsdServiceInfo?, code: Int) = Unit
            override fun onServiceResolved(si: NsdServiceInfo) {
                val addr = hostAddress(si) ?: return
                val room = FoundRoom(si.serviceName ?: "Sala", addr, si.port)
                _rooms.value = (_rooms.value.filterNot { it.host == room.host } + room)
                    .sortedBy { it.name }
            }
        }
        runCatching { @Suppress("DEPRECATION") manager.resolveService(info, listener) }
    }

    @Suppress("DEPRECATION")
    private fun hostAddress(si: NsdServiceInfo): String? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            si.hostAddresses.firstOrNull { it is java.net.Inet4Address }?.let { return it.hostAddress }
        }
        return si.host?.hostAddress
    }

    fun stopDiscovery() {
        val manager = nsd ?: return
        discovery?.let { runCatching { manager.stopServiceDiscovery(it) } }
        discovery = null
    }

    fun shutdown() {
        unregister()
        stopDiscovery()
    }
}
