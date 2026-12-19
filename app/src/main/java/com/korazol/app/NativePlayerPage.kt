package com.korazol.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal fun prettyPlayerRole(raw:String,language:NativeLanguage):String {
    val text=when(raw.trim().lowercase()){
        "g","gk","goalkeeper" -> "حارس مرمى"
        "d","df","defender" -> "مدافع"
        "cd","cb","central defender","centre back","center back" -> "قلب دفاع"
        "lb","ld","left back" -> "ظهير أيسر"
        "rb","rd","right back" -> "ظهير أيمن"
        "m","mf","midfielder" -> "وسط"
        "cm","central midfield","central midfielder" -> "وسط مركزي"
        "dm","defensive midfield","defensive midfielder" -> "وسط دفاعي"
        "am","attacking midfield","attacking midfielder" -> "وسط هجومي"
        "f","fw","forward" -> "مهاجم"
        "cf","st","centre forward","center forward","striker" -> "مهاجم صريح"
        "lw","left winger" -> "جناح أيسر"
        "rw","right winger" -> "جناح أيمن"
        else -> return raw
    }
    return language.text(text)
}

@Composable
internal fun NativePlayerPage(ref:NativePlayerRef,language:NativeLanguage,back:()->Unit) {
    var info by remember(ref) { mutableStateOf<NativePlayerInfo?>(null) }
    var loading by remember(ref) { mutableStateOf(true) }
    LaunchedEffect(ref) {
        loading=true
        info=fetchNativePlayerInfo(ref)
        loading=false
    }
    val facts=info?.facts
    val national=info?.history.orEmpty().filter{it.national}
    val clubs=info?.history.orEmpty().filterNot{it.national}
    val name=facts?.fullName?.ifBlank{ref.player.name} ?: ref.player.name
    val jersey=facts?.shirt?.ifBlank{ref.player.number} ?: ref.player.number
    val role=prettyPlayerRole(facts?.position?.ifBlank{ref.player.pos} ?: ref.player.pos,language)
    val club=facts?.club?.ifBlank{ref.team.name} ?: ref.team.name
    val unknown=language.text("غير متوفر من المصدر")
    val officialPhoto=nativeOpenPortrait(ref.player,ref.team)
    val photo=officialPhoto?.uri ?: ref.player.portrait.ifBlank { facts?.photo.orEmpty() }
    val uriHandler=LocalUriHandler.current
    LazyColumn(contentPadding=PaddingValues(14.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        item {
            TextButton(onClick=back){Text(language.text("رجوع"))}
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Ninety.leaguePanel).padding(14.dp),
                horizontalAlignment=Alignment.CenterHorizontally, verticalArrangement=Arrangement.spacedBy(6.dp)) {
                NativeLineupAvatar(photo,diameter=100.dp)
                Text(language.player(name),color=Ninety.ink,fontSize=21.sp,fontWeight=FontWeight.Black,textAlign=TextAlign.Center)
                if(role.isNotBlank()) Text(role,color=Ninety.gold,fontSize=13.sp)
                Text(language.team(club),color=Ninety.subtle,fontSize=12.sp)
                if(officialPhoto!=null) {
                    val credit=if(language.rtl) "الصورة: " else "Photo: "
                    val crop=if(language.rtl) "قصّ للصورة" else "Cropped"
                    TextButton(onClick={uriHandler.openUri(officialPhoto.source)}) {
                        Text(credit+officialPhoto.author+" · "+officialPhoto.taken+" · "+crop,
                            color=Ninety.subtle,fontSize=10.sp,textAlign=TextAlign.Center)
                    }
                    TextButton(onClick={uriHandler.openUri(officialPhoto.licenseUrl)}) {
                        Text(officialPhoto.license,color=Ninety.subtle,fontSize=10.sp)
                    }
                }
            }
        }
        item {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Ninety.panel).padding(12.dp),
                verticalArrangement=Arrangement.spacedBy(5.dp)) {
                Text(language.text("بطاقة اللاعب"),color=Ninety.gold,fontWeight=FontWeight.Bold)
                PlayerInfoLine(language.text("العمر"),facts?.age?.toString()?:unknown)
                PlayerInfoLine(language.text("تاريخ الميلاد"),facts?.birth?.ifBlank{unknown}?:unknown)
                PlayerInfoLine(language.text("رقم القميص"),jersey.ifBlank{unknown})
                PlayerInfoLine(language.text("المركز"),role.ifBlank{unknown})
                PlayerInfoLine(language.text("الجنسية"),facts?.citizenship?.ifBlank{unknown}?:unknown)
                PlayerInfoLine(language.text("المنتخبات التي مثّلها"),national.map{language.team(it.name)}.joinToString(" · ").ifBlank{unknown})
                if(facts?.heightCm!=null) PlayerInfoLine(language.text("الطول"),"${facts.heightCm} "+language.text("سم"))
                if(facts?.weightKg!=null) PlayerInfoLine(language.text("الوزن"),"${facts.weightKg} "+language.text("كجم"))
                facts?.birthplace?.takeIf{it.isNotBlank()}?.let { PlayerInfoLine(language.text("مكان الميلاد"),it) }
            }
        }
        if(loading) item { LinearProgressIndicator(modifier=Modifier.fillMaxWidth(),color=Ninety.gold) }
        if(!loading && facts==null) item {
            Text(language.text("ما قدرنا نتحقق من باقي بيانات اللاعب. الظاهر فوق من القائمة الأصلية."),
                color=Ninety.subtle,fontSize=12.sp)
        }
        val stats=facts?.stats.orEmpty()
        if(stats.isNotEmpty()) item {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Ninety.panel).padding(12.dp),
                verticalArrangement=Arrangement.spacedBy(4.dp)) {
                Text(language.text("إحصائيات الموسم"),color=Ninety.gold,fontWeight=FontWeight.Bold)
                if(facts?.season?.isNotBlank()==true) Text(facts.season,color=Ninety.subtle,fontSize=11.sp)
                stats.forEach { stat -> PlayerInfoLine(language.text(stat.label),stat.value) }
            }
        }
        if(!loading) item {
            val move=info?.latestTransfer
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Ninety.panel).padding(12.dp),
                verticalArrangement=Arrangement.spacedBy(6.dp)) {
                Text(language.text("آخر انتقال مؤكد"),color=Ninety.gold,fontWeight=FontWeight.Bold)
                if(move==null) Text(unknown,color=Ninety.subtle,fontSize=12.sp)
                else {
                    PlayerInfoLine(language.text("من"),language.team(move.from))
                    PlayerInfoLine(language.text("إلى"),language.team(move.to))
                    PlayerInfoLine(language.text("التاريخ"),move.date)
                    val type=when(move.type.lowercase()) {
                        "undisclosed" -> "القيمة غير معلنة"
                        "free","free transfer" -> "انتقال مجاني"
                        "loan" -> "إعارة"
                        "loan return","end of loan" -> "نهاية الإعارة"
                        else -> "انتقال"
                    }
                    Text(language.text(type),color=Ninety.subtle,fontSize=11.sp)
                    if(move.amount.isNotBlank() && !move.amount.equals("undisclosed",true))
                        PlayerInfoLine(language.text("القيمة"),move.amount)
                }
            }
        }
        if(clubs.isNotEmpty()) item { Text(language.text("المسيرة مع الأندية"),color=Ninety.gold,fontWeight=FontWeight.Bold) }
        items(clubs,key={it.id}) { c ->
            Row(Modifier.fillMaxWidth().background(Ninety.panel,RoundedCornerShape(10.dp)).padding(10.dp),
                horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                Text(language.team(c.name),modifier=Modifier.weight(1f),color=Ninety.ink,fontSize=13.sp)
                Text(c.seasons,color=Ninety.subtle,fontSize=11.sp)
            }
        }
    }
}

@Composable
private fun PlayerInfoLine(label:String,value:String) {
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(7.dp),verticalAlignment=Alignment.CenterVertically) {
        Text(label,modifier=Modifier.weight(1f),color=Ninety.subtle,fontSize=11.sp)
        Text(value,modifier=Modifier.weight(1f),color=Ninety.ink,fontSize=12.sp,textAlign=TextAlign.End)
    }
}
