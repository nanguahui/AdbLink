package dev.adbp.console.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.NetworkInterface

data class NetAddress(
    val iface: String,
    val ip: String,
    val kind: String,
    val label: String,
) {
    /** adb connect 用的主机部分；IPv6 要加方括号。 */
    val host: String get() = if (ip.contains(':')) "[$ip]" else ip

    fun connectCommand(port: Int): String = "adb connect $host:$port"
}

object NetInfo {
    private val kindOrder = listOf("wifi", "cellular", "vpn", "usb", "hotspot", "other", "loopback")

    fun addresses(context: Context): List<NetAddress> {
        val vpnIfaces = mutableSetOf<String>()
        val wifiIfaces = mutableSetOf<String>()
        val cellIfaces = mutableSetOf<String>()
        val ethIfaces = mutableSetOf<String>()

        try {
            val cm = context.getSystemService(ConnectivityManager::class.java)
            for (network in cm.allNetworks) {
                val caps = cm.getNetworkCapabilities(network) ?: continue
                val iface = cm.getLinkProperties(network)?.interfaceName ?: continue
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) vpnIfaces += iface
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) wifiIfaces += iface
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) cellIfaces += iface
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) ethIfaces += iface
            }
        } catch (_: Exception) {
            // 拿不到就退回按网卡名判断
        }

        val result = mutableListOf<NetAddress>()
        try {
            val ifaces = NetworkInterface.getNetworkInterfaces() ?: return listOf(loopback())
            for (nif in ifaces) {
                val name = nif.name ?: continue
                if (name == "lo") continue
                if (!nif.isUp) continue
                val kind = when {
                    vpnIfaces.contains(name) ||
                        name.matches(Regex("^(tun|tap|tailscale|wg|ppp)\\d*.*")) -> "vpn"
                    wifiIfaces.contains(name) ||
                        name.matches(Regex("^(wlan|swlan|wifi)\\d*$")) -> "wifi"
                    cellIfaces.contains(name) ||
                        name.matches(Regex("^(rmnet|ccmni|pdp|wwan|clat)\\d*.*")) -> "cellular"
                    ethIfaces.contains(name) ||
                        name.matches(Regex("^(eth|usb|rndis|ncm)\\d*$")) -> "usb"
                    name.matches(Regex("^(ap|softap)\\d*$")) -> "hotspot"
                    else -> "other"
                }
                // 只展示对连接有意义的网络；OEM 的虚拟网关（如 vgate0）等杂项不展示
                if (kind == "other") continue
                val label = when (kind) {
                    "wifi" -> "Wi-Fi"
                    "cellular" -> "移动网络"
                    "vpn" -> "VPN"
                    "usb" -> "USB/有线"
                    "hotspot" -> "热点"
                    else -> "其他"
                }
                for (addr in nif.inetAddresses.toList()) {
                    if (addr.isLoopbackAddress || addr.isLinkLocalAddress || addr.isMulticastAddress) continue
                    if (addr is Inet4Address && addr.hostAddress == "0.0.0.0") continue
                    if (addr is Inet6Address && addr.isAnyLocalAddress) continue
                    val ip = (addr.hostAddress ?: continue).substringBefore('%')
                    result += NetAddress(iface = name, ip = ip, kind = kind, label = label)
                }
            }
        } catch (_: Exception) {
            // 出错时仍然给本机回环地址
        }

        val sorted = result.distinctBy { it.ip }.sortedWith(
            compareBy<NetAddress> { kindOrder.indexOf(it.kind).let { i -> if (i < 0) 99 else i } }
                .thenBy { if (it.ip.contains(':')) 1 else 0 }
                .thenBy { it.iface }
                .thenBy { it.ip }
        )
        return sorted + loopback()
    }

    /**
     * 页面展示用的地址列表：
     * - 默认每个网卡有 IPv4 就只显示 IPv4，没有 IPv4 时只显示一个 IPv6；
     * - showIpv6=true 时全部显示；
     * - 本机回环放在最后。
     */
    fun visibleAddresses(all: List<NetAddress>, showIpv6: Boolean): List<NetAddress> {
        val out = mutableListOf<NetAddress>()
        val groups = all.filter { it.kind != "loopback" }.groupBy { it.iface to it.kind }
        for ((_, list) in groups) {
            val v4 = list.filter { !it.ip.contains(':') }
            val v6 = list.filter { it.ip.contains(':') }
            when {
                showIpv6 -> out += v4 + v6
                v4.isNotEmpty() -> out += v4
                v6.isNotEmpty() -> out += v6.first()
            }
        }
        all.firstOrNull { it.kind == "loopback" }?.let { out += it }
        return out.sortedWith(
            compareBy<NetAddress> { kindOrder.indexOf(it.kind).let { i -> if (i < 0) 99 else i } }
                .thenBy { if (it.ip.contains(':')) 1 else 0 }
                .thenBy { it.iface }
                .thenBy { it.ip }
        )
    }

    /** IPv6 展示用缩写：中间省略，仅用于界面显示；复制命令仍用完整地址。 */
    fun shortIpv6(ip: String): String {
        if (!ip.contains(':')) return ip
        val parts = ip.split(':').filter { it.isNotEmpty() }
        if (parts.size <= 5) return ip
        return parts.take(2).joinToString(":") + ":…:" + parts.takeLast(2).joinToString(":")
    }

    private fun loopback() = NetAddress(
        iface = "lo",
        ip = "127.0.0.1",
        kind = "loopback",
        label = "本机",
    )
}
