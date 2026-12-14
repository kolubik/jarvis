package com.jarvis.core.voice

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Coordinates AudioFocus, runtime microphone permission awareness, and capture mode state.
 * Implemented by AndroidAudioSessionManager on Android devices and InMemoryAudioSessionManager in JVM tests.
 */
interface AudioSessionManager {
    val hasAudioFocus: StateFlow<Boolean>
    val permissionStatus: StateFlow<VoicePermissionStatus>

    fun refreshPermissionStatus(): VoicePermissionStatus
    fun updatePermissionResult(granted: Boolean, shouldShowRationale: Boolean)
    fun requestVoiceAudioFocus(): Boolean
    fun abandonVoiceAudioFocus()
}

class InMemoryAudioSessionManager(
    initialPermission: VoicePermissionStatus = VoicePermissionStatus.GRANTED,
    private val focusGrantResult: Boolean = true,
) : AudioSessionManager {

    private val _hasAudioFocus = MutableStateFlow(false)
    override val hasAudioFocus: StateFlow<Boolean> = _hasAudioFocus.asStateFlow()

    private val _permissionStatus = MutableStateFlow(initialPermission)
    override val permissionStatus: StateFlow<VoicePermissionStatus> = _permissionStatus.asStateFlow()

    override fun refreshPermissionStatus(): VoicePermissionStatus = _permissionStatus.value

    override fun updatePermissionResult(granted: Boolean, shouldShowRationale: Boolean) {
        _permissionStatus.value = when {
            granted -> VoicePermissionStatus.GRANTED
            shouldShowRationale -> VoicePermissionStatus.DENIED_CAN_RETRY
            else -> VoicePermissionStatus.PERMANENTLY_DENIED
        }
    }

    override fun requestVoiceAudioFocus(): Boolean {
        _hasAudioFocus.value = focusGrantResult
        return focusGrantResult
    }

    override fun abandonVoiceAudioFocus() {
        _hasAudioFocus.value = false
    }
}
