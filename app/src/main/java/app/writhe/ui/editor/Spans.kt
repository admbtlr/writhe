package app.writhe.ui.editor

import android.graphics.Typeface
import android.text.Editable
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import android.text.style.UnderlineSpan
import app.writhe.markdown.Kind
import app.writhe.markdown.StyleRange

data class MdColors(
    val background: Int,
    val text: Int,
    val faded: Int,
    val accent: Int,
    val quote: Int,
    val codeBackground: Int,
)

/** Marks the spans the highlighter owns, so it never removes anyone else's (e.g. the IME's). */
interface MdSpan

class MdColorSpan(color: Int) : ForegroundColorSpan(color), MdSpan
class MdStyleSpan(style: Int) : StyleSpan(style), MdSpan
class MdSizeSpan(size: Float) : RelativeSizeSpan(size), MdSpan
class MdMonoSpan : TypefaceSpan("monospace"), MdSpan
class MdBackgroundSpan(color: Int) : BackgroundColorSpan(color), MdSpan
class MdUnderlineSpan : UnderlineSpan(), MdSpan
class MdStrikeSpan : StrikethroughSpan(), MdSpan

private val HEADING_SIZES = floatArrayOf(1.5f, 1.3f, 1.15f, 1.05f, 1f, 1f)

fun spansFor(r: StyleRange, c: MdColors): Array<Any> = when (r.kind) {
    Kind.MARKER, Kind.HR, Kind.URL -> arrayOf(MdColorSpan(c.faded))
    Kind.BOLD -> arrayOf(MdStyleSpan(Typeface.BOLD))
    Kind.ITALIC -> arrayOf(MdStyleSpan(Typeface.ITALIC))
    Kind.STRIKE -> arrayOf(MdStrikeSpan())
    Kind.CODE -> arrayOf(MdMonoSpan(), MdBackgroundSpan(c.codeBackground))
    Kind.CODE_BLOCK -> arrayOf(MdMonoSpan())
    Kind.HEADING -> arrayOf(
        MdStyleSpan(Typeface.BOLD),
        MdSizeSpan(HEADING_SIZES[(r.level - 1).coerceIn(0, 5)]),
    )
    Kind.QUOTE -> arrayOf(MdColorSpan(c.quote))
    Kind.LINK_TEXT -> arrayOf(MdUnderlineSpan(), MdColorSpan(c.accent))
    Kind.LIST_MARKER -> arrayOf(MdColorSpan(c.accent))
    Kind.TASK_DONE -> arrayOf(MdStrikeSpan(), MdColorSpan(c.faded))
}

fun Editable.setAll(r: StyleRange, spans: Array<Any>) {
    val end = r.end.coerceAtMost(length)
    if (r.start >= end) return
    for (s in spans) setSpan(s, r.start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
}
