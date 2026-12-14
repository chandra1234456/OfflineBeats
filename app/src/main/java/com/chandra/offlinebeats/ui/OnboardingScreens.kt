package com.chandra.offlinebeats.ui

import com.chandra.offlinebeats.ui.theme.Brand
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.res.stringResource
import com.chandra.offlinebeats.R
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** Launch screen: the logo on black, fading in. */
@Composable
fun SplashScreen(onDone: () -> Unit) {
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        alpha.animateTo(1f, tween(500))
        delay(450)
        onDone()
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center,
    ) {
        Column(Modifier.alpha(alpha.value), horizontalAlignment = Alignment.CenterHorizontally) {
            LogoMark(Modifier.size(120.dp))
            Spacer(Modifier.height(16.dp))
            Text(
                "offlinebeats",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.primary,
                letterSpacing = 2.sp,
            )
        }
    }
}

/** Teal gradient note inside a ring, after the Musium logo shape. */
@Composable
fun LogoMark(modifier: Modifier = Modifier) {
    val teal = MaterialTheme.colorScheme.primary
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.linearGradient(listOf(Color(0xFF7FE7EC), Color(0xFF06A0B5))),
                radius = size.minDimension / 2.4f,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = size.minDimension / 9f),
            )
        }
        Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = teal, modifier = Modifier.fillMaxSize(0.5f))
    }
}

/** Welcome: hero art and tagline, "Get Started". */
@Composable
fun WelcomeScreen(onGetStarted: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize().background(Color(0xFF25B7C7))) {
        // Decorative bubbles + headphones instead of the stock photo.
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            drawCircle(Color(0x5506A0B5), radius = w * 0.18f, center = androidx.compose.ui.geometry.Offset(w * 0.22f, h * 0.12f))
            drawCircle(Color(0x5506A0B5), radius = w * 0.09f, center = androidx.compose.ui.geometry.Offset(w * 0.82f, h * 0.10f))
            drawCircle(Color(0x5506A0B5), radius = w * 0.12f, center = androidx.compose.ui.geometry.Offset(w * 0.78f, h * 0.30f))
        }
        Icon(
            Icons.Rounded.Headphones, null,
            tint = Color.White.copy(alpha = 0.92f),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 120.dp)
                .size(180.dp),
        )
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
            shape = RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp),
            color = Color(0xFF0B0B0B),
        ) {
            Column(
                Modifier
                    .safeDrawingPadding()
                    .padding(horizontal = 28.dp, vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // The highlighted words sit at %1$s, %2$s and %3$s, wherever each language puts them.
                val template = stringResource(R.string.core_tagline)
                val highlights = listOf(
                    stringResource(R.string.core_tagline_latest),
                    stringResource(R.string.core_tagline_greatest),
                    "offlinebeats",
                )
                Text(
                    buildAnnotatedString {
                        var last = 0
                        Regex("%(\\d)\\\$s").findAll(template).forEach { m ->
                            append(template.substring(last, m.range.first))
                            val word = highlights.getOrNull(m.groupValues[1].toInt() - 1).orEmpty()
                            withStyle(SpanStyle(color = scheme.primary)) { append(word) }
                            last = m.range.last + 1
                        }
                        append(template.substring(last))
                    },
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(24.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(width = 28.dp, height = 5.dp).clip(RoundedCornerShape(50)).background(scheme.primary))
                    Box(Modifier.size(width = 28.dp, height = 5.dp).clip(RoundedCornerShape(50)).background(Color.White))
                }
                Spacer(Modifier.height(28.dp))
                TealButton(stringResource(R.string.core_get_started), onGetStarted)
            }
        }
    }
}

/**
 * "Let's get you in". Musium signs in with Google / Facebook / Apple; OfflineBeats has no
 * accounts (that would need the internet), so you either continue as a guest or set a profile
 * name that stays on the device.
 */
@Composable
fun GetInScreen(onBack: () -> Unit, onGuest: () -> Unit, onCreateProfile: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxSize(), color = scheme.background) {
        Column(Modifier.safeDrawingPadding().padding(horizontal = 24.dp)) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.core_back)) }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .padding(horizontal = 24.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Brand.colors.logoTile),
                contentAlignment = Alignment.Center,
            ) { LogoMark(Modifier.size(120.dp)) }
            Spacer(Modifier.height(28.dp))
            Text(stringResource(R.string.core_lets_get_you_in), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.align(Alignment.CenterHorizontally))
            Spacer(Modifier.height(28.dp))
            OptionRow(Icons.Rounded.Person, stringResource(R.string.core_create_local_profile), onCreateProfile)
            Spacer(Modifier.height(12.dp))
            OptionRow(Icons.Rounded.Headphones, stringResource(R.string.core_continue_guest), onGuest)
            Spacer(Modifier.height(20.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).height(1.dp).background(scheme.outline))
                Text("  ${stringResource(R.string.core_no_account_needed)}  ", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                Box(Modifier.weight(1f).height(1.dp).background(scheme.outline))
            }
            Spacer(Modifier.height(20.dp))
            Row(Modifier.align(Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.OfflinePin, null, tint = scheme.primary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    stringResource(R.string.core_stays_on_device),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun OptionRow(icon: ImageVector, text: String, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(52.dp),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Text(text, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
    }
}

/** Musium's "Login to your account", as a local profile: just a name, saved on the device. */
@Composable
fun ProfileSetupScreen(onBack: () -> Unit, onDone: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    val scheme = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxSize(), color = scheme.background) {
        Column(Modifier.safeDrawingPadding().padding(horizontal = 24.dp)) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.core_back)) }
            Spacer(Modifier.height(8.dp))
            LogoMark(Modifier.size(110.dp).align(Alignment.CenterHorizontally))
            Spacer(Modifier.height(20.dp))
            Text(stringResource(R.string.core_create_profile), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.align(Alignment.CenterHorizontally))
            Spacer(Modifier.height(28.dp))
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(40) },
                leadingIcon = { Icon(Icons.Rounded.Person, null) },
                placeholder = { Text(stringResource(R.string.core_your_name)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onDone(name) }),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(24.dp))
            TealButton(stringResource(R.string.core_continue), { onDone(name) })
            Spacer(Modifier.height(16.dp))
            Text(
                stringResource(R.string.core_profile_note),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
fun TealButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = Color.White,
        ),
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp),
    ) { Text(text, style = MaterialTheme.typography.titleSmall) }
}
