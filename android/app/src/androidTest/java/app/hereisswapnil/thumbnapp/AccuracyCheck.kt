package app.hereisswapnil.thumbnapp

import android.content.res.AssetManager
import android.os.Bundle
import android.os.SystemClock
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.ShortBuffer
import java.util.Random
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

// Punctuation and casing are scored separately in RecognitionCheck.
private fun tokens(text: String) = Regex("[a-z0-9]+").findAll(text.lowercase().replace("’", "").replace("'", ""))
    .map { it.value }.toList()

// Same native events, three renderers. No user speech or editor text enters this test.
internal fun compareDecoders(engine: TinyAsr, assets: AssetManager, results: Bundle) {
    val cases = assets.open("accuracy.tsv").bufferedReader().use { it.readLines() }
    for (beam in listOf(2, 1, 4, 6)) {
        val errors = IntArray(3)
        val exact = IntArray(3)
        var pauses = 0
        val start = SystemClock.elapsedRealtime()
        for (line in cases) {
            val (voice, _, phrase) = line.split('\t')
            val old = StreamingTranscript(false)
            val frozen = StreamingTranscript()
            val drafts = Array(3) { "" }
            fun add(i: Int, part: String) {
                drafts[i] += formatSpeech(drafts[i], "", part, drafts[i].isEmpty(), false)
            }
            val pcm = ByteBuffer.wrap(assets.open("accuracy-$voice.pcm").use { it.readBytes() })
                .order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            engine.Stream(beam, observe = { events ->
                add(0, old.consume(events))
                for (i in 0 until events.length()) {
                    val event = events.getJSONObject(i)
                    when (event.getString("type")) {
                        "commit" -> add(2, frozen.consume(org.json.JSONArray().put(event)))
                        "eou" -> pauses++
                    }
                }
            }).use { stream ->
                while (pcm.hasRemaining()) add(1, stream.push(ShortArray(minOf(320, pcm.remaining())).also { pcm.get(it) }))
                add(1, stream.push(null))
            }
            drafts.forEachIndexed { i, draft ->
                errors[i] += wordErrors(tokens(phrase), tokens(draft))
                if (draft == phrase) exact[i]++
            }
            if (beam == 2) results.putString(voice, drafts.joinToString(" | "))
        }
        results.putString("beam$beam", "errors=${errors.toList()} exact=${exact.toList()} pauses=$pauses ms=${SystemClock.elapsedRealtime()-start}")
    }
    for (beam in listOf(2, 4, 6)) for (bias in listOf(0f, 1.5f, 3f, 5f)) {
        val hint = if (bias == 0f) "" else "Swapnil\nThumbnapp"
        val pcm = ByteBuffer.wrap(assets.open("accuracy-Vocabulary.pcm").use { it.readBytes() })
            .order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        var draft = ""
        var finalDraft = ""
        val native = StreamingTranscript()
        engine.Stream(beam, hint, bias) { events ->
            for (i in 0 until events.length()) {
                val event = events.getJSONObject(i)
                if (event.getString("type") == "commit") {
                    val part = native.consume(org.json.JSONArray().put(event))
                    finalDraft += formatSpeech(finalDraft, "", part, finalDraft.isEmpty(), false)
                }
            }
        }.use { stream ->
            fun add(part: String) { draft += formatSpeech(draft, "", part, draft.isEmpty(), false) }
            while (pcm.hasRemaining()) add(stream.push(ShortArray(minOf(320, pcm.remaining())).also { pcm.get(it) }))
            add(stream.push(null))
        }
        results.putString("vocab$beam-$bias", "$draft | $finalDraft")
    }
}

private fun wordErrors(reference: List<String>, actual: List<String>): Int {
    var row = IntArray(actual.size + 1) { it }
    for ((i, word) in reference.withIndex()) {
        val next = IntArray(row.size)
        next[0] = i + 1
        for (j in actual.indices) {
            next[j + 1] = if (word == actual[j]) row[j]
                else 1 + minOf(row[j], row[j + 1], next[j])
        }
        row = next
    }
    return row.last()
}

