package dev.eireader.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppRoutesTest {
    @Test
    fun `routes round trip including nullable fields and unicode`() {
        val routes = listOf(
            AppRouteRequest(openBookKey = "book/1", openUpdates = false, openTitle = ""),
            AppRouteRequest(
                openBookKey = null,
                openUpdates = true,
                openAppUpdate = true,
                openUrl = "https://example.test/a?b=1&c=ü",
                openTitle = "Judul\tbaris\nbaru",
            ),
        )

        assertEquals(routes, decodeAppRoutes(encodeAppRoutes(routes)))
    }

    @Test
    fun `blank and malformed persisted routes are ignored`() {
        assertTrue(decodeAppRoutes(null).isEmpty())
        assertTrue(decodeAppRoutes("").isEmpty())
        assertTrue(decodeAppRoutes("not-a-route").isEmpty())
        assertTrue(decodeAppRoutes("\t1\t0\t!\t").size == 1)
        assertEquals(1, decodeAppRoutes("garbage\n${encodeAppRoutes(listOf(AppRouteRequest(openUpdates = true)))}").size)
    }

    @Test
    fun `empty title survives round trip`() {
        val route = AppRouteRequest(openUrl = "https://example.test", openTitle = "")
        assertEquals(listOf(route), decodeAppRoutes(encodeAppRoutes(listOf(route))))
    }

    @Test
    fun `acknowledging a route removes one duplicate and keeps the rest in order`() {
        val first = AppRouteRequest(openUrl = "https://example.test")
        val second = AppRouteRequest(openBookKey = "book/2")
        val queue = listOf(first, first, second)

        val afterFirst = acknowledgeRouteQueue(queue, first)
        assertEquals(listOf(first, second), afterFirst)
        assertEquals(listOf(second), acknowledgeRouteQueue(afterFirst, first))
        assertEquals(afterFirst, acknowledgeRouteQueue(afterFirst, second.copy(openBookKey = "other")))
    }

    @Test
    fun `all-default and title-only routes are not actionable and never persisted`() {
        assertFalse(AppRouteRequest().isActionable)
        assertFalse(AppRouteRequest(openTitle = "Title only").isActionable)
        assertTrue(AppRouteRequest(openAppUpdate = true).isActionable)
        assertTrue(AppRouteRequest(openBookKey = "book/1").isActionable)
        assertTrue(decodeAppRoutes(encodeAppRoutes(listOf(AppRouteRequest()))).isEmpty())
        assertTrue(decodeAppRoutes(encodeAppRoutes(listOf(AppRouteRequest(openTitle = "x")))).isEmpty())
    }

    @Test
    fun `acknowledging ignores non-head requests and stale generations`() {
        val multi = AppRouteRequest(openUrl = "https://example.test", openAppUpdate = true)
        val next = AppRouteRequest(openBookKey = "book/2")
        val queue = listOf(multi, next)

        assertEquals(listOf(next), acknowledgeRouteQueue(queue, multi))
        assertEquals(queue, acknowledgeRouteQueue(queue, next))
        assertTrue(isCurrentRouteGeneration(expectedGeneration = 1, activeGeneration = 1))
        assertFalse(isCurrentRouteGeneration(expectedGeneration = 0, activeGeneration = 1))
    }
}
