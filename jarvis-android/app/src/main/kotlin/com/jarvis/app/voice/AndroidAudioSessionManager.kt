package com.jarvis.app.voice

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import androidx.core.content.ContextCompat
import com.jarvis.core.voice.AudioSessionManager
import com.jarvis.core.voice.VoicePermissionStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Android AudioManager & runtime RECORD_AUDIO permission coordinator.
 */
class AndroidAudioSessionManager(
    private val context: Context,
    private val onExternalFocusLoss: () -> Unit = {},
) : AudioSessionManager {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private val _hasAudioFocus = MutableStateFlow(false)
    override val hasAudioFocus: StateFlow<Boolean> = _hasAudioFocus.asStateFlow()

    private val _permissionStatus = MutableStateFlow(checkCurrentPermission())
    override val permissionStatus: StateFlow<VoicePermissionStatus> = _permissionStatus.asStateFlow()

    private var activeFocusRequest: AudioFocusRequest? = null

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                _hasAudioFocus.value = false
                onExternalFocusLoss()
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                _hasAudioFocus.value = true
            }
        }
    }

    override fun refreshPermissionStatus(): VoicePermissionStatus {
        val current = checkCurrentPermission()
        if (current == VoicePermissionStatus.GRANTED || _permissionStatus.value == VoicePermissionStatus.UNKNOWN) {
            _permissionStatus.value = current
        } else if (current != VoicePermissionStatus.GRANTED && _permissionStatus.value == VoicePermissionStatus.GRANTED) {
            _permissionStatus.value = VoicePermissionStatus.DENIED_CAN_RETRY
        }
        return _permissionStatus.value
    }

    override fun updatePermissionResult(granted: Boolean, shouldShowRationale: Boolean) {
        _permissionStatus.value = when {
            granted -> VoicePermissionStatus.GRANTED
            shouldShowRationale -> VoicePermissionStatus.DENIED_CAN_RETRY
            else -> VoicePermissionStatus.PERMANENTLY_DENIED
        }
    }

    override fun requestVoiceAudioFocus(): Boolean {
        val manager = audioManager ?: return true
        if (_hasAudioFocus.value) return true

        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            .setWillPauseWhenDucked(false)
            .setOnAudioFocusChangeListener(focusChangeListener)
            .build()

        val result = manager.requestAudioFocus(request)
        val granted = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        if (granted) {
            activeFocusRequest = request
        }
        _hasAudioFocus.value = granted
        return granted
    }

    override fun abandonVoiceAudioFocus() {
        val manager = audioManager
        val request = activeFocusRequest
        if (manager != null && request != null) {
            runCatching { manager.abandonAudioFocusRequest(request) }
        }
        activeFocusRequest = null
        _hasAudioFocus.value = false
    }

    private fun checkCurrentPermission(): VoicePermissionStatus {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        return if (granted) VoicePermissionStatus.GRANTED else VoicePermissionStatus.UNKNOWN
    }
}
