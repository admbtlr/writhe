package app.writhe.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.writhe.BuildConfigInfo
import app.writhe.data.FontChoice
import app.writhe.data.Settings
import app.writhe.data.ThemeMode
import app.writhe.ui.AppViewModel
import app.writhe.ui.theme.LocalWritheColors
import app.writhe.ui.theme.editorTypeface
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(vm: AppViewModel, settings: Settings, folderName: String, onChangeFolder: () -> Unit) {
    val colors = LocalWritheColors.current
    val context = LocalContext.current
    BackHandler { vm.closeSettings() }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background),
                navigationIcon = {
                    IconButton(onClick = { vm.closeSettings() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
                title = { Text("Settings") },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            Section("Appearance")
            Label("Theme")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((mode, label) in listOf(ThemeMode.SYSTEM to "System", ThemeMode.LIGHT to "Light", ThemeMode.DARK to "Dark")) {
                    FilterChip(
                        selected = settings.theme == mode,
                        onClick = { vm.updateSettings { it.copy(theme = mode) } },
                        label = { Text(label) },
                    )
                }
            }

            Label("Font")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (font in FontChoice.entries) {
                    val family = remember(font) { FontFamily(editorTypeface(context, font)) }
                    FilterChip(
                        selected = settings.font == font,
                        onClick = { vm.updateSettings { it.copy(font = font) } },
                        label = { Text(font.label, fontFamily = family) },
                    )
                }
            }

            Label("Text size: ${settings.textSize.roundToInt()}")
            Slider(
                value = settings.textSize,
                onValueChange = { v -> vm.updateSettings { it.copy(textSize = v.roundToInt().toFloat()) } },
                valueRange = 13f..28f,
                steps = 14,
                colors = SliderDefaults.colors(thumbColor = colors.accent, activeTrackColor = colors.accent),
            )

            Label("Line spacing: ${"%.1f".format(settings.lineSpacing)}")
            Slider(
                value = settings.lineSpacing,
                onValueChange = { v -> vm.updateSettings { it.copy(lineSpacing = (v * 10).roundToInt() / 10f) } },
                valueRange = 1.0f..2.2f,
                steps = 11,
                colors = SliderDefaults.colors(thumbColor = colors.accent, activeTrackColor = colors.accent),
            )

            Preview(settings)

            Section("Writing")
            Toggle(
                "Focus mode",
                "Fade everything except the paragraph you're writing",
                settings.focusMode,
            ) { v -> vm.updateSettings { it.copy(focusMode = v) } }

            Section("Library")
            Toggle(
                "Only Markdown and text files",
                "Hide images, PDFs and other files",
                settings.onlyTextFiles,
            ) { v -> vm.updateSettings { it.copy(onlyTextFiles = v) } }
            Toggle(
                "Show hidden files",
                "Files and folders starting with a dot, like Syncthing's .stversions",
                settings.showHidden,
            ) { v -> vm.updateSettings { it.copy(showHidden = v) } }
            Row(
                Modifier.fillMaxWidth().clickable(onClick = onChangeFolder).padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Library folder", style = MaterialTheme.typography.bodyLarge)
                    Text(folderName.ifEmpty { "None" }, style = MaterialTheme.typography.bodySmall, color = colors.faded)
                }
                Text("Change", color = colors.accent, style = MaterialTheme.typography.labelLarge)
            }

            Section("About")
            Text(
                "Writhe ${BuildConfigInfo.versionName(context)}\n" +
                    "Fonts: iA Writer Mono, Duo and Quattro by Information Architects, SIL Open Font License 1.1.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.faded,
            )
            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
private fun Preview(settings: Settings) {
    val colors = LocalWritheColors.current
    val context = LocalContext.current
    val family = remember(settings.font) { FontFamily(editorTypeface(context, settings.font)) }
    Text(
        "The quick brown fox jumps over the lazy dog. It writes in plain text, and the words stay yours.",
        fontFamily = family,
        fontSize = settings.textSize.sp,
        lineHeight = (settings.textSize * settings.lineSpacing).sp,
        color = colors.text,
        modifier = Modifier.padding(vertical = 12.dp),
    )
}

@Composable
private fun Section(title: String) {
    Spacer(Modifier.height(16.dp))
    Text(title.uppercase(), style = MaterialTheme.typography.labelMedium, color = LocalWritheColors.current.accent)
    Spacer(Modifier.height(4.dp))
    HorizontalDivider(color = LocalWritheColors.current.divider)
}

@Composable
private fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
}

@Composable
private fun Toggle(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val colors = LocalWritheColors.current
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.faded)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = colors.accent),
        )
    }
}
