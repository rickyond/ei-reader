package dev.eireader.feature.tts.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TtsMiniPlayerBudgetTest {
    @Test
    fun `the mini player row fits five 48dp slots on a 360dp phone`() {
        for (session in listOf(false, true)) {
            for (hasSettings in listOf(false, true)) {
                val actions = ttsMiniPlayerActions(session = session, hasSettings = hasSettings)
                assertTrue("at most five actions", actions.size <= 5)
                assertTrue(
                    "actions must fit the available dock row",
                    actions.size * TtsMiniPlayerActionDp <= TtsMiniPlayerAvailableWidthDp,
                )
                assertTrue(ttsMiniPlayerFits(session = session, hasSettings = hasSettings))
            }
        }
    }

    @Test
    fun `idle keeps play start here and settings while a session swaps start here for paragraph skips and stop`() {
        val idle = ttsMiniPlayerActions(session = false, hasSettings = true)
        assertTrue(TtsMiniPlayerAction.StartHere in idle)
        assertFalse(TtsMiniPlayerAction.Stop in idle)
        assertFalse(TtsMiniPlayerAction.PrevParagraph in idle)
        assertFalse(TtsMiniPlayerAction.NextParagraph in idle)

        val session = ttsMiniPlayerActions(session = true, hasSettings = true)
        assertTrue(TtsMiniPlayerAction.Stop in session)
        assertTrue(TtsMiniPlayerAction.PrevParagraph in session)
        assertTrue(TtsMiniPlayerAction.NextParagraph in session)
        assertFalse(TtsMiniPlayerAction.StartHere in session)
    }
}
