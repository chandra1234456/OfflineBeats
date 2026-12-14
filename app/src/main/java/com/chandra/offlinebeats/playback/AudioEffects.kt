package com.chandra.offlinebeats.playback

import android.content.Context
import com.chandra.offlinebeats.R
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.Virtualizer
import android.os.Build
import com.chandra.offlinebeats.data.LocalStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class EqState(
    val available: Boolean = false,
    val enabled: Boolean = false,
    /** Band centre frequencies in Hz. */
    val frequencies: List<Int> = emptyList(),
    /** Band levels in millibels. */
    val levels: List<Int> = emptyList(),
    val minLevel: Int = -1500,
    val maxLevel: Int = 1500,
    val presets: List<String> = emptyList(),
    /** -1 = custom. */
    val preset: Int = -1,
    val bassSupported: Boolean = false,
    val bass: Int = 0,
    val virtualizerSupported: Boolean = false,
    val virtualizer: Int = 0,
)

/**
 * Equalizer, bass boost and "3D" virtualizer on the player's audio session,
 * using the effects built into Android. Settings are saved on the device.
 */
object AudioEffects {

    private var store: LocalStore? = null
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null

    private val _state = MutableStateFlow(EqState())
    val state: StateFlow<EqState> = _state.asStateFlow()

    fun attach(context: Context, audioSessionId: Int) {
        release()
        val prefs = LocalStore(context.applicationContext).also { store = it }
        equalizer = runCatching { Equalizer(0, audioSessionId) }.getOrNull()
        bassBoost = runCatching { BassBoost(0, audioSessionId) }.getOrNull()
        virtualizer = runCatching { Virtualizer(0, audioSessionId) }.getOrNull()

        equalizer?.let { eq ->
            runCatching {
                val saved = prefs.eqBands
                if (prefs.eqPreset >= 0 && prefs.eqPreset < eq.numberOfPresets) {
                    eq.usePreset(prefs.eqPreset.toShort())
                } else if (saved.size == eq.numberOfBands.toInt()) {
                    saved.forEachIndexed { band, level -> eq.setBandLevel(band.toShort(), level.toShort()) }
                }
            }
        }
        runCatching { if (bassBoost?.strengthSupported == true) bassBoost?.setStrength(prefs.bassBoost.toShort()) }
        runCatching { if (virtualizer?.strengthSupported == true) virtualizer?.setStrength(prefs.virtualizer.toShort()) }
        applyEnabled(prefs.eqEnabled)
        publish()
    }

    fun release() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        runCatching { virtualizer?.release() }
        equalizer = null
        bassBoost = null
        virtualizer = null
    }

    fun setEnabled(enabled: Boolean) {
        store?.eqEnabled = enabled
        applyEnabled(enabled)
        publish()
    }

    fun usePreset(index: Int) {
        val eq = equalizer ?: return
        runCatching { eq.usePreset(index.toShort()) }
        store?.eqPreset = index
        saveBands()
        if (!_state.value.enabled) setEnabled(true) else publish()
    }

    fun setBandLevel(band: Int, levelMb: Int) {
        val eq = equalizer ?: return
        runCatching { eq.setBandLevel(band.toShort(), levelMb.toShort()) }
        store?.eqPreset = -1
        saveBands()
        if (!_state.value.enabled) setEnabled(true) else publish()
    }

    fun setBass(strength: Int) {
        val v = strength.coerceIn(0, 1000)
        runCatching { bassBoost?.setStrength(v.toShort()) }
        store?.bassBoost = v
        if (!_state.value.enabled) setEnabled(true) else publish()
    }

    fun setVirtualizer(strength: Int) {
        val v = strength.coerceIn(0, 1000)
        runCatching { virtualizer?.setStrength(v.toShort()) }
        store?.virtualizer = v
        if (!_state.value.enabled) setEnabled(true) else publish()
    }

    private fun applyEnabled(enabled: Boolean) {
        runCatching { equalizer?.setEnabled(enabled) }
        runCatching { bassBoost?.setEnabled(enabled) }
        runCatching { virtualizer?.setEnabled(enabled) }
    }

    private fun saveBands() {
        val eq = equalizer ?: return
        store?.eqBands = (0 until eq.numberOfBands).map { eq.getBandLevel(it.toShort()).toInt() }
    }

    private fun publish() {
        val eq = equalizer
        val prefs = store
        _state.value = if (eq == null) {
            EqState(available = false)
        } else runCatching {
            val range = eq.bandLevelRange
            EqState(
                available = true,
                enabled = prefs?.eqEnabled ?: false,
                frequencies = (0 until eq.numberOfBands).map { eq.getCenterFreq(it.toShort()) / 1000 },
                levels = (0 until eq.numberOfBands).map { eq.getBandLevel(it.toShort()).toInt() },
                minLevel = range[0].toInt(),
                maxLevel = range[1].toInt(),
                presets = (0 until eq.numberOfPresets).map { eq.getPresetName(it.toShort()) },
                preset = prefs?.eqPreset ?: -1,
                bassSupported = bassBoost?.strengthSupported == true,
                bass = prefs?.bassBoost ?: 0,
                virtualizerSupported = virtualizer?.strengthSupported == true,
                virtualizer = prefs?.virtualizer ?: 0,
            )
        }.getOrDefault(EqState(available = false))
    }

    /** "Built-in speaker", "Wired headphones", "Bluetooth" … for the output picker label. */
    fun currentOutputName(context: Context): String {
        val am = context.getSystemService(AudioManager::class.java) ?: return context.getString(R.string.core_output_speaker)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return context.getString(R.string.core_output_phone)
        val devices = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val types = devices.map { it.type }.toSet()
        return when {
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP in types -> context.getString(R.string.core_output_bluetooth)
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES in types || AudioDeviceInfo.TYPE_WIRED_HEADSET in types -> context.getString(R.string.core_output_wired)
            AudioDeviceInfo.TYPE_USB_HEADSET in types -> context.getString(R.string.core_output_usb)
            else -> context.getString(R.string.core_output_speakers)
        }
    }
}
