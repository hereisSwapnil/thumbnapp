package app.hereisswapnil.thumbnapp

import android.content.res.AssetManager
import android.os.Handler
import android.os.Looper
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.Executors

/** Native model and stream handles never leave this executor. */
internal class SpeechWorker(assets: AssetManager) : AutoCloseable {
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var model: TinyAsr? = null
    @Volatile var failed = false
        private set
    val ready get() = model != null

    init {
        worker.execute {
            try { model = TinyAsr(assets) }
            catch (_: Exception) { failed = true }
            catch (_: LinkageError) { failed = true }
        }
    }

    inner class Input(
        private val commit: (String, Boolean) -> Unit,
        private val vocabulary: String = "",
        private val onBatch: ((SpeechBatch) -> Unit)? = null,
        private val paragraphs: Boolean = false,
        private val accelerated: Boolean = true,
        private val beam: Int = if (onBatch != null && vocabulary.isBlank()) 1 else 2,
        private val autoLanguage: Boolean = true,
        private val failure: () -> Unit
    ) {
        // Leave one slot for the final marker even at the 150-frame limit.
        private val frames = ArrayBlockingQueue<ShortArray>(151)
        private val reusable = ArrayBlockingQueue<ShortArray>(16)
        private val end = ShortArray(0)
        private var pending: ShortArray? = null
        private var filled = 0
        @Volatile private var cancelled = false
        private var finishing = false

        init {
            require(!paragraphs || onBatch != null)
            worker.execute { decode() }
        }

        @Synchronized fun offer(samples: ShortArray, count: Int): Boolean {
            if (cancelled || finishing) return false
            // Nonblocking reads often return less than 20 ms. TinyASR consumes
            // 40 ms internally, so combining these doesn't delay a decode step.
            var offset = 0
            while (offset < count) {
                if (frames.remainingCapacity() <= 1) {
                    cancel()
                    return false
                }
                val buffer = pending ?: reusable.poll() ?: ShortArray(320)
                val size = minOf(count - offset, buffer.size - filled)
                samples.copyInto(buffer, filled, offset, offset + size)
                offset += size
                filled += size
                if (filled == buffer.size) {
                    frames.add(buffer)
                    pending = null
                    filled = 0
                } else pending = buffer
            }
            return true
        }

        /** Called only after AudioRecord releases and no more frames can arrive. */
        @Synchronized fun finish() {
            if (cancelled || finishing) return
            finishing = true
            pending?.let {
                // The final short read must contain no padding or stale samples.
                frames.add(it.copyOf(filled))
                it.fill(0)
                pending = null
                filled = 0
            }
            if (!frames.offer(end)) {
                cancel()
                failure()
            }
        }

        @Synchronized fun cancel() {
            if (cancelled) return
            cancelled = true
            main.removeCallbacksAndMessages(this)
            pending?.fill(0)
            pending = null
            filled = 0
            while (true) (frames.poll() ?: break).fill(0)
            frames.offer(end)
        }

        private fun deliver(callback: () -> Unit) {
            main.postDelayed({ if (!cancelled) callback() }, this, 0L)
        }

        private fun push(stream: TinyAsr.Stream, samples: ShortArray?) {
            if (onBatch != null) {
                val batch = stream.pushBatch(samples)
                // Empty partials clear the preview. Finish always closes the session,
                // even if the preceding push already committed the last word.
                if (batch.final || batch.events.isNotEmpty()) deliver { onBatch(batch) }
            } else {
                val text = stream.push(samples)
                if (samples == null || text.isNotBlank()) deliver { commit(text, samples == null) }
            }
        }

        private fun decode() {
            if (cancelled) return
            val gate = if (autoLanguage) LanguageGate() else null
            try {
                var stream: TinyAsr.Stream? = null

                fun open(language: Language, replay: List<ShortArray>) {
                    stream = checkNotNull(model).Stream(
                        language = language, beam = beam, vocabulary = vocabulary,
                        paragraphs = paragraphs, accelerated = accelerated
                    )
                    replay.forEach { samples ->
                        try { push(checkNotNull(stream), samples) } finally { samples.fill(0) }
                    }
                }

                fun detectIfReady() {
                    val current = gate ?: return
                    if (!current.shouldCheckLanguage) return
                    val result = checkNotNull(model).detect(current.snapshot())
                    if (result == null) {
                        current.acceptDetection("", 0f)
                        return
                    }
                    val replay = current.acceptDetection(result.first, result.second) ?: return
                    open(current.language ?: Language.ENGLISH, replay)
                }

                try {
                    while (!cancelled) {
                        val frame = frames.take()
                        if (cancelled) { frame.fill(0); return }
                        val final = frame === end
                        if (final) {
                            if (stream == null) {
                                val current = gate
                                if (current != null) open(current.language ?: Language.ENGLISH, current.finish())
                                else open(Language.ENGLISH, emptyList())
                            }
                            push(checkNotNull(stream), null)
                            return
                        }
                        try {
                            if (stream == null && gate != null) {
                                gate.offer(frame)
                                detectIfReady()
                            } else {
                                push(checkNotNull(stream), frame)
                            }
                        } finally {
                            frame.fill(0)
                            if (frame.size == 320) reusable.offer(frame)
                        }
                    }
                } finally {
                    gate?.cancel()
                    stream?.close()
                }
            } catch (_: Exception) {
                deliver(failure)
            }
        }
    }

    override fun close() {
        worker.execute { model?.close(); model = null }
        worker.shutdown()
    }
}
