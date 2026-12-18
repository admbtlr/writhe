package app.writhe.ui.editor

import android.graphics.Typeface
import android.text.style.CharacterStyle
import androidx.test.core.app.ApplicationProvider
import app.writhe.markdown.MarkdownParser
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MarkdownEditTextTest {
    private lateinit var view: MarkdownEditText
    private val colors = MdColors(background = 0, text = 1, faded = 2, accent = 3, quote = 4, codeBackground = 5)

    @Before
    fun setUp() {
        view = MarkdownEditText(ApplicationProvider.getApplicationContext())
        view.applyStyle(colors, Typeface.MONOSPACE, 18f, 1.5f)
    }

    /** The editor's spans, described as text, so they can be compared. */
    private fun actualSpans(): List<String> {
        val e = view.text!!
        return e.getSpans(0, e.length, MdSpan::class.java).map { s ->
            "${s.javaClass.simpleName}@${e.getSpanStart(s)}-${e.getSpanEnd(s)}:${describe(s)}"
        }.sorted()
    }

    /** The spans a full re-style from scratch would produce. */
    private fun expectedSpans(): List<String> {
        val text = view.text.toString()
        return MarkdownParser.parse(text).flatMap { r ->
            spansFor(r, colors).map { s ->
                "${s.javaClass.simpleName}@${r.start}-${r.end}:${describe(s)}"
            }
        }.sorted()
    }

    private fun describe(s: Any): String = when (s) {
        is MdColorSpan -> s.foregroundColor.toString()
        is MdStyleSpan -> s.style.toString()
        is MdSizeSpan -> s.sizeChange.toString()
        is MdBackgroundSpan -> s.backgroundColor.toString()
        is CharacterStyle -> ""
        else -> ""
    }

    @Test
    fun incrementalRestyleMatchesFullRestyle() {
        view.setDocument("# Title\n\nSome *text* with **bold**.\n\n- item\n- [x] done\n\n```\ncode *x*\n```\n> quote", 0)
        assertEquals(expectedSpans(), actualSpans())

        val pieces = listOf("*", "**", "_", "`", "```", "\n", "#", "# ", "- ", "> ", "[", "](u)", "~~", "word", " ", "x")
        val random = Random(42)
        repeat(1500) { step ->
            val e = view.text!!
            val a = random.nextInt(e.length + 1)
            if (random.nextInt(3) == 0 && e.isNotEmpty()) {
                val b = (a + random.nextInt(1, 6)).coerceAtMost(e.length)
                e.delete(a, b)
            } else {
                e.insert(a, pieces.random(random))
            }
            assertEquals("after step $step: ${view.text}", expectedSpans(), actualSpans())
        }
    }

    @Test
    fun undoAndRedo() {
        view.setDocument("Hello", 5)
        view.text!!.insert(5, " world")
        assertEquals("Hello world", view.text.toString())
        view.history.undo()
        assertEquals("Hello", view.text.toString())
        view.history.redo()
        assertEquals("Hello world", view.text.toString())
        assertEquals(expectedSpans(), actualSpans())
    }

    @Test
    fun enterContinuesAndEndsLists() {
        view.setDocument("- one", 5)
        view.text!!.insert(5, "\n")
        assertEquals("- one\n- ", view.text.toString())
        assertEquals(8, view.selectionStart)

        view.text!!.insert(8, "\n") // Enter on an empty item ends the list
        assertEquals("- one\n", view.text.toString())

        view.setDocument("3. three", 8)
        view.text!!.insert(8, "\n")
        assertEquals("3. three\n4. ", view.text.toString())

        view.setDocument("- [x] done", 10)
        view.text!!.insert(10, "\n")
        assertEquals("- [x] done\n- [ ] ", view.text.toString())
    }

    @Test
    fun wrapAndUnwrap() {
        view.setDocument("make this bold", 0)
        view.setSelection(5, 9)
        Formatting.wrap(view, "**")
        assertEquals("make **this** bold", view.text.toString())
        Formatting.wrap(view, "**")
        assertEquals("make this bold", view.text.toString())

        view.setSelection(1) // cursor inside "make": wraps the word
        Formatting.wrap(view, "*")
        assertEquals("*make* this bold", view.text.toString())
    }

    @Test
    fun lineFormatting() {
        view.setDocument("Title", 2)
        Formatting.cycleHeading(view)
        assertEquals("# Title", view.text.toString())
        Formatting.cycleHeading(view)
        assertEquals("## Title", view.text.toString())

        view.setDocument("a\nb", 0)
        view.setSelection(0, 3)
        Formatting.toggleBullets(view)
        assertEquals("- a\n- b", view.text.toString())
        Formatting.toggleBullets(view)
        assertEquals("a\nb", view.text.toString())

        view.setDocument("task", 0)
        Formatting.toggleTask(view)
        assertEquals("- [ ] task", view.text.toString())
        Formatting.toggleTask(view)
        assertEquals("- [x] task", view.text.toString())

        view.setDocument("said", 0)
        Formatting.toggleQuote(view)
        assertEquals("> said", view.text.toString())
    }

    @Test
    fun focusRangeIsCurrentParagraph() {
        view.setDocument("first para\nstill first\n\nsecond", 0)
        view.setSelection(3)
        assertEquals(0 to 22, view.focusRange())
        view.setSelection(view.text!!.length)
        assertEquals(24 to view.text!!.length, view.focusRange())
        view.setSelection(23) // on the blank line
        assertEquals(23 to 23, view.focusRange())
    }
}
