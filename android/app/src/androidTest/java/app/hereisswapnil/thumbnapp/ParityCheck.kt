package app.hereisswapnil.thumbnapp

import android.content.res.AssetManager
import android.os.Bundle
import android.os.SystemClock
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Exercise the same confirmed worker, reducer, formatting and verified Practice writes as Kip.
 * Only synthetic PCM and an isolated, in-memory EditText are used. */
internal fun RecognitionCheck.checkParity(assets: AssetManager, speech: List<ShortArray>, results: Bundle, live: String? = null) {
    SpeechWorker(assets).use { worker ->
        val deadline = SystemClock.elapsedRealtime() + 10000
        while (!worker.ready && !worker.failed && SystemClock.elapsedRealtime() < deadline) SystemClock.sleep(20)
        check(worker.ready)
        val done = CountDownLatch(1)
        val transcript = WebTranscript()
        val editor = ConnectionEditor({ null }, { 1L })
        val session = Dictation(editor)
        var id = 0L
        var seq = 0L
        var failure: Throwable? = null
        var stop = 0L
        var frozen = ""
        val prefix = "Before "
        val suffix = " after"
        runOnMainSync {
            val field = android.widget.EditText(targetContext)
            field.setText(prefix + "old" + suffix)
            field.setSelection(prefix.length, prefix.length + 3)
            AppState.practiceField = { field }
            if (editor.attach(verified = true, inPractice = true)) id = session.start() ?: 0L
        }
        val start = SystemClock.elapsedRealtime()
        val input = worker.Input({ _, _ -> error("Unexpected legacy callback") }, paragraphs = true,
            onBatch = { batch ->
                try {
                    val update = transcript.consume(batch)
                    if ((update.open + update.tail).isNotBlank() && !results.containsKey("firstPreviewMs")) {
                        results.putLong("firstPreviewMs", SystemClock.elapsedRealtime() - start)
                    }
                    val expected = batch.events.filterIsInstance<SpeechEvent.Commit>().flatMap { it.words }
                    for (word in expected) frozen += (if (word.join || frozen.isEmpty()) "" else " ") + word.text
                    if (update.commits.isNotEmpty() || update.final) {
                        val text = checkNotNull(editor.confirmed(update.commits, update.final))
                        session.accept(id, seq++, text, update.final)
                        val draft = checkNotNull(AppState.practiceField?.invoke()).text
                        check(draft.toString() == prefix + frozen + suffix)
                        check(editor.unchanged())
                        if (!results.containsKey("firstVerifiedWriteMs"))
                            results.putLong("firstVerifiedWriteMs", SystemClock.elapsedRealtime() - start)
                        if (update.final) {
                            check(!session.active && update.open.isEmpty() && update.tail.isEmpty())
                            if (live != null) {
                                check(frozen.any { it in 'अ'..'ह' } == (live == "hi"))
                                check(frozen.isNotBlank())
                                done.countDown()
                                return@Input
                            }
                            val formatted = checkNotNull(update.replacement)
                            check(formatted.replace(Regex("\\s+"), " ") == frozen)
                            check(Regex("meeting notes", RegexOption.IGNORE_CASE).findAll(frozen).count() == 4)
                            if (formatted != frozen) {
                                val cursor = prefix.length + frozen.length
                                check(canReflowPractice(draft, cursor, cursor, prefix.length, frozen, formatted))
                                draft.replace(prefix.length, cursor, formatted)
                                check(draft.toString() == prefix + formatted + suffix)
                            }
                            results.putInt("confirmedChars", frozen.length)
                            results.putInt("lineBreaks", formatted.count { it == '\n' })
                            results.putLong("stopToWriteMs", SystemClock.elapsedRealtime() - stop)
                            done.countDown()
                        }
                    }
                } catch (t: Throwable) {
                    failure = t
                    done.countDown()
                }
            }) { failure = IllegalStateException("Worker failed"); done.countDown() }
        try {
            check(id > 0)
            val block = speech + List(70) { ShortArray(320) }
            repeat(block.size * (if (live == null) 4 else 1)) { i ->
                if (done.count == 0L) throw failure ?: error("Unexpected finish")
                SystemClock.sleep((start + (i + 1) * 20L - SystemClock.elapsedRealtime()).coerceAtLeast(0))
                check(input.offer(block[i % block.size], 320))
            }
            runOnMainSync { stop = SystemClock.elapsedRealtime(); session.stop(id) }
            check(results.containsKey("firstPreviewMs") && results.containsKey("firstVerifiedWriteMs")) {
                "Missing live output before Stop for $live"
            }
            input.finish()
            check(done.await(10, TimeUnit.SECONDS))
            failure?.let { throw it }
            check(results.getLong("firstPreviewMs") in 1 until results.getLong("firstVerifiedWriteMs"))
        } finally {
            input.cancel()
            runOnMainSync { session.cancel(); editor.detach(); AppState.practiceField = null }
        }
    }
}
