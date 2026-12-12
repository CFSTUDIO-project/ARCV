package app.arcv.files.fs

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import java.io.File

data class Volume(val label: String, val root: File, val primary: Boolean, val removable: Boolean) {
    val total: Long get() = root.totalSpace
    val free: Long get() = root.usableSpace
}

object Volumes {
    fun primaryRoot(): File = Environment.getExternalStorageDirectory()

    fun list(ctx: Context): List<Volume> {
        val primary = primaryRoot()
        val out = ArrayList<Volume>()
        out.add(Volume("Internal storage", primary, true, false))
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                val sm = ctx.getSystemService(StorageManager::class.java)
                for (v in sm.storageVolumes) {
                    val d = v.directory ?: continue
                    if (v.isPrimary || v.state != Environment.MEDIA_MOUNTED) continue
                    out.add(Volume(v.getDescription(ctx) ?: "SD card", d, false, v.isRemovable))
                }
            } else {
                for (f in ctx.getExternalFilesDirs(null)) {
                    if (f == null) continue
                    val s = f.absolutePath
                    val i = s.indexOf("/Android/data")
                    if (i <= 0) continue
                    val root = File(s.substring(0, i))
                    if (root.absolutePath != primary.absolutePath) out.add(Volume("SD card", root, false, true))
                }
            }
        } catch (e: Exception) { /* keep what we have */ }
        return out
    }

    /** Well-known folders on the primary volume that actually exist. */
    fun standardFolders(): List<Pair<String, File>> {
        val r = primaryRoot()
        return listOf("Downloads" to "Download", "Documents" to "Documents", "Pictures" to "Pictures", "Camera" to "DCIM", "Movies" to "Movies", "Music" to "Music")
            .map { it.first to File(r, it.second) }.filter { it.second.isDirectory }
    }
}

object Access {
    fun has(ctx: Context): Boolean =
        if (Build.VERSION.SDK_INT >= 30) Environment.isExternalStorageManager()
        else ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED &&
            (Build.VERSION.SDK_INT >= 29 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED)

    fun settingsIntent(ctx: Context): Intent =
        if (Build.VERSION.SDK_INT >= 30) Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${ctx.packageName}"))
        else Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))
}
