package com.korazol.app

import android.app.Notification
import android.content.Context
import android.os.Build
import android.view.View
import android.widget.RemoteViews

internal object NativeGoalCards {
    fun apply(context:Context, builder:Notification.Builder, copy:NativeGoalCopy, language:NativeLanguage):Boolean {
        val card=copy.card ?: return false
        if(copy.hidden || Build.VERSION.SDK_INT<24) return false
        val config=context.resources.configuration
        // System's expanded BigText layout is more usable than a fixed card at large accessibility sizes.
        if(config.fontScale>1.22f || (config.screenWidthDp>0 && config.screenWidthDp<320))return false
        val rtl=language.rtl
        val small=RemoteViews(context.packageName,if(rtl)R.layout.kora_goal_compact_ar else R.layout.kora_goal_compact_en)
        val big=RemoteViews(context.packageName,if(rtl)R.layout.kora_goal_expanded_ar else R.layout.kora_goal_expanded_en)
        val note=if(rtl)"تنبيه تجريبي" else "Test alert"
        val showMinutes=card.minute.isNotBlank()
        val scoreLabels="${card.left.name}: ${card.left.score}, ${card.right.name}: ${card.right.score}"
        fun short(side:NativeGoalSide):String=side.short.ifBlank {
            side.name.trim().substringBefore(' ').take(5).ifBlank { "—" }
        }
        val ruler=if(card.demo) (if(rtl) "تجريبي · " else "TEST · ")+card.line else card.line
        val headline=if(showMinutes)ruler+"  \u2066"+card.minute+"\u2069" else ruler
        val compactNames=when {
            card.scorer.isBlank() -> if(rtl)"المسجّل غير مؤكّد" else "Scorer not confirmed"
            card.assist.isBlank() -> card.scorer
            rtl -> card.scorer+" · صناعة "+card.assist
            else -> card.scorer+" · Assist: "+card.assist
        }
        small.setTextViewText(R.id.goal_short_title,headline)
        small.setTextViewText(R.id.goal_short_names,compactNames)
        small.setTextViewText(R.id.goal_short_left_value,card.left.score.toString())
        small.setTextViewText(R.id.goal_short_right_value,card.right.score.toString())
        small.setTextViewText(R.id.goal_short_left_name,short(card.left))
        small.setTextViewText(R.id.goal_short_right_name,short(card.right))
        small.setContentDescription(R.id.goal_short_board,scoreLabels)

        big.setTextViewText(R.id.goal_big_title,card.line)
        big.setTextViewText(R.id.goal_big_minute,if(rtl)"الدقيقة "+card.minute.removeSuffix("′") else card.minute)
        big.setViewVisibility(R.id.goal_big_minute,if(showMinutes)View.VISIBLE else View.GONE)
        big.setTextViewText(R.id.goal_big_left_club,card.left.name)
        big.setTextViewText(R.id.goal_big_right_club,card.right.name)
        big.setTextViewText(R.id.goal_big_left_score,card.left.score.toString())
        big.setTextViewText(R.id.goal_big_right_score,card.right.score.toString())
        big.setContentDescription(R.id.goal_big_scores,scoreLabels)
        big.setTextViewText(R.id.goal_big_scorer_label,if(rtl)"المسجّل" else "Scorer")
        big.setTextViewText(R.id.goal_big_scorer_name,card.scorer.ifBlank{
            if(rtl)"غير مؤكّد من المصدر" else "Not confirmed"
        })
        big.setTextViewText(R.id.goal_big_assist_label,if(rtl)"الصانع" else "Assist")
        big.setTextViewText(R.id.goal_big_assist_name,card.assist)
        val showAssist=if(card.assist.isNotBlank())View.VISIBLE else View.GONE
        big.setViewVisibility(R.id.goal_big_assist_label,showAssist)
        big.setViewVisibility(R.id.goal_big_assist_name,showAssist)
        big.setTextViewText(R.id.goal_big_demo,note)
        big.setViewVisibility(R.id.goal_big_demo,if(card.demo)View.VISIBLE else View.GONE)

        builder.setStyle(Notification.DecoratedCustomViewStyle())
            .setCustomContentView(small).setCustomBigContentView(big).setCustomHeadsUpContentView(small)
        return true
    }
}
