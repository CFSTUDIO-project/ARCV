package app.arcv.files.integration

import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract.Document
import android.provider.DocumentsContract.Root
import android.provider.DocumentsProvider
import app.arcv.files.R
import app.arcv.files.core.Names
import app.arcv.files.core.NoProgress
import app.arcv.files.fs.Access
import app.arcv.files.fs.FileOps
import app.arcv.files.fs.Trash
import app.arcv.files.fs.Volumes
import java.io.File
import java.io.FileNotFoundException

/**
 * Exposes shared storage in the system document picker (SAF). Every document id is an absolute path and is
 * validated against the real storage volumes, so other apps can never reach outside shared storage.
 */
class ArcvDocumentsProvider : DocumentsProvider() {
    private val rootCols = arrayOf(Root.COLUMN_ROOT_ID, Root.COLUMN_TITLE, Root.COLUMN_ICON, Root.COLUMN_FLAGS, Root.COLUMN_DOCUMENT_ID, Root.COLUMN_AVAILABLE_BYTES, Root.COLUMN_SUMMARY)
    private val docCols = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_SIZE, Document.COLUMN_MIME_TYPE, Document.COLUMN_LAST_MODIFIED, Document.COLUMN_FLAGS)

    override fun onCreate(): Boolean = true

    private fun ctx(): Context = context ?: throw IllegalStateException("No context")

    private fun guard(id: String): File {
        if (!Access.has(ctx())) throw SecurityException("All files access is not granted")
        val f = File(id).canonicalFile
        val ok = Volumes.list(ctx()).any { v -> val r = v.root.canonicalPath; f.path == r || f.path.startsWith(r + File.separator) }
        if (!ok) throw SecurityException("Outside shared storage")
        return f
    }

    override fun queryRoots(projection: Array<out String>?): Cursor {
        val c = MatrixCursor(projection ?: rootCols)
        if (!Access.has(ctx())) return c
        for ((i, v) in Volumes.list(ctx()).withIndex()) {
            c.newRow().apply {
                add(Root.COLUMN_ROOT_ID, "vol$i")
                add(Root.COLUMN_TITLE, "ARCV · " + v.label)
                add(Root.COLUMN_ICON, R.mipmap.ic_launcher)
                add(Root.COLUMN_FLAGS, Root.FLAG_SUPPORTS_CREATE or Root.FLAG_SUPPORTS_IS_CHILD or Root.FLAG_LOCAL_ONLY)
                add(Root.COLUMN_DOCUMENT_ID, v.root.absolutePath)
                add(Root.COLUMN_AVAILABLE_BYTES, v.free)
                add(Root.COLUMN_SUMMARY, "Files on this device")
            }
        }
        return c
    }

    private fun include(c: MatrixCursor, f: File) {
        val dir = f.isDirectory
        var flags = 0
        if (f.canWrite()) {
            flags = flags or (if (dir) Document.FLAG_DIR_SUPPORTS_CREATE else Document.FLAG_SUPPORTS_WRITE)
            flags = flags or Document.FLAG_SUPPORTS_DELETE or Document.FLAG_SUPPORTS_RENAME
        }
        c.newRow().apply {
            add(Document.COLUMN_DOCUMENT_ID, f.absolutePath)
            add(Document.COLUMN_DISPLAY_NAME, f.name.ifEmpty { "Storage" })
            add(Document.COLUMN_SIZE, if (dir) 0L else f.length())
            add(Document.COLUMN_MIME_TYPE, if (dir) Document.MIME_TYPE_DIR else Shares.mimeOf(f))
            add(Document.COLUMN_LAST_MODIFIED, f.lastModified())
            add(Document.COLUMN_FLAGS, flags)
        }
    }

    override fun queryDocument(documentId: String, projection: Array<out String>?): Cursor {
        val c = MatrixCursor(projection ?: docCols)
        include(c, guard(documentId))
        return c
    }

    override fun queryChildDocuments(parentDocumentId: String, projection: Array<out String>?, sortOrder: String?): Cursor {
        val c = MatrixCursor(projection ?: docCols)
        val dir = guard(parentDocumentId)
        dir.listFiles()?.forEach { if (!it.name.endsWith(".arcvpart") && it.name != Trash.DIR) include(c, it) }
        return c
    }

    override fun openDocument(documentId: String, mode: String, signal: CancellationSignal?): ParcelFileDescriptor =
        ParcelFileDescriptor.open(guard(documentId), ParcelFileDescriptor.parseMode(mode))

    override fun createDocument(parentDocumentId: String, mimeType: String, displayName: String): String {
        val parent = guard(parentDocumentId)
        val clean = displayName.replace(Regex("[/\\\\:*?\"<>|]"), "_").ifBlank { "untitled" }
        val f = File(parent, Names.uniqueIn(parent, clean))
        val ok = if (mimeType == Document.MIME_TYPE_DIR) f.mkdirs() else f.createNewFile()
        if (!ok) throw FileNotFoundException("Couldn't create $clean")
        return f.absolutePath
    }

    override fun deleteDocument(documentId: String) {
        val f = guard(documentId)
        if (FileOps.delete(listOf(f), NoProgress).failures.isNotEmpty()) throw FileNotFoundException("Couldn't delete ${f.name}")
    }

    override fun renameDocument(documentId: String, displayName: String): String {
        val f = guard(documentId)
        val t = File(f.absoluteFile.parentFile, displayName)
        if (Names.validate(displayName) != null || t.exists() || !f.renameTo(t)) throw FileNotFoundException("Couldn't rename ${f.name}")
        return t.absolutePath
    }

    override fun isChildDocument(parentDocumentId: String, documentId: String): Boolean = try {
        guard(documentId).path.startsWith(guard(parentDocumentId).path + File.separator)
    } catch (e: Exception) { false }
}
