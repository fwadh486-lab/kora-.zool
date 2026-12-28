package com.korazol.app

import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/** Widget copies are independently validated; never use the unverified Match.score. */
internal data class WidgetFixtureKey(
    val provider:String,val code:String,val id:String,val date:String,val home:String,val away:String
)
private fun widgetKey(m:Match)=WidgetFixtureKey(m.provider,m.code,m.id,m.date,m.home,m.away)
internal fun sameWidgetFixture(a:Match,b:Match):Boolean=widgetKey(a)==widgetKey(b)

internal data class WidgetScoreCopy(
    val leftName:String,val rightName:String,val leftLogo:String,val rightLogo:String,
    val centre:String,val status:String,val verifiedAt:String?,val live:Boolean
)

internal fun widgetProgress(match:Match,prior:SourceMatchProgress?,next:SourceMatchProgress?,now:Long):SourceMatchProgress? {
    fun acceptable(p:SourceMatchProgress)=p.observedAt>0 && p.observedAt<=now+60_000L &&
        p.phase in setOf("live","upcoming","finished","other") &&
        (p.phase!="upcoming" || match.phase!="live") &&
        (p.phase=="finished" || match.phase!="finished")
    val old=prior?.takeIf(::acceptable)
    val candidate=next?.takeIf(::acceptable) ?: return old
    if(old!=null&&(candidate.observedAt<old.observedAt || old.phase=="finished"&&candidate.phase!="finished" ||
            old.phase=="live"&&candidate.phase=="upcoming"))return old
    return candidate
}

/** Display clock/score only from last genuinely observed sample, never a guessed live minute.
 * The timestamp remains directly on every card because the launcher may defer widget refresh. */
internal fun scoreWidgetCopy(match:Match,progress:SourceMatchProgress?,language:NativeLanguage,hidden:Boolean,now:Long):WidgetScoreCopy {
    val ar=language.rtl
    val p=widgetProgress(match,null,progress,now)
    val verifiedAt=p?.let { SimpleDateFormat("HH:mm",language.locale).format(Date(it.observedAt)) }
    fun copy(centre:String,status:String,live:Boolean=false):WidgetScoreCopy = WidgetScoreCopy(
        language.team(if(ar)match.away else match.home),language.team(if(ar)match.home else match.away),
        if(ar)match.awayLogo else match.homeLogo,if(ar)match.homeLogo else match.awayLogo,centre,status,verifiedAt,live
    )
    val kickoff=nativeInstant(match.date)?.time
    val phase=p?.phase ?: match.phase
    if(phase=="upcoming" && kickoff!=null) {
        if(kickoff<=now)return copy("—",if(ar)"انتظار تأكيد البداية" else "Awaiting kickoff confirmation")
        val eta=SimpleDateFormat("EEE HH:mm",language.locale).format(Date(kickoff))
        val minutes=(kickoff-now+59_999L)/60_000L
        // Relative text is explicitly a snapshot, not an exact continuous timer.
        val status=if(minutes in 1..45 && p!=null && now-p.observedAt in -60_000L..MATCH_CLOCK_FRESH_MS)
            if(ar)"باقي $minutes د عند التحديث" else "$minutes min as of update"
        else if(ar)"موعد البداية" else "Scheduled kickoff"
        return copy(eta,status)
    }
    if(hidden)return copy("—",if(ar)"النتيجة مخفية" else "Score hidden")
    if(p==null)return copy("—",if(ar)"انتظار تحديث موثوق" else "Awaiting verified data")
    val fresh=now-p.observedAt in -60_000L..MATCH_CLOCK_FRESH_MS
    // Once stale, no live score or match minute is presented on the next render.
    // The launcher may keep the old render on-screen; every score includes its as-of timestamp.
    if(!fresh && p.phase!="finished")return copy("—",if(ar)"البيانات غير محدثة" else "Data not up to date")
    val sides=p.score?.let { Regex("^(\\d{1,2})\\s*-\\s*(\\d{1,2})$").matchEntire(it)?.groupValues }
    val centre=if(sides!=null && p.phase in setOf("live","finished"))
        if(ar)"${sides[2]} : ${sides[1]}" else "${sides[1]} : ${sides[2]}"
    else "—"
    if(p.phase=="finished")return copy(centre,if(ar)"انتهت المباراة" else "Full-time")
    val pause=clockPauseLabel(p.state)
    val label=when(pause){
        "بين الشوطين"->if(ar)pause else "Half-time"
        "استراحة الوقت الإضافي"->if(ar)pause else "Extra-time break"
        "ركلات الترجيح"->if(ar)pause else "Penalties"
        "تأجلت"->if(ar)pause else "Postponed"
        "أُلغيت"->if(ar)pause else "Cancelled"
        "توقفت مؤقتاً"->if(ar)pause else "Interrupted"
        else->null
    }
    return if(p.phase=="live")copy(centre,label ?: (p.clock?.let(::officialClock)
        ?.let { if(ar)"مباشر $it" else "Live $it" } ?: if(ar)"مباشر" else "Live"),true)
    else copy("—",label ?: if(ar)"انتظار تحديث موثوق" else "Awaiting verified data")
}

