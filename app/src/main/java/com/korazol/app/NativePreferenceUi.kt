package com.korazol.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

@Composable
internal fun PreferenceGroup(title:String, content:@Composable ColumnScope.()->Unit) {
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(6.dp)) {
        LText(title,Modifier.padding(horizontal=3.dp),Ninety.gold,13.sp,FontWeight.Bold)
        val shape=Ninety.shapes.large
        Column(Modifier.fillMaxWidth().clip(shape).background(Ninety.surface)
            .border(1.dp,Ninety.line,shape),content=content)
    }
}

@Composable
internal fun PreferenceDivider() = HorizontalDivider(Modifier.padding(horizontal=13.dp),color=Ninety.line)

@Composable
internal fun PreferenceIcon(index:Int,tint:Color) {
    CompositionLocalProvider(LocalContentColor provides tint) { NinetyNavIcon(index) }
}

@Composable
internal fun PreferenceRow(icon:Int,title:String,hint:String?=null,enabled:Boolean=true,symbol:String?=null,onClick:(()->Unit)?=null,
    trailing:@Composable ()->Unit) {
    val action=if(onClick!=null) Modifier.clickable(enabled=enabled,role=Role.Button,onClick=onClick) else Modifier
    Row(Modifier.fillMaxWidth().then(action).heightIn(min=60.dp).padding(horizontal=14.dp,vertical=9.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(11.dp)) {
        Box(Modifier.size(34.dp).background(Ninety.leaguePanel,Ninety.shapes.small),contentAlignment=Alignment.Center) {
            if(symbol==null) PreferenceIcon(icon,Ninety.selectionInk) else Text(symbol,color=Ninety.gold,fontSize=18.sp)
        }
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)) {
            LText(title,color=if(enabled) Ninety.ink else Ninety.subtle,fontSize=15.sp,fontWeight=FontWeight.SemiBold)
            if(hint!=null) Text(hint,color=Ninety.subtle,fontSize=12.sp,lineHeight=18.sp)
        }
        trailing()
    }
}

@Composable
internal fun FollowedTeamRow(name:String,ref:NativeTeamRef?,language:NativeLanguage,openTeam:(NativeTeamRef)->Unit,
    toggleTeam:(String)->Unit) {
    var confirm by remember(name) { mutableStateOf(false) }
    val label=language.favorite(name)
    val shape=Ninety.shapes.medium
    Row(Modifier.fillMaxWidth().clip(shape).background(Ninety.surface).border(1.dp,Ninety.line,shape)
        .padding(start=10.dp,end=5.dp),verticalAlignment=Alignment.CenterVertically) {
        val action=if(ref!=null) Modifier.clickable(role=Role.Button) { openTeam(ref) } else Modifier
        Row(Modifier.weight(1f).then(action).heightIn(min=57.dp).padding(vertical=7.dp),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            var failed by remember(ref?.crest) { mutableStateOf(false) }
            Box(Modifier.size(36.dp).background(Ninety.scorePlate,CircleShape),contentAlignment=Alignment.Center) {
                if(ref!=null && ref.crest.isNotBlank() && !failed) {
                    AsyncImage(model=ref.crest,contentDescription=null,modifier=Modifier.size(26.dp),onError={failed=true})
                } else PreferenceIcon(2,Ninety.gold)
            }
            Column(Modifier.weight(1f).padding(end=3.dp),verticalArrangement=Arrangement.spacedBy(1.dp)) {
                Text(label,color=Ninety.ink,fontSize=15.sp,fontWeight=FontWeight.Bold,lineHeight=20.sp)
                LText("متابَع",color=Ninety.subtle,fontSize=11.sp)
            }
            if(ref!=null) PreferenceIcon(9,Ninety.subtle)
        }
        IconButton(onClick={confirm=true},modifier=Modifier.semantics {
            contentDescription=language.text("إدارة المتابعة")+": "+label
        }) { PreferenceIcon(7,Ninety.gold) }
    }
    if(confirm) {
        AlertDialog(onDismissRequest={confirm=false},title={LText("إلغاء المتابعة")},
            text={Text(label)},dismissButton={TextButton(onClick={confirm=false}) { LText("إلغاء") }},
            confirmButton={TextButton(onClick={confirm=false;toggleTeam(name)}) { LText("إلغاء المتابعة") }})
    }
}
