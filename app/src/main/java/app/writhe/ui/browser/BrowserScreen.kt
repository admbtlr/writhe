package app.writhe.ui.browser

import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.writhe.data.DocItem
import app.writhe.data.Settings
import app.writhe.data.SortOrder
import app.writhe.data.displayName
import app.writhe.ui.AppViewModel
import app.writhe.ui.Folder
import app.writhe.ui.SearchHit
import app.writhe.ui.theme.LocalWritheColors

private sealed interface Dialog {
    data object NewNote : Dialog
    data object NewFolder : Dialog
    data class Rename(val item: DocItem) : Dialog
    data class Move(val item: DocItem) : Dialog
    data class Delete(val item: DocItem) : Dialog
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserScreen(vm: AppViewModel, settings: Settings) {
    val folders by vm.folders.collectAsStateWithLifecycle()
    val entries by vm.entries.collectAsStateWithLifecycle()
    val refreshing by vm.refreshing.collectAsStateWithLifecycle()
    val results by vm.results.collectAsStateWithLifecycle()
    val searching by vm.searching.collectAsStateWithLifecycle()
    val colors = LocalWritheColors.current

    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var inContents by rememberSaveable { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<Dialog?>(null) }
    var fabMenu by remember { mutableStateOf(false) }

    fun closeSearch() {
        searchOpen = false
        query = ""
        vm.search("", false)
    }

    BackHandler(enabled = searchOpen || folders.size > 1) {
        if (searchOpen) closeSearch() else vm.goUp()
    }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            if (searchOpen) {
                SearchBar(
                    query = query,
                    inContents = inContents,
                    onQuery = { query = it; vm.search(it, inContents) },
                    onInContents = { inContents = it; vm.search(query, it) },
                    onClose = ::closeSearch,
                )
            } else {
                LibraryBar(vm, folders, settings, onSearch = { searchOpen = true })
            }
        },
        floatingActionButton = {
            if (!searchOpen) {
                Box {
                    FloatingActionButton(
                        onClick = { fabMenu = true },
                        containerColor = colors.text,
                        contentColor = colors.background,
                    ) { Icon(Icons.Filled.Add, contentDescription = "New") }
                    DropdownMenu(expanded = fabMenu, onDismissRequest = { fabMenu = false }) {
                        DropdownMenuItem(
                            text = { Text("New note") },
                            leadingIcon = { Icon(Icons.Outlined.Description, null) },
                            onClick = { fabMenu = false; dialog = Dialog.NewNote },
                        )
                        DropdownMenuItem(
                            text = { Text("New folder") },
                            leadingIcon = { Icon(Icons.Outlined.CreateNewFolder, null) },
                            onClick = { fabMenu = false; dialog = Dialog.NewFolder },
                        )
                    }
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            if (searchOpen && query.isNotBlank()) {
                SearchResults(results, searching, onOpen = { hit ->
                    if (hit.item.isDir) {
                        closeSearch()
                        vm.goToDepth(0)
                        vm.openFolder(hit.item)
                    } else {
                        vm.openEditor(hit.item)
                    }
                })
            } else {
                PullToRefreshBox(
                    isRefreshing = refreshing,
                    onRefresh = { vm.refresh(showIndicator = true) },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    if (entries.isEmpty()) {
                        EmptyFolder()
                    } else {
                        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
                            items(entries, key = { it.docId }) { item ->
                                EntryRow(
                                    item = item,
                                    onOpen = { if (item.isDir) vm.openFolder(item) else vm.openEditor(item) },
                                    onRename = { dialog = Dialog.Rename(item) },
                                    onMove = { dialog = Dialog.Move(item) },
                                    onDelete = { dialog = Dialog.Delete(item) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    when (val d = dialog) {
        null -> {}
        Dialog.NewNote -> NameDialog("New note", "", "Untitled", "Create", onDismiss = { dialog = null }) {
            dialog = null
            vm.createNote(it)
        }
        Dialog.NewFolder -> NameDialog("New folder", "", "Folder name", "Create", onDismiss = { dialog = null }) {
            dialog = null
            vm.createFolder(it)
        }
        is Dialog.Rename -> NameDialog("Rename", d.item.name, "", "Rename", onDismiss = { dialog = null }) {
            dialog = null
            vm.rename(d.item, it)
        }
        is Dialog.Delete -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Delete “${displayName(d.item.name)}”?") },
            text = {
                Text(if (d.item.isDir) "The folder and everything in it will be deleted." else "The file will be deleted.")
            },
            confirmButton = {
                TextButton(onClick = { dialog = null; vm.delete(d.item) }) { Text("Delete", color = Color(0xFFD9534F)) }
            },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text("Cancel") } },
        )
        is Dialog.Move -> MoveDialog(vm, d.item, onDismiss = { dialog = null })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryBar(vm: AppViewModel, folders: List<Folder>, settings: Settings, onSearch: () -> Unit) {
    val colors = LocalWritheColors.current
    var menu by remember { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background),
        navigationIcon = {
            if (folders.size > 1) {
                IconButton(onClick = { vm.goUp() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Up") }
            }
        },
        title = {
            Column {
                Text(folders.lastOrNull()?.name.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (folders.size > 1) Breadcrumbs(folders, onPick = vm::goToDepth)
            }
        },
        actions = {
            IconButton(onClick = onSearch) { Icon(Icons.Filled.Search, "Search") }
            Box {
                IconButton(onClick = { sortMenu = true }) { Icon(Icons.AutoMirrored.Filled.Sort, "Sort") }
                DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                    SortItem("Name", settings.sort == SortOrder.NAME) {
                        sortMenu = false
                        vm.updateSettings { it.copy(sort = SortOrder.NAME) }
                    }
                    SortItem("Last modified", settings.sort == SortOrder.MODIFIED) {
                        sortMenu = false
                        vm.updateSettings { it.copy(sort = SortOrder.MODIFIED) }
                    }
                }
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text("Settings") },
                        leadingIcon = { Icon(Icons.Outlined.Settings, null) },
                        onClick = { menu = false; vm.showSettings() },
                    )
                }
            }
        },
    )
}

@Composable
private fun SortItem(label: String, selected: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label, color = if (selected) LocalWritheColors.current.accent else Color.Unspecified) },
        onClick = onClick,
    )
}

@Composable
private fun Breadcrumbs(folders: List<Folder>, onPick: (Int) -> Unit) {
    val colors = LocalWritheColors.current
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        folders.dropLast(1).forEachIndexed { i, f ->
            Text(
                f.name,
                style = MaterialTheme.typography.labelSmall,
                color = colors.faded,
                modifier = Modifier.clickable { onPick(i) },
            )
            Text(" / ", style = MaterialTheme.typography.labelSmall, color = colors.faded)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EntryRow(
    item: DocItem,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = LocalWritheColors.current
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onOpen, onLongClick = { menu = true })
            .padding(start = 20.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (item.isDir) Icons.Outlined.Folder else Icons.Outlined.Description,
            contentDescription = null,
            tint = if (item.isDir) colors.accent else colors.faded,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                if (item.isDir) item.name else displayName(item.name),
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!item.isDir && item.lastModified > 0) {
                Text(
                    DateUtils.getRelativeTimeSpanString(
                        item.lastModified, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS,
                    ).toString(),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.faded,
                )
            }
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "Options", tint = colors.faded) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Rename") }, onClick = { menu = false; onRename() })
                DropdownMenuItem(text = { Text("Move") }, onClick = { menu = false; onMove() })
                DropdownMenuItem(text = { Text("Delete") }, onClick = { menu = false; onDelete() })
            }
        }
    }
}

