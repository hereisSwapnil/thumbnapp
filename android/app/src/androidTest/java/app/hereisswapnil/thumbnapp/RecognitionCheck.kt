package app.hereisswapnil.thumbnapp

import android.app.Activity
import android.app.Instrumentation
import android.os.Bundle
import android.os.SystemClock.elapsedRealtime
import org.json.JSONArray
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Phone-only smoke benchmark with synthetic English and digital silence. */
class RecognitionCheck : Instrumentation() {
    /** Synthetic recognizer events. Each pair is a word and its end time in ms. */
    private fun checkRevisions() {
        var transcript = StreamingTranscript(false)
        var startMs = 0
        fun event(committed: Boolean, vararg words: Pair<String, Int>): String {
            val items = JSONArray()
            var at = startMs
            for ((text, end) in words) {
                items.put(JSONObject().put("text", text).put("start", at / 1000.0).put("end", end / 1000.0))
                at = end
            }
            val event = if (committed) {
                startMs = at
                JSONObject().put("type", "commit").put("words", items)
            } else {
                JSONObject().put("type", "partial").put("open", items).put("tail", JSONArray())
            }
            return transcript.consume(JSONArray().put(event))
        }

        // A punctuation edit must not block the rest of a long live phrase.
        check(event(false, "Go" to 200) == "")
        check(event(false, "Go" to 200, "go" to 400) == "Go")
        check(event(false, "Go," to 200, "go" to 400, "now." to 800) == "go")
        check(event(false, "Go," to 200, "go" to 400, "now." to 800, "Call" to 1080) == "now.")
        check(event(false, "Go," to 200, "go" to 400, "now." to 800, "Call" to 1080, "me" to 1240) == "Call")
        // Only the first sentence freezes. Keep the already written "Call"
        // and release "me" on the very next update.
        check(event(true, "Go," to 200, "go" to 400, "now." to 800) == "")
        check(event(false, "Call" to 1080, "me" to 1240, "later" to 1520) == "me")
        check(event(true, "Call" to 1080, "me" to 1240, "later." to 1520) == "later.")

        // A merged final word must not swallow the 40 ms word after it.
        check(event(false, "Note" to 1760, "book" to 1960) == "")
        check(event(false, "Note" to 1760, "book" to 1960, "a" to 2000) == "Note book")
        check(event(true, "Notebook" to 1960, "a" to 2000, "test." to 2320) == "a test.")
        // A split final word must not cause the next sentence to be written twice.
        check(event(false, "Somewhere" to 2800, "We" to 3000) == "")
        check(event(false, "Somewhere" to 2800, "We" to 3000, "go" to 3200) == "Somewhere We")
        check(event(true, "Some" to 2560, "where." to 2800) == "")
        check(event(true, "We" to 3000, "go." to 3200) == "go.")
        check(event(false, "Hello" to 3520) == "")
        check(event(false, "Hello" to 3520, "there" to 3760) == "Hello")
        check(event(true, "Hello," to 3520, "there." to 3760) == ", there.")

        transcript = StreamingTranscript()
        check(event(false, "Could" to 4000, "we" to 4200) == "")
        fun pause(p: Double) {
            check(transcript.consume(JSONArray().put(JSONObject().put("type", "eou")
                .put("at", 4.6).put("p", p))).isEmpty())
        }
        pause(0.2)
        check(event(false, "Could" to 4000, "we..." to 4200) == "")
        pause(0.9)
        check(event(false, "Could" to 4000, "we" to 4200) == "Could")
        check(event(true, "Could" to 4000, "we?" to 4200) == "we?")
        fun tail(text: String): String {
            val words = JSONArray().put(JSONObject().put("text", text).put("start", 5).put("end", 5.2))
                .put(JSONObject().put("text", "now").put("start", 5.2).put("end", 5.4))
            return transcript.consume(JSONArray().put(JSONObject().put("type", "partial")
                .put("open", JSONArray()).put("tail", words)))
        }
        check(tail("Wait").isEmpty() && tail("Wait").isEmpty())
        check(event(true, "Wake" to 5200, "now!" to 5400) == "Wake now!")
        check(event(false, "Thanks" to 5600, "for" to 5800, "calling." to 6000).isEmpty())
        check(event(false, "Thanks" to 5600, "for" to 5800, "calling." to 6000,
            "I" to 6200) == "Thanks for calling.")
        check(event(true, "Thanks" to 5600, "for" to 5800, "calling." to 6000).isEmpty())
        check(event(true, "I" to 6200, "agree." to 6600) == "I agree.")
    }

