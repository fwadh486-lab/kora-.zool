package com.korazol.app

import org.junit.Assert.*
import org.junit.Test

class NativeBackupTest {
    private val baseline=NativeBackup(setOf("ريال مدريد"),setOf("esp.1"),NativeLanguage.AR,true)
    private val fromOther=NativeBackup(setOf("ريال مدريد","ليفربول"),setOf("eng.1","unknown.1"),NativeLanguage.EN,false)
    @Test fun roundTripHasNoCredentials() {
        val bytes=encodeNativeBackup(baseline)
        assertEquals(baseline,decodeNativeBackup(bytes))
        assertFalse(bytes.toString(Charsets.UTF_8).contains("token"))
    }
    @Test fun mergeKeepsExistingAndOnlyChangesAppearanceByChoice() {
        val allow=setOf("esp.1","eng.1")
        val merged=mergeNativeBackup(baseline,fromOther,false,allow)
        assertEquals(setOf("ريال مدريد","ليفربول"),merged.teams)
        assertEquals(setOf("esp.1","eng.1"),merged.competitions)
        assertEquals(NativeLanguage.AR,merged.language)
        assertTrue(merged.hideResults)
        val explicit=mergeNativeBackup(baseline,fromOther,true,allow)
        assertEquals(NativeLanguage.EN,explicit.language)
        assertFalse(explicit.hideResults)
    }
    @Test fun invalidOrOversizedFilesNeverProduceSettings() {
        assertNull(decodeNativeBackup("{}".toByteArray()))
        assertNull(decodeNativeBackup(ByteArray(MAX_PORTABLE_BYTES+1)))
        val bad=encodeNativeBackup(baseline).toString(Charsets.UTF_8).replace("\"version\": 1","\"version\": 2")
        assertNull(decodeNativeBackup(bad.toByteArray()))
    }
}
