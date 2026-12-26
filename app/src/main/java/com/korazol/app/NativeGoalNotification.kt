package com.korazol.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import com.google.firebase.FirebaseApp
import org.json.JSONArray
import org.json.JSONObject

/** Package-bound readiness: registering a different installed app in Firebase is not enough. */
internal fun nativeGoalPushReady(context:Context):Boolean {
    if(context.getString(R.string.ninety_registered_firebase_client)!=context.packageName) return false
    return FirebaseApp.getApps(context).any{it.name==FirebaseApp.DEFAULT_APP_NAME} &&
        context.resources.getIdentifier("google_app_id","string",context.packageName)!=0
}

internal fun nativeGoalPreferences(favorites:Set<String>,matches:List<Match>,language:NativeLanguage,hidden:Boolean,types:Set<String> = NativeAlertEvent.default,
    competitions:Set<String> = emptySet()):JSONObject {
    val teams=favorites.sorted().flatMap { favorite ->
        val key=arTeam(favorite)
        val aliases=matches.flatMap{listOf(it.home,it.away)}.distinct().filter{arTeam(it)==key}
        aliases.sorted().ifEmpty{listOf(NativeLanguage.EN.favorite(favorite))}
    }.distinct().take(60)
    return JSONObject().put("teams",JSONArray(teams)).put("leagues",JSONArray(competitionPushCodes(competitions)))
        .put("selectionRule","any").put("types",JSONArray(types.intersect(NativeAlertEvent.supported).sorted()))
        .put("language",language.tag).put("noSpoilers",hidden)
        .put("favoriteMatchesEnabled",false).put("allLive",false)
}

