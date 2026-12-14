package com.chandra.offlinebeats.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chandra.offlinebeats.R
import com.chandra.offlinebeats.data.AppLanguage
import com.chandra.offlinebeats.ui.theme.AccentPalette
import com.chandra.offlinebeats.ui.theme.Brand
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private class IntroPage(val icon: ImageVector, val title: Int, val body: Int, val art: @Composable (Color, Color) -> Unit)

/**
 * First-run intro after the splash: four swipeable pages about what makes OfflineBeats different,
 * with the language picker right on the first page.
 */
@Composable
fun IntroScreen(vm: MusicViewModel, onDone: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val accent = Brand.colors.accentGradient
    val bright = accent.first()
    val deep = accent.last()
    val pages = listOf(
        IntroPage(Icons.Rounded.OfflinePin, R.string.intro_offline_title, R.string.intro_offline_body) { a, b -> PulseArt(a, b) },
        IntroPage(Icons.Rounded.Lyrics, R.string.intro_lyrics_title, R.string.intro_lyrics_body) { a, b -> OrbitArt(a, b) },
        IntroPage(Icons.Rounded.QrCode2, R.string.intro_share_title, R.string.intro_share_body) { a, b -> BeamArt(a, b) },
        IntroPage(Icons.Rounded.Brush, R.string.intro_style_title, R.string.intro_style_body) { _, _ -> PaletteArt() },
    )
    val pager = rememberPagerState { pages.size }
    val scope = rememberCoroutineScope()
    val last = pager.currentPage == pages.lastIndex
    val language by vm.languageTag.collectAsStateWithLifecycle()

    Surface(Modifier.fillMaxSize(), color = scheme.background) {
        Box(Modifier.fillMaxSize()) {
            // Soft accent glow behind everything.
            Canvas(Modifier.fillMaxSize()) {
                drawCircle(Brush.radialGradient(listOf(bright.copy(alpha = 0.28f), Color.Transparent), center = Offset(size.width * 0.5f, size.height * 0.3f), radius = size.width * 0.9f))
            }
            Column(Modifier.safeDrawingPadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    LogoMark(Modifier.padding(start = 12.dp).size(32.dp))
                    Text("offlinebeats", style = MaterialTheme.typography.titleMedium, color = scheme.primary, modifier = Modifier.padding(start = 8.dp).weight(1f))
                    if (!last) TextButton(onClick = onDone) { Text(stringResource(R.string.intro_skip), color = scheme.onSurfaceVariant) }
                }
                if (pager.currentPage == 0) {
                    // Pick the app language before anything else.
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val current = AppLanguage.resolve(language)
                        AppLanguage.entries.forEach { l -> Pill(l.nativeName, l == current) { vm.setLanguage(l.tag) } }
                    }
                } else {
                    Spacer(Modifier.height(48.dp))
                }
                HorizontalPager(pager, Modifier.weight(1f)) { i ->
                    val page = pages[i]
                    Column(
                        Modifier.fillMaxSize().padding(horizontal = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Box(Modifier.size(240.dp), contentAlignment = Alignment.Center) {
                            page.art(bright, deep)
                            Box(
                                Modifier
                                    .size(96.dp)
                                    .clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(bright, deep))),
                                contentAlignment = Alignment.Center,
                            ) { Icon(page.icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(48.dp)) }
                        }
                        Spacer(Modifier.height(28.dp))
                        Text(
                            stringResource(page.title),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            stringResource(page.body),
                            style = MaterialTheme.typography.bodyLarge,
                            color = scheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        pages.indices.forEach { i ->
                            val w by animateDpAsState(if (i == pager.currentPage) 28.dp else 8.dp, label = "dot")
                            Box(
                                Modifier
                                    .size(width = w, height = 8.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(if (i == pager.currentPage) scheme.primary else scheme.onSurfaceVariant.copy(alpha = 0.35f))
                            )
                        }
                    }
                    TealButton(
                        stringResource(if (last) R.string.core_get_started else R.string.intro_next),
                        onClick = { if (last) onDone() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } },
                        modifier = Modifier.width(160.dp),
                    )
                }
            }
        }
    }
}

/** Rings pulsing outwards: music that needs no signal. */
@Composable
private fun PulseArt(a: Color, b: Color) {
    val t by rememberInfiniteTransition(label = "pulse").animateFloat(0f, 1f, infiniteRepeatable(tween(2400, easing = LinearEasing)), label = "t")
    Canvas(Modifier.fillMaxSize()) {
        repeat(3) { k ->
            val p = (t + k / 3f) % 1f
            drawCircle(a.copy(alpha = (1f - p) * 0.6f), radius = size.minDimension * (0.22f + p * 0.28f), style = Stroke(width = 3.dp.toPx()))
        }
        drawCircle(b.copy(alpha = 0.15f), radius = size.minDimension * 0.25f)
    }
}

/** Script letters orbiting the icon: lyrics in Telugu, Hindi, Tamil, Kannada and English. */
@Composable
private fun OrbitArt(a: Color, b: Color) {
    val angle by rememberInfiniteTransition(label = "orbit").animateFloat(0f, 360f, infiniteRepeatable(tween(16000, easing = LinearEasing)), label = "a")
    val letters = listOf("అ", "अ", "அ", "ಅ", "A")
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) { drawCircle(a.copy(alpha = 0.35f), radius = size.minDimension * 0.4f, style = Stroke(width = 1.5.dp.toPx())) }
        letters.forEachIndexed { i, l ->
            val rad = (angle + i * 72f) * PI.toFloat() / 180f
            Box(
                Modifier
                    .offset(x = (cos(rad) * 96).dp, y = (sin(rad) * 96).dp)
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(b.copy(alpha = 0.85f)),
                contentAlignment = Alignment.Center,
            ) { Text(l, color = Color.White, style = MaterialTheme.typography.titleMedium) }
        }
    }
}

/** Two phones with a beam between them: phone-to-phone sharing. */
@Composable
private fun BeamArt(a: Color, b: Color) {
    val t by rememberInfiniteTransition(label = "beam").animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "t")
    val tilt by rememberInfiniteTransition(label = "tilt").animateFloat(-6f, 6f, infiniteRepeatable(tween(1800), RepeatMode.Reverse), label = "r")
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            val y = size.height * 0.85f
            repeat(5) { k ->
                val p = (t + k / 5f) % 1f
                drawCircle(a.copy(alpha = 1f - p), radius = 5.dp.toPx(), center = Offset(size.width * (0.18f + 0.64f * p), y))
            }
        }
        listOf(Alignment.BottomStart, Alignment.BottomEnd).forEachIndexed { i, al ->
            Box(
                Modifier
                    .align(al)
                    .rotate(if (i == 0) tilt else -tilt)
                    .size(width = 40.dp, height = 70.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(b.copy(alpha = 0.8f))
                    .padding(4.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(Color.Black.copy(alpha = 0.6f))
            )
        }
    }
}

/** Accent colours floating around: themes, colours and fonts. */
@Composable
private fun PaletteArt() {
    val s by rememberInfiniteTransition(label = "pal").animateFloat(0.92f, 1.08f, infiniteRepeatable(tween(1400), RepeatMode.Reverse), label = "s")
    val colors = AccentPalette.entries.take(8)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        colors.forEachIndexed { i, c ->
            val rad = (i * 45f) * PI.toFloat() / 180f
            Box(
                Modifier
                    .offset(x = (cos(rad) * 100).dp, y = (sin(rad) * 100).dp)
                    .scale(if (i % 2 == 0) s else 2f - s)
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(c.bright, c.base)))
            )
        }
    }
}
