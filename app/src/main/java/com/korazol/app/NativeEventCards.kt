package com.korazol.app

import android.app.Notification
import android.content.Context
import android.widget.RemoteViews

internal object NativeEventCards {
    fun apply(context:Context,builder:Notification.Builder,copy:NativeGoalCopy,language:NativeLanguage,
              connectionTest:Boolean):Boolean {
        val config=context.resources.configuration
        if(config.fontScale>1.22f || (config.screenWidthDp>0 && config.screenWidthDp<320)) return false
        val small=RemoteViews(context.packageName,if(language.rtl) R.layout.kora_event_compact_ar else R.layout.kora_event_compact_en)
        val big=RemoteViews(context.packageName,if(language.rtl) R.layout.kora_event_expanded_ar else R.layout.kora_event_expanded_en)
        val card=nativeEventCardText(copy,connectionTest)
        listOf(small,big).forEach {
            it.setTextViewText(R.id.event_alert_badge,card.badge)
            it.setTextViewText(R.id.event_alert_title,card.headline)
        }
        small.setTextViewText(R.id.event_alert_detail,card.detail)
        big.setTextViewText(R.id.event_alert_detail,card.fullDetail)
        big.setTextViewText(R.id.event_alert_brand,"90+ SCORE")
        builder.setStyle(Notification.DecoratedCustomViewStyle()).setCustomContentView(small)
            .setCustomBigContentView(big).setCustomHeadsUpContentView(small)
        return true
    }
}
