package app.writhe.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class FontChoice(val label: String) {
    MONO("Mono"),
    DUO("Duo"),
    QUATTRO("Quattro"),
    SERIF("Serif"),
}

enum class SortOrder { NAME, MODIFIED }

data class Settings(
    val rootUri: String? = null,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val font: FontChoice = FontChoice.MONO,
    val textSize: Float = 18f,
    val lineSpacing: Float = 1.5f,
    val onlyTextFiles: Boolean = true,
    val showHidden: Boolean = false,
    val focusMode: Boolean = false,
    val sort: SortOrder = SortOrder.NAME,
)

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("writhe", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(load())
    val flow: StateFlow<Settings> = state.asStateFlow()

    fun update(change: (Settings) -> Settings) {
        val next = change(state.value)
        if (next == state.value) return
        state.value = next
        sp.edit()
            .putString("rootUri", next.rootUri)
            .putString("theme", next.theme.name)
            .putString("font", next.font.name)
            .putFloat("textSize", next.textSize)
            .putFloat("lineSpacing", next.lineSpacing)
            .putBoolean("onlyTextFiles", next.onlyTextFiles)
            .putBoolean("showHidden", next.showHidden)
            .putBoolean("focusMode", next.focusMode)
            .putString("sort", next.sort.name)
            .apply()
    }

    private fun load(): Settings {
        val d = Settings()
        return Settings(
            rootUri = sp.getString("rootUri", null),
            theme = enumOr(sp.getString("theme", null), d.theme),
            font = enumOr(sp.getString("font", null), d.font),
            textSize = sp.getFloat("textSize", d.textSize),
            lineSpacing = sp.getFloat("lineSpacing", d.lineSpacing),
            onlyTextFiles = sp.getBoolean("onlyTextFiles", d.onlyTextFiles),
            showHidden = sp.getBoolean("showHidden", d.showHidden),
            focusMode = sp.getBoolean("focusMode", d.focusMode),
            sort = enumOr(sp.getString("sort", null), d.sort),
        )
    }

    private inline fun <reified T : Enum<T>> enumOr(name: String?, default: T): T =
        enumValues<T>().firstOrNull { it.name == name } ?: default
}
