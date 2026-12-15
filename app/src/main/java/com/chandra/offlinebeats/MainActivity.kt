package com.chandra.offlinebeats

import com.chandra.offlinebeats.enhancer.EnhanceWorker
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chandra.offlinebeats.data.AppLanguage
import com.chandra.offlinebeats.ui.MusicViewModel
import com.chandra.offlinebeats.ui.OfflineBeatsApp
import com.chandra.offlinebeats.ui.theme.OfflineBeatsTheme
import java.util.Locale
//Design
//https://www.figma.com/community/file/1143115506742537849/musium-music-app-ui
class MainActivity : ComponentActivity() {

    private val vm: MusicViewModel by viewModels()

    /** Language this activity was created with; choosing another restarts it. */
    private var appliedLanguage = ""

    override fun attachBaseContext(newBase: Context) {
        appliedLanguage = languageOf(newBase)
        super.attachBaseContext(localized(newBase, appliedLanguage))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handleIncoming(intent)
        val language = AppLanguage.resolve(appliedLanguage)
        setContent {
            val appearance by vm.appearance.collectAsStateWithLifecycle()
            val chosen by vm.languageTag.collectAsStateWithLifecycle()
            LaunchedEffect(chosen) { if (chosen != appliedLanguage) recreate() }
            OfflineBeatsTheme(appearance, roomyText = language.needsRoomyText) {
                OfflineBeatsApp(vm)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncoming(intent)
    }

    /** A .songpack (or audio file) opened from WhatsApp, Telegram, Bluetooth, a file manager, … */
    private fun handleIncoming(intent: Intent?) {
        val uri: Uri? = when (intent?.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> if (Build.VERSION.SDK_INT >= 33) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
            else -> null
        }
        if (uri != null) vm.openPack(uri)
        if (intent?.getBooleanExtra(EnhanceWorker.EXTRA_OPEN, false) == true) vm.requestEnhancer(true)
    }

    companion object {
        fun languageOf(context: Context): String =
            context.getSharedPreferences("offlinebeats", MODE_PRIVATE).getString("language", "").orEmpty()

        /** A context whose resources use the app's chosen language ("" = the phone's). */
        fun localized(base: Context, tag: String): Context {
            if (tag.isEmpty()) return base
            val locale = Locale.forLanguageTag(tag)
            Locale.setDefault(locale)
            val config = Configuration(base.resources.configuration).apply { setLocale(locale) }
            return base.createConfigurationContext(config)
        }
    }
}
