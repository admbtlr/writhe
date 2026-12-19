package app.writhe.ui.editor

import android.content.Context
import android.view.inputmethod.InputMethodManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.CenterFocusWeak
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.writhe.data.Settings
import app.writhe.data.displayName
import app.writhe.ui.AppViewModel
import app.writhe.ui.Stats
import app.writhe.ui.theme.LocalWritheColors
import app.writhe.ui.theme.editorTypeface

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditorScreen(vm: AppViewModel, settings: Settings) {
    val ui by vm.editor.collectAsStateWithLifecycle()
    val doc = ui ?: return
    val stats by vm.stats.collectAsStateWithLifecycle()
    val colors = LocalWritheColors.current
    val context = LocalContext.current

    val editText = remember {
        MarkdownEditText(context).apply {
            onTextChange = { vm.onTextChanged(it) }
            onSelection = { vm.selection = it }
        }
    }
    val scroller = remember { EditorScrollView(context, editText) }
    val typeface = remember(settings.font) { editorTypeface(context, settings.font) }
    val editorColors = remember(colors) { colors.forEditor() }

    BackHandler { vm.closeEditor() }

    LaunchedEffect(doc.loadToken) {
        if (!doc.loaded) return@LaunchedEffect
        editText.setDocument(vm.currentText, vm.selection)
        if (doc.showKeyboard) {
            editText.requestFocus()
            editText.post {
                val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                imm.showSoftInput(editText, InputMethodManager.SHOW_IMPLICIT)
            }
        }
    }

    var statsMode by rememberSaveable { mutableIntStateOf(0) }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background),
                navigationIcon = {
                    IconButton(onClick = { vm.closeEditor() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Column {
                        Text(
                            displayName(doc.item.name),
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            statsLabel(stats, statsMode),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.faded,
                            modifier = Modifier.clickable { statsMode = (statsMode + 1) % 3 },
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { vm.updateSettings { it.copy(focusMode = !it.focusMode) } }) {
                        Icon(
                            if (settings.focusMode) Icons.Filled.CenterFocusStrong else Icons.Filled.CenterFocusWeak,
                            contentDescription = "Focus mode",
                            tint = if (settings.focusMode) colors.accent else colors.faded,
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding(),
        ) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                AndroidView(
                    factory = { scroller },
                    modifier = Modifier.fillMaxHeight().widthIn(max = 720.dp).fillMaxWidth(),
                    update = { host ->
                        val view = host.editor
                        view.applyStyle(editorColors, typeface, settings.textSize, settings.lineSpacing)
                        view.focusMode = settings.focusMode
                    },
                )
            }
            if (WindowInsets.isImeVisible) FormatBar(editText)
        }
    }
}

private fun statsLabel(stats: Stats, mode: Int): String = when (mode) {
    0 -> if (stats.words == 1) "1 word" else "${stats.words} words"
    1 -> if (stats.characters == 1) "1 character" else "${stats.characters} characters"
    else -> {
        val minutes = (stats.words + 229) / 230
        if (minutes <= 1) "1 min read" else "$minutes min read"
    }
}

@Composable
private fun FormatBar(view: MarkdownEditText) {
    val colors = LocalWritheColors.current
    Column(Modifier.fillMaxWidth().background(colors.bar)) {
        HorizontalDivider(color = colors.divider)
        Row(
            Modifier
                .fillMaxWidth()
                .height(48.dp)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextTool("H", "Heading", fontWeight = FontWeight.Bold) { Formatting.cycleHeading(view) }
            TextTool("B", "Bold", fontWeight = FontWeight.Bold) { Formatting.wrap(view, "**") }
            TextTool("I", "Italic", fontStyle = FontStyle.Italic) { Formatting.wrap(view, "*") }
            TextTool("S", "Strikethrough", decoration = TextDecoration.LineThrough) { Formatting.wrap(view, "~~") }
            TextTool("`", "Code", family = FontFamily.Monospace) { Formatting.wrap(view, "`") }
            IconTool(Icons.Filled.Link, "Link") { Formatting.link(view) }
            IconTool(Icons.AutoMirrored.Filled.FormatListBulleted, "Bulleted list") { Formatting.toggleBullets(view) }
            IconTool(Icons.Outlined.CheckBox, "Checklist") { Formatting.toggleTask(view) }
            IconTool(Icons.Filled.FormatQuote, "Quote") { Formatting.toggleQuote(view) }
            IconTool(Icons.AutoMirrored.Filled.Undo, "Undo") { view.history.undo() }
            IconTool(Icons.AutoMirrored.Filled.Redo, "Redo") { view.history.redo() }
        }
    }
}

@Composable
private fun TextTool(
    label: String,
    description: String,
    fontWeight: FontWeight = FontWeight.Medium,
    fontStyle: FontStyle = FontStyle.Normal,
    decoration: TextDecoration? = null,
    family: FontFamily? = null,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick) {
        Text(
            label,
            fontSize = 18.sp,
            fontWeight = fontWeight,
            fontStyle = fontStyle,
            textDecoration = decoration,
            fontFamily = family ?: MaterialTheme.typography.bodyLarge.fontFamily,
            color = LocalWritheColors.current.quote,
            modifier = Modifier.padding(2.dp),
        )
    }
}

@Composable
private fun IconTool(icon: ImageVector, description: String, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(icon, contentDescription = description, tint = LocalWritheColors.current.quote, modifier = Modifier.size(22.dp))
    }
}
