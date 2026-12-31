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
        engine.Stream().use { stream ->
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
