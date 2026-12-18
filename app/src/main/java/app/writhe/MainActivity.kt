package app.writhe

import android.content.Context
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.writhe.data.FontChoice
import app.writhe.ui.AppViewModel
import app.writhe.ui.Screen
import app.writhe.ui.browser.BrowserScreen
import app.writhe.ui.editor.EditorScreen
import app.writhe.ui.settings.SettingsScreen
import app.writhe.ui.theme.LocalWritheColors
import app.writhe.ui.theme.WritheTheme
import app.writhe.ui.theme.editorTypeface

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val settings by vm.settings.collectAsStateWithLifecycle()
            WritheTheme(settings.theme) { App(vm) }
        }
    }

    override fun onStart() {
        super.onStart()
        vm.onForeground()
    }

    override fun onStop() {
        vm.flushBlocking()
        super.onStop()
    }
}

@Composable
private fun App(vm: AppViewModel) {
    val screen by vm.screen.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val folders by vm.folders.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) vm.setRoot(uri)
    }
    LaunchedEffect(Unit) {
        vm.messages.collect { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
    }

    Surface(Modifier.fillMaxSize(), color = LocalWritheColors.current.background) {
        when (screen) {
            Screen.Welcome -> Welcome(onPick = { pickFolder.launch(null) })
            Screen.Browser -> BrowserScreen(vm, settings)
            Screen.Editor -> EditorScreen(vm, settings)
            Screen.Settings -> SettingsScreen(
                vm,
                settings,
                folderName = folders.firstOrNull()?.name.orEmpty(),
                onChangeFolder = { pickFolder.launch(null) },
            )
        }
    }
}

@Composable
private fun Welcome(onPick: () -> Unit) {
    val colors = LocalWritheColors.current
    val context = LocalContext.current
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.Start,
    ) {
        Text(
            "Writhe",
            fontFamily = FontFamily(editorTypeface(context, FontChoice.MONO)),
            fontSize = 40.sp,
            color = colors.text,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            "Pick a folder of Markdown files — your Syncthing folder, for example. " +
                "Writhe reads and writes the files in place, so they stay plain text.",
            style = MaterialTheme.typography.bodyLarge,
            color = colors.quote,
        )
        Spacer(Modifier.height(32.dp))
        Button(
            onClick = onPick,
            colors = ButtonDefaults.buttonColors(containerColor = colors.text, contentColor = colors.background),
        ) { Text("Choose folder") }
    }
}

object BuildConfigInfo {
    fun versionName(context: Context): String =
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: ""
}
