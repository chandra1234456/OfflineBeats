package com.chandra.offlinebeats.ui

import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.chandra.offlinebeats.AppInfo
import com.chandra.offlinebeats.R

enum class LegalDoc(val asset: String, val url: String) {
    Privacy("legal/privacy.txt", AppInfo.PRIVACY_POLICY_URL),
    Terms("legal/terms.txt", AppInfo.TERMS_URL),
}

private class LegalSection(val title: String, val body: String)

/**
 * Privacy Policy / Terms & Conditions. The text ships inside the app (assets/legal), because the app
 * has no internet permission; the published web version, when set in [AppInfo], opens in the browser.
 */
@Composable
fun LegalScreen(nav: Navigator, doc: LegalDoc) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val sections by produceState(emptyList<LegalSection>(), doc) { value = withContext(Dispatchers.IO) { readLegal(context, doc) } }
    Surface(Modifier.fillMaxSize(), color = scheme.background) {
        Column(Modifier.safeDrawingPadding()) {
            TopBar(stringResource(if (doc == LegalDoc.Privacy) R.string.about_privacy else R.string.about_terms), onBack = nav::back)
            LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 24.dp, vertical = 8.dp)) {
                item {
                    Text(stringResource(R.string.about_last_updated, AppInfo.LAST_UPDATED), style = MaterialTheme.typography.labelLarge, color = scheme.primary)
                    val note = stringResource(R.string.about_english_only)
                    if (note.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(note, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                    }
                }
                items(sections) { s ->
                    Text(s.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 20.dp, bottom = 6.dp))
                    Text(s.body, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                }
                if (doc.url.isNotBlank()) item {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 28.dp)
                            .clickable { openInBrowser(context, doc.url) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, tint = scheme.primary, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(stringResource(R.string.about_view_online), style = MaterialTheme.typography.titleSmall, color = scheme.primary)
                            Text(stringResource(R.string.about_opens_browser), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                        }
                    }
                }
                item { Spacer(Modifier.height(32.dp)) }
            }
        }
    }
}

private fun readLegal(context: Context, doc: LegalDoc): List<LegalSection> {
    val text = runCatching { context.assets.open(doc.asset).bufferedReader().use { it.readText() } }.getOrDefault("")
        .replace("{email}", AppInfo.DEVELOPER_EMAIL)
    return text.split(Regex("(?m)^# ")).filter { it.isNotBlank() }.map { block ->
        LegalSection(block.substringBefore('\n').trim(), block.substringAfter('\n').trim())
    }
}

fun appVersion(context: Context): String = runCatching {
    val info = if (Build.VERSION.SDK_INT >= 33) {
        context.packageManager.getPackageInfo(context.packageName, android.content.pm.PackageManager.PackageInfoFlags.of(0))
    } else {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(context.packageName, 0)
    }
    val code = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()
    "${info.versionName} ($code)"
}.getOrDefault("—")

/** Opens the email app addressed to the developer, with app, Android and device details below the message. */
fun emailDeveloper(context: Context) {
    val subject = context.getString(R.string.about_email_subject)
    val body = buildString {
        append("\n\n\n---\n")
        append("App: OfflineBeats ").append(appVersion(context)).append('\n')
        append("Android: ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")\n")
        append("Device: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
    }
    // Subject and body go both in the mailto: link and as extras: email apps read one or the other.
    val uri = Uri.parse("mailto:${AppInfo.DEVELOPER_EMAIL}?subject=${Uri.encode(subject)}&body=${Uri.encode(body)}")
    val intent = Intent(Intent.ACTION_SENDTO, uri).apply {
        putExtra(Intent.EXTRA_EMAIL, arrayOf(AppInfo.DEVELOPER_EMAIL))
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, body)
    }
    try {
        context.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, context.getString(R.string.about_no_email_app), Toast.LENGTH_SHORT).show()
    }
}

private fun openInBrowser(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}
