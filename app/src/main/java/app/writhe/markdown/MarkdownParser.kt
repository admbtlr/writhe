package app.writhe.markdown

/** What a range of text should look like. The markdown syntax itself stays in the text. */
enum class Kind {
    /** Syntax characters such as `**`, `#` or `>`; shown faded. */
    MARKER,
    BOLD,
    ITALIC,
    STRIKE,
    CODE,
    CODE_BLOCK,
    HEADING,
    QUOTE,
    LINK_TEXT,
    URL,
    LIST_MARKER,
    TASK_DONE,
    HR,
}

data class StyleRange(val start: Int, val end: Int, val kind: Kind, val level: Int = 0)

/**
 * A small, fast, line-based markdown highlighter. It does not build a document tree: it only
 * finds the ranges to style, which is all an editor that keeps the syntax visible needs.
 * Ranges come out in document order, line by line, which the editor relies on to re-style
 * only what changed.
 */
object MarkdownParser {
    private val FENCE = Regex("^ {0,3}(`{3,}|~{3,})")
    private val HEADING = Regex("^(#{1,6})(?:[ \\t]+|$)")
    private val HR = Regex("^ {0,3}([-*_])(?:[ \\t]*\\1){2,}[ \\t]*$")
    private val QUOTE = Regex("^[ \\t]*(?:>[ \\t]?)+")
    private val LIST = Regex("^([ \\t]*)([-*+]|\\d{1,9}[.)])[ \\t]+")
    private val TASK = Regex("^\\[([ xX])][ \\t]+")

    private val CODE = Regex("(`+)(.+?)(?<!`)\\1(?!`)")
    private val ESCAPE = Regex("\\\\[\\\\`*_{}\\[\\]()#+\\-.!~>|]")
    private val LINK = Regex("(!?\\[)([^\\]\\n]*)(]\\()([^)\\s]*)((?:\\s+\"[^\"]*\")?\\))")
    private val URL = Regex("https?://[^\\s<>\\u0001]*[^\\s<>.,;:!?'\")\\]\\u0001]")
    private val BOLD_ITALIC = Regex("(\\*\\*\\*|___)(?=\\S)(.+?)(?<=\\S)\\1")
    private val BOLD = Regex("(\\*\\*|__)(?=\\S)(.+?)(?<=\\S)\\1")
    private val STRIKE = Regex("~~(?=\\S)(.+?)(?<=\\S)~~")
    private val ITALIC_STAR = Regex("(?<!\\*)\\*(?=[^\\s*])(.+?)(?<=[^\\s*])\\*(?!\\*)")
    private val ITALIC_UNDERSCORE =
        Regex("(?<![_\\p{L}\\p{N}])_(?=[^\\s_])(.+?)(?<=[^\\s_])_(?![_\\p{L}\\p{N}])")

    /** Replaces characters already handled, so later patterns cannot match them. */
    private const val MASK = '\u0001'

    fun parse(text: CharSequence): List<StyleRange> {
        val s = text.toString()
        val out = ArrayList<StyleRange>()
        val n = s.length
        var lineStart = 0
        var fenceStart = -1
        var fenceChar = ' '
        while (true) {
            var lineEnd = s.indexOf('\n', lineStart)
            if (lineEnd < 0) lineEnd = n
            val line = s.substring(lineStart, lineEnd)
            val fence = FENCE.find(line)
            if (fenceStart >= 0) {
                if (fence != null && fence.groupValues[1][0] == fenceChar &&
                    line.trim().all { it == fenceChar }
                ) {
                    out += StyleRange(lineStart, lineEnd, Kind.MARKER)
                    out += StyleRange(fenceStart, lineEnd, Kind.CODE_BLOCK)
                    fenceStart = -1
                }
            } else if (fence != null) {
                fenceStart = lineStart
                fenceChar = fence.groupValues[1][0]
                out += StyleRange(lineStart, lineEnd, Kind.MARKER)
            } else {
                parseLine(line, lineStart, out)
            }
            if (lineEnd >= n) break
            lineStart = lineEnd + 1
        }
        if (fenceStart >= 0) out += StyleRange(fenceStart, n, Kind.CODE_BLOCK)
        return out
    }

