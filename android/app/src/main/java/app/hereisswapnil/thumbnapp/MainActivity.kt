package app.hereisswapnil.thumbnapp

import android.Manifest
import android.animation.ValueAnimator
import android.app.Activity
import android.app.AlertDialog
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.text.TextUtils
import android.view.*
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.InputMethodManager
import android.widget.*
import android.window.OnBackInvokedDispatcher
import kotlin.math.roundToInt

class MainActivity : Activity() {
    private enum class Page { WELCOME, PRIVACY, LANGUAGE, MIC, ACCESS, READY, HOME, SETTINGS, PRACTICE, DATA, ENGLISH, LICENSES }
    private val prefs by lazy { getSharedPreferences("apps", MODE_PRIVATE) }
    private val model by lazy { AppState.speech(this) }
    private val plum = Color.parseColor("#41192F")
    private val butter = Color.parseColor("#FFCE70")
    private val milk = Color.parseColor("#FFFCF5")
    private val dark by lazy { resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES }
    private val ink get() = if (dark) milk else plum
    private val paper get() = if (dark) 0xff20151d.toInt() else milk
    private val muted get() = if (dark) 0xffe2cfd6.toInt() else 0xff684756.toInt()
    private val heading by lazy { resources.getFont(R.font.bricolage) }
    private val body by lazy { resources.getFont(R.font.manrope) }
    private val motion get() = !prefs.getBoolean("still", false) && ValueAnimator.areAnimatorsEnabled()
    private var page = Page.WELCOME
    private var fromSettings = false
    private var setupSteps = listOf<Page>()
    private fun planSetup() = buildList {
        add(Page.WELCOME)
        add(Page.PRIVACY)
        add(Page.LANGUAGE)
        if (!granted(mic) || !alerts()) add(Page.MIC)
        if (!AppState.connected) add(Page.ACCESS)
        add(Page.READY)
    }
    private lateinit var root: FrameLayout
    private lateinit var column: LinearLayout
    private var illustrationPane: FrameLayout? = null
    private var draft: EditText? = null
    private var lastState = ""
    private val mic = Manifest.permission.RECORD_AUDIO
    private val notify = Manifest.permission.POST_NOTIFICATIONS
    private val notifications by lazy { getSystemService(NotificationManager::class.java) }
    private val mutedMic get() = getSystemService(AudioManager::class.java).isMicrophoneMute
    private val compactText get() = resources.configuration.run { screenWidthDp / fontScale < 350f }
    private var refreshPractice: (() -> Unit)? = null
    private fun granted(name: String) = checkSelfPermission(name) == PackageManager.PERMISSION_GRANTED
    private fun alerts() = granted(notify) && notifications.areNotificationsEnabled() &&
        notifications.getNotificationChannel("kip_live")?.importance != NotificationManager.IMPORTANCE_NONE
    private fun missing() = when {
        !model.ready -> Page.LANGUAGE
        !granted(mic) || !alerts() -> Page.MIC
        !AppState.connected -> Page.ACCESS
        else -> null
    }
    private fun dp(v: Int) = (resources.displayMetrics.density * v).roundToInt()
    private fun rounded(color: Int, radius: Int = 30) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }
    private fun label(value: String, size: Int = 16, bold: Boolean = false) = TextView(this).apply {
        text = value
        textSize = size.toFloat()
        typeface = if (bold) heading else body
        setTextColor(if (bold) ink else muted)
        includeFontPadding = false
        setLineSpacing(0f, if (bold) 1f else 1.16f)
        if (bold) letterSpacing = -.025f
    }
    private fun add(view: View, width: Int = -1, height: Int = -2, weight: Float = 0f) {
        column.addView(view, LinearLayout.LayoutParams(width, height, weight))
    }
    private fun gap(n: Int, weight: Float = 0f) = add(Space(this), 1, dp(n), weight)
    private fun title(text: String, size: Int = 37) {
        add(label(text, size, true).apply { isAccessibilityHeading = true })
        gap(12)
    }
    private fun copy(text: String) = add(label(text))
    private fun action(text: String, primary: Boolean = true, click: () -> Unit): TextView {
        val v = Button(this).apply {
            isAllCaps = false
            this.text = text
            textSize = 17f
            typeface = heading
            minHeight = dp(if (primary) 60 else 50)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setTextColor(if (primary) paper else ink)
            background = if (primary) rounded(if (dark) butter else plum) else null
            setOnClickListener { click() }
            stateListAnimator = null
            if (primary) background = android.graphics.drawable.RippleDrawable(
                ColorStateList.valueOf(0x44ffce70), background, null)
        }
        add(v)
        return v
    }
    private fun bar() {
        val line = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        fun link(text: String, click: () -> Unit) = label(text, 16, true).apply {
            gravity = Gravity.CENTER_VERTICAL
            minHeight = dp(48)
            minWidth = dp(58)
            setOnClickListener { click() }
        }
        if (page == Page.HOME || page == Page.WELCOME) {
            line.addView(ImageView(this).apply {
                setImageResource(R.drawable.wordmark)
                setColorFilter(ink)
                contentDescription = "Thumbnapp"
            }, dp(112), dp(32))
        } else line.addView(link("‹  Back", ::back))
        line.addView(Space(this), LinearLayout.LayoutParams(0, 1, 1f))
        if (page == Page.HOME) line.addView(link("Settings") { go(Page.SETTINGS) })
        else if (page.ordinal <= Page.READY.ordinal) {
            if (page !in setupSteps) setupSteps = (setupSteps + page).sortedBy { it.ordinal }
            val step = setupSteps.indexOf(page) + 1
            line.addView(label("$step / ${setupSteps.size}", 14, true).apply {
                contentDescription = "Step $step of ${setupSteps.size}"
            })
        }
        add(line)
        if (page in setupSteps) {
            gap(8)
            add(LinearLayout(this).apply {
                val active = setupSteps.indexOf(page)
                val track = if (dark) 0xff503542.toInt() else 0xffe9dfe2.toInt()
                setupSteps.indices.forEach { i ->
                    val color = if (i > active) track else if (dark) butter else plum
                    addView(View(context).apply { background = rounded(color, 2) },
                        LinearLayout.LayoutParams(0, dp(4), 1f).apply {
                            if (i > 0) marginStart = dp(5)
                        })
                }
            })
        }
    }
    private fun pose(res: Int, size: Int = 182) {
        val pane = illustrationPane
        val height = resources.configuration.screenHeightDp
        val dimension = dp(when {
            pane != null -> (size + 64).coerceAtMost((height * .52f).toInt().coerceIn(96, 272))
            height < 480 -> minOf(size, 88)
            height < 670 -> minOf(size, 122)
            else -> size
        })
        val image = ImageView(this).apply {
            setImageResource(res)
            if (dark) background = rounded(0xfffff6dc.toInt(), 160)
            if (motion) {
                pivotY = dimension * .8f
                rotation = -7f
                translationY = dp(8).toFloat()
                animate().rotation(0f).translationY(0f).setDuration(300)
                    .setInterpolator(android.view.animation.PathInterpolator(.2f, 0f, 0f, 1f)).start()
            }
        }
        if (pane == null) add(image, dimension, dimension)
        else pane.addView(image, FrameLayout.LayoutParams(dimension, dimension, Gravity.CENTER))
    }
    private fun divider() = add(View(this).apply {
        setBackgroundColor(if (dark) 0x35ffffff else 0x2041192f)
    }, -1, dp(1))
    private fun row(name: String, value: String = "", click: () -> Unit) {
        divider()
        val line = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(64)
            setPadding(0, dp(10), 0, dp(10))
            setOnClickListener { click() }
            addView(label(name, 17, true), LinearLayout.LayoutParams(0, -2, 1f))
            addView(label(if (value.isEmpty()) "›" else "$value  ›", 16, true))
        }
        add(line)
    }
    private fun toggle(name: String, key: String, default: Boolean = false) {
        divider()
        add(Switch(this).apply {
            text = name
            typeface = heading
            textSize = 17f
            setTextColor(ink)
            switchPadding = dp(14)
            minHeight = dp(64)
            isChecked = prefs.getBoolean(key, default)
            thumbTintList = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(butter, 0xffb4a4aa.toInt()))
            trackTintList = ColorStateList.valueOf(if (dark) 0xff7b5269.toInt() else plum)
            setOnCheckedChangeListener { _, on -> prefs.edit().putBoolean(key, on).apply() }
        })
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        @Suppress("DEPRECATION")
        window.setDecorFitsSystemWindows(false)
        val flags = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        root = FrameLayout(this).apply {
            setBackgroundColor(paper)
            setOnApplyWindowInsetsListener { _, insets ->
                val margins = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime())
                setPadding(margins.left, margins.top, margins.right, margins.bottom)
                insets
            }
        }
        setContentView(root)
        window.insetsController?.setSystemBarsAppearance(if (dark) 0 else flags, flags)
        onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT) { back() }
        val initial = if (prefs.getBoolean("visited", false)) Page.HOME else Page.WELCOME
        val saved = state?.getString("page") ?: prefs.getString("setup", null)
        fromSettings = state?.getBoolean("settings") ?: false
        setupSteps = state?.getStringArray("steps")?.mapNotNull { name ->
            Page.entries.firstOrNull { it.name == name && it.ordinal <= Page.READY.ordinal }
        }?.takeIf { Page.WELCOME in it && Page.LANGUAGE in it } ?: planSetup()
        val restored = Page.entries.firstOrNull { it.name == saved } ?: initial
        go(if (restored == Page.PRACTICE) Page.HOME else restored)
    }

    override fun onSaveInstanceState(out: Bundle) {
        out.putStringArray("steps", setupSteps.map { it.name }.toTypedArray())
        out.putString("page", page.name)
        out.putBoolean("settings", fromSettings)
        super.onSaveInstanceState(out)
    }

    private val reconcile = object : Runnable {
        override fun run() {
            val current = status()
            if (page == Page.READY && missing() != null && (model.ready || model.failed)) advance()
            else if (page == Page.ACCESS && AppState.connected && model.ready) advance()
            else if (page == Page.MIC && granted(mic) && alerts() && model.ready) advance()
            else if (current != lastState && page in listOf(Page.HOME, Page.LANGUAGE, Page.MIC, Page.ACCESS, Page.ENGLISH, Page.READY)) {
                go(page)
            } else if (page == Page.PRACTICE) {
                if (missing() != null) go(Page.HOME)
                else if (current != lastState) {
                    lastState = current
                    refreshPractice?.invoke()
                }
            }
            root.postDelayed(this, 600)
        }
    }
    private fun status() = listOf(model.ready, model.failed, granted(mic), alerts(), AppState.connected,
        mutedMic).joinToString()
    override fun onResume() {
        super.onResume()
        root.post(reconcile)
    }
    override fun onPause() {
        if (draft != null) AppState.practicePreview?.invoke("", "")
        root.removeCallbacks(reconcile)
        super.onPause()
    }
    private fun detachPractice() {
        refreshPractice = null
        AppState.practiceCommitted = null
        AppState.practiceState = null
        AppState.practiceField = null
        AppState.practicePreview = null
        AppState.practiceParagraphs = null
    }
    override fun onDestroy() {
        if (draft != null) detachPractice()
        super.onDestroy()
    }
    private fun back() {
        when (page) {
            Page.HOME -> finish()
            Page.WELCOME -> if (prefs.getBoolean("visited", false)) go(Page.HOME) else finish()
            Page.DATA, Page.ENGLISH -> go(if (fromSettings) Page.SETTINGS else Page.HOME)
            Page.SETTINGS, Page.PRACTICE -> go(Page.HOME)
            Page.LICENSES -> go(Page.DATA)
            Page.READY -> go(Page.HOME)
            else -> if (prefs.getBoolean("visited", false)) go(Page.HOME) else go(setupSteps.takeWhile { it != page }.last { it.ordinal <= Page.LANGUAGE.ordinal })
        }
    }
    private fun advance() {
        go(missing() ?: Page.READY)
    }
    private fun go(next: Page) {
        if (next == Page.WELCOME) setupSteps = planSetup()
        val entering = page != next && root.childCount > 0
        if (draft != null) {
            detachPractice()
            getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(root.windowToken, 0)
            draft?.clearFocus()
            draft?.text?.clear()
            draft = null
        }
        page = next
        if (page == Page.PRACTICE) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        lastState = status()
        if (page == Page.HOME || page == Page.PRACTICE) {
            prefs.edit().putBoolean("visited", true).remove("setup").apply()
            fromSettings = false
        } else if (page.ordinal <= Page.READY.ordinal) prefs.edit().putString("setup", page.name).apply()
        if (page == Page.SETTINGS) fromSettings = true
        root.removeAllViews()
        val metrics = windowManager.currentWindowMetrics
        val edges = metrics.windowInsets.getInsetsIgnoringVisibility(
            WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
        val availableWidth = metrics.bounds.width() - edges.left - edges.right
        val hasArt = page.ordinal <= Page.HOME.ordinal || page == Page.DATA || page == Page.ENGLISH
        val wide = hasArt && availableWidth >= dp(700) &&
            availableWidth / resources.configuration.fontScale >= dp(610)
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = wide || resources.configuration.screenHeightDp < 480
        }
        column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            val side = dp(if (compactText) 16 else 25)
            setPadding(side, dp(10), side, dp(if (page == Page.PRACTICE) 83 else 16))
        }
        if (entering && motion && next != Page.PRACTICE) {
            column.alpha = .45f
            column.translationY = dp(9).toFloat()
            column.animate().alpha(1f).translationY(0f).setDuration(195)
                .setInterpolator(android.view.animation.PathInterpolator(.2f, 0f, .15f, 1f)).start()
        }
        illustrationPane = null
        if (wide) {
            // Keep actions in a single scrollable pane. The illustration stays
            // still when a short landscape window requires scrolling the text.
            val panes = LinearLayout(this)
            val art = FrameLayout(this)
            illustrationPane = art
            panes.addView(art, LinearLayout.LayoutParams(0, -1, 1f))
            panes.addView(Space(this), dp(36), 1)
            panes.addView(scroll, LinearLayout.LayoutParams(0, -1, 1f))
            root.addView(panes, FrameLayout.LayoutParams(minOf(availableWidth, dp(1166)), -1, Gravity.CENTER_HORIZONTAL))
        } else {
            val cap = if (page == Page.PRACTICE) 720 else 565
            root.addView(scroll, FrameLayout.LayoutParams(minOf(availableWidth, dp(cap)), -1, Gravity.CENTER_HORIZONTAL))
        }
        scroll.addView(column)
        bar()
        when (page) {
            Page.HOME -> home()
            Page.SETTINGS -> settings()
            Page.PRACTICE -> practice()
            Page.DATA, Page.ENGLISH, Page.LICENSES -> details()
            else -> setup()
        }
    }

    private fun setup() {
        val small = page == Page.ACCESS || page == Page.MIC
        gap(14, 1f)
        pose(when (page) {
            Page.WELCOME -> R.drawable.pose_wave
            Page.PRIVACY -> R.drawable.pose_privacy
            Page.LANGUAGE -> R.drawable.pose_reading
            Page.MIC -> R.drawable.pose_ready
            Page.ACCESS -> R.drawable.pose_setup
            else -> R.drawable.pose_party
        }, if (small) 126 else 202)
        gap(20, .6f)
        when (page) {
            Page.WELCOME -> {
                title("Give your thumbs\nthe day off.")
                copy("Keep your keyboard. Tap Kip to speak and tap again to finish. Your words appear as you talk, even offline.")
            }
            Page.PRIVACY -> {
                title("Your voice stays here.")
                copy("English and Hindi speech are processed on your phone. Thumbnapp doesn’t save recordings or keep a typing history. Once inserted, text is handled by the receiving app.")
            }
            Page.LANGUAGE -> {
                title(if (model.ready) "English and Hindi are ready." else if (model.failed) "Speech packs couldn’t load." else "Checking speech packs…")
                copy(if (model.failed) "Reinstall the app to restore the offline speech packs." else "English and Hindi speech packs come with the app. Language is detected automatically. No download, account or internet connection needed.")
            }
            Page.MIC -> {
                title(if (!granted(mic)) "Allow the microphone" else "Show when Kip is listening", 32)
                copy(if (!granted(mic)) "Tap Kip to start recording. Tap Kip again to finish. Your speech stays on this device."
                    else "Kip needs notifications to show when the microphone is active. You can also end a recording from the notification.")
            }
            Page.ACCESS -> {
                title("Show Kip while typing", 31)
                copy("Accessibility access can expose screen content. Thumbnapp checks the focused field and keyboard position across apps. It reads the draft during dictation to verify each edit. It won’t send messages or save your draft.")
                gap(10)
                copy("In Accessibility, open Installed apps, select Thumbnapp · Kip and turn it on.")
            }
            else -> {
                title(if (mutedMic) "Microphone muted" else "Kip is ready.")
                copy(if (mutedMic) "Turn on microphone access in Android Quick Settings, then return here to practice."
                    else "Open a text field and tap Kip above your keyboard. Speak naturally, then tap Kip again to finish. Kip never sends your draft.")
            }
        }
        gap(22, 1f)
        when (page) {
            Page.WELCOME -> action("Get started") { go(Page.PRIVACY) }
            Page.PRIVACY -> action("Continue") { go(Page.LANGUAGE) }
            Page.LANGUAGE -> action(if (model.ready) "Use English + Hindi" else if (model.failed) "Packs unavailable" else "Checking packs…") { advance() }.apply {
                isEnabled = model.ready
                alpha = if (isEnabled) 1f else .45f
            }
            Page.MIC -> permissionButton()
            Page.ACCESS -> {
                val check = CheckBox(this).apply {
                    text = "I agree to this use of accessibility access."
                    typeface = body
                    textSize = 15f
                    minHeight = dp(54)
                    setTextColor(ink)
                    buttonTintList = ColorStateList.valueOf(ink)
                }
                add(check)
                gap(8)
                add(label("Next: Tap Installed apps → Thumbnapp → Turn on.", 14).apply { setTextColor(muted) })
                gap(10)
                val open = action("Open accessibility settings") {
                    openSettings(accessibilitySettingsIntent())
                }.apply { isEnabled = false; alpha = .45f }
                check.setOnCheckedChangeListener { _, value -> open.isEnabled = value; open.alpha = if (value) 1f else .45f }
            }
            else -> action(if (mutedMic) "Open privacy settings" else "Try dictation") { tryPractice() }
        }
        gap(4)
        action(if (page == Page.READY) "Go to Home" else "Not now", false) { go(Page.HOME) }
    }

    private fun accessibilitySettingsIntent() = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
        val component = android.content.ComponentName(this@MainActivity, KipService::class.java).flattenToString()
        putExtra(":settings:fragment_args_key", component)
        putExtra(":settings:show_fragment_args", Bundle().apply { putString(":settings:fragment_args_key", component) })
    }

    private fun tryPractice() {
        when {
            missing() != null -> advance()
            mutedMic -> openSettings(Intent(Settings.ACTION_PRIVACY_SETTINGS))
            else -> go(Page.PRACTICE)
        }
    }

    private fun openSettings(intent: Intent) {
        try {
            startActivity(intent)
        } catch (_: android.content.ActivityNotFoundException) {
            Toast.makeText(this, "Open Android Settings manually to change this permission.", Toast.LENGTH_LONG).show()
        } catch (_: SecurityException) {
            Toast.makeText(this, "This device restricts access to that setting.", Toast.LENGTH_LONG).show()
        }
    }

    private fun permissionButton() {
        val name = if (!granted(mic)) mic else notify
        val blocked = granted(name) || (prefs.getBoolean(name, false) && !shouldShowRequestPermissionRationale(name))
        val channelBlocked = name == notify && notifications.areNotificationsEnabled() &&
            notifications.getNotificationChannel("kip_live")?.importance == NotificationManager.IMPORTANCE_NONE
        if (blocked) {
            copy(when {
                name == mic -> "In App info, open Permissions, choose Microphone and allow access while using the app."
                channelBlocked -> "Turn on the Live microphone notification category, then return here."
                else -> "Turn on notifications for Thumbnapp, then return here."
            })
            gap(14)
        }
        action(when {
            blocked && name == notify -> "Open notification settings"
            blocked -> "Open app settings"
            name == mic -> "Allow microphone"
            else -> "Allow notifications"
        }) {
            if (blocked) {
                val intent = if (channelBlocked) Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                    .putExtra(Settings.EXTRA_CHANNEL_ID, "kip_live")
                else if (name == notify) Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                else Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
                openSettings(intent)
            } else {
                prefs.edit().putBoolean(name, true).apply()
                requestPermissions(arrayOf(name), 8)
            }
        }
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, permissions, results)
        if (code == 8 && page == Page.MIC) {
            if (results.firstOrNull() == PackageManager.PERMISSION_GRANTED) advance() else go(Page.MIC)
        }
    }

    private fun home() {
        val step = missing()
        gap(12, 1f)
        pose(when {
            step == Page.LANGUAGE && !model.failed -> R.drawable.pose_thinking
            step != null || mutedMic -> R.drawable.pose_confused
            else -> R.drawable.pose_sleep
        }, 174)
        gap(14, .5f)
        title(when {
            step == Page.LANGUAGE && !model.failed -> "Checking speech packs…"
            step != null -> "Finish setup"
            mutedMic -> "Microphone muted"
            else -> "Thumbs off duty."
        }, 35)
        copy(when (step) {
            Page.MIC -> if (!granted(mic)) "Allow microphone access to dictate with Kip." else "Allow notifications so Kip can show when the microphone is active."
            Page.ACCESS -> "Connect Kip in Accessibility to show the floating button."
            Page.LANGUAGE -> if (model.failed) "The offline speech packs need repair." else "Preparing English and Hindi recognition on this device."
            else -> if (mutedMic) "Turn on microphone access in Quick Settings." else "In any app, tap Kip above your keyboard to speak. Tap again to finish. Kip stays hidden in password and private fields."
        })
        gap(24)
        row("Offline language", "English + Hindi · Auto") { go(Page.ENGLISH) }
        row("Privacy") { go(Page.DATA) }
        gap(20, 1f)
        val preparing = step == Page.LANGUAGE && !model.failed
        action(when {
            preparing -> "Preparing English + Hindi…"
            step == null && mutedMic -> "Open privacy settings"
            step == null -> "Practice dictation"
            else -> "Continue setup"
        }) {
            tryPractice()
        }.apply {
            isEnabled = !preparing
            if (!isEnabled) alpha = .45f
        }
    }

    private fun settings() {
        gap(20)
        title("Settings")
        gap(10)
        toggle("Place Kip on the left", "left")
        toggle("Show practice hint", "hint", true)
        toggle("Reduce motion", "still")
        toggle("Insert confirmed text", "sentences", true)
        add(label("Wait for Kip to confirm each phrase. Turn off to insert words sooner, before corrections are complete.", 14))
        gap(12)
        toggle("Show live preview", "preview", true)
        add(label("With confirmed text on, see words as you speak. The preview may change before insertion.", 14))
        gap(12)
        if (getSystemService(AudioManager::class.java)
                .getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED).toBoolean()) {
            toggle("Raw microphone", "rawMic")
            add(label("Request unprocessed audio from this device. Try this if words sound clipped.", 14))
            gap(12)
        }
        row("Personal vocabulary") { vocabularyDialog() }
        row("Offline language", "English + Hindi · Auto") { go(Page.ENGLISH) }
        row("Privacy & licenses") { go(Page.DATA) }
        row("Review setup") { fromSettings = false; go(Page.WELCOME) }
        gap(22, 1f)
        action("Done") { go(Page.HOME) }
    }

    private fun vocabularyDialog() {
        val field = EditText(this).apply {
            hint = "Swapnil\nThumbnapp"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions = android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
            isSaveEnabled = false
            filters = arrayOf(android.text.InputFilter.LengthFilter(1024))
            minLines = 3
            maxLines = 6
            setText(prefs.getString("vocabulary", ""))
        }
        AlertDialog.Builder(this).setTitle("Personal vocabulary")
            .setMessage("Add uncommon names or terms, one per line. Saved on this device only. Up to 1,024 characters. Clear the list to remove all hints.")
            .setView(field).setNegativeButton("Cancel", null)
            .setPositiveButton("Save") { _, _ ->
                val words = field.text.toString().replace("\u0000", "").trim()
                prefs.edit().putString("vocabulary", words.ifEmpty { null }).apply()
            }.show()
    }

    private fun details() {
        gap(20)
        when (page) {
            Page.DATA -> {
                pose(R.drawable.pose_privacy, 128)
                gap(18)
                title("Privacy")
                copy("Your voice is processed offline with TinyASR. Recording begins when you tap Kip. Audio is cleared as it’s processed. Thumbnapp keeps no transcripts.")
                gap(16)
                copy("Live preview shows tentative words on screen while you dictate. You can turn it off in Settings. Personal vocabulary stays on this device until you clear it.")
                gap(16)
                copy("Accessibility lets Kip check the focused field, keyboard position and draft across apps. Inserted text belongs to the receiving app, which may sync it.")
                gap(16)
                copy("To disable Kip, open Accessibility, then Installed apps and turn off Thumbnapp · Kip.")
                gap(18)
                row("Accessibility settings") { openSettings(accessibilitySettingsIntent()) }
                row("App permissions") { openSettings(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) }
                row("Open-source licenses") { go(Page.LICENSES) }
            }
            Page.ENGLISH -> {
                gap(20, 1f)
                pose(if (model.ready) R.drawable.pose_happy else R.drawable.pose_reading)
                gap(24)
                title("Offline language")
                copy("English and Hindi are included with Thumbnapp. Speech recognition runs entirely on this device, with automatic language detection.")
                gap(22)
                divider()
                gap(20)
                copy(if (model.ready) "English + Hindi  ·  Ready offline" else if (model.failed) "Speech packs  ·  Couldn’t load" else "Speech packs  ·  Checking…")
                gap(20, 1f)
                action("Done", click = ::back)
            }
            else -> {
                title("Licenses")
                assets.list("").orEmpty().filter { it.endsWith(".txt") }.forEach { file ->
                    row(file.substringBeforeLast('-')) {
                        AlertDialog.Builder(this).setTitle(file.substringBeforeLast('-'))
                            .setMessage(assets.open(file).bufferedReader().use { it.readText() })
                            .setPositiveButton("Close", null).show()
                    }
                }
            }
        }
    }

    private fun practice() {
        gap(16)
        val header = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        header.addView(label("Try it with Kip", 29, true).apply {
            isAccessibilityHeading = true
        }, LinearLayout.LayoutParams(0, -2, 1f))
        val status = label("Waiting", 13, true).apply {
            gravity = Gravity.CENTER
            setPadding(dp(11), dp(6), dp(11), dp(6))
            background = rounded(if (dark) 0xff503542.toInt() else 0xfff5e8ed.toInt())
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        if (!compactText) header.addView(status)
        add(header)
        if (compactText) {
            gap(8)
            add(status, -2)
        }
        gap(12)
        val source = label("", 14).apply { visibility = View.GONE }
        add(source)
        val prompt = "Give my thumbs the day off."
        val withHint = prefs.getBoolean("hint", true)
        var previous: KipButton.State? = null
        val updateStatus: (KipButton.State?) -> Unit = { state ->
            val micName = AppState.practiceMic.takeIf { state == KipButton.State.LIVE }
            source.text = micName
            source.visibility = if (micName == null) View.GONE else View.VISIBLE
            if (mutedMic) {
                previous = state
                status.text = "Mic muted"
                status.setTextColor(plum)
                status.background = rounded(butter)
            } else {
                previous = state
                val active = state == KipButton.State.LIVE
                status.text = when (state) {
                    KipButton.State.STARTING -> "Starting"
                    KipButton.State.LIVE -> "Listening"
                    KipButton.State.FINISHING -> "Finishing"
                    KipButton.State.IDLE -> "Ready"
                    null -> "Waiting"
                }
                status.setTextColor(if (state == null) ink else plum)
                status.background = rounded(when {
                    active -> butter
                    state != null -> 0xffc4eedb.toInt()
                    dark -> 0xff503542.toInt()
                    else -> 0xfff5e8ed.toInt()
                })
            }
        }
        if (withHint) {
            copy("Tap Kip and say “$prompt” Tap Kip again to finish.")
            gap(14)
        }
        val field = EditText(this).apply {
            isSaveEnabled = false
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            privateImeOptions = "thumbnapp.practice"
            background = rounded(0xfffff1cb.toInt(), 20)
            gravity = Gravity.TOP
            hint = "Your draft will appear here…"
            setHintTextColor(0xff795969.toInt())
            setTextColor(plum)
            typeface = body
            textSize = 17f
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        draft = field
        fun focusedField() = field.takeIf {
            draft === it && it.isAttachedToWindow && it.hasWindowFocus() && it.isFocused
        }
        AppState.practiceField = ::focusedField
        AppState.practiceParagraphs = applyBreaks@{ start, original, formatted ->
            val active = focusedField() ?: return@applyBreaks
            val text = active.text
            if (BaseInputConnection.getComposingSpanStart(text) >= 0 ||
                BaseInputConnection.getComposingSpanEnd(text) >= 0 ||
                !canReflowPractice(text, active.selectionStart, active.selectionEnd, start, original, formatted)
            ) return@applyBreaks
            text.replace(start, start + original.length, formatted)
            active.setSelection(start + formatted.length)
        }
        val threeLines = field.lineHeight * 3 + field.paddingTop + field.paddingBottom
        add(field, -1, maxOf(dp(126), threeLines))
        gap(12)
        val result = label("This draft clears when you leave.", 14)
        result.accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        val preview = label("", 16).apply {
            isSaveEnabled = false
            importantForContentCapture = View.IMPORTANT_FOR_CONTENT_CAPTURE_NO_EXCLUDE_DESCENDANTS
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
            visibility = View.INVISIBLE
            setTextColor(ink)
            ellipsize = TextUtils.TruncateAt.START
            maxLines = 1
        }
        add(FrameLayout(this).apply {
            addView(result, -1, -2)
            addView(preview, -1, -2)
        })
        var previewMs: Long? = null
        AppState.practicePreview = { open, tail ->
            val visible = (open.isNotEmpty() || tail.isNotEmpty()) && focusedField() != null
            val newlyVisible = visible && preview.visibility != View.VISIBLE
            preview.text = if (visible) previewText(open, tail,
                if (dark) 0xffc8a7b6.toInt() else 0xff856272.toInt()) else ""
            preview.visibility = if (visible) View.VISIBLE else View.INVISIBLE
            result.visibility = if (visible) View.INVISIBLE else View.VISIBLE
            if (newlyVisible) {
                if (previewMs == null) previewMs = android.os.SystemClock.elapsedRealtime() - AppState.practiceTappedAt
                preview.requestRectangleOnScreen(
                    android.graphics.Rect(0, 0, preview.width, preview.height + dp(74)), true)
            }
        }
        val mutedHint = label("Turn on microphone access in Quick Settings, then tap Kip to resume.", 14)
        add(mutedHint)
        refreshPractice = {
            mutedHint.visibility = if (mutedMic) View.VISIBLE else View.GONE
            updateStatus(previous)
        }
        refreshPractice?.invoke()
        var firstMs: Long? = null
        var checkPhrase = false
        fun normalized(text: String) = text.lowercase().replace(Regex("[^a-z]+"), " ").trim()
        AppState.practiceCommitted = { elapsed ->
            if (firstMs == null) {
                firstMs = elapsed
                result.text = "First text in %.2f s from tap".format(elapsed / 1000.0)
            }
        }
        AppState.practiceState = { state ->
            if (state != previous) {
                if (state == null || state == KipButton.State.IDLE) AppState.practicePreview?.invoke("", "")
                if (state == KipButton.State.STARTING || state == KipButton.State.LIVE &&
                    previous != KipButton.State.STARTING) {
                    firstMs = null
                    previewMs = null
                    checkPhrase = withHint && field.text.isEmpty()
                    result.text = "This draft clears when you leave."
                }
                if (state == KipButton.State.IDLE && previous == KipButton.State.FINISHING) {
                    val elapsed = firstMs
                    result.text = if (elapsed == null) "No words added. Tap Kip to try again." else {
                        val outcome = when {
                            !checkPhrase || field.length() >= 256 -> "Draft updated"
                            normalized(field.text.toString()) == normalized(prompt) -> "Phrase matched"
                            else -> "Different wording"
                        }
                        val firstPreview = previewMs?.let { "preview %.2f s · ".format(it / 1000.0) }.orEmpty()
                        "$outcome\nFrom tap · ${firstPreview}first insertion %.2f s".format(elapsed / 1000.0)
                    }
                }
                updateStatus(state)
            }
        }
        gap(22, 1f)
        action("Done") { go(Page.HOME) }
        field.post {
            if (draft === field) {
                field.requestFocus()
                getSystemService(InputMethodManager::class.java).showSoftInput(field, 0)
            }
        }
    }
}
