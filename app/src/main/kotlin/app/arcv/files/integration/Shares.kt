package app.arcv.files.integration

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.compose.foundation.layout.size
import androidx.core.content.FileProvider
import app.arcv.files.core.Kinds
import java.io.File

object Shares {
    fun uri(ctx: Context, f: File): Uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", f)

    fun mimeOf(f: File): String = MimeTypeMap.getSingleton().getMimeTypeFromExtension(Kinds.ext(f.name)) ?: Kinds.mime(f.name)

    private fun start(ctx: Context, i: Intent): Boolean = try { ctx.startActivity(i); true } catch (e: Exception) { false }

    fun open(ctx: Context, f: File, chooser: Boolean = false): Boolean {
        val i = Intent(Intent.ACTION_VIEW).setDataAndType(uri(ctx, f), mimeOf(f)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        return start(ctx, if (chooser) Intent.createChooser(i, "Open with").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) else i)
    }

    fun share(ctx: Context, files: List<File>): Boolean {
        if (files.isEmpty()) return false
        val i = if (files.size == 1) Intent(Intent.ACTION_SEND).setType(mimeOf(files[0])).putExtra(Intent.EXTRA_STREAM, uri(ctx, files[0]))
        else Intent(Intent.ACTION_SEND_MULTIPLE).setType("*/*").putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(files.map { uri(ctx, it) }))
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return start(ctx, Intent.createChooser(i, "Share").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun displayName(ctx: Context, uri: Uri): String? = try {
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    } catch (e: Exception) { null }
}
