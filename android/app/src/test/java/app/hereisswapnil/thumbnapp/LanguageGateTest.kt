package app.hereisswapnil.thumbnapp

import org.junit.Assert.*
import org.junit.Test

class LanguageGateTest {
    private fun frame(value: Short, size: Int = 320) = ShortArray(size) { value }

    @Test fun buffersAudioUntilLanguageIsSelected() {
        val gate = LanguageGate()

        assertNull(gate.offer(frame(1)))
        assertNull(gate.offer(frame(2)))
        assertTrue(gate.hasBufferedAudio)

        val replay = gate.select(Language.HINDI)
        assertEquals(Language.HINDI, gate.language)
        assertEquals(listOf<Short>(1, 2), replay.flatMap { it.take(1) })
        assertEquals(listOf<Short>(3), gate.offer(frame(3))!!.map { it[0] })
    }

    @Test fun lowConfidenceKeepsWaitingAndHighConfidenceSelects() {
        val gate = LanguageGate()
        repeat(50) { gate.offer(frame(1)) }

        assertTrue(gate.shouldCheckLanguage)
        assertNull(gate.acceptDetection("hi", 0.55f))
        assertNull(gate.language)

        repeat(50) { gate.offer(frame(2)) }
        assertTrue(gate.shouldCheckLanguage)
        val replay = gate.acceptDetection("hi", 0.80f)
        assertEquals(Language.HINDI, gate.language)
        assertEquals(100, replay!!.size)
    }

    @Test fun unknownLanguageFallsBackToEnglishOnlyAtFinish() {
        val gate = LanguageGate()
        gate.offer(frame(1))

        assertNull(gate.acceptDetection("fr", 0.99f))
        assertNull(gate.language)

        val replay = gate.finish()
        assertEquals(Language.ENGLISH, gate.language)
        assertEquals(1, replay.size)
    }

    @Test fun cancelDiscardsBufferedAudio() {
        val gate = LanguageGate()
        gate.offer(frame(1))
        gate.cancel()

        assertFalse(gate.hasBufferedAudio)
        assertNull(gate.language)
        assertNull(gate.offer(frame(2)))
    }
}
