package app.hereisswapnil.thumbnapp

import android.Manifest
import android.annotation.SuppressLint
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.media.*
import android.os.*
import kotlin.math.abs

/** Per-recording input identity. A new device needs a new explicit tap. */
internal class MicRoute {
    companion object {
        fun bluetooth(type: Int) = when (type) {
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO, AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER,
            AudioDeviceInfo.TYPE_HEARING_AID -> true
            else -> false
        }
    }
    enum class State { WAITING, READY, BUSY, CHANGED }
    @Volatile private var pinned: Int? = null
    fun changedTo(device: Int?): Boolean {
        val original = pinned ?: return false
        return device != null && device > 0 && device != original
    }

    // Routing and recording configuration are published separately. Never
    // feed a frame from a conflicting pair, even when one still names Kip's mic.
    fun checkRoute(mode: Int, muted: Boolean, routed: Int?, configured: Int?): State {
        if (mode != AudioManager.MODE_NORMAL || muted) return State.BUSY
        if (routed != null && routed > 0 && configured != null && configured > 0 && routed != configured) {
            return if (pinned == null) State.WAITING else State.CHANGED
        }
        return checkInput(mode, muted, routed?.takeIf { it > 0 } ?: configured)
    }
    fun checkInput(mode: Int, muted: Boolean, device: Int?): State {
        if (mode != AudioManager.MODE_NORMAL || muted) return State.BUSY
        val id = device?.takeIf { it > 0 }
        if (pinned != null && id != pinned) return State.CHANGED
        if (id == null) return State.WAITING
        pinned = id
        return State.READY
    }
}

