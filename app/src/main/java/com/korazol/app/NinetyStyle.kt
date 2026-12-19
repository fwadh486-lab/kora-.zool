package com.korazol.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal object Ninety {
    val bg=Color(0xFF0D0F10)
    val surface=Color(0xFF171A1D)
    val panel=Color(0xFF1D2024)
    val scorePlate=Color(0xFF111416)
    val line=Color(0xFF343940)
    val ink=Color(0xFFF5F5F3)
    val subtle=Color(0xFFB8C0C7)
    val gold=Color(0xFFE8B93E)
    val goldBg=Color(0xFF382D18)
    val goldInk=Color(0xFF171105)
    val live=Color(0xFFFF9399)
    val liveBg=Color(0xFF372125)
    val shapes=Shapes(
        extraSmall=RoundedCornerShape(7.dp), small=RoundedCornerShape(10.dp),
        medium=RoundedCornerShape(14.dp),large=RoundedCornerShape(18.dp),extraLarge=RoundedCornerShape(24.dp)
    )
    val colors=darkColorScheme(
        primary=gold,onPrimary=goldInk,primaryContainer=goldBg,onPrimaryContainer=gold,
        secondary=gold,secondaryContainer=goldBg,onSecondaryContainer=gold,
        background=bg,onBackground=ink,surface=surface,onSurface=ink,
        surfaceVariant=panel,onSurfaceVariant=subtle,outline=line,outlineVariant=line,error=live
    )
}

@Composable
internal fun NinetyBrand(modifier:Modifier=Modifier) {
    androidx.compose.runtime.CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(modifier,verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)) {
            Text("90+",modifier=Modifier.background(Ninety.gold,RoundedCornerShape(8.dp)).padding(horizontal=7.dp,vertical=3.dp),
                color=Ninety.goldInk,fontSize=17.sp,fontWeight=FontWeight.Black)
            Text("SCORE",color=Ninety.ink,fontSize=16.sp,letterSpacing=1.sp,fontWeight=FontWeight.Black)
        }
    }
}

@Composable
internal fun NinetyNavIcon(index:Int) {
    val color=LocalContentColor.current
    Canvas(Modifier.size(21.dp)) {
        val w=size.width; val h=size.height
        val st=1.6.dp.toPx()
        fun line(x:Float,y:Float,a:Float,b:Float)=drawLine(color,Offset(x*w,y*h),Offset(a*w,b*h),strokeWidth=st,cap=StrokeCap.Round)
        when(index) {
            0 -> {
                drawRoundRect(color,Offset(w*.13f,h*.20f),Size(w*.74f,h*.68f),
                    CornerRadius(w*.12f),style=Stroke(st))
                line(.31f,.12f,.31f,.28f); line(.69f,.12f,.69f,.28f)
                line(.16f,.43f,.84f,.43f)
                drawCircle(color,radius=st*.77f,center=Offset(w*.50f,h*.64f))
            }
            1 -> {
                drawCircle(color,w*.36f,Offset(w*.50f,h*.50f),style=Stroke(st))
                drawCircle(color,w*.11f,Offset(w*.50f,h*.50f))
            }
            2 -> {
                val p=Path()
                for(i in 0..9) {
                    val a=(i*36-90)*Math.PI/180
                    val r=if(i%2==0) .43f else .21f
                    val x=w*(.5f+r*kotlin.math.cos(a).toFloat())
                    val y=h*(.5f+r*kotlin.math.sin(a).toFloat())
                    if(i==0)p.moveTo(x,y)else p.lineTo(x,y)
                }
                p.close()
                drawPath(p,color,style=Stroke(st))
            }
            3 -> {
                drawCircle(color,w*.27f,Offset(w*.43f,h*.43f),style=Stroke(st))
                line(.63f,.63f,.85f,.85f)
            }
            else -> {
                line(.17f,.27f,.83f,.27f); line(.17f,.50f,.83f,.50f); line(.17f,.73f,.83f,.73f)
            }
        }
    }
}
