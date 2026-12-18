package app.writhe.ui.editor

import android.os.SystemClock
import android.widget.EditText

/**
 * Undo and redo for an EditText, which has none of its own. Records each change as
 * (position, old text, new text) and merges quick consecutive typing into one step.
 */
class UndoHistory(private val view: EditText) {
    private class Step(val start: Int, val before: String, var after: String, var time: Long)

    private val undoStack = ArrayDeque<Step>()
    private val redoStack = ArrayDeque<Step>()
    private var pendingStart = 0
    private var pendingBefore = ""

    /** True while undo or redo is changing the text, so those changes are not recorded. */
    var applying = false
        private set

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    fun clear() {
        undoStack.clear()
        redoStack.clear()
    }

    fun beforeChange(s: CharSequence, start: Int, count: Int) {
        pendingStart = start
        pendingBefore = s.subSequence(start, start + count).toString()
    }

    fun onChange(s: CharSequence, start: Int, count: Int) {
        val after = s.subSequence(start, start + count).toString()
        val before = pendingBefore
        if (before == after) return
        val now = SystemClock.uptimeMillis()
        redoStack.clear()

        val last = undoStack.lastOrNull()
        if (last != null && now - last.time < MERGE_WINDOW_MS && !after.contains('\n')) {
            // Merge if this change lies inside (or at the end of) what the last step inserted,
            // which covers typing, the keyboard's word suggestions, and backspacing over them.
            val relStart = start - last.start
            val relEnd = relStart + before.length
            if (relStart >= 0 && relEnd <= last.after.length) {
                last.after = last.after.substring(0, relStart) + after + last.after.substring(relEnd)
                last.time = now
                return
            }
        }
        undoStack.addLast(Step(start, before, after, now))
        if (undoStack.size > MAX_STEPS) undoStack.removeFirst()
    }

    fun undo() {
        val step = undoStack.removeLastOrNull() ?: return
        replace(step.start, step.start + step.after.length, step.before)
        redoStack.addLast(step)
    }

    fun redo() {
        val step = redoStack.removeLastOrNull() ?: return
        replace(step.start, step.start + step.before.length, step.after)
        undoStack.addLast(step)
    }

    private fun replace(start: Int, end: Int, text: String) {
        val e = view.text ?: return
        if (end > e.length) return
        applying = true
        try {
            e.replace(start, end, text)
            view.setSelection((start + text.length).coerceAtMost(e.length))
        } finally {
            applying = false
        }
        // Stop the next typed character from merging into a step that was just undone.
        undoStack.lastOrNull()?.time = 0
    }

    private companion object {
        const val MERGE_WINDOW_MS = 1200L
        const val MAX_STEPS = 500
    }
}
