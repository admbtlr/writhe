package app.writhe.markdown

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownParserTest {

    /** Renders the text covered by each range of the given kind. */
    private fun covered(text: String, kind: Kind): List<String> =
        MarkdownParser.parse(text).filter { it.kind == kind }.map { text.substring(it.start, it.end) }

    @Test
    fun italicAndBold() {
        val t = "some *italic* and **bold** and ***both*** and _under_"
        assertEquals(listOf("both", "italic", "under"), covered(t, Kind.ITALIC).sorted())
        assertEquals(listOf("bold", "both"), covered(t, Kind.BOLD).sorted())
        assertEquals(listOf("*", "*", "**", "**", "***", "***", "_", "_"), covered(t, Kind.MARKER).sorted())
    }

    @Test
    fun nestedEmphasis() {
        assertEquals(listOf("b"), covered("**a *b* c**", Kind.ITALIC))
        assertEquals(listOf("a *b* c"), covered("**a *b* c**", Kind.BOLD))
        assertEquals(listOf("a **b** c"), covered("*a **b** c*", Kind.ITALIC))
    }

    @Test
    fun notEmphasis() {
        assertTrue(covered("snake_case_name", Kind.ITALIC).isEmpty())
        assertTrue(covered("2 * 3 * 4", Kind.ITALIC).isEmpty())
        assertTrue(covered("**not closed", Kind.BOLD).isEmpty())
        assertTrue(covered("\\*escaped\\*", Kind.ITALIC).isEmpty())
    }

    @Test
    fun codeIsLiteral() {
        val t = "a `*not italic*` b"
        assertEquals(listOf("*not italic*"), covered(t, Kind.CODE))
        assertTrue(covered(t, Kind.ITALIC).isEmpty())
    }

    @Test
    fun fencedCodeBlock() {
        val t = "before\n```\n*x*\n```\n*after*"
        assertEquals(listOf("```\n*x*\n```"), covered(t, Kind.CODE_BLOCK))
        assertEquals(listOf("after"), covered(t, Kind.ITALIC))
    }

    @Test
    fun unclosedFenceRunsToEnd() {
        assertEquals(listOf("```kotlin\nval a = 1"), covered("```kotlin\nval a = 1", Kind.CODE_BLOCK))
    }

    @Test
    fun headings() {
        val r = MarkdownParser.parse("## Title *it*").first { it.kind == Kind.HEADING }
        assertEquals(2, r.level)
        assertEquals(listOf("it"), covered("## Title *it*", Kind.ITALIC))
        assertTrue(covered("#hashtag", Kind.HEADING).isEmpty())
    }

    @Test
    fun listsTasksQuotes() {
        assertEquals(listOf("-"), covered("- item", Kind.LIST_MARKER))
        assertEquals(listOf("12."), covered("12. item", Kind.LIST_MARKER))
        assertEquals(listOf("-", "[x]"), covered("- [x] done", Kind.LIST_MARKER))
        assertEquals(listOf("done"), covered("- [x] done", Kind.TASK_DONE))
        assertTrue(covered("- [ ] todo", Kind.TASK_DONE).isEmpty())
        assertEquals(listOf("quoted"), covered("> quoted", Kind.QUOTE))
        assertEquals(listOf("* * *"), covered("* * *", Kind.HR))
        assertTrue(covered("*italic line*", Kind.LIST_MARKER).isEmpty())
    }

    @Test
    fun links() {
        val t = "see [the *docs*](https://example.com/a_b_c) or https://x.org/path_with_underscores."
        assertEquals(listOf("https://x.org/path_with_underscores", "the *docs*"), covered(t, Kind.LINK_TEXT).sorted())
        assertEquals(listOf("](https://example.com/a_b_c)"), covered(t, Kind.URL))
        assertEquals(listOf("docs"), covered(t, Kind.ITALIC))
    }

    @Test
    fun rangesAreInDocumentOrderByLine() {
        val text = "# A\n\n*b* **c**\n- d\n> e"
        var lastLine = -1
        for (r in MarkdownParser.parse(text)) {
            val line = text.substring(0, r.start).count { it == '\n' }
            assertTrue(line >= lastLine)
            lastLine = line
            assertTrue(r.end <= text.length && r.start < r.end)
        }
    }
}
