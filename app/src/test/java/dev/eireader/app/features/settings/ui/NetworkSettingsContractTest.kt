package dev.eireader.app.features.settings.ui

import java.io.File
import java.util.Locale
import dev.eireader.app.R
import dev.eireader.app.features.settings.data.ConnectionCapabilities
import dev.eireader.app.features.settings.data.ConnectionKind
import dev.eireader.app.features.settings.data.connectionStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Settings > Network wave N1/N2: local-network status, UA action, reset, live connection and search. */
class NetworkSettingsContractTest {
    private fun source(relative: String): String = sequenceOf(
        File(relative),
        File("app/$relative"),
        File("../$relative"),
    ).first { it.isFile }.readText()

    private fun localizedString(folder: String, key: String): String {
        val xml = source("src/main/res/$folder/strings.xml")
        val raw = Regex(
            """<string\s+name="${Regex.escape(key)}"[^>]*>(.*?)</string>""",
            RegexOption.DOT_MATCHES_ALL,
        ).find(xml)?.groupValues?.get(1) ?: error("missing string $key in $folder")
        return raw
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&amp;", "&")
            .replace("\\'", "'")
            .replace("\\\"", "\"")
    }

    private fun englishString(key: String): String = localizedString("values", key)

    private fun localizedSummary(folder: String, localeTag: String, cloudflareOn: Boolean, ms: Int): String {
        val locale = Locale.forLanguageTag(localeTag)
        val delayText = String.format(
            locale,
            localizedString(folder, "st_network_delay_summary_fmt"),
            downloadDelaySeconds(ms, locale),
        )
        return formatNetworkSummary(
            cloudflareOn = cloudflareOn,
            delayText = delayText,
            cloudflareOnLabel = localizedString(folder, "st_network_summary_on"),
            cloudflareOffLabel = localizedString(folder, "st_network_summary_off"),
            format = localizedString(folder, "st_network_summary_fmt"),
        )
    }

    @Test
    fun `network summary formats compact delay and cloudflare state`() {
        for (ms in listOf(0, 250, 2000, 10000)) {
            val seconds = ms / 1000.0
            val ar = Locale.forLanguageTag("ar")
            val format = if (ms == 250) "%.2f" else "%.0f"
            assertEquals(
                "$ms ms in ar",
                String.format(ar, format, seconds),
                downloadDelaySeconds(ms, ar),
            )
        }
        assertEquals("0", downloadDelaySeconds(0, Locale.US))
        assertEquals("2", downloadDelaySeconds(2000, Locale.US))
        assertEquals("0.25", downloadDelaySeconds(250, Locale.US))
        assertEquals("10", downloadDelaySeconds(10000, Locale.US))
        assertEquals("0,25", downloadDelaySeconds(250, Locale.GERMAN))
        assertEquals("0.75", downloadDelaySeconds(750, Locale.US))

        val expectedEnglish = mapOf(
            0 to "Cloudflare bypass on · 0 s delay",
            250 to "Cloudflare bypass on · 0.25 s delay",
            2000 to "Cloudflare bypass on · 2 s delay",
            10000 to "Cloudflare bypass on · 10 s delay",
        )
        for ((ms, expected) in expectedEnglish) {
            val actual = localizedSummary("values", "en", cloudflareOn = true, ms = ms)
            assertEquals(expected, actual)
            assertTrue("summary must say bypass: $actual", actual.contains("bypass"))
        }

        for ((localeTag, folder) in listOf("ar" to "values-ar", "tr" to "values-tr")) {
            val locale = Locale.forLanguageTag(localeTag)
            val onLabel = localizedString(folder, "st_network_summary_on")
            val offLabel = localizedString(folder, "st_network_summary_off")
            val summaryFormat = localizedString(folder, "st_network_summary_fmt")
            for (ms in listOf(0, 250, 2000, 10000)) {
                val delayText = String.format(
                    locale,
                    localizedString(folder, "st_network_delay_summary_fmt"),
                    downloadDelaySeconds(ms, locale),
                )
                val actualOn = localizedSummary(folder, localeTag, cloudflareOn = true, ms = ms)
                val actualOff = localizedSummary(folder, localeTag, cloudflareOn = false, ms = ms)
                assertEquals(
                    "$localeTag $ms ms on",
                    String.format(Locale.ROOT, summaryFormat, onLabel, delayText),
                    actualOn,
                )
                assertEquals(
                    "$localeTag $ms ms off",
                    String.format(Locale.ROOT, summaryFormat, offLabel, delayText),
                    actualOff,
                )
                assertTrue(actualOn.contains(delayText))
                assertTrue(actualOff.contains(delayText))
            }
        }
    }

