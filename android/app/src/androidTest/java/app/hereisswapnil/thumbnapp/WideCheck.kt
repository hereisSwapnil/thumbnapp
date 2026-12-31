package app.hereisswapnil.thumbnapp

import android.app.Instrumentation
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Bundle
import android.os.SystemClock
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView

/** Rotate only our activity. Never write device rotation or display settings. */
internal fun Instrumentation.checkWide(results: Bundle) {
    val monitor = addMonitor(MainActivity::class.java.name, null, false)
    try {
        val launched = startActivitySync(Intent(targetContext, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        runOnMainSync { launched.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
        val deadline = SystemClock.uptimeMillis() + 8000
        var ready = false
        while (!ready && SystemClock.uptimeMillis() < deadline) {
            SystemClock.sleep(120)
            runOnMainSync {
                val activity = monitor.lastActivity ?: launched
                if (activity.isDestroyed || !activity.hasWindowFocus() ||
                    activity.resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE) return@runOnMainSync
                val content = activity.findViewById<ViewGroup>(android.R.id.content)
                val root = content.getChildAt(0) as? FrameLayout ?: return@runOnMainSync
                val panes = root.getChildAt(0) as? LinearLayout ?: return@runOnMainSync
                val art = panes.getChildAt(0) as? FrameLayout ?: return@runOnMainSync
                val controls = panes.getChildAt(2) as? ScrollView ?: return@runOnMainSync
                if (art.width == 0 || controls.width == 0 || art.childCount == 0) return@runOnMainSync
                check(art.right < controls.left && controls.right <= panes.width)
                check(art.getChildAt(0).height <= art.height && controls.canScrollVertically(1))
                results.putString("wideLayout", "${art.width}px art, ${controls.width}px controls")
                ready = true
                activity.finish()
            }
        }
        check(ready) { "Two-pane landscape layout unavailable" }
    } finally {
        removeMonitor(monitor)
    }
}
