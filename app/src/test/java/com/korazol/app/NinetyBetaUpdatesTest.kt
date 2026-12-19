package com.korazol.app

import org.junit.Assert.*
import org.junit.Test

class NinetyBetaUpdatesTest {
    private val json = """{"schema":1,"package":"com.ninetyplusscore.beta","channel":"direct-beta","versionCode":137,"version":"0.14.6"}"""
    @Test fun offerOnlyANewerBeta() {
        assertNull(parseBetaAvailableUpdate(json, 137))
        assertNull(parseBetaAvailableUpdate(json, 138))
        val next = parseBetaAvailableUpdate(json, 136)!!
        assertEquals(137, next.code)
        assertEquals("https://raw.githubusercontent.com/fwadh486-lab/kora-.zool/ninety-beta-download/apk/90Plus-SCORE-0.14.6-Beta.apk", next.url)
    }
    @Test fun malformedWrongPackageWrongChannelAndUnsafeVersionRejected() {
        for (bad in listOf("not available", json.replace(".beta", ".app"),
            json.replace("direct-beta", "production"), json.replace("137", "\"137\""),
            json.replace("0.14.6", "../../outside"), json + " ".repeat(4096))) {
            assertNull(parseBetaAvailableUpdate(bad, 136))
        }
    }
    @Test fun laterDoesNotSuppressNewerVersionOrStickAfterClockRollback() {
        assertTrue(betaUpdateSnoozed(137, 137, 100L, 200L))
        assertFalse(betaUpdateSnoozed(138, 137, 100L, 200L))
        assertFalse(betaUpdateSnoozed(137, 137, 200L, 100L))
        assertFalse(betaUpdateSnoozed(137, 137, 100L, 86_400_100L))
    }
}
