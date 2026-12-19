package com.korazol.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NinetyIntroPolicyTest {
    @Test fun onlyNormalColdLaunchAnimates() {
        assertTrue(showNinetyIntro(false,true,false,1f))
        assertFalse(showNinetyIntro(true,true,false,1f))
        assertFalse(showNinetyIntro(false,false,false,1f))
        assertFalse(showNinetyIntro(false,true,true,1f))
        assertFalse(showNinetyIntro(false,true,false,0f))
        assertFalse(showNinetyIntro(false,true,false,Float.NaN))
        assertTrue(PITCH_INTRO_MS==1_000 && PITCH_INTRO_MAX_MS in 1_000L..1_100L)
    }
}
