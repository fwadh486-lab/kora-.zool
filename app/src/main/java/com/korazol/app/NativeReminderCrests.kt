package com.korazol.app

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import android.os.SystemClock
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.concurrent.Executors
import org.json.JSONObject

internal fun reminderFixturePath(route:String):String? {
    val link=parseNativeMatchLink(route) ?: return null
    if(!link.id.matches(Regex("ss:[a-z0-9]{1,50}")) || link.day==null)return null
    val slug=runCatching { URI(route).rawQuery.split('&').firstOrNull{it.startsWith("slug=")}?.substringAfter('=') }.getOrNull()
        ?.takeIf{it.matches(Regex("[a-z0-9-]{1,200}"))} ?: return null
    return "/match?id=${link.id}&slug=$slug"
}

internal fun allowedReminderCrest(url:String):Boolean =
    url.length<=400 && (url.matches(Regex("https://img\\.thesports\\.com/football/team/[a-zA-Z0-9_-]+\\.(png|webp|jpg|jpeg)")) ||
        url.matches(Regex("https://a\\.espncdn\\.com/i/teamlogos/soccer/500/[0-9]+\\.png")))

internal object NativeReminderCrests {
    private val demoExecutor=Executors.newSingleThreadExecutor()
    // Single opt-in pin's bounded in-memory crest cache. Fetch only on worker IO;
    // failed logos never prevent the silent live notification from appearing.
    private val pinLock=Any()
    private var pinKey:Pair<String,String>?=null
    private var pinPair:Pair<Bitmap,Bitmap>?=null
    private var pinAttempt=0L
    fun loadPinnedPair(home:String,away:String) {
        if(home==away || !allowedReminderCrest(home) || !allowedReminderCrest(away))return
        val key=home to away
        val now=SystemClock.elapsedRealtime()
        synchronized(pinLock){
            if(pinKey==key && (pinPair!=null || now-pinAttempt<60_000L))return
            pinKey=key;pinPair=null;pinAttempt=now
        }
        val deadline=now+3500L
        val pair=runCatching {
            val h=logo(home,deadline) ?: return@runCatching null
            val a=logo(away,deadline) ?: return@runCatching null
            h to a
        }.getOrNull()
        synchronized(pinLock){if(pinKey==key)pinPair=pair}
    }
    fun pinnedTile(home:String,away:String,rtl:Boolean):Bitmap? {
        val pair=synchronized(pinLock){pinPair?.takeIf{pinKey==(home to away)}} ?: return null
        return runCatching{crestTile(pair.first,pair.second,rtl)}.getOrNull()
    }

    fun demo(context:Context,tag:String,viewTitle:String,language:NativeLanguage,home:String,away:String) {
        demoExecutor.execute { update(context.applicationContext,tag,viewTitle,language, pair={home to away}) }
    }

    fun enrich(context:Context,tag:String,title:String,route:String,language:NativeLanguage,matchKey:String) {
        val path=reminderFixturePath(route) ?: return
        val link=parseNativeMatchLink(route) ?: return
        update(context,tag,title,language,matchKey) { deadline ->
            val json=body("https://korazol-push.fwadh486.workers.dev$path",320_000,deadline,true)
                ?.let { JSONObject(it.toString(Charsets.UTF_8)) } ?: return@update null
            if(json.optString("id")!=link.id || json.optString("date").take(10).replace("-","")!=link.day)return@update null
            json.optString("homeLogo") to json.optString("awayLogo")
        }
    }

    fun demoGoal(context:Context,tag:String,copy:NativeGoalCopy,language:NativeLanguage,home:String,away:String) {
        demoExecutor.execute { updateGoal(context.applicationContext,tag,copy,language,null) { home to away } }
    }
    fun enrichGoal(context:Context,tag:String,copy:NativeGoalCopy,route:String,language:NativeLanguage,matchKey:String) {
        val path=reminderFixturePath(route) ?: return
        val link=parseNativeMatchLink(route) ?: return
        val card=copy.card ?: return
        updateGoal(context,tag,copy,language,matchKey) { deadline ->
            val json=body("https://korazol-push.fwadh486.workers.dev$path",320_000,deadline,true)
                ?.let { JSONObject(it.toString(Charsets.UTF_8)) } ?: return@updateGoal null
            if(json.optString("id")!=link.id || json.optString("date").take(10).replace("-","")!=link.day)return@updateGoal null
            val home=if(language.rtl)card.right.name else card.left.name
            val away=if(language.rtl)card.left.name else card.right.name
            if(language.team(json.optString("home"))!=home || language.team(json.optString("away"))!=away)return@updateGoal null
            json.optString("homeLogo") to json.optString("awayLogo")
        }
    }
    private fun updateGoal(context:Context,tag:String,copy:NativeGoalCopy,language:NativeLanguage,matchKey:String?,
                           pair:(Long)->Pair<String,String>?) {
        if(Build.VERSION.SDK_INT<24 || copy.hidden)return
        runCatching {
            val manager=context.getSystemService(NotificationManager::class.java) ?: return
            val title=nativeNotificationPresentation(copy,language).title
            fun active()=manager.activeNotifications.firstOrNull {
                it.tag==tag && it.id==90032 && it.notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()==title
            }
            val initial=active() ?: return
            val deadline=SystemClock.elapsedRealtime()+3500L
            val (home,away)=pair(deadline) ?: return
            if(home==away || !allowedReminderCrest(home) || !allowedReminderCrest(away))return
            val h=logo(home,deadline) ?: return
            val a=logo(away,deadline) ?: return
            val prefs=context.getSharedPreferences("kz",Context.MODE_PRIVATE)
            if(prefs.getBoolean("hideResultsNative",false) || NativeLanguage.fromStored(prefs.getString("appLanguage","ar"))!=language)return
            if(matchKey!=null && (!NativePush.allowed(context) || !NativePush.prefs(context).getBoolean("enabled",false) ||
                NativeAlertEvent.GOAL.type !in prefs.getStringSet("nativeEventTypes",NativeAlertEvent.default).orEmpty() ||
                MuteMatchReceiver.isNativeMatchMuted(context,matchKey)))return
            val current=active()?.takeIf{it.postTime==initial.postTime} ?: return
            val b=Notification.Builder.recoverBuilder(context,current.notification).setOnlyAlertOnce(true)
            if(NativeGoalCards.applyExpanded(context,b,copy,language,h to a))manager.notify(tag,90032,b.build())
        }
    }

