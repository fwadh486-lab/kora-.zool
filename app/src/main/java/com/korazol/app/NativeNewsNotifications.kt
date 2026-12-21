package com.korazol.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Switch
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.Executors
import java.util.concurrent.Future

internal object NativeNewsNotifications {
    private const val CHANNEL = "ninety_news_quiet_v1"
    private const val JOB = 90066
    private const val NOTIFICATION = 90067
    private const val PREFS = "native_follow_news_v1"
    private const val CAP = 2
    private val lock = Any()

    private data class Scope(
        val teams: Set<String>,
        val competitions: Set<String>,
        val language: NativeLanguage,
        val noSpoilers: Boolean
    ) {
        val matching get() = newsFollowPhrases(teams, competitions)
        // Version only determines whether a currently displayed alert is still wanted.
        fun stamp() = JSONObject()
            .put("teams",org.json.JSONArray(teams.sorted())).put("leagues",org.json.JSONArray(competitions.sorted()))
            .put("language",language.tag).put("hide",noSpoilers).toString()
    }

    private fun latestScope(context: Context): Scope {
        val p=context.getSharedPreferences("kz",Context.MODE_PRIVATE)
        return Scope(p.getStringSet("favTeams",emptySet()).orEmpty().toSet(),
            p.getStringSet("nativeFollowedCompetitions",emptySet()).orEmpty().toSet(),
            NativeLanguage.fromStored(p.getString("appLanguage","ar")),p.getBoolean("hideResultsNative",false))
    }

    private fun prefs(context: Context)=context.getSharedPreferences(PREFS,Context.MODE_PRIVATE)
    internal fun enabled(context: Context)=prefs(context).getBoolean("enabled",false)

    internal fun setEnabled(context: Context, enable: Boolean): Boolean = synchronized(lock) {
        val p=prefs(context)
        if(enable && !enabled(context)) p.edit().putBoolean("enabled",true)
            .putLong("since",System.currentTimeMillis()).apply()
        else if(!enable) p.edit().putBoolean("enabled",false).remove("since").apply()
        reconcile(context)
        enabled(context)
    }

    internal fun reconcile(context: Context):Unit = synchronized(lock) {
        val app=context.applicationContext
        val p=prefs(app)
        val scope=latestScope(app)
        val stamp=scope.stamp()
        val manager=app.getSystemService(NotificationManager::class.java)
        val scheduler=app.getSystemService(JobScheduler::class.java) ?: return@synchronized
        val canPoll=enabled(app) && !scope.noSpoilers && scope.matching.isNotEmpty() &&
            manager?.areNotificationsEnabled()==true && !PreviewMatchNotification.needsPermission(app)
        if(p.getString("scope",null)!=stamp) {
            // Never leave old language/follow/spoiler settings displayed in the notification shade.
            manager?.cancel(NOTIFICATION)
            p.edit().putString("scope",stamp).apply()
        }
        if(!canPoll) {
            runCatching { scheduler.cancel(JOB) }
            manager?.cancel(NOTIFICATION)
            return@synchronized
        }
        val spec=JobInfo.Builder(JOB,ComponentName(app,NativeFollowNewsJob::class.java))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPeriodic(3L*60*60*1000)
            .setPersisted(true)
            .build()
        runCatching { if(scheduler.getPendingJob(JOB)==null) scheduler.schedule(spec) }
        Unit
    }

