package com.kareem.ioskeyboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View

/** Lightweight offline emoji picker with category tabs. */
class EmojiPickerView(context: Context) : View(context) {
    var onEmoji: ((String) -> Unit)? = null
    var onBackspace: (() -> Unit)? = null
    var theme: Theme? = null

    private val categories = listOf(
        listOf("😀","😃","😄","😁","😆","😅","😂","🤣","🥲","😊","😍","🥰","😘","😎","🤩","🥳","😭","😡","🤔","🙄","😴","🤗","😇","🥹","😋","😜","🤪","😏","😌","😔","😱","🤯","😬","🫡","🤫","🤭","🫠","🤐","😷","🤒","🤕","🤮","🥵","🥶","😵","🤠","💀","👻"),
        listOf("👋","🤚","🖐️","✋","🖖","👌","🤌","🤏","✌️","🤞","🫰","🤟","🤘","🤙","👈","👉","👆","👇","☝️","👍","👎","✊","👊","🤛","🤜","👏","🙌","🫶","🙏","💪","🦾","🫵","👀","🧠","👶","🧑","👨","👩","🧔","👴","👵","🙋","🤦","🤷"),
        listOf("❤️","🧡","💛","💚","💙","💜","🖤","🤍","🤎","💔","❣️","💕","💞","💓","💗","💖","💘","💝","💟","♥️","💌","💋","💍","💎","✨","⭐","🌟","🔥","💥","💯","💢","💫","🎉","🎊","🎈","🎁","🏆","🥇","⚽","🏀","🎮","🎵","🎧","📱"),
        listOf("🐶","🐱","🐭","🐹","🐰","🦊","🐻","🐼","🐨","🐯","🦁","🐮","🐷","🐸","🐵","🐔","🐧","🐦","🦄","🐝","🦋","🐢","🐬","🐳","🌸","🌹","🌻","🌈","☀️","🌙","⭐","☁️","🍎","🍓","🍉","🍕","🍔","🍟","🍩","🍫","☕","🧋","🚗","✈️")
    )
    private val tabs = listOf("☺", "♙", "♡", "☻")
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var category = 0
    private var downIndex = -1
    private var downTab = -1
    private val density get() = resources.displayMetrics.density
    private val tabHeight get() = 42f * density

    override fun onDraw(canvas: Canvas) {
        val t = theme
        canvas.drawColor(t?.kbBackground ?: 0xFFE5E5EA.toInt())
        paint.typeface = Typeface.DEFAULT
        paint.textAlign = Paint.Align.CENTER
        paint.color = t?.stripText ?: 0xFF222222.toInt()
        paint.textSize = 22f * density
        for (i in tabs.indices) {
            val cx = width * (i + 0.5f) / tabs.size
            canvas.drawText(tabs[i], cx, tabHeight * 0.68f, paint)
            if (i == category) {
                paint.color = 0xFF0A84FF.toInt()
                canvas.drawRoundRect(cx - 13*density, tabHeight - 3*density, cx + 13*density, tabHeight, 2*density, 2*density, paint)
                paint.color = t?.stripText ?: 0xFF222222.toInt()
            }
        }
        val cols = 8
        val cellW = width.toFloat() / cols
        val cellH = 46f * density
        val items = categories[category]
        paint.textSize = 27f * density
        for (i in items.indices) {
            val row = i / cols
            val col = i % cols
            val x = (col + 0.5f) * cellW
            val y = tabHeight + row * cellH + cellH * 0.68f
            canvas.drawText(items[i], x, y, paint)
        }
        paint.color = 0xFF0A84FF.toInt()
        paint.textSize = 13f * density
        canvas.drawText("⌫", width - 25f*density, height - 12f*density, paint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val cols = 8
        val cellW = width.toFloat() / cols
        val cellH = 46f * density
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (event.y < tabHeight) {
                    downTab = (event.x / (width.toFloat() / tabs.size)).toInt().coerceIn(0, tabs.lastIndex)
                    downIndex = -1
                } else if (event.y >= height - 38f*density && event.x > width - 65f*density) {
                    downIndex = -2
                    downTab = -1
                } else {
                    val row = ((event.y - tabHeight) / cellH).toInt()
                    val col = (event.x / cellW).toInt()
                    downIndex = row * cols + col
                    downTab = -1
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (downTab >= 0 && event.y < tabHeight) {
                    category = downTab
                    invalidate()
                } else if (downIndex == -2) {
                    onBackspace?.invoke()
                } else if (downIndex >= 0) {
                    categories[category].getOrNull(downIndex)?.let { onEmoji?.invoke(it) }
                }
                downIndex = -1
                downTab = -1
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                downIndex = -1
                downTab = -1
                return true
            }
        }
        return true
    }
}
