package com.korazol.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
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
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal val LocalNinetyAppearance=staticCompositionLocalOf { NinetyAppearance.CHARCOAL }
private fun themedColor(rgb:Int)=Color(0xFF000000L or rgb.toLong())

internal object Ninety {
    val bg:Color @Composable @ReadOnlyComposable get()=themedColor(LocalNinetyAppearance.current.palette.background)
    val appBar:Color @Composable @ReadOnlyComposable get()=themedColor(LocalNinetyAppearance.current.palette.top)
    val surface:Color @Composable @ReadOnlyComposable get()=themedColor(LocalNinetyAppearance.current.palette.card)
    val panel:Color @Composable @ReadOnlyComposable get()=themedColor(LocalNinetyAppearance.current.palette.card)
    val leaguePanel:Color @Composable @ReadOnlyComposable get()=themedColor(LocalNinetyAppearance.current.palette.league)
    val scorePlate:Color @Composable @ReadOnlyComposable get()=themedColor(LocalNinetyAppearance.current.palette.score)
    val line:Color @Composable @ReadOnlyComposable get()=themedColor(LocalNinetyAppearance.current.palette.line)
    val outline:Color @Composable @ReadOnlyComposable get()=themedColor(LocalNinetyAppearance.current.palette.outline)
    val ink:Color @Composable @ReadOnlyComposable get()=themedColor(LocalNinetyAppearance.current.palette.ink)
    val subtle:Color @Composable @ReadOnlyComposable get()=themedColor(LocalNinetyAppearance.current.palette.muted)
    val gold:Color @Composable @ReadOnlyComposable get()=themedColor(LocalNinetyAppearance.current.palette.accent)
    val goldBg:Color @Composable @ReadOnlyComposable get()=themedColor(LocalNinetyAppearance.current.palette.accentSurface)
    val selectionLine:Color @Composable @ReadOnlyComposable get()=themedColor(if(referenceDark) NinetyAppearance.REFERENCE_BLUE else 0x0755B4)
    val selectionFill:Color @Composable @ReadOnlyComposable get()=themedColor(if(referenceDark) 0x11283A else 0xDCEBFA)
    val selectionInk:Color @Composable @ReadOnlyComposable get()=themedColor(if(referenceDark) 0xB7DFFF else 0x06478F)
    val darkPlayerTile=themedColor(NinetyAppearance.PLAYER_TILE_DARK)
    val darkPlayerTileLine=themedColor(NinetyAppearance.PLAYER_TILE_LINE_DARK)
    val referenceDark:Boolean @Composable @ReadOnlyComposable get()=LocalNinetyAppearance.current.referenceDark
    @Composable @ReadOnlyComposable fun readable(base:Int,extra:Int=2)=
        LocalNinetyAppearance.current.readableSp(base,extra).sp
    @Composable @ReadOnlyComposable fun competitionInk(daylight:Color)=if(referenceDark) gold else daylight
    val brandGold=Color(0xFFEFC358)
    val goldInk=Color(0xFF241704)
    val live:Color @Composable @ReadOnlyComposable get()=themedColor(LocalNinetyAppearance.current.palette.live)
    val liveBg:Color @Composable @ReadOnlyComposable get()=themedColor(LocalNinetyAppearance.current.palette.liveSurface)
    val sync:Color @Composable @ReadOnlyComposable get()=themedColor(LocalNinetyAppearance.current.palette.sync)
    val font=FontFamily(Font(R.font.ninety_sans_regular,FontWeight.Normal),Font(R.font.ninety_sans_bold,FontWeight.Bold))
    // Design option 4. Bundle static Cairo 400/600 for offline and pre-API 26 support.
    private val arabicFont=FontFamily(
        Font(R.font.ninety_cairo_regular,FontWeight.Normal),
        Font(R.font.ninety_cairo_semibold,FontWeight.SemiBold),
        Font(R.font.ninety_cairo_semibold,FontWeight.Bold)
    )
    private val system=Typography()
    private val originalTypography=Typography(
        headlineSmall=system.headlineSmall.copy(fontFamily=font),titleLarge=system.titleLarge.copy(fontFamily=font),
        titleMedium=system.titleMedium.copy(fontFamily=font),titleSmall=system.titleSmall.copy(fontFamily=font),
        bodyLarge=system.bodyLarge.copy(fontFamily=font),bodyMedium=system.bodyMedium.copy(fontFamily=font),
        bodySmall=system.bodySmall.copy(fontFamily=font),labelLarge=system.labelLarge.copy(fontFamily=font),
        labelMedium=system.labelMedium.copy(fontFamily=font),labelSmall=system.labelSmall.copy(fontFamily=font))
    private val arabicTypography=Typography(
        displayLarge=system.displayLarge.copy(fontFamily=arabicFont),
        displayMedium=system.displayMedium.copy(fontFamily=arabicFont),
        displaySmall=system.displaySmall.copy(fontFamily=arabicFont),
        headlineLarge=system.headlineLarge.copy(fontFamily=arabicFont,fontWeight=FontWeight.SemiBold),
        headlineMedium=system.headlineMedium.copy(fontFamily=arabicFont,fontWeight=FontWeight.SemiBold),
        headlineSmall=system.headlineSmall.copy(fontFamily=arabicFont,fontWeight=FontWeight.SemiBold),
        titleLarge=system.titleLarge.copy(fontFamily=arabicFont,fontWeight=FontWeight.SemiBold),
        titleMedium=system.titleMedium.copy(fontFamily=arabicFont,fontWeight=FontWeight.SemiBold),
        titleSmall=system.titleSmall.copy(fontFamily=arabicFont,fontWeight=FontWeight.SemiBold),
        bodyLarge=system.bodyLarge.copy(fontFamily=arabicFont),
        bodyMedium=system.bodyMedium.copy(fontFamily=arabicFont),
        bodySmall=system.bodySmall.copy(fontFamily=arabicFont),
        labelLarge=system.labelLarge.copy(fontFamily=arabicFont),
        labelMedium=system.labelMedium.copy(fontFamily=arabicFont),
        labelSmall=system.labelSmall.copy(fontFamily=arabicFont)
    )
    private fun enlarged(t:Typography)=t.copy(
        bodyLarge=t.bodyLarge.copy(fontSize=17.sp),
        bodyMedium=t.bodyMedium.copy(fontSize=15.sp),
        bodySmall=t.bodySmall.copy(fontSize=13.sp),
        labelLarge=t.labelLarge.copy(fontSize=15.sp),
        labelMedium=t.labelMedium.copy(fontSize=13.sp),
        labelSmall=t.labelSmall.copy(fontSize=12.sp)
    )
    private val darkArabicTypography=enlarged(arabicTypography)
    private val darkEnglishTypography=enlarged(originalTypography)
    @Composable @ReadOnlyComposable fun typographyFor(language:NativeLanguage)=
        if(referenceDark) {
            if(language==NativeLanguage.AR) darkArabicTypography else darkEnglishTypography
        } else if(language==NativeLanguage.AR) arabicTypography else originalTypography
    val shapes=Shapes(
        extraSmall=RoundedCornerShape(7.dp), small=RoundedCornerShape(10.dp),
        medium=RoundedCornerShape(14.dp),large=RoundedCornerShape(18.dp),extraLarge=RoundedCornerShape(24.dp)
    )
    private fun scheme(mode:NinetyAppearance):ColorScheme {
        val p=mode.palette
        val base=if(mode==NinetyAppearance.DAYLIGHT) lightColorScheme() else darkColorScheme()
        return base.copy(primary=themedColor(p.accent),onPrimary=themedColor(p.onAccent),
            primaryContainer=themedColor(p.accentSurface),onPrimaryContainer=themedColor(p.accent),
            secondary=themedColor(p.accent),onSecondary=themedColor(p.onAccent),
            secondaryContainer=themedColor(p.accentSurface),onSecondaryContainer=themedColor(p.accent),
            tertiary=themedColor(p.sync),onTertiary=themedColor(p.onAccent),
            background=themedColor(p.background),onBackground=themedColor(p.ink),
            surface=themedColor(p.card),onSurface=themedColor(p.ink),
            surfaceVariant=themedColor(p.league),onSurfaceVariant=themedColor(p.muted),
            surfaceTint=themedColor(p.accent),outline=themedColor(p.outline),outlineVariant=themedColor(p.line),
            error=themedColor(p.live),onError=themedColor(p.onAccent),errorContainer=themedColor(p.liveSurface),
            onErrorContainer=themedColor(p.live),surfaceContainerLowest=themedColor(p.top),
            surfaceContainerLow=themedColor(p.card),surfaceContainer=themedColor(p.card),
            surfaceContainerHigh=themedColor(p.league),surfaceContainerHighest=themedColor(p.league))
    }
    private val charcoal=scheme(NinetyAppearance.CHARCOAL)
    private val daylight=scheme(NinetyAppearance.DAYLIGHT)
    val colors:ColorScheme @Composable @ReadOnlyComposable get()=
        if(LocalNinetyAppearance.current==NinetyAppearance.DAYLIGHT) daylight else charcoal
}

