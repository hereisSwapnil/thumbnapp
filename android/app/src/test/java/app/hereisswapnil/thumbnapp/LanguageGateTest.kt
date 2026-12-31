package app.hereisswapnil.thumbnapp

import org.junit.Assert.*
import org.junit.Test

class LanguageGateTest {
    @Test fun uncertainSpeechStreamsBeforeStop() {
        val gate = LanguageGate()
        repeat(100) { gate.offer(ShortArray(320)) }
        gate.acceptDetection("hi", .51f)
        repeat(50) { gate.offer(ShortArray(320)) }
        gate.acceptDetection("hi", .52f)
        assertEquals(Language.HINDI, gate.language)
    }

    @Test fun silenceDoesNotExhaustDetectionOrGrowBuffer() {
        val gate = LanguageGate()
        repeat(600) {
            gate.offer(ShortArray(320))
            if (gate.shouldCheckLanguage) gate.acceptDetection("", 0f)
        }
        assertNull(gate.language)
        assertTrue(gate.snapshot().size <= 48000)
        repeat(50) { gate.offer(ShortArray(320)) }
        assertTrue(gate.shouldCheckLanguage)
        gate.acceptDetection("hi", .95f)
        assertEquals(Language.HINDI, gate.language)
    }

    @Test fun firstCommitLocksLanguageAndReplayIsExact() {
        val gate = LanguageGate()
        val source = shortArrayOf(12, 13)
        gate.offer(source)
        source.fill(0)
        gate.acceptDetection("hi", .55f)
        assertNull(gate.language)
        assertArrayEquals(shortArrayOf(12, 13), gate.finish().single())
        assertEquals(Language.HINDI, gate.language)
        gate.acceptDetection("en", .99f)
        assertTrue(gate.finish().isEmpty())
        assertEquals(Language.HINDI, gate.language)
    }

    @Test fun cancelWipesPendingAudio() {
        val gate = LanguageGate()
        gate.offer(shortArrayOf(22))
        gate.cancel()
        assertTrue(gate.snapshot().isEmpty())
    }

    @Test fun unsupportedFallsBackToEnglish() {
        val gate = LanguageGate()
        gate.acceptDetection("fr", .99f)
        gate.finish()
        assertEquals(Language.ENGLISH, gate.language)
    }
    @Test fun ongoingPartialBoundsWaitEvenWithoutDetectorResult() {
        val gate = LanguageGate()
        repeat(101) {
            gate.offer(ShortArray(320), hasWords = true)
            if (gate.shouldCheckLanguage) gate.acceptDetection("", 0f)
        }
        assertTrue(gate.mustResolve)
    }
}
