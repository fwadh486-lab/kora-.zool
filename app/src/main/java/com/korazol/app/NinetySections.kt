package com.korazol.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private data class MenuSection(val tab:Int,val icon:Int,val label:String,val detail:String)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NinetySections(language:NativeLanguage,onClose:()->Unit,onOpen:(Int)->Unit) {
    val sheet=rememberModalBottomSheetState(skipPartiallyExpanded=true)
    val main=listOf(
        MenuSection(9,15,"لوحة المتابعة","تابع أربع مباريات في شاشة واحدة"),
        MenuSection(10,7,"مقارنة اللاعبين","إحصائيات الموسم من المصادر المتاحة"),
        MenuSection(7,5,"البطولات","المباريات والترتيب في مكان واحد"),
        MenuSection(8,6,"كورة السودان","مباريات ونتائج الدوري السوداني"),
        MenuSection(6,7,"الترتيب","جداول الدوريات والبطولات")
    )
    val settings=MenuSection(5,8,"الإعدادات","اللغة والمفضلة والتنبيهات")
    ModalBottomSheet(onDismissRequest=onClose,sheetState=sheet,containerColor=Ninety.appBar,
        shape=RoundedCornerShape(topStart=24.dp,topEnd=24.dp),scrimColor=Color(0xB7070B10),
        dragHandle={BottomSheetDefaults.DragHandle(color=Ninety.outline,height=3.dp,width=34.dp)}) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start=16.dp,end=16.dp,bottom=14.dp),
            verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){
                    Text(language.text("الأقسام"),color=Ninety.ink,fontSize=22.sp,fontWeight=FontWeight.Black)
                    Text(language.text("أهم الصفحات في قائمة واحدة"),color=Ninety.subtle,fontSize=11.sp)
                }
                Surface(onClick=onClose,modifier=Modifier.size(42.dp).semantics{contentDescription=language.text("إغلاق")},
                    shape=CircleShape,color=Color.Transparent,border=androidx.compose.foundation.BorderStroke(1.dp,Ninety.line),
                    contentColor=Ninety.subtle) {
                    Box(contentAlignment=Alignment.Center){NinetyNavIcon(10)}
                }
            }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Ninety.surface)
                .border(1.dp,Ninety.line,RoundedCornerShape(14.dp))) {
                main.forEachIndexed { i,item ->
                    if(i>0) HorizontalDivider(color=Ninety.line)
                    SectionRow(language,item,onOpen)
                }
            }
            Text(language.text("التطبيق"),color=Ninety.gold,fontSize=11.sp,modifier=Modifier.padding(top=4.dp))
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Ninety.surface)
                .border(1.dp,Ninety.line,RoundedCornerShape(14.dp))) {
                SectionRow(language,settings,onOpen)
            }
        }
    }
}

@Composable
private fun SectionRow(language:NativeLanguage,item:MenuSection,onOpen:(Int)->Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min=54.dp).clickable{onOpen(item.tab)}.padding(horizontal=10.dp,vertical=6.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        Surface(modifier=Modifier.size(33.dp),shape=RoundedCornerShape(9.dp),color=Ninety.goldBg,contentColor=Ninety.gold) {
            Box(contentAlignment=Alignment.Center){NinetyNavIcon(item.icon)}
        }
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(1.dp)) {
            Text(language.text(item.label),color=Ninety.ink,fontSize=13.sp,fontWeight=FontWeight.Bold)
            Text(language.text(item.detail),color=Ninety.subtle,fontSize=10.sp)
        }
        CompositionLocalProviderColor(Ninety.subtle){NinetyNavIcon(9)}
    }
}

@Composable
internal fun CompositionLocalProviderColor(color:Color,content:@Composable ()->Unit) =
    androidx.compose.runtime.CompositionLocalProvider(LocalContentColor provides color,content=content)

/** Dedicated More screen: one consistent menu, with native routes and no date strip. */
@Composable
internal fun NinetySectionsPage(language:NativeLanguage,onOpen:(Int)->Unit) {
    val groups=listOf(
        "أدوات المتابعة" to listOf(
            MenuSection(9,17,"لوحة المتابعة","تابع أربع مباريات في شاشة واحدة"),
            MenuSection(10,18,"مقارنة اللاعبين","إحصائيات الموسم من المصادر المتاحة"),
            MenuSection(2,2,"متابعتي","")),
        "البطولات" to listOf(
            MenuSection(7,5,"البطولات","المباريات والترتيب في مكان واحد"),
            MenuSection(8,6,"كورة السودان","مباريات ونتائج الدوري السوداني"),
            MenuSection(6,7,"الترتيب","جداول الدوريات والبطولات")),
        "الشكل والإعدادات" to listOf(
            MenuSection(52,16,"إشعارات المباريات",""),
            MenuSection(51,8,"مظهر التطبيق",""),
            MenuSection(51,7,"حجم الخط",""),
            MenuSection(51,6,"لغة التطبيق",""),
            MenuSection(54,15,"عن التطبيق",""),
            MenuSection(5,8,"الإعدادات","اللغة والمفضلة والتنبيهات")))
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=14.dp,vertical=12.dp),
        verticalArrangement=Arrangement.spacedBy(13.dp)) {
        LText("المزيد",color=Ninety.ink,fontSize=26.sp,fontWeight=FontWeight.Bold)
        groups.forEach { (title,rows)->
            PreferenceGroup(title) {
                rows.forEachIndexed { i,item ->
                    if(i>0) PreferenceDivider()
                    PreferenceRow(item.icon,item.label,item.detail.takeIf{it.isNotBlank()}?.let(language::text),onClick={onOpen(item.tab)}) {
                        PreferenceIcon(9,Ninety.subtle)
                    }
                }
            }
        }
    }
}