@Composable
internal fun NinetyBrand(modifier:Modifier=Modifier) {
    androidx.compose.runtime.CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(modifier,verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)) {
            Text("90+",modifier=Modifier.background(Ninety.brandGold,RoundedCornerShape(8.dp)).padding(horizontal=7.dp,vertical=3.dp),
                color=Ninety.goldInk,fontSize=21.sp,fontFamily=Ninety.font,fontWeight=FontWeight.Black,fontStyle=FontStyle.Italic)
            Text("SCORE",color=Ninety.ink,fontSize=14.sp,letterSpacing=1.sp,fontFamily=Ninety.font,fontWeight=FontWeight.Black)
        }
    }
}

@Composable
internal fun NinetyNavIcon(index:Int) {
    val rtl=LocalLayoutDirection.current==LayoutDirection.Rtl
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
            5 -> {
                drawRoundRect(color,Offset(w*.27f,h*.17f),Size(w*.46f,h*.42f),CornerRadius(w*.13f),style=Stroke(st))
                line(.27f,.26f,.13f,.26f);line(.13f,.26f,.18f,.48f);line(.73f,.26f,.87f,.26f);line(.87f,.26f,.82f,.48f)
                line(.50f,.59f,.50f,.82f);line(.33f,.84f,.67f,.84f)
            }
            6 -> {
                drawCircle(color,w*.37f,Offset(w*.5f,h*.5f),style=Stroke(st))
                drawOval(color,Offset(w*.35f,h*.13f),Size(w*.30f,h*.74f),style=Stroke(st))
                line(.13f,.5f,.87f,.5f)
            }
            7 -> {
                line(.20f,.24f,.84f,.24f);line(.20f,.43f,.72f,.43f)
                line(.20f,.62f,.60f,.62f);line(.20f,.81f,.48f,.81f)
            }
            8 -> {
                drawCircle(color,w*.27f,Offset(w*.5f,h*.5f),style=Stroke(st))
                drawCircle(color,w*.10f,Offset(w*.5f,h*.5f),style=Stroke(st))
                line(.5f,.08f,.5f,.22f);line(.5f,.78f,.5f,.92f)
                line(.08f,.5f,.22f,.5f);line(.78f,.5f,.92f,.5f)
                line(.2f,.2f,.3f,.3f);line(.7f,.7f,.8f,.8f);line(.2f,.8f,.3f,.7f);line(.7f,.3f,.8f,.2f)
            }
            9 -> {
                val tip=if(rtl) .35f else .65f
                val far=if(rtl) .64f else .36f
                line(far,.22f,tip,.5f);line(tip,.5f,far,.78f)
            }
            10 -> {line(.29f,.29f,.71f,.71f);line(.71f,.29f,.29f,.71f)}
            11 -> {line(.12f,.25f,.88f,.25f);line(.25f,.5f,.75f,.5f);line(.40f,.75f,.6f,.75f)}
            12 -> {line(.22f,.6f,.5f,.32f);line(.5f,.32f,.78f,.6f)}
            13 -> {line(.22f,.4f,.5f,.68f);line(.5f,.68f,.78f,.4f)}
            14 -> {
                drawRoundRect(color,Offset(w*.10f,h*.20f),Size(w*.80f,h*.60f),CornerRadius(w*.12f),style=Stroke(st))
                line(.43f,.35f,.63f,.50f);line(.63f,.50f,.43f,.65f);line(.43f,.65f,.43f,.35f)
            }
            16 -> { // bell
                val p=Path().apply { moveTo(w*.23f,h*.69f); lineTo(w*.27f,h*.60f); lineTo(w*.27f,h*.39f); cubicTo(w*.27f,h*.07f,w*.73f,h*.07f,w*.73f,h*.39f); lineTo(w*.73f,h*.60f); lineTo(w*.79f,h*.69f); close() }
                drawPath(p,color,style=Stroke(st,cap=StrokeCap.Round)); line(.41f,.83f,.59f,.83f)
            }
            17 -> { // four match tiles
                for(x in listOf(.15f,.55f)) for(y in listOf(.15f,.55f)) drawRoundRect(color,Offset(w*x,h*y),Size(w*.30f,h*.30f),CornerRadius(w*.035f),style=Stroke(st))
            }
            18 -> { // comparison
                drawCircle(color,w*.13f,Offset(w*.29f,h*.31f),style=Stroke(st)); drawCircle(color,w*.13f,Offset(w*.71f,h*.31f),style=Stroke(st))
                drawRoundRect(color,Offset(w*.13f,h*.54f),Size(w*.32f,h*.29f),CornerRadius(w*.08f),style=Stroke(st));drawRoundRect(color,Offset(w*.55f,h*.54f),Size(w*.32f,h*.29f),CornerRadius(w*.08f),style=Stroke(st))
            }
            19 -> { // more
                for(x in listOf(.23f,.5f,.77f)) drawCircle(color,w*.065f,Offset(w*x,h*.5f))
            }
            15 -> {
                drawRoundRect(color,Offset(w*.16f,h*.16f),Size(w*.68f,h*.68f),CornerRadius(w*.09f),style=Stroke(st))
                line(.32f,.37f,.68f,.37f);line(.32f,.53f,.68f,.53f);line(.32f,.69f,.56f,.69f)
            }
            else -> {
                line(.17f,.27f,.83f,.27f); line(.17f,.50f,.83f,.50f); line(.17f,.73f,.83f,.73f)
            }
        }
    }
}