/** Recorder worker hands off bounded PCM copies to the local recognizer. */
internal class MicProbe(private val context: Context, private val interrupted: () -> Unit, private val finish: () -> Unit, private val changed: () -> Unit) {
    private val main = Handler(Looper.getMainLooper())
    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val audio = context.getSystemService(AudioManager::class.java)
    private val channel = "kip_live"
    private val notificationId = 41
    private val stopAction = context.packageName + ".END_MIC"
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_OFF) interrupted()
            else if (intent.action == AudioManager.ACTION_MICROPHONE_MUTE_CHANGED) {
                if (active && !stopping && audio.isMicrophoneMute) interrupted()
            }
            else if (intent.action == stopAction && intent.getLongExtra("id", -1) == run?.id) finish()
        }
    }
    private class Run(val input: SpeechWorker.Input, val id: Long = SystemClock.elapsedRealtimeNanos()) {
        @Volatile var cancelled = false
        @Volatile var level = 0
        @Volatile var started = 0L
        @Volatile var source = "Microphone"
        @Volatile var recheckRoute = true
    }
    private var run: Run? = null
    private var closed = false
    val source get() = run?.source
    val active get() = run != null
    val stopping get() = run?.cancelled == true
    val listening get() = (run?.started ?: 0L) > 0 && run?.cancelled == false
    val level get() = run?.level ?: 0

    init {
        notifications.createNotificationChannel(NotificationChannel(channel, "Live microphone",
            NotificationManager.IMPORTANCE_LOW))
        context.registerReceiver(receiver, IntentFilter(stopAction).apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(AudioManager.ACTION_MICROPHONE_MUTE_CHANGED)
        }, Context.RECEIVER_NOT_EXPORTED)
        notifications.cancel(notificationId)
    }

    fun allowed() = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED && notifications.areNotificationsEnabled() &&
        notifications.getNotificationChannel(channel)?.importance != NotificationManager.IMPORTANCE_NONE &&
        !audio.isMicrophoneMute && audio.mode == AudioManager.MODE_NORMAL

    fun start(input: SpeechWorker.Input) {
        if (active || closed || !allowed()) return
        val current = Run(input)
        run = current
        try {
            indicate(current, "Starting microphone…")
            Thread({ capture(current) }, "KipMic").start()
        } catch (_: RuntimeException) {
            run = null
            notifications.cancel(notificationId)
            error("Microphone unavailable")
        }
        changed()
    }

    fun stop() {
        val current = run ?: return
        current.cancelled = true
        current.level = 0
    }

    fun close() {
        if (closed) return
        closed = true
        stop()
        run?.input?.cancel()
        run = null
        context.unregisterReceiver(receiver)
        notifications.cancel(notificationId)
    }

    private fun error(message: String) = android.widget.Toast.makeText(context, message,
        android.widget.Toast.LENGTH_SHORT).show()

    @SuppressLint("MissingPermission") // checked at entry and on every overlay refresh
    private fun indicate(current: Run, message: String) {
        val intent = Intent(stopAction).setPackage(context.packageName).putExtra("id", current.id)
        val stop = PendingIntent.getBroadcast(context, current.id.toInt(), intent, PendingIntent.FLAG_IMMUTABLE)
        val notification = Notification.Builder(context, channel)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(message).setContentText("Offline English + Hindi · No audio saved")
            .setOngoing(true).setOnlyAlertOnce(true).setDeleteIntent(stop)
            .addAction(Notification.Action.Builder(null, "Stop", stop).build()).build()
        notifications.notify(notificationId, notification)
    }

    @SuppressLint("MissingPermission")
    private fun capture(current: Run) {
        val samples = ShortArray(320) // 20 ms, 16 kHz mono
        var recorder: AudioRecord? = null
        var failure: String? = null
        val modeListener = AudioManager.OnModeChangedListener { mode ->
            if (mode != AudioManager.MODE_NORMAL && run === current && !current.cancelled) {
                interrupted()
                error("Audio interrupted. Tap Kip when your call or audio session ends.")
            }
        }
        // Android may keep recording on the built-in microphone while a
        // paired headset is used only for playback. Input IDs won't change
        // on disconnect in that case. Never silently continue listening.
        val devices = object : AudioDeviceCallback() {
            override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) {
                if (run !== current || current.cancelled) return
                if (removed.any { MicRoute.bluetooth(it.type) }) {
                    interrupted()
                    error("Bluetooth audio disconnected. Tap Kip to start again.")
                }
            }
        }
        var watchingDevices = false
        var watchingMode = false
        val route = MicRoute()
        // This recorder's callback carries the actual transition. Polling alone
        // misses short silencing events that end before the next audio frame.
        val recordingListener = object : AudioManager.AudioRecordingCallback() {
            override fun onRecordingConfigChanged(configs: List<AudioRecordingConfiguration>) {
                if (run !== current || current.cancelled) return
                current.recheckRoute = true
                val silenced = configs.any { it.isClientSilenced }
                if (silenced || configs.any { route.changedTo(it.audioDevice?.id) }) {
                    interrupted()
                    error(if (silenced) "Android blocked microphone input" else "Microphone changed. Tap Kip to start again.")
                }
            }
        }
        var watchingRecording = false
        // Let the recorder thread inspect the route. Queued callbacks must never
        // query an AudioRecord that has already been released.
        val routingListener = AudioRouting.OnRoutingChangedListener { current.recheckRoute = true }
        try {
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
            if (current.cancelled) return
            audio.registerAudioDeviceCallback(devices, main)
            watchingDevices = true
            audio.addOnModeChangedListener(context.mainExecutor, modeListener)
            watchingMode = true
            val min = AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            check(min > 0)
            val raw = context.getSharedPreferences("apps", Context.MODE_PRIVATE).getBoolean("rawMic", false) &&
                audio.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED) == "true"
            val source = if (raw) MediaRecorder.AudioSource.UNPROCESSED else MediaRecorder.AudioSource.MIC
            recorder = AudioRecord(source, 16000, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT, maxOf(min * 2, 3200))
            check(recorder.state == AudioRecord.STATE_INITIALIZED)
            recorder.addOnRoutingChangedListener(routingListener, main)
            recorder.registerAudioRecordingCallback(context.mainExecutor, recordingListener)
            watchingRecording = true
            if (current.cancelled) return
            if (audio.mode != AudioManager.MODE_NORMAL || audio.isMicrophoneMute) {
                failure = "Microphone muted or busy"
                return
            }
            recorder.startRecording()
            check(recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING)
            val opened = SystemClock.elapsedRealtime()
            var lastFrame = opened
            var checked = 0L
            while (!current.cancelled) {
                val count = recorder.read(samples, 0, samples.size, AudioRecord.READ_NON_BLOCKING)
                val now = SystemClock.elapsedRealtime()
                if (count < 0 || now - lastFrame >= 1500) {
                    failure = "Microphone input interrupted. Tap Kip to try again."
                    break
                }
                if (count == 0 && current.started == 0L) {
                    SystemClock.sleep(10)
                    continue
                }
                if (count > 0) lastFrame = now
                // Retry promptly while Android is publishing the initial configuration.
                // Once live, keep checking even if the service UI thread is busy.
                if (current.recheckRoute || now - checked >= (if (current.started == 0L) 20L else 150L)) {
                    current.recheckRoute = false
                    checked = now
                    if (recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                        failure = "Microphone muted or busy"
                        break
                    }
                    val config = recorder.activeRecordingConfiguration
                    if (config == null && current.started == 0L && now - opened < 1000) {
                        samples.fill(0)
                        continue
                    }
                    if (config == null || config.isClientSilenced) {
                        failure = "Android blocked microphone input"
                        break
                    }
                    when (route.checkRoute(audio.mode, audio.isMicrophoneMute,
                        recorder.routedDevice?.id, config.audioDevice?.id)) {
                        MicRoute.State.WAITING -> {
                            if (now - opened >= 1000) {
                                failure = "Microphone route unavailable"
                                break
                            }
                            samples.fill(0)
                            continue
                        }
                        MicRoute.State.BUSY -> {
                            failure = "Microphone muted or busy"
                            break
                        }
                        MicRoute.State.CHANGED -> {
                            failure = "Microphone changed. Tap Kip to start again."
                            break
                        }
                        MicRoute.State.READY -> Unit
                    }
                    if (current.started == 0L) {
                        val type = (recorder.routedDevice ?: config.audioDevice)?.type
                        current.source = when {
                            type == null -> "Microphone"
                            MicRoute.bluetooth(type) -> "Bluetooth mic"
                            type == AudioDeviceInfo.TYPE_BUILTIN_MIC -> "Phone mic"
                            else -> "External mic"
                        }
                        current.started = now
                        main.post {
                            if (!closed && run === current && !current.cancelled) {
                                try { indicate(current, "Microphone on") }
                                catch (_: RuntimeException) { interrupted() }
                                changed()
                            }
                        }
                    }
                }
                if (count == 0) {
                    SystemClock.sleep(10)
                    continue
                }
                if (current.started != 0L && !current.cancelled && !current.input.offer(samples, count)) {
                    failure = "Speech recognition fell behind"
                    break
                }
                var peak = 0
                for (i in 0 until count) peak = maxOf(peak, abs(samples[i].toInt()))
                current.level = maxOf(current.level * 9 / 10, (peak * 100 / 4096).coerceAtMost(100))
                samples.fill(0)
                // A short nonblocking read drained the recorder. Skip the
                // immediate empty poll, but drain full frames without sleeping.
                if (count < samples.size && current.started != 0L && !current.cancelled) {
                    SystemClock.sleep(10)
                }
            }
        } catch (_: RuntimeException) {
            failure = "Microphone unavailable"
        } finally {
            samples.fill(0)
            // Suppress queued decoder callbacks immediately on capture failure.
            // A normal second tap still flushes after the recorder is released.
            if (failure != null) current.input.cancel()
            if (watchingRecording) {
                try { recorder?.unregisterAudioRecordingCallback(recordingListener) } catch (_: RuntimeException) { }
            }
            try { recorder?.removeOnRoutingChangedListener(routingListener) } catch (_: RuntimeException) { }
            try { recorder?.stop() } catch (_: RuntimeException) { }
            try { recorder?.release() } catch (_: RuntimeException) { }
            if (watchingDevices) {
                try { audio.unregisterAudioDeviceCallback(devices) } catch (_: RuntimeException) { }
            }
            if (watchingMode) {
                try { audio.removeOnModeChangedListener(modeListener) } catch (_: RuntimeException) { }
            }
            main.post {
                if (run === current && !closed) {
                    run = null
                    notifications.cancel(notificationId)
                    if (failure != null || !current.cancelled) {
                        if (!current.cancelled) failure?.let(::error)
                        interrupted()
                    } else current.input.finish()
                    changed()
                }
            }
        }
    }
}