    private fun parseLine(line: String, off: Int, out: MutableList<StyleRange>) {
        if (line.isBlank()) return

        HEADING.find(line)?.let { m ->
            out += StyleRange(off, off + line.length, Kind.HEADING, m.groupValues[1].length)
            out += StyleRange(off, off + m.range.last + 1, Kind.MARKER)
            parseInline(line, m.range.last + 1, off, out)
            return
        }
        if (HR.matches(line)) {
            out += StyleRange(off, off + line.length, Kind.HR)
            return
        }

        var content = 0
        QUOTE.find(line)?.let { m ->
            content = m.range.last + 1
            out += StyleRange(off, off + content, Kind.MARKER)
            if (content < line.length) out += StyleRange(off + content, off + line.length, Kind.QUOTE)
        }
        LIST.find(line.substring(content))?.let { m ->
            val marker = m.groups[2]!!.range
            out += StyleRange(off + content + marker.first, off + content + marker.last + 1, Kind.LIST_MARKER)
            content += m.range.last + 1
            TASK.find(line.substring(content))?.let { t ->
                out += StyleRange(off + content, off + content + 3, Kind.LIST_MARKER)
                val done = t.groupValues[1] != " "
                content += t.range.last + 1
                if (done && content < line.length) {
                    out += StyleRange(off + content, off + line.length, Kind.TASK_DONE)
                }
            }
        }
        parseInline(line, content, off, out)
    }

    private fun parseInline(line: String, from: Int, off: Int, out: MutableList<StyleRange>) {
        if (from >= line.length) return
        val w = StringBuilder(line)
        for (i in 0 until from) w[i] = MASK
        fun mask(a: Int, b: Int) {
            for (i in a until b) w[i] = MASK
        }
        fun add(a: Int, b: Int, kind: Kind) {
            if (b > a) out += StyleRange(off + a, off + b, kind)
        }

        // Code spans first: nothing inside them is markdown.
        for (m in CODE.findAll(w.toString(), from).toList()) {
            val a = m.range.first
            val b = m.range.last + 1
            val ticks = m.groupValues[1].length
            add(a, a + ticks, Kind.MARKER)
            add(a + ticks, b - ticks, Kind.CODE)
            add(b - ticks, b, Kind.MARKER)
            mask(a, b)
        }
        for (m in ESCAPE.findAll(w.toString(), from).toList()) {
            add(m.range.first, m.range.first + 1, Kind.MARKER)
            mask(m.range.first, m.range.last + 1)
        }
        for (m in LINK.findAll(w.toString(), from).toList()) {
            val open = m.groups[1]!!.range
            val text = m.groups[2]!!.range
            val close = m.groups[3]!!.range
            add(open.first, open.last + 1, Kind.MARKER)
            if (!text.isEmpty()) add(text.first, text.last + 1, Kind.LINK_TEXT)
            add(close.first, m.range.last + 1, Kind.URL)
            mask(open.first, open.last + 1)
            mask(close.first, m.range.last + 1) // the link text may still hold emphasis
        }
        for (m in URL.findAll(w.toString(), from).toList()) {
            add(m.range.first, m.range.last + 1, Kind.LINK_TEXT)
            mask(m.range.first, m.range.last + 1)
        }

        emphasis(BOLD_ITALIC, 3, w, from, ::add, ::mask, Kind.BOLD, Kind.ITALIC)
        emphasis(BOLD, 2, w, from, ::add, ::mask, Kind.BOLD)
        emphasis(STRIKE, 2, w, from, ::add, ::mask, Kind.STRIKE)
        emphasis(ITALIC_STAR, 1, w, from, ::add, ::mask, Kind.ITALIC)
        emphasis(ITALIC_UNDERSCORE, 1, w, from, ::add, ::mask, Kind.ITALIC)
    }

    private inline fun emphasis(
        re: Regex,
        delim: Int,
        w: StringBuilder,
        from: Int,
        add: (Int, Int, Kind) -> Unit,
        mask: (Int, Int) -> Unit,
        vararg kinds: Kind,
    ) {
        for (m in re.findAll(w.toString(), from).toList()) {
            val a = m.range.first
            val b = m.range.last + 1
            add(a, a + delim, Kind.MARKER)
            for (k in kinds) add(a + delim, b - delim, k)
            add(b - delim, b, Kind.MARKER)
            mask(a, a + delim)
            mask(b - delim, b)
        }
    }
}
