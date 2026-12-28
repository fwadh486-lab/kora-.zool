package com.korazol.app

internal data class NinetyPalette(
    val background:Int,val top:Int,val card:Int,val league:Int,val score:Int,val line:Int,val outline:Int,
    val ink:Int,val muted:Int,val accent:Int,val accentSurface:Int,val onAccent:Int,val live:Int,val liveSurface:Int,val sync:Int
)

internal enum class NinetyAppearance(val key:String,val label:String,val palette:NinetyPalette) {
    CHARCOAL("charcoal","أسود وكحلي",NinetyPalette(
        0x080B0D,0x0D1418,0x141C20,0x192328,0x10171B,0x25333A,0x627785,
        0xF7F9FC,0xB9C7D1,0xF6CE66,0x352D22,0x241704,0xFFACAF,0x46252D,0xB4E4BE
    )),
    DAYLIGHT("daylight","فاتح نهاري",NinetyPalette(
        0xF4F6FA,0xFFFFFF,0xFFFFFF,0xEAEFF5,0xE9EEF5,0xD2DCE9,0x73869A,
        0x15253A,0x465B72,0x654000,0xF9EAC5,0xFFFFFF,0xA51F35,0xFBE1E8,0x24674B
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

internal enum class NinetyTextSize(val key:String,val label:String,val factor:Float) {
    STANDARD("standard","عادي",1f), LARGE("large","كبير",1.10f), EXTRA_LARGE("extra_large","أكبر",1.20f);
    companion object {
        const val PREF_KEY="nativeTextSize"
        fun restored(key:String?)=entries.firstOrNull{it.key==key}?:STANDARD
    }
}