/**
 * Opt-in Android AppWidgets. Selection belongs to the watch list; the widget never
 * silently selects other matches, enrolls for push, creates a foreground service,
 * or asks for an unnecessary permission. The launcher/JobScheduler owns timing.
 */
internal object NativeScoreWidget {
    const val OPEN_ACTION="com.korazol.app.action.OPEN_WATCH_WIDGET"
    internal const val REFRESH_ACTION="com.korazol.app.action.REFRESH_SCORE_WIDGET"
    private const val PERIODIC=90051
    private const val IMMEDIATE=90052
    private val lock=Any()
    private val cache=linkedMapOf<WidgetFixtureKey,SourceMatchProgress>()
    private val logos=linkedMapOf<String,Bitmap>()
    private val failedLogos=linkedMapOf<String,Long>()
    private var lastRequest=0L
    private val fetching=AtomicBoolean(false)

    private fun providers(context:Context)=listOf(
        ComponentName(context,NativeSingleScoreWidget::class.java) to 1,
        ComponentName(context,NativeDoubleScoreWidget::class.java) to 2)
    private fun manager(context:Context)=AppWidgetManager.getInstance(context)
    private fun scheduler(context:Context)=context.getSystemService(JobScheduler::class.java)
    private fun selected(context:Context)=NativeMultiWatch.selectList(context).distinctBy(::widgetKey)
        .take(if(manager(context).getAppWidgetIds(ComponentName(context,NativeDoubleScoreWidget::class.java)).isNotEmpty())2 else 1)
    private fun installed(context:Context)=providers(context).any { (component,_) ->
        manager(context).getAppWidgetIds(component).isNotEmpty()
    }

    /** Synchronous redraw (bounded layouts/cache, no I/O) then best-effort refresh. */
    fun refreshAll(context:Context):Unit=synchronized(lock){
        val ctx=context.applicationContext
        if(!installed(ctx)) {
            scheduler(ctx)?.cancel(PERIODIC)
            scheduler(ctx)?.cancel(IMMEDIATE)
            cache.clear();logos.clear();failedLogos.clear();lastRequest=0L
            return@synchronized
        }
        redraw(ctx)
        val selections=selected(ctx)
        if(selections.isEmpty()){
            scheduler(ctx)?.cancel(PERIODIC)
            scheduler(ctx)?.cancel(IMMEDIATE)
            return@synchronized
        }
        val existing=scheduler(ctx)?.getPendingJob(PERIODIC)
        if(existing==null)schedule(ctx,true)
        nudge(ctx)
    }

    fun onBoardMatches(context:Context,matches:List<Match>):Unit=synchronized(lock){
        val ctx=context.applicationContext
        if(!installed(ctx))return@synchronized
        val now=System.currentTimeMillis()
        for(m in selected(ctx)){
            val incoming=matches.singleOrNull{sameWidgetFixture(it,m)} ?: continue
            val merged=widgetProgress(m,cache[widgetKey(m)],incoming.sourceProgress,now)
            if(merged!=null)cache[widgetKey(m)]=merged
        }
        redraw(ctx)
    }

    @JvmStatic fun requestRefreshFromPush(context:Context,data:Map<String,String>):Unit=synchronized(lock){
        val ctx=context.applicationContext
        if(!installed(ctx))return@synchronized
        val link=parseNativeMatchLink(data["url"]) ?: return@synchronized
        // A push is a nudge only and never contributes its own score/minute.
        if(selected(ctx).any { m ->
            val day=nativeInstant(m.date)?.let { utcFeedDay(it.time).replace("-","") } ?: return@any false
            link.matches(m.id,m.code,day)
        })nudge(ctx)
    }

    internal fun manualRefresh(context:Context):Unit=synchronized(lock){
        if(installed(context)){
            redraw(context)
            if(selected(context).isNotEmpty())nudge(context)
        }
    }

    private fun schedule(context:Context,periodic:Boolean){
        val builder=JobInfo.Builder(if(periodic)PERIODIC else IMMEDIATE,
            ComponentName(context,NativeScoreWidgetJob::class.java))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
        if(periodic)builder.setPeriodic(TimeUnit.MINUTES.toMillis(15))
        runCatching{scheduler(context)?.schedule(builder.build())}
    }
    private fun nudge(context:Context){
        val now=SystemClock.elapsedRealtime()
        if(lastRequest!=0L && now-lastRequest<60_000L)return
        if(scheduler(context)?.getPendingJob(IMMEDIATE)!=null)return
        lastRequest=now
        schedule(context,false)
    }

