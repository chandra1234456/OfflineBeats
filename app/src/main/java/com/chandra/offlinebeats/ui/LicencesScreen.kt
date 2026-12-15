package com.chandra.offlinebeats.ui

import android.content.Context
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chandra.offlinebeats.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A third-party component and where its licence text is bundled (assets/licenses). */
private data class Component(val name: String, val detail: String, val licence: String, val file: String)

private const val APACHE = "Apache License 2.0"
private const val OFL = "SIL Open Font License 1.1"

private val COMPONENTS = listOf(
    Component("LAME 3.100", "MP3 encoder used by the Audio Enhancer (unmodified source, built into libobmp3.so)", "GNU LGPL 2", "lame-LGPL.txt"),
    Component("AndroidX Media3 (ExoPlayer, Session)", "Playback, notification and lock-screen controls", APACHE, "apache-2.0.txt"),
    Component("Jetpack Compose & Material 3", "User interface", APACHE, "apache-2.0.txt"),
    Component("AndroidX Core, Activity, Lifecycle, WorkManager", "App framework and background processing", APACHE, "apache-2.0.txt"),
    Component("AndroidX CameraX", "QR code scanning camera", APACHE, "apache-2.0.txt"),
    Component("ZXing", "QR code creation and reading", APACHE, "apache-2.0.txt"),
    Component("Kotlin & kotlinx.coroutines", "Programming language and libraries", APACHE, "apache-2.0.txt"),
    Component("Google Play services – Nearby", "Phone-to-phone transfer. Provided by Google under the Android SDK terms; not open source", "Android Software Development Kit License", ""),
    Component("Merriweather", "Font", OFL, "merriweather-OFL.txt"),
    Component("Nunito Sans", "Font", OFL, "nunitosans-OFL.txt"),
    Component("Inter", "Font", OFL, "inter-OFL.txt"),
    Component("Lato", "Font", OFL, "lato-OFL.txt"),
)

@Composable
fun LicencesScreen(nav: Navigator) {
    val scheme = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxSize(), color = scheme.background) {
        Column(Modifier.safeDrawingPadding()) {
            TopBar(stringResource(R.string.about_licences), onBack = nav::back)
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
                item {
                    Text(
                        stringResource(R.string.about_licences_intro), style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                    )
                }
                items(COMPONENTS) { c ->
                    ComponentRow(c)
                    HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = scheme.outlineVariant.copy(alpha = 0.4f))
                }
            }
        }
    }
}

@Composable
private fun ComponentRow(c: Component) {
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    var open by rememberSaveable(c.name) { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxWidth()
            .animateContentSize()
            .clickable(enabled = c.file.isNotEmpty()) { open = !open }
            .padding(horizontal = 20.dp, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(c.name, style = MaterialTheme.typography.titleSmall)
                Text(c.detail, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                Spacer(Modifier.height(2.dp))
                Text(c.licence, style = MaterialTheme.typography.labelMedium, color = scheme.primary)
            }
            if (c.file.isNotEmpty()) Icon(if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = scheme.onSurfaceVariant)
        }
        if (open) {
            val text by produceState("", c.file) { value = withContext(Dispatchers.IO) { readLicence(context, c.file) } }
            Spacer(Modifier.height(10.dp))
            Text(
                text,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                color = scheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(scheme.surfaceVariant.copy(alpha = 0.5f))
                    .padding(12.dp),
            )
        }
    }
}

private fun readLicence(context: Context, file: String): String =
    runCatching { context.assets.open("licenses/$file").bufferedReader().use { it.readText() } }.getOrDefault("")
