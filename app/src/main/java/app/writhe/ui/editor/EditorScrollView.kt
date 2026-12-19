package app.writhe.ui.editor

import android.annotation.SuppressLint
import android.content.Context
import android.view.ViewGroup
import android.widget.ScrollView

/**
 * Hosts the editor. An EditText that scrolls itself can only be dragged, while a ScrollView
 * supports flinging. Here the editor grows to the full height of its text and this view
 * scrolls it. The editor still keeps its cursor in view by asking this view to scroll.
 *
 * The bottom padding is space you can scroll into below the last line, so the end of a
 * note can be brought up away from the keyboard.
 */
@SuppressLint("ViewConstructor")
class EditorScrollView(context: Context, val editor: MarkdownEditText) : ScrollView(context) {
    init {
        isFillViewport = true
        isVerticalScrollBarEnabled = true
        clipToPadding = false
        overScrollMode = OVER_SCROLL_IF_CONTENT_SCROLLS
        setPadding(0, 0, 0, (200 * resources.displayMetrics.density).toInt())
        addView(editor, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        // E.g. the keyboard opened: keep the cursor visible.
        if (h != oldh && editor.hasFocus()) {
            post { editor.bringPointIntoView(editor.selectionEnd.coerceAtLeast(0)) }
        }
    }
}
