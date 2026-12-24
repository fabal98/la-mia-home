package app.tvhome

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Handler
import android.os.Looper

/** Tells whether a VPN is connected, whichever app it comes from. */
class Vpn(c: Context, private val changed: (Boolean) -> Unit) {
    private val service = c.getSystemService(ConnectivityManager::class.java)
    private val up = HashSet<Network>()
    private var on = false
    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(n: Network) { up.add(n); tell(true) }
        override fun onLost(n: Network) { up.remove(n); tell(up.isNotEmpty()) }
    }

    private fun tell(now: Boolean) { if (now != on) { on = now; changed(now) } }

    fun watch() {
        up.clear()
        val vpns = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_VPN).removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_TRUSTED).build()
        try { service.registerNetworkCallback(vpns, callback, Handler(Looper.getMainLooper())) } catch (e: Exception) { return }
        // The callback only speaks when there is one: notice a VPN that ended while we were away.
        val active = service.activeNetwork?.let(service::getNetworkCapabilities)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        if (!active) Handler(Looper.getMainLooper()).postDelayed({ if (up.isEmpty()) tell(false) }, 600)
    }

    fun unwatch() { try { service.unregisterNetworkCallback(callback) } catch (e: Exception) { } }
}

/** The VPN apps for TVs that the home screen can open. */
object VpnApps {
    val ALL = linkedMapOf("com.nordvpn.android" to "NordVPN", "com.surfshark.vpnclient.android" to "Surfshark", "com.expressvpn.vpn" to "ExpressVPN", "ch.protonvpn.android" to "Proton VPN",
        "de.mobileconcepts.cyberghost" to "CyberGhost", "com.privateinternetaccess.android" to "Private Internet Access", "net.mullvad.mullvadvpn" to "Mullvad VPN", "com.ixolit.ipvanish" to "IPVanish", "com.windscribe.vpn" to "Windscribe")
    const val NONE = "none"

    /** The one that was chosen, else the first that is installed; null for nobody's. chosen is empty for "by itself". */
    fun pick(chosen: String, installed: (String) -> Boolean): Pair<String, String>? = when (chosen) {
        NONE -> null
        "" -> ALL.entries.firstOrNull { installed(it.key) }?.toPair()
        else -> ALL[chosen]?.let { chosen to it }
    }
}
