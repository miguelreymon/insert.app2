package com.example.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.util.Log
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.Locale

data class NetworkIpInfo(
    val name: String,
    val ip: String,
    val type: String
)

object NetworkUtils {
    private const val TAG = "NetworkUtils"

    /**
     * Resolves all usable IPv4 addresses on the device, prioritizing active Wi-Fi and Ethernet LAN interfaces.
     */
    fun getAllIpAddresses(context: Context? = null): List<NetworkIpInfo> {
        val results = mutableListOf<NetworkIpInfo>()
        val seenIps = mutableSetOf<String>()

        // 1. Check ConnectivityManager active network (most accurate on Android TV)
        if (context != null) {
            try {
                val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                val activeNetwork = cm?.activeNetwork
                if (activeNetwork != null) {
                    val caps = cm.getNetworkCapabilities(activeNetwork)
                    val lp = cm.getLinkProperties(activeNetwork)
                    val type = when {
                        caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true -> "Wi-Fi"
                        caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true -> "Ethernet"
                        else -> "Red local"
                    }
                    lp?.linkAddresses?.forEach { linkAddr ->
                        val addr = linkAddr.address
                        if (addr is Inet4Address && !addr.isLoopbackAddress && !addr.isLinkLocalAddress) {
                            val host = addr.hostAddress ?: ""
                            if (host.isNotBlank() && host != "127.0.0.1" && seenIps.add(host)) {
                                val ifaceName = lp.interfaceName ?: "lan"
                                results.add(NetworkIpInfo(name = "$type ($ifaceName)", ip = host, type = type))
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Error checking active network IP", e)
            }

            // 2. WifiManager check for Wi-Fi IP
            try {
                val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                val ipInt = wm?.connectionInfo?.ipAddress ?: 0
                if (ipInt != 0) {
                    val host = String.format(
                        Locale.US,
                        "%d.%d.%d.%d",
                        ipInt and 0xff,
                        (ipInt shr 8) and 0xff,
                        (ipInt shr 16) and 0xff,
                        (ipInt shr 24) and 0xff
                    )
                    if (host != "0.0.0.0" && seenIps.add(host)) {
                        results.add(NetworkIpInfo(name = "Wi-Fi", ip = host, type = "Wi-Fi"))
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Error checking WifiManager IP", e)
            }
        }

        // 3. Scan NetworkInterfaces (safe enumeration without fragile isUp check)
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList() ?: emptyList()
            for (iface in interfaces) {
                val ifaceName = iface.name.lowercase()
                val addresses = try { iface.inetAddresses.toList() } catch (_: Exception) { emptyList() }
                for (addr in addresses) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress && !addr.isLinkLocalAddress) {
                        val host = addr.hostAddress ?: continue
                        if (host.isNotBlank() && host != "127.0.0.1" && seenIps.add(host)) {
                            val type = when {
                                ifaceName.startsWith("wlan") -> "Wi-Fi"
                                ifaceName.startsWith("eth") -> "Ethernet"
                                ifaceName.startsWith("ap") || ifaceName.startsWith("rndis") || ifaceName.startsWith("softap") -> "Punto de acceso"
                                else -> "Red local"
                            }
                            results.add(NetworkIpInfo(name = "$type (${iface.name})", ip = host, type = type))
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error reading network interfaces", e)
        }

        return results
    }

    /**
     * Resolves the primary local IPv4 address of the Android TV.
     * Prioritizes standard home LAN IPs (192.168.x.x, 10.x.x.x, 172.16-31.x.x).
     */
    fun getLocalIpAddress(context: Context? = null): String? {
        val all = getAllIpAddresses(context)
        if (all.isEmpty()) return null

        // 1. Prefer Wi-Fi or Ethernet on typical home networks (192.168.x.x)
        all.firstOrNull { it.ip.startsWith("192.168.") }?.let { return it.ip }

        // 2. Next, 10.x.x.x (excluding emulator 10.0.2.15 if alternatives exist)
        all.firstOrNull { it.ip.startsWith("10.") && !it.ip.startsWith("10.0.2.") }?.let { return it.ip }

        // 3. Next, 172.16..172.31
        all.firstOrNull { isPrivateClassB(it.ip) }?.let { return it.ip }

        // 4. Any Wi-Fi
        all.firstOrNull { it.type == "Wi-Fi" }?.let { return it.ip }

        // 5. Any Ethernet
        all.firstOrNull { it.type == "Ethernet" }?.let { return it.ip }

        // 6. Any detected IP (including 10.0.2.15 in emulator)
        return all.firstOrNull()?.ip
    }

    private fun isPrivateClassB(ip: String): Boolean {
        val parts = ip.split(".")
        if (parts.size == 4 && parts[0] == "172") {
            val second = parts[1].toIntOrNull() ?: 0
            return second in 16..31
        }
        return false
    }

    fun isNetworkConnected(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val network = cm?.activeNetwork ?: return false
            val capabilities = cm.getNetworkCapabilities(network) ?: return false
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) ||
                    capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        } catch (_: Exception) {
            getLocalIpAddress(context) != null
        }
    }
}
