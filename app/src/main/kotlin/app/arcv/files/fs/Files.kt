package app.arcv.files.fs

import androidx.compose.foundation.layout.size
import app.arcv.files.core.FileKind
import app.arcv.files.core.Kinds
import app.arcv.files.core.NoProgress
import app.arcv.files.core.Progress
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.security.MessageDigest

data class FileEntry(
    val file: File,
    val name: String,
    val isDir: Boolean,
    val size: Long,
    val modified: Long,
    val hidden: Boolean,
    val readable: Boolean,
    val writable: Boolean,
) {
    val path: String get() = file.absolutePath
    val ext: String = if (isDir) "" else Kinds.ext(name)
    val kind: FileKind = if (isDir) FileKind.FOLDER else Kinds.ofExt(ext)
}

class FsException(message: String) : IOException(message)

enum class SortKey { NAME, SIZE, DATE, KIND }
data class SortSpec(val key: SortKey = SortKey.NAME, val ascending: Boolean = true, val foldersFirst: Boolean = true)

object Lister {
    fun entryOf(f: File): FileEntry {
        val dir = f.isDirectory
        return FileEntry(f, f.name, dir, if (dir) -1L else f.length(), f.lastModified(), f.name.startsWith("."), f.canRead(), f.canWrite())
    }

    fun list(dir: File, showHidden: Boolean): List<FileEntry> {
        if (!dir.exists()) throw FsException("This folder no longer exists")
        if (!dir.isDirectory) throw FsException("Not a folder")
        val kids = dir.listFiles() ?: throw FsException(if (!dir.canRead()) "Permission denied" else "This folder can't be read")
        val out = ArrayList<FileEntry>(kids.size)
        for (k in kids) {
            if (!showHidden && k.name.startsWith(".")) continue
            if (k.name.endsWith(".arcvpart")) continue
            out.add(entryOf(k))
        }
        return out
    }

    fun childCount(dir: File, showHidden: Boolean): Int {
        val names = dir.list() ?: return -1
        return if (showHidden) names.size else names.count { !it.startsWith(".") }
    }
}

object Sorter {
    /** Natural order: "file2" before "file10", case-insensitive. */
    fun natural(a: String, b: String): Int {
        var i = 0
        var j = 0
        while (i < a.length && j < b.length) {
            val ca = a[i]
            val cb = b[j]
            if (ca.isDigit() && cb.isDigit()) {
                var si = i
                while (si < a.length && a[si] == '0') si++
                var sj = j
                while (sj < b.length && b[sj] == '0') sj++
                var ei = si
                while (ei < a.length && a[ei].isDigit()) ei++
                var ej = sj
                while (ej < b.length && b[ej].isDigit()) ej++
                val la = ei - si
                val lb = ej - sj
                if (la != lb) return la.compareTo(lb)
                val c = a.substring(si, ei).compareTo(b.substring(sj, ej))
                if (c != 0) return c
                i = ei
                j = ej
            } else {
                val c = ca.lowercaseChar().compareTo(cb.lowercaseChar())
                if (c != 0) return c
                i++
                j++
            }
        }
        return (a.length - i).compareTo(b.length - j)
    }

    fun sort(list: List<FileEntry>, spec: SortSpec): List<FileEntry> {
        val byKey: Comparator<FileEntry> = when (spec.key) {
            SortKey.NAME -> Comparator { a, b -> natural(a.name, b.name) }
            SortKey.SIZE -> Comparator { a, b -> if (a.isDir && b.isDir) natural(a.name, b.name) else a.size.compareTo(b.size) }
            SortKey.DATE -> Comparator { a, b -> a.modified.compareTo(b.modified) }
            SortKey.KIND -> Comparator { a, b ->
                val c = a.ext.compareTo(b.ext)
                if (c != 0) c else natural(a.name, b.name)
            }
        }
        val directed = if (spec.ascending) byKey else byKey.reversed()
        val cmp = Comparator<FileEntry> { a, b ->
            if (spec.foldersFirst && a.isDir != b.isDir) (if (a.isDir) -1 else 1) else directed.compare(a, b)
        }
        return list.sortedWith(cmp)
    }
}

object Hashing {
    fun digest(file: File, algos: List<String>, p: Progress = NoProgress): Map<String, String> {
        val mds = algos.map { MessageDigest.getInstance(it) }
        p.total(file.length(), 1)
        p.current(file.name)
        FileInputStream(file).use { input ->
            val buf = ByteArray(256 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                for (md in mds) md.update(buf, 0, n)
                p.bytes(n.toLong())
                p.check()
            }
        }
        p.itemDone()
        val out = LinkedHashMap<String, String>()
        for (i in algos.indices) out[algos[i]] = hex(mds[i].digest())
        return out
    }

    fun sha256(file: File, p: Progress = NoProgress): String = digest(file, listOf("SHA-256"), p).getValue("SHA-256")
    fun hex(b: ByteArray): String = b.joinToString("") { String.format("%02x", it) }
}
