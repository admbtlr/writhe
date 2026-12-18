package app.writhe.ui.editor

import android.widget.EditText

fun lineStart(s: CharSequence, i: Int): Int {
    var k = i.coerceIn(0, s.length)
    while (k > 0 && s[k - 1] != '\n') k--
    return k
}

fun lineEnd(s: CharSequence, i: Int): Int {
    var k = i.coerceIn(0, s.length)
    while (k < s.length && s[k] != '\n') k++
    return k
}

private fun isBlank(s: CharSequence, a: Int, b: Int): Boolean = (a until b).all { s[it].isWhitespace() }

/** The paragraph around [pos]: the run of non-blank lines containing it. */
fun paragraphBounds(s: CharSequence, pos: Int): Pair<Int, Int> {
    var a = lineStart(s, pos)
    var b = lineEnd(s, pos)
    if (isBlank(s, a, b)) return a to b
    while (a > 0) {
        val prev = lineStart(s, a - 1)
        if (isBlank(s, prev, a - 1)) break
        a = prev
    }
    while (b < s.length) {
        val next = lineEnd(s, b + 1)
        if (isBlank(s, b + 1, next)) break
        b = next
    }
    return a to b
}

private val LIST_PREFIX = Regex("^[ \\t]*(?:[-*+][ \\t]+\\[[ xX]][ \\t]+|[-*+][ \\t]+|\\d{1,9}[.)][ \\t]+)")
private val HEADING_PREFIX = Regex("^(#{1,6})[ \\t]+")
private val QUOTE_PREFIX = Regex("^[ \\t]*>[ \\t]?")
private val TASK_PREFIX = Regex("^([ \\t]*[-*+][ \\t]+)\\[([ xX])]")

/** The toolbar actions. Each works on the selection, or the word or line at the cursor. */
object Formatting {

    /** Wraps the selection (or the word at the cursor) in [marker], or unwraps it if already wrapped. */
    fun wrap(view: EditText, marker: String) {
        val e = view.text ?: return
        var s = minOf(view.selectionStart, view.selectionEnd).coerceAtLeast(0)
        var t = maxOf(view.selectionStart, view.selectionEnd).coerceAtLeast(0)
        val m = marker.length

        if (s >= m && t + m <= e.length &&
            e.substring(s - m, s) == marker && e.substring(t, t + m) == marker
        ) {
            e.delete(t, t + m)
            e.delete(s - m, s)
            view.setSelection(s - m, t - m)
            return
        }
        val selected = e.substring(s, t)
        if (selected.length >= 2 * m && selected.startsWith(marker) && selected.endsWith(marker)) {
            e.replace(s, t, selected.substring(m, selected.length - m))
            view.setSelection(s, t - 2 * m)
            return
        }
        if (s == t) {
            // Use the word under the cursor, if there is one.
            var a = s
            var b = t
            while (a > 0 && e[a - 1].isLetterOrDigit()) a--
            while (b < e.length && e[b].isLetterOrDigit()) b++
            if (a < b) {
                val cursor = s
                e.insert(b, marker)
                e.insert(a, marker)
                view.setSelection(cursor + m)
                return
            }
        }
        e.insert(t, marker)
        e.insert(s, marker)
        view.setSelection(s + m, t + m)
    }

    /** Cycles the current line: paragraph → # → ## → ### → paragraph. */
    fun cycleHeading(view: EditText) {
        editLines(view) { line ->
            val m = HEADING_PREFIX.find(line)
            val level = m?.groupValues?.get(1)?.length ?: 0
            val body = if (m != null) line.substring(m.range.last + 1) else line
            if (level >= 3) body else "#".repeat(level + 1) + " " + body
        }
    }

    /** Turns lines into bullet points, or back into plain lines. */
    fun toggleBullets(view: EditText) {
        val lines = selectedLines(view)
        val all = lines.filter { it.isNotBlank() }.all { it.trimStart().startsWith("- ") && !TASK_PREFIX.containsMatchIn(it) }
        editLines(view) { line ->
            when {
                line.isBlank() && lines.size > 1 -> line
                all -> line.replaceFirst(LIST_PREFIX, "")
                else -> "- " + line.replaceFirst(LIST_PREFIX, "")
            }
        }
    }

