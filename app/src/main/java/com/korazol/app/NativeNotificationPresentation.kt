package com.korazol.app

internal const val NINETY_NOTIFICATION_GOLD=-0x72882

internal data class NativeNotificationPresentation(
    val title:String,val compact:String,val expanded:String,val badge:String?,val showScoreboard:Boolean
)

/** Only the display changes. Payload validation, event preferences and sound remain upstream. */
internal fun nativeNotificationPresentation(copy:NativeGoalCopy,language:NativeLanguage,
    connectionTest:Boolean=false):NativeNotificationPresentation {
    if(copy.hidden) return NativeNotificationPresentation(copy.title,copy.compact,copy.expanded,null,false)
    if(copy.event==NativeAlertEvent.REMINDER && copy.compact.contains(" × ")) {
        val match=if(language.rtl)copy.compact.replace(" × "," ضد ") else copy.compact
        val countdown=if(language.rtl)"تبدأ بعد ٤٥ دقيقة" else "Starts in 45 minutes"
        val title=if(copy.title.startsWith("تجريبي ·") || copy.title.startsWith("TEST ·"))
            (if(language.rtl)"تجريبي · " else "TEST · ")+match else match
        return NativeNotificationPresentation(title,countdown,countdown,copy.event.symbol,false)
    }
    val card=copy.card
    if(card!=null) {
        val short=if(card.scorer.isNotBlank()) {
            listOf(card.scorer,card.assist.takeIf{it.isNotBlank()}?.let {
                if(language.rtl) "صناعة $it" else "Assist: $it"
            }).filterNotNull().joinToString(" · ")
        } else copy.compact
        val full=if(card.scorer.isBlank()) copy.expanded+"\n"+
            (if(language.rtl) "اسم المسجّل لسه غير مؤكّد." else "Scorer not yet confirmed.")
            else copy.expanded
        return NativeNotificationPresentation(copy.title,short,full,"⚽",true)
    }
    return NativeNotificationPresentation(copy.title,copy.compact,copy.expanded,
        if(connectionTest) "✓" else copy.event?.symbol,false)
}
