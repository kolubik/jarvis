package com.jarvis.core.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JarvisDomainTest {
    @Test
    fun `all nine neural core states are present`() {
        assertEquals(9, CoreState.entries.size)
    }

    @Test
    fun `all seven navigation destinations are present`() {
        assertEquals(7, JarvisDestination.entries.size)
    }

    @Test
    fun `simulated audio engine produces bounded envelopes for speaking and listening`() {
        val speaking = SimulatedAudioEngine.sampleEnvelope(CoreState.SPEAKING, 1.25, 1.0f)
        assertTrue(speaking.rms in 0.01f..1.0f)
        assertEquals(AudioSourceKind.SIMULATED_VOICE, speaking.source)

        val muted = SimulatedAudioEngine.sampleEnvelope(CoreState.MUTED, 1.25, 1.0f)
        assertEquals(0f, muted.rms, 0.0001f)
        assertEquals(AudioSourceKind.NONE, muted.source)
    }
}
