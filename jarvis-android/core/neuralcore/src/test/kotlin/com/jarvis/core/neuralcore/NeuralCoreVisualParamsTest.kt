package com.jarvis.core.neuralcore

import com.jarvis.core.domain.AudioEnvelope
import com.jarvis.core.domain.AudioSourceKind
import com.jarvis.core.domain.CoreState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NeuralCoreVisualParamsTest {

    @Test
    fun allNineStatesProduceDistinctProfiles() {
        val profiles = CoreState.entries.map { NeuralCoreProfiles.forState(it) }
        assertEquals(9, profiles.size)
        assertTrue(profiles.toSet().size == 9)
    }

    @Test
    fun confirmationElevatesCameraAndUsesAmberPalette() {
        val confirm = NeuralCoreProfiles.forState(CoreState.CONFIRMATION)
        assertTrue(confirm.cameraYOffset > 0.2f)
        assertTrue(confirm.primaryColor.r > confirm.primaryColor.b)
    }

    @Test
    fun offlineHasLowestEnergyAndReducedMotionDampsSpeedAndTurbulence() {
        val speaking = NeuralCoreProfiles.forState(CoreState.SPEAKING)
        val offline = NeuralCoreProfiles.forState(CoreState.OFFLINE)
        assertTrue(offline.emissiveIntensity < speaking.emissiveIntensity)

        val modulatedFull = NeuralCoreProfiles.applyModulators(
            base = speaking,
            envelope = AudioEnvelope(rms = 0.8f, lowBand = 0.9f, midBand = 0.7f, highBand = 0.6f, source = AudioSourceKind.SIMULATED_VOICE),
            audioReactivity = 1.0f,
            reducedMotion = false,
        )
        val modulatedReduced = NeuralCoreProfiles.applyModulators(
            base = speaking,
            envelope = AudioEnvelope(rms = 0.8f, lowBand = 0.9f, midBand = 0.7f, highBand = 0.6f, source = AudioSourceKind.SIMULATED_VOICE),
            audioReactivity = 1.0f,
            reducedMotion = true,
        )

        assertTrue(modulatedReduced.ringSpeedInner < modulatedFull.ringSpeedInner)
        assertTrue(modulatedReduced.vertexTurbulence < modulatedFull.vertexTurbulence)
    }

    @Test
    fun interpolatorConvergesWithoutNaN() {
        val interpolator = NeuralCoreInterpolator(CoreState.IDLE)
        val target = NeuralCoreProfiles.forState(CoreState.THINKING)

        repeat(60) {
            interpolator.step(target, 0.016f)
        }

        val current = interpolator.current
        assertTrue(!current.emissiveIntensity.isNaN())
        assertEquals(target.emissiveIntensity, current.emissiveIntensity, 0.05f)
        assertEquals(target.ringSpeedInner, current.ringSpeedInner, 0.05f)
    }
}
