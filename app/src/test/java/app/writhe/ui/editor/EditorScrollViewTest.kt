package app.writhe.ui.editor

import android.graphics.Typeface
import android.os.Looper
import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@LooperMode(LooperMode.Mode.PAUSED)
@Config(sdk = [34])
class EditorScrollViewTest {
    private lateinit var editor: MarkdownEditText
    private lateinit var scroller: EditorScrollView

    @Before
    fun setUp() {
        editor = MarkdownEditText(ApplicationProvider.getApplicationContext())
        editor.applyStyle(MdColors(0, 1, 2, 3, 4, 5), Typeface.MONOSPACE, 18f, 1.5f)
        scroller = EditorScrollView(editor.context, editor)
        editor.setDocument((1..300).joinToString("\n") { "Line $it with some words in it" }, 0)
        layout()
    }

    private fun layout() {
        scroller.measure(
            View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1200, View.MeasureSpec.EXACTLY),
        )
        scroller.layout(0, 0, 800, 1200)
    }

    @Test
    fun editorGrowsToItsTextAndTheHostScrolls() {
        assertTrue(editor.height > scroller.height)
        assertEquals(0, editor.scrollY)
    }

    @Test
    fun flingKeepsScrollingAfterTheGesture() {
        scroller.fling(6000)
        // The view isn't on screen, so step the animation frames that drawing would run.
        fun frames(n: Int) = repeat(n) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
            scroller.computeScroll()
        }
        frames(3)
        val early = scroller.scrollY
        frames(120)
        assertTrue("early=$early", early > 0)
        assertTrue("final=${scroller.scrollY}", scroller.scrollY > early)
    }

    @Test
    fun movingTheCursorScrollsItIntoView() {
        editor.requestFocus()
        editor.setSelection(editor.text!!.length)
        editor.bringPointIntoView(editor.text!!.length)
        shadowOf(Looper.getMainLooper()).idle()
        val line = editor.layout.getLineForOffset(editor.text!!.length)
        val cursorBottom = editor.layout.getLineBottom(line) + editor.totalPaddingTop
        assertTrue(scroller.scrollY > 0)
        assertTrue(cursorBottom <= scroller.scrollY + scroller.height)
    }
}
