package com.unanimo.party.net

import java.net.Inet4Address
import java.net.NetworkInterface

object NetUtils {

    /** IPv4 del teléfono en la red local, para mostrarla y que la tipeen. */
    fun localIpv4(): String? {
        return runCatching {
            NetworkInterface.getNetworkInterfaces().toList()
                .asSequence()
                .filter { runCatching { it.isUp && !it.isLoopback }.getOrDefault(false) }
                .sortedBy { if (it.name.startsWith("wlan")) 0 else 1 }
                .flatMap { it.inetAddresses.toList().asSequence() }
                .filterIsInstance<Inet4Address>()
                .firstOrNull { !it.isLoopbackAddress && it.isSiteLocalAddress }
                ?.hostAddress
        }.getOrNull()
    }

    fun isProbablyIp(text: String): Boolean =
        Regex("^\\d{1,3}(\\.\\d{1,3}){3}$").matches(text.trim())
}
