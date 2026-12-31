package app.hereisswapnil.thumbnapp

import android.media.AudioManager
import app.hereisswapnil.thumbnapp.MicRoute.State

/** Deterministic policy checks. No real audio device, telephony or permissions needed. */
internal fun checkMicInterruptions() {
    check(MicRoute.bluetooth(android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP))
    check(MicRoute.bluetooth(android.media.AudioDeviceInfo.TYPE_BLUETOOTH_SCO))
    check(MicRoute.bluetooth(android.media.AudioDeviceInfo.TYPE_BLE_HEADSET))
    check(!MicRoute.bluetooth(android.media.AudioDeviceInfo.TYPE_BUILTIN_MIC))
    val normal = AudioManager.MODE_NORMAL
    val builtIn = 5
    val bluetooth = 37
    val first = MicRoute()
    check(first.checkInput(normal, false, null) == State.WAITING)
    check(first.checkInput(normal, false, 0) == State.WAITING)
    check(first.checkInput(normal, false, builtIn) == State.READY)
    check(first.checkInput(normal, false, builtIn) == State.READY)
    check(first.checkInput(normal, false, bluetooth) == State.CHANGED)
    for (replacement in listOf(builtIn, null, 0)) {
        val headset = MicRoute()
        check(headset.checkInput(normal, false, bluetooth) == State.READY)
        check(headset.checkInput(normal, false, replacement) == State.CHANGED)
    }
    for (mode in listOf(AudioManager.MODE_RINGTONE, AudioManager.MODE_IN_CALL, AudioManager.MODE_IN_COMMUNICATION)) {
        val route = MicRoute()
        check(route.checkInput(normal, false, builtIn) == State.READY)
        check(route.checkInput(mode, false, builtIn) == State.BUSY)
    }
    check(MicRoute().checkInput(normal, true, bluetooth) == State.BUSY)
    val pending = MicRoute()
    check(pending.checkRoute(normal, false, builtIn, bluetooth) == State.WAITING)
    check(pending.checkRoute(normal, false, 0, bluetooth) == State.READY)
    check(pending.checkRoute(normal, false, bluetooth, null) == State.READY)
    check(!pending.changedTo(bluetooth) && !pending.changedTo(null))
    check(pending.changedTo(builtIn))
    check(pending.checkRoute(normal, false, bluetooth, builtIn) == State.CHANGED)
    check(pending.checkRoute(normal, false, builtIn, bluetooth) == State.CHANGED)
    check(pending.checkRoute(normal, false, null, null) == State.CHANGED)
    check(pending.checkRoute(normal, true, bluetooth, bluetooth) == State.BUSY)
    check(pending.checkRoute(AudioManager.MODE_IN_CALL, false, builtIn, bluetooth) == State.BUSY)
}
