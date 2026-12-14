package com.chandra.offlinebeats.ui

import com.chandra.offlinebeats.R
import com.chandra.offlinebeats.ui.theme.Brand
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chandra.offlinebeats.playback.AudioEffects
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun EqualizerScreen(nav: Navigator) {
    val eq by AudioEffects.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val output = remember { AudioEffects.currentOutputName(context) }
    val scheme = MaterialTheme.colorScheme

    Surface(Modifier.fillMaxSize(), color = scheme.background) {
        Column(Modifier.safeDrawingPadding()) {
            TopBar(stringResource(R.string.player_equalizer), onBack = nav::back) {
                Switch(
                    checked = eq.enabled,
                    onCheckedChange = AudioEffects::setEnabled,
                    enabled = eq.available,
                    colors = SwitchDefaults.colors(checkedTrackColor = scheme.primaryContainer),
                    modifier = Modifier.padding(end = 12.dp),
                )
            }

            if (!eq.available) {
                CenterMessage {
                    Text(
                        stringResource(R.string.player_eq_unavailable),
                        textAlign = TextAlign.Center,
                        color = scheme.onSurfaceVariant,
                    )
                }
                return@Column
            }

            Column(Modifier.verticalScroll(rememberScrollState())) {
                // Output device (read-only label, like Musium's picker)
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = scheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, scheme.primary.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                        .fillMaxWidth(),
                ) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Headphones, null, tint = scheme.primary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(output.uppercase(), style = MaterialTheme.typography.labelMedium, color = scheme.primary)
                    }
                }

                Text(
                    stringResource(R.string.player_presets),
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 20.dp, top = 8.dp),
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item { Pill(stringResource(R.string.player_custom), eq.preset == -1) { /* custom = current band levels */ } }
                    itemsIndexed(eq.presets) { i, name -> Pill(name, eq.preset == i) { AudioEffects.usePreset(i) } }
                }

                // Bands
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    eq.levels.forEachIndexed { band, level ->
                        Column(Modifier.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                            VerticalSlider(
                                fraction = (level - eq.minLevel).toFloat() / (eq.maxLevel - eq.minLevel).coerceAtLeast(1),
                                onChange = { f ->
                                    AudioEffects.setBandLevel(band, (eq.minLevel + f * (eq.maxLevel - eq.minLevel)).roundToInt())
                                },
                                modifier = Modifier.weight(1f).width(36.dp),
                            )
                            Spacer(Modifier.height(6.dp))
                            Text("%+d".format(level / 100), style = MaterialTheme.typography.labelSmall, color = scheme.primary)
                            Text(formatHz(eq.frequencies.getOrNull(band) ?: 0), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                        }
                    }
                }

                // Knobs
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    if (eq.bassSupported) {
                        Knob(stringResource(R.string.player_bass_boost), eq.bass / 1000f) { AudioEffects.setBass((it * 1000).roundToInt()) }
                    }
                    if (eq.virtualizerSupported) {
                        Knob(stringResource(R.string.player_effect_3d), eq.virtualizer / 1000f) { AudioEffects.setVirtualizer((it * 1000).roundToInt()) }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

private fun formatHz(hz: Int): String = if (hz >= 1000) "%.1fk".format(hz / 1000f).replace(".0k", "k") else "$hz"

/** Teal fill from the bottom with a white thumb; drag or tap to set. */
@Composable
private fun VerticalSlider(fraction: Float, onChange: (Float) -> Unit, modifier: Modifier = Modifier) {
    val teal = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val thumb = Brand.colors.thumb
    var height by remember { mutableFloatStateOf(1f) }
    fun valueAt(y: Float) = (1f - y / height).coerceIn(0f, 1f)
    Canvas(
        modifier
            .onSizeChanged { height = it.height.toFloat().coerceAtLeast(1f) }
            .pointerInput(Unit) {
                detectTapGestures { onChange(valueAt(it.y)) }
            }
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    change.consume()
                    onChange(valueAt(change.position.y))
                }
            }
    ) {
        val w = 8.dp.toPx()
        val x = (size.width - w) / 2
        drawRoundRect(track, topLeft = Offset(x, 0f), size = Size(w, size.height), cornerRadius = CornerRadius(w / 2))
        val f = fraction.coerceIn(0f, 1f)
        val top = size.height * (1 - f)
        drawRoundRect(
            Brush.verticalGradient(listOf(teal, teal.copy(alpha = 0.55f)), startY = top, endY = size.height),
            topLeft = Offset(x, top),
            size = Size(w, size.height - top),
            cornerRadius = CornerRadius(w / 2),
        )
        drawCircle(thumb, radius = 9.dp.toPx(), center = Offset(size.width / 2, top.coerceIn(9.dp.toPx(), size.height - 9.dp.toPx())))
    }
}

/** Round knob with a teal arc: drag up / right to increase. */
@Composable
private fun Knob(label: String, value: Float, onChange: (Float) -> Unit) {
    val teal = MaterialTheme.colorScheme.primary
    val ring = MaterialTheme.colorScheme.surfaceContainerHighest
    val face = Brand.colors.knobFace
    var current by remember(value) { mutableFloatStateOf(value) }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(
            Modifier
                .size(110.dp)
                .pointerInput(Unit) {
                    detectDragGestures(onDragEnd = { onChange(current) }) { change, amount ->
                        change.consume()
                        current = (current + (amount.x - amount.y) / 400f).coerceIn(0f, 1f)
                        onChange(current)
                    }
                }
        ) {
            val stroke = 6.dp.toPx()
            val r = size.minDimension / 2 - stroke
            drawCircle(Brush.radialGradient(face), radius = r)
            drawArc(ring, 135f, 270f, false, style = Stroke(stroke, cap = StrokeCap.Round), topLeft = Offset(stroke, stroke), size = Size(size.width - 2 * stroke, size.height - 2 * stroke))
            drawArc(teal, 135f, 270f * current, false, style = Stroke(stroke, cap = StrokeCap.Round), topLeft = Offset(stroke, stroke), size = Size(size.width - 2 * stroke, size.height - 2 * stroke))
            val angle = Math.toRadians((135 + 270 * current).toDouble())
            val dot = Offset(center.x + (r * 0.6f) * cos(angle).toFloat(), center.y + (r * 0.6f) * sin(angle).toFloat())
            drawCircle(teal, radius = 5.dp.toPx(), center = dot)
        }
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.player_knob_value, label, (current * 100).roundToInt()), style = MaterialTheme.typography.labelMedium, color = teal, fontWeight = FontWeight.SemiBold)
    }
}
