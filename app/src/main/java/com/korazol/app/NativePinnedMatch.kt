package com.korazol.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.UUID
import java.util.Locale
import java.util.Date
import java.text.SimpleDateFormat

internal data class PinCopy(val title:String,val status:String,val event:String)

internal fun pinnedCopy(match:Match, progress:SourceMatchProgress?, event:Moment?, ar:Boolean, hidden:Boolean, now:Long):PinCopy {
    val league=if (ar) NativeLanguage.AR else NativeLanguage.EN
    val title=league.team(match.home)+" × "+league.team(match.away)
    if(hidden)return PinCopy(title,if(ar)"المباراة مثبّتة · النتيجة مخفية" else "Match pinned · score hidden","")
    if(progress==null || now-progress.observedAt !in -60_000L..MATCH_CLOCK_FRESH_MS)
        return PinCopy(title,if(ar)"في انتظار تحديث موثوق" else "Waiting for a verified update","")
    val pause=when (clockPauseLabel(progress.state)) {
        "بين الشوطين" -> if(ar)"بين الشوطين" else "Half-time"
        "استراحة الوقت الإضافي" -> if(ar)"استراحة الوقت الإضافي" else "Extra-time break"
        "ركلات الترجيح" -> if(ar)"ركلات الترجيح" else "Penalty shootout"
        "توقفت مؤقتاً" -> if(ar)"توقفت مؤقتاً" else "Temporarily interrupted"
        else -> null
    }
    val clock=pause ?: progress.clock?.let(::officialClock) ?: (if(ar)"مباشر" else "Live")
    // Keep each score explicitly beside its team name; never mirror labels independently in RTL.
    val scores=progress.score?.let{Regex("""^(\d{1,2})\s*-\s*(\d{1,2})$""").matchEntire(it)}?.groupValues
    val status=if(scores==null) clock else listOf(
        clock,
        league.team(match.home)+" "+scores[1],
        league.team(match.away)+" "+scores[2]
    ).joinToString(" · ")
    val moment=event?.takeIf{it.type in setOf("هدف","هدف ملغى","مراجعة VAR")}
    val label=when(moment?.type){
        "هدف"->if(ar)"هدف" else "Goal"
        "هدف ملغى"->if(ar)"هدف ملغى" else "Goal disallowed"
        "مراجعة VAR"->if(ar)"مراجعة VAR" else "VAR review"
        else -> ""
    }
    val line=if(moment==null) "" else listOfNotNull(
        officialClock(moment.minute), label,
        moment.person.takeIf{it.isNotBlank()}?.let(league::player),
        moment.assist.takeIf{moment.type=="هدف"&&it.isNotBlank()}?.let{
            (if(ar)"صناعة: " else "Assist: ")+league.player(it)
        }
    ).joinToString(" · ")
    return PinCopy(title,status,line)
}

internal fun pinnedTerminal(progress:SourceMatchProgress):Boolean {
    val name=progress.state.uppercase(Locale.ROOT)
    return progress.phase=="finished" || progress.phase=="other" && name in setOf(
        "PST","CANC","ABD","STATUS_POSTPONED","STATUS_CANCELED","STATUS_CANCELLED","STATUS_ABANDONED"
    )
}

internal object NativePinnedMatch {
    private const val PREFS="native_single_match_pin_v1"
    private const val KEY="session"
    private const val OPEN_ACTION="com.korazol.app.action.OPEN_PINNED_MATCH"
    private const val CHANNEL="ninety_pinned_match_silent_v1"
    private const val NOTIFICATION=90038
    private const val PERIODIC=90039
    private const val NOW=90040
    private const val MAX_PIN=4*60*60_000L
    private val lock=Any()

    private data class State(val token:String,val started:Long,val match:Match,
        val progress:SourceMatchProgress?,val event:Moment?)
    private fun preferences(context:Context)=context.getSharedPreferences(PREFS,Context.MODE_PRIVATE)
    private fun appSettings(context:Context)=context.getSharedPreferences("kz",Context.MODE_PRIVATE)
    private fun notificationManager(context:Context)=context.getSystemService(NotificationManager::class.java)
    private fun scheduler(context:Context)=context.getSystemService(JobScheduler::class.java)

