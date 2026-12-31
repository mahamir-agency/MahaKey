package com.mahamir.mahakey.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import com.mahamir.mahakey.R
import com.mahamir.mahakey.clipboard.ClipItem
import com.mahamir.mahakey.speech.VoiceEngine

interface KeyboardActionListener {
    fun onKeyText(text: String)
    fun onBackspace()
    fun onBackspaceHold()
    fun onEnter()
    fun onSpace()
    fun onCursorMove(direction: Int)
    fun onShiftChanged(shifted: Boolean)
    fun onLanguageSwitch()
    fun onModeChange(modeId: String)
    fun onMicTap()
    fun onSettingsTap()
    fun onSuggestionTap(text: String)
    fun onVoiceUndo()
    fun onClipboardRequested()
    fun onClipboardPaste(text: String)
    fun onClipboardPin(id: Long)
    fun onClipboardDelete(id: Long)
    fun onClipboardClear()
}

/**
 * Self-contained keyboard view: draws keys, the top toolbar (settings on the
 * left; emoji + microphone on the right), suggestion chips, the voice status
 * and long-press popups on a single Canvas. No AndroidX dependency.
 *
 * Size model (version 2):
 *  - Row height and toolbar height adapt to the screen height, or follow the
 *    user's explicit settings.
 *  - Key gaps, padding and corner radius are consistent on every screen.
 *  - The bottom system inset (gesture navigation indicator) is read with
 *    WindowInsets and added under the keys, so keys never sit under the
 *    navigation bar and no empty gap appears on three-button devices.
 */
class KeyboardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var listener: KeyboardActionListener? = null

    private val density = resources.displayMetrics.density
    private val scaledDensity = resources.displayMetrics.scaledDensity

    private var layout: KeyboardLayout = Layouts.ENGLISH
    private var theme: KeyboardTheme = Themes.MAHAMIR_NAVY
    private var keyHeightPx: Float = dp(50f)
    private var fontSizePx: Float = sp(22f)
    private var toolbarHeightPx: Float = dp(46f)
    private var gapH: Float = dp(4f)
    private var gapV: Float = dp(5f)
    private var sidePad: Float = dp(3f)
    private val clipHeaderH = dp(36f)
    private val clipCardH = dp(96f)
    private val clipCardGap = dp(8f)
    private var oneHanded = false
    private var sensitive = false
    private var haptics = true
    private var keySounds = false
    private var micAvailable = true
    private var navInsetPx = 0
    private var geometryDirty = true

    // Clipboard panel state
    private var clipboardOpen = false
    private var modeBeforeEmoji = "en"
    private val clipRows = ArrayList<ClipRow>()
    private val clipPanel = RectF()
    private val clipHeader = RectF()
    private val clipClearRect = RectF()
    private val clipCloseRect = RectF()
    private val detailPasteRect = RectF()
    private val detailCloseRect = RectF()
    private var clipScroll = 0f
    private var clipMaxScroll = 0f
    private var clipTouchDownY = 0f
    private var clipLastY = 0f
    private var clipDragging = false
    private var clipClearArmedUntil = 0L
    private var detailItem: ClipItem? = null
    private var detailScroll = 0f
    private var detailMaxScroll = 0f

    /** Native name of the active language, shown on the space bar. */
    var currentLangLabel: String = "English"
        set(v) { field = v; invalidate() }

    /** Short label of the language the language key switches to. */
    var switchLabel: String = "فا"
        set(v) { field = v; invalidate() }

    var suggestions: List<String> = emptyList()
        set(v) { field = v; invalidate() }
    var voiceState: VoiceEngine.VoiceState = VoiceEngine.VoiceState.IDLE
        set(v) {
            val prev = field
            field = v
            invalidate()
            if (v == VoiceEngine.VoiceState.LISTENING || v == VoiceEngine.VoiceState.PROCESSING) {
                if (prev != v) handler.post(animRunnable)
            }
        }
    var voicePartial: String? = null
        set(v) { field = v; invalidate() }
    var voiceStatus: String? = null
        set(v) { field = v; invalidate() }
    var voiceUndoAvailable: Boolean = false
        set(v) { field = v; invalidate() }

    /** Local clipboard history supplied by the IME service. */
    var clipboardItems: List<ClipItem> = emptyList()
        set(v) { field = v; invalidate() }

    private var shiftOn = false
    private var capsLock = false
    private var lastShiftTap = 0L
    val shifted: Boolean get() = shiftOn || capsLock

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

    private class Hit(val rect: RectF, val spec: KeySpec, val index: Int)
    private class Popup(val hit: Hit, val options: List<String>, var selected: Int, val rects: MutableList<RectF>)
    private class ClipRow(
        val item: ClipItem,
        val card: RectF,
        val text: RectF,
        val pin: RectF,
        val view: RectF,
        val del: RectF
    )

    private val hits = ArrayList<Hit>()
    private var pressed: Hit? = null
    private var popup: Popup? = null
    private val gearRect = RectF()
    private val clipRect = RectF()
    private val emojiRect = RectF()
    private val micRect = RectF()
    private val undoRect = RectF()
    private val suggestionRects = ArrayList<RectF>()
    private val handler = Handler(Looper.getMainLooper())
    private var backspaceRepeating = false
    private var spaceAnchorX = 0f
    private var downKey: Hit? = null
    private var downX = 0f

    private val animRunnable = object : Runnable {
        override fun run() {
            invalidate()
            if (voiceState == VoiceEngine.VoiceState.LISTENING || voiceState == VoiceEngine.VoiceState.PROCESSING) {
                handler.postDelayed(this, 50)
            }
        }
    }

    private val longPressRunnable = Runnable {
        val hit = downKey ?: return@Runnable
        if (hit.spec.alt.isNotEmpty() && !shifted) showPopup(hit)
    }

    private val backspaceRunnable = object : Runnable {
        override fun run() {
            if (backspaceRepeating) {
                listener?.onBackspaceHold()
                handler.postDelayed(this, 65)
            }
        }
    }

    private fun dp(v: Float) = v * density
    private fun sp(v: Float) = v * scaledDensity

    private fun computeSizes(keyHeightDp: Int, fontSizeSp: Int) {
        val screenH = resources.configuration.screenHeightDp.toFloat().coerceAtLeast(480f)
        val autoRow = (screenH * 0.074f).coerceIn(45f, 56f)
        val rowDp = if (keyHeightDp > 0) keyHeightDp.toFloat() else autoRow
        keyHeightPx = dp(rowDp)
        val autoFont = rowDp * 0.44f
        val fontDp = if (fontSizeSp > 0) fontSizeSp.toFloat() else autoFont
        fontSizePx = sp(fontDp)
        val tbDp = (screenH * 0.056f).coerceIn(42f, 50f)
        toolbarHeightPx = dp(tbDp)
        gapH = dp(4f)
        gapV = dp(5f)
        sidePad = dp(3f)
    }

    fun applyStyle(
        theme: KeyboardTheme,
        keyHeightDp: Int,
        fontSizeSp: Int,
        oneHandedMode: Boolean,
        sensitiveField: Boolean,
        hapticsOn: Boolean,
        soundsOn: Boolean,
        micReady: Boolean
    ) {
        this.theme = theme
        this.oneHanded = oneHandedMode
        this.sensitive = sensitiveField
        this.haptics = hapticsOn
        this.keySounds = soundsOn
        this.micAvailable = micReady
        computeSizes(keyHeightDp, fontSizeSp)
        geometryDirty = true
        requestLayout()
        invalidate()
    }

    fun setLayout(newLayout: KeyboardLayout) {
        if (layout.id == newLayout.id) return
        layout = newLayout
        shiftOn = false
        capsLock = false
        popup = null
        pressed = null
        downKey = null
        clipboardOpen = false
        detailItem = null
        clipRows.clear()
        // Hit boxes must be rebuilt even when the total height is unchanged
        // (letters -> symbols, English -> Persian, ...), otherwise drawing and
        // touch handling would stay on the previous page.
        geometryDirty = true
        requestLayout()
        invalidate()
    }

    fun clearShift() {
        if (shiftOn || capsLock) {
            shiftOn = false
            capsLock = false
            invalidate()
        }
    }

    /** Reads the system bottom inset (gesture navigation indicator). */
    init {
        setOnApplyWindowInsetsListener { _, insets ->
            val bottom = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                insets.getInsets(WindowInsets.Type.systemGestures()).bottom
            } else {
                @Suppress("DEPRECATION")
                insets.systemWindowInsetBottom
            }
            val capped = minOf(bottom, dp(48f).toInt())
            if (capped != navInsetPx) {
                navInsetPx = capped
                requestLayout()
            }
            insets
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val rows = layout.rows.size
        val wanted = (dp(4f) + toolbarHeightPx + rows * keyHeightPx + dp(6f) + navInsetPx).toInt()
        setMeasuredDimension(w, wanted)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        geometryDirty = true
        computeGeometry()
    }

    private fun ensureGeometry() {
        if (width > 0 && geometryDirty) computeGeometry()
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        requestLayout()
    }

    private fun computeGeometry() {
        hits.clear()
        suggestionRects.clear()
        val w = width.toFloat()
        if (w <= 0f) return
        val rows = layout.rows
        val y0 = dp(4f) + toolbarHeightPx

        // One-handed mode: shrink to 78% width and align to the active side.
        var usableW = w - sidePad * 2
        var startX = sidePad
        if (oneHanded && layout.id != "emoji") {
            val narrow = usableW * 0.78f
            startX = if (layout.rtl) w - sidePad - narrow else sidePad
            usableW = narrow
        }

        // Toolbar: settings left | suggestions/status | emoji + mic right.
        val micSize = maxOf(minOf(toolbarHeightPx - dp(4f), dp(40f)), dp(34f))
        val rightEdge = startX + usableW - dp(1f)
        val cy = toolbarHeightPx / 2f
        micRect.set(rightEdge - micSize, cy - micSize / 2f, rightEdge, cy + micSize / 2f)
        emojiRect.set(micRect.left - dp(3f) - toolbarHeightPx, 0f, micRect.left - dp(3f), toolbarHeightPx)
        gearRect.set(startX, 0f, startX + toolbarHeightPx, toolbarHeightPx)
        clipRect.set(gearRect.right, 0f, gearRect.right + toolbarHeightPx, toolbarHeightPx)
        undoRect.set(emojiRect.left - toolbarHeightPx, 0f, emojiRect.left, toolbarHeightPx)

        var idx = 0
        for ((r, row) in rows.withIndex()) {
            val totalWeight = row.sumOf { it.weight.toDouble() }.toFloat()
            var x = startX
            val top = y0 + r * keyHeightPx
            for (spec in row) {
                val kw = usableW * (spec.weight / totalWeight)
                val rect = RectF(
                    x + gapH * 0.5f,
                    top + gapV * 0.5f,
                    x + kw - gapH * 0.5f,
                    top + keyHeightPx - gapV * 0.5f
                )
                hits.add(Hit(rect, spec, idx++))
                x += kw
            }
        }
        geometryDirty = false
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        ensureGeometry()
        canvas.drawColor(theme.background)
        drawToolbar(canvas)
        if (clipboardOpen) {
            drawClipboardPanel(canvas)
        } else {
            drawKeys(canvas)
            popup?.let { drawPopup(canvas, it) }
        }
    }

    // ---------- Toolbar ----------

    private fun drawToolbar(canvas: Canvas) {
        val cy = toolbarHeightPx / 2f
        drawSlidersIcon(canvas, gearRect.centerX(), cy, dp(9f), theme.toolbarIcon)
        drawClipboardIcon(
            canvas, clipRect.centerX(), cy, dp(8.5f),
            if (clipboardOpen) theme.accent else theme.toolbarIcon, clipboardOpen
        )

        val midLeft = clipRect.right + dp(6f)
        val midRight = emojiRect.left - dp(4f)
        val voiceActive = voiceState != VoiceEngine.VoiceState.IDLE || !voicePartial.isNullOrEmpty()
        val showUndo = voiceUndoAvailable && voiceState == VoiceEngine.VoiceState.IDLE

        if (voiceActive) {
            val dotColor = when (voiceState) {
                VoiceEngine.VoiceState.IDLE -> theme.accent
                VoiceEngine.VoiceState.LISTENING -> theme.accent
                VoiceEngine.VoiceState.PROCESSING -> theme.accentSecondary
                VoiceEngine.VoiceState.SUCCESS -> theme.accent
                VoiceEngine.VoiceState.ERROR -> theme.error
            }
            paint.style = Paint.Style.FILL
            paint.color = dotColor
            canvas.drawCircle(midLeft + dp(4f), cy, dp(4.5f), paint)
            textPaint.color = if (voiceState == VoiceEngine.VoiceState.ERROR) theme.error else theme.keyText
            textPaint.textSize = sp(14f)
            textPaint.typeface = Typeface.DEFAULT
            val text = voicePartial?.takeIf { it.isNotEmpty() } ?: voiceStatus ?: ""
            val left = midLeft + dp(14f)
            val right = if (showUndo) undoRect.left - dp(4f) else midRight
            drawEllipsizedText(canvas, text, left, right, cy, true)
            if (showUndo) drawUndoIcon(canvas, undoRect.centerX(), cy, dp(9f), theme.accentText)
        } else if (sensitive) {
            textPaint.color = theme.mutedText
            textPaint.textSize = sp(12f)
            textPaint.typeface = Typeface.DEFAULT
            drawEllipsizedText(
                canvas, context.getString(com.mahamir.mahakey.R.string.sensitive_field),
                midLeft, midRight, cy, false
            )
        } else if (!clipboardOpen && suggestions.isNotEmpty() && midRight - midLeft > dp(120f)) {
            val gap = dp(5f)
            val areaLeft = midLeft
            val areaRight = midRight
            val shown = suggestions.take(3)
            val chipW = (areaRight - areaLeft - gap * (shown.size - 1)) / shown.size
            suggestionRects.clear()
            for ((i, s) in shown.withIndex()) {
                val r = RectF(areaLeft + i * (chipW + gap), dp(5f), areaLeft + i * (chipW + gap) + chipW, toolbarHeightPx - dp(5f))
                suggestionRects.add(r)
                paint.style = Paint.Style.FILL
                paint.color = theme.suggestionChip
                canvas.drawRoundRect(r, dp(9f), dp(9f), paint)
                textPaint.color = theme.suggestionText
                textPaint.textSize = sp(15f)
                textPaint.typeface = Typeface.DEFAULT
                drawCenteredTextInRect(canvas, s, r)
            }
        } else if (showUndo) {
            drawUndoIcon(canvas, undoRect.centerX(), cy, dp(9f), theme.accentText)
        }

        drawEmojiIcon(canvas, emojiRect.centerX(), cy, dp(8.5f), theme.toolbarIcon)
        drawMicButton(canvas)
    }

    private fun drawMicButton(canvas: Canvas) {
        val cx = micRect.centerX()
        val cy = micRect.centerY()
        val radius = minOf(micRect.width(), micRect.height()) / 2f
        val state = if (!micAvailable && voiceState == VoiceEngine.VoiceState.IDLE) null else voiceState

        val bg = when (state) {
            null -> theme.micDisabledBackground
            VoiceEngine.VoiceState.IDLE -> theme.micIdleBackground
            VoiceEngine.VoiceState.LISTENING -> theme.micListeningBackground
            VoiceEngine.VoiceState.PROCESSING -> theme.micBusyBackground
            VoiceEngine.VoiceState.SUCCESS -> theme.micSuccessBackground
            VoiceEngine.VoiceState.ERROR -> theme.micDisabledBackground
        }
        val fg = when (state) {
            null -> theme.micDisabledIcon
            VoiceEngine.VoiceState.IDLE -> theme.micIdleIcon
            VoiceEngine.VoiceState.LISTENING -> theme.micListeningIcon
            VoiceEngine.VoiceState.PROCESSING -> theme.micBusyIcon
            VoiceEngine.VoiceState.SUCCESS -> theme.micSuccessIcon
            VoiceEngine.VoiceState.ERROR -> theme.error
        }

        paint.style = Paint.Style.FILL
        paint.color = bg
        canvas.drawCircle(cx, cy, radius, paint)

        when (state) {
            VoiceEngine.VoiceState.LISTENING -> {
                // Small professional pulse while recording.
                val pulse = ((SystemClock.uptimeMillis() % 1000L) / 1000f)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = dp(2f)
                paint.color = Color.argb((170 * (1f - pulse)).toInt(), Color.red(theme.pulseRing), Color.green(theme.pulseRing), Color.blue(theme.pulseRing))
                canvas.drawCircle(cx, cy, radius + dp(1f) + dp(4f) * pulse, paint)
                drawMicIcon(canvas, cx, cy, dp(9f), fg)
            }
            VoiceEngine.VoiceState.PROCESSING -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = dp(2.2f)
                paint.strokeCap = Paint.Cap.ROUND
                paint.color = if (theme.isLight) theme.accentText else theme.onAccent
                val start = (SystemClock.uptimeMillis() / 5L % 360L).toFloat()
                val ring = RectF(cx - radius + dp(2.5f), cy - radius + dp(2.5f), cx + radius - dp(2.5f), cy + radius - dp(2.5f))
                canvas.drawArc(ring, start, 95f, false, paint)
                drawMicIcon(canvas, cx, cy, dp(8.5f), fg)
            }
            VoiceEngine.VoiceState.SUCCESS -> drawCheckIcon(canvas, cx, cy, dp(9f), fg)
            VoiceEngine.VoiceState.ERROR -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = dp(2f)
                paint.color = theme.error
                canvas.drawCircle(cx, cy, radius - dp(0.5f), paint)
                drawMicIcon(canvas, cx, cy, dp(8.5f), fg)
            }
            else -> drawMicIcon(canvas, cx, cy, dp(9f), fg)
        }
        paint.style = Paint.Style.FILL
        paint.strokeCap = Paint.Cap.BUTT
    }

    private fun drawEllipsizedText(canvas: Canvas, text: String, left: Float, right: Float, cy: Float, center: Boolean) {
        if (text.isEmpty() || right <= left) return
        val avail = right - left
        var t = text
        while (t.length > 1 && textPaint.measureText(t) > avail) {
            t = t.dropLast(2) + "…"
        }
        textPaint.textAlign = Paint.Align.LEFT
        val tw = textPaint.measureText(t)
        val x = if (center && layout.rtl) right - tw else left
        val baseline = cy - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(t, x, baseline, textPaint)
        textPaint.textAlign = Paint.Align.CENTER
    }

    private fun drawCenteredTextInRect(canvas: Canvas, text: String, r: RectF) {
        var t = text
        val avail = r.width() - dp(12f)
        while (t.length > 2 && textPaint.measureText(t) > avail) t = t.dropLast(2) + "…"
        val baseline = r.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(t, r.centerX(), baseline, textPaint)
    }

    // ---------- Keys ----------

    private fun drawKeys(canvas: Canvas) {
        val keyRadius = dp(9f)
        for (hit in hits) {
            val spec = hit.spec
            val r = hit.rect
            val isPressed = pressed === hit || (popup?.hit === hit)
            val isSpecial = spec.code != KeyCode.CHAR
            paint.style = Paint.Style.FILL

            if (spec.code == KeyCode.ENTER) {
                paint.color = if (isPressed) theme.accentSecondary else theme.accent
            } else if (isPressed) {
                paint.color = if (isSpecial) theme.specialKeyPressed else theme.keyBackgroundPressed
            } else {
                paint.color = if (isSpecial) theme.specialKeyBackground else theme.keyBackground
            }
            canvas.drawRoundRect(r, keyRadius, keyRadius, paint)

            val fg = if (isSpecial) theme.specialKeyText else theme.keyText
            when (spec.code) {
                KeyCode.SHIFT -> drawShiftIcon(canvas, r.centerX(), r.centerY(), dp(9f), if (shifted || capsLock) theme.keyText else fg, shifted || capsLock)
                KeyCode.BACKSPACE -> drawBackspaceIcon(canvas, r.centerX(), r.centerY(), dp(10f), fg)
                KeyCode.ENTER -> drawEnterIcon(canvas, r.centerX(), r.centerY(), dp(10f), theme.onAccent)
                KeyCode.SPACE -> {
                    textPaint.color = theme.mutedText
                    textPaint.textSize = sp(11.5f)
                    textPaint.typeface = Typeface.DEFAULT
                    val label = currentLangLabel
                    val baseline = r.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
                    canvas.drawText(label, r.centerX(), baseline, textPaint)
                }
                KeyCode.CHAR -> {
                    val raw = spec.label
                    var label = raw
                    if (shifted && raw.length == 1 && raw[0] in 'a'..'z') label = raw.uppercase()
                    textPaint.color = fg
                    val isEmoji = layout.id == "emoji"
                    textPaint.textSize = if (isEmoji) sp(22f) else if (label.length > 1) fontSizePx * 0.7f else fontSizePx
                    textPaint.typeface = Typeface.DEFAULT
                    val baseline = r.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
                    canvas.drawText(label, r.centerX(), baseline, textPaint)
                }
                else -> {
                    val label = if (spec.code == KeyCode.LANG) switchLabel else spec.label
                    textPaint.color = if (spec.code == KeyCode.LANG) theme.accentText else fg
                    textPaint.textSize = if (label.length > 4) sp(12f) else sp(13f)
                    textPaint.typeface = Typeface.DEFAULT_BOLD
                    val baseline = r.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
                    canvas.drawText(label, r.centerX(), baseline, textPaint)
                }
            }
        }
    }

    private fun drawPopup(canvas: Canvas, p: Popup) {
        for ((i, opt) in p.options.withIndex()) {
            val r = p.rects[i]
            paint.style = Paint.Style.FILL
            paint.color = if (i == p.selected) theme.accent else theme.keyBackgroundPressed
            canvas.drawRoundRect(r, dp(8f), dp(8f), paint)
            textPaint.color = if (i == p.selected) theme.onAccent else theme.keyText
            textPaint.textSize = fontSizePx * 0.9f
            textPaint.typeface = Typeface.DEFAULT_BOLD
            val baseline = r.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
            canvas.drawText(opt, r.centerX(), baseline, textPaint)
        }
    }

    private fun showPopup(hit: Hit) {
        val options = hit.spec.alt
        if (options.isEmpty()) return
        val cellW = maxOf(hit.rect.width(), dp(42f))
        val totalW = cellW * options.size
        val panelH = dp(44f)
        var left = hit.rect.centerX() - totalW / 2f
        left = left.coerceIn(dp(4f), width - dp(4f) - totalW)
        var top = hit.rect.top - panelH - dp(6f)
        if (top < toolbarHeightPx) top = hit.rect.bottom + dp(6f)
        val rects = ArrayList<RectF>()
        for (i in options.indices) {
            val r = RectF(left + i * cellW, top, left + (i + 1) * cellW, top + panelH)
            r.inset(dp(3f), 0f)
            rects.add(r)
        }
        val selected = nearestOption(rects, hit.rect.centerX())
        popup = Popup(hit, options, selected, rects)
        hapticTap()
        invalidate()
    }

    private fun nearestOption(rects: List<RectF>, x: Float): Int {
        var best = 0
        var bestD = Float.MAX_VALUE
        for ((i, r) in rects.withIndex()) {
            val d = kotlin.math.abs(r.centerX() - x)
            if (d < bestD) { bestD = d; best = i }
        }
        return best
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = x
                // Toolbar buttons
                if (y < toolbarHeightPx) {
                    if (micRect.contains(x, y)) {
                        hapticTap()
                        closeClipboard()
                        listener?.onMicTap()
                        return true
                    }
                    if (gearRect.contains(x, y)) {
                        hapticTap(); listener?.onSettingsTap(); return true
                    }
                    if (clipRect.contains(x, y)) {
                        hapticTap()
                        if (voiceState != VoiceEngine.VoiceState.LISTENING && voiceState != VoiceEngine.VoiceState.PROCESSING) {
                            setClipboardOpen(!clipboardOpen)
                        }
                        return true
                    }
                    if (emojiRect.contains(x, y)) {
                        hapticTap()
                        closeClipboard()
                        val target = if (layout.id == "emoji") modeBeforeEmoji else layout.id.also { modeBeforeEmoji = it }
                        listener?.onModeChange(target)
                        return true
                    }
                    if (voiceUndoAvailable && voiceState == VoiceEngine.VoiceState.IDLE && undoRect.contains(x, y)) {
                        hapticTap(); listener?.onVoiceUndo(); return true
                    }
                    if (clipboardOpen) return true
                    val voiceActive = voiceState != VoiceEngine.VoiceState.IDLE || !voicePartial.isNullOrEmpty()
                    if (voiceActive || sensitive) return true
                    for ((i, r) in suggestionRects.withIndex()) {
                        if (r.contains(x, y)) {
                            suggestions.getOrNull(i)?.let { listener?.onSuggestionTap(it) }
                            hapticTap()
                            return true
                        }
                    }
                    return true
                }
                ensureGeometry()
                if (clipboardOpen) {
                    handleClipboardDown(x, y)
                    return true
                }
                // Keyboard keys
                val hit = hitAt(x, y) ?: return true
                pressed = hit
                downKey = hit
                invalidate()
                hapticTap()
                if (hit.spec.code == KeyCode.SPACE) spaceAnchorX = x
                if (hit.spec.code == KeyCode.BACKSPACE) {
                    backspaceRepeating = false
                    handler.postDelayed({
                        if (downKey === hit) {
                            backspaceRepeating = true
                            listener?.onBackspace()
                            handler.postDelayed(backspaceRunnable, 380)
                        }
                    }, 420)
                } else if (hit.spec.alt.isNotEmpty() && !shifted) {
                    handler.postDelayed(longPressRunnable, 350)
                }
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (clipboardOpen) { handleClipboardMove(y); return true }
                val p = popup
                if (p != null) {
                    val sel = nearestOption(p.rects, x)
                    if (sel != p.selected) { p.selected = sel; hapticTap(); invalidate() }
                    return true
                }
                val down = downKey ?: return true
                if (down.spec.code == KeyCode.SPACE) {
                    val dx = x - spaceAnchorX
                    val step = dp(18f)
                    if (dx > step) { listener?.onCursorMove(+1); spaceAnchorX = x }
                    else if (dx < -step) { listener?.onCursorMove(-1); spaceAnchorX = x }
                    return true
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (clipboardOpen) { handleClipboardUp(x, y); return true }
                handler.removeCallbacks(longPressRunnable)
                handler.removeCallbacks(backspaceRunnable)
                val wasRepeating = backspaceRepeating
                backspaceRepeating = false
                val popupNow = popup
                if (popupNow != null) {
                    val chosen = popupNow.options[popupNow.selected]
                    popup = null
                    pressed = null
                    downKey = null
                    invalidate()
                    emitChar(chosen)
                    return true
                }
                val down = downKey
                pressed = null
                downKey = null
                invalidate()
                if (down == null) return true
                if (wasRepeating && down.spec.code == KeyCode.BACKSPACE) return true
                handleKeyUp(down, x, y)
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                handler.removeCallbacks(longPressRunnable)
                handler.removeCallbacks(backspaceRunnable)
                backspaceRepeating = false
                clipDragging = false
                popup = null
                pressed = null
                downKey = null
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    // ---------- Clipboard panel ----------

    private fun setClipboardOpen(open: Boolean) {
        clipboardOpen = open
        detailItem = null
        popup = null
        pressed = null
        downKey = null
        clipScroll = 0f
        detailScroll = 0f
        detailMaxScroll = 0f
        clipClearArmedUntil = 0L
        clipDragging = false
        if (open) listener?.onClipboardRequested()
        invalidate()
    }

    private fun closeClipboard() {
        if (clipboardOpen || detailItem != null) {
            clipboardOpen = false
            detailItem = null
            clipDragging = false
            invalidate()
        }
    }

    private fun computeClipboardGeometry() {
        clipRows.clear()
        if (width <= 0) return
        val top = dp(4f) + toolbarHeightPx
        val bottom = height.toFloat() - dp(6f) - navInsetPx
        clipPanel.set(sidePad, top, width - sidePad, bottom)
        val headerH = clipHeaderH
        clipHeader.set(clipPanel.left, clipPanel.top, clipPanel.right, clipPanel.top + headerH)
        val btn = minOf(headerH - dp(6f), dp(28f))
        clipCloseRect.set(
            clipHeader.right - dp(4f) - btn,
            clipHeader.centerY() - btn / 2f,
            clipHeader.right - dp(4f),
            clipHeader.centerY() + btn / 2f
        )
        textPaint.textSize = sp(12.5f)
        textPaint.typeface = Typeface.DEFAULT_BOLD
        val clearW = maxOf(textPaint.measureText(context.getString(R.string.clipboard_clear)), dp(62f)) + dp(10f)
        clipClearRect.set(
            clipCloseRect.left - dp(6f) - clearW,
            clipHeader.top + dp(4f),
            clipCloseRect.left - dp(6f),
            clipHeader.bottom - dp(4f)
        )
        val detail = detailItem
        if (detail != null) {
            val bottomH = dp(42f)
            detailPasteRect.set(clipPanel.left + dp(8f), clipPanel.bottom - bottomH, clipPanel.centerX() - dp(4f), clipPanel.bottom - dp(6f))
            detailCloseRect.set(clipPanel.centerX() + dp(4f), clipPanel.bottom - bottomH, clipPanel.right - dp(8f), clipPanel.bottom - dp(6f))
            return
        }
        val contentTop = clipHeader.bottom
        val cardH = clipCardH
        val gap = clipCardGap
        var y = contentTop - clipScroll + gap
        val bSize = dp(30f)
        for (item in clipboardItems) {
            val card = RectF(clipPanel.left + dp(2f), y, clipPanel.right - dp(2f), y + cardH)
            val by = card.bottom - dp(6f) - bSize
            val del = RectF(card.right - dp(6f) - bSize, by, card.right - dp(6f), by + bSize)
            val view = RectF(del.left - dp(4f) - bSize, by, del.left - dp(4f), by + bSize)
            val pin = RectF(view.left - dp(4f) - bSize, by, view.left - dp(4f), by + bSize)
            val textR = RectF(card.left + dp(10f), card.top + dp(22f), card.right - dp(10f), by - dp(2f))
            clipRows.add(ClipRow(item, card, textR, pin, view, del))
            y += cardH + gap
        }
        val contentH = if (clipboardItems.isEmpty()) 0f else y - contentTop
        clipMaxScroll = maxOf(0f, contentH - (clipPanel.bottom - contentTop))
        if (clipScroll > clipMaxScroll) clipScroll = clipMaxScroll
    }

    private fun handleClipboardDown(x: Float, y: Float) {
        computeClipboardGeometry()
        clipTouchDownY = y
        clipLastY = y
        clipDragging = false
    }

    private fun handleClipboardMove(y: Float) {
        if (!clipDragging && kotlin.math.abs(y - clipTouchDownY) > dp(6f)) clipDragging = true
        if (!clipDragging) return
        val dy = y - clipLastY
        clipLastY = y
        if (detailItem != null) {
            detailScroll = (detailScroll - dy).coerceIn(0f, detailMaxScroll)
        } else if (clipMaxScroll > 0f) {
            clipScroll = (clipScroll - dy).coerceIn(0f, clipMaxScroll)
        }
        invalidate()
    }

    private fun handleClipboardUp(x: Float, y: Float) {
        if (clipDragging) {
            clipDragging = false
            return
        }
        computeClipboardGeometry()
        val detail = detailItem
        if (detail != null) {
            if (detailPasteRect.contains(x, y)) {
                hapticTap()
                pasteClip(detail.text)
            } else if (detailCloseRect.contains(x, y) || clipCloseRect.contains(x, y)) {
                hapticTap()
                detailItem = null
                detailScroll = 0f
                invalidate()
            }
            return
        }
        if (clipCloseRect.contains(x, y)) {
            hapticTap()
            setClipboardOpen(false)
            return
        }
        if (clipClearRect.contains(x, y) && clipboardItems.isNotEmpty()) {
            hapticTap()
            val now = SystemClock.uptimeMillis()
            if (now < clipClearArmedUntil) {
                clipClearArmedUntil = 0L
                clipboardItems = emptyList()
                listener?.onClipboardClear()
                invalidate()
            } else {
                clipClearArmedUntil = now + 2500L
                handler.postDelayed({ invalidate() }, 2550L)
                invalidate()
            }
            return
        }
        for (row in clipRows) {
            if (row.card.contains(x, y)) {
                when {
                    row.pin.contains(x, y) -> {
                        hapticTap()
                        listener?.onClipboardPin(row.item.id)
                    }
                    row.view.contains(x, y) -> {
                        hapticTap()
                        detailItem = row.item
                        detailScroll = 0f
                        detailMaxScroll = 0f
                        invalidate()
                    }
                    row.del.contains(x, y) -> {
                        hapticTap()
                        listener?.onClipboardDelete(row.item.id)
                    }
                    else -> {
                        hapticTap()
                        pasteClip(row.item.text)
                    }
                }
                return
            }
        }
    }

    private fun pasteClip(text: String) {
        setClipboardOpen(false)
        listener?.onClipboardPaste(text)
    }

    private fun drawClipboardPanel(canvas: Canvas) {
        computeClipboardGeometry()
        canvas.save()
        canvas.clipRect(clipPanel)
        paint.style = Paint.Style.FILL
        paint.color = theme.background
        canvas.drawRect(clipPanel, paint)

        val detail = detailItem
        textPaint.textAlign = Paint.Align.LEFT
        textPaint.color = theme.keyText
        textPaint.textSize = sp(13.5f)
        textPaint.typeface = Typeface.DEFAULT_BOLD
        val title = context.getString(if (detail != null) R.string.clipboard_full_text else R.string.clipboard_title)
        val baseline = clipHeader.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(title, clipHeader.left + dp(4f), baseline, textPaint)

        if (detail == null && clipboardItems.isNotEmpty()) {
            val armed = SystemClock.uptimeMillis() < clipClearArmedUntil
            textPaint.color = theme.error
            textPaint.textSize = sp(12.5f)
            textPaint.textAlign = Paint.Align.CENTER
            val label = context.getString(if (armed) R.string.clipboard_clear_confirm else R.string.clipboard_clear)
            canvas.drawText(label, clipClearRect.centerX(), baseline, textPaint)
        }
        drawCloseIcon(canvas, clipCloseRect.centerX(), clipCloseRect.centerY(), dp(6.5f), theme.toolbarIcon)

        paint.color = theme.suggestionChip
        canvas.drawRect(clipPanel.left, clipHeader.bottom, clipPanel.right, clipHeader.bottom + dp(1f), paint)

        if (detail != null) {
            drawClipDetail(canvas, detail)
            canvas.restore()
            textPaint.textAlign = Paint.Align.CENTER
            return
        }

        if (clipboardItems.isEmpty()) {
            textPaint.color = theme.mutedText
            textPaint.textSize = sp(13f)
            textPaint.typeface = Typeface.DEFAULT
            textPaint.textAlign = Paint.Align.CENTER
            val lines = wrapText(context.getString(R.string.clipboard_empty), textPaint, clipPanel.width() - dp(32f), 4)
            val lineH = sp(18f)
            var y = clipPanel.centerY() - (lines.size * lineH) / 2f + lineH / 2f
            for (line in lines) {
                canvas.drawText(line, clipPanel.centerX(), y, textPaint)
                y += lineH
            }
            canvas.restore()
            textPaint.textAlign = Paint.Align.CENTER
            return
        }

        val listTop = clipHeader.bottom + dp(1f)
        val listBottom = clipPanel.bottom
        canvas.save()
        canvas.clipRect(clipPanel.left, listTop, clipPanel.right, listBottom)
        for (row in clipRows) {
            if (row.card.bottom < listTop || row.card.top > listBottom) continue
            paint.style = Paint.Style.FILL
            paint.color = theme.suggestionChip
            canvas.drawRoundRect(row.card, dp(10f), dp(10f), paint)

            val timeText = android.text.format.DateUtils.getRelativeTimeSpanString(
                row.item.timeMs, System.currentTimeMillis(),
                android.text.format.DateUtils.MINUTE_IN_MILLIS
            ).toString()
            textPaint.textAlign = Paint.Align.LEFT
            textPaint.color = theme.mutedText
            textPaint.textSize = sp(10.5f)
            textPaint.typeface = Typeface.DEFAULT
            canvas.drawText(timeText, row.card.left + dp(10f), row.card.top + dp(15f), textPaint)

            textPaint.color = theme.suggestionText
            textPaint.textSize = sp(13f)
            val lines = wrapText(row.item.text.replace('\n', ' '), textPaint, row.text.width(), 2)
            var ty = row.text.top + sp(11f)
            val lineH = sp(16f)
            for (line in lines) {
                canvas.drawText(line, row.text.left, ty, textPaint)
                ty += lineH
            }

            drawPinIcon(canvas, row.pin.centerX(), row.pin.centerY(), dp(8f), if (row.item.pinned) theme.accent else theme.toolbarIcon, row.item.pinned)
            drawEyeIcon(canvas, row.view.centerX(), row.view.centerY(), dp(8f), theme.toolbarIcon)
            drawTrashIcon(canvas, row.del.centerX(), row.del.centerY(), dp(8f), theme.toolbarIcon)
        }
        canvas.restore()

        canvas.restore()
        textPaint.textAlign = Paint.Align.CENTER
    }

    private fun drawClipDetail(canvas: Canvas, item: ClipItem) {
        val contentTop = clipHeader.bottom + dp(8f)
        val contentBottom = clipPanel.bottom - dp(50f)
        val timeText = android.text.format.DateUtils.getRelativeTimeSpanString(
            item.timeMs, System.currentTimeMillis(),
            android.text.format.DateUtils.MINUTE_IN_MILLIS
        ).toString()
        textPaint.textAlign = Paint.Align.LEFT
        textPaint.color = theme.mutedText
        textPaint.textSize = sp(11f)
        textPaint.typeface = Typeface.DEFAULT
        canvas.drawText(timeText, clipPanel.left + dp(10f), contentTop + sp(9f), textPaint)

        val textTop = contentTop + dp(20f)
        textPaint.color = theme.keyText
        textPaint.textSize = sp(13.5f)
        val maxW = clipPanel.width() - dp(20f)
        val lines = wrapText(item.text, textPaint, maxW, 400)
        val lineH = sp(19f)
        val viewH = contentBottom - textTop
        detailMaxScroll = maxOf(0f, lines.size * lineH - viewH)
        if (detailScroll > detailMaxScroll) detailScroll = detailMaxScroll
        canvas.save()
        canvas.clipRect(clipPanel.left, textTop, clipPanel.right, contentBottom)
        var y = textTop + sp(13f) - detailScroll
        for (line in lines) {
            if (y > textTop - lineH && y < contentBottom + lineH) {
                canvas.drawText(line, clipPanel.left + dp(10f), y, textPaint)
            }
            y += lineH
        }
        canvas.restore()

        paint.style = Paint.Style.FILL
        paint.color = theme.accent
        canvas.drawRoundRect(detailPasteRect, dp(9f), dp(9f), paint)
        textPaint.color = theme.onAccent
        textPaint.textSize = sp(14f)
        textPaint.typeface = Typeface.DEFAULT_BOLD
        textPaint.textAlign = Paint.Align.CENTER
        val pb = detailPasteRect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(context.getString(R.string.clipboard_paste), detailPasteRect.centerX(), pb, textPaint)
        paint.color = theme.specialKeyBackground
        canvas.drawRoundRect(detailCloseRect, dp(9f), dp(9f), paint)
        textPaint.color = theme.specialKeyText
        canvas.drawText(context.getString(R.string.clipboard_close), detailCloseRect.centerX(), pb, textPaint)
    }

    private fun wrapText(text: String, p: Paint, maxWidth: Float, maxLines: Int): List<String> {
        val out = ArrayList<String>()
        if (maxWidth <= 0f || maxLines <= 0) return out
        val measured = FloatArray(1)
        var more = false
        for (rawPara in text.split('\n')) {
            if (out.size >= maxLines) { more = true; break }
            val para = rawPara.trim()
            if (para.isEmpty()) { out.add(""); continue }
            var start = 0
            while (start < para.length) {
                if (out.size >= maxLines) { more = true; break }
                val count = p.breakText(para, start, para.length, true, maxWidth, measured)
                var end = start + maxOf(1, count)
                if (end < para.length) {
                    val space = para.lastIndexOf(' ', end - 1)
                    if (space > start) end = space
                }
                out.add(para.substring(start, end).trim())
                start = end
                while (start < para.length && para[start] == ' ') start++
            }
        }
        if (more && out.isNotEmpty()) {
            var last = out[out.size - 1]
            while (last.length > 1 && p.measureText("$last…") > maxWidth) last = last.dropLast(1)
            out[out.size - 1] = "$last…"
        }
        return out
    }

    private fun handleKeyUp(hit: Hit, x: Float, y: Float) {
        val spec = hit.spec
        when (spec.code) {
            KeyCode.CHAR -> emitChar(if (shifted && spec.label.length == 1 && spec.label[0] in 'a'..'z') spec.label.uppercase() else spec.output)
            KeyCode.SPACE -> listener?.onSpace()
            KeyCode.BACKSPACE -> listener?.onBackspace()
            KeyCode.ENTER -> listener?.onEnter()
            KeyCode.SHIFT -> {
                val now = SystemClock.uptimeMillis()
                if (now - lastShiftTap < 380) {
                    capsLock = true
                    shiftOn = true
                } else {
                    if (capsLock) { capsLock = false; shiftOn = false }
                    else shiftOn = !shiftOn
                }
                lastShiftTap = now
                listener?.onShiftChanged(shifted)
                invalidate()
            }
            KeyCode.NUMBERS -> listener?.onModeChange("num")
            KeyCode.SYMBOLS -> listener?.onModeChange("sym")
            KeyCode.NUMERIC -> listener?.onModeChange("numeric")
            KeyCode.ABC -> listener?.onModeChange("letters")
            KeyCode.LANG -> listener?.onLanguageSwitch()
            KeyCode.MIC -> listener?.onMicTap()
            KeyCode.EMOJI -> listener?.onModeChange("emoji")
            KeyCode.SETTINGS -> listener?.onSettingsTap()
        }
    }

    private fun emitChar(text: String) {
        if (text.isEmpty()) return
        listener?.onKeyText(text)
        if (shiftOn && !capsLock) {
            shiftOn = false
            invalidate()
        }
    }

    private fun hitAt(x: Float, y: Float): Hit? {
        for (h in hits) if (h.rect.contains(x, y)) return h
        return null
    }

    private fun hapticTap() {
        if (haptics) {
            try { performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) } catch (_: Throwable) {}
        }
        if (keySounds) {
            try {
                val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                am.playSoundEffect(AudioManager.FX_KEY_CLICK)
            } catch (_: Throwable) {}
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (voiceState == VoiceEngine.VoiceState.LISTENING || voiceState == VoiceEngine.VoiceState.PROCESSING) {
            handler.post(animRunnable)
        }
    }

    override fun onDetachedFromWindow() {
        handler.removeCallbacksAndMessages(null)
        super.onDetachedFromWindow()
    }

    // ---------- Icon drawing (no font glyph dependencies) ----------

    private fun drawMicIcon(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        paint.style = Paint.Style.FILL
        paint.color = color
        val bodyW = r * 0.72f
        val bodyTop = cy - r * 1.15f
        val bodyBottom = cy + r * 0.25f
        val body = RectF(cx - bodyW / 2f, bodyTop, cx + bodyW / 2f, bodyBottom)
        canvas.drawRoundRect(body, bodyW / 2f, bodyW / 2f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = r * 0.17f
        paint.strokeCap = Paint.Cap.ROUND
        val arc = RectF(cx - r * 0.85f, cy - r * 0.72f, cx + r * 0.85f, cy + r * 0.55f)
        canvas.drawArc(arc, 15f, 150f, false, paint)
        canvas.drawLine(cx, cy + r * 0.5f, cx, cy + r * 1.0f, paint)
        canvas.drawLine(cx - r * 0.5f, cy + r * 1.0f, cx + r * 0.5f, cy + r * 1.0f, paint)
        paint.style = Paint.Style.FILL
        paint.strokeCap = Paint.Cap.BUTT
    }

    private fun drawCheckIcon(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = r * 0.24f
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND
        paint.color = color
        val path = Path()
        path.moveTo(cx - r * 0.75f, cy + r * 0.05f)
        path.lineTo(cx - r * 0.15f, cy + r * 0.6f)
        path.lineTo(cx + r * 0.85f, cy - r * 0.55f)
        canvas.drawPath(path, paint)
        paint.style = Paint.Style.FILL
        paint.strokeCap = Paint.Cap.BUTT
    }

    private fun drawShiftIcon(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int, filled: Boolean) {
        val path = Path()
        path.moveTo(cx, cy - r)
        path.lineTo(cx + r, cy)
        path.lineTo(cx + r * 0.45f, cy)
        path.lineTo(cx + r * 0.45f, cy + r)
        path.lineTo(cx - r * 0.45f, cy + r)
        path.lineTo(cx - r * 0.45f, cy)
        path.lineTo(cx - r, cy)
        path.close()
        paint.color = color
        if (filled) {
            paint.style = Paint.Style.FILL
            canvas.drawPath(path, paint)
        } else {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = r * 0.16f
            paint.strokeJoin = Paint.Join.ROUND
            canvas.drawPath(path, paint)
            paint.style = Paint.Style.FILL
        }
    }

    private fun drawBackspaceIcon(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = r * 0.18f
        paint.strokeJoin = Paint.Join.ROUND
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = color
        val path = Path()
        path.moveTo(cx - r, cy)
        path.lineTo(cx - r * 0.45f, cy - r * 0.72f)
        path.lineTo(cx + r, cy - r * 0.72f)
        path.lineTo(cx + r, cy + r * 0.72f)
        path.lineTo(cx - r * 0.45f, cy + r * 0.72f)
        path.close()
        canvas.drawPath(path, paint)
        val xr = r * 0.28f
        canvas.drawLine(cx - xr * 0.4f, cy - xr, cx + xr * 1.6f, cy + xr, paint)
        canvas.drawLine(cx + xr * 1.6f, cy - xr, cx - xr * 0.4f, cy + xr, paint)
        paint.style = Paint.Style.FILL
        paint.strokeCap = Paint.Cap.BUTT
    }

    private fun drawEnterIcon(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = r * 0.2f
        paint.strokeJoin = Paint.Join.ROUND
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = color
        val path = Path()
        path.moveTo(cx + r, cy - r * 0.6f)
        path.lineTo(cx + r, cy + r * 0.25f)
        path.lineTo(cx - r * 0.8f, cy + r * 0.25f)
        canvas.drawPath(path, paint)
        val path2 = Path()
        path2.moveTo(cx - r * 0.25f, cy - r * 0.25f)
        path2.lineTo(cx - r * 0.85f, cy + r * 0.25f)
        path2.lineTo(cx - r * 0.25f, cy + r * 0.75f)
        canvas.drawPath(path2, paint)
        paint.style = Paint.Style.FILL
        paint.strokeCap = Paint.Cap.BUTT
    }

    private fun drawSlidersIcon(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = r * 0.22f
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = color
        for (i in -1..1) {
            val y = cy + i * r * 0.62f
            canvas.drawLine(cx - r, y, cx + r, y, paint)
            paint.style = Paint.Style.FILL
            val knobX = cx + (if (i == 0) -r * 0.35f else r * 0.35f) * (if (i == -1) -1f else 1f)
            canvas.drawCircle(knobX, y, r * 0.28f, paint)
            paint.style = Paint.Style.STROKE
        }
        paint.style = Paint.Style.FILL
        paint.strokeCap = Paint.Cap.BUTT
    }

    private fun drawEmojiIcon(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = r * 0.18f
        paint.color = color
        canvas.drawCircle(cx, cy, r, paint)
        paint.style = Paint.Style.FILL
        canvas.drawCircle(cx - r * 0.35f, cy - r * 0.2f, r * 0.12f, paint)
        canvas.drawCircle(cx + r * 0.35f, cy - r * 0.2f, r * 0.12f, paint)
        paint.style = Paint.Style.STROKE
        val arc = RectF(cx - r * 0.5f, cy - r * 0.1f, cx + r * 0.5f, cy + r * 0.6f)
        canvas.drawArc(arc, 20f, 140f, false, paint)
        paint.style = Paint.Style.FILL
    }

    private fun drawClipboardIcon(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int, active: Boolean) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = r * 0.17f
        paint.color = color
        val board = RectF(cx - r * 0.72f, cy - r * 0.78f, cx + r * 0.72f, cy + r)
        canvas.drawRoundRect(board, r * 0.2f, r * 0.2f, paint)
        val clip = RectF(cx - r * 0.34f, cy - r * 1.02f, cx + r * 0.34f, cy - r * 0.56f)
        canvas.drawRoundRect(clip, r * 0.15f, r * 0.15f, paint)
        canvas.drawLine(cx - r * 0.36f, cy - r * 0.12f, cx + r * 0.36f, cy - r * 0.12f, paint)
        canvas.drawLine(cx - r * 0.36f, cy + r * 0.3f, cx + r * 0.36f, cy + r * 0.3f, paint)
        paint.style = Paint.Style.FILL
    }

    private fun drawCloseIcon(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = r * 0.3f
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = color
        canvas.drawLine(cx - r, cy - r, cx + r, cy + r, paint)
        canvas.drawLine(cx + r, cy - r, cx - r, cy + r, paint)
        paint.style = Paint.Style.FILL
        paint.strokeCap = Paint.Cap.BUTT
    }

    private fun drawPinIcon(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int, filled: Boolean) {
        paint.color = color
        paint.style = if (filled) Paint.Style.FILL else Paint.Style.STROKE
        paint.strokeWidth = r * 0.2f
        canvas.drawCircle(cx, cy - r * 0.38f, r * 0.42f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        canvas.drawLine(cx, cy, cx, cy + r * 0.95f, paint)
        paint.style = Paint.Style.FILL
        paint.strokeCap = Paint.Cap.BUTT
    }

    private fun drawEyeIcon(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = r * 0.18f
        paint.color = color
        val path = Path()
        path.moveTo(cx - r, cy)
        path.quadTo(cx, cy - r * 0.95f, cx + r, cy)
        path.quadTo(cx, cy + r * 0.95f, cx - r, cy)
        canvas.drawPath(path, paint)
        canvas.drawCircle(cx, cy, r * 0.28f, paint)
        paint.style = Paint.Style.FILL
    }

    private fun drawTrashIcon(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = r * 0.18f
        paint.strokeJoin = Paint.Join.ROUND
        paint.color = color
        canvas.drawRoundRect(RectF(cx - r * 0.58f, cy - r * 0.45f, cx + r * 0.58f, cy + r * 0.92f), r * 0.16f, r * 0.16f, paint)
        canvas.drawLine(cx - r * 0.9f, cy - r * 0.62f, cx + r * 0.9f, cy - r * 0.62f, paint)
        canvas.drawLine(cx - r * 0.28f, cy - r * 0.9f, cx + r * 0.28f, cy - r * 0.9f, paint)
        canvas.drawLine(cx - r * 0.2f, cy - r * 0.15f, cx - r * 0.2f, cy + r * 0.58f, paint)
        canvas.drawLine(cx + r * 0.2f, cy - r * 0.15f, cx + r * 0.2f, cy + r * 0.58f, paint)
        paint.style = Paint.Style.FILL
    }

    private fun drawUndoIcon(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = r * 0.2f
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = color
        canvas.drawArc(RectF(cx - r, cy - r, cx + r, cy + r), -200f, 250f, false, paint)
        paint.style = Paint.Style.FILL
        val head = Path()
        head.moveTo(cx - r * 0.95f, cy - r * 0.5f)
        head.lineTo(cx - r * 0.9f, cy + r * 0.25f)
        head.lineTo(cx - r * 0.25f, cy - r * 0.25f)
        head.close()
        canvas.drawPath(head, paint)
        paint.strokeCap = Paint.Cap.BUTT
    }
}
