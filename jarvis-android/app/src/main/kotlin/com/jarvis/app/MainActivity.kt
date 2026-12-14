package com.jarvis.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.getValue
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jarvis.app.ui.JarvisAppShell
import com.jarvis.core.designsystem.JarvisTheme

class MainActivity : ComponentActivity() {

    private val viewModel: JarvisViewModel by viewModels()
    private var thermalListener: PowerManager.OnThermalStatusChangedListener? = null

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )

        syncSystemAccessibilityMotion()
        syncMicrophonePermissionState()
        registerThermalListener()

        setContent {
            val uiState by viewModel.controller.uiState.collectAsStateWithLifecycle()
            val windowSizeClass = calculateWindowSizeClass(this)

            JarvisTheme(highContrastHud = uiState.settings.highContrastHud) {
                JarvisAppShell(
                    uiState = uiState,
                    widthSizeClass = windowSizeClass.widthSizeClass,
                    controller = viewModel.controller,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        syncSystemAccessibilityMotion()
        syncMicrophonePermissionState()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            // Foreground-only microphone policy: never capture audio in background.
            viewModel.controller.onAppBackgrounded()
        }
    }

    override fun onDestroy() {
        unregisterThermalListener()
        super.onDestroy()
    }

    private fun syncMicrophonePermissionState() {
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            viewModel.controller.onMicrophonePermissionResult(
                granted = true,
                shouldShowRationale = false,
                autoStartOnGrant = false,
            )
        } else {
            val rationale = ActivityCompat.shouldShowRequestPermissionRationale(
                this,
                Manifest.permission.RECORD_AUDIO,
            )
            if (rationale) {
                viewModel.controller.onMicrophonePermissionResult(
                    granted = false,
                    shouldShowRationale = true,
                    autoStartOnGrant = false,
                )
            }
        }
    }

    private fun syncSystemAccessibilityMotion() {
        val animScale = runCatching {
            Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1.0f)
        }.getOrDefault(1.0f)
        viewModel.controller.setSystemReducedMotion(animScale == 0f)
    }

    private fun registerThermalListener() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        viewModel.controller.setThermalThrottled(
            pm.currentThermalStatus >= PowerManager.THERMAL_STATUS_MODERATE,
        )
        val listener = PowerManager.OnThermalStatusChangedListener { status ->
            viewModel.controller.setThermalThrottled(status >= PowerManager.THERMAL_STATUS_MODERATE)
        }
        thermalListener = listener
        pm.addThermalStatusListener(listener)
    }

    private fun unregisterThermalListener() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        thermalListener?.let { pm.removeThermalStatusListener(it) }
        thermalListener = null
    }
}