    internal suspend fun runJob(context:Context)=withContext(Dispatchers.IO){
        if(!fetching.compareAndSet(false,true))return@withContext
        try{
        val targets=synchronized(lock){if(installed(context))selected(context) else emptyList()}
        for(m in targets){
            val now=System.currentTimeMillis()
            // Do not repeatedly poll a distant future fixture or a confirmed old final.
            val progress=synchronized(lock){widgetProgress(m,m.sourceProgress,cache[widgetKey(m)],now)}
            val kickoff=nativeInstant(m.date)?.time
            if(NativePinnedMatch.supported(m) && kickoff!=null && now-kickoff in -PIN_PREMATCH_MS..TimeUnit.HOURS.toMillis(8)
                && progress?.phase!="finished"){
                val details=try{fetchMatchDetails(m)}catch(e:CancellationException){throw e}catch(_:Exception){null}
                synchronized(lock){
                    if(installed(context) && selected(context).any{sameWidgetFixture(it,m)}){
                        val p=widgetProgress(m,widgetProgress(m,m.sourceProgress,cache[widgetKey(m)],System.currentTimeMillis()),
                            details?.progress,System.currentTimeMillis())
                        if(p!=null)cache[widgetKey(m)]=p
                    }
                }
            }
            for(url in listOf(m.homeLogo,m.awayLogo))loadLogo(context,url)
            synchronized(lock){if(installed(context))redraw(context)}
        }
        }finally{fetching.set(false)}
    }

    private fun loadLogo(context:Context,url:String){
        if(!allowedReminderCrest(url))return
        val allowed=synchronized(lock){
            installed(context)&&logos[url]==null&&(failedLogos[url]?.let{SystemClock.elapsedRealtime()-it>300_000L} ?: true)
        }
        if(!allowed)return
        val bitmap=runCatching{widgetLogo(url)}.getOrNull()
        synchronized(lock){
            if(!installed(context)||selected(context).none{it.homeLogo==url||it.awayLogo==url})return@synchronized
            if(bitmap==null){
                failedLogos[url]=SystemClock.elapsedRealtime()
                while(failedLogos.size>8)failedLogos.remove(failedLogos.keys.first())
            }else{
                logos[url]=bitmap;failedLogos.remove(url)
                while(logos.size>8)logos.remove(logos.keys.first())
            }
        }
    }
    private fun widgetLogo(url:String):Bitmap?{
        if(!allowedReminderCrest(url))return null
        val deadline=SystemClock.elapsedRealtime()+2_500L
        val conn=URL(url).openConnection() as HttpURLConnection
        conn.instanceFollowRedirects=false;conn.connectTimeout=1200;conn.readTimeout=1200
        try{
            if(conn.responseCode!=200 || conn.contentLength>200_000)return null
            val bytes=conn.inputStream.use{input->
                val buffer=ByteArray(4096);val out=ByteArrayOutputStream()
                while(SystemClock.elapsedRealtime()<deadline){
                    val n=input.read(buffer)
                    if(n<0)return@use out.toByteArray()
                    if(out.size()+n>200_000)return null
                    out.write(buffer,0,n)
                }
                null
            } ?: return null
            val opts=BitmapFactory.Options().apply{inJustDecodeBounds=true}
            BitmapFactory.decodeByteArray(bytes,0,bytes.size,opts)
            if(opts.outWidth !in 16..768 || opts.outHeight !in 16..768)return null
            val sample=BitmapFactory.decodeByteArray(bytes,0,bytes.size,
                BitmapFactory.Options().apply{inSampleSize=if(maxOf(opts.outWidth,opts.outHeight)>256)2 else 1}) ?: return null
            val factor=(96f/maxOf(sample.width,sample.height)).coerceAtMost(1f)
            return Bitmap.createScaledBitmap(sample,(sample.width*factor).toInt().coerceAtLeast(1),
                (sample.height*factor).toInt().coerceAtLeast(1),true)
        }finally{conn.disconnect()}
    }

