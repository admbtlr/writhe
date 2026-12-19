package app.writhe.ui.editor

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.text.Editable
import android.text.InputType
import android.text.Layout
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import app.writhe.markdown.MarkdownParser
import app.writhe.markdown.StyleRange

/**
 * The writing surface: a plain EditText whose markdown is styled in place as you type.
 *
 * Re-styling the whole document on every keystroke would make Android lay out all of it
 * again, so after each edit the new styles are compared with the old ones and only the
 * spans that differ are replaced, usually just those on the current line.
 */
@SuppressLint("ViewConstructor")
class MarkdownEditText(context: Context) : EditText(context) {

    var onTextChange: ((String) -> Unit)? = null
    var onSelection: ((Int) -> Unit)? = null
    val history = UndoHistory(this)

    private var colors: MdColors? = null
    private var styledSize = 0f
    private var styledSpacing = 0f

    private class Applied(val range: StyleRange, val spans: Array<Any>)
    private var applied: List<Applied> = emptyList()
    private var restyleAll = true
    private var editStart = 0
    private var editOldEnd = 0
    private var editDelta = 0
    private var pendingNewline = -1
    private var loading = false

    /** Focus mode: everything outside the current paragraph is drawn under a veil of the background colour. */
    var focusMode = false
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }
    private val veil = Paint()

    private val watcher = object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence, start: Int, count: Int, after: Int) {
            editStart = start
            editOldEnd = start + count
            editDelta = after - count
            if (!loading && !history.applying) history.beforeChange(s, start, count)
        }

        override fun onTextChanged(s: CharSequence, start: Int, before: Int, count: Int) {
            if (loading || history.applying) return
            history.onChange(s, start, count)
            if (before == 0 && count == 1 && s[start] == '\n') pendingNewline = start
        }

        override fun afterTextChanged(e: Editable) {
            restyle()
            if (pendingNewline >= 0) {
                val pos = pendingNewline
                pendingNewline = -1
                Formatting.continueBlock(this@MarkdownEditText, pos) // re-enters this watcher
            }
            if (!loading) onTextChange?.invoke(e.toString())
        }
    }

    init {
        background = null
        gravity = Gravity.TOP or Gravity.START
        inputType = InputType.TYPE_CLASS_TEXT or
            InputType.TYPE_TEXT_FLAG_MULTI_LINE or
            InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_FLAG_NO_FULLSCREEN
        isSingleLine = false
        setHorizontallyScrolling(false)
        isVerticalScrollBarEnabled = false // EditorScrollView scrolls
        hyphenationFrequency = Layout.HYPHENATION_FREQUENCY_NONE
        hint = "Start writing…"
        val d = resources.displayMetrics.density
        // Keep the bottom padding small: an EditText never draws text in its padding, so a
        // large value leaves a permanent blank band above the keyboard.
        setPadding((22 * d).toInt(), (8 * d).toInt(), (22 * d).toInt(), (16 * d).toInt())
        addTextChangedListener(watcher)
    }

    /** Replaces the whole document, e.g. when a file is opened or reloaded. */
    fun setDocument(text: String, selection: Int) {
        loading = true
        restyleAll = true
        setText(text)
        loading = false
        history.clear()
        setSelection(selection.coerceIn(0, text.length))
    }

    fun applyStyle(c: MdColors, typeface: Typeface, sizeSp: Float, spacing: Float) {
        if (this.typeface != typeface) this.typeface = typeface
        if (sizeSp != styledSize) {
            styledSize = sizeSp
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        }
        if (spacing != styledSpacing) {
            styledSpacing = spacing
            setLineSpacing(0f, spacing)
        }
        if (c != colors) {
            colors = c
            setHintTextColor(c.faded)
            highlightColor = (c.accent and 0x00FFFFFF) or 0x44000000
            if (Build.VERSION.SDK_INT >= 29) {
                textCursorDrawable = GradientDrawable().apply {
                    setColor(c.accent)
                    setSize((2 * resources.displayMetrics.density).toInt(), 1)
                }
            }
            setTextColor(c.text)
            veil.color = (c.background and 0x00FFFFFF) or (0xA6 shl 24)
            restyleAll = true
            restyle()
            invalidate()
        }
    }

    override fun onSelectionChanged(selStart: Int, selEnd: Int) {
        super.onSelectionChanged(selStart, selEnd)
        // Also runs inside EditText's constructor, before this class's fields are set up.
        @Suppress("SENSELESS_COMPARISON")
        if (history == null) return
        onSelection?.invoke(selStart)
        if (focusMode) invalidate()
    }

    private fun restyle() {
        val e = text ?: return
        val c = colors ?: return
        val fresh = MarkdownParser.parse(e)

        if (restyleAll) {
            for (span in e.getSpans(0, e.length, MdSpan::class.java)) e.removeSpan(span)
            applied = fresh.map { r -> Applied(r, spansFor(r, c)).also { e.setAll(r, it.spans) } }
            restyleAll = false
            return
        }

        val old = applied
        val shared = minOf(old.size, fresh.size)
        // Unchanged ranges that end before the edit...
        var head = 0
        while (head < shared && old[head].range == fresh[head] && fresh[head].end <= editStart) head++
        // ...and unchanged ranges after it, which have only moved by the edit's length.
        var tail = 0
        while (tail < shared - head) {
            val o = old[old.size - 1 - tail].range
            val n = fresh[fresh.size - 1 - tail]
            if (o.start < editOldEnd || o.kind != n.kind || o.level != n.level ||
                o.start + editDelta != n.start || o.end + editDelta != n.end
            ) break
            tail++
        }
        for (k in head until old.size - tail) {
            for (span in old[k].spans) e.removeSpan(span)
        }
        val result = ArrayList<Applied>(fresh.size)
        result.addAll(old.subList(0, head))
        for (k in head until fresh.size - tail) {
            val r = fresh[k]
            result += Applied(r, spansFor(r, c)).also { e.setAll(r, it.spans) }
        }
        for (k in old.size - tail until old.size) {
            result += Applied(fresh[fresh.size - (old.size - k)], old[k].spans)
        }
        applied = result
    }

    /** The current paragraph's character range, as focus mode shows it. */
    fun focusRange(): Pair<Int, Int> = paragraphBounds(text ?: "", selectionStart.coerceAtLeast(0))

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val layout = layout ?: return
        if (!focusMode || length() == 0) return
        val (a, b) = focusRange()
        val top = layout.getLineTop(layout.getLineForOffset(a)) + totalPaddingTop
        val bottom = layout.getLineBottom(layout.getLineForOffset(b)) + totalPaddingTop
        val left = scrollX.toFloat()
        val right = left + width
        val viewTop = scrollY.toFloat()
        val viewBottom = viewTop + height
        if (top > viewTop) canvas.drawRect(left, viewTop, right, top.toFloat(), veil)
        if (bottom < viewBottom) canvas.drawRect(left, bottom.toFloat(), right, viewBottom, veil)
    }
}