    private fun read(context:Context):State?=runCatching{
        val j=JSONObject(preferences(context).getString(KEY,null) ?: return null)
        val m=Match(j.getString("id"),j.getString("league"),j.getString("code"),j.getString("home"),
            j.getString("away"),"","",j.getString("date"),"","","live",j.getString("provider"),j.optString("slug"))
        val progress=j.optJSONObject("progress")?.let{
            SourceMatchProgress(it.getString("phase"),it.getString("status"),it.optString("clock").takeIf(String::isNotBlank),
                it.optString("score").takeIf(String::isNotBlank),it.getLong("time"))
        }
        val event=j.optJSONObject("event")?.let{
            Moment(it.getString("id"),it.getString("minute"),it.getString("type"),it.optString("person"),it.optBoolean("home"),it.optString("assist"))
        }
        State(j.getString("token"),j.getLong("started"),m,progress,event).takeIf{supported(m)}
    }.getOrNull()

    private fun write(context:Context,s:State) {
        val m=s.match
        val j=JSONObject().put("token",s.token).put("started",s.started).put("id",m.id).put("league",m.league)
            .put("code",m.code).put("home",m.home).put("away",m.away).put("date",m.date)
            .put("provider",m.provider).put("slug",m.sourceSlug)
        s.progress?.let{p->j.put("progress",JSONObject().put("phase",p.phase).put("status",p.state)
            .put("clock",p.clock.orEmpty()).put("score",p.score.orEmpty()).put("time",p.observedAt))}
        s.event?.let{e->j.put("event",JSONObject().put("id",e.id).put("minute",e.minute).put("type",e.type)
            .put("person",e.person).put("home",e.home).put("assist",e.assist))}
        preferences(context).edit().putString(KEY,j.toString()).apply()
    }

    fun supported(m:Match):Boolean {
        if(nativeInstant(m.date)==null || m.code !in boardLeagues || m.home.isBlank() || m.away.isBlank())return false
        return when(m.provider){
            "sportscore"->m.id.matches(Regex("ss:[A-Za-z0-9]{1,48}")) && m.sourceSlug.matches(Regex("[a-z0-9-]{1,200}"))
            "espn"->m.id.matches(Regex("[0-9]{1,16}"))
            else->false
        }
    }
    private fun same(a:Match,b:Match)=a.id==b.id&&a.code==b.code&&a.provider==b.provider&&
        nativeInstant(a.date)==nativeInstant(b.date)&&a.home==b.home&&a.away==b.away
    fun isPinned(context:Context,m:Match):Boolean=synchronized(lock) {
        read(context)?.let{same(it.match,m)&&System.currentTimeMillis()-it.started in 0L until MAX_PIN}==true
    }

    private fun clear(context:Context,token:String?=null) {
        if(token!=null&&read(context)?.token!=token)return
        preferences(context).edit().remove(KEY).apply()
        notificationManager(context)?.cancel(NOTIFICATION)
        scheduler(context)?.cancel(PERIODIC)
        scheduler(context)?.cancel(NOW)
    }

    private fun schedule(context:Context,periodic:Boolean) {
        val job=JobInfo.Builder(if(periodic) PERIODIC else NOW,ComponentName(context,NativePinnedMatchJob::class.java))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
        if(periodic) job.setPeriodic(15*60_000L)
        runCatching { scheduler(context)?.schedule(job.build()) }
    }

    fun toggle(context:Context,m:Match):Boolean=synchronized(lock) {
        val prior=read(context)
        if(prior!=null&&same(prior.match,m)){clear(context);return true}
        if(m.phase!="live" || !supported(m) || PreviewMatchNotification.needsPermission(context))return false
        val manager=notificationManager(context) ?: return false
        if(!manager.areNotificationsEnabled())return false
        val now=System.currentTimeMillis()
        val sample=m.sourceProgress?.takeIf{it.phase=="live" && now-it.observedAt in -60_000L..MATCH_CLOCK_FRESH_MS}
        val next=State(UUID.randomUUID().toString(),now,m,sample,null)
        if(!post(context,next,now))return false
        write(context,next)
        schedule(context,true)
        schedule(context,false)
        true
    }