    @Test
    fun `local network row uses neutral title and manage action`() {
        val network = source(
            "src/main/java/dev/eireader/app/features/settings/ui/NetworkDataSettingsScreens.kt",
        ).substringBefore("fun DataSettingsScreen")
        assertTrue(network.contains("Build.VERSION.SDK_INT >= LocalNetworkAccess.RequiredApi"))
        assertFalse(network.contains("Build.VERSION.SDK_INT >= LocalNetworkAccess.RequiredApi && !localNetwork.granted"))
        assertTrue(network.contains("R.string.st_net_local_network_title"))
        assertFalse(network.contains("title = stringResource(R.string.st_tr_local_network_allow)"))
        assertTrue(network.contains("R.string.st_net_local_network_allowed"))
        assertTrue(network.contains("R.string.st_net_local_network_manage"))
        assertTrue(network.contains("localNetwork.manage"))
        assertTrue(network.contains("localNetwork.request"))
        assertFalse(
            "st_net_local_network_manage repeats the allowed value",
            englishString("st_net_local_network_manage")
                .startsWith(englishString("st_net_local_network_allowed")),
        )
        val permission = source(
            "src/main/java/dev/eireader/app/features/settings/ui/LocalNetworkPermission.kt",
        )
        assertTrue(permission.contains("val manage: () -> Unit"))
        assertTrue(permission.contains("manage = { openAppSettings(context) }"))
        assertTrue(permission.contains("onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }"))
        assertTrue(permission.contains("rememberSaveable"))
        assertTrue(permission.contains("shouldOpenAppSettingsOnRequest"))
    }

    @Test
    fun `user agent action and error share the core validator`() {
        val network = source(
            "src/main/java/dev/eireader/app/features/settings/ui/NetworkDataSettingsScreens.kt",
        )
        assertTrue(network.contains("import dev.eireader.core.network.isValidScraperUserAgent"))
        assertTrue(network.contains("if (isValidScraperUserAgent(s.userAgent))"))
        assertTrue(network.contains("if (s.userAgent.isNotBlank())"))
        assertTrue(network.contains("R.string.st_network_ua_invalid"))
        assertTrue(network.contains("R.string.st_network_ua_tip"))
        assertTrue(network.contains("R.string.st_network_ua_use_default"))
        assertTrue(network.contains("onClick = { s.userAgent = \"\" }"))
        assertTrue(network.contains("EiCompactButton("))
    }

    @Test
    fun `download delay slider resets and network has its own reset sheet`() {
        val network = source(
            "src/main/java/dev/eireader/app/features/settings/ui/NetworkDataSettingsScreens.kt",
        ).substringBefore("fun DataSettingsScreen")
        assertTrue(network.contains("s.downloadDelayMs != 2000"))
        assertTrue(network.contains("resetDescription = stringResource(R.string.st_network_delay_reset)"))
        assertTrue(network.contains("R.string.st_reset_network_row"))
        assertTrue(network.contains("R.string.st_reset_network_title"))
        assertTrue(network.contains("R.string.st_reset_network_desc"))
        assertTrue(network.contains("AppSettings.resetNetworkDefaults()"))
        assertFalse(network.contains("st_reset_confirm_title"))
        assertFalse(network.contains("st_reset_confirm_desc"))
        assertTrue(network.contains("AppBottomSheet("))
    }

    @Test
    fun `settings search finds network through the shared search field list`() {
        val screen = source("src/main/java/dev/eireader/app/features/settings/ui/SettingsScreen.kt")
        assertTrue(screen.contains("networkSearchFields { str(it) } + networkSummary"))

        val rNames = R.string::class.java.fields.associate { it.getInt(null) to it.name }
        val cache = mutableMapOf<Int, String>()
        val fields = networkSearchFields { id ->
            cache.getOrPut(id) { englishString(rNames[id] ?: error("unknown R.string id $id")) }
        }
        val summary = localizedSummary("values", "en", cloudflareOn = true, ms = 2000)
        val searchable = (fields + summary).toTypedArray()
        val en = Locale.ENGLISH
        for (query in listOf(
            "cover",
            "cover backfill",
            "local network",
            "LAN",
            "battery optimization",
            "network settings",
            "reset network",
            "reset",
            "allowed",
            "use default",
            "cloudflare",
            "bypass",
            "connection",
            "offline",
            "metered",
            "download preferences",
            "library updates",
        )) {
            assertTrue("query '$query' did not match Network", settingsSearchMatches(query, en, *searchable))
        }
        assertFalse(settingsSearchMatches("theme scale", en, *searchable))
    }

    @Test
    fun `connection mapper covers metered validated vpn and offline`() {
        val offline = connectionStatus(ConnectionCapabilities(validated = true))
        assertEquals(ConnectionKind.Offline, offline.kind)
        assertFalse(offline.connected)

        val wifi = connectionStatus(
            ConnectionCapabilities(wifi = true, internet = true, notMetered = true, validated = true),
        )
        assertEquals(ConnectionKind.Wifi, wifi.kind)
        assertFalse(wifi.metered)
        assertTrue(wifi.validated)

        val cellular = connectionStatus(ConnectionCapabilities(cellular = true, internet = true))
        assertEquals(ConnectionKind.Cellular, cellular.kind)
        assertTrue(cellular.metered)
        assertFalse(cellular.validated)

        val vpn = connectionStatus(
            ConnectionCapabilities(vpn = true, internet = true),
            ConnectionCapabilities(wifi = true, internet = true, notMetered = true, validated = true),
        )
        assertEquals(ConnectionKind.Vpn, vpn.kind)
        assertFalse(vpn.metered)
        assertTrue(vpn.validated)
    }

