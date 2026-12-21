package com.kareem.ioskeyboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.SoundEffectConstants
import android.view.View

/** The prediction bar above the keys. Up to three words, tapped to commit. */
class SuggestionStrip(context: Context) : View(context) {

    var onPick: ((String) -> Unit)? = null
    var theme: Theme? = null
    var store: LayoutStore? = null
    var hapticsEnabled: Boolean = true
    var keySoundsEnabled: Boolean = true

    private var items: List<String> = emptyList()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val divider = Paint(Paint.ANTI_ALIAS_FLAG)
    private var downIndex = -1

    fun setItems(list: List<String>) {
        if (list == items) return
        items = list
        invalidate()
    }

    fun currentItems(): List<String> = items

    override fun onDraw(canvas: Canvas) {
        val t = theme ?: return
        val m = store?.metrics ?: return
        val density = resources.displayMetrics.density
        canvas.drawColor(t.stripBackground)

        paint.color = t.stripText
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        paint.textSize = m.stripTextSize * resources.displayMetrics.scaledDensity

        val n = items.size
        if (n > 0) {
            val fm = paint.fontMetrics
            val baseline = height / 2f - (fm.ascent + fm.descent) / 2f
            for (i in 0 until n) {
                val cx = width * (i + 0.5f) / n
                canvas.drawText(items[i], cx, baseline, paint)
                if (i < n - 1) {
                    divider.color = if (t.isGlass) 0x33FFFFFF else 0x33000000
                    val x = width * (i + 1f) / n
                    canvas.drawRect(x, height * 0.28f, x + 1f, height * 0.72f, divider)
                }
            }
        }
        divider.color = if (t.isGlass) 0x22FFFFFF else 0x22000000
        canvas.drawRect(0f, height - density, width.toFloat(), height.toFloat(), divider)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (items.isEmpty()) return false
        val idx = (event.x / (width.toFloat() / items.size)).toInt().coerceIn(0, items.size - 1)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downIndex = idx
                return true
            }
            MotionEvent.ACTION_UP -> {
                val i = downIndex
                downIndex = -1
                if (i == idx && i >= 0 && i < items.size) {
                    if (hapticsEnabled) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    if (keySoundsEnabled) playSoundEffect(SoundEffectConstants.CLICK)
                    onPick?.invoke(items[i])
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                downIndex = -1
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}
