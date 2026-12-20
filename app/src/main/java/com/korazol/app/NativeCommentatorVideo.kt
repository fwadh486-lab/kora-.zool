package com.korazol.app

import android.content.Context
import android.graphics.*
import android.media.*
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.math.*

private const val CLIP_W=432
private const val CLIP_H=768
private const val MIME="video/avc"
private const val FLEX=MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible
private const val PLANAR=MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Planar
private const val SEMI=MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar

private fun clipEncoder():Pair<MediaCodec,Int> {
    val choices=MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
    for(info in choices) {
        if(!info.isEncoder || !info.supportedTypes.any{it.equals(MIME,true)})continue
        val cap=runCatching{info.getCapabilitiesForType(MIME)}.getOrNull() ?: continue
        if(!cap.videoCapabilities.areSizeAndRateSupported(CLIP_W,CLIP_H,COMMENTATOR_FPS.toDouble())) continue
        for(pixelFormat in listOf(FLEX,PLANAR,SEMI).filter { it in cap.colorFormats }) {
            val settings=MediaFormat.createVideoFormat(MIME,CLIP_W,CLIP_H).apply{
                setInteger(MediaFormat.KEY_COLOR_FORMAT,pixelFormat)
                setInteger(MediaFormat.KEY_FRAME_RATE,COMMENTATOR_FPS)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL,1)
                setInteger(MediaFormat.KEY_BIT_RATE,1_500_000)
            }
            val encoder=runCatching{MediaCodec.createByCodecName(info.name)}.getOrNull() ?: continue
            try {
                encoder.configure(settings,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE)
                encoder.start()
                return encoder to pixelFormat
            } catch(_:Exception){ encoder.release() }
        }
    }
    throw IOException("No compatible H.264 encoder")
}

