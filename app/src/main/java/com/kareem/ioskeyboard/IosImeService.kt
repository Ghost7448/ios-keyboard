package com.kareem.ioskeyboard

import android.content.SharedPreferences
import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.content.Intent
import android.content.res.Configuration
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.view.Gravity
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/**
 * The input method itself: owns the state (language, layer, shift, composing word),
 * talks to the editor through InputConnection and drives the views.
 */
class IosImeService : InputMethodService(), KeyboardView.Listener {

    private lateinit var store: LayoutStore
    private lateinit var predictor: Predictor
    private lateinit var prefs: SharedPreferences

    private var keyboard: KeyboardView? = null
    private var strip: SuggestionStrip? = null
    private var emojiPicker: EmojiPickerView? = null
    private var keyboardContainer: LinearLayout? = null

    private var lang = "en"
    private var layer = "letters"
    private var shift = false
    private var caps = false
    private var composing = ""
    private var suggestionsAllowed = true
    private var correctionAllowed = true

    override fun onCreate() {
        super.onCreate()
        store = LayoutStore(this)
        predictor = Predictor(this)
        predictor.load()
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        lang = prefs.getString(KEY_LANG, "en") ?: "en"
    }

    override fun onCreateInputView(): View {
        // A throw here makes Android fall back to the previous keyboard, which looks like
        // the app doing nothing. Show the failure instead of disappearing.
        return try {
            buildInputView()
        } catch (t: Throwable) {
            TextView(this).apply {
                text = "iOS Keyboard could not start: " + (t.message ?: t.javaClass.simpleName)
                setTextColor(Color.WHITE)
                setBackgroundColor(0xFF1C1C1E.toInt())
                textSize = 14f
                setPadding(24, 24, 24, 24)
            }
        }
    }

