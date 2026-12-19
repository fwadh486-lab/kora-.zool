package com.korazol.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

internal data class CoachPortrait(val asset:String,val author:String,val source:String,
    val license:String,val licenseUrl:String) {
    val uri get() = "file:///android_asset/coach-portraits/$asset"
}

private val licensedCoachPortraits = mapOf(
    "hansiflick" to CoachPortrait("hansi-flick.webp","JaflaumS05",
        "https://commons.wikimedia.org/wiki/File:Hans-Dieter_Flick_during_a_press_conference_in_April_2025_at_FC_Barcelona.jpg",
        "CC BY-SA 4.0","https://creativecommons.org/licenses/by-sa/4.0/"),
    "josemourinho" to CoachPortrait("jose-mourinho.webp","Zafer",
        "https://commons.wikimedia.org/wiki/File:Jos%C3%A9_Mourinho_20250206_(1).jpg",
        "CC BY 4.0","https://creativecommons.org/licenses/by/4.0/")
)

// Only the coach name attached to an independently verified team profile
// can select a portrait. Never match by club name or a partial name.
internal fun verifiedCoachPortrait(profile:TeamProfileFact?):CoachPortrait? =
    profile?.coachEn?.let { licensedCoachPortraits[playerNameKey(it)] }

@Composable
internal fun DashboardCoachPortrait(profile:TeamProfileFact?,onOpen:(String)->Unit) {
    val language=LocalNativeLanguage.current
    val ctx=LocalContext.current
    val portrait=verifiedCoachPortrait(profile)
    val ash=remember(portrait,ctx) { portrait?.takeIf { p->
        // If an asset is missing in a future bundle, retain the neutral avatar.
        runCatching {ctx.assets.open("coach-portraits/${p.asset}").use{it.read()!=-1}}.getOrDefault(false)
    } }
    val name=profile?.let{if(language.rtl)it.coachAr else it.coachEn}
    var credits by remember(profile,ash){mutableStateOf(false)}
    val accent=Ninety.gold
    LText("المدرب",color=Ninety.subtle,fontSize=11.sp)
    val frame=Modifier.size(49.dp).clip(CircleShape).background(Ninety.goldBg)
        .border(1.dp,Ninety.line,CircleShape)
    Box(if(ash==null)frame else frame.clickable(role=Role.Button){credits=true},
        contentAlignment=Alignment.Center) {
        Canvas(Modifier.size(26.dp)){
            val stroke=Stroke(1.5.dp.toPx())
            drawCircle(accent,radius=size.width*.18f,
                center=Offset(size.width*.5f,size.height*.29f),style=stroke)
            drawArc(accent,180f,180f,false,topLeft=Offset(size.width*.13f,size.height*.54f),
                size=Size(size.width*.74f,size.height*.65f),style=stroke)
        }
        if(ash!=null) AsyncImage(ash.uri,name,Modifier.matchParentSize(),contentScale=ContentScale.Crop)
    }
    if(profile!=null && name!=null) {
        Text(name,Modifier.clickable{onOpen(profile.source)},Ninety.ink,fontSize=13.sp,fontWeight=FontWeight.Bold)
        Text(profile.appointment,color=Ninety.subtle,fontSize=10.sp)
    } else LText("غير متوفر من المصدر",color=Ninety.subtle,fontSize=11.sp)
    if(credits && ash!=null) AlertDialog(onDismissRequest={credits=false},
        title={LText("حقوق صورة المدرب")},text={
            Column(verticalArrangement=Arrangement.spacedBy(4.dp)) {
                Text(ash.author+" · "+ash.license,color=Ninety.ink)
                LText("قصّ وتغيير حجم للصورة.",color=Ninety.subtle,fontSize=12.sp)
                TextButton(onClick={onOpen(ash.source)}){LText("مصدر الصورة")}
                TextButton(onClick={onOpen(ash.licenseUrl)}){LText("رخصة الصورة")}
            }
        },confirmButton={TextButton(onClick={credits=false}){LText("إغلاق")}})
}