    @Test
    fun `connection card shows live status through pure mapper and observer`() {
        val network = source(
            "src/main/java/dev/eireader/app/features/settings/ui/NetworkDataSettingsScreens.kt",
        ).substringBefore("fun DataSettingsScreen")
        assertTrue(network.contains("fun NetworkSettingsScreen("))
        assertTrue(network.contains("val connection = rememberConnectionStatus()"))
        assertTrue(network.contains("item(key = \"connection\")"))
        assertTrue(network.contains("R.string.st_network_connection"))
        assertTrue(network.contains("R.string.st_network_connection_desc"))
        assertTrue(network.contains("R.string.st_network_connection_status"))
        assertTrue(network.contains("SettingsInfoRow("))
        for (key in listOf(
            "offline",
            "wifi",
            "cellular",
            "ethernet",
            "vpn",
            "other",
            "metered",
            "unmetered",
            "validated",
            "unvalidated",
        )) {
            assertTrue("missing connection label $key", network.contains("R.string.st_network_connection_$key"))
        }

        val observer = source(
            "src/main/java/dev/eireader/app/features/settings/ui/ConnectionStatusObserver.kt",
        )
        assertTrue(observer.contains("LocalContext.current"))
        assertTrue(observer.contains("DisposableEffect(context)"))
        assertTrue(observer.contains("registerDefaultNetworkCallback"))
        assertTrue(observer.contains("unregisterNetworkCallback"))
        assertTrue(observer.contains("onDispose {"))
        assertTrue(observer.contains("override fun onAvailable("))
        assertTrue(observer.contains("override fun onLost("))
        assertTrue(observer.contains("override fun onCapabilitiesChanged("))
        assertTrue(observer.contains("activeNetwork"))
        assertTrue(observer.contains("getNetworkCapabilities"))
        assertTrue(observer.contains("readConnectionStatus(context, active, fallback = status)"))

        val data = source(
            "src/main/java/dev/eireader/app/features/settings/data/NetworkStatus.kt",
        )
        assertFalse("pure mapper must stay free of Android APIs", data.contains("import android"))
    }

    @Test
    fun `download limits summary links to downloads and updates without duplicating switches`() {
        val network = source(
            "src/main/java/dev/eireader/app/features/settings/ui/NetworkDataSettingsScreens.kt",
        ).substringBefore("fun DataSettingsScreen")
        assertTrue(network.contains("onOpenDownloads: () -> Unit = {}"))
        assertTrue(network.contains("onOpenUpdates: () -> Unit = {}"))
        assertTrue(network.contains("item(key = \"limits\")"))
        assertTrue(network.contains("R.string.dl_prefs_title"))
        assertTrue(network.contains("R.string.st_updates_library"))
        assertTrue(network.contains("NetworkConstraints("))
        assertTrue(network.contains("wifiOnly = s.downloadWifiOnly"))
        assertTrue(network.contains("chargingOnly = s.downloadChargingOnly"))
        assertTrue(network.contains("wifiOnly = s.updateWifiOnly"))
        assertTrue(network.contains("chargingOnly = s.updateWhileCharging"))
        assertTrue(network.contains("R.string.dl_prefs_wifi_only"))
        assertTrue(network.contains("R.string.dl_prefs_charging_only"))
        assertTrue(network.contains("R.string.st_updates_wifi_only"))
        assertTrue(network.contains("R.string.st_updates_charging"))
        assertTrue(network.contains("R.string.st_network_limits"))
        assertTrue(network.contains("R.string.st_network_limits_desc"))
        assertTrue(network.contains("R.string.st_network_limits_any"))
        assertTrue(network.contains("onClick = onOpenDownloads"))
        assertTrue(network.contains("onClick = onOpenUpdates"))
        assertFalse(network.contains("s.downloadWifiOnly = it"))
        assertFalse(network.contains("s.downloadChargingOnly = it"))
        assertFalse(network.contains("s.updateWifiOnly = it"))
        assertFalse(network.contains("s.updateWhileCharging = it"))

        val shell = source("src/main/java/dev/eireader/app/shell/EiShell.kt")
        assertTrue(
            shell.contains("onOpenDownloads = { navController.navigate(SettingsRoutes.Downloads) }"),
        )
        assertTrue(
            shell.contains("onOpenUpdates = { navController.navigate(SettingsRoutes.Updates) }"),
        )
    }
}