    private fun lastMoment(d:MatchDetails?):Moment?=d?.moments.orEmpty().asReversed().filter{
        it.type in setOf("هدف","هدف ملغى","مراجعة VAR") && officialClock(it.minute)!=null
    }.maxByOrNull{
        val clock=officialClock(it.minute).orEmpty()
        val parts=clock.removeSuffix("′").split('+',':',limit=2)
        (parts[0].toIntOrNull()?:0)*100+(parts.getOrNull(1)?.toIntOrNull()?:0)
    }

    fun refresh(context:Context,m:Match,details:MatchDetails?=null)=synchronized(lock){
        val old=read(context) ?: return@synchronized
        if(!same(old.match,m))return@synchronized
        update(context,old,details?.progress ?: m.sourceProgress,lastMoment(details))
    }

    fun presentationChanged(context:Context)=synchronized(lock){
        val state=read(context) ?: return@synchronized
        val now=System.currentTimeMillis()
        if(now-state.started !in 0 until MAX_PIN || !post(context,state,now))clear(context)
    }

    @JvmStatic fun requestRefreshFromPush(context:Context,data:Map<String,String>):Unit=synchronized(lock){
        val expected=read(context) ?: return@synchronized
        val raw=data["url"] ?: return@synchronized
        val link=parseNativeMatchLink(raw) ?: return@synchronized
        val match=expected.match
        val date=nativeInstant(match.date)?.let{utcFeedDay(it.time).replace("-","")} ?: return@synchronized
        val exact=link.matches(match.id,match.code,date)
        // FCM only nudges the validated fetch, never contributes a claimed score or minute.
        if(exact)schedule(context,false)
    }

    fun cached(context:Context,intent:Intent?,link:NativeMatchLink?):Match?=synchronized(lock){
        if(intent?.action!=OPEN_ACTION || link==null)return@synchronized null
        val state=read(context) ?: return@synchronized null
        if(System.currentTimeMillis()-state.started !in 0L until MAX_PIN)return@synchronized null
        val m=state.match
        val day=nativeInstant(m.date)?.let{utcFeedDay(it.time).replace("-","")} ?: return@synchronized null
        m.takeIf{link.matches(it.id,it.code,day)}?.copy(phase="cached",status="",score="")
    }

    internal fun stopFromNotification(context:Context,token:String?)=synchronized(lock){
        if(token!=null)clear(context,token)
    }

    internal suspend fun runJob(context:Context) {
        val requested=synchronized(lock){
            val state=read(context) ?: return
            if(System.currentTimeMillis()-state.started !in 0 until MAX_PIN){clear(context,state.token);return}
            state
        }
        val detail=try{fetchMatchDetails(requested.match)}catch(e:CancellationException){throw e}
            catch(_:Exception){null}
        synchronized(lock){
            val current=read(context) ?: return
            if(current.token==requested.token)update(context,current,detail?.progress,lastMoment(detail))
        }
    }

    private fun update(context:Context,state:State,progress:SourceMatchProgress?,event:Moment?) {
        val now=System.currentTimeMillis()
        if(now-state.started !in 0 until MAX_PIN){clear(context,state.token);return}
        val fresh=progress?.takeIf{now-it.observedAt in -60_000L..MATCH_CLOCK_FRESH_MS &&
            it.observedAt >= (state.progress?.observedAt ?: Long.MIN_VALUE)}
        if(fresh!=null&&pinnedTerminal(fresh)){clear(context,state.token);return}
        if(fresh!=null&&fresh.phase=="upcoming")return
        val next=if(fresh!=null) {
            // Removing/overturning an event must not keep an out-of-date scorer beside a corrected score.
            val carried=state.event?.takeIf{fresh.score==state.progress?.score && event==null}
            state.copy(progress=fresh,event=event ?: carried)
        }else state
        if(post(context,next,now))write(context,next) else clear(context,state.token)
    }