private class CommentatorArt(context:Context,private val goal:CommentatorGoal) {
    val bitmap=Bitmap.createBitmap(CLIP_W,CLIP_H,Bitmap.Config.ARGB_8888)
    private val background=Bitmap.createBitmap(CLIP_W,CLIP_H,Bitmap.Config.ARGB_8888)
    private val base=Canvas(background)
    private val canvas=Canvas(bitmap)
    private val p=Paint(Paint.ANTI_ALIAS_FLAG)
    private val plain=if(goal.arabic) ResourcesCompat.getFont(context,R.font.ninety_cairo_regular)
        ?:Typeface.DEFAULT else Typeface.DEFAULT
    private val bold=if(goal.arabic) ResourcesCompat.getFont(context,R.font.ninety_cairo_semibold)
        ?:Typeface.DEFAULT_BOLD else Typeface.DEFAULT_BOLD
    private val ink=0xfff7f8fb.toInt()
    private val muted=0xffb2c3d5.toInt()
    private val gold=0xfff4ca68.toInt()
    private val dark=0xff152230.toInt()
    private val number=Typeface.create("sans-serif-condensed",Typeface.BOLD)
    private fun loc(a:String,b:String)=if(goal.arabic)a else b
    private fun rect(c:Canvas,x:Float,y:Float,r:Float,b:Float,round:Float,color:Int) {
        p.color=color;c.drawRoundRect(x,y,r,b,round,round,p)
    }
    private fun latin(c:Canvas,text:String,x:Float,baseline:Float,size:Float,color:Int) {
        p.typeface=number;p.textSize=size;p.color=color;p.textAlign=Paint.Align.CENTER
        c.drawText(text,x,baseline,p)
    }
    private fun words(c:Canvas,text:String,left:Float,centerY:Float,width:Int,size:Float,color:Int,heavy:Boolean=false,maxLines:Int=1) {
        val s=TextPaint(Paint.ANTI_ALIAS_FLAG).apply{this.color=color;textSize=size;typeface=if(heavy)bold else plain}
        val layout=StaticLayout.Builder.obtain(text,0,text.length,s,width)
            .setTextDirection(if(goal.arabic) TextDirectionHeuristics.FIRSTSTRONG_RTL else TextDirectionHeuristics.FIRSTSTRONG_LTR)
            .setAlignment(Layout.Alignment.ALIGN_CENTER).setMaxLines(maxLines)
            .setEllipsize(android.text.TextUtils.TruncateAt.END).setIncludePad(false).build()
        c.save();c.translate(left,centerY-layout.height*.5f);layout.draw(c);c.restore()
    }
    init {
        p.shader=LinearGradient(0f,0f,400f,790f,intArrayOf(0xff0d1420.toInt(),0xff202835.toInt(),0xff101820.toInt()),null,Shader.TileMode.CLAMP)
        base.drawRect(0f,0f,432f,768f,p);p.shader=null
        p.style=Paint.Style.STROKE;p.strokeWidth=1f;p.color=0xff344757.toInt()
        base.drawRoundRect(27f,101f,405f,650f,22f,22f,p);base.drawLine(27f,365f,405f,365f,p)
        base.drawCircle(216f,365f,54f,p);p.style=Paint.Style.FILL
        rect(base,27f,34f,122f,65f,9f,gold);latin(base,"90+ SCORE",74.5f,55f,14f,dark)
        words(base,loc("تعليق مشجّع","Fan commentary"),264f,49f,140,15f,muted)
        words(base,loc("خليك المعلّق","Be the Commentator"),24f,110f,384,34f,ink,true)
        words(base,loc("الهدف حصل. التعليق عليك.","Your voice. Your goal reaction."),26f,154f,380,19f,gold)
        rect(base,27f,191f,405f,431f,19f,0xff233142.toInt())
        rect(base,148f,206f,284f,245f,12f,gold)
        words(base,loc("هدف، الدقيقة ","Goal, minute ")+goal.minute,153f,224f,126,16f,dark,true)
        val left=if(goal.arabic)goal.away else goal.home
        val right=if(goal.arabic)goal.home else goal.away
        val leftScore=goal.score?.let { if(goal.arabic)it.away else it.home }
        val rightScore=goal.score?.let { if(goal.arabic)it.home else it.away }
        words(base,left,36f,330f,132,18f,ink,true,2)
        words(base,right,264f,330f,132,18f,ink,true,2)
        if(leftScore!=null && rightScore!=null) {
            latin(base,leftScore,149f,303f,56f,if(left==goal.team)gold else ink)
            latin(base,"–",216f,299f,30f,muted)
            latin(base,rightScore,283f,303f,56f,if(right==goal.team)gold else ink)
        } else words(base,loc("النتيجة عند الهدف غير متاحة","Score at the goal unavailable"),35f,277f,362,17f,muted)
        words(base,goal.scorer.ifBlank { goal.team },38f,391f,356,23f,gold,true,2)
        rect(base,27f,476f,405f,681f,19f,0xff14202e.toInt())
        words(base,loc("تعليق بصوت المشجّع","Recorded by the fan"),42f,520f,348,22f,ink,true)
        words(base,loc("مقطع من 90+ SCORE","A 90+ SCORE fan clip"),40f,714f,352,16f,muted)
    }
    fun draw(frame:Int,count:Int,levels:List<Int>) {
        canvas.drawBitmap(background,0f,0f,null)
        val t=frame.toFloat()/max(1,count-1)
        val point=t*(levels.size-1).coerceAtLeast(0)
        val floor=point.toInt()
        fun amp(i:Int):Float=sqrt((levels.getOrNull(i) ?:0).coerceIn(0,32767)/32767f)
        val amount=amp(floor)+(amp(floor+1)-amp(floor))*(point-floor)
        for(i in 0 until 38) {
            val x=61f+i*8.2f
            val swell=(.55f+.45f*abs(sin(i*.51f+frame*.24f)))
            val h=3f+37f*amount*swell
            rect(canvas,x,578f-h,x+3.5f,578f+h,2f,gold)
        }
        rect(canvas,58f,643f,374f,646f,2f,0xff406074.toInt())
        rect(canvas,58f,643f,58f+316f*t,646f,2f,gold)
    }
    fun release(){bitmap.recycle();background.recycle()}
}

private class ClipYuv {
    private val pixels=IntArray(CLIP_W*CLIP_H)
    private val y=ByteArray(pixels.size)
    private val u=ByteArray(pixels.size/4)
    private val v=ByteArray(pixels.size/4)
    private val uv=ByteArray(pixels.size/2)
    fun convert(src:Bitmap) {
        src.getPixels(pixels,0,CLIP_W,0,0,CLIP_W,CLIP_H)
        for(row in 0 until CLIP_H)for(col in 0 until CLIP_W) {
            val i=row*CLIP_W+col;val rgb=pixels[i]
            val r=rgb shr 16 and 255;val g=rgb shr 8 and 255;val b=rgb and 255
            y[i]=(((66*r+129*g+25*b+128) shr 8)+16).toByte()
            if(row%2==0 && col%2==0) {
                val j=(row/2)*(CLIP_W/2)+col/2
                u[j]=(((-38*r-74*g+112*b+128) shr 8)+128).toByte()
                v[j]=(((112*r-94*g-18*b+128) shr 8)+128).toByte()
            }
        }
    }
    fun input(codec:MediaCodec,index:Int,format:Int) {
        if(format==FLEX) {
            val image=codec.getInputImage(index) ?: throw IOException("Encoder input planes unavailable")
            val planes=image.planes
            for((id,bytes) in listOf(y,u,v).withIndex()) {
                val plane=planes[id];val buffer=plane.buffer
                val width=if(id==0)CLIP_W else CLIP_W/2
                val height=if(id==0)CLIP_H else CLIP_H/2
                val origin=buffer.position()
                for(row in 0 until height) {
                    if(plane.pixelStride==1) {
                        buffer.position(origin+row*plane.rowStride)
                        buffer.put(bytes,row*width,width)
                    } else for(col in 0 until width)
                        buffer.put(origin+row*plane.rowStride+col*plane.pixelStride,bytes[row*width+col])
                }
            }
            // Codec owns the Image. Queuing this input slot invalidates it.
        } else {
            val target=codec.getInputBuffer(index) ?: throw IOException("Encoder input unavailable")
            target.clear();target.put(y)
            if(format==PLANAR){target.put(u);target.put(v)}
            else {
                for(i in u.indices){uv[2*i]=u[i];uv[2*i+1]=v[i]};target.put(uv)
            }
        }
    }
}