    /** Ticks or unticks a checklist item; turns other lines into unticked items. */
    fun toggleTask(view: EditText) {
        val lines = selectedLines(view)
        editLines(view) { line ->
            val m = TASK_PREFIX.find(line)
            when {
                line.isBlank() && lines.size > 1 -> line
                m != null -> {
                    val box = if (m.groupValues[2] == " ") "[x]" else "[ ]"
                    m.groupValues[1] + box + line.substring(m.range.last + 1)
                }
                else -> "- [ ] " + line.replaceFirst(LIST_PREFIX, "")
            }
        }
    }

    fun toggleQuote(view: EditText) {
        val lines = selectedLines(view)
        val all = lines.filter { it.isNotBlank() }.all { QUOTE_PREFIX.containsMatchIn(it) }
        editLines(view) { line ->
            when {
                line.isBlank() && lines.size > 1 -> line
                all -> line.replaceFirst(QUOTE_PREFIX, "")
                else -> "> $line"
            }
        }
    }

    fun link(view: EditText) {
        val e = view.text ?: return
        val s = minOf(view.selectionStart, view.selectionEnd).coerceAtLeast(0)
        val t = maxOf(view.selectionStart, view.selectionEnd).coerceAtLeast(0)
        val selected = e.substring(s, t)
        when {
            selected.isEmpty() -> {
                e.insert(s, "[]()")
                view.setSelection(s + 1)
            }
            selected.startsWith("http://") || selected.startsWith("https://") -> {
                e.replace(s, t, "[]($selected)")
                view.setSelection(s + 1)
            }
            else -> {
                e.replace(s, t, "[$selected]()")
                view.setSelection(s + selected.length + 3)
            }
        }
    }

    private fun selectedLines(view: EditText): List<String> {
        val e = view.text ?: return emptyList()
        val a = lineStart(e, minOf(view.selectionStart, view.selectionEnd))
        val b = lineEnd(e, maxOf(view.selectionStart, view.selectionEnd))
        return e.substring(a, b).split('\n')
    }

    /** Rewrites each line touched by the selection, keeping the cursor sensibly placed. */
    private fun editLines(view: EditText, change: (String) -> String) {
        val e = view.text ?: return
        val s = minOf(view.selectionStart, view.selectionEnd).coerceAtLeast(0)
        val t = maxOf(view.selectionStart, view.selectionEnd).coerceAtLeast(0)
        val a = lineStart(e, s)
        val b = lineEnd(e, t)
        val old = e.substring(a, b)
        val lines = old.split('\n')
        val new = lines.joinToString("\n") { change(it) }
        if (new == old) return
        e.replace(a, b, new)
        if (lines.size == 1 && s == t) {
            view.setSelection((s + new.length - old.length).coerceIn(a, a + new.length))
        } else {
            view.setSelection(a, a + new.length)
        }
    }

    /**
     * Called after the user typed a newline at [pos]. Continues a list or quote on the new
     * line, or ends it if the line just finished was an empty item.
     */
    fun continueBlock(view: EditText, pos: Int) {
        val e = view.text ?: return
        if (pos < 0 || pos >= e.length || e[pos] != '\n') return
        val ls = lineStart(e, pos)
        val line = e.substring(ls, pos)

        val list = LIST_PREFIX.find(line)
        if (list != null) {
            if (list.value.length == line.length) {
                e.delete(ls, pos + 1) // empty item: end the list
                return
            }
            var prefix = list.value.replace("[x]", "[ ]").replace("[X]", "[ ]")
            Regex("\\d+").find(prefix)?.let { num ->
                val next = (num.value.toLongOrNull() ?: 0L) + 1
                prefix = prefix.replaceRange(num.range, next.toString())
            }
            e.insert(pos + 1, prefix)
            return
        }
        val quote = Regex("^[ \\t]*(?:>[ \\t]?)+").find(line)
        if (quote != null) {
            if (quote.value.length == line.length) {
                e.delete(ls, pos + 1)
                return
            }
            e.insert(pos + 1, quote.value)
        }
    }
}
