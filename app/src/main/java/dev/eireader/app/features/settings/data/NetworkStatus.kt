package dev.eireader.app.features.settings.data

// Live connection state shown on Settings > Network. Pure data so the mapper
// stays JVM-testable; ConnectivityManager plumbing lives in the UI layer.
enum class ConnectionKind { Offline, Wifi, Cellular, Ethernet, Vpn, Other }

data class ConnectionStatus(
    val kind: ConnectionKind,
    val metered: Boolean = false,
    val validated: Boolean = false,
) {
    val connected: Boolean get() = kind != ConnectionKind.Offline
}

// One network's capabilities reduced to flags, so the mapper stays free of
// Android APIs.
data class ConnectionCapabilities(
    val wifi: Boolean = false,
    val cellular: Boolean = false,
    val ethernet: Boolean = false,
    val vpn: Boolean = false,
    val internet: Boolean = false,
    val notMetered: Boolean = false,
    val validated: Boolean = false,
) {
    val connected: Boolean get() = wifi || cellular || ethernet || vpn || internet
}

// VPN wins over the underlying transport so an active tunnel is visible;
// otherwise wired beats Wi-Fi beats cellular. Older Android versions often do
// not copy NOT_METERED/VALIDATED onto VPN capabilities, so a tunnel takes
// either side's flags.
fun connectionStatus(
    capabilities: ConnectionCapabilities,
    underlying: ConnectionCapabilities? = null,
): ConnectionStatus {
    if (!capabilities.connected) return ConnectionStatus(ConnectionKind.Offline)
    val kind = when {
        capabilities.vpn -> ConnectionKind.Vpn
        capabilities.ethernet -> ConnectionKind.Ethernet
        capabilities.wifi -> ConnectionKind.Wifi
        capabilities.cellular -> ConnectionKind.Cellular
        else -> ConnectionKind.Other
    }
    val tunnel = underlying?.takeIf { kind == ConnectionKind.Vpn }
    return ConnectionStatus(
        kind = kind,
        metered = !(capabilities.notMetered || tunnel?.notMetered == true),
        validated = capabilities.validated || tunnel?.validated == true,
    )
}

// Picks the real network under a VPN: a Wi-Fi/cellular/ethernet network with
// INTERNET wins, otherwise any validated non-VPN network. Order does not
// depend on the platform's network list: validated > unmetered > Wi-Fi >
// Ethernet > Cellular, then remaining flags as a total tie-break.
fun selectUnderlyingCapabilities(
    candidates: List<ConnectionCapabilities>,
): ConnectionCapabilities? {
    val nonVpn = candidates.filterNot { it.vpn }
    val connected = nonVpn.filter { it.internet && (it.wifi || it.cellular || it.ethernet) }
    val pool = connected.ifEmpty { nonVpn.filter { it.validated } }
    return pool.sortedWith(
        compareByDescending<ConnectionCapabilities> { it.validated }
            .thenByDescending { it.notMetered }
            .thenBy { transportRank(it) }
            .thenByDescending { it.wifi }
            .thenByDescending { it.ethernet }
            .thenByDescending { it.cellular }
            .thenByDescending { it.internet },
    ).firstOrNull()
}

private fun transportRank(capabilities: ConnectionCapabilities): Int = when {
    capabilities.wifi -> 0
    capabilities.ethernet -> 1
    capabilities.cellular -> 2
    else -> 3
}

// Background download/update limits as flags; the UI maps them to localized
// labels and never receives English copy from here.
data class NetworkConstraints(
    val wifiOnly: Boolean,
    val chargingOnly: Boolean,
) {
    val hasRestrictions: Boolean get() = wifiOnly || chargingOnly
}