    @Suppress("DEPRECATION")
    private fun post(context:Context,s:State,now:Long):Boolean {
        val manager=notificationManager(context) ?: return false
        if(PreviewMatchNotification.needsPermission(context) || !manager.areNotificationsEnabled())return false
        val language=NativeLanguage.fromStored(appSettings(context).getString("appLanguage","ar"))
        val hidden=appSettings(context).getBoolean("hideResultsNative",false)
        val route=PreviewMatchNotification.routeFor(s.match) ?: return false
        val open=Intent(context,NativeMainActivity::class.java).setAction(OPEN_ACTION).setData(route)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val content=PendingIntent.getActivity(context,NOTIFICATION,open,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val stopIntent=Intent(context,NativePinnedMatchStopReceiver::class.java).setData(Uri.parse("ninety-pin:"+s.token))
        val stop=PendingIntent.getBroadcast(context,NOTIFICATION,stopIntent,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val copy=pinnedCopy(s.match,s.progress,s.event,language.rtl,hidden,now)
        val verified=s.progress?.takeIf{!hidden&&now-it.observedAt in -60_000L..MATCH_CLOCK_FRESH_MS}
        val time=verified?.let {
            (if(language.rtl)"آخر تحديث: " else "Verified at: ")+SimpleDateFormat("HH:mm",language.locale).format(Date(it.observedAt))
        }
        val text=listOfNotNull(copy.status,copy.event.takeIf{it.isNotBlank()},time).joinToString("\n")
        val builder=if(Build.VERSION.SDK_INT>=26){
            val channel=NotificationChannel(CHANNEL,"90+ SCORE · "+if(language.rtl)"المباراة المثبّتة" else "Pinned match",
                NotificationManager.IMPORTANCE_LOW)
            channel.setSound(null,null);channel.enableVibration(false);channel.enableLights(false);channel.setShowBadge(false)
            manager.createNotificationChannel(channel)
            if(manager.getNotificationChannel(CHANNEL)?.importance==NotificationManager.IMPORTANCE_NONE)return false
            Notification.Builder(context,CHANNEL).setTimeoutAfter((s.started+MAX_PIN-now).coerceAtLeast(1))
        }else Notification.Builder(context)
        builder.setSmallIcon(R.drawable.ic_notification).setColor(NINETY_NOTIFICATION_GOLD).setContentTitle(copy.title).setContentText(copy.status)
            .setStyle(Notification.BigTextStyle().bigText(text)).setCategory(Notification.CATEGORY_STATUS)
            .setOnlyAlertOnce(true).setOngoing(true).setAutoCancel(false).setShowWhen(verified!=null)
            .setWhen(verified?.observedAt ?: now).setVisibility(Notification.VISIBILITY_PRIVATE)
            .setContentIntent(content).setDeleteIntent(stop)
            .addAction(Notification.Action.Builder(null,if(language.rtl)"إيقاف التثبيت" else "Unpin",stop).build())
            .setPriority(Notification.PRIORITY_LOW).setSound(null).setVibrate(null).setDefaults(0)
        return try{manager.notify(NOTIFICATION,builder.build());true}catch(_:SecurityException){false}
    }
}

/** Android's scheduler is best effort in the background, not a minute-by-minute timer. */
class NativePinnedMatchJob:JobService(){
    private val running=mutableMapOf<Int,Job>()
    override fun onStartJob(params:JobParameters):Boolean {
        running.remove(params.jobId)?.cancel()
        val job=CoroutineScope(Dispatchers.Main).launch {
            try{NativePinnedMatch.runJob(this@NativePinnedMatchJob)}
            catch(e:CancellationException){throw e}
            finally{ if(running[params.jobId]===coroutineContext[Job]){
                running.remove(params.jobId);jobFinished(params,false)
            } }
        }
        running[params.jobId]=job
        return true
    }
    override fun onStopJob(params:JobParameters):Boolean{
        running.remove(params.jobId)?.cancel()
        return false
    }
}

class NativePinnedMatchStopReceiver:BroadcastReceiver(){
    override fun onReceive(context:Context,intent:Intent){
        val data=intent.data?.takeIf{it.scheme=="ninety-pin"} ?: return
        NativePinnedMatch.stopFromNotification(context,data.schemeSpecificPart)
    }
}