// Whole-clip SNR including pauses. Apply one gain to the mixture to avoid clipping.
private fun noisy(samples: ShortBuffer, seed: Long): ShortBuffer {
    val random = Random(seed)
    val noise = DoubleArray(samples.remaining()) { random.nextDouble() * 2 - 1 }
    val power = noise.indices.sumOf { samples[it].toDouble().pow(2) }
    require(power > 0)
    val scale = sqrt(power / noise.sumOf { it * it }) / 10.0.pow(12.0 / 20)
    val mixed = DoubleArray(noise.size) { samples[it] + noise[it] * scale }
    val gain = minOf(1.0, Short.MAX_VALUE.toDouble() / mixed.maxOf { abs(it) })
    return ShortBuffer.wrap(ShortArray(mixed.size) { (mixed[it] * gain).roundToInt().toShort() })
}

/** Warm model, fresh stream per voice. Timing includes paced audio and decoding, excluding UI. */
internal fun checkAccuracy(engine: TinyAsr, assets: AssetManager, results: Bundle, challenging: Boolean = false) {
    val cases = assets.open("accuracy.tsv").bufferedReader().use { it.readLines() }
    check(cases.isNotEmpty())
    if (challenging) {
        score(engine, assets, results, cases, "noise12dB")
        score(engine, assets, results, cases, "fast")
    } else {
        score(engine, assets, results, cases, "accuracy")
    }
}

private fun score(engine: TinyAsr, assets: AssetManager, results: Bundle, cases: List<String>, label: String) {
    val firstOutput = mutableListOf<Long>()
    var totalWords = 0
    var totalErrors = 0
    var live = 0
    for (line in cases) {
        val fields = line.split('\t')
        val (voice, normalRate, phrase) = fields
        val id = if (label == "fast") "fast-$voice" else voice
        val rate = if (label == "fast") fields[3] else normalRate
        val pcm = ByteBuffer.wrap(assets.open("accuracy-$id.pcm").use { it.readBytes() })
            .order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        check(pcm.hasRemaining())
        val samples = if (label == "noise12dB") noisy(pcm, voice.hashCode().toLong()) else pcm
        var draft = ""
        var firstMs = -1L
        val legacy = StreamingTranscript(false)
        val frozen = StreamingTranscript()
        var oldDraft = ""
        var nativeDraft = ""
        engine.Stream(observe = { events ->
            oldDraft += formatSpeech(oldDraft, "", legacy.consume(events), oldDraft.isEmpty(), false)
            for (i in 0 until events.length()) {
                val event = events.getJSONObject(i)
                if (event.getString("type") == "commit") {
                    val part = frozen.consume(org.json.JSONArray().put(event))
                    nativeDraft += formatSpeech(nativeDraft, "", part, nativeDraft.isEmpty(), false)
                }
            }
        }).use { stream ->
            val start = SystemClock.elapsedRealtime()
            fun accept(delta: String, final: Boolean) {
                if (delta.isBlank()) return
                draft += formatSpeech(draft, "", delta, draft.isEmpty(), final)
                if (firstMs < 0 && draft.any { it.isLetterOrDigit() }) {
                    firstMs = SystemClock.elapsedRealtime() - start
                    firstOutput.add(firstMs)
                    if (!final) live++
                }
            }
            while (samples.hasRemaining()) {
                val frame = ShortArray(minOf(320, samples.remaining()))
                samples.get(frame)
                val due = start + (samples.position() + 15L) / 16L
                val wait = due - SystemClock.elapsedRealtime()
                if (wait > 0) SystemClock.sleep(wait)
                accept(stream.push(frame), false)
            }
            accept(stream.push(null), true)
        }
        val reference = tokens(phrase)
        check(reference.isNotEmpty())
        val errors = wordErrors(reference, tokens(draft))
        if (oldDraft != draft || nativeDraft != draft || errors > 0) {
            results.putString("compare_${label}_$voice", "$oldDraft | $draft | $nativeDraft")
        }
        totalErrors += errors
        totalWords += reference.size
        // Only scripted synthetic speech enters this instrumentation result.
        results.putString("${label}_$voice", "$rate wpm, $errors/${reference.size} errors, first ${firstMs}ms, $draft")
    }
    results.putInt("${label}Cases", cases.size)
    results.putInt("${label}LiveCases", live)
    results.putInt("${label}WordErrors", totalErrors)
    results.putInt("${label}Words", totalWords)
    results.putDouble("${label}WerPercent", 100.0 * totalErrors / totalWords)
    firstOutput.sort()
    if (firstOutput.isNotEmpty()) {
        val mid = firstOutput.lastIndex
        results.putDouble("${label}MedianFirstMs", (firstOutput[mid / 2] + firstOutput[(mid + 1) / 2]) / 2.0)
    }
    results.putInt("${label}Missing", cases.size - firstOutput.size)
    // Missing challenging clips count as deletions. Still finish the other condition.
    if (label == "accuracy") check(firstOutput.size == cases.size) { "Missing recognition output for a synthetic clip" }
}

