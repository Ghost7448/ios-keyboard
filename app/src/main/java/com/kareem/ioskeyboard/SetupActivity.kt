package com.kareem.ioskeyboard

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import android.text.InputType
import android.view.inputmethod.EditorInfo

/** iOS-inspired settings and setup screen for the keyboard. */
class SetupActivity : Activity() {

    private val prefs by lazy { getSharedPreferences(IosImeService.PREFS, MODE_PRIVATE) }
    private val ink = Color.rgb(24, 24, 28)
    private val muted = Color.rgb(112, 112, 118)
    private val accent = Color.rgb(0, 122, 255)

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density + 0.5f).toInt()

    private fun rounded(color: Int, radius: Int, stroke: Int = Color.TRANSPARENT): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
            if (stroke != Color.TRANSPARENT) setStroke(dp(1), stroke)
        }

    private fun text(value: String, size: Float, color: Int, bold: Boolean = false): TextView =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(Typeface.create("sans-serif", Typeface.BOLD))
        }

    private fun panel(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(15), dp(16), dp(15))
        background = rounded(Color.WHITE, 20)
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(14) }
    }

    private fun sectionTitle(value: String): TextView =
        text(value, 13f, muted, true).apply {
            setPadding(dp(3), dp(8), dp(3), dp(8))
        }

    private fun addToggle(
        parent: LinearLayout,
        title: String,
        subtitle: String,
        key: String,
        defaultValue: Boolean
    ) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, dp(8))
        }
        val labels = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        labels.addView(text(title, 15f, ink, true))
        labels.addView(text(subtitle, 12f, muted).apply {
            setPadding(0, dp(3), dp(8), 0)
        })
        row.addView(labels, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val toggle = Switch(this).apply {
            isChecked = prefs.getBoolean(key, defaultValue)
            setOnCheckedChangeListener { _, checked ->
                prefs.edit().putBoolean(key, checked).apply()
            }
        }
        row.addView(toggle)
        parent.addView(row)
    }

    private fun actionButton(label: String, onClick: () -> Unit): Button =
        Button(this).apply {
            text = label
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = rounded(accent, 14)
            setOnClickListener { onClick() }
            minHeight = dp(48)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = Color.rgb(242, 242, 247)
        window.navigationBarColor = Color.rgb(242, 242, 247)
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or
            View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(24), dp(18), dp(22))
            setBackgroundColor(Color.rgb(242, 242, 247))
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(content)
        }

        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(20), dp(24), dp(20), dp(24))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(28, 42, 76), Color.rgb(0, 122, 255), Color.rgb(102, 178, 255))
            ).apply { cornerRadius = dp(28).toFloat() }
        }
        val appGlyph = TextView(this).apply {
            text = "⌨"
            textSize = 42f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = rounded(0x33FFFFFF, 24, 0x66FFFFFF)
            setPadding(dp(18), dp(8), dp(18), dp(8))
        }
        hero.addView(appGlyph)
        hero.addView(text("iOS 26 Keyboard", 26f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, dp(4))
        })
        hero.addView(text("An iPhone-inspired keyboard for Android", 13f, 0xFFEAF3FF.toInt()).apply {
            gravity = Gravity.CENTER
        })
        hero.addView(text("iOS-INSPIRED  ·  VERSION 1.3", 10f, 0xFFD5E8FF.toInt(), true).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, 0)
        })
        content.addView(hero, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(12) })

        content.addView(sectionTitle("PREVIEW"))
        val preview = panel()
        preview.setPadding(dp(12), dp(14), dp(12), dp(14))
        val suggestion = text("the                 hello                 world", 13f, muted).apply {
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(12))
        }
        preview.addView(suggestion)
        listOf(
            "Q   W   E   R   T   Y   U   I   O   P",
            " A   S   D   F   G   H   J   K   L ",
            "⇧   Z   X   C   V   B   N   M   ⌫",
            "123        🌐          English          ↵"
        ).forEachIndexed { index, row ->
            preview.addView(text(row, if (index == 3) 12f else 15f, ink, index != 3).apply {
                gravity = Gravity.CENTER
                setPadding(dp(3), dp(9), dp(3), dp(9))
                background = rounded(
                    if (index == 3) Color.rgb(218, 220, 225) else Color.rgb(250, 250, 252),
                    9
                )
                val lp = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                )
                lp.bottomMargin = dp(6)
                layoutParams = lp
            })
        }
        content.addView(preview)

        content.addView(sectionTitle("KEYBOARD TEST"))
        val testPanel = panel()
        testPanel.addView(text("جرّب الكيبورد بنفسك", 17f, ink, true))
        testPanel.addView(text(
            "اكتب بالعربي والإنجليزي، جرّب صباعين مع بعض، الحذف المستمر، والإيموجي.",
            12f, muted
        ).apply { setPadding(0, dp(5), 0, dp(10)) })
        val testInput = EditText(this).apply {
            hint = "اكتب هنا لتجربة الكيبورد…"
            textSize = 16f
            setTextColor(ink)
            setHintTextColor(muted)
            gravity = Gravity.TOP or Gravity.START
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            imeOptions = EditorInfo.IME_ACTION_DONE
            minLines = 4
            maxLines = 7
            setPadding(dp(13), dp(12), dp(13), dp(12))
            background = rounded(Color.rgb(248, 248, 250), 14, Color.rgb(220, 220, 226))
        }
        testPanel.addView(testInput, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(132)
        ))
        val testActions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val focusTest = actionButton("اختبر الكيبورد") {
            testInput.requestFocus()
            val imm = getSystemService(InputMethodManager::class.java)
            imm?.showSoftInput(testInput, InputMethodManager.SHOW_IMPLICIT)
        }
        testActions.addView(focusTest, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val chooseKeyboard = actionButton("اختيار الكيبورد") {
            getSystemService(InputMethodManager::class.java)?.showInputMethodPicker()
        }.apply {
            setTextColor(accent)
            background = rounded(Color.rgb(232, 241, 255), 14)
        }
        testActions.addView(chooseKeyboard, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = dp(8)
        })
        testPanel.addView(testActions)
        val clearTest = TextView(this).apply {
            text = "مسح نص التجربة"
            textSize = 13f
            setTextColor(accent)
            gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, dp(2))
            setOnClickListener { testInput.text?.clear(); testInput.requestFocus() }
        }
        testPanel.addView(clearTest)
        content.addView(testPanel)

        content.addView(sectionTitle("APPEARANCE"))
        val appearance = panel()
        appearance.addView(text("Keyboard style", 16f, ink, true))
        appearance.addView(text(
            "Choose the classic iOS surface or the translucent Liquid Glass look.",
            12f, muted
        ).apply { setPadding(0, dp(4), 0, dp(8)) })
        val styles = RadioGroup(this).apply { orientation = RadioGroup.VERTICAL }
        val flat = RadioButton(this).apply {
            id = 101
            text = "Classic · iOS light / dark"
            setTextColor(ink)
        }
        val glass = RadioButton(this).apply {
            id = 102
            text = "Liquid Glass · translucent"
            setTextColor(ink)
        }
        styles.addView(flat)
        styles.addView(glass)
        styles.check(
            if (prefs.getString(IosImeService.KEY_STYLE, IosImeService.STYLE_FLAT) ==
                IosImeService.STYLE_GLASS) 102 else 101
        )
        styles.setOnCheckedChangeListener { _, checked ->
            val style = if (checked == 102) IosImeService.STYLE_GLASS else IosImeService.STYLE_FLAT
            prefs.edit().putString(IosImeService.KEY_STYLE, style).apply()
            Toast.makeText(this, "Style saved. Reopen the keyboard to apply it.", Toast.LENGTH_SHORT).show()
        }
        appearance.addView(styles)
        content.addView(appearance)

        content.addView(sectionTitle("TYPING"))
        val typing = panel()
        addToggle(
            typing, "Auto-correction", "Fix common typing mistakes using the offline dictionary.",
            IosImeService.KEY_AUTOCORRECT, true
        )
        val separator = View(this).apply {
            setBackgroundColor(Color.rgb(235, 235, 239))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1))
        }
        typing.addView(separator)
        addToggle(
            typing, "Key vibration", "A light haptic response when a key is pressed.",
            IosImeService.KEY_HAPTICS, true
        )
        val soundDivider = View(this).apply {
            setBackgroundColor(Color.rgb(235, 235, 239))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1))
        }
        typing.addView(soundDivider)
        addToggle(
            typing, "Keyboard click sound", "A short, soft click on every key press.",
            IosImeService.KEY_KEY_SOUND, true
        )
        content.addView(typing)

        content.addView(sectionTitle("SETUP"))
        val setup = panel()
        setup.addView(text(
            "Enable the keyboard in Android settings, then choose it from the keyboard switcher.",
            13f, muted
        ).apply { setPadding(0, 0, 0, dp(12)) })
        setup.addView(actionButton("Enable keyboard in Settings") {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        })
        setup.addView(actionButton("Switch to iOS Keyboard") {
            getSystemService(InputMethodManager::class.java)?.showInputMethodPicker()
        }.apply {
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
            lp.topMargin = dp(8)
            layoutParams = lp
        })
        content.addView(setup)

        content.addView(sectionTitle("PRIVACY"))
        val privacy = panel()
        privacy.addView(text("Your typing stays on your device.", 15f, ink, true))
        privacy.addView(text(
            "This keyboard does not need internet access. Password and other non-text fields " +
                "are excluded from suggestions and autocorrection.",
            12f, muted
        ).apply { setPadding(0, dp(5), 0, 0) })
        content.addView(privacy)

        content.addView(text(
            "iOS 26-inspired Keyboard · Built for Android",
            11f, muted
        ).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(10))
        })

        setContentView(scroll)
    }
}
