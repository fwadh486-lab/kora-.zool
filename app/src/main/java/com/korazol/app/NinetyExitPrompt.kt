package com.korazol.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

@Composable
internal fun NinetyExitPrompt(keepWatching:()->Unit,exit:()->Unit) {
    val rtl=LocalLayoutDirection.current==LayoutDirection.Rtl
    val arrow=Ninety.gold
    Dialog(onDismissRequest=keepWatching,properties=DialogProperties(
        dismissOnBackPress=true,dismissOnClickOutside=true,usePlatformDefaultWidth=false
    )) {
        Box(Modifier.fillMaxWidth().padding(horizontal=24.dp),contentAlignment=Alignment.Center) {
            Surface(Modifier.widthIn(max=360.dp).fillMaxWidth(),
                shape=RoundedCornerShape(23.dp),color=Ninety.surface,contentColor=Ninety.ink,
                border=BorderStroke(1.dp,Ninety.line),shadowElevation=12.dp) {
                Column(Modifier.fillMaxWidth().padding(start=16.dp,end=16.dp,top=22.dp,bottom=17.dp),
                    horizontalAlignment=Alignment.CenterHorizontally) {
                    Surface(Modifier.size(46.dp),shape=RoundedCornerShape(15.dp),color=Ninety.goldBg) {
                        Box(contentAlignment=Alignment.Center) {
                            Canvas(Modifier.size(26.dp)) {
                                fun line(x:Float,y:Float,a:Float,b:Float) = drawLine(
                                    arrow,Offset((if(rtl)x else 1f-x)*size.width,y*size.height),
                                    Offset((if(rtl)a else 1f-a)*size.width,b*size.height),
                                    strokeWidth=2.dp.toPx(),cap=StrokeCap.Round)
                                line(.58f,.18f,.87f,.18f)
                                line(.87f,.18f,.87f,.82f)
                                line(.87f,.82f,.58f,.82f)
                                line(.69f,.50f,.13f,.50f)
                                line(.13f,.50f,.33f,.30f)
                                line(.13f,.50f,.33f,.70f)
                            }
                        }
                    }
                    Spacer(Modifier.height(13.dp))
                    LText("تأكيد الخروج",Modifier.semantics{heading()},Ninety.ink,22.sp,FontWeight.Bold,TextAlign.Center)
                    Spacer(Modifier.height(5.dp))
                    LText("تقدر ترجع تتابع المباريات في أي وقت.",color=Ninety.subtle,fontSize=13.sp,textAlign=TextAlign.Center)
                    Spacer(Modifier.height(19.dp))
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(9.dp),
                        verticalAlignment=Alignment.CenterVertically) {
                        val shape=RoundedCornerShape(12.dp)
                        Button(onClick=keepWatching,modifier=Modifier.weight(1.8f).heightIn(min=48.dp),shape=shape,
                            contentPadding=PaddingValues(horizontal=7.dp,vertical=8.dp),
                            colors=ButtonDefaults.buttonColors(containerColor=Ninety.brandGold,contentColor=Ninety.goldInk)) {
                            LText("واصل المتابعة",color=Ninety.goldInk,fontSize=14.sp,fontWeight=FontWeight.Bold,textAlign=TextAlign.Center)
                        }
                        OutlinedButton(onClick=exit,modifier=Modifier.weight(1f).heightIn(min=48.dp),shape=shape,
                            border=BorderStroke(1.dp,Ninety.line),contentPadding=PaddingValues(horizontal=5.dp,vertical=8.dp),
                            colors=ButtonDefaults.outlinedButtonColors(contentColor=Ninety.ink)) {
                            LText("خروج",color=Ninety.ink,fontSize=14.sp,fontWeight=FontWeight.Bold,textAlign=TextAlign.Center)
                        }
                    }
                }
            }
        }
    }
}
