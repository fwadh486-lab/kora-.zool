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
import android.os.Bundle
import android.provider.Settings
import kotlinx.coroutines.withContext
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
internal const val PIN_PREMATCH_MS=45*60_000L
internal const val PIN_START_GRACE_MS=15*60_000L

// On Samsung, prefer the ordinary status icon unless the user selects Live Updates.
// Other Android 16+ devices retain native Live Updates by default.
internal fun pinnedStandardIcon(api:Int,manufacturer:String,chosen:Boolean?):Boolean =
    api<36 || (chosen ?: manufacturer.equals("samsung",ignoreCase=true))

internal fun pinMatchWindow(match:Match,now:Long):Boolean =
    match.phase=="live" || match.phase=="upcoming" &&
        nativeInstant(match.date)?.time?.minus(now)?.let{it in 1L..PIN_PREMATCH_MS}==true

internal fun pinnedCountdownAt(match:Match, progress:SourceMatchProgress?, now:Long):Long? =
    nativeInstant(match.date)?.time?.takeIf{it-now in 1L..PIN_PREMATCH_MS &&
        (progress?.phase=="upcoming" || progress==null && match.phase=="upcoming")}

internal fun pinnedFresh(progress:SourceMatchProgress?,now:Long):SourceMatchProgress? =
    progress?.takeIf{now-it.observedAt in -60_000L..MATCH_CLOCK_FRESH_MS}

internal fun pinnedChip(progress:SourceMatchProgress?,hidden:Boolean,now:Long):String? {
    if(hidden)return null
    val fresh=pinnedFresh(progress,now)?.takeIf{it.phase=="live"}?:return null
    val scores=Regex("""^(\d{1,2})\s*-\s*(\d{1,2})$""").matchEntire(fresh.score.orEmpty())?.groupValues
    return scores?.let{"${it[1]}–${it[2]}"} ?: if(clockPauseLabel(fresh.state)==null) fresh.clock?.let(::officialClock)?.takeIf{it.length<=7} else null
}
/** Do not extrapolate play or expose hidden minutes. The SDK chronometer is the
 * exact pre-match timer; the progress strip only reflects last verified progress. */
internal fun pinnedProgressPercent(countdown:Long?,progress:SourceMatchProgress?,hidden:Boolean,now:Long):Int? {
    if(countdown!=null&&countdown-now in 1L..PIN_PREMATCH_MS)
        return ((PIN_PREMATCH_MS-(countdown-now))*100/PIN_PREMATCH_MS).toInt().coerceIn(0,99)
    if(hidden)return null
    val p=pinnedFresh(progress,now)?.takeIf{it.phase=="live"} ?: return null
    if(clockPauseLabel(p.state)=="بين الشوطين")return 50
    if(clockPauseLabel(p.state)!=null || p.state.uppercase(Locale.ROOT) in setOf("ET","P","BT"))return null
    val official=p.clock?.let(::officialClock)?:return null
    val minute=official.substringBefore('′').substringBefore('+').substringBefore(':').toIntOrNull()?:return null
    return (minute.coerceIn(0,90)*100/90).coerceIn(0,99)
}

internal fun pinnedExpired(match:Match,progress:SourceMatchProgress?,now:Long):Boolean =
    (progress?.phase=="upcoming" || progress==null && match.phase=="upcoming") &&
        nativeInstant(match.date)?.time?.let{now>=it+PIN_START_GRACE_MS}==true


