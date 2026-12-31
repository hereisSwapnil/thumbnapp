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
        private val commit: (String, Boolean, Boolean) -> Unit,
        private val vocabulary: String = "",
        private val failure: () -> Unit
    ) {
        // Leave one slot for the final marker even at the 150-frame limit.
        private val frames = ArrayBlockingQueue<ShortArray>(151)
        private val reusable = ArrayBlockingQueue<ShortArray>(16)
        private val end = ShortArray(0)
        private var pending: ShortArray? = null
        private var filled = 0
        @Volatile private var cancelled = false

        init { worker.execute { decode() } }

        @Synchronized fun offer(samples: ShortArray, count: Int): Boolean {
            if (cancelled) return false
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
            if (cancelled) return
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
            cancelled = true
            pending?.fill(0)
            pending = null
            filled = 0
            while (true) (frames.poll() ?: break).fill(0)
            frames.offer(end)
        }

        private fun decode() {
            if (cancelled) return
            try {
                checkNotNull(model).Stream(vocabulary = vocabulary).use { stream ->
                    while (!cancelled) {
                        val frame = frames.take()
                        if (cancelled) { frame.fill(0); return }
                        val final = frame === end
                        val output = try { stream.pushDetailed(if (final) null else frame) }
                            finally {
                                frame.fill(0)
                                if (frame.size == 320) reusable.offer(frame)
                            }
                        if (output.final || output.text.isNotBlank()) main.post {
                            if (!cancelled) commit(output.text, output.final, output.sentenceFinal)
                        }
                        if (final) return
                    }
                }
            } catch (_: Exception) {
                main.post { if (!cancelled) failure() }
            }
        }
    }

    override fun close() {
        worker.execute { model?.close(); model = null }
        worker.shutdown()
    }
}
