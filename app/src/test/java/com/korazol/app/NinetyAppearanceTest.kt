package com.korazol.app

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.pow

class NinetyAppearanceTest {
    private fun brightness(rgb:Int):Double {
        fun channel(shift:Int):Double {
            val v=((rgb shr shift) and 255)/255.0
            return if(v<=0.04045) v/12.92 else ((v+0.055)/1.055).pow(2.4)
        }
        return .2126*channel(16)+.7152*channel(8)+.0722*channel(0)
    }
    private fun ratio(a:Int,b:Int):Double {
        val x=brightness(a)
        val y=brightness(b)
        return (maxOf(x,y)+.05)/(minOf(x,y)+.05)
    }
    @Test fun approvedChoicesRoundTripAndOldInstallsDefaultToCharcoal() {
        assertEquals(NinetyAppearance.CHARCOAL,NinetyAppearance.restored(null))
        assertEquals(NinetyAppearance.CHARCOAL,NinetyAppearance.restored("stadium"))
        NinetyAppearance.entries.forEach { assertEquals(it,NinetyAppearance.restored(it.key)) }
        assertEquals(0x000000,NinetyAppearance.CHARCOAL.palette.background)
        assertEquals(0xF4F6FA,NinetyAppearance.DAYLIGHT.palette.background)
    }
    @Test fun bothPalettesMaintainReadableArabicAndEnglishTextColors() {
        NinetyAppearance.entries.forEach { mode ->
            val p=mode.palette
            listOf(p.background,p.card,p.top,p.league,p.score).forEach { surface ->
                assertTrue("${mode.key}: body on ${surface.toString(16)}",ratio(p.ink,surface)>=4.5)
                assertTrue("${mode.key}: supporting text on ${surface.toString(16)}",ratio(p.muted,surface)>=4.5)
            }
            assertTrue(ratio(p.accent,p.accentSurface)>=4.5)
            assertTrue(ratio(p.onAccent,p.accent)>=4.5)
            assertTrue(ratio(p.live,p.score)>=4.5)
        }
    }
}
