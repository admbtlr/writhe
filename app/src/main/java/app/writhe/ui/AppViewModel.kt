package app.writhe.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.writhe.data.DocItem
import app.writhe.data.DocStore
import app.writhe.data.Prefs
import app.writhe.data.Settings
import app.writhe.data.SortOrder
import app.writhe.data.extensionOf
import app.writhe.data.isTextName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed interface Screen {
    data object Welcome : Screen
    data object Browser : Screen
    data object Editor : Screen
    data object Settings : Screen
}

data class Folder(val docId: String, val name: String)

data class EditorUi(
    val item: DocItem,
    val loaded: Boolean = false,
    /** Changes whenever the editor must take its text from [AppViewModel.currentText]. */
    val loadToken: Int = 0,
    val showKeyboard: Boolean = false,
)

data class Stats(val words: Int = 0, val characters: Int = 0)

data class SearchHit(val item: DocItem, val path: String, val snippet: String?)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = Prefs(app)
    private val store = DocStore(app)
    val settings: StateFlow<Settings> = prefs.flow

    private val _screen = MutableStateFlow<Screen>(Screen.Welcome)
    val screen = _screen.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages = _messages.asSharedFlow()

    // ---- Library ------------------------------------------------------------------------

    private var treeUri: Uri? = null
    private val _folders = MutableStateFlow<List<Folder>>(emptyList())
    val folders = _folders.asStateFlow()
    private val _entries = MutableStateFlow<List<DocItem>>(emptyList())
    val entries = _entries.asStateFlow()
    private val _refreshing = MutableStateFlow(false)
    val refreshing = _refreshing.asStateFlow()
    private var listJob: Job? = null

    init {
        val saved = settings.value.rootUri?.let(Uri::parse)
        if (saved != null && hasPermission(saved)) openRoot(saved)
        viewModelScope.launch {
            settings.map { Triple(it.sort, it.onlyTextFiles, it.showHidden) }
                .distinctUntilChanged()
                .drop(1)
                .collect { refresh() }
        }
    }

    private fun hasPermission(uri: Uri) = getApplication<Application>().contentResolver
        .persistedUriPermissions.any { it.uri == uri && it.isReadPermission && it.isWritePermission }

    /** Called with the folder the user picked. */
    fun setRoot(uri: Uri) {
        val resolver = getApplication<Application>().contentResolver
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        try {
            resolver.takePersistableUriPermission(uri, flags)
        } catch (e: SecurityException) {
            say("Writhe wasn't given access to that folder")
            return
        }
        val old = treeUri
        if (old != null && old != uri) runCatching { resolver.releasePersistableUriPermission(old, flags) }
        updateSettings { it.copy(rootUri = uri.toString()) }
        openRoot(uri)
    }

    private fun openRoot(uri: Uri) {
        treeUri = uri
        val rootId = DocumentsContract.getTreeDocumentId(uri)
        _folders.value = listOf(Folder(rootId, ""))
        _entries.value = emptyList()
        _screen.value = Screen.Browser
        viewModelScope.launch {
            val name = io { store.item(uri, rootId, null)?.name } ?: "Library"
            _folders.value = listOf(Folder(rootId, name)) + _folders.value.drop(1)
        }
        refresh()
    }

    fun refresh(showIndicator: Boolean = false) {
        val tree = treeUri ?: return
        val folder = _folders.value.lastOrNull() ?: return
        listJob?.cancel()
        listJob = viewModelScope.launch {
            if (showIndicator) _refreshing.value = true
            try {
                val items = io { store.list(tree, folder.docId) }
                _entries.value = arrange(items)
            } catch (e: Exception) {
                say("Couldn't read this folder")
            } finally {
                _refreshing.value = false
            }
        }
    }

    private fun arrange(items: List<DocItem>): List<DocItem> {
        val s = settings.value
        val visible = items.filter { (s.showHidden || !it.isHidden) && (!s.onlyTextFiles || it.isDir || it.isText) }
        val byName = compareBy(String.CASE_INSENSITIVE_ORDER) { it: DocItem -> it.name }
        val files = when (s.sort) {
            SortOrder.NAME -> byName
            SortOrder.MODIFIED -> compareByDescending<DocItem> { it.lastModified }.then(byName)
        }
        return visible.filter { it.isDir }.sortedWith(byName) + visible.filter { !it.isDir }.sortedWith(files)
    }

    fun openFolder(item: DocItem) {
        _folders.value = _folders.value + Folder(item.docId, item.name)
        _entries.value = emptyList()
        refresh()
    }

    fun goUp(): Boolean {
        if (_folders.value.size <= 1) return false
        _folders.value = _folders.value.dropLast(1)
        refresh()
        return true
    }

    fun goToDepth(depth: Int) {
        if (depth >= _folders.value.size - 1) return
        _folders.value = _folders.value.take(depth + 1)
        refresh()
    }

    suspend fun listFolders(docId: String): List<DocItem> {
        val tree = treeUri ?: return emptyList()
        return runCatching { io { store.list(tree, docId) } }.getOrDefault(emptyList())
            .filter { it.isDir && (settings.value.showHidden || !it.isHidden) }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it: DocItem -> it.name })
    }

    val rootFolder: Folder? get() = _folders.value.firstOrNull()

    fun createNote(name: String) {
        val tree = treeUri ?: return
        val folder = _folders.value.lastOrNull() ?: return
        var fileName = cleanName(name).ifEmpty { "Untitled" }
        if (!isTextName(fileName)) fileName += ".md"
        viewModelScope.launch {
            val item = runCatching {
                io { store.createFile(tree, folder.docId, fileName)?.let { store.item(tree, it, folder.docId) } }
            }.getOrNull()
            if (item == null) {
                say("Couldn't create the note")
                return@launch
            }
            refresh()
            openEditor(item, showKeyboard = true)
        }
    }

    fun createFolder(name: String) {
        val tree = treeUri ?: return
        val folder = _folders.value.lastOrNull() ?: return
        val folderName = cleanName(name).ifEmpty { "New folder" }
        operation("Couldn't create the folder") { store.createFolder(tree, folder.docId, folderName) != null }
    }

    fun rename(item: DocItem, newName: String) {
        var name = cleanName(newName)
        if (name.isEmpty() || name == item.name) return
        // Renaming "Notes.md" to "Ideas" should give "Ideas.md".
        if (!item.isDir && isTextName(item.name) && !isTextName(name)) name += "." + extensionOf(item.name)
        operation("Couldn't rename “${item.name}”") { store.rename(item, name) }
    }

    fun delete(item: DocItem) = operation("Couldn't delete “${item.name}”") { store.delete(item) }

    fun move(item: DocItem, targetDocId: String) {
        if (targetDocId == item.parentDocId || targetDocId == item.docId) return
        operation("Couldn't move “${item.name}”") { store.move(item, targetDocId) }
    }

    private fun operation(failure: String, block: () -> Boolean) {
        viewModelScope.launch {
            val ok = runCatching { io(block) }.getOrDefault(false)
            if (!ok) say(failure)
            refresh()
        }
    }

    private fun cleanName(name: String) = name.trim().replace(Regex("[/\\\\:*?\"<>|\\u0000-\\u001f]"), "-")

    // ---- Editor -------------------------------------------------------------------------

    private val _editor = MutableStateFlow<EditorUi?>(null)
    val editor = _editor.asStateFlow()
    private val _stats = MutableStateFlow(Stats())
    val stats = _stats.asStateFlow()

    /** The latest text in the editor, which outlives the view (e.g. on rotation). */
    var currentText = ""
        private set
    var selection = 0
    private var dirty = false
    private var loadedModified = 0L
    private var saveJob: Job? = null
    private var statsJob: Job? = null
    private var loadToken = 0
    private val writeLock = Mutex()

    fun openEditor(item: DocItem, showKeyboard: Boolean = false) {
        flushAsync()
        _editor.value = EditorUi(item, loaded = false, loadToken = ++loadToken, showKeyboard = showKeyboard)
        _screen.value = Screen.Editor
        viewModelScope.launch {
            try {
                val (text, modified) = io { store.readText(item.uri) to store.lastModified(item.uri) }
                currentText = text
                selection = 0
                dirty = false
                loadedModified = modified
                updateStats(text)
                _editor.value = _editor.value?.takeIf { it.item == item }
                    ?.copy(loaded = true, loadToken = ++loadToken)
            } catch (e: Exception) {
                say("Couldn't open “${item.name}”")
                closeEditor()
            }
        }
    }

    fun onTextChanged(text: String) {
        if (text == currentText) return
        currentText = text
        dirty = true
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(SAVE_DELAY_MS)
            save()
        }
        statsJob?.cancel()
        statsJob = viewModelScope.launch {
            delay(300)
            updateStats(text)
        }
    }

    private suspend fun updateStats(text: String) {
        _stats.value = withContext(Dispatchers.Default) {
            Stats(words = WORD.findAll(text).count(), characters = text.length)
        }
    }

    private suspend fun save() {
        val item = _editor.value?.item ?: return
        writeLock.withLock {
            if (!dirty) return
            val text = currentText
            dirty = false
            try {
                io {
                    store.writeText(item.uri, text)
                    loadedModified = store.lastModified(item.uri)
                }
            } catch (e: Exception) {
                dirty = true
                say("Couldn't save “${item.name}”")
            }
        }
    }

    private fun flushAsync() {
        if (!dirty) return
        saveJob?.cancel()
        viewModelScope.launch { save() }
    }

    /** Saves right away, blocking; for when the app goes to the background and may be killed. */
    fun flushBlocking() {
        if (!dirty) return
        saveJob?.cancel()
        runBlocking { save() }
    }

    fun closeEditor() {
        flushAsync()
        _editor.value = null
        _screen.value = if (treeUri != null) Screen.Browser else Screen.Welcome
        refresh()
    }

    /** Back in the foreground: pick up changes Syncthing (or anything else) made meanwhile. */
    fun onForeground() {
        refresh()
        val ui = _editor.value ?: return
        if (!ui.loaded || dirty) return
        viewModelScope.launch {
            val modified = runCatching { io { store.lastModified(ui.item.uri) } }.getOrDefault(0L)
            if (modified <= loadedModified || dirty) return@launch
            val text = runCatching { io { store.readText(ui.item.uri) } }.getOrNull() ?: return@launch
            if (dirty) return@launch
            loadedModified = modified
            if (text != currentText) {
                currentText = text
                updateStats(text)
                _editor.value = _editor.value?.takeIf { it.item == ui.item }
                    ?.copy(loadToken = ++loadToken, showKeyboard = false)
            }
        }
    }

    // ---- Search -------------------------------------------------------------------------

    private val _results = MutableStateFlow<List<SearchHit>>(emptyList())
    val results = _results.asStateFlow()
    private val _searching = MutableStateFlow(false)
    val searching = _searching.asStateFlow()
    private var searchJob: Job? = null

    fun search(query: String, inContents: Boolean) {
        searchJob?.cancel()
        val q = query.trim()
        val tree = treeUri
        val root = rootFolder
        if (q.isEmpty() || tree == null || root == null) {
            _results.value = emptyList()
            _searching.value = false
            return
        }
        searchJob = viewModelScope.launch {
            delay(250)
            _searching.value = true
            _results.value = emptyList()
            val s = settings.value
            val hits = ArrayList<SearchHit>()
            try {
                withContext(Dispatchers.IO) {
                    val ctx = currentCoroutineContext()
                    store.walk(tree, root.docId, skipHidden = !s.showHidden) { item, path ->
                        if (!ctx.isActive) return@walk false
                        val visible = item.isDir || !s.onlyTextFiles || item.isText
                        var hit: SearchHit? = null
                        if (visible && item.name.contains(q, ignoreCase = true)) {
                            hit = SearchHit(item, path.joinToString(" / "), null)
                        } else if (inContents && item.isText && item.size < MAX_SEARCH_BYTES) {
                            val text = runCatching { store.readText(item.uri) }.getOrNull()
                            val at = text?.indexOf(q, ignoreCase = true) ?: -1
                            if (text != null && at >= 0) hit = SearchHit(item, path.joinToString(" / "), snippet(text, at, q.length))
                        }
                        if (hit != null) {
                            hits += hit
                            _results.value = hits.toList()
                        }
                        hits.size < MAX_RESULTS
                    }
                }
            } finally {
                _searching.value = false
            }
        }
    }

    private fun snippet(text: String, at: Int, length: Int): String {
        val a = maxOf(0, at - 40)
        val b = minOf(text.length, at + length + 80)
        val body = text.substring(a, b).replace(Regex("\\s+"), " ").trim()
        return (if (a > 0) "…" else "") + body + (if (b < text.length) "…" else "")
    }

    // ---- Misc ---------------------------------------------------------------------------

    fun updateSettings(change: (Settings) -> Settings) = prefs.update(change)

    fun showSettings() {
        _screen.value = Screen.Settings
    }

    fun closeSettings() {
        _screen.value = if (treeUri != null) Screen.Browser else Screen.Welcome
    }

    private fun say(message: String) {
        _messages.tryEmit(message)
    }

    private suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) { block() }

    override fun onCleared() {
        flushBlocking()
    }

    private companion object {
        const val SAVE_DELAY_MS = 800L
        const val MAX_RESULTS = 200
        const val MAX_SEARCH_BYTES = 2_000_000L
        val WORD = Regex("[\\p{L}\\p{N}][\\p{L}\\p{N}'’_-]*")
    }
}
