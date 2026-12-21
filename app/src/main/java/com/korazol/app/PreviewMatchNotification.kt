package com.korazol.app

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import org.json.JSONObject

internal object PreviewMatchNotification {
    private const val CHANNEL="ninety_native_preview_test"
    private const val NOTIFICATION_ID=90024
    private const val ACTION="com.korazol.app.action.PREVIEW_MATCH_TEST"
    private const val CACHE_KEY="previewMatchTest"
    private const val MAX_CACHE_AGE=72L*60*60*1000

    fun needsPermission(context: Context)=Build.VERSION.SDK_INT>=33 &&
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED

    fun post(context: Context, match: Match, language: NativeLanguage): Boolean {
        val manager=context.getSystemService(NotificationManager::class.java) ?: return false
        if(needsPermission(context) || !manager.areNotificationsEnabled()) return false
        val uri=routeFor(match) ?: return false
        val hidden=context.getSharedPreferences("kz",0).getBoolean("hideResultsNative",false)
        val target=cachedIntent(context,match,uri,includeScore=!hidden) ?: return false
        val pending=PendingIntent.getActivity(context,NOTIFICATION_ID,target,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val b=if(Build.VERSION.SDK_INT>=26) {
            manager.createNotificationChannel(NotificationChannel(CHANNEL,"90+ SCORE · Preview test",NotificationManager.IMPORTANCE_DEFAULT))
            if(manager.getNotificationChannel(CHANNEL)?.importance==NotificationManager.IMPORTANCE_NONE) return false
            Notification.Builder(context,CHANNEL)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(context)
        }
        val heading=language.text("تنبيه تجريبي")
        val title=if(hidden) heading else heading+" · "+language.team(match.home)+" × "+language.team(match.away)
        val detail=language.text("اضغط تفتح مركز المباراة داخل التطبيق.")
        val view=nativeNotificationPresentation(NativeGoalCopy(title,detail,detail,hidden),language,true)
        b.setSmallIcon(R.drawable.ic_notification).setColor(NINETY_NOTIFICATION_GOLD)
            .setContentTitle(view.title).setContentText(view.compact)
            .setStyle(Notification.BigTextStyle().bigText(view.expanded))
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setOnlyAlertOnce(true).setAutoCancel(true).setContentIntent(pending)
            .addAction(Notification.Action.Builder(null,if(language.rtl) "افتح المباراة" else "Open match",pending).build())
        return try { manager.notify(NOTIFICATION_ID,b.build()); true } catch(_:SecurityException) { false }
    }

    fun routeFor(match:Match):Uri? {
        val routeId=if(match.id.contains(':')) match.id else "${match.code}:${match.id}"
        val uri=Uri.parse("https://fwadh486-lab.github.io/kora-.zool/match-details.html")
            .buildUpon().appendQueryParameter("id",routeId).build()
        return uri.takeIf{parseNativeMatchLink(it.toString())!=null}
    }

    fun cachedIntent(context:Context,match:Match,uri:Uri,includeScore:Boolean):Intent? {
        val route=parseNativeMatchLink(uri.toString()) ?: return null
        val saved=JSONObject().put("route",route.id).put("savedAt",System.currentTimeMillis())
            .put("id",match.id).put("league",match.league).put("code",match.code)
            .put("home",match.home).put("away",match.away).put("date",match.date)
            .put("score",if (includeScore) match.score else "").put("provider",match.provider)
        context.getSharedPreferences("kz",0).edit().putString(CACHE_KEY,saved.toString()).apply()
        return Intent(context, NativeMainActivity::class.java).setAction(ACTION).setData(uri)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }

    fun cached(context:Context,intent:Intent?,link:NativeMatchLink?):Match? {
        if(link==null || intent?.action!=ACTION || link.day!=null) return null
        return try {
            val saved=JSONObject(context.getSharedPreferences("kz",0).getString(CACHE_KEY,null) ?: return null)
            val age=System.currentTimeMillis()-saved.getLong("savedAt")
            if(age !in 0L..MAX_CACHE_AGE || saved.optString("route")!=link.id) return null
            val m=Match(saved.getString("id"),saved.getString("league"),saved.getString("code"),
                saved.getString("home"),saved.getString("away"),"","",saved.getString("date"),"",
                saved.getString("score"),"cached",saved.getString("provider"))
            m.takeIf { link.matches(it.id,it.code,"") }
        } catch (_:Exception) { null }
    }
}
