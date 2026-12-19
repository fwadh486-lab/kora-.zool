package com.korazol.app

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.withTimeoutOrNull

internal const val PITCH_INTRO_MS=1_000
internal const val PITCH_INTRO_MAX_MS=1_100L

internal fun showNinetyIntro(restored:Boolean,launcher:Boolean,fromMatchLink:Boolean,animationScale:Float):Boolean =
    !restored && launcher && !fromMatchLink && animationScale.isFinite() && animationScale>0f

private fun grow(value:Float):Float {
    val t=value.coerceIn(0f,1f)
    return t*t*(3f-2f*t)
}

@Composable
internal fun NinetyPitchIntro(onFinished:()->Unit) {
    val track=remember { Animatable(0f) }
    val close by rememberUpdatedState(onFinished)
    val bg=Ninety.bg
    val panel=Ninety.leaguePanel
    val line=Ninety.outline
    val gold=Ninety.brandGold
    val labelColor=Ninety.subtle
    val rtl=LocalNativeLanguage.current.rtl
    LaunchedEffect(Unit) {
        withTimeoutOrNull(PITCH_INTRO_MAX_MS) {
            track.animateTo(1f,tween(durationMillis=PITCH_INTRO_MS,easing=LinearEasing))
        }
        close()
    }
    BackHandler { close() }
    Box(Modifier.fillMaxSize().background(bg).clearAndSetSemantics { contentDescription="90+ SCORE" }
        .pointerInput(Unit) {
            awaitPointerEventScope { while(true) awaitPointerEvent().changes.forEach { it.consume() } }
        },contentAlignment=Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val t=track.value
            val pitch=grow(t/.67f)
            val center=Offset(size.width/2f,size.height/2f)
            val w=size.width*.73f
            val h=w*.64f
            val left=center.x-w/2f
            val top=center.y-h/2f
            val stroke=Stroke(1.1.dp.toPx())
            drawRect(Brush.radialGradient(listOf(panel.copy(alpha=.34f),bg),center,radius=w*1.08f))
            val boundary=line.copy(alpha=.55f*pitch)
            drawRoundRect(boundary,Offset(left,top),Size(w,h),CornerRadius(11.dp.toPx()),style=stroke)
            drawLine(boundary,Offset(center.x,top),Offset(center.x,top+h*pitch),stroke.width)
            val area=w*.136f
            for(x in listOf(left,left+w-area)) {
                drawRect(boundary,Offset(x,center.y-h*.195f),Size(area,h*.39f),style=stroke)
            }
            val r=h*.232f
            drawArc(gold.copy(alpha=.80f*pitch),-90f,360f*pitch,false,Offset(center.x-r,center.y-r),
                Size(r*2,r*2),style=stroke)
        }
        Box(Modifier.graphicsLayer {
            val reveal=grow((track.value-.27f)/.52f)
            alpha=reveal
            scaleX=1.35f + reveal*.12f
            scaleY=1.35f + reveal*.12f
            translationY=(1f-reveal)*6.dp.toPx()
        }) { NinetyBrand() }
        Text(if(rtl) "كرة القدم، لحظة بلحظة" else "Football, moment by moment",
            modifier=Modifier.offset(y=126.dp).graphicsLayer { alpha=grow((track.value-.58f)/.28f) },
            color=labelColor,fontSize=12.sp)
    }
}
