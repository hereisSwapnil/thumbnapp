package local.fixture

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.view.*
import android.widget.*

/** Separate process and UID. No shared state, clipboard or service calls. */
class MainActivity : Activity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val scale = resources.displayMetrics.density
        fun dp(n: Int) = (n * scale).toInt()
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(8))
            setBackgroundColor(Color.parseColor("#FFF6DC"))
        }
        body.addView(TextView(this).apply {
            text = "Kip Test Draft"
            textSize = 24f
            setTextColor(Color.parseColor("#41192F"))
        })
        fun field(label: String, variation: Int, name: String): EditText {
            val view = EditText(this).apply {
                id = View.generateViewId()
                hint = label
                inputType = InputType.TYPE_CLASS_TEXT or variation
                privateImeOptions = "local.thumbnapp.fixture.$name"
                importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
                isSaveEnabled = false
                setTextColor(Color.parseColor("#41192F"))
                maxLines = 3
            }
            body.addView(view)
            return view
        }
        val draft = field("Synthetic draft only", InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or
            InputType.TYPE_TEXT_FLAG_MULTI_LINE, "draft")
        field("Second field · stops Kip", 0, "other")
        field("Password test · leave empty", InputType.TYPE_TEXT_VARIATION_PASSWORD, "password")
        body.addView(Button(this).apply {
            text = "Select sample"
            isAllCaps = false
            setOnClickListener {
                draft.requestFocus()
                draft.setText("Before sample after")
                draft.setSelection(7, 13)
            }
        })
        // Leave an empty strip for the service window above a docked IME.
        val root = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#FFF6DC"))
            addView(body)
            setOnApplyWindowInsetsListener { _, insets ->
                val edges = insets.getInsets(WindowInsets.Type.systemBars() or
                    WindowInsets.Type.ime() or WindowInsets.Type.displayCutout())
                setPadding(edges.left, edges.top, edges.right, edges.bottom + dp(76))
                insets
            }
        }
        @Suppress("DEPRECATION")
        window.setDecorFitsSystemWindows(false)
        setContentView(root)
    }
}
