package com.kareem.ioskeyboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.SoundEffectConstants
import android.view.View

/**
 * Draws the whole keyboard: rounded keys, shadows, glyphs for shift/backspace/globe,
 * the iOS style key popup with alternates, and the flat or glass (Liquid Glass) look.
 */
class KeyboardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    interface Listener {
        fun onChar(text: String)
        fun onBackspace()
        fun onDeleteWord()
        fun onSpace()
        fun onReturn()
        fun onShift()
        fun onLanguage()
        fun onLayer(label: String)
        fun onAltReplacement(alt: String)
    }

    var listener: Listener? = null

    var store: LayoutStore? = null
        set(value) {
            field = value
            rebuild(width.toFloat())
        }

    var theme: Theme? = null
        set(value) {
            field = value
            invalidate()
        }

    var hapticsEnabled: Boolean = true
    var keySoundsEnabled: Boolean = true
    var returnLabel: String = "↵"
        set(value) { field = value; invalidate() }

    var lang = "en"
        private set
    var layer = "letters"
        private set
    var shiftOn = false
        private set
    var capsLock = false
        private set

    private val defs = ArrayList<List<KeyDef>>()
    private val rects = ArrayList<ArrayList<RectF>>()
    private var keyH = 0f
    private var lastWidth = 0

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val glyph = Path()
    private val tmp = RectF()

    private var pressedRow = -1
    private var pressedCol = -1
    private var popupActive = false
    private var popupAlts: List<String> = emptyList()
    private var popupIndex = 0
    private val popupRect = RectF()
    private val altRects = ArrayList<RectF>()
    private var backspaceTicking = false
    private var wordDeleteTriggered = false
    private val wordDeleteRunnable = Runnable {
        if (backspacePointers.isNotEmpty() && !wordDeleteTriggered) {
            wordDeleteTriggered = true
            listener?.onDeleteWord()
        }
    }
    private val pointerKeys = HashMap<Int, Pair<Int, Int>>()
    private val backspacePointers = HashSet<Int>()
    private var primaryPointerId = MotionEvent.INVALID_POINTER_ID

    private val handler = Handler(Looper.getMainLooper())

    private val repeatRunnable = object : Runnable {
        override fun run() {
            if (!backspaceTicking) return
            listener?.onBackspace()
            handler.postDelayed(this, 55L)
        }
    }

    private val longPressRunnable = object : Runnable {
        override fun run() {
            if (pressedRow < 0 || pressedCol < 0) return
            val key = defs.getOrNull(pressedRow)?.getOrNull(pressedCol) ?: return
            if (key.alts.isEmpty()) return
            popupActive = true
            popupIndex = 0
            if (hapticsEnabled) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            invalidate()
        }
    }

    private val density: Float get() = resources.displayMetrics.density
    private val scaled: Float get() = resources.displayMetrics.scaledDensity

    fun updateState(newLang: String, newLayer: String, shift: Boolean, caps: Boolean) {
        val layoutChanged = newLang != lang || newLayer != layer
        lang = newLang
        layer = newLayer
        shiftOn = shift
        capsLock = caps
        if (layoutChanged) rebuild(width.toFloat()) else invalidate()
    }

    fun rebuildNow() = rebuild(width.toFloat())

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        rebuild(w.toFloat())
    }

    private fun rebuild(w: Float) {
        val s = store ?: return
        val m = s.metrics
        defs.clear()
        rects.clear()
        defs.addAll(s.layout(lang, layer).rows)
        if (w <= 0f || defs.isEmpty()) return
        lastWidth = w.toInt()
        val d = density
        val side = m.sideMargin * d
        val gap = m.keyGapX * d

        // A row fills the width as: units * pitch - gap = w - 2 * side, so a key of
        // width w_i is (w_i * pitch - gap) wide. Height uses a fixed 10 key reference
        // row so English and Arabic keyboards are the same height.
        val refPitch = (w - 2 * side + gap) / 10f
        // iOS keys are wider than they are tall; keep a compact, consistent keyboard height.
        keyH = ((refPitch - gap) * m.keyAspect).coerceIn(32f * d, 46f * d)

        var y = m.topPad * d
        for (row in defs) {
            var units = 0f
            for (k in row) units += k.width
            val pitch = (w - 2 * side + gap) / units
            val rowRects = ArrayList<RectF>(row.size)
            var x = side
            for (k in row) {
                val kw = k.width * pitch - gap
                rowRects.add(RectF(x, y, x + kw, y + keyH))
                x += kw + gap
            }
            rects.add(rowRects)
            y += keyH + m.rowGapY * d
        }
        requestLayout()
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        if (w != lastWidth) rebuild(w.toFloat())
        val m = store?.metrics
        val rows = defs.size
        val h = if (m == null || rows == 0) 0 else
            ((m.topPad + m.bottomPad) * density + rows * keyH + (rows - 1) * m.rowGapY * density).toInt()
        setMeasuredDimension(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        val t = theme ?: return
        val m = store?.metrics ?: return
        canvas.drawColor(t.kbBackground)
        for (r in defs.indices) {
            val row = defs[r]
            val rowRects = rects.getOrNull(r) ?: continue
            for (c in row.indices) {
                val key = row[c]
                if (key.type == "spacer") continue
                val rect = rowRects.getOrNull(c) ?: continue
                drawKey(canvas, rect, key, r, c, t, m)
            }
        }
        if (popupActive && pressedRow >= 0) drawPopup(canvas, t, m)
    }

    private fun drawKey(canvas: Canvas, rect: RectF, key: KeyDef, r: Int, c: Int, t: Theme, m: Metrics) {
        val d = density
        val pressed = (r == pressedRow && c == pressedCol) || pointerKeys.values.any { it.first == r && it.second == c }
        val special = key.type != "char" && key.type != "space"
        val radius = (if (t.isGlass) m.keyRadiusGlass else m.keyRadius) * d
        val bg = if (special) t.specialKeyBackground else t.keyBackground
        val shadow = if (special) t.specialKeyShadow else t.keyShadow

        fill.shader = null
        if (Color.alpha(shadow) != 0) {
            tmp.set(rect)
            tmp.offset(0f, m.shadowOffset * d)
            fill.color = shadow
            canvas.drawRoundRect(tmp, radius, radius, fill)
        }

        fill.color = bg
        canvas.drawRoundRect(rect, radius, radius, fill)

        if (t.isGlass) {
            fill.shader = LinearGradient(
                rect.left, rect.top, rect.left, rect.bottom,
                t.glassTop, t.glassBottom, Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(rect, radius, radius, fill)
            fill.shader = null
            if (Color.alpha(t.keyBorder) != 0) {
                stroke.color = t.keyBorder
                stroke.strokeWidth = d
                canvas.drawRoundRect(rect, radius, radius, stroke)
            }
        }

        if (pressed) {
            fill.color = if (isDarkColor(bg)) 0x33FFFFFF else 0x1A000000
            canvas.drawRoundRect(rect, radius, radius, fill)
        }

        val label = when {
            key.type == "return" -> returnLabel
            shiftOn && key.isChar && !key.upper.isNullOrEmpty() -> key.upper!!
            else -> key.label
        }
        when (key.type) {
            "shift" -> drawShift(canvas, rect, t)
            "backspace" -> drawBackspace(canvas, rect, t)
            "lang" -> drawGlobe(canvas, rect, t)
            "space" -> {
                text.color = if (isDarkColor(t.kbBackground)) 0x99FFFFFF.toInt() else 0x99000000.toInt()
                text.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
                text.textSize = 10f * scaled
                drawCentered(canvas, if (lang == "ar") "العربية" else "English", rect.centerX(), rect.centerY())
            }
            "return", "layer" -> {
                text.color = t.specialKeyText
                text.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
                text.textSize = m.specialTextSize * scaled
                drawCentered(canvas, label, rect.centerX(), rect.centerY())
            }
            else -> {
                text.color = t.keyText
                text.typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
                text.textSize = m.keyTextSize * scaled
                drawCentered(canvas, label, rect.centerX(), rect.centerY())
            }
        }
    }

    private fun drawShift(canvas: Canvas, rect: RectF, t: Theme) {
        val cx = rect.centerX()
        val cy = rect.centerY()
        val s = keyH * 0.20f
        glyph.reset()
        glyph.moveTo(cx, cy - s * 1.15f)
        glyph.lineTo(cx + s, cy)
        glyph.lineTo(cx + s * 0.40f, cy)
        glyph.lineTo(cx + s * 0.40f, cy + s)
        glyph.lineTo(cx - s * 0.40f, cy + s)
        glyph.lineTo(cx - s * 0.40f, cy)
        glyph.lineTo(cx - s, cy)
        glyph.close()
        fill.shader = null
        if (shiftOn || capsLock) {
            fill.color = t.specialKeyText
            canvas.drawPath(glyph, fill)
        } else {
            stroke.color = t.specialKeyText
            stroke.strokeWidth = density * 1.6f
            canvas.drawPath(glyph, stroke)
        }
        if (capsLock) {
            fill.color = t.specialKeyText
            canvas.drawRect(cx - s * 0.45f, cy + s * 1.25f, cx + s * 0.45f, cy + s * 1.45f, fill)
        }
    }

    private fun drawBackspace(canvas: Canvas, rect: RectF, t: Theme) {
        val inset = rect.width() * 0.20f
        val top = rect.top + keyH * 0.26f
        val bottom = rect.bottom - keyH * 0.26f
        val right = rect.right - inset
        val left = rect.left + inset * 0.85f
        val midY = rect.centerY()
        val notch = (bottom - top) * 0.55f
        glyph.reset()
        glyph.moveTo(left, midY)
        glyph.lineTo(left + notch, top)
        glyph.lineTo(right, top)
        glyph.lineTo(right, bottom)
        glyph.lineTo(left + notch, bottom)
        glyph.close()
        fill.shader = null
        stroke.color = t.specialKeyText
        stroke.strokeWidth = density * 1.5f
        canvas.drawPath(glyph, stroke)
        val cx = (left + notch + right) / 2f
        val xr = (right - left) * 0.14f
        canvas.drawLine(cx - xr, midY - xr, cx + xr, midY + xr, stroke)
        canvas.drawLine(cx + xr, midY - xr, cx - xr, midY + xr, stroke)
    }

    private fun drawGlobe(canvas: Canvas, rect: RectF, t: Theme) {
        val cx = rect.centerX()
        val cy = rect.centerY()
        val r = keyH * 0.20f
        stroke.color = t.specialKeyText
        stroke.strokeWidth = density * 1.5f
        canvas.drawCircle(cx, cy, r, stroke)
        canvas.drawLine(cx - r, cy, cx + r, cy, stroke)
        tmp.set(cx - r * 0.45f, cy - r, cx + r * 0.45f, cy + r)
        canvas.drawOval(tmp, stroke)
    }

    private fun drawPopup(canvas: Canvas, t: Theme, m: Metrics) {
        val rowRects = rects.getOrNull(pressedRow) ?: return
        val rect = rowRects.getOrNull(pressedCol) ?: return
        val key = defs.getOrNull(pressedRow)?.getOrNull(pressedCol) ?: return
        val d = density

        val pw = rect.width() * 1.35f
        val ph = keyH * 1.10f
        val left = (rect.centerX() - pw / 2f).coerceIn(0f, (width - pw).coerceAtLeast(0f))
        // The top row has no room above it inside this view, so its popup opens downwards.
        val opensUp = rect.top - ph - 3 * d >= 0f
        val top = if (opensUp) rect.top - ph - 3 * d else rect.bottom + 3 * d
        popupRect.set(left, top, left + pw, top + ph)
        val radius = 8f * d

        fill.shader = null
        fill.color = 0x40000000
        tmp.set(popupRect)
        tmp.offset(0f, 3 * d)
        canvas.drawRoundRect(tmp, radius, radius, fill)
        fill.color = t.popupBackground
        canvas.drawRoundRect(popupRect, radius, radius, fill)
        stroke.color = if (t.isGlass) t.keyBorder else 0x33000000
        stroke.strokeWidth = d
        canvas.drawRoundRect(popupRect, radius, radius, stroke)

        val base = if (shiftOn && !key.upper.isNullOrEmpty()) key.upper!! else key.label
        val shown = if (popupIndex == 0) base else popupAlts[popupIndex - 1]
        text.color = t.popupText
        text.typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        text.textSize = m.keyTextSize * 1.5f * scaled
        drawCentered(canvas, shown, popupRect.centerX(), popupRect.centerY())

        altRects.clear()
        if (popupAlts.isEmpty()) return
        val n = popupAlts.size + 1
        val aw = rect.width() * 0.95f
        val totalW = aw * n
        var ax = (rect.centerX() - totalW / 2f).coerceIn(2 * d, (width - totalW - 2 * d).coerceAtLeast(2 * d))
        val ah = keyH * 0.80f
        val ay = if (opensUp) popupRect.top - ah - 3 * d else popupRect.bottom + 3 * d
        for (i in 0 until n) {
            val rr = RectF(ax, ay, ax + aw, ay + ah)
            altRects.add(rr)
            fill.color = if (i == popupIndex) t.popupBackground else withAlpha(t.popupBackground, 0xCC)
            canvas.drawRoundRect(rr, 6 * d, 6 * d, fill)
            stroke.color = if (t.isGlass) t.keyBorder else 0x22000000
            stroke.strokeWidth = d
            canvas.drawRoundRect(rr, 6 * d, 6 * d, stroke)
            text.color = t.popupText
            text.textSize = m.keyTextSize * 0.95f * scaled
            val s = if (i == 0) base else popupAlts[i - 1]
            drawCentered(canvas, s, rr.centerX(), rr.centerY())
            ax += aw
        }
    }

    /**
     * Places the baseline at a fixed fraction of the text size below the key centre.
     * Font metrics are not used because the Arabic fallback font reports a very tall
     * ascent, which would push Arabic letters far below the middle of the key.
     */
    private fun drawCentered(canvas: Canvas, s: String, cx: Float, cy: Float) {
        if (s.isEmpty()) return
        val arabic = s.any { it.code in 0x0600..0x06FF }
        val factor = if (arabic) 0.12f else 0.34f
        canvas.drawText(s, cx, cy + text.textSize * factor, text)
    }

    private fun withAlpha(color: Int, alpha: Int): Int = (color and 0x00FFFFFF) or (alpha shl 24)

    private fun isDarkColor(c: Int): Boolean =
        0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c) < 140f

    private fun hitTest(x: Float, y: Float): Pair<Int, Int>? {
        for (r in rects.indices) {
            val row = rects[r]
            for (c in row.indices) {
                if (row[c].contains(x, y)) return Pair(r, c)
            }
        }
        return null
    }

    private fun startBackspaceRepeat() {
        backspaceTicking = true
        wordDeleteTriggered = false
        handler.removeCallbacks(repeatRunnable)
        handler.removeCallbacks(wordDeleteRunnable)
        handler.postDelayed(repeatRunnable, 420L)
        handler.postDelayed(wordDeleteRunnable, 850L)
    }

    private fun stopBackspaceRepeat() {
        backspaceTicking = false
        handler.removeCallbacks(repeatRunnable)
        handler.removeCallbacks(wordDeleteRunnable)
    }

    private fun dispatchKey(key: KeyDef) {
        when (key.type) {
            "char" -> listener?.onChar(if (shiftOn && !key.upper.isNullOrEmpty()) key.upper!! else key.label)
            "space" -> listener?.onSpace()
            "return" -> listener?.onReturn()
            "shift" -> listener?.onShift()
            "lang" -> listener?.onLanguage()
            "layer" -> listener?.onLayer(key.label)
        }
    }

    private fun pointerDown(event: MotionEvent, index: Int) {
        val id = event.getPointerId(index)
        val hit = hitTest(event.getX(index), event.getY(index)) ?: return
        pointerKeys[id] = hit
        val key = defs[hit.first][hit.second]
        if (hapticsEnabled) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        if (keySoundsEnabled && key.type != "spacer") playSoundEffect(SoundEffectConstants.CLICK)

        if (primaryPointerId == MotionEvent.INVALID_POINTER_ID) {
            primaryPointerId = id
            pressedRow = hit.first
            pressedCol = hit.second
            popupActive = false
            popupIndex = 0
            popupAlts = key.alts
            if (key.alts.isNotEmpty()) handler.postDelayed(longPressRunnable, 380L)
        }

        if (key.type == "backspace") {
            backspacePointers.add(id)
            listener?.onBackspace()
            startBackspaceRepeat()
        }
        invalidate()
    }

    private fun pointerUp(event: MotionEvent, index: Int) {
        val id = event.getPointerId(index)
        val original = pointerKeys.remove(id)
        val x = event.getX(index)
        val y = event.getY(index)
        val hit = hitTest(x, y)
        val sameKey = original != null && hit != null && original.first == hit.first && original.second == hit.second
        val isPrimary = id == primaryPointerId

        if (backspacePointers.remove(id) && backspacePointers.isEmpty()) stopBackspaceRepeat()

        if (isPrimary) {
            handler.removeCallbacks(longPressRunnable)
            if (popupActive) {
                for (i in altRects.indices) if (altRects[i].contains(x, y)) popupIndex = i
                if (popupIndex in 1..popupAlts.size) {
                    listener?.onAltReplacement(popupAlts[popupIndex - 1])
                } else {
                    val base = original?.let { defs.getOrNull(it.first)?.getOrNull(it.second) }
                    if (base?.isChar == true) dispatchKey(base)
                }
            } else if (sameKey) {
                val key = original?.let { defs.getOrNull(it.first)?.getOrNull(it.second) }
                if (key != null && key.type != "backspace") dispatchKey(key)
            }
            pressedRow = -1
            pressedCol = -1
            popupActive = false
            popupIndex = 0
            primaryPointerId = MotionEvent.INVALID_POINTER_ID
            val next = pointerKeys.entries.firstOrNull()
            if (next != null) {
                primaryPointerId = next.key
                pressedRow = next.value.first
                pressedCol = next.value.second
            }
        } else if (sameKey && original != null) {
            val key = defs.getOrNull(original.first)?.getOrNull(original.second)
            if (key != null && key.type != "backspace") dispatchKey(key)
        }

        invalidate()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pointerDown(event, 0)
                return true
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                pointerDown(event, event.actionIndex)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val primaryIndex = if (primaryPointerId != MotionEvent.INVALID_POINTER_ID)
                    event.findPointerIndex(primaryPointerId) else -1
                if (primaryIndex >= 0 && popupActive) {
                    for (i in altRects.indices) {
                        if (altRects[i].contains(event.getX(primaryIndex), event.getY(primaryIndex))) {
                            if (popupIndex != i) {
                                popupIndex = i
                                if (hapticsEnabled) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                invalidate()
                            }
                            break
                        }
                    }
                } else if (primaryIndex >= 0) {
                    val id = primaryPointerId
                    val original = pointerKeys[id]
                    val hit = hitTest(event.getX(primaryIndex), event.getY(primaryIndex))
                    if (original != null && (hit == null || hit.first != original.first || hit.second != original.second)) {
                        if (id == primaryPointerId) handler.removeCallbacks(longPressRunnable)
                        if (backspacePointers.remove(id) && backspacePointers.isEmpty()) stopBackspaceRepeat()
                    }
                }

                // A held backspace finger must stay on its original key to keep repeating.
                val iterator = backspacePointers.iterator()
                while (iterator.hasNext()) {
                    val id = iterator.next()
                    val idx = event.findPointerIndex(id)
                    val original = pointerKeys[id]
                    val hit = if (idx >= 0) hitTest(event.getX(idx), event.getY(idx)) else null
                    if (original == null || hit == null || hit != original) iterator.remove()
                }
                if (backspacePointers.isEmpty()) stopBackspaceRepeat()
                invalidate()
                return true
            }
            MotionEvent.ACTION_POINTER_UP -> {
                pointerUp(event, event.actionIndex)
                return true
            }
            MotionEvent.ACTION_UP -> {
                pointerUp(event, 0)
                handler.removeCallbacks(longPressRunnable)
                if (pointerKeys.isEmpty()) {
                    pressedRow = -1
                    pressedCol = -1
                    primaryPointerId = MotionEvent.INVALID_POINTER_ID
                    popupActive = false
                    popupIndex = 0
                }
                invalidate()
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                handler.removeCallbacks(longPressRunnable)
                pointerKeys.clear()
                backspacePointers.clear()
                stopBackspaceRepeat()
                pressedRow = -1
                pressedCol = -1
                primaryPointerId = MotionEvent.INVALID_POINTER_ID
                popupActive = false
                popupIndex = 0
                invalidate()
                return true
            }
        }
        return true
    }
}