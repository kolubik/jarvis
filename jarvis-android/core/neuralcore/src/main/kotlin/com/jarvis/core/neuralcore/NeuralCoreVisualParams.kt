package com.jarvis.core.neuralcore

import com.jarvis.core.domain.AudioEnvelope
import com.jarvis.core.domain.CoreState
import kotlin.math.exp

data class RgbColor(val r: Float, val g: Float, val b: Float) {
    fun lerpTo(target: RgbColor, t: Float): RgbColor {
        val clamped = t.coerceIn(0f, 1f)
        return RgbColor(
            r = r + (target.r - r) * clamped,
            g = g + (target.g - g) * clamped,
            b = b + (target.b - b) * clamped,
        )
    }
}

data class NeuralCoreVisualProfile(
    val primaryColor: RgbColor,
    val secondaryColor: RgbColor,
    val emissiveIntensity: Float,
    val ringSpeedInner: Float,
    val ringSpeedMid: Float,
    val ringSpeedOuter: Float,
    val ringAperture: Float,
    val nucleusScale: Float,
    val vertexTurbulence: Float,
    val particleSpread: Float,
    val particleOpacity: Float,
    val latticeOpacity: Float,
    val bloomStrength: Float,
    val cameraYOffset: Float,
)

object NeuralCoreProfiles {
    private val cyan = RgbColor(0.024f, 0.714f, 0.831f)       // #06B6D4
    private val cyanBright = RgbColor(0.133f, 0.827f, 0.933f) // #22D3EE
    private val emerald = RgbColor(0.063f, 0.725f, 0.506f)    // #10B981
    private val emeraldBright = RgbColor(0.204f, 0.827f, 0.600f)
    private val amber = RgbColor(0.961f, 0.620f, 0.043f)      // #F59E0B
    private val amberWarm = RgbColor(0.984f, 0.749f, 0.141f)
    private val crimson = RgbColor(0.937f, 0.267f, 0.267f)    // #EF4444
    private val crimsonDeep = RgbColor(0.725f, 0.110f, 0.110f)
    private val slate = RgbColor(0.392f, 0.455f, 0.545f)      // #64748B
    private val slateDim = RgbColor(0.180f, 0.220f, 0.290f)
    private val indigoMuted = RgbColor(0.388f, 0.400f, 0.945f)