    private fun render(chunks: List<String>, before: String = "", after: String = ""): String {
        var draft = before
        for ((index, chunk) in chunks.withIndex()) {
            draft += formatSpeech(draft, after, chunk, draft == before, index == chunks.lastIndex)
        }
        return draft + after
    }

    private fun checkFormatting() {
        check(render(listOf("hello", ", there.", "next", "word!")) == "Hello, there. Next word!")
        check(render(listOf("The", "report."), "Read ", ".") == "Read the report.")
        check(render(listOf("hello", ""), "Say", "again") == "Say hello again")
        check(render(listOf("Alice", "and", "I"), "With (", ")") == "With (Alice and I)")
        check(render(listOf("iPhone", "users"), "Notes. ") == "Notes. iPhone users")
        check(render(listOf(""), "one", "two") == "onetwo")
    }

    private fun checkConfirmed(results: Bundle) {
        val events = JSONArray("""[
            {"type":"partial","open":[{"text":"Hi","start":0,"end":0.3}],"tail":[]},
            {"type":"commit","words":[{"text":"Hello.","start":0,"end":0.3}]},
            {"type":"partial","open":[],"tail":[{"text":"Next","start":0.4,"end":0.6}]}
        ]""")
        val update = WebTranscript().consume(SpeechBatch(events.speechEvents()))
        check(update.commits.single().text == "Hello." && update.open.isEmpty() && update.tail == "Next")
        results.putBoolean("confirmed", true)
    }