internal fun pinnedCopy(match:Match, progress:SourceMatchProgress?, event:Moment?, ar:Boolean, hidden:Boolean, now:Long):PinCopy {
    val league=if (ar) NativeLanguage.AR else NativeLanguage.EN
    val title=league.team(match.home)+" × "+league.team(match.away)
    val countdown=pinnedCountdownAt(match,progress,now)
    if(countdown!=null) {
        val scheduled=SimpleDateFormat("HH:mm",league.locale).format(Date(countdown))
        return PinCopy(title,(if(ar)"بداية المباراة · " else "Kickoff · ")+scheduled,"")
    }
    if(progress?.phase=="upcoming" || progress==null && match.phase=="upcoming")
        return PinCopy(title,if(ar)"في انتظار تأكيد البداية" else "Waiting for kickoff confirmation","")
    if(hidden)return PinCopy(title,if(progress?.phase=="finished") {
        if(ar)"انتهت · النتيجة مخفية" else "Full-time · score hidden"
    }else if(ar)"المباراة مثبّتة · النتيجة مخفية" else "Match pinned · score hidden","")
    if(progress?.phase=="finished" && progress.observedAt<=now+60_000L) {
        val p=progress
        val scores=Regex("""^(\d{1,2})\s*-\s*(\d{1,2})$""").matchEntire(p.score.orEmpty())?.groupValues
        val status=(if(ar)"انتهت" else "Full-time")+if(scores==null)"" else " · "+
            league.team(match.home)+" "+scores[1]+" · "+league.team(match.away)+" "+scores[2]
        return PinCopy(title,status,"")
    }
    val p=pinnedFresh(progress,now)
       ?: return PinCopy(title,if(ar)"في انتظار تحديث موثوق" else "Waiting for a verified update","")
    val pause=when (clockPauseLabel(p.state)) {
        "بين الشوطين" -> if(ar)"بين الشوطين" else "Half-time"
        "استراحة الوقت الإضافي" -> if(ar)"استراحة الوقت الإضافي" else "Extra-time break"
        "ركلات الترجيح" -> if(ar)"ركلات الترجيح" else "Penalty shootout"
        "توقفت مؤقتاً" -> if(ar)"توقفت مؤقتاً" else "Temporarily interrupted"
        else -> null
    }
    val clock=pause ?: p.clock?.let(::officialClock) ?: (if(ar)"مباشر" else "Live")
    // Keep each score explicitly beside its team name; never mirror labels independently in RTL.
    val scores=p.score?.let{Regex("""^(\d{1,2})\s*-\s*(\d{1,2})$""").matchEntire(it)}?.groupValues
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
    private const val ICON_CHANNEL="ninety_pinned_match_status_icon_v1"
    private const val ICON_KEY="standard_status_icon"
    private const val NOTIFICATION=90038
    private const val PERIODIC=90039
    private const val NOW=90040
    private const val CLOCK_CHECK=90041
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
            j.getString("away"),j.optString("homeLogo"),j.optString("awayLogo"),j.getString("date"),"","",j.optString("matchPhase","live"),j.getString("provider"),j.optString("slug"))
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
            .put("homeLogo",m.homeLogo.takeIf(::allowedReminderCrest).orEmpty()).put("awayLogo",m.awayLogo.takeIf(::allowedReminderCrest).orEmpty()).put("matchPhase",m.phase)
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

    fun eligible(m:Match,now:Long=System.currentTimeMillis())=supported(m)&&pinMatchWindow(m,now)
    fun standardIcon(context:Context):Boolean {
        val prefs=preferences(context)
        return pinnedStandardIcon(Build.VERSION.SDK_INT,Build.MANUFACTURER,
            if(prefs.contains(ICON_KEY))prefs.getBoolean(ICON_KEY,false) else null)
    }
    fun selectStandardIcon(context:Context,standard:Boolean):Boolean=synchronized(lock){
        val prefs=preferences(context)
        val previous=prefs.getBoolean(ICON_KEY,false).takeIf{prefs.contains(ICON_KEY)}
        prefs.edit().putBoolean(ICON_KEY,standard).apply()
        val state=read(context) ?: return@synchronized true
        val now=System.currentTimeMillis()
        if(now-state.started !in 0 until MAX_PIN || pinnedExpired(state.match,state.progress,now)){
            clear(context);return@synchronized false
        }
        val posted=post(context,state,now)
        if(!posted)prefs.edit().apply{
            if(previous==null)remove(ICON_KEY) else putBoolean(ICON_KEY,previous)
        }.apply()
        posted
    }
    fun promotionDisabled(context:Context):Boolean=Build.VERSION.SDK_INT>=36 &&
        runCatching { notificationManager(context)?.canPostPromotedNotifications()==false }.getOrDefault(false)
    /** Read our posted notification only. No notification-listener permission,
     * private data, device identifiers or telemetry are required. */
    fun diagnostic(context:Context,language:NativeLanguage):String {
        val ar=language.rtl
        val manager=notificationManager(context)
        fun value(x:Boolean?):String=when(x){
            true->if(ar)"نعم" else "Yes"
            false->if(ar)"لا" else "No"
            null->if(ar)"غير متاح" else "Unavailable"
        }
        val active=runCatching{manager?.activeNotifications?.firstOrNull{it.id==NOTIFICATION}?.notification}.getOrNull()
        if(Build.VERSION.SDK_INT<36)return (if(ar)"Android أقل من 16 · إشعار عادي: " else "Android below 16 · standard notification: ")+value(active!=null)
        val allowed=runCatching{manager?.canPostPromotedNotifications()}.getOrNull()
        val requested=active?.extras?.getBoolean("android.requestPromotedOngoing",false)
        val qualifies=runCatching{active?.hasPromotableCharacteristics()}.getOrNull()
        val promoted=active?.let{it.flags and Notification.FLAG_PROMOTED_ONGOING!=0}
        val channel=runCatching{manager?.getNotificationChannel(active?.channelId ?: if(standardIcon(context))ICON_CHANNEL else CHANNEL)?.importance}.getOrNull()
        val silentIconsHidden=runCatching{manager?.shouldHideSilentStatusBarIcons()}.getOrNull()
        if(standardIcon(context))return if(ar) listOf(
            "أيقونة 90+ العادية", "الإشعار موجود: "+value(active!=null),
            "أهمية القناة: "+(channel?.toString()?:"—"),
            "إخفاء أيقونات الإشعارات الصامتة: "+value(silentIconsHidden),
            "عرض الأيقونات حسب إعدادات شريط الحالة."
        ).joinToString("\n") else listOf(
            "90+ standard icon", "Notification posted: "+value(active!=null),
            "Channel importance: "+(channel?.toString()?:"—"),
            "Hide silent status icons: "+value(silentIconsHidden),
            "Icon visibility depends on status bar settings."
        ).joinToString("\n")
        return if(ar) listOf(
            "Android API "+Build.VERSION.SDK_INT,
            "الإشعار موجود: "+value(active!=null),
            "إذن الترقية: "+value(allowed),
            "طلب الترقية: "+value(requested),
            "معايير Android مكتملة: "+value(qualifies),
            "النظام رقّى الإشعار: "+value(promoted),
            "أهمية القناة: "+(channel?.toString()?:"—"),
            "حتى لو الترقية نعم، ظهور Now Bar بيد نظام سامسونج."
        ).joinToString("\n") else listOf(
            "Android API "+Build.VERSION.SDK_INT,
            "Notification posted: "+value(active!=null),
            "Promotion permission: "+value(allowed),
            "Promotion requested: "+value(requested),
            "Android eligible: "+value(qualifies),
            "System promoted: "+value(promoted),
            "Channel importance: "+(channel?.toString()?:"—"),
            "Even if promoted, Samsung controls Now Bar visibility."
        ).joinToString("\n")
    }
    fun promotionSettings(context:Context) {
        if(Build.VERSION.SDK_INT<36)return
        val intent=if(standardIcon(context)) Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_CHANNEL_ID,ICON_CHANNEL)
        else Intent("android.settings.APP_NOTIFICATION_PROMOTION_SETTINGS")
        intent.putExtra(Settings.EXTRA_APP_PACKAGE,context.packageName)
        runCatching{context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))}.onFailure{
            runCatching{context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE,context.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))}
        }
    }
    private fun clear(context:Context,token:String?=null,cancelNotice:Boolean=true) {
        if(token!=null&&read(context)?.token!=token)return
        preferences(context).edit().remove(KEY).apply()
        if(cancelNotice)notificationManager(context)?.cancel(NOTIFICATION)
        scheduler(context)?.cancel(PERIODIC)
        scheduler(context)?.cancel(NOW)
        scheduler(context)?.cancel(CLOCK_CHECK)
    }

    private fun schedule(context:Context,periodic:Boolean) {
        val job=JobInfo.Builder(if(periodic) PERIODIC else NOW,ComponentName(context,NativePinnedMatchJob::class.java))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
        if(periodic) job.setPeriodic(15*60_000L)
        runCatching { scheduler(context)?.schedule(job.build()) }
    }

    private fun scheduleClock(context:Context,s:State,now:Long){
        val kick=pinnedCountdownAt(s.match,s.progress,now)
        val waitingKick=if((s.progress?.phase=="upcoming" || s.progress==null && s.match.phase=="upcoming") &&
            nativeInstant(s.match.date)?.time?.let{now in it until it+PIN_START_GRACE_MS}==true) now+90_000L else null
        val due=kick?.let{it+750L} ?: waitingKick ?: pinnedFresh(s.progress,now)?.takeIf{it.phase=="live"}
            ?.let{it.observedAt+MATCH_CLOCK_FRESH_MS+1000L}
        if(due==null||due<=now){scheduler(context)?.cancel(CLOCK_CHECK);return}
        val delay=(due-now).coerceAtLeast(1000)
        val job=JobInfo.Builder(CLOCK_CHECK,ComponentName(context,NativePinnedMatchJob::class.java))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setMinimumLatency(delay).setOverrideDeadline(delay+30_000L)
        runCatching{scheduler(context)?.schedule(job.build())}
    }

    fun toggle(context:Context,m:Match):Boolean=synchronized(lock) {
        val prior=read(context)
        if(prior!=null&&same(prior.match,m)){clear(context);return true}
        if(!eligible(m) || PreviewMatchNotification.needsPermission(context))return false
        val manager=notificationManager(context) ?: return false
        if(!manager.areNotificationsEnabled())return false
        val now=System.currentTimeMillis()
        val sample=pinnedFresh(m.sourceProgress,now)?.takeIf{it.phase==m.phase}
        val next=State(UUID.randomUUID().toString(),now,m,sample,null)
        if(!post(context,next,now))return false
        write(context,next)
        schedule(context,true)
        schedule(context,false)
        scheduleClock(context,next,now)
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
        val logos=old.match.copy(
            homeLogo=m.homeLogo.takeIf(::allowedReminderCrest) ?: old.match.homeLogo,
            awayLogo=m.awayLogo.takeIf(::allowedReminderCrest) ?: old.match.awayLogo)
        update(context,old.copy(match=logos),details?.progress ?: m.sourceProgress,lastMoment(details))
    }

    fun presentationChanged(context:Context)=synchronized(lock){
        val state=read(context) ?: return@synchronized
        val now=System.currentTimeMillis()
        if(now-state.started !in 0 until MAX_PIN || pinnedExpired(state.match,state.progress,now) || !post(context,state,now))clear(context)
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
        withContext(Dispatchers.IO){NativeReminderCrests.loadPinnedPair(requested.match.homeLogo,requested.match.awayLogo)}
        synchronized(lock){
            val current=read(context) ?: return
            if(current.token==requested.token)update(context,current,detail?.progress,lastMoment(detail))
        }
    }

    private fun update(context:Context,state:State,progress:SourceMatchProgress?,event:Moment?) {
        val now=System.currentTimeMillis()
        if(now-state.started !in 0 until MAX_PIN){clear(context,state.token);return}
        val fresh=progress?.takeIf{
            (pinnedFresh(it,now)!=null || pinnedTerminal(it)&&it.observedAt<=now+60_000L) &&
                it.observedAt >= (state.progress?.observedAt ?: Long.MIN_VALUE) &&
                !(state.progress?.phase=="live" && it.phase=="upcoming") &&
                !(state.match.phase=="live" && it.phase=="upcoming")
        }
        if(fresh!=null&&pinnedTerminal(fresh)){
            // Only a confirmed final score gets a short standard notification;
            // remove the ongoing Live Update immediately, then let Android time it out.
            val final=state.copy(match=state.match.copy(phase=fresh.phase),progress=fresh,event=null)
            val shown=fresh.phase=="finished" && Build.VERSION.SDK_INT>=26 && post(context,final,now,terminal=true)
            clear(context,state.token,cancelNotice=!shown);return
        }
        val next=if(fresh!=null) {
            val carried=state.event?.takeIf{fresh.score==state.progress?.score && event==null && fresh.phase=="live"}
            state.copy(match=state.match.copy(phase=fresh.phase),progress=fresh,event=if(fresh.phase=="live")event ?: carried else null)
        }else state
        if(pinnedExpired(next.match,next.progress,now)){clear(context,state.token);return}
        if(post(context,next,now)){write(context,next);scheduleClock(context,next,now)} else clear(context,state.token)
    }

    @Suppress("DEPRECATION")
    private fun post(context:Context,s:State,now:Long,terminal:Boolean=false):Boolean {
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
        val verified=pinnedFresh(s.progress,now)?.takeIf{!hidden&&it.phase in setOf("live","finished","other")}
        val countdown=pinnedCountdownAt(s.match,s.progress,now)
        val timeout=when{terminal->90_000L;countdown!=null->minOf(s.started+MAX_PIN-now,countdown-now+45_000L);else->s.started+MAX_PIN-now}.coerceAtLeast(1L)
        val time=verified?.let {
            (if(language.rtl)"آخر تحديث: " else "Verified at: ")+SimpleDateFormat("HH:mm",language.locale).format(Date(it.observedAt))
        }
        val text=listOfNotNull(copy.status,copy.event.takeIf{it.isNotBlank()},time).joinToString("\n")
        val standard=standardIcon(context)
        val selectedChannel=if(standard)ICON_CHANNEL else CHANNEL
        val builder=if(Build.VERSION.SDK_INT>=26){
            // A blocked pin channel remains blocked until the user enables it.
            // Do not silently bypass an existing channel disable with a new ID.
            if(manager.getNotificationChannel(CHANNEL)?.importance==NotificationManager.IMPORTANCE_NONE)return false
            val channel=NotificationChannel(selectedChannel,"90+ SCORE · "+
                if(standard){if(language.rtl)"أيقونة المباراة المثبّتة" else "Pinned match icon"}
                else {if(language.rtl)"المباراة المثبّتة" else "Pinned match"},
                if(standard)NotificationManager.IMPORTANCE_DEFAULT else NotificationManager.IMPORTANCE_LOW)
            channel.setSound(null,null);channel.enableVibration(false);channel.enableLights(false);channel.setShowBadge(false)
            manager.createNotificationChannel(channel)
            if(manager.getNotificationChannel(selectedChannel)?.importance==NotificationManager.IMPORTANCE_NONE)return false
            Notification.Builder(context,selectedChannel).setTimeoutAfter(timeout)
        }else Notification.Builder(context)
        builder.setSmallIcon(R.drawable.ic_notification).setColor(NINETY_NOTIFICATION_GOLD).setContentTitle(copy.title).setContentText(copy.status)
            .setStyle(Notification.BigTextStyle().bigText(text)).setCategory(Notification.CATEGORY_STATUS)
            .setOnlyAlertOnce(true).setOngoing(!terminal).setAutoCancel(terminal)
            .setShowWhen(countdown!=null).setWhen(countdown ?: now)
            .setUsesChronometer(countdown!=null).setChronometerCountDown(countdown!=null)
            // User explicitly pinned this match. Device-level lock-screen restrictions still apply.
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(content).setDeleteIntent(stop)
            .setPriority(if(standard)Notification.PRIORITY_DEFAULT else Notification.PRIORITY_LOW).setSound(null).setVibrate(null).setDefaults(0)
        if(!terminal)builder.addAction(Notification.Action.Builder(null,if(language.rtl)"إيقاف التثبيت" else "Unpin",stop).build())
        NativeReminderCrests.pinnedTile(s.match.homeLogo,s.match.awayLogo,language.rtl)?.let{builder.setLargeIcon(it)}
        if(Build.VERSION.SDK_INT>=36 && !terminal && !standard){
            // Public Android 16 ProgressStyle is the native live-update template.
            // Samsung may still gate the Now Bar by its own device settings.
            val progress=pinnedProgressPercent(countdown,s.progress,hidden,now)
            val style=Notification.ProgressStyle()
            if(progress==null)style.setProgressIndeterminate(true) else style.setProgress(progress)
            builder.setStyle(style).setColorized(false)
            builder.setContentText(copy.status+copy.event.takeIf{it.isNotBlank()}?.let{" · "+it}.orEmpty())
            time?.let{builder.setSubText(it)}
            builder.addExtras(Bundle().apply{putBoolean("android.requestPromotedOngoing",true)})
            // Android 36.1+ exposes the public setter. Access only that public API,
            // without calling any private Samsung framework or changing system flags.
            runCatching{Notification.Builder::class.java.getMethod("setRequestPromotedOngoing",Boolean::class.javaPrimitiveType).invoke(builder,true)}
            if(countdown==null)pinnedChip(s.progress,hidden,now)?.let{builder.setShortCriticalText(it)}
        }
        return try{
            val notification=builder.build()
            if(Build.VERSION.SDK_INT>=26 && manager.activeNotifications.firstOrNull{it.id==NOTIFICATION}
                    ?.notification?.channelId?.let{it!=selectedChannel}==true)manager.cancel(NOTIFICATION)
            manager.notify(NOTIFICATION,notification);true
        }catch(_:SecurityException){false}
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