internal object NativeGoalNotification {
    private const val SAMPLE_CHANNEL="ninety_native_goal_preview"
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
        val posted=post(context,preview,language,"test:goal",intent,true,headshot)
        if(posted && !hidden) NativeReminderCrests.demoGoal(context,"test:goal",preview,language,goalDemoFixture.homeLogo,goalDemoFixture.awayLogo)
        return posted
    }

    fun postEventDemo(context:Context,language:NativeLanguage,hidden:Boolean,event:NativeAlertEvent):Boolean {
        if(event==NativeAlertEvent.GOAL) return postDemo(context,language,hidden)
        val ar=language.rtl
        val demo=if(ar) "تجريبي" else "TEST"
        val title=if(hidden) (if(ar) "تنبيه تجريبي" else "Test alert") else demo+" · "+event.label(language)
        val body=if(hidden) (if(ar) "افتح مركز المباراة لعرض التفاصيل." else "Open Match Center for details.") else
            when(event) {
                NativeAlertEvent.YELLOW,NativeAlertEvent.RED -> if(ar) "الدقيقة 67′ · لاعب تجريبي" else "67′ · Example player"
                NativeAlertEvent.SUBSTITUTION -> if(ar) "دخل: لاعب البديل\nخرج: لاعب أساسي" else "On: Example substitute\nOff: Example starter"
                NativeAlertEvent.REVIEW -> if(ar) "الحكم يراجع الحالة في الفار" else "The referee is reviewing the incident"
                NativeAlertEvent.CANCELLED -> if(ar) "أُلغي الهدف بعد المراجعة" else "Goal disallowed after review"
                NativeAlertEvent.PENALTY -> if(ar) "الحكم احتسب ركلة جزاء" else "The referee awarded a penalty"
                NativeAlertEvent.LINEUP -> if(ar) "التشكيلة الرسمية متاحة في مركز المباراة" else "The confirmed lineup is in Match Center"
                else -> if(ar) "برينتفورد × نيوكاسل" else "Brentford × Newcastle"
            }
        val route=PreviewMatchNotification.routeFor(goalDemoFixture) ?: return false
        val target=PreviewMatchNotification.cachedIntent(context,goalDemoFixture,route,includeScore=false) ?: return false
        val copy=NativeGoalCopy(title,body.lineSequence().first(),body,hidden,event=event.takeUnless { hidden })
        val tag=if(event==NativeAlertEvent.REMINDER && !hidden) "test:reminder" else "test:event"
        val posted=post(context,copy,language,tag,target,true,null)
        if(posted && tag=="test:reminder")NativeReminderCrests.demo(context,tag,
            nativeNotificationPresentation(copy,language).title,language,goalDemoFixture.homeLogo,goalDemoFixture.awayLogo)
        return posted
    }

    // Called only by Firebase's non-exported service after explicit local opt-in.
    @JvmStatic fun receive(context:Context,data:Map<String,String>) {
        if(!nativeGoalPushReady(context) || !NativePush.allowed(context) ||
            !NativePush.prefs(context).getBoolean("enabled",false))return
        val app=context.getSharedPreferences("kz",Context.MODE_PRIVATE)
        val language=NativeLanguage.fromStored(app.getString("appLanguage","ar"))
        val hide=app.getBoolean("hideResultsNative",false)
        if(validNativeGoalServerTest(data)) {
            val title=if(language.rtl)"اختبار الاتصال" else "Connection test"
            val body=if(language.rtl)"الإشعار ده وصل من السيرفر لجهازك." else "This notification reached your device from the server."
            val target=Intent(context,NativeMainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            if(post(context,NativeGoalCopy(title,body,body,false),language,data.getValue("tag"),target,true,null,connectionTest=true)) {
                app.edit().putLong("nativeGoalTestReceivedAt",System.currentTimeMillis()).apply()
            }
            return
        }
        val key=nativeAlertPreferenceKey(data["type"])
        if(key!=null && key !in app.getStringSet("nativeEventTypes",NativeAlertEvent.default).orEmpty()) return
        val event=parseNativeWorkerGoal(data,language,hide) ?: parseNativeWorkerEvent(data,language,hide) ?: return
        val matchKey=nativeAlertMatchMuteKey(event.route) ?: return
        if(MuteMatchReceiver.isNativeMatchMuted(context,matchKey)) return
        var enrichReminder=false
        var enrichGoal=false
        synchronized(lock) {
            val p=context.getSharedPreferences("native_goal_delivery_v1",Context.MODE_PRIVATE)
            val seen=runCatching{JSONObject(p.getString("seen","{}") ?: "{}")}.getOrElse{JSONObject()}
            val now=System.currentTimeMillis()
            val fresh=recentGoalReceipts(seen.keys().asSequence().associateWith{seen.optLong(it,0L)},now)
            if(event.dedupe in fresh)return
            val intent=Intent(context,NativeMainActivity::class.java).setAction(ACTION).setData(Uri.parse(event.route))
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            if(post(context,event.copy,language,event.dedupe,intent,false,null,matchKey=matchKey)) {
                val next=JSONObject()
                fresh.entries.take(179).forEach{next.put(it.key,it.value)}
                next.put(event.dedupe,now)
                p.edit().putString("seen",next.toString()).commit()
                enrichReminder=event.copy.event==NativeAlertEvent.REMINDER && !event.copy.hidden
                enrichGoal=event.copy.card!=null && !event.copy.hidden
            }
        }
        if(enrichGoal)NativeReminderCrests.enrichGoal(context,event.dedupe,event.copy,event.route,language,matchKey)
        if(enrichReminder)NativeReminderCrests.enrich(context,event.dedupe,
            nativeNotificationPresentation(event.copy,language).title,event.route,language,matchKey)
    }

    private fun eventTile(symbol:String,event:NativeAlertEvent?):Bitmap {
        val bitmap=Bitmap.createBitmap(128,128,Bitmap.Config.ARGB_8888)
        val canvas=Canvas(bitmap)
        val p=Paint(Paint.ANTI_ALIAS_FLAG)
        p.color=0xff151c24.toInt()
        canvas.drawRoundRect(0f,0f,128f,128f,26f,26f,p)
        p.color=when(event) {
            NativeAlertEvent.RED -> 0xfff5757f.toInt()
            NativeAlertEvent.YELLOW -> 0xffffd456.toInt()
            NativeAlertEvent.SUBSTITUTION, NativeAlertEvent.LINEUP -> 0xffa7e2c6.toInt()
            NativeAlertEvent.REVIEW, NativeAlertEvent.REMINDER, NativeAlertEvent.KICKOFF,
            NativeAlertEvent.HALFTIME, NativeAlertEvent.SECOND_HALF -> 0xffa7d5fd.toInt()
            NativeAlertEvent.CANCELLED -> 0xffffb6bf.toInt()
            else -> 0xffe8b93e.toInt()
        }
        if(event==NativeAlertEvent.YELLOW || event==NativeAlertEvent.RED) {
            canvas.save();canvas.rotate(12f,64f,64f)
            canvas.drawRoundRect(43f,33f,85f,95f,6f,6f,p);canvas.restore()
        } else {
            p.typeface=Typeface.create("sans-serif",Typeface.BOLD)
            p.textSize=if(symbol.length>2) 32f else 64f;p.textAlign=Paint.Align.CENTER
            canvas.drawText(symbol,64f,64f-(p.ascent()+p.descent())/2,p)
        }
        return bitmap
    }

    private fun post(context:Context,copy:NativeGoalCopy,language:NativeLanguage,tag:String,intent:Intent,
                     demo:Boolean,portrait:Bitmap?,connectionTest:Boolean=false,matchKey:String?=null):Boolean {
        if(PreviewMatchNotification.needsPermission(context))return false
        val manager=context.getSystemService(NotificationManager::class.java) ?: return false
        if(!manager.areNotificationsEnabled())return false
        val sound=copy.event?.sound ?: "goal"
        val channel=if(demo) SAMPLE_CHANNEL else if(copy.hidden) NotificationSounds.channelId("general")
            else NotificationSounds.channelId(sound)
        if(Build.VERSION.SDK_INT>=26) {
            if(demo) manager.createNotificationChannel(NotificationChannel(channel,
                if(language.rtl)"تجربة إشعارات 90+" else "90+ notification previews",NotificationManager.IMPORTANCE_DEFAULT))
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
        val view=nativeNotificationPresentation(copy,language,connectionTest)
        val b=builder().setSmallIcon(R.drawable.ic_notification).setColor(NINETY_NOTIFICATION_GOLD)
            .setContentTitle(view.title).setContentText(copy.card?.let{ val h=if(language.rtl)it.right else it.left; val a=if(language.rtl)it.left else it.right; scoreWithNamedSides(h.name,h.score,a.name,a.score,language.rtl) } ?: view.compact)
            .setStyle(Notification.BigTextStyle().setBigContentTitle(view.title).bigText(view.expanded))
            .setContentIntent(target).setAutoCancel(true).setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE).setPublicVersion(public)
            .setCategory(Notification.CATEGORY_EVENT).setShowWhen(true)
        val custom=if(view.showScoreboard) NativeGoalCards.applyExpanded(context,b,copy,language)
            else NativeGoalCards.applyEvent(context,b,copy,language,connectionTest)
        if(!copy.hidden && (!custom || copy.event==NativeAlertEvent.REMINDER)) {
            val badge=portrait ?: view.badge?.let{eventTile(it,copy.event)}
            if(badge!=null) b.setLargeIcon(badge)
        }
        if(intent.data!=null) {
            @Suppress("DEPRECATION")
            b.addAction(Notification.Action.Builder(null,if(language.rtl)"افتح المباراة" else "Open match",target).build())
        }
        if(matchKey!=null) {
            val mute=Intent(context,MuteMatchReceiver::class.java).putExtra("tag",tag)
                .putExtra("nativeMatchKey",matchKey)
            val muteTarget=PendingIntent.getBroadcast(context,tag.hashCode() xor 0x4d75,mute,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            @Suppress("DEPRECATION")
            b.addAction(Notification.Action.Builder(null,if(language.rtl)"كتم المباراة" else "Mute match",muteTarget).build())
        }
        if(Build.VERSION.SDK_INT<26 && !demo && !copy.hidden) b.setSound(NotificationSounds.soundUri(context,sound))
        return try { manager.notify(tag,90032,b.build());true } catch(_:SecurityException){false}
    }
}
