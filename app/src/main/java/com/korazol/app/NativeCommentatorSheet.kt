package com.korazol.app

import android.Manifest
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

class CommentatorClipProvider:FileProvider()

private fun sweepFanClips(dir:File) {
    val cutoff=System.currentTimeMillis()-24*60*60*1000L
    dir.listFiles()?.filter{it.isFile && it.name.startsWith("90Plus-") && it.lastModified()<cutoff}?.forEach{it.delete()}
}

@Suppress("DEPRECATION")
@Composable
internal fun NativeCommentatorSheet(goal:CommentatorGoal,lifecycle:Lifecycle,close:()->Unit) {
    val context=LocalContext.current
    val app=context.applicationContext
    val scope=rememberCoroutineScope()
    val language=LocalNativeLanguage.current
    fun tr(ar:String,en:String)=if(language.rtl)ar else en
    val voiceDir=remember { File(app.cacheDir,"fan-voice-private").apply{mkdirs()} }
    val clipDir=remember { File(app.cacheDir,"fan-clip-shared").apply{mkdirs()} }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var voice by remember { mutableStateOf<File?>(null) }
    var video by remember { mutableStateOf<File?>(null) }
    var elapsed by remember { mutableLongStateOf(0L) }
    var started by remember { mutableLongStateOf(0L) }
    var level by remember { mutableFloatStateOf(0f) }
    val samples=remember { mutableListOf<Int>() }
    var exporting by remember { mutableStateOf(false) }
    var handedOff by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf("") }
    var player by remember { mutableStateOf<VideoView?>(null) }
    var permissionPending by remember { mutableStateOf(false) }

    fun discardRecording() {
        val active=recorder
        recorder=null
        runCatching{active?.setOnInfoListener(null)}
        runCatching{active?.release()}
        voice?.delete();voice=null
        elapsed=0;level=0f
    }

    fun renderRecording() {
        val active=recorder ?: return
        recorder=null
        val captured=voice
        val measured=SystemClock.elapsedRealtime()-started
        val stopped=runCatching{ active.setOnInfoListener(null);active.stop() }.isSuccess
        runCatching{active.release()}
        if(!stopped || captured==null || measured<COMMENTATOR_MIN_MS || !captured.isFile || captured.length()<1024) {
            captured?.delete();voice=null
            problem=tr("التسجيل قصير أو ما اكتمل. جرّب تاني.","The recording was too short or incomplete. Try again.")
            return
        }
        val output=runCatching{File.createTempFile("90Plus-fan-", ".mp4",clipDir)}.getOrElse {
            captured.delete();voice=null
            problem=tr("ما قدرنا نجهّز ملف الفيديو.","Couldn’t create the video file.")
            return
        }
        val volume=samples.toList()
        exporting=true
        scope.launch {
            try {
                buildCommentatorVideo(app,goal,captured,volume,output)
                video=output;handedOff=false
            } catch(e:CancellationException) {
                output.delete();throw e
            } catch(_:Exception) {
                output.delete()
                problem=tr("ما قدرنا نصدّر الفيديو على الجوال ده. جرّب تسجيل تاني.","Couldn’t export the clip on this phone. Try recording again.")
            } finally {
                captured.delete()
                voice=null;exporting=false
            }
        }
    }

    fun startRecording() {
        if(recorder!=null || exporting || !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))return
        val target=runCatching { File.createTempFile("90Plus-voice-", ".m4a",voiceDir) }.getOrNull()
        if(target==null){problem=tr("ما قدرنا نفتح ملف تسجيل.","Couldn’t open a recording file.");return}
        voice=target;problem="";elapsed=0;level=0f;samples.clear()
        var active:MediaRecorder?=null
        try {
            val created=if(Build.VERSION.SDK_INT>=31) MediaRecorder(context) else MediaRecorder()
            active=created
            created.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioChannels(1)
                setAudioSamplingRate(44_100)
                setAudioEncodingBitRate(96_000)
                // Failsafe only. The UI finalizes the clip at 10 s, before the recorder stops itself.
                setMaxDuration((COMMENTATOR_MAX_MS+1_000).toInt())
                setOutputFile(target.absolutePath)
                prepare();start()
            }
            started=SystemClock.elapsedRealtime();recorder=created
        } catch(_:Exception) {
            runCatching { active?.release() };target.delete();voice=null
            problem=tr("الميكروفون ما اشتغل. راجع الإذن أو جرّب تاني.","Couldn’t start the microphone. Check permission and try again.")
        }
    }

    val askPermission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permissionPending=false
        if(granted && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) startRecording()
        else if(granted) problem=tr("الميكروفون اتفعّل. اضغط ابدأ التسجيل.","Microphone access allowed. Tap Start recording.")
        else problem=tr("إذن الميكروفون مطلوب للتسجيل. ممكن تسمح بيهو من إعدادات الجوال.","Recording needs microphone access. You can allow it in Android settings.")
    }

    LaunchedEffect(Unit){sweepFanClips(voiceDir);sweepFanClips(clipDir)}
    LaunchedEffect(recorder) {
        val active=recorder ?: return@LaunchedEffect
        while(recorder===active) {
            elapsed=SystemClock.elapsedRealtime()-started
            val amplitude=runCatching{active.maxAmplitude}.getOrDefault(0)
            samples.add(amplitude);level=(amplitude/32767f).coerceIn(0f,1f)
            if(elapsed>=COMMENTATOR_MAX_MS) {renderRecording();break}
            delay(48)
        }
    }
    DisposableEffect(lifecycle) {
        val observer=LifecycleEventObserver { _,event ->
            if(event==Lifecycle.Event.ON_PAUSE) {
                if(recorder!=null) {
                    discardRecording()
                    problem=tr("وقفنا التسجيل لمن طلعت من الشاشة.","Recording stopped when you left the screen.")
                }
                runCatching{player?.pause()}
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer);discardRecording()
            runCatching{player?.stopPlayback()}
            if(!handedOff)video?.delete()
        }
    }

    Dialog(onDismissRequest=close) {
        Surface(shape=RoundedCornerShape(22.dp),color=Ninety.surface) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement=Arrangement.spacedBy(11.dp)) {
                Text(tr("خليك المعلّق","Be the Commentator"),color=Ninety.ink,fontSize=22.sp,fontWeight=FontWeight.Bold)
                Text(tr("هدف ","Goal · ")+goal.team+" · "+goal.minute,
                    color=Ninety.gold,fontSize=14.sp,fontWeight=FontWeight.SemiBold)
                if(exporting) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(tr("بنجهّز الفيديو على جوالك…","Making the clip on your phone…"),color=Ninety.subtle,fontSize=13.sp)
                } else if(video!=null) {
                    val file=video!!
                    key(file.absolutePath) {
                        AndroidView(factory={ctx ->
                            VideoView(ctx).apply {
                                contentDescription=tr("معاينة التعليق","Commentary preview")
                                setVideoPath(file.absolutePath)
                                setOnPreparedListener { p -> p.seekTo(1) }
                                setOnErrorListener { _,_,_ ->
                                    problem=tr("معاينة الفيديو ما اشتغلت.","Couldn’t play the preview.");true
                                }
                                player=this
                            }
                        },modifier=Modifier.fillMaxWidth().height(288.dp).clip(RoundedCornerShape(10.dp))
                            .background(Color(0xff121923)),onRelease={v -> v.stopPlayback();if(player===v)player=null})
                    }
                    Button(onClick={player?.start()},modifier=Modifier.fillMaxWidth()) {
                        Text(tr("شغّل المعاينة","Play preview"))
                    }
                    Button(onClick={
                        runCatching {
                            player?.pause()
                            val uri=FileProvider.getUriForFile(context,context.packageName+".commentator",file)
                            val intent=Intent(Intent.ACTION_SEND).setType("video/mp4")
                                .putExtra(Intent.EXTRA_STREAM,uri)
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply {
                                    clipData=ClipData.newUri(context.contentResolver,"90+ SCORE",uri)
                                }
                            context.startActivity(Intent.createChooser(intent,tr("شارك تعليقك","Share your commentary")))
                            handedOff=true
                        }.onFailure{problem=tr("ما قدرنا نفتح المشاركة.","Couldn’t open the share sheet.")}
                    },modifier=Modifier.fillMaxWidth()) { Text(tr("شارك الفيديو","Share video")) }
                    TextButton(onClick={
                        runCatching{player?.stopPlayback()}
                        if(!handedOff)file.delete()
                        video=null;handedOff=false;problem=""
                    }){Text(tr("سجّل من جديد","Record again"))}
                } else if(recorder!=null) {
                    Text(tr("بنسجّل صوتك…","Recording your voice…")+" "+(elapsed/1000).coerceIn(0,10)+"/10",
                        color=Ninety.live,fontWeight=FontWeight.SemiBold)
                    LinearProgressIndicator(progress={ (elapsed/10_000f).coerceIn(0f,1f) },modifier=Modifier.fillMaxWidth())
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                        Text(tr("مستوى الصوت","Voice level"),color=Ninety.subtle,fontSize=11.sp)
                        Spacer(Modifier.width(10.dp))
                        LinearProgressIndicator(progress={level},modifier=Modifier.weight(1f),color=Ninety.gold)
                    }
                    Button(onClick=::renderRecording,enabled=elapsed>=COMMENTATOR_MIN_MS,modifier=Modifier.fillMaxWidth()) {
                        Text(tr("وقّف وعاين","Stop and preview"))
                    }
                } else {
                    Text(tr("علّق بصوتك لحد ١٠ ثواني. التسجيل على جوالك بس، والمشاركة باختيارك.",
                        "Record up to 10 seconds. Your recording stays on your phone unless you choose to share."),
                        color=Ninety.subtle,fontSize=13.sp)
                    Button(enabled=!permissionPending,onClick={
                        if(ContextCompat.checkSelfPermission(context,Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)startRecording()
                        else {permissionPending=true;askPermission.launch(Manifest.permission.RECORD_AUDIO)}
                    },modifier=Modifier.fillMaxWidth()) { Text(tr("ابدأ التسجيل","Start recording")) }
                }
                if(problem.isNotBlank()) Text(problem,color=Ninety.live,fontSize=12.sp)
                TextButton(onClick=close){Text(tr("إغلاق","Close"))}
            }
        }
    }
}