@Composable
private fun EmptyFolder() {
    // Scrollable so pull-to-refresh still works on an empty folder.
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Text(
                "Nothing here yet.\nTap + to start writing.",
                style = MaterialTheme.typography.bodyMedium,
                color = LocalWritheColors.current.faded,
                modifier = Modifier.fillMaxWidth().padding(top = 96.dp, start = 32.dp, end = 32.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchBar(
    query: String,
    inContents: Boolean,
    onQuery: (String) -> Unit,
    onInContents: (Boolean) -> Unit,
    onClose: () -> Unit,
) {
    val colors = LocalWritheColors.current
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Column(Modifier.fillMaxWidth().padding(top = 0.dp)) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background),
            navigationIcon = {
                IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Close search") }
            },
            title = {
                TextField(
                    value = query,
                    onValueChange = onQuery,
                    placeholder = { Text("Search") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
            },
            actions = {
                if (query.isNotEmpty()) IconButton(onClick = { onQuery("") }) { Icon(Icons.Filled.Close, "Clear") }
            },
        )
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !inContents, onClick = { onInContents(false) }, label = { Text("File names") })
            FilterChip(selected = inContents, onClick = { onInContents(true) }, label = { Text("File contents") })
        }
    }
}

@Composable
private fun SearchResults(results: List<SearchHit>, searching: Boolean, onOpen: (SearchHit) -> Unit) {
    val colors = LocalWritheColors.current
    Column(Modifier.fillMaxSize()) {
        if (searching) LinearProgressIndicator(Modifier.fillMaxWidth(), color = colors.accent)
        if (results.isEmpty() && !searching) {
            Text(
                "No matches",
                color = colors.faded,
                modifier = Modifier.fillMaxWidth().padding(32.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(results, key = { it.item.docId }) { hit ->
                Row(
                    Modifier.fillMaxWidth().clickable { onOpen(hit) }.padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        if (hit.item.isDir) Icons.Outlined.Folder else Icons.Outlined.Description,
                        contentDescription = null,
                        tint = if (hit.item.isDir) colors.accent else colors.faded,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(16.dp))
                    Column {
                        Text(displayName(hit.item.name), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (hit.path.isNotEmpty()) {
                            Text(hit.path, style = MaterialTheme.typography.labelSmall, color = colors.faded, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        hit.snippet?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = colors.quote, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NameDialog(
    title: String,
    initial: String,
    placeholder: String,
    confirm: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    // Select the name without its extension, so typing replaces just that.
    val baseEnd = initial.lastIndexOf('.').takeIf { it > 0 } ?: initial.length
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, baseEnd))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                placeholder = { Text(placeholder) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { onConfirm(value.text) }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        confirmButton = { TextButton(onClick = { onConfirm(value.text) }) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun MoveDialog(vm: AppViewModel, item: DocItem, onDismiss: () -> Unit) {
    val colors = LocalWritheColors.current
    val root = vm.rootFolder ?: return
    var path by remember { mutableStateOf(listOf(root)) }
    var subfolders by remember { mutableStateOf<List<DocItem>?>(null) }
    LaunchedEffect(path) {
        subfolders = null
        subfolders = vm.listFolders(path.last().docId).filter { it.docId != item.docId }
    }
    val here = path.last().docId
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Move “${displayName(item.name)}”") },
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (path.size > 1) {
                        IconButton(onClick = { path = path.dropLast(1) }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Up") }
                    }
                    Text(
                        path.joinToString(" / ") { it.name },
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.quote,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val list = subfolders
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    if (list != null && list.isEmpty()) {
                        item { Text("No folders inside", color = colors.faded, modifier = Modifier.padding(vertical = 12.dp)) }
                    }
                    items(list.orEmpty(), key = { it.docId }) { folder ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { path = path + Folder(folder.docId, folder.name) }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Outlined.Folder, null, tint = colors.accent, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(12.dp))
                            Text(folder.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = here != item.parentDocId, onClick = { onDismiss(); vm.move(item, here) }) {
                Text("Move here")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
