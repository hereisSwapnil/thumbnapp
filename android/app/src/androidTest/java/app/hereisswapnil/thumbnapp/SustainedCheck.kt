package app.hereisswapnil.thumbnapp

import android.content.res.AssetManager
import android.os.Bundle
import android.os.SystemClock
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Feed one real worker session past a minute. No microphone or user content. */
internal fun checkSustained(assets: AssetManager, speech: List<ShortArray>, results: Bundle,
                            repetitions: Int = 8, sample: (Int) -> Unit = {}) {
    SpeechWorker(assets).use { worker ->
        val deadline = SystemClock.uptimeMillis() + 10000
        while (!worker.ready && !worker.failed && SystemClock.uptimeMillis() < deadline) SystemClock.sleep(20)
        check(worker.ready)
        val done = CountDownLatch(1)
        val words = mutableListOf<String>()
        val silence = ShortArray(320)
        val block = speech + List(70) { silence }
        val duration = block.size * repetitions * 20
        val cpuStart = android.os.Process.getElapsedCpuTime()
        val start = SystemClock.uptimeMillis()
        var finished = false
        var late = false
        val input = worker.Input({ text, final, _ ->
            if (text.isNotBlank()) {
                words.add(text)
                if (!final && SystemClock.uptimeMillis() - start > duration - 13000) late = true
            }
            if (final) {
                finished = true
                done.countDown()
            }
        }) { done.countDown() }
        try {
            val tail = ShortArray(193)
            repeat(block.size * repetitions) { i ->
                if (i % 3000 == 0) sample(i / 50)
                val due = start + 20L * (i + 1)
                SystemClock.sleep((due - SystemClock.uptimeMillis()).coerceAtLeast(0))
                val frame = block[i % block.size]
                // Alternate whole frames with the short reads seen on the phone.
                val accepted = if (i % 2 == 0) input.offer(frame, 320) else {
                    frame.copyInto(tail, 0, 127)
                    input.offer(frame, 127) && input.offer(tail, 193)
                }
                check(accepted) { "Queue full at frame $i, delay ${SystemClock.uptimeMillis() - due} ms" }
            }
            check(input.offer(silence, 83))
            input.finish()
            check(done.await(10, TimeUnit.SECONDS) && finished && late)
            results.putLong("processCpuMs", android.os.Process.getElapsedCpuTime() - cpuStart)
            val transcript = words.joinToString(" ").lowercase()
            results.putInt("continuousChunks", words.size)
            results.putInt("continuousMs", block.size * repetitions * 20)
            results.putInt("continuousPhrases", Regex("meeting notes").findAll(transcript).count())
            check(results.getInt("continuousPhrases") == repetitions)
        } finally {
            input.cancel()
        }
    }
}
