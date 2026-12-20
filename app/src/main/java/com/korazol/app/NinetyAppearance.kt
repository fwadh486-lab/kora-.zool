package com.korazol.app

internal data class NinetyPalette(
    val background:Int,val top:Int,val card:Int,val league:Int,val score:Int,val line:Int,val outline:Int,
    val ink:Int,val muted:Int,val accent:Int,val accentSurface:Int,val onAccent:Int,val live:Int,val liveSurface:Int,val sync:Int
)

internal enum class NinetyAppearance(val key:String,val label:String,val palette:NinetyPalette) {
    CHARCOAL("charcoal","أسود وكحلي",NinetyPalette(
        0x000000,0x151E23,0x151E23,0x151E23,0x10171B,0x050708,0x627785,
        0xF7F9FC,0xB9C7D1,0xF8D77E,0x352D22,0x241704,0xFFACAF,0x46252D,0xB4E4BE
    )),
    DAYLIGHT("daylight","فاتح نهاري",NinetyPalette(
        0xF4F6FA,0xFEFEFF,0xFFFFFF,0xEAEFF5,0xEEF2F8,0xD2DCE9,0x73869A,
        0x15253A,0x465B72,0x654000,0xF9EAC5,0xFFFFFF,0x8F2441,0xFBE1E8,0x24674B
    ));

    // Keep the original persisted key, so existing daytime choices and backups remain valid.
    val referenceDark get()=this==CHARCOAL
    fun readableSp(base:Int,extra:Int=2)=if(referenceDark) base+extra else base

    companion object {
        const val REFERENCE_BLUE=0x289AFF
        const val PLAYER_TILE_DARK=0x0E161D
        const val PLAYER_TILE_LINE_DARK=0x32424F
        const val PREF_KEY="nativeAppearance"
        fun restored(key:String?):NinetyAppearance=entries.firstOrNull { it.key==key } ?: CHARCOAL
    }
}