internal suspend fun buildCommentatorVideo(context:Context,goal:CommentatorGoal,voice:File,
    levels:List<Int>,output:File):Unit=withContext(Dispatchers.Default) {
    val extractor=MediaExtractor()
    var encoder:MediaCodec?=null
    var mux:MediaMuxer?=null
    var art:CommentatorArt?=null
    var completed=false
    try {
        extractor.setDataSource(voice.absolutePath)
        val audio=(0 until extractor.trackCount).firstOrNull{
            extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)=="audio/mp4a-latm"
        } ?: throw IOException("Missing AAC recording")
        val audioFormat=extractor.getTrackFormat(audio)
        val duration=audioFormat.getLong(MediaFormat.KEY_DURATION)
        val frames=commentatorFrameCount(duration) ?: throw IOException("Invalid recording length")
        extractor.selectTrack(audio)
        val audioOrigin=extractor.sampleTime.takeIf{it>=0} ?: throw IOException("Empty recording")
        val (codec,pixelFormat)=clipEncoder();encoder=codec
        val writer=MediaMuxer(output.absolutePath,MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);mux=writer
        val audioTrack=writer.addTrack(audioFormat)
        val graphics=CommentatorArt(context,goal);art=graphics
        val yuv=ClipYuv()
        val info=MediaCodec.BufferInfo()
        var videoTrack=-1
        var frame=0
        var endedInput=false
        var endedOutput=false
        var count=0
        var lastActivity=android.os.SystemClock.elapsedRealtime()
        while(!endedOutput) {
            ensureActive()
            if(android.os.SystemClock.elapsedRealtime()-lastActivity>4_500) throw IOException("Encoder stalled")
            if(!endedInput) {
                val index=codec.dequeueInputBuffer(5_000)
                if(index>=0) {
                    if(frame<frames) {
                        graphics.draw(frame,frames,levels)
                        yuv.convert(graphics.bitmap);yuv.input(codec,index,pixelFormat)
                        codec.queueInputBuffer(index,0,CLIP_W*CLIP_H*3/2,frame*1_000_000L/COMMENTATOR_FPS,0);frame++
                    } else {
                        codec.queueInputBuffer(index,0,0,frames*1_000_000L/COMMENTATOR_FPS,MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        endedInput=true
                    }
                    lastActivity=android.os.SystemClock.elapsedRealtime()
                }
            }
            when(val index=codec.dequeueOutputBuffer(info,if(endedInput) 15_000 else 0)) {
                MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    check(videoTrack<0)
                    videoTrack=writer.addTrack(codec.outputFormat);writer.start()
                    lastActivity=android.os.SystemClock.elapsedRealtime()
                }
                else -> if(index>=0) {
                    try {
                        val buffer=codec.getOutputBuffer(index)
                        if(info.size>0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG==0) {
                            check(videoTrack>=0 && buffer!=null)
                            buffer.position(info.offset);buffer.limit(info.offset+info.size)
                            writer.writeSampleData(videoTrack,buffer,info);count++
                        }
                        endedOutput=info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM!=0
                    } finally { codec.releaseOutputBuffer(index,false) }
                    lastActivity=android.os.SystemClock.elapsedRealtime()
                }
            }
        }
        check(count>0)
        val audioBuffer=ByteBuffer.allocateDirect(128*1024)
        var audioCount=0
        while(true) {
            ensureActive()
            audioBuffer.clear()
            val bytes=extractor.readSampleData(audioBuffer,0)
            if(bytes<0)break
            val pts=extractor.sampleTime-audioOrigin
            if(pts<0 || pts>duration+100_000)break
            info.set(0,bytes,pts,if(extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC!=0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
            writer.writeSampleData(audioTrack,audioBuffer,info);audioCount++
            extractor.advance()
        }
        check(audioCount>0)
        writer.stop()
        completed=true
    } finally {
        runCatching{extractor.release()}
        runCatching{encoder?.stop()};runCatching{encoder?.release()}
        runCatching{mux?.release()};art?.release()
        if(!completed)output.delete()
    }
}