    // The notification has already been posted with the clock fallback. Failure,
    // opt-out, muting, or a dismissed card must not introduce a second alert.
    private fun update(context:Context,tag:String,title:String,language:NativeLanguage,matchKey:String?=null,
        pair:(Long)->Pair<String,String>?) {
        if(Build.VERSION.SDK_INT<24)return
        runCatching {
            val manager=context.getSystemService(NotificationManager::class.java) ?: return
            fun active()=manager.activeNotifications.firstOrNull {
                it.tag==tag && it.id==90032 && it.notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()==title
            }
            val initial=active() ?: return
            val deadline=SystemClock.elapsedRealtime()+3_500L
            val (home,away)=pair(deadline) ?: return
            if(home==away || !allowedReminderCrest(home) || !allowedReminderCrest(away))return
            val homeBitmap=logo(home,deadline) ?: return
            val awayBitmap=logo(away,deadline) ?: return
            if(context.getSharedPreferences("kz",Context.MODE_PRIVATE).getBoolean("hideResultsNative",false))return
            if(matchKey!=null && (!NativePush.allowed(context) || !NativePush.prefs(context).getBoolean("enabled",false) ||
                NativeAlertEvent.REMINDER.type !in context.getSharedPreferences("kz",Context.MODE_PRIVATE)
                    .getStringSet("nativeEventTypes",NativeAlertEvent.default).orEmpty() || MuteMatchReceiver.isNativeMatchMuted(context,matchKey)))return
            val current=active()?.takeIf { it.postTime==initial.postTime } ?: return
            val newCard=Notification.Builder.recoverBuilder(context,current.notification)
                .setOnlyAlertOnce(true).setLargeIcon(crestTile(homeBitmap,awayBitmap,language.rtl)).build()
            manager.notify(tag,90032,newCard)
        }
    }

    private fun body(url:String,limit:Int,deadline:Long,fixture:Boolean=false):ByteArray? {
        val remaining=(deadline-SystemClock.elapsedRealtime()).coerceAtMost(1200L).toInt()
        if(remaining<=0)return null
        val conn=URL(url).openConnection() as HttpURLConnection
        try {
            conn.instanceFollowRedirects=false
            conn.connectTimeout=remaining
            conn.readTimeout=remaining
            if(fixture)conn.setRequestProperty("Origin","https://fwadh486-lab.github.io")
            if(conn.responseCode!=200 || conn.contentLength>limit)return null
            conn.inputStream.use { stream ->
                val out=ByteArrayOutputStream()
                val bytes=ByteArray(4096)
                while(SystemClock.elapsedRealtime()<deadline) {
                    val n=stream.read(bytes)
                    if(n<0)return out.toByteArray()
                    if(out.size()+n>limit)return null
                    out.write(bytes,0,n)
                }
            }
            return null
        } finally { conn.disconnect() }
    }

    private fun logo(url:String,deadline:Long):Bitmap? {
        val raw=body(url,200_000,deadline) ?: return null
        val opts=BitmapFactory.Options().apply { inJustDecodeBounds=true }
        BitmapFactory.decodeByteArray(raw,0,raw.size,opts)
        if(opts.outWidth !in 16..768 || opts.outHeight !in 16..768)return null
        return BitmapFactory.decodeByteArray(raw,0,raw.size,BitmapFactory.Options().apply {
            inSampleSize=if(maxOf(opts.outWidth,opts.outHeight)>256)2 else 1
        })
    }

    private fun crestTile(home:Bitmap,away:Bitmap,rtl:Boolean):Bitmap {
        val bitmap=Bitmap.createBitmap(144,144,Bitmap.Config.ARGB_8888)
        val canvas=Canvas(bitmap)
        val brush=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        fun draw(b:Bitmap,x:Float,y:Float) {
            brush.color=0xffe1e7ee.toInt()
            canvas.drawCircle(x,y,35f,brush)
            val scale=minOf(59f/b.width,59f/b.height)
            val w=b.width*scale/2
            val h=b.height*scale/2
            canvas.drawBitmap(b,null,RectF(x-w,y-h,x+w,y+h),brush)
        }
        draw(away,if(rtl)37f else 107f,87f)
        draw(home,if(rtl)107f else 37f,57f)
        return bitmap
    }
}