/** Same paced clips across the beam × initial refresh matrix. No microphone or user content. */
internal fun checkTuning(engine: TinyAsr, assets: AssetManager, speech: List<ShortArray>, results: Bundle) {
    val cases = assets.open("accuracy.tsv").bufferedReader().use { it.readLines() }
    check(cases.isNotEmpty())
    for (beam in 1..2) for (accelerated in listOf(false, true)) {
        val tag = "beam${beam}_${if (accelerated) "fast" else "stock"}"
        val previews = mutableListOf<Long>()
        val commits = mutableListOf<Long>()
        val flushes = mutableListOf<Long>()
        var errors = 0
        var exact = 0
        var total = 0
        for (line in cases) {
            val (voice, _, phrase) = line.split('\t')
            val ids = if (voice == "Aman") listOf(voice, "fast-$voice") else listOf(voice)
            for (id in ids) {
                val pcm = ByteBuffer.wrap(assets.open("accuracy-$id.pcm").use { it.readBytes() })
                    .order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                val transcript = WebTranscript()
                val text = StringBuilder()
                var preview = false
                engine.Stream(beam = beam, accelerated = accelerated).use { stream ->
                    val start = SystemClock.elapsedRealtime()
                    fun consume(samples: ShortArray?) {
                        val update = transcript.consume(stream.pushBatch(samples))
                        val elapsed = SystemClock.elapsedRealtime() - start
                        check(update.replacement == null)
                        if (!preview && (update.open.isNotBlank() || update.tail.isNotBlank())) {
                            previews.add(elapsed)
                            preview = true
                        }
                        for (span in update.commits) {
                            if (text.isEmpty()) commits.add(elapsed)
                            else if (!span.join) text.append(' ')
                            text.append(span.text)
                        }
                    }
                    while (pcm.hasRemaining()) {
                        val frame = ShortArray(minOf(320, pcm.remaining())).also { pcm.get(it) }
                        val due = start + (pcm.position() + 15L) / 16L
                        SystemClock.sleep((due - SystemClock.elapsedRealtime()).coerceAtLeast(0L))
                        consume(frame)
                    }
                    val stop = SystemClock.elapsedRealtime()
                    consume(null)
                    flushes.add(SystemClock.elapsedRealtime() - stop)
                }
                val draft = text.toString()
                if (id == "fast-Aman") results.putBoolean("${tag}_greeting", tokens(draft).take(3) == listOf("thanks", "for", "calling"))
                if (draft == phrase) exact++
                errors += wordErrors(tokens(phrase), tokens(draft))
                total++
            }
        }
        results.putString(tag, "exact=$exact/$total wordErrors=$errors firstPreviewMs=$previews firstCommitMs=$commits flushMs=$flushes")
        check(commits.size == total) { "$tag failed to commit one or more clips" }
    }
    // On the same model, check that a long Practice session cannot enable
    // replacement or transcript retention for a subsequent third-party session.
    for (paragraphs in listOf(true, false)) {
        var replacements = 0
        val committed = mutableListOf<String>()
        engine.Stream(paragraphs = paragraphs).use { stream ->
            fun consume(frame: ShortArray?) {
                val batch = stream.pushBatch(frame)
                for (event in batch.events) when (event) {
                    is SpeechEvent.Commit -> committed.addAll(event.words.map { it.text })
                    is SpeechEvent.Replace -> {
                        check(batch.final && paragraphs)
                        check(event.words.map { it.text }.filterNot { it.isBlank() } == committed)
                        replacements++
                    }
                    else -> Unit
                }
            }
            repeat(5) { speech.forEach(::consume) }
            consume(null)
        }
        check(committed.sumOf { it.length } >= 300)
        check(replacements == if (paragraphs) 1 else 0)
    }
    results.putBoolean("paragraphIsolation", true)
}
