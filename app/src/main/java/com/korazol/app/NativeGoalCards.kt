package com.korazol.app

import android.app.Notification
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.view.View
import android.widget.RemoteViews

/** Use transparent Signature content on the platform notification surface. */
internal object NativeGoalCards {
    private fun fits(context:Context):Boolean {
        val c=context.resources.configuration
        return Build.VERSION.SDK_INT>=26 && c.fontScale<=1.15f && (c.screenWidthDp==0 || c.screenWidthDp>=360)
    }
    fun applyExpanded(context:Context,builder:Notification.Builder,copy:NativeGoalCopy,language:NativeLanguage,
                      crests:Pair<Bitmap,Bitmap>?=null):Boolean {
        val card=copy.card ?: return false
        if(copy.hidden || !fits(context))return false
        val rtl=language.rtl
        fun fill(expanded:Boolean):RemoteViews {
            val v=RemoteViews(context.packageName,if(expanded)R.layout.kora_signature_goal_big else R.layout.kora_signature_goal_small)
            val ids=if(expanded) mapOf(
                "badge" to R.id.sig_big_badge,"minute" to R.id.sig_big_minute,"title" to R.id.sig_big_title,
                "left_name" to R.id.sig_big_left_name,"right_name" to R.id.sig_big_right_name,
                "left_score" to R.id.sig_big_left_score,"right_score" to R.id.sig_big_right_score,
                "board" to R.id.sig_big_board,"left_crest" to R.id.sig_big_left_crest,"right_crest" to R.id.sig_big_right_crest,
                "scorer_label" to R.id.sig_big_scorer_label,"scorer_name" to R.id.sig_big_scorer_name,
                "assist_label" to R.id.sig_big_assist_label,"assist_name" to R.id.sig_big_assist_name,
                "assist_row" to R.id.sig_big_assist_row,"demo" to R.id.sig_big_demo
            ) else mapOf(
                "badge" to R.id.sig_short_badge,"minute" to R.id.sig_short_minute,"title" to R.id.sig_short_title,
                "left_name" to R.id.sig_short_left_name,"right_name" to R.id.sig_short_right_name,
                "left_score" to R.id.sig_short_left_score,"right_score" to R.id.sig_short_right_score,
                "board" to R.id.sig_short_board,"left_crest" to R.id.sig_short_left_crest,"right_crest" to R.id.sig_short_right_crest)
            fun id(key:String)=ids.getValue(key)
            fun put(key:String,value:String)=v.setTextViewText(id(key),value)
            fun visible(key:String,show:Boolean)=v.setViewVisibility(id(key),if(show) View.VISIBLE else View.GONE)
            put("badge",if(card.demo) (if(rtl)"تجريبي" else "TEST") else if(rtl)"⚽ هدف" else "GOAL")
            put("minute",card.minute);visible("minute",card.minute.isNotBlank())
            put("title",if(expanded)card.line else listOf(card.scorer,card.scoringTeam).filter { it.isNotBlank() }.joinToString(if(rtl)"، " else ", ").ifBlank { card.line })
            for((key,side) in listOf("left" to card.left,"right" to card.right)) {
                put(key+"_name",side.name);put(key+"_score",side.score.toString())
                if((key=="left")==card.scoringLeft) v.setTextColor(id(key+"_score"),context.getColor(R.color.signature_gold_text))
            }
            v.setContentDescription(id("board"),card.left.name+": "+card.left.score+", "+card.right.name+": "+card.right.score)
            crests?.let { (home,away) ->
                val (left,right)=if(rtl)away to home else home to away
                v.setImageViewBitmap(id("left_crest"),left);v.setImageViewBitmap(id("right_crest"),right)
                visible("left_crest",true);visible("right_crest",true)
            }
            if(expanded){
                put("scorer_label",if(rtl)"المسجل" else "Scorer")
                put("scorer_name",card.scorer.ifBlank{if(rtl)"غير مؤكد من المصدر" else "Not confirmed"})
                put("assist_label",if(rtl)"الصانع" else "Assist")
                put("assist_name",card.assist);visible("assist_row",card.assist.isNotBlank())
                put("demo",if(rtl)"تنبيه تجريبي" else "Test alert");visible("demo",card.demo)
            }
            return v
        }
        builder.setStyle(Notification.DecoratedCustomViewStyle()).setCustomContentView(fill(false))
            .setCustomHeadsUpContentView(fill(false)).setCustomBigContentView(fill(true))
        return true
    }
    fun applyEvent(context:Context,builder:Notification.Builder,copy:NativeGoalCopy,language:NativeLanguage,
                   connectionTest:Boolean=false):Boolean {
        if(copy.hidden || !fits(context))return false
        val view=nativeNotificationPresentation(copy,language,connectionTest)
        val accent=context.getColor(when(copy.event) {
            NativeAlertEvent.RED,NativeAlertEvent.CANCELLED->R.color.signature_red_text
            NativeAlertEvent.YELLOW->R.color.signature_yellow_text
            NativeAlertEvent.SUBSTITUTION,NativeAlertEvent.LINEUP->R.color.signature_green_text
            NativeAlertEvent.REVIEW,NativeAlertEvent.REMINDER,NativeAlertEvent.KICKOFF,
            NativeAlertEvent.HALFTIME,NativeAlertEvent.SECOND_HALF->R.color.signature_blue_text
            else->R.color.signature_gold_text
        })
        fun fill(expanded:Boolean):RemoteViews {
            val v=RemoteViews(context.packageName,if(expanded)R.layout.kora_signature_event_big else R.layout.kora_signature_event_small)
            v.setTextViewText(R.id.sig_event_badge,view.badge ?: "90+")
            v.setTextViewText(R.id.sig_event_title,view.title);v.setTextColor(R.id.sig_event_title,accent)
            v.setTextViewText(R.id.sig_event_detail,if(expanded)view.expanded else view.compact)
            return v
        }
        builder.setStyle(Notification.DecoratedCustomViewStyle()).setCustomContentView(fill(false))
            .setCustomHeadsUpContentView(fill(false)).setCustomBigContentView(fill(true))
        return true
    }
}
