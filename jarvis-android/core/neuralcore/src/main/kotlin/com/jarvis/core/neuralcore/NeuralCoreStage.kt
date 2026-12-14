package com.jarvis.core.neuralcore

import android.view.SurfaceView
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.jarvis.core.domain.AudioEnvelope
import com.jarvis.core.domain.CoreState
import com.jarvis.core.domain.QualityTier

@Composable
fun NeuralCoreStage(
    coreState: CoreState,
    audioEnvelope: AudioEnvelope,
    audioReactivity: Float,
    reducedMotion: Boolean,
    qualityTier: QualityTier,
    thermalThrottled: Boolean,
    viewportMode: NeuralCoreViewportMode,
    modifier: Modifier = Modifier,
    interactiveInspection: Boolean = true,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val renderer = remember(context) {
        NeuralCoreRenderer(context.applicationContext)
    }

    LaunchedEffect(
        coreState,
        audioEnvelope,
        audioReactivity,
        reducedMotion,
        qualityTier,
        thermalThrottled,
        viewportMode,
    ) {
        renderer.updateState(
            state = coreState,
            envelope = audioEnvelope,
            reactivity = audioReactivity,
            reducedMotion = reducedMotion,
            qualityTier = qualityTier,
            thermalThrottled = thermalThrottled,
            viewportMode = viewportMode,
        )
    }

    DisposableEffect(lifecycleOwner, renderer) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> renderer.resume()
                Lifecycle.Event.ON_PAUSE -> renderer.pause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            renderer.destroy()
        }
    }

    val dragModifier = if (interactiveInspection) {
        Modifier.pointerInput(renderer) {
            detectDragGestures { change, dragAmount ->
                change.consume()
                renderer.addUserDragImpulse(dragAmount.x, dragAmount.y)
            }
        }
    } else {
        Modifier
    }

    Box(modifier = modifier.then(dragModifier)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                SurfaceView(ctx).apply {
                    setZOrderOnTop(false)
                    renderer.attachToSurfaceView(this)
                }
            },
        )
    }
}