    private fun buildInputView(): View {
        val d = resources.displayMetrics.density
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, (3 * d).toInt(), 0, (2 * d).toInt())
        }

        // Compact iOS-style toolbar: emoji, clipboard, language, settings and appearance.
        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding((8*d).toInt(), 0, (8*d).toInt(), 0)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, (38*d).toInt()
            )
        }
        fun tool(label: String, description: String, action: () -> Unit) {
            val item = TextView(this).apply {
                text = label
                contentDescription = description
                textSize = 21f
                gravity = Gravity.CENTER
                setTextColor(if (isNight()) Color.WHITE else Color.rgb(55, 55, 60))
                background = GradientDrawable().apply {
                    setColor(if (isNight()) 0xFF343438.toInt() else 0xFFF0F0F4.toInt())
                    cornerRadius = 18*d
                }
                setOnClickListener { action() }
                isFocusable = true
            }
            toolbar.addView(item, LinearLayout.LayoutParams(0, (34*d).toInt(), 1f).apply {
                setMargins((3*d).toInt(), 0, (3*d).toInt(), 0)
            })
        }
        tool("😊", "Emoji", { toggleEmojiPicker() })
        tool("▤", "Paste from clipboard", { pasteClipboard() })
        tool("🌐", "Switch language", { onLanguage() })
        tool("⚙", "Keyboard settings", {
            startActivity(Intent(this, SetupActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        })
        tool("•••", "Switch keyboard appearance", { toggleStyle() })
        container.addView(toolbar)

        val s = SuggestionStrip(this)
        s.store = store
        s.hapticsEnabled = prefs.getBoolean(KEY_HAPTICS, true)
        s.keySoundsEnabled = prefs.getBoolean(KEY_KEY_SOUND, true)
        s.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            (store.metrics.stripHeight * d).toInt()
        )
        s.onPick = { word -> commitSuggestion(word) }

        val v = KeyboardView(this)
        v.store = store
        v.hapticsEnabled = prefs.getBoolean(KEY_HAPTICS, true)
        v.keySoundsEnabled = prefs.getBoolean(KEY_KEY_SOUND, true)
        v.listener = this
        v.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )

        val emoji = EmojiPickerView(this).apply {
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, (250*d).toInt()
            )
            onEmoji = { value ->
                currentInputConnection?.commitText(value, 1)
                showKeyboard()
            }
            onBackspace = { onBackspace() }
        }

        container.addView(s)
        container.addView(v)
        container.addView(emoji)

        strip = s
        keyboard = v
        emojiPicker = emoji
        keyboardContainer = container
        applyTheme()
        v.updateState(lang, layer, shift, caps)

        // Keep the keys above the navigation bar (3-button or gesture) instead of under it.
        val navSpacer = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0)
            setBackgroundColor(store.theme(style(), isNight()).kbBackground)
        }
        container.addView(navSpacer)
        container.setOnApplyWindowInsetsListener { _, insets ->
            val nav = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                insets.getInsets(
                    android.view.WindowInsets.Type.navigationBars() or
                        android.view.WindowInsets.Type.systemGestures()
                ).bottom
            } else {
                @Suppress("DEPRECATION")
                insets.systemWindowInsetBottom
            }
            if (navSpacer.layoutParams.height != nav) {
                navSpacer.layoutParams = navSpacer.layoutParams.apply { height = nav }
                navSpacer.setBackgroundColor(store.theme(style(), isNight()).kbBackground)
            }
            insets
        }
        container.requestApplyInsets()
        return container
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        configureEditor(info)
        composing = ""
        val inputClass = info?.inputType?.and(InputType.TYPE_MASK_CLASS) ?: InputType.TYPE_CLASS_TEXT
        layer = when (inputClass) {
            InputType.TYPE_CLASS_NUMBER -> "numbers"
            InputType.TYPE_CLASS_PHONE -> "phone"
            else -> "letters"
        }
        caps = false
        shift = autoShift()
        showKeyboard()
        keyboard?.returnLabel = actionLabel(info)
        val haptics = prefs.getBoolean(KEY_HAPTICS, true)
        keyboard?.hapticsEnabled = haptics
        keyboard?.keySoundsEnabled = prefs.getBoolean(KEY_KEY_SOUND, true)
        strip?.hapticsEnabled = haptics
        strip?.keySoundsEnabled = prefs.getBoolean(KEY_KEY_SOUND, true)
        keyboard?.updateState(lang, layer, shift, caps)
        applyTheme()
        updateSuggestions()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        applyTheme()
        applyWindowBlur()
    }

    override fun onWindowShown() {
        super.onWindowShown()
        applyWindowBlur()
    }

    private fun isNight(): Boolean =
        (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

    private fun style(): String = prefs.getString(KEY_STYLE, STYLE_FLAT) ?: STYLE_FLAT

    private fun applyTheme() {
        val t = store.theme(style(), isNight())
        keyboardContainer?.setBackgroundColor(t.kbBackground)
        strip?.theme = t
        strip?.invalidate()
        keyboard?.theme = t
        keyboard?.invalidate()
        emojiPicker?.theme = t
        emojiPicker?.invalidate()
    }

    /**
     * Real cross-window blur needs Android 12+ and an app behind that allows blur.
     * On older versions the translucent glass colours are the whole effect.
     */
    private fun applyWindowBlur() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val dialog = window ?: return
        val w = dialog.window ?: return
        val lp = w.attributes
        if (style() == STYLE_GLASS) {
            lp.blurBehindRadius = (28 * resources.displayMetrics.density).toInt()
            lp.flags = lp.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
        } else {
            lp.blurBehindRadius = 0
            lp.flags = lp.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
        }
        w.attributes = lp
    }

    // ---- keys ----

    override fun onChar(text: String) {
        val ic = currentInputConnection ?: return
        if (!suggestionsAllowed) {
            ic.commitText(text, 1)
            if (shift && !caps) {
                shift = false
                keyboard?.updateState(lang, layer, shift, caps)
            }
            return
        }
        val isLetter = text.codePoints().toArray().all { Character.isLetter(it) || Character.getType(it) == Character.NON_SPACING_MARK.toInt() }
        if (!isLetter) {
            if (composing.isNotEmpty()) {
                val fixed = autoCorrect(composing)
                if (fixed != composing) ic.commitText(fixed, 1) else ic.finishComposingText()
                if (fixed == composing) predictor.learn(composing)
                composing = ""
            }
            ic.commitText(text, 1)
            afterCommit()
            return
        }
        composing += text
        ic.setComposingText(composing, 1)
        if (shift && !caps) {
            shift = false
            keyboard?.updateState(lang, layer, shift, caps)
        }
        updateSuggestions()
    }

    override fun onBackspace() {
        val ic = currentInputConnection ?: return
        val selected = ic.getSelectedText(0)
        if (!selected.isNullOrEmpty()) {
            ic.commitText("", 1)
            composing = ""
            updateSuggestions()
            return
        }
        if (composing.isNotEmpty()) {
            composing = dropLastCodePoint(composing)
            ic.setComposingText(composing, 1)
            if (composing.isEmpty()) ic.finishComposingText()
            updateSuggestions()
        } else {
            // Delete a complete Unicode code point (including emoji), not half a surrogate pair.
            ic.deleteSurroundingTextInCodePoints(1, 0)
        }
    }

    override fun onDeleteWord() {
        val ic = currentInputConnection ?: return
        if (composing.isNotEmpty()) {
            composing = ""
            ic.setComposingText("", 1)
            ic.finishComposingText()
            updateSuggestions()
            return
        }
        val before = ic.getTextBeforeCursor(160, 0)?.toString() ?: return
        if (before.isEmpty()) return
        var count = 0
        var index = before.length
        while (index > 0) {
            val cp = before.codePointBefore(index)
            if (!Character.isWhitespace(cp)) break
            count++
            index -= Character.charCount(cp)
        }
        while (index > 0) {
            val cp = before.codePointBefore(index)
            if (Character.isWhitespace(cp)) break
            count++
            index -= Character.charCount(cp)
        }
        if (count == 0) count = 1
        ic.deleteSurroundingTextInCodePoints(count, 0)
        updateSuggestions()
    }

    override fun onSpace() {
        val ic = currentInputConnection ?: return
        if (composing.isNotEmpty()) {
            val fixed = autoCorrect(composing)
            if (fixed != composing) ic.setComposingText(fixed, 1)
            ic.commitText(" ", 1)
            if (fixed == composing) predictor.learn(composing)
            composing = ""
            afterCommit()
        } else {
            val before = ic.getTextBeforeCursor(1, 0)?.toString()
            if (correctionAllowed && before == " ") {
                ic.deleteSurroundingText(1, 0)
                ic.commitText(". ", 1)
            } else {
                ic.commitText(" ", 1)
            }
            afterCommit()
        }
    }

    override fun onReturn() {
        val ic = currentInputConnection ?: return
        if (composing.isNotEmpty()) {
            val fixed = autoCorrect(composing)
            ic.setComposingText(fixed, 1)
            ic.finishComposingText()
            if (fixed == composing) predictor.learn(composing)
            composing = ""
        }
        val info = currentInputEditorInfo
        val action = info?.imeOptions?.and(EditorInfo.IME_MASK_ACTION) ?: EditorInfo.IME_ACTION_NONE
        if (action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
            ic.performEditorAction(action)
        } else {
            ic.commitText("\n", 1)
        }
        afterCommit()
    }

    override fun onShift() {
        when {
            caps -> {
                caps = false
                shift = false
            }
            shift -> {
                caps = true
                shift = true
            }
            else -> shift = true
        }
        keyboard?.updateState(lang, layer, shift, caps)
    }

    override fun onLanguage() {
        lang = if (lang == "en") "ar" else "en"
        prefs.edit().putString(KEY_LANG, lang).apply()
        layer = "letters"
        composing = ""
        currentInputConnection?.finishComposingText()
        keyboard?.updateState(lang, layer, shift, caps)
        updateSuggestions()
    }

    override fun onLayer(label: String) {
        layer = when {
            label == "123" || label == "١٢٣" -> "numbers"
            label == "#+=" -> "symbols"
            else -> "letters"
        }
        keyboard?.updateState(lang, layer, shift, caps)
    }

    override fun onAltReplacement(alt: String) {
        val ic = currentInputConnection ?: return
        if (composing.isEmpty()) {
            ic.commitText(alt, 1)
            return
        }
        composing = dropLastCodePoint(composing) + alt
        // setComposingText replaces the active composing span; deleting surrounding text
        // here would remove a character before the word in many editors.
        ic.setComposingText(composing, 1)
        updateSuggestions()
    }

    // ---- helpers ----

    private fun actionLabel(info: EditorInfo?): String {
        val action = info?.imeOptions?.and(EditorInfo.IME_MASK_ACTION) ?: EditorInfo.IME_ACTION_NONE
        return when (action) {
            EditorInfo.IME_ACTION_GO -> "Go"
            EditorInfo.IME_ACTION_SEARCH -> "⌕"
            EditorInfo.IME_ACTION_SEND -> "Send"
            EditorInfo.IME_ACTION_NEXT -> "Next"
            EditorInfo.IME_ACTION_DONE -> "Done"
            EditorInfo.IME_ACTION_PREVIOUS -> "Previous"
            else -> "↵"
        }
    }

    private fun showKeyboard() {
        keyboard?.visibility = View.VISIBLE
        emojiPicker?.visibility = View.GONE
        strip?.visibility = View.VISIBLE
    }

    private fun toggleEmojiPicker() {
        val picker = emojiPicker ?: return
        val showing = picker.visibility == View.VISIBLE
        if (showing) showKeyboard() else {
            keyboard?.visibility = View.GONE
            strip?.visibility = View.GONE
            picker.visibility = View.VISIBLE
        }
    }

    private fun pasteClipboard() {
        val clipboard = getSystemService(CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        val clip = clipboard.primaryClip ?: return
        if (clip.itemCount == 0) return
        val value = clip.getItemAt(0).coerceToText(this)?.toString() ?: return
        val ic = currentInputConnection ?: return
        if (composing.isNotEmpty()) {
            ic.finishComposingText()
            composing = ""
        }
        ic.commitText(value, 1)
        updateSuggestions()
    }

    private fun toggleStyle() {
        val next = if (style() == STYLE_GLASS) STYLE_FLAT else STYLE_GLASS
        prefs.edit().putString(KEY_STYLE, next).apply()
        applyTheme()
        applyWindowBlur()
        Toast.makeText(this, if (next == STYLE_GLASS) "Liquid Glass" else "Classic iOS", Toast.LENGTH_SHORT).show()
    }

    private fun autoCorrect(word: String): String {
        if (!correctionAllowed || !prefs.getBoolean(KEY_AUTOCORRECT, true)) return word
        return predictor.correct(word, lang) ?: word
    }

    private fun configureEditor(info: EditorInfo?) {
        val type = info?.inputType ?: 0
        val inputClass = type and InputType.TYPE_MASK_CLASS
        val variation = type and InputType.TYPE_MASK_VARIATION
        val password = (inputClass == InputType.TYPE_CLASS_TEXT &&
            (variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
             variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
             variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD)) ||
            (inputClass == InputType.TYPE_CLASS_NUMBER &&
             variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD)

        // Never compose, suggest, learn, or autocorrect inside password / non-text fields.
        suggestionsAllowed = inputClass == InputType.TYPE_CLASS_TEXT && !password &&
            (type and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS) == 0
        val addressLike = variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
            variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS ||
            variation == InputType.TYPE_TEXT_VARIATION_URI
        correctionAllowed = suggestionsAllowed && !addressLike
    }

    private fun dropLastCodePoint(value: String): String {
        if (value.isEmpty()) return value
        return value.substring(0, value.offsetByCodePoints(value.length, -1))
    }

    private fun autoShift(): Boolean {
        val info = currentInputEditorInfo ?: return false
        val type = info.inputType
        if (type and InputType.TYPE_MASK_CLASS != InputType.TYPE_CLASS_TEXT) return false
        val flags = type
        if (flags and InputType.TYPE_TEXT_FLAG_CAP_SENTENCES == 0 &&
            flags and InputType.TYPE_TEXT_FLAG_CAP_WORDS == 0
        ) return false
        val before = currentInputConnection?.getTextBeforeCursor(3, 0)?.toString() ?: return true
        if (before.isEmpty()) return true
        val last = before.trimEnd().lastOrNull() ?: return true
        return last == '.' || last == '!' || last == '?' || last == '\n' || last == '،' || last == '؟'
    }

    private fun afterCommit() {
        composing = ""
        shift = autoShift()
        if (!caps) shift = shift else shift = true
        keyboard?.updateState(lang, layer, shift, caps)
        updateSuggestions()
    }

    private fun commitSuggestion(word: String) {
        val ic = currentInputConnection ?: return
        if (composing.isNotEmpty()) {
            ic.setComposingText(word, 1)
            ic.commitText(" ", 1)
            predictor.learn(word)
        } else {
            ic.commitText("$word ", 1)
        }
        afterCommit()
    }

    private fun updateSuggestions() {
        val s = strip ?: return
        if (!suggestionsAllowed || composing.isEmpty()) {
            s.setItems(emptyList())
            return
        }
        val list = ArrayList<String>(3)
        list.add(composing)
        for (w in predictor.suggest(composing, lang, 2)) list.add(w)
        s.setItems(list)
    }

    companion object {
        const val PREFS = "ios_keyboard"
        const val KEY_LANG = "lang"
        const val KEY_STYLE = "style"
        const val KEY_AUTOCORRECT = "autocorrect"
        const val KEY_HAPTICS = "haptics"
        const val KEY_KEY_SOUND = "key_sound"
        const val STYLE_FLAT = "flat"
        const val STYLE_GLASS = "glass"
    }
}
