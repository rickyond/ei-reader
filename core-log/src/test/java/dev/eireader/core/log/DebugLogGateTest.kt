package dev.eireader.core.log

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

// The debug gate is what keeps release logcat free of trace lines: d() must be
// dead when debugEnabled is false and reach the sink (with the area tag) when
// it is on.
class DebugLogGateTest {

    private val calls = mutableListOf<Pair<String, String>>()

    @After
    fun tearDown() {
        EiLog.debugSink = null
        EiLog.debugEnabled = false
    }

    @Test
    fun `disabled debug writes nothing to the sink`() {
        EiLog.debugSink = { tag, message -> calls += tag to message }
        EiLog.debugEnabled = false

        EiLog.d("net", "event=http")

        assertEquals(0, calls.size)
    }

    @Test
    fun `enabled debug reaches the sink with the area tag`() {
        EiLog.debugSink = { tag, message -> calls += tag to message }
        EiLog.debugEnabled = true

        EiLog.d("net", "event=http")

        assertEquals(1, calls.size)
        assertEquals("EIReader.net", calls.single().first)
        assertEquals("event=http", calls.single().second)
    }
}
