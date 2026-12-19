package com.korazol.app

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

private data class HighlightChannel(val title: String, val url: String)
private val beIN = HighlightChannel("beIN SPORTS", "https://www.youtube.com/channel/UCJUCcJUeh0Cz2xyKwkw5Q1w/videos")
private val laLiga = HighlightChannel("LALIGA", "https://www.laliga.com/en-GB/videos?competitionslug=laliga-easports")
private fun highlightChannels(ar: Boolean) = listOf(
    beIN,
    HighlightChannel(if (ar) "دوري روشن السعودي" else "Saudi Pro League",
        if (ar) "https://www.spl.com.sa/ar/videos" else "https://www.spl.com.sa/en/videos"),
    laLiga
)

@Composable
internal fun NinetyHighlightsPage() {
    val ar = LocalNativeLanguage.current.rtl
    val context = LocalContext.current
    val source = if (ar) FootballNewsSource.ARABIC else FootballNewsSource.ENGLISH
    val sourceName = if (ar) "سكاي نيوز عربية" else "BBC Sport"
    var showNews by rememberSaveable { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    var headlines by remember(source) { mutableStateOf<List<FootballHeadline>?>(null) }
    var failed by remember(source) { mutableStateOf(false) }
    var noHandler by remember { mutableStateOf(false) }
    var videos by remember { mutableStateOf<List<NativeHighlight>?>(null) }
    var videosOffline by remember { mutableStateOf(false) }
    var retryVideos by remember { mutableIntStateOf(0) }
    val open: (String) -> Unit = { url ->
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: ActivityNotFoundException) {
            noHandler = true
        } catch (_: SecurityException) {
            noHandler = true
        }
    }
    LaunchedEffect(source, retry) {
        headlines = null
        failed = false
        try {
            headlines = withContext(Dispatchers.IO) { fetchFootballHeadlines(source) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
        }
    }
    LaunchedEffect(retryVideos) {
        videos = null
        videosOffline = false
        val results = withContext(Dispatchers.IO) {
            coroutineScope {
                MatchHighlightSource.values().map { provider ->
                    async {
                        try {
                            fetchMatchHighlights(provider)
                        } catch (e: CancellationException) { throw e }
                        catch (_: Exception) { null }
                    }
                }.awaitAll()
            }
        }
        videosOffline = results.all { it == null }
        videos = results.filterNotNull().flatten().distinctBy { it.id }
            .sortedByDescending { it.publishedAt }.take(20)
    }
    if (noHandler) AlertDialog(
        onDismissRequest = { noHandler = false },
        text = { Text(if (ar) "ما في تطبيق متاح لفتح الرابط." else "No app is available to open this link.") },
        confirmButton = { TextButton(onClick = { noHandler = false }) { Text(if (ar) "تمام" else "OK") } }
    )
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Text(if (ar) "الملخصات والأخبار" else "Highlights & news", color = Ninety.ink, fontSize = 23.sp,
            fontWeight = FontWeight.Black, modifier = Modifier.padding(top = 14.dp, bottom = 8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(!showNews, { showNews = false }, label = { Text(if (ar) "الملخصات" else "Highlights") })
            FilterChip(showNews, { showNews = true }, label = { Text(if (ar) "الأخبار" else "News") })
        }
        key(showNews, source) {
            LazyColumn(modifier = Modifier.weight(1f), contentPadding = PaddingValues(top = 8.dp, bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!showNews) {
                    item {
                        Text(if (ar) "أحدث الملخصات من القنوات الرسمية" else "Recent highlights from official channels",
                            color = Ninety.subtle, fontSize = 12.sp)
                    }
                    val clips = videos
                    when {
                        clips == null -> item {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Ninety.gold, strokeWidth = 2.dp)
                                Text(if (ar) "جاري تحميل الملخصات…" else "Loading highlights…", color = Ninety.subtle)
                            }
                        }
                        clips.isEmpty() -> item {
                            Text(if (videosOffline) {
                                if (ar) "ما قدرنا نحمّل الملخصات هسّي." else "Couldn’t load highlights right now."
                            } else {
                                if (ar) "ما في ملخصات حديثة في القنوات دي هسّي." else "No recent highlights from these channels."
                            }, color = Ninety.ink)
                            TextButton(onClick = { retryVideos++ }) { Text(if (ar) "جرّب تاني" else "Retry") }
                        }
                        else -> items(clips, key = { it.id }) { clip ->
                            MatchHighlightCard(clip, ar) { open(clip.url) }
                        }
                    }
                    item {
                        Text(if (ar) "المصادر الرسمية" else "Official sources", color = Ninety.subtle,
                            fontSize = 12.sp, modifier = Modifier.padding(top = 5.dp))
                    }
                    items(highlightChannels(ar), key = { it.url }) { channel ->
                        MediaSourceRow(channel.title, if (ar) "شاهد من المصدر" else "Watch at source", 14) { open(channel.url) }
                    }
                } else {
                    item {
                        Text(if (ar) "أحدث العناوين من $sourceName" else "Latest headlines from $sourceName",
                            color = Ninety.subtle, fontSize = 12.sp)
                    }
                    val latest = headlines
                    when {
                        failed || (latest != null && latest.isEmpty()) -> item {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(if (failed) {
                                    if (ar) "ما قدرنا نحمّل الأخبار هسّي." else "Couldn’t load the news right now."
                                } else {
                                    if (ar) "المصدر ما عنده عناوين متاحة هسّي." else "No headlines are available right now."
                                }, color = Ninety.ink)
                                OutlinedButton(onClick = { retry++ }) { Text(if (ar) "جرّب تاني" else "Retry") }
                            }
                        }
                        latest == null -> item {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Ninety.gold, strokeWidth = 2.dp)
                                Text(if (ar) "جاري تحميل الأخبار…" else "Loading news…", color = Ninety.subtle)
                            }
                        }
                        else -> items(latest, key = { it.url }) { article ->
                            MediaSourceRow(article.title, sourceName, 15, article.thumbnail) { open(article.url) }
                        }
                    }
                    item {
                        TextButton(onClick = { open(source.page) }) {
                            Text(if (ar) "افتح موقع المصدر" else "Open the source website")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaSourceRow(title: String, sub: String, icon: Int, thumbnail: String? = null, open: () -> Unit) {
    Surface(onClick = open, modifier = Modifier.fillMaxWidth(), color = Ninety.surface,
        shape = RoundedCornerShape(13.dp), border = androidx.compose.foundation.BorderStroke(1.dp, Ninety.line)) {
        Row(Modifier.padding(11.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MediaThumbnail(thumbnail, Modifier.size(if (icon == 15) 76.dp else 36.dp, if (icon == 15) 48.dp else 36.dp),
                icon = icon, scale = ContentScale.Crop)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, color = Ninety.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text(sub, color = Ninety.subtle, fontSize = 11.sp)
            }
            CompositionLocalProviderColor(Ninety.subtle) { NinetyNavIcon(9) }
        }
    }
}


@Composable
private fun MediaThumbnail(url: String?, modifier: Modifier, icon: Int, scale: ContentScale) {
    val context = LocalContext.current
    Box(modifier.clip(RoundedCornerShape(9.dp)).background(Ninety.goldBg), contentAlignment = Alignment.Center) {
        CompositionLocalProviderColor(Ninety.gold) { NinetyNavIcon(icon) }
        if (url != null) {
            val preview = remember(context, url) {
                ImageRequest.Builder(context).data(url).diskCachePolicy(CachePolicy.DISABLED).crossfade(true).build()
            }
            AsyncImage(model = preview, contentDescription = null, contentScale = scale, modifier = Modifier.matchParentSize())
        }
    }
}

@Composable
private fun MatchHighlightCard(clip: NativeHighlight, ar: Boolean, open: () -> Unit) {
    Surface(onClick = open, modifier = Modifier.fillMaxWidth(), color = Ninety.surface,
        shape = RoundedCornerShape(13.dp), border = androidx.compose.foundation.BorderStroke(1.dp, Ninety.line)) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MediaThumbnail(clip.thumbnail, Modifier.width(112.dp).aspectRatio(4f / 3f), 14, ContentScale.Fit)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(clip.title, color = Ninety.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text(clip.source.name(ar), color = Ninety.subtle, fontSize = 10.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    CompositionLocalProviderColor(Ninety.gold) { NinetyNavIcon(14) }
                    Text(if (ar) "شاهد على YouTube" else "Watch on YouTube", color = Ninety.gold, fontSize = 10.sp)
                }
            }
        }
    }
}