    private fun redraw(context:Context){
        val prefs=context.getSharedPreferences("kz",Context.MODE_PRIVATE)
        val language=NativeLanguage.fromStored(prefs.getString("appLanguage","ar"))
        val hidden=prefs.getBoolean("hideResultsNative",false)
        val chosen=selected(context)
        cache.keys.retainAll(chosen.map(::widgetKey).toSet())
        if(hidden)cache.clear()
        val now=System.currentTimeMillis()
        providers(context).forEach{(provider,limit)->
            val ids=manager(context).getAppWidgetIds(provider)
            for(id in ids){
                val views=RemoteViews(context.packageName,R.layout.widget_score_root)
                val open=PendingIntent.getActivity(context,91000+id,Intent(context,NativeMainActivity::class.java)
                    .setAction(Intent.ACTION_MAIN).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                views.setOnClickPendingIntent(R.id.widget_brand,open)
                views.setOnClickPendingIntent(R.id.widget_empty,open)
                views.setTextViewText(R.id.widget_empty,if(language.rtl)"اختر مباريات من لوحة المتابعة" else "Choose matches in your watch list")
                views.setViewVisibility(R.id.widget_empty,if(chosen.isEmpty())View.VISIBLE else View.GONE)
                views.setContentDescription(R.id.widget_refresh,if(language.rtl)"تحديث النتائج" else "Refresh scores")
                val refresh=PendingIntent.getBroadcast(context,92000+id,Intent().setComponent(provider)
                    .setAction(REFRESH_ACTION).setData(Uri.parse("ninety-widget:refresh/$id")),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                views.setOnClickPendingIntent(R.id.widget_refresh,refresh)
                views.removeAllViews(R.id.widget_matches)
                for(m in chosen.take(limit)){
                    val progress=widgetProgress(m,m.sourceProgress,cache[widgetKey(m)],now)
                    val copy=scoreWidgetCopy(m,progress,language,hidden,now)
                    val row=RemoteViews(context.packageName,if(limit==1)R.layout.widget_score_row_large else R.layout.widget_score_row_small)
                    row.setTextViewText(R.id.widget_left_name,copy.leftName)
                    row.setTextViewText(R.id.widget_right_name,copy.rightName)
                    row.setTextViewText(R.id.widget_value,copy.centre)
                    row.setTextViewText(R.id.widget_status,copy.status)
                    row.setTextColor(R.id.widget_status,if(copy.live)0xffff8093.toInt() else 0xffb5c7d0.toInt())
                    row.setTextViewText(R.id.widget_verified,copy.verifiedAt?.let{if(language.rtl)"آخر تحقق: $it" else "Verified: $it"}
                        ?: if(language.rtl)"البيانات حسب المصدر" else "From match source")
                    logos[copy.leftLogo]?.let{row.setImageViewBitmap(R.id.widget_left_crest,it)}
                    logos[copy.rightLogo]?.let{row.setImageViewBitmap(R.id.widget_right_crest,it)}
                    val route=PreviewMatchNotification.routeFor(m)
                    if(route!=null){
                        val uri=route.buildUpon().appendQueryParameter("date",nativeInstant(m.date)?.let{utcFeedDay(it.time)}
                            ?: "").build().takeIf{parseNativeMatchLink(it.toString())!=null} ?: route
                        val intent=Intent(context,NativeMainActivity::class.java).setAction(OPEN_ACTION).setData(uri)
                            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        val target=PendingIntent.getActivity(context,93000+id,intent,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                        row.setOnClickPendingIntent(R.id.widget_match_row,target)
                    }else row.setOnClickPendingIntent(R.id.widget_match_row,open)
                    views.addView(R.id.widget_matches,row)
                }
                manager(context).updateAppWidget(id,views)
            }
        }
    }
}

open class NativeSingleScoreWidget:AppWidgetProvider(){
    override fun onUpdate(context:Context,manager:AppWidgetManager,appWidgetIds:IntArray){
        NativeScoreWidget.refreshAll(context)
    }
    override fun onAppWidgetOptionsChanged(context:Context,manager:AppWidgetManager,id:Int,options:android.os.Bundle){
        NativeScoreWidget.refreshAll(context)
    }
    override fun onDeleted(context:Context,appWidgetIds:IntArray){NativeScoreWidget.refreshAll(context)}
    override fun onDisabled(context:Context){NativeScoreWidget.refreshAll(context)}
    override fun onReceive(context:Context,intent:Intent){
        if(intent.action==NativeScoreWidget.REFRESH_ACTION){NativeScoreWidget.manualRefresh(context);return}
        super.onReceive(context,intent)
        if(intent.action==Intent.ACTION_MY_PACKAGE_REPLACED)NativeScoreWidget.refreshAll(context)
    }
}
class NativeDoubleScoreWidget:NativeSingleScoreWidget()

class NativeScoreWidgetJob:JobService(){
    private val running=mutableMapOf<Int,Job>()
    override fun onStartJob(params:JobParameters):Boolean{
        running.remove(params.jobId)?.cancel()
        val job=CoroutineScope(Dispatchers.Main).launch{
            try{NativeScoreWidget.runJob(applicationContext)}finally{
                if(running[params.jobId]===coroutineContext[Job]){
                    running.remove(params.jobId)
                    jobFinished(params,false)
                }
            }
        }
        running[params.jobId]=job
        return true
    }
    override fun onStopJob(params:JobParameters):Boolean{
        running.remove(params.jobId)?.cancel()
        return false
    }
    override fun onDestroy(){running.values.forEach{it.cancel()};running.clear();super.onDestroy()}
}
