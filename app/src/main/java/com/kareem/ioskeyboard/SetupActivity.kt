package com.kareem.ioskeyboard

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast

/** Small setup screen: pick the look, then enable the keyboard in Android settings. */
class SetupActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences(IosImeService.PREFS, MODE_PRIVATE)
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(dp(22), dp(28), dp(22), dp(22))
        root.setBackgroundColor(Color.parseColor("#F2F2F7"))

        val title = TextView(this)
        title.text = "iOS Keyboard"
        title.textSize = 26f
        title.setTypeface(Typeface.create("sans-serif", Typeface.BOLD))
        title.setTextColor(Color.parseColor("#111114"))
        root.addView(title)

        val sub = TextView(this)
        sub.text = "كيبورد بشكل الآيفون: إنجليزي وعربي، فاتح وغامق، اقتراحات وتصحيح تلقائي."
        sub.textSize = 15f
        sub.setTextColor(Color.parseColor("#5A5A5E"))
        sub.setPadding(0, dp(6), 0, dp(18))
        root.addView(sub)

        val styleTitle = TextView(this)
        styleTitle.text = "المظهر / Look"
        styleTitle.textSize = 14f
        styleTitle.setTextColor(Color.parseColor("#5A5A5E"))
        styleTitle.setPadding(0, 0, 0, dp(8))
        root.addView(styleTitle)

        val group = RadioGroup(this)
        group.orientation = RadioGroup.VERTICAL
        val flat = RadioButton(this)
        flat.text = "Flat  -  كلاسيك آيفون / classic iOS keys"
        flat.id = 1
        val glass = RadioButton(this)
        glass.text = "Liquid Glass  -  شفاف بضباب / translucent glass"
        glass.id = 2
        group.addView(flat)
        group.addView(glass)
        val current = prefs.getString(IosImeService.KEY_STYLE, IosImeService.STYLE_FLAT)
        group.check(if (current == IosImeService.STYLE_GLASS) 2 else 1)
        group.setOnCheckedChangeListener { _, checkedId ->
            val style = if (checkedId == 2) IosImeService.STYLE_GLASS else IosImeService.STYLE_FLAT
            prefs.edit().putString(IosImeService.KEY_STYLE, style).apply()
            Toast.makeText(this, "تم الحفظ. ارجع للكيبورد.", Toast.LENGTH_SHORT).show()
        }
        root.addView(group)

        val auto = RadioButton(this)
        auto.text = "تصحيح تلقائي / autocorrect"
        auto.isChecked = prefs.getBoolean(IosImeService.KEY_AUTOCORRECT, true)
        auto.setOnCheckedChangeListener { _, checked ->
            prefs.edit().putBoolean(IosImeService.KEY_AUTOCORRECT, checked).apply()
        }
        root.addView(auto)

        val steps = TextView(this)
        steps.text = "1. Enable iOS Keyboard in Android settings.\n" +
            "2. Switch to it from any text field.\n\n" +
            "١. فعّل الكيبورد من إعدادات الأندرويد.\n" +
            "٢. بدّله من أي مكان بتكتب فيه."
        steps.textSize = 14f
        steps.setTextColor(Color.parseColor("#3A3A3C"))
        steps.setPadding(0, dp(18), 0, dp(12))
        root.addView(steps)

        val open = Button(this)
        open.text = "Open keyboard settings"
        open.setOnClickListener {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }
        root.addView(open, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        val pick = Button(this)
        pick.text = "Choose keyboard"
        pick.setOnClickListener {
            val imm = getSystemService(InputMethodManager::class.java)
            imm?.showInputMethodPicker()
        }
        root.addView(pick, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        val note = TextView(this)
        note.text = "Real background blur needs Android 12 or newer and an app that allows it. " +
            "Older versions show the frosted glass look without a live blur."
        note.textSize = 12f
        note.gravity = Gravity.START
        note.setTextColor(Color.parseColor("#8E8E93"))
        note.setPadding(0, dp(14), 0, 0)
        root.addView(note)

        setContentView(root)
    }
}
