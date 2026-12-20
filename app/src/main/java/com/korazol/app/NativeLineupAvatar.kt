package com.korazol.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest

@Composable
internal fun NativeLineupAvatar(portrait:String, jerseyAsset:String="", shirt:String="", diameter:Dp=42.dp,profile:Boolean=false) {
    // Fixed frame and shared URL-based Coil cache across pitch, list, and profile.
    val imageUrl=portrait.ifBlank{jerseyAsset}
    val context=LocalContext.current
    val request=remember(context,imageUrl) { ImageRequest.Builder(context).data(imageUrl).crossfade(false).build() }
    var ready by remember(imageUrl) { mutableStateOf(false) }
    Box(Modifier.size(diameter).clip(CircleShape).background(Color(0xFF14231D))
        .border(if(profile) 2.dp else 1.dp,if(profile) Ninety.brandGold else Color(0xFF628075),CircleShape),contentAlignment=Alignment.Center) {
        val hasNumber=shirt.matches(Regex("[0-9]{1,3}"))
        if(!ready && !hasNumber) Canvas(Modifier.fillMaxSize(.58f)) {
            val color=Color(0xFF91A79F)
            drawCircle(color,size.width*.155f,Offset(size.width*.5f,size.height*.26f))
            drawOval(color,Offset(size.width*.18f,size.height*.49f),Size(size.width*.64f,size.height*.48f))
        }
        if(imageUrl.isNotBlank()) AsyncImage(request,null,Modifier.fillMaxSize().padding(2.dp),
            contentScale=ContentScale.Fit,onLoading={ready=false},onSuccess={ready=true},onError={ready=false})
        if(!ready && hasNumber) {
            Text(shirt,color=Color.White,fontSize=if(profile) 22.sp else 13.sp,fontWeight=FontWeight.Black)
        }
    }
}
