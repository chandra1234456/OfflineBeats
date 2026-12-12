package com.chandra.offlinebeats

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.chandra.offlinebeats.ui.OfflineBeatsApp
import com.chandra.offlinebeats.ui.theme.OfflineBeatsTheme
//Design
//https://www.figma.com/community/file/1143115506742537849/musium-music-app-ui
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            OfflineBeatsTheme {
                OfflineBeatsApp()
            }
        }
    }
}