    fun forState(state: CoreState): NeuralCoreVisualProfile = when (state) {
        CoreState.IDLE -> NeuralCoreVisualProfile(
            primaryColor = cyan,
            secondaryColor = emerald,
            emissiveIntensity = 1.6f,
            ringSpeedInner = 0.28f,
            ringSpeedMid = -0.19f,
            ringSpeedOuter = 0.11f,
            ringAperture = 1.00f,
            nucleusScale = 1.00f,
            vertexTurbulence = 0.035f,
            particleSpread = 1.00f,
            particleOpacity = 0.62f,
            latticeOpacity = 0.34f,
            bloomStrength = 0.22f,
            cameraYOffset = 0.0f,
        )
        CoreState.LISTENING -> NeuralCoreVisualProfile(
            primaryColor = cyanBright,
            secondaryColor = emeraldBright,
            emissiveIntensity = 2.6f,
            ringSpeedInner = 0.56f,
            ringSpeedMid = -0.44f,
            ringSpeedOuter = 0.24f,
            ringAperture = 1.10f,
            nucleusScale = 1.06f,
            vertexTurbulence = 0.075f,
            particleSpread = 1.18f,
            particleOpacity = 0.88f,
            latticeOpacity = 0.58f,
            bloomStrength = 0.30f,
            cameraYOffset = 0.0f,
        )
        CoreState.THINKING -> NeuralCoreVisualProfile(
            primaryColor = RgbColor(0.220f, 0.741f, 0.973f),
            secondaryColor = emeraldBright,
            emissiveIntensity = 3.1f,
            ringSpeedInner = 1.38f,
            ringSpeedMid = -1.12f,
            ringSpeedOuter = 0.78f,
            ringAperture = 0.94f,
            nucleusScale = 0.98f,
            vertexTurbulence = 0.110f,
            particleSpread = 0.90f,
            particleOpacity = 0.94f,
            latticeOpacity = 0.76f,
            bloomStrength = 0.34f,
            cameraYOffset = 0.0f,
        )
        CoreState.SPEAKING -> NeuralCoreVisualProfile(
            primaryColor = emeraldBright,
            secondaryColor = cyanBright,
            emissiveIntensity = 3.2f,
            ringSpeedInner = 0.78f,
            ringSpeedMid = -0.62f,
            ringSpeedOuter = 0.36f,
            ringAperture = 1.14f,
            nucleusScale = 1.10f,
            vertexTurbulence = 0.125f,
            particleSpread = 1.24f,
            particleOpacity = 0.96f,
            latticeOpacity = 0.64f,
            bloomStrength = 0.36f,
            cameraYOffset = 0.0f,
        )
        CoreState.EXECUTING -> NeuralCoreVisualProfile(
            primaryColor = emerald,
            secondaryColor = RgbColor(0.176f, 0.831f, 0.749f),
            emissiveIntensity = 2.8f,
            ringSpeedInner = 1.05f,
            ringSpeedMid = 1.05f,
            ringSpeedOuter = 1.05f,
            ringAperture = 0.90f,
            nucleusScale = 1.02f,
            vertexTurbulence = 0.055f,
            particleSpread = 0.86f,
            particleOpacity = 0.85f,
            latticeOpacity = 0.82f,
            bloomStrength = 0.30f,
            cameraYOffset = 0.0f,
        )
        CoreState.CONFIRMATION -> NeuralCoreVisualProfile(
            primaryColor = amber,
            secondaryColor = amberWarm,
            emissiveIntensity = 2.9f,
            ringSpeedInner = 0.18f,
            ringSpeedMid = -0.18f,
            ringSpeedOuter = 0.12f,
            ringAperture = 1.18f,
            nucleusScale = 1.04f,
            vertexTurbulence = 0.060f,
            particleSpread = 1.15f,
            particleOpacity = 0.82f,
            latticeOpacity = 0.72f,
            bloomStrength = 0.32f,
            cameraYOffset = 0.35f,
        )
        CoreState.OFFLINE -> NeuralCoreVisualProfile(
            primaryColor = slate,
            secondaryColor = slateDim,
            emissiveIntensity = 0.38f,
            ringSpeedInner = 0.04f,
            ringSpeedMid = -0.02f,
            ringSpeedOuter = 0.01f,
            ringAperture = 0.96f,
            nucleusScale = 0.90f,
            vertexTurbulence = 0.008f,
            particleSpread = 0.78f,
            particleOpacity = 0.18f,
            latticeOpacity = 0.14f,
            bloomStrength = 0.08f,
            cameraYOffset = 0.0f,
        )
        CoreState.ERROR -> NeuralCoreVisualProfile(
            primaryColor = crimson,
            secondaryColor = crimsonDeep,
            emissiveIntensity = 2.7f,
            ringSpeedInner = 0.32f,
            ringSpeedMid = -0.45f,
            ringSpeedOuter = 0.22f,
            ringAperture = 1.12f,
            nucleusScale = 1.03f,
            vertexTurbulence = 0.115f,
            particleSpread = 1.20f,
            particleOpacity = 0.78f,
            latticeOpacity = 0.65f,
            bloomStrength = 0.28f,
            cameraYOffset = 0.0f,
        )
        CoreState.MUTED -> NeuralCoreVisualProfile(
            primaryColor = indigoMuted,
            secondaryColor = slate,
            emissiveIntensity = 0.85f,
            ringSpeedInner = 0.12f,
            ringSpeedMid = -0.09f,
            ringSpeedOuter = 0.05f,
            ringAperture = 0.95f,
            nucleusScale = 0.94f,
            vertexTurbulence = 0.015f,
            particleSpread = 0.82f,
            particleOpacity = 0.32f,
            latticeOpacity = 0.24f,
            bloomStrength = 0.14f,
            cameraYOffset = 0.0f,
        )
    }