    internal fun poll(context: Context) {
        val p=prefs(context)
        val before=latestScope(context)
        val now=System.currentTimeMillis()
        if (!enabled(context) || before.noSpoilers || before.matching.isEmpty() ||
            now-p.getLong("last",0L)<NEWS_SPACING_MS) return
        val source=if(before.language.rtl) FootballNewsSource.ARABIC else FootballNewsSource.ENGLISH
        val entries=try { parseNativeNewsAlerts(fetchPublicMediaXml(source.feed),source) }
            catch (_: IOException) { return } catch (_: org.xml.sax.SAXException) { return }
            catch (_: IllegalArgumentException) { return }
        if(Thread.currentThread().isInterrupted) return
        synchronized(lock) {
            val current=latestScope(context)
            if(!enabled(context) || current!=before || current.noSpoilers || Thread.currentThread().isInterrupted) return
            val at=System.currentTimeMillis()
            if(at-p.getLong("last",0L)<NEWS_SPACING_MS) return
            val day=localNewsDay(at)
            val count=if(p.getString("day",null)==day) p.getInt("count",0) else 0
            if(count>=CAP) return
            val prior=runCatching{JSONObject(p.getString("seen","{}").orEmpty())}.getOrElse{JSONObject()}
            val bounded=prior.keys().asSequence()
                .map { key->key to prior.optLong(key,0L) }.filter{ it.second in (at-3*NEWS_FRESH_MS)..at }
                .sortedByDescending{it.second}.take(39).toList()
            val candidate=freshestFollowedNews(entries,current.matching,bounded.map{it.first}.toSet(),p.getLong("since",0L),at,current.noSpoilers)
                ?:return
            if(post(context,source,candidate,current.language)) {
                val next=JSONObject()
                next.put(candidate.url,at)
                bounded.forEach{ (url,time)->next.put(url,time) }
                p.edit().putString("seen",next.toString()).putString("day",day)
                    .putInt("count",count+1).putLong("last",at).apply()
            }
        }
    }

    private fun localNewsDay(time:Long):String {
        val c=java.util.Calendar.getInstance().apply{timeInMillis=time}
        return "${c.get(java.util.Calendar.YEAR)}-${c.get(java.util.Calendar.DAY_OF_YEAR)}"
    }

    private fun post(context:Context,source:FootballNewsSource,article:NativeNewsArticle,language:NativeLanguage):Boolean {
        if(PreviewMatchNotification.needsPermission(context)) return false
        val manager=context.getSystemService(NotificationManager::class.java) ?: return false
        if(!manager.areNotificationsEnabled()) return false
        val verified=canonicalNativeNewsArticleUrl(article.url,source)?.takeIf{it==article.url} ?:return false
        val sourceName=when(source) {
            FootballNewsSource.ARABIC -> if(language.rtl) "سكاي نيوز عربية" else "Sky News Arabia"
            FootballNewsSource.ENGLISH -> "BBC Sport"
        }
        val topic=if(language.rtl) "أخبار متابعتك" else "News you follow"
        if(Build.VERSION.SDK_INT>=26) {
            manager.createNotificationChannel(NotificationChannel(CHANNEL,topic,NotificationManager.IMPORTANCE_LOW)
                .apply{setSound(null,null);enableVibration(false);setShowBadge(false)})
            if(manager.getNotificationChannel(CHANNEL)?.importance==NotificationManager.IMPORTANCE_NONE)return false
        }
        val open=Intent(Intent.ACTION_VIEW,Uri.parse(verified)).addCategory(Intent.CATEGORY_BROWSABLE)
        if(open.resolveActivity(context.packageManager)==null) return false
        val tap=PendingIntent.getActivity(context,NOTIFICATION,open,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        @Suppress("DEPRECATION")
        fun builder()=if(Build.VERSION.SDK_INT>=26) Notification.Builder(context,CHANNEL) else Notification.Builder(context)
        val compact=article.summary.takeIf { it.isNotBlank() && it!=article.title }?.take(100) ?: sourceName
        val disclosure=if(language.rtl) "$sourceName · رسم توضيحي" else "$sourceName · Illustration"
        val public=builder().setSmallIcon(R.drawable.ic_notification).setContentTitle(topic)
            .setVisibility(Notification.VISIBILITY_PUBLIC).build()
        // Draw our own editorial art rather than copying a remote headline photo.
        val art=editorialIllustration()
        val rich=Notification.BigPictureStyle().bigPicture(art)
            .setBigContentTitle(article.title)
            .setSummaryText(listOf(disclosure,article.summary.takeIf { it.isNotBlank() && it!=article.title }).filterNotNull().joinToString(" · "))
        if(Build.VERSION.SDK_INT>=31) rich.showBigPictureWhenCollapsed(true)
        val b=builder().setSmallIcon(R.drawable.ic_notification).setColor(0xfff8d77e.toInt()).setLargeIcon(art)
            .setContentTitle(article.title).setContentText(compact).setSubText(topic).setStyle(rich)
            .setContentIntent(tap).setAutoCancel(true).setOnlyAlertOnce(true).setCategory(Notification.CATEGORY_RECOMMENDATION)
            .setVisibility(Notification.VISIBILITY_PRIVATE).setPublicVersion(public).setWhen(article.published)
        if(Build.VERSION.SDK_INT<26) {
            @Suppress("DEPRECATION")
            b.setSound(null).setVibrate(null)
        }
        @Suppress("DEPRECATION")
        b.addAction(Notification.Action.Builder(null,if(language.rtl) "اقرأ الخبر" else "Read article",tap).build())
        return try { manager.notify(NOTIFICATION,b.build()); true } catch(_:SecurityException){false}
    }

    private fun editorialIllustration():Bitmap {
        val bitmap=Bitmap.createBitmap(480,250,Bitmap.Config.ARGB_8888)
        val c=Canvas(bitmap)
        val p=Paint(Paint.ANTI_ALIAS_FLAG)
        c.drawColor(0xff111c29.toInt())
        p.style=Paint.Style.STROKE;p.color=0xff73998d.toInt();p.strokeWidth=2.5f
        c.drawRoundRect(RectF(19f,27f,461f,223f),10f,10f,p)
        c.drawLine(240f,27f,240f,223f,p)
        c.drawCircle(240f,125f,40f,p)
        c.drawRect(19f,78f,74f,172f,p)
        c.drawRect(406f,78f,461f,172f,p)
        p.style=Paint.Style.FILL;p.color=0xfff8d77e.toInt()
        c.drawRoundRect(RectF(182f,93f,298f,157f),14f,14f,p)
        p.color=0xff1c2025.toInt();p.typeface=Typeface.DEFAULT_BOLD;p.textSize=37f;p.textAlign=Paint.Align.CENTER
        c.drawText("90+",240f,139f,p)
        return bitmap
    }
}

class NativeFollowNewsJob : JobService() {
    private val executor=Executors.newSingleThreadExecutor()
    private val handler=Handler(Looper.getMainLooper())
    private var task:Future<*>?=null
    private var current:JobParameters?=null
    override fun onStartJob(params:JobParameters):Boolean {
        task?.cancel(true)
        current=params
        task=executor.submit {
            try { NativeNewsNotifications.poll(applicationContext) }
            finally {
                handler.post {
                    if(current===params) {
                        current=null
                        task=null
                        jobFinished(params,false)
                    }
                }
            }
        }
        return true
    }

