package com.korazol.app

import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageInfo
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URL
import javax.net.ssl.HttpsURLConnection

private const val BETA_PACKAGE = "com.ninetyplusscore.beta"
private const val CATALOG = "https://raw.githubusercontent.com/fwadh486-lab/kora-.zool/ninety-beta-download"
private const val CHECK_INTERVAL_MS = 60_000L
private const val SNOOZE_MS = 24 * 60 * 60 * 1000L

internal data class BetaAvailableUpdate(val code: Int, val version: String) {
    val url: String get() = "$CATALOG/apk/90Plus-SCORE-$version-Beta.apk"
}

internal fun parseBetaAvailableUpdate(text: String, installedCode: Long): BetaAvailableUpdate? {
    if (text.length > 4096) return null
    val body = try { JSONObject(text) } catch (_: Exception) { return null }
    if (body.opt("schema") != 1 || body.optString("package") != BETA_PACKAGE ||
        body.optString("channel") != "direct-beta") return null
    val code = body.opt("versionCode") as? Int ?: return null
    val version = body.opt("version") as? String ?: return null
    if (code <= installedCode || !Regex("[0-9]{1,3}\\.[0-9]{1,3}\\.[0-9]{1,3}").matches(version)) return null
    return BetaAvailableUpdate(code, version)
}

internal fun betaUpdateSnoozed(offeredCode: Int, savedCode: Int, savedAt: Long, now: Long): Boolean =
    offeredCode == savedCode && savedAt in 1..now && now - savedAt < SNOOZE_MS

private fun fetchBetaUpdate(installed: Long): BetaAvailableUpdate? {
    val connection = URL("$CATALOG/latest.json").openConnection() as HttpsURLConnection
    connection.instanceFollowRedirects = false
    connection.connectTimeout = 4000
    connection.readTimeout = 4000
    connection.useCaches = false
    connection.setRequestProperty("Accept", "application/json, text/plain")
    try {
        if (connection.responseCode != 200) return null
        val json = connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
            val chars = CharArray(1024)
            buildString {
                while (length <= 4096) {
                    val count = reader.read(chars)
                    if (count < 0) break
                    append(chars, 0, count)
                }
            }
        }
        return parseBetaAvailableUpdate(json, installed)
    } finally {
        connection.disconnect()
    }
}

@Suppress("DEPRECATION")
private fun PackageInfo.buildNumber() = if (Build.VERSION.SDK_INT >= 28) longVersionCode else versionCode.toLong()

@Composable
internal fun NinetyBetaUpdates(lifecycle: Lifecycle, eligibleToShow: Boolean) {
    val context = LocalContext.current
    if (context.packageName != BETA_PACKAGE) return
    val arabic = LocalNativeLanguage.current.rtl
    val installed = remember(context) {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).buildNumber() }.getOrNull()
    } ?: return
    val prefs = remember(context) { context.getSharedPreferences("ninety_beta_update", 0) }
    var lastCheck by remember { mutableStateOf<Long?>(null) }
    var offer by remember { mutableStateOf<BetaAvailableUpdate?>(null) }
    var openFailed by remember { mutableStateOf(false) }
    LaunchedEffect(lifecycle, installed) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val now = SystemClock.elapsedRealtime()
            if (lastCheck?.let { now - it < CHECK_INTERVAL_MS } == true) return@repeatOnLifecycle
            lastCheck = now
            val candidate = try {
                withContext(Dispatchers.IO) { fetchBetaUpdate(installed) }
            } catch (e: CancellationException) {
                // An interrupted check may be retried the next time the activity resumes.
                lastCheck = null
                throw e
            } catch (_: Exception) {
                return@repeatOnLifecycle // A network failure must not interrupt opening the app.
            }
            offer = candidate?.takeUnless {
                betaUpdateSnoozed(it.code, prefs.getInt("code", 0),
                    prefs.getLong("snoozedAt", 0), System.currentTimeMillis())
            }
        }
    }
    if (!eligibleToShow) return
    offer?.let { next ->
        fun later() {
            prefs.edit().putInt("code", next.code).putLong("snoozedAt", System.currentTimeMillis()).apply()
            offer = null
            openFailed = false
        }
        AlertDialog(
            onDismissRequest = { later() },
            title = { Text(if (arabic) "تحديث متاح" else "Update available") },
            text = {
                Text(if (openFailed) {
                    if (arabic) "ما قدرنا نفتح التنزيل هسّي. ممكن تجرّب تاني."
                    else "Couldn’t open the download. You can try again."
                } else if (arabic) {
                    "بيتا ${next.version} جاهزة. نزّلها وثبّتها فوق نسختك الحالية من غير ما تمسحها."
                } else {
                    "Beta ${next.version} is ready. Download and install it over your current version."
                })
            },
            confirmButton = {
                Button(onClick = {
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(next.url)))
                        later()
                    } catch (_: ActivityNotFoundException) {
                        openFailed = true
                    } catch (_: SecurityException) {
                        openFailed = true
                    }
                }) { Text(if (arabic) "حدّث" else "Update") }
            },
            dismissButton = { TextButton(onClick = { later() }) { Text(if (arabic) "لاحقاً" else "Later") } }
        )
    }
}
