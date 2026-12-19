package com.korazol.app

internal data class NinetyPalette(
    val background:Int,val top:Int,val card:Int,val league:Int,val score:Int,val line:Int,val outline:Int,
    val ink:Int,val muted:Int,val accent:Int,val accentSurface:Int,val onAccent:Int,val live:Int,val liveSurface:Int,val sync:Int
)

internal enum class NinetyAppearance(val key:String,val label:String,val palette:NinetyPalette) {
    CHARCOAL("charcoal","فحمي متوازن",NinetyPalette(
        0x202833,0x232D3A,0x2D3949,0x354457,0x26303D,0x44556B,0x8498B1,
        0xF7F9FC,0xC0CDDD,0xF8D77E,0x514634,0x241704,0xFFACAF,0x553C49,0xB4E4BE
    )),
    DAYLIGHT("daylight","فاتح نهاري",NinetyPalette(
        0xF4F6FA,0xFEFEFF,0xFFFFFF,0xEAEFF5,0xEEF2F8,0xD2DCE9,0x73869A,
        0x15253A,0x465B72,0x654000,0xF9EAC5,0xFFFFFF,0x8F2441,0xFBE1E8,0x24674B
    ));

    companion object {
        const val PREF_KEY="nativeAppearance"
        fun restored(key:String?):NinetyAppearance=entries.firstOrNull { it.key==key } ?: CHARCOAL
    }
}