    override fun onStopJob(params:JobParameters):Boolean {
        if(current===params) {
            current=null
            task?.cancel(true)
            task=null
        }
        return false
    }

    override fun onDestroy() {
        task?.cancel(true)
        current=null
        executor.shutdownNow()
        super.onDestroy()
    }
}

@Composable
internal fun NativeNewsSettingsRow(hasSelection:Boolean,spoilerMode:Boolean) {
    val context=LocalContext.current
    val ar=LocalNativeLanguage.current.rtl
    val title=if(ar) "إشعارات أخبار متابعتك" else "Followed news alerts"
    var checked by remember(context){mutableStateOf(NativeNewsNotifications.enabled(context))}
    var denied by remember{mutableStateOf(false)}
    val request=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        denied=!granted
        if(granted) checked=NativeNewsNotifications.setEnabled(context,true)
    }
    fun change(value:Boolean) {
        denied=false
        if(value && PreviewMatchNotification.needsPermission(context))
            request.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        else checked=NativeNewsNotifications.setEnabled(context,value)
    }
    val hint=when {
        denied -> if(ar) "اسمح بالإشعارات من إعدادات الجوال." else "Allow notifications in phone settings."
        spoilerMode -> if(ar) "متوقفة مؤقتاً عشان وضع بدون حرق." else "Paused while scores are hidden."
        !hasSelection -> if(ar) "تابع فريق أو بطولة أول." else "Follow a team or competition first."
        else -> if(ar) "صامتة، حسب متابعتك. وقت الوصول بيعتمد على الجوال." else "Silent, based on your follows. Your phone controls timing."
    }
    PreferenceRow(icon=15,title=title,hint=hint) {
        Switch(checked=checked,enabled=hasSelection||checked,onCheckedChange=::change,
            modifier=Modifier.semantics { contentDescription=title })
    }
}
