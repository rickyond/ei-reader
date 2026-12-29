package dev.eireader.app.features.settings.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkStatusTest {
    @Test
    fun `offline ignores capability flags`() {
        val status = connectionStatus(
            ConnectionCapabilities(notMetered = true, validated = true),
        )
        assertEquals(ConnectionKind.Offline, status.kind)
        assertFalse(status.connected)
        assertFalse(status.metered)
        assertFalse(status.validated)
    }

    @Test
    fun `transport priority prefers vpn then ethernet then wifi then cellular`() {
        assertEquals(
            ConnectionKind.Vpn,
            connectionStatus(ConnectionCapabilities(wifi = true, cellular = true, vpn = true)).kind,
        )
        assertEquals(
            ConnectionKind.Ethernet,
            connectionStatus(ConnectionCapabilities(wifi = true, ethernet = true)).kind,
        )
        assertEquals(
            ConnectionKind.Wifi,
            connectionStatus(ConnectionCapabilities(wifi = true, cellular = true)).kind,
        )
        assertEquals(
            ConnectionKind.Cellular,
            connectionStatus(ConnectionCapabilities(cellular = true)).kind,
        )
    }

    @Test
    fun `connected without a known transport is other`() {
        val status = connectionStatus(ConnectionCapabilities(internet = true))
        assertEquals(ConnectionKind.Other, status.kind)
        assertTrue(status.connected)
    }

    @Test
    fun `metered and validated flags carry through when connected`() {
        val metered = connectionStatus(
            ConnectionCapabilities(wifi = true, notMetered = false, validated = false),
        )
        assertEquals(ConnectionKind.Wifi, metered.kind)
        assertTrue(metered.metered)
        assertFalse(metered.validated)

        val unmetered = connectionStatus(
            ConnectionCapabilities(cellular = true, notMetered = true, validated = true),
        )
        assertFalse(unmetered.metered)
        assertTrue(unmetered.validated)
    }

    @Test
    fun `vpn over wifi inherits unmetered and validated flags`() {
        val vpn = ConnectionCapabilities(vpn = true, internet = true)
        val wifi = ConnectionCapabilities(
            wifi = true,
            internet = true,
            notMetered = true,
            validated = true,
        )
        val status = connectionStatus(vpn, underlying = wifi)
        assertEquals(ConnectionKind.Vpn, status.kind)
        assertFalse(status.metered)
        assertTrue(status.validated)
    }

    @Test
    fun `vpn over cellular inherits metered and validated flags`() {
        val vpn = ConnectionCapabilities(vpn = true, internet = true)
        val cellular = ConnectionCapabilities(
            cellular = true,
            internet = true,
            notMetered = false,
            validated = true,
        )
        val status = connectionStatus(vpn, underlying = cellular)
        assertEquals(ConnectionKind.Vpn, status.kind)
        assertTrue(status.metered)
        assertTrue(status.validated)
    }

    @Test
    fun `vpn without an underlying network falls back to its own flags`() {
        val vpn = ConnectionCapabilities(vpn = true, internet = true, notMetered = true, validated = true)
        val status = connectionStatus(vpn)
        assertEquals(ConnectionKind.Vpn, status.kind)
        assertFalse(status.metered)
        assertTrue(status.validated)
    }

    @Test
    fun `underlying selection prefers internet transport over validated only`() {
        val vpn = ConnectionCapabilities(vpn = true, internet = true, validated = true)
        val validatedOnly = ConnectionCapabilities(wifi = true, validated = true)
        val connectedWifi = ConnectionCapabilities(wifi = true, internet = true)
        assertEquals(
            connectedWifi,
            selectUnderlyingCapabilities(listOf(vpn, validatedOnly, connectedWifi)),
        )
        assertEquals(
            validatedOnly,
            selectUnderlyingCapabilities(listOf(vpn, validatedOnly)),
        )
        assertNull(selectUnderlyingCapabilities(listOf(vpn)))
    }

    @Test
    fun `underlying selection is deterministic across wifi ethernet cellular and vpn`() {
        val vpn = ConnectionCapabilities(vpn = true, internet = true)
        val wifi = ConnectionCapabilities(
            wifi = true,
            internet = true,
            notMetered = true,
            validated = true,
        )
        val cellular = ConnectionCapabilities(
            cellular = true,
            internet = true,
            notMetered = true,
            validated = true,
        )
        val ethernet = ConnectionCapabilities(
            ethernet = true,
            internet = true,
            notMetered = true,
            validated = true,
        )
        // Transport priority Wi-Fi > Ethernet > Cellular, independent of input order.
        assertEquals(wifi, selectUnderlyingCapabilities(listOf(vpn, cellular, wifi)))
        assertEquals(wifi, selectUnderlyingCapabilities(listOf(vpn, wifi, cellular)))
        assertEquals(ethernet, selectUnderlyingCapabilities(listOf(vpn, cellular, ethernet)))
        assertEquals(wifi, selectUnderlyingCapabilities(listOf(vpn, ethernet, wifi)))

        // Validated wins over unmetered, which wins over transport priority.
        val validatedCellular = ConnectionCapabilities(
            cellular = true,
            internet = true,
            notMetered = false,
            validated = true,
        )
        val unmeteredWifi = ConnectionCapabilities(
            wifi = true,
            internet = true,
            notMetered = true,
            validated = false,
        )
        assertEquals(
            validatedCellular,
            selectUnderlyingCapabilities(listOf(vpn, unmeteredWifi, validatedCellular)),
        )
        assertEquals(
            unmeteredWifi,
            selectUnderlyingCapabilities(listOf(vpn, validatedCellular.copy(validated = false), unmeteredWifi)),
        )
    }

    @Test
    fun `network constraints report restrictions only when a flag is set`() {
        assertFalse(NetworkConstraints(wifiOnly = false, chargingOnly = false).hasRestrictions)
        assertTrue(NetworkConstraints(wifiOnly = true, chargingOnly = false).hasRestrictions)
        assertTrue(NetworkConstraints(wifiOnly = false, chargingOnly = true).hasRestrictions)
        assertTrue(NetworkConstraints(wifiOnly = true, chargingOnly = true).hasRestrictions)
    }
}
