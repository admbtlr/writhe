package app.writhe.data

import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import java.io.IOException

private val TEXT_EXTENSIONS = setOf("md", "markdown", "mdown", "mkd", "txt", "text")

fun extensionOf(name: String): String = name.substringAfterLast('.', "").lowercase()

fun isTextName(name: String): Boolean = extensionOf(name) in TEXT_EXTENSIONS

/** The name shown in lists: Markdown files lose their extension, everything else keeps it. */
fun displayName(name: String): String =
    if (extensionOf(name) in setOf("md", "markdown")) name.substringBeforeLast('.') else name

/** A file or folder inside the folder tree the user picked. */
data class DocItem(
    val treeUri: Uri,
    val docId: String,
    val parentDocId: String?,
    val name: String,
    val isDir: Boolean,
    val lastModified: Long,
    val size: Long,
    val flags: Int,
) {
    val uri: Uri get() = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
    val isText: Boolean get() = !isDir && isTextName(name)
    val isHidden: Boolean get() = name.startsWith(".")
}

/**
 * File access through the Storage Access Framework. All calls block, so run them off the
 * main thread. Talks to DocumentsContract directly: it is much faster than DocumentFile
 * when listing folders.
 */
class DocStore(context: Context) {
    private val resolver = context.contentResolver

    private val projection = arrayOf(
        Document.COLUMN_DOCUMENT_ID,
        Document.COLUMN_DISPLAY_NAME,
        Document.COLUMN_MIME_TYPE,
        Document.COLUMN_LAST_MODIFIED,
        Document.COLUMN_SIZE,
        Document.COLUMN_FLAGS,
    )

    fun docUri(treeUri: Uri, docId: String): Uri =
        DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)

    fun item(treeUri: Uri, docId: String, parentDocId: String?): DocItem? {
        resolver.query(docUri(treeUri, docId), projection, null, null, null)?.use { c ->
            if (c.moveToFirst()) return read(c, treeUri, parentDocId)
        }
        return null
    }

    fun list(treeUri: Uri, parentDocId: String): List<DocItem> {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val out = ArrayList<DocItem>()
        resolver.query(children, projection, null, null, null)?.use { c ->
            while (c.moveToNext()) out += read(c, treeUri, parentDocId)
        }
        return out
    }

    private fun read(c: Cursor, treeUri: Uri, parentDocId: String?) = DocItem(
        treeUri = treeUri,
        docId = c.getString(0),
        parentDocId = parentDocId,
        name = c.getString(1) ?: "",
        isDir = c.getString(2) == Document.MIME_TYPE_DIR,
        lastModified = if (c.isNull(3)) 0L else c.getLong(3),
        size = if (c.isNull(4)) 0L else c.getLong(4),
        flags = if (c.isNull(5)) 0 else c.getInt(5),
    )

    fun lastModified(uri: Uri): Long {
        resolver.query(uri, arrayOf(Document.COLUMN_LAST_MODIFIED), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) return c.getLong(0)
        }
        return 0L
    }

    fun readText(uri: Uri): String =
        resolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
            ?: throw IOException("Cannot open file")

    fun writeText(uri: Uri, text: String) {
        // "wt" truncates; plain "w" can leave old bytes at the end on some providers.
        val out = resolver.openOutputStream(uri, "wt") ?: throw IOException("Cannot write file")
        out.use { it.write(text.toByteArray(Charsets.UTF_8)) }
    }

    /** Creates a file and returns its document id. */
    fun createFile(treeUri: Uri, parentDocId: String, name: String): String? {
        // octet-stream keeps the name exactly as given; a text MIME type can make the
        // provider append ".txt".
        val uri = DocumentsContract.createDocument(
            resolver, docUri(treeUri, parentDocId), "application/octet-stream", name,
        ) ?: return null
        return DocumentsContract.getDocumentId(uri)
    }

    fun createFolder(treeUri: Uri, parentDocId: String, name: String): String? {
        val uri = DocumentsContract.createDocument(
            resolver, docUri(treeUri, parentDocId), Document.MIME_TYPE_DIR, name,
        ) ?: return null
        return DocumentsContract.getDocumentId(uri)
    }

    fun rename(item: DocItem, newName: String): Boolean =
        DocumentsContract.renameDocument(resolver, item.uri, newName) != null

    fun delete(item: DocItem): Boolean = DocumentsContract.deleteDocument(resolver, item.uri)

    fun move(item: DocItem, targetDocId: String): Boolean {
        val parent = item.parentDocId ?: return false
        if (item.flags and Document.FLAG_SUPPORTS_MOVE != 0) {
            val moved = runCatching {
                DocumentsContract.moveDocument(
                    resolver, item.uri, docUri(item.treeUri, parent), docUri(item.treeUri, targetDocId),
                )
            }.getOrNull()
            if (moved != null) return true
        }
        // The provider can't move: copy, then delete the original.
        if (!copy(item, targetDocId)) return false
        return delete(item)
    }

    private fun copy(item: DocItem, targetDocId: String): Boolean {
        if (item.isDir) {
            val dirId = createFolder(item.treeUri, targetDocId, item.name) ?: return false
            return list(item.treeUri, item.docId).all { copy(it, dirId) }
        }
        val fileId = createFile(item.treeUri, targetDocId, item.name) ?: return false
        val input = resolver.openInputStream(item.uri) ?: return false
        val output = resolver.openOutputStream(docUri(item.treeUri, fileId), "wt") ?: return false
        input.use { i -> output.use { o -> i.copyTo(o) } }
        return true
    }

    /**
     * Visits every file and folder below [docId], depth first. [visit] receives each item and
     * the names of the folders leading to it, and returns false to stop the walk.
     */
    fun walk(
        treeUri: Uri,
        docId: String,
        skipHidden: Boolean,
        path: List<String> = emptyList(),
        visit: (DocItem, List<String>) -> Boolean,
    ): Boolean {
        val children = try {
            list(treeUri, docId)
        } catch (e: Exception) {
            return true
        }
        for (child in children) {
            if (skipHidden && child.isHidden) continue
            if (!visit(child, path)) return false
            if (child.isDir && !walk(treeUri, child.docId, skipHidden, path + child.name, visit)) return false
        }
        return true
    }
}