    fun applyModulators(
        base: NeuralCoreVisualProfile,
        envelope: AudioEnvelope,
        audioReactivity: Float,
        reducedMotion: Boolean,
    ): NeuralCoreVisualProfile {
        val react = audioReactivity.coerceIn(0f, 1.5f)
        val motionFactor = if (reducedMotion) 0.28f else 1.0f
        val rmsBoost = envelope.rms.coerceIn(0f, 1f) * react
        val lowBoost = envelope.lowBand.coerceIn(0f, 1f) * react
        val highBoost = envelope.highBand.coerceIn(0f, 1f) * react

        return base.copy(
            emissiveIntensity = base.emissiveIntensity + (rmsBoost * 1.45f * (if (reducedMotion) 0.4f else 1f)),
            ringSpeedInner = base.ringSpeedInner * motionFactor,
            ringSpeedMid = base.ringSpeedMid * motionFactor,
            ringSpeedOuter = base.ringSpeedOuter * motionFactor,
            ringAperture = base.ringAperture + (lowBoost * 0.12f * motionFactor),
            nucleusScale = base.nucleusScale + (lowBoost * 0.14f * (if (reducedMotion) 0.3f else 1f)),
            vertexTurbulence = (base.vertexTurbulence + highBoost * 0.085f) * motionFactor,
            particleSpread = base.particleSpread + (rmsBoost * 0.22f * motionFactor),
            bloomStrength = (base.bloomStrength + rmsBoost * 0.10f).coerceAtMost(0.45f),
        )
    }
}

class NeuralCoreInterpolator(
    initialState: CoreState = CoreState.IDLE,
) {
    var current: NeuralCoreVisualProfile = NeuralCoreProfiles.forState(initialState)
        private set

    fun step(target: NeuralCoreVisualProfile, deltaSeconds: Float): NeuralCoreVisualProfile {
        val dt = deltaSeconds.coerceIn(0.001f, 0.1f)
        val alphaFast = 1f - exp(-9.5f * dt)
        val alphaMedium = 1f - exp(-5.5f * dt)

        current = NeuralCoreVisualProfile(
            primaryColor = current.primaryColor.lerpTo(target.primaryColor, alphaMedium),
            secondaryColor = current.secondaryColor.lerpTo(target.secondaryColor, alphaMedium),
            emissiveIntensity = lerp(current.emissiveIntensity, target.emissiveIntensity, alphaFast),
            ringSpeedInner = lerp(current.ringSpeedInner, target.ringSpeedInner, alphaMedium),
            ringSpeedMid = lerp(current.ringSpeedMid, target.ringSpeedMid, alphaMedium),
            ringSpeedOuter = lerp(current.ringSpeedOuter, target.ringSpeedOuter, alphaMedium),
            ringAperture = lerp(current.ringAperture, target.ringAperture, alphaMedium),
            nucleusScale = lerp(current.nucleusScale, target.nucleusScale, alphaFast),
            vertexTurbulence = lerp(current.vertexTurbulence, target.vertexTurbulence, alphaFast),
            particleSpread = lerp(current.particleSpread, target.particleSpread, alphaMedium),
            particleOpacity = lerp(current.particleOpacity, target.particleOpacity, alphaMedium),
            latticeOpacity = lerp(current.latticeOpacity, target.latticeOpacity, alphaMedium),
            bloomStrength = lerp(current.bloomStrength, target.bloomStrength, alphaMedium),
            cameraYOffset = lerp(current.cameraYOffset, target.cameraYOffset, alphaMedium),
        )
        return current
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
}
