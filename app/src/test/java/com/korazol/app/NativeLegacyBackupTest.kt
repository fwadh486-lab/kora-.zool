package com.korazol.app

import java.io.ByteArrayInputStream
import org.junit.Assert.*
import org.junit.Test

class NativeLegacyBackupTest {
    private fun legacy(teams:String,matches:String,version:Int=1)=
        """{"format":"korazol-user-backup","version":$version,"followedTeams":$teams,"favoriteMatches":$matches,"language":"en"}"""
    private fun read(s:String)=readLocalBackupImport(ByteArrayInputStream(s.toByteArray(Charsets.UTF_8)))

    @Test fun importsOnlyNewTeamsAndCountsDistinctUnmappedMatches() {
        val before=NativeBackup(setOf("ريال مدريد"),setOf("esp.1"),NativeLanguage.AR,true)
        val parsed=read(legacy("""["Real Madrid","رِيال مدريد","Liverpool","Liverpool FC"]""","""["ss:1","ss:1","old:2"]""")) as LocalBackupImport.Legacy
        val plan=planLegacyFollowMerge(before.teams,parsed)
        assertEquals(setOf("ليفربول"),plan.teams)
        assertEquals(1,plan.alreadyFollowed)
        assertEquals(2,plan.skippedMatches)
        assertEquals(before.copy(teams=setOf("ريال مدريد","ليفربول")),
            mergeNativeBackup(before,before.copy(teams=plan.teams,competitions=emptySet()),false,emptySet()))
    }

    @Test fun rejectsOversizedMalformedAndUnsupportedFiles() {
        assertNull(read(legacy("[]","[]",2)))
        assertNull(read(legacy("[]","[1]")))
        assertNull(read(legacy("[]","[]")+"{}"))
        assertNull(read(legacy("[".repeat(30)+"]".repeat(30),"[]")))
        assertNull(readLocalBackupImport(ByteArrayInputStream(ByteArray(MAX_LEGACY_BACKUP_BYTES+1){32})))
        assertNull(decodeLocalBackupImport(byteArrayOf(0xC0.toByte(),0x80.toByte())))
    }

    @Test fun supportsNativeFormatAndRejectsUnsafeTeamSpellings() {
        val b=NativeBackup(setOf("ليفربول"),setOf("esp.1"),NativeLanguage.EN,false)
        assertEquals(LocalBackupImport.Native(b),decodeLocalBackupImport(encodeNativeBackup(b)))
        val old=read(legacy("""["New Town FC","Team\u202E"]""","[]")) as LocalBackupImport.Legacy
        assertEquals(LegacyFollowPlan(setOf("New Town FC"),0,1,0),planLegacyFollowMerge(emptySet(),old))
    }
}
