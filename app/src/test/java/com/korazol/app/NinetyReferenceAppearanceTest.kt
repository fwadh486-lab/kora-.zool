package com.korazol.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class NinetyReferenceAppearanceTest {
    private fun luminance(rgb:Int):Double {
        fun linear(value:Int):Double {
            val c=value/255.0
            return if(c<=.04045)c/12.92 else ((c+.055)/1.055).pow(2.4)
        }
        return .2126*linear((rgb shr 16) and 255)+.7152*linear((rgb shr 8) and 255)+.0722*linear(rgb and 255)
    }
    private fun contrast(a:Int,b:Int):Double {
        val l=luminance(a)
        val r=luminance(b)
        return (maxOf(l,r)+.05)/(minOf(l,r)+.05)
    }
    @Test fun matchesReferenceSurfacesAndKeepsReadableText() {
        val theme=NinetyAppearance.CHARCOAL
        val p=theme.palette
        assertEquals(0x080B0D,p.background)
        assertEquals(0x141C20,p.card)
        assertEquals(0x0D1418,p.top)
        assertTrue(contrast(p.muted,p.card)>=4.5)
        assertTrue(contrast(p.ink,p.card)>=4.5)
        assertTrue(contrast(NinetyAppearance.REFERENCE_BLUE,p.card)>=3)
        assertEquals(14,theme.readableSp(12))
    }
    @Test fun distinguishesInsetPlayerFactsAndStatisticsInBlackTheme() {
        val p=NinetyAppearance.CHARCOAL.palette
        val inner=NinetyAppearance.PLAYER_TILE_DARK
        val line=NinetyAppearance.PLAYER_TILE_LINE_DARK
        assertTrue(inner!=p.card)
        assertTrue(contrast(inner,line)>=1.5)
        assertTrue(contrast(p.muted,inner)>=4.5)
        assertTrue(contrast(p.accent,inner)>=4.5)
    }
    @Test fun noMigrationOrSizeChangeForDaylight() {
        assertEquals(NinetyAppearance.DAYLIGHT,NinetyAppearance.restored("daylight"))
        assertEquals(NinetyAppearance.CHARCOAL,NinetyAppearance.restored("charcoal"))
        assertEquals(12,NinetyAppearance.DAYLIGHT.readableSp(12))
        assertEquals(0xF4F6FA,NinetyAppearance.DAYLIGHT.palette.background)
    }
}
