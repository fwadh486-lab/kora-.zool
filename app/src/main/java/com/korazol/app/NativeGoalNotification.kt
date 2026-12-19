package com.korazol.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import com.google.firebase.FirebaseApp
import org.json.JSONArray
import org.json.JSONObject

/** Package-bound readiness: registering a different installed app in Firebase is not enough. */
internal fun nativeGoalPushReady(context:Context):Boolean {
    if(!context.packageName.endsWith(".nativepreview")) return false
    return FirebaseApp.getApps(context).any{it.name==FirebaseApp.DEFAULT_APP_NAME} &&
        context.resources.getIdentifier("google_app_id","string",context.packageName)!=0
}

internal fun nativeGoalPreferences(favorites:Set<String>,matches:List<Match>,language:NativeLanguage,hidden:Boolean):JSONObject {
    val teams=favorites.sorted().flatMap { favorite ->
        val key=arTeam(favorite)
        val aliases=matches.flatMap{listOf(it.home,it.away)}.distinct().filter{arTeam(it)==key}
        aliases.sorted().ifEmpty{listOf(NativeLanguage.EN.favorite(favorite))}
    }.distinct().take(60)
    return JSONObject().put("teams",JSONArray(teams)).put("types",JSONArray(listOf("goal")))
        .put("language",language.tag).put("noSpoilers",hidden)
        .put("favoriteMatchesEnabled",false).put("allLive",false)
}

internal object NativeGoalNotification {
    private const val SAMPLE_CHANNEL="ninety_native_goal_preview"
    private const val BRAND_COLOR=-1525442
    private const val ACTION="com.korazol.app.action.NATIVE_GOAL_OPEN"
    private val lock=Any()

    fun postDemo(context:Context,language:NativeLanguage,hidden:Boolean):Boolean {
        val preview=goalNoticeCopy(goalDemoFixture,goalDemoEvent,language,hidden,true)
        val route=PreviewMatchNotification.routeFor(goalDemoFixture) ?: return false
        val intent=PreviewMatchNotification.cachedIntent(context,goalDemoFixture,route,includeScore=!hidden) ?: return false
        val headshot=if(hidden)null else runCatching{
            val photo=nativeOpenPortrait(Player(goalDemoEvent.scorer,"11","","F",athleteId=goalDemoEvent.scorerId),
                NativeTeamRef(goalDemoFixture.home,goalDemoFixture.homeLogo,goalDemoFixture.code)) ?: return@runCatching null
            context.assets.open("open-portraits/"+photo.asset+".webp").use{BitmapFactory.decodeStream(it)}
        }.getOrNull()
        return post(context,preview,language,"test:goal",intent,true,headshot)
    }

    // Called only by Firebase's non-exported service after explicit local opt-in.
    @JvmStatic fun receive(context:Context,data:Map<String,String>) {
        if(!nativeGoalPushReady(context) || !NativePush.allowed(context) ||
            !NativePush.prefs(context).getBoolean("enabled",false))return
        val app=context.getSharedPreferences("kz",Context.MODE_PRIVATE)
        val language=NativeLanguage.fromStored(app.getString("appLanguage","ar"))
        val hide=app.getBoolean("hideResultsNative",false)
        if(validNativeGoalServerTest(data)) {
            val title=if(language.rtl)"90+ SCORE · اختبار الاتصال" else "90+ SCORE · Connection test"
            val body=if(language.rtl)"الإشعار ده وصل من السيرفر لجهازك." else "This notification reached your device from the server."
            val target=Intent(context,NativeMainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            if(post(context,NativeGoalCopy(title,body,body,true),language,data.getValue("tag"),target,true,null)) {
                app.edit().putLong("nativeGoalTestReceivedAt",System.currentTimeMillis()).apply()
            }
            return
        }
        val event=parseNativeWorkerGoal(data,language,hide) ?: return
        synchronized(lock) {
            val p=context.getSharedPreferences("native_goal_delivery_v1",Context.MODE_PRIVATE)
            val seen=runCatching{JSONObject(p.getString("seen","{}") ?: "{}")}.getOrElse{JSONObject()}
            val now=System.currentTimeMillis()
            val fresh=recentGoalReceipts(seen.keys().asSequence().associateWith{seen.optLong(it,0L)},now)
            if(event.dedupe in fresh)return
            val intent=Intent(context,NativeMainActivity::class.java).setAction(ACTION).setData(Uri.parse(event.route))
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            if(post(context,event.copy,language,event.dedupe,intent,false,null)) {
                val next=JSONObject()
                fresh.entries.take(179).forEach{next.put(it.key,it.value)}
                next.put(event.dedupe,now)
                p.edit().putString("seen",next.toString()).commit()
            }
        }
    }

    private fun post(context:Context,copy:NativeGoalCopy,language:NativeLanguage,tag:String,intent:Intent,
                     demo:Boolean,portrait:Bitmap?):Boolean {
        if(PreviewMatchNotification.needsPermission(context))return false
        val manager=context.getSystemService(NotificationManager::class.java) ?: return false
        if(!manager.areNotificationsEnabled())return false
        val channel=if(demo) SAMPLE_CHANNEL else if(copy.hidden) NotificationSounds.channelId("general")
            else NotificationSounds.channelId("goal")
        if(Build.VERSION.SDK_INT>=26) {
            if(demo) manager.createNotificationChannel(NotificationChannel(channel,
                if(language.rtl)"تجربة إشعار الهدف" else "Goal notification preview",NotificationManager.IMPORTANCE_DEFAULT))
            else NotificationSounds.installChannels(context)
            if(manager.getNotificationChannel(channel)?.importance==NotificationManager.IMPORTANCE_NONE)return false
        }
        val target=PendingIntent.getActivity(context,tag.hashCode(),intent,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        fun builder():Notification.Builder=if(Build.VERSION.SDK_INT>=26) Notification.Builder(context,channel) else {
            @Suppress("DEPRECATION")
            Notification.Builder(context)
        }
        val generic=if(language.rtl)"تحديث مباراة" else "Match update"
        val public=builder().setSmallIcon(R.drawable.ic_notification).setContentTitle(generic)
            .setVisibility(Notification.VISIBILITY_PUBLIC).build()
        val b=builder().setSmallIcon(R.drawable.ic_notification).setColor(BRAND_COLOR)
            .setContentTitle(copy.title).setContentText(copy.compact).setSubText("90+ SCORE")
            .setStyle(Notification.BigTextStyle().bigText(copy.expanded))
            .setContentIntent(target).setAutoCancel(true).setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE).setPublicVersion(public)
            .setCategory(Notification.CATEGORY_EVENT).setShowWhen(true)
        val styled=NativeGoalCards.apply(context,b,copy,language)
        if(!copy.hidden && !styled) b.setLargeIcon(portrait ?: BitmapFactory.decodeResource(context.resources,R.drawable.korazol_icon))
        if(intent.data!=null) {
            @Suppress("DEPRECATION")
            b.addAction(Notification.Action.Builder(null,if(language.rtl)"افتح المباراة" else "Open match",target).build())
        }
        if(Build.VERSION.SDK_INT<26 && !demo && !copy.hidden) b.setSound(NotificationSounds.soundUri(context,"goal"))
        return try { manager.notify(tag,90032,b.build());true } catch(_:SecurityException){false}
    }
}
