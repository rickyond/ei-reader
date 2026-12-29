package dev.eireader.app.features.settings.ui

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import dev.eireader.app.features.settings.data.ConnectionCapabilities
import dev.eireader.app.features.settings.data.ConnectionKind
import dev.eireader.app.features.settings.data.ConnectionStatus
import dev.eireader.app.features.settings.data.connectionStatus
import dev.eireader.app.features.settings.data.selectUnderlyingCapabilities

// Live status for Settings > Network. Callbacks arrive on the main thread so
// snapshot writes stay on the UI thread; the callback is always unregistered
// when the screen leaves composition.
@Composable
fun rememberConnectionStatus(): ConnectionStatus {
    val context = LocalContext.current
    var status by remember(context) { mutableStateOf(readConnectionStatus(context)) }
    DisposableEffect(context) {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val mainHandler = Handler(Looper.getMainLooper())
        var active: Network? = runCatching { manager?.activeNetwork }.getOrNull()
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                active = network
                // Capabilities can still be null mid-handover; leave the last
                // status in place and let onCapabilitiesChanged fill it in
                // instead of flashing Offline.
                val capabilities = runCatching {
                    manager?.getNetworkCapabilities(network)
                }.getOrNull() ?: return
                status = connectionStatus(
                    capabilities.toConnectionCapabilities(),
                    manager?.let { underlyingCapabilities(it, network) },
                )
            }

            override fun onLost(network: Network) {
                if (network != active) return
                active = runCatching { manager?.activeNetwork }.getOrNull()
                // A replacement network may already be active during handover;
                // read it instead of briefly showing Offline.
                status = if (active == null) {
                    ConnectionStatus(ConnectionKind.Offline)
                } else {
                    readConnectionStatus(context, active, fallback = status)
                }
            }

            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: NetworkCapabilities,
            ) {
                if (network != active) return
                status = connectionStatus(
                    networkCapabilities.toConnectionCapabilities(),
                    manager?.let { underlyingCapabilities(it, network) },
                )
            }
        }
        val registered = manager != null && runCatching {
            manager.registerDefaultNetworkCallback(callback, mainHandler)
        }.isSuccess
        onDispose {
            if (registered) {
                runCatching { manager.unregisterNetworkCallback(callback) }
            }
        }
    }
    return status
}

private fun readConnectionStatus(
    context: Context,
    network: Network? = null,
    fallback: ConnectionStatus = ConnectionStatus(ConnectionKind.Offline),
): ConnectionStatus {
    val manager = context.getSystemService(ConnectivityManager::class.java)
        ?: return fallback
    val target = network ?: runCatching { manager.activeNetwork }.getOrNull()
        ?: return fallback
    val capabilities = runCatching { manager.getNetworkCapabilities(target) }.getOrNull()
        ?: return fallback
    return connectionStatus(
        capabilities.toConnectionCapabilities(),
        underlyingCapabilities(manager, target),
    )
}

private fun underlyingCapabilities(
    manager: ConnectivityManager,
    activeNetwork: Network,
): ConnectionCapabilities? {
    val candidates = runCatching { manager.allNetworks }.getOrNull().orEmpty()
        .filter { it != activeNetwork }
        .mapNotNull { network ->
            runCatching { manager.getNetworkCapabilities(network) }.getOrNull()
                ?.toConnectionCapabilities()
        }
    return selectUnderlyingCapabilities(candidates)
}

private fun NetworkCapabilities.toConnectionCapabilities(): ConnectionCapabilities =
    ConnectionCapabilities(
        wifi = hasTransport(NetworkCapabilities.TRANSPORT_WIFI),
        cellular = hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR),
        ethernet = hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET),
        vpn = hasTransport(NetworkCapabilities.TRANSPORT_VPN),
        internet = hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET),
        notMetered = hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED),
        validated = hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
    )