    private var wide = false
    private var challenging = false
    private var endurance = false
    private var accuracy = false
    private var sustained = false
    private var extended = false
    private var compare = false
    private var tuning = false
    private var live = false
    private var parity = false
    override fun onCreate(arguments: Bundle?) {
        wide = arguments?.getString("wide") == "true"
        challenging = arguments?.getString("challenging") == "true"
        endurance = arguments?.getString("endurance") == "true"
        accuracy = arguments?.getString("accuracy") == "true"
        sustained = arguments?.getString("sustained") == "true"
        extended = arguments?.getString("extended") == "true"
        compare = arguments?.getString("compare") == "true"
        tuning = arguments?.getString("tuning") == "true"
        live = arguments?.getString("live") == "true"
        parity = arguments?.getString("parity") == "true"
        start()
    }
    override fun onStart() {
        val results = Bundle()
        try {
            if (wide) {
                checkWide(results)
                finish(Activity.RESULT_OK, results)
                return
            }
            var editorCheck: Result<Unit>? = null
            runOnMainSync {
                editorCheck = runCatching {
                    val field = android.widget.EditText(targetContext)
                    val prefix = "🙂".repeat(2500)
                    field.setText(prefix + "old tail")
                    field.setSelection(prefix.length, prefix.length + 3)
                    val connection = checkNotNull(field.onCreateInputConnection(android.view.inputmethod.EditorInfo()))
                    fun read(): DraftWindow {
                        val value = checkNotNull(connection.getSurroundingText(1024, 1024, 0))
                        return checkNotNull(DraftWindow.from(value.offset, value.text,
                            value.selectionStart, value.selectionEnd))
                    }
                    repeat(300) {
                        val word = " word$it"
                        val expected = checkNotNull(read().replacing(word))
                        check(connection.commitText(word, 1))
                        check(read() == expected)
                    }
                    check(field.text.startsWith(prefix + " word0") && field.text.endsWith(" word299 tail"))
                    results.putInt("draftLength", field.length())
                    connection.closeConnection()
                }
            }
            checkNotNull(editorCheck).getOrThrow()
            val display = android.graphics.Rect(0, 0, 1600, 1200)
            val ime = android.graphics.Rect(0, 800, 1600, 1200)
            fun dock(left: Int, right: Int) = dockBounds(
                android.graphics.Rect(left, 0, right, 1000), ime, display, 16, 54)
            check(dock(0, 1600) == 16..1530)
            check(dock(0, 780) == 16..710)
            check(dock(820, 1600) == 836..1530)
            check(dock(800, 880) == null)
            results.putBoolean("dockBounds", true)
            checkMicInterruptions()
            results.putBoolean("interruptions", true)
            checkRevisions()
            results.putBoolean("revisions", true)
            checkFormatting()
            results.putBoolean("formatting", true)
            checkConfirmed(results)
            val buffer = ByteBuffer.wrap(context.assets.open("phrase.pcm").use { it.readBytes() })
                .order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            val speech = List(buffer.remaining() / 320) { ShortArray(320).also { buffer.get(it) } }
            if (live) {
                val hi = ByteBuffer.wrap(context.assets.open("live-hi.pcm").use { it.readBytes() })
                    .order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                val hindi = List(hi.remaining() / 320) { ShortArray(320).also { hi.get(it) } }
                for ((tag, clip) in listOf("hi" to hindi, "en" to speech)) {
                    val times = Bundle()
                    checkParity(targetContext.assets, clip, times, tag)
                    results.putBundle(tag, times)
                    sendStatus(1, times)
                }
                finish(Activity.RESULT_OK, results)
                return
            }
            if (parity) {
                checkParity(targetContext.assets, speech, results)
                finish(Activity.RESULT_OK, results)
                return
            }
            if (endurance) {
                val power = targetContext.getSystemService(android.os.PowerManager::class.java)
                checkSustained(targetContext.assets, speech, results, 99) { seconds ->
                    val thermal = power.currentThermalStatus
                    val pss = android.os.Debug.getPss()
                    sendStatus(1, Bundle().apply {
                        putString("worker", "$seconds s, PSS $pss KiB, thermal $thermal")
                    })
                    check(thermal < android.os.PowerManager.THERMAL_STATUS_SEVERE) { "Thermal limit" }
                }
                finish(Activity.RESULT_OK, results)
                return
            }
            val before = elapsedRealtime()
            TinyAsr(targetContext.assets).use { engine ->
                results.putLong("loadMs", elapsedRealtime() - before)
                if (tuning) {
                    checkTuning(engine, context.assets, speech, results)
                    return@use
                }
                if (compare) {
                    compareDecoders(engine, context.assets, results)
                    return@use
                }
                if (accuracy || challenging) {
                    checkAccuracy(engine, context.assets, results, challenging)
                    return@use
                }
                engine.Stream().use { stream ->
                    repeat(150) { check(stream.push(ShortArray(320)).isEmpty()) }
                    check(stream.push(null).isEmpty())
                }
                val frames = if (extended) List(500 - speech.size) { ShortArray(320) } + speech else speech
                val times = mutableListOf<Long>()
                val flush = mutableListOf<Long>()
                val reference = "Keep your keyboard. Please send the meeting notes to the team tomorrow morning. Thank you very much."
                repeat(if (extended) 30 else 5) { pass ->
                    val start = elapsedRealtime()
                    val words = mutableListOf<String>()
                    engine.Stream().use { stream ->
                        frames.forEachIndexed { i, frame ->
                            val delta = stream.push(frame)
                            if (delta.isNotBlank()) {
                                if (words.isEmpty()) results.putInt("firstCommitAudioMs", (i + 1) * 20)
                                words.add(delta)
                            }
                        }
                        results.putInt("liveChunks", words.size)
                        val stop = elapsedRealtime()
                        words.add(stream.push(null))
                        flush.add(elapsedRealtime() - stop)
                    }
                    times.add(elapsedRealtime() - start)
                    // Only generated fixture output, never microphone input.
                    val rendered = render(words)
                    if (pass == 0) results.putString("fixture", rendered)
                    check(words.size >= 2)
                    check(rendered.equals(reference, ignoreCase = true))
                }
                // Pace input like AudioRecord so this includes recognition work and queueing.
                val speechStart = elapsedRealtime()
                var chunks = 0
                val live = mutableListOf<String>()
                engine.Stream().use { stream ->
                    speech.forEachIndexed { i, frame ->
                        val due = speechStart + (i + 1) * 20L
                        android.os.SystemClock.sleep((due - elapsedRealtime()).coerceAtLeast(0L))
                        val delta = stream.push(frame)
                        if (delta.isNotBlank()) {
                            if (chunks++ == 0) results.putLong("firstDeltaWallMs", elapsedRealtime() - speechStart)
                            live.add(delta)
                        }
                    }
                    live.add(stream.push(null))
                }
                check(render(live).equals(reference, ignoreCase = true))
                results.putInt("pacedChunks", chunks)
                val ordered = times.sorted()
                results.putDouble("medianDecodeMs", (ordered[times.lastIndex / 2] + ordered[times.size / 2]) / 2.0)
                results.putLong("p95FlushMs", flush.sorted()[kotlin.math.ceil(flush.size * .95).toInt() - 1])
                results.putInt("audioMs", frames.size * 20)
                results.putString("decodeMs", times.toString())
                results.putString("flushMs", flush.toString())
            }
            if (sustained) checkSustained(targetContext.assets, speech, results)
            finish(Activity.RESULT_OK, results)
        } catch (e: Throwable) {
            results.putString("error", e.stackTraceToString().take(900))
            finish(Activity.RESULT_CANCELED, results)
        }
    }
}
