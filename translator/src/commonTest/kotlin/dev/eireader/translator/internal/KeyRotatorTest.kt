package dev.eireader.translator.internal

import dev.eireader.translator.KeyRotationMode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

class KeyRotatorTest {

    @Test
    fun `round robin advances on every request and skips blanks`() = runTest {
        val rotator = KeyRotator(listOf("key-a", " ", "key-b", "key-c"))

        assertEquals("key-a", rotator.next())
        assertEquals("key-b", rotator.next())
        assertEquals("key-c", rotator.next())
        assertEquals("key-a", rotator.next())
    }

    @Test
    fun `round robin skips cooling keys until cooldown passes`() = runTest {
        val time = TestTimeSource()
        val rotator = KeyRotator(
            listOf("key-a", "key-b"),
            timeSource = time,
            mode = KeyRotationMode.ROUND_ROBIN,
        )
        assertEquals("key-a", rotator.next())
        assertEquals("key-b", rotator.next())
        rotator.coolDown("key-a", 1.minutes)

        assertEquals("key-b", rotator.next())
        assertEquals("key-b", rotator.next())
        assertEquals(1, rotator.availableCount())

        time += 61.seconds
        assertEquals("key-a", rotator.next())
        assertEquals(2, rotator.availableCount())
    }

    @Test
    fun `failover keeps the first key and only moves on failure`() = runTest {
        val time = TestTimeSource()
        val rotator = KeyRotator(
            listOf("key-a", "key-b", "key-c"),
            timeSource = time,
            mode = KeyRotationMode.FAILOVER,
        )

        assertEquals("key-a", rotator.next())
        assertEquals("key-a", rotator.next())
        assertEquals("key-a", rotator.next())

        rotator.coolDown("key-a", 1.minutes)
        assertEquals("key-b", rotator.next())
        assertEquals("key-b", rotator.next())

        rotator.coolDown("key-b", 1.minutes)
        assertEquals("key-c", rotator.next())

        rotator.reset("key-a")
        assertEquals("key-a", rotator.next())
    }

    @Test
    fun `has other available ignores the key being parked`() = runTest {
        val rotator = KeyRotator(listOf("key-a", "key-b"))

        assertTrue(rotator.hasOtherAvailable("key-a"))
        rotator.coolDown("key-a", 1.minutes)
        // key-a is parked; key-b is still a healthy replacement.
        assertTrue(rotator.hasOtherAvailable("key-a"))
        assertFalse(rotator.hasOtherAvailable("key-b"))
        rotator.coolDown("key-b", 1.minutes)
        assertFalse(rotator.hasOtherAvailable("key-a"))
    }

    @Test
    fun `empty key list has nothing to use`() = runTest {
        val rotator = KeyRotator(emptyList(), mode = KeyRotationMode.FAILOVER)

        assertNull(rotator.next())
        assertEquals(0, rotator.availableCount())
    }
}
