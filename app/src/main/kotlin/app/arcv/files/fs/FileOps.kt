package app.arcv.files.fs

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import app.arcv.files.core.Conflicts
import app.arcv.files.core.Errors
import app.arcv.files.core.FileKind
import app.arcv.files.core.Names
import app.arcv.files.core.NoProgress
import app.arcv.files.core.OpResult
import app.arcv.files.core.Progress
import app.arcv.files.core.Resolution
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.io.RandomAccessFile
import java.nio.file.Files
import java.security.MessageDigest
import java.util.Properties
import java.util.UUID
import java.util.concurrent.CancellationException
import org.junit.Assert.fail

object FileOps {
    class Totals(val bytes: Long, val items: Int)

    fun isLink(f: File): Boolean = try { Files.isSymbolicLink(f.toPath()) } catch (e: Exception) { false }

    fun measure(files: List<File>): Totals {
        var bytes = 0L
        var items = 0
        val stack = ArrayDeque<File>()
        for (f in files) stack.addLast(f)
        while (stack.isNotEmpty()) {
            val f = stack.removeLast()
            if (isLink(f)) continue
            items++
            if (f.isDirectory) f.listFiles()?.forEach { stack.addLast(it) } else if (f.isFile) bytes += f.length()
        }
        return Totals(bytes, items)
    }

    /** Copies or moves [sources] into [destDir]. Never deletes a source before its copy is verified. */
    fun copy(sources: List<File>, destDir: File, move: Boolean, conflicts: Conflicts, p: Progress, verify: Boolean = false): OpResult {
        val res = OpResult()
        val t = measure(sources)
        p.total(t.bytes, t.items)
        if (!destDir.isDirectory) { res.fail(destDir.path, "Destination folder not found"); return res }
        val destCanon = destDir.canonicalFile
        val ctx = Ctx(conflicts, p, res, move, verify)
        for (src in sources) {
            p.check()
            try {
                if (src.isDirectory) {
                    val sc = src.canonicalFile
                    if (destCanon == sc || destCanon.path.startsWith(sc.path + File.separator)) {
                        res.fail(src.name, "A folder can't be copied into itself")
                        continue
                    }
                }
                if (move && src.absoluteFile.parentFile?.canonicalFile == destCanon) { res.skipped++; continue }
                ctx.transfer(src, File(destDir, src.name))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                res.fail(src.name, Errors.friendly(e))
            }
        }
        return res
    }

    private class Ctx(val conflicts: Conflicts, val p: Progress, val res: OpResult, val move: Boolean, val verify: Boolean) {
        fun skipProgress(src: File) {
            val t = measure(listOf(src))
            p.bytes(t.bytes)
            repeat(t.items) { p.itemDone() }
        }

        fun transfer(src: File, dstIn: File): Boolean {
            p.check()
            if (isLink(src)) { p.note("Skipped link: ${src.name}"); res.skipped++; return false }
            val isDir = src.isDirectory
            if (!isDir && !src.isFile) { p.note("Skipped special file: ${src.name}"); res.skipped++; return false }
            p.current(src.name)
            var dst = dstIn
            var merge = false
            if (dst.exists() || isLink(dst)) {
                when (conflicts.ask(dst.name, dst.isDirectory, isDir)) {
                    Resolution.CANCEL -> throw CancellationException("Cancelled")
                    Resolution.SKIP -> { skipProgress(src); res.skipped++; return false }
                    Resolution.KEEP_BOTH -> dst = File(dst.absoluteFile.parentFile, Names.uniqueIn(dst.absoluteFile.parentFile!!, dst.name))
                    Resolution.MERGE, Resolution.REPLACE -> if (isDir && dst.isDirectory) merge = true
                }
            }
            if (isDir) {
                if (!merge) {
                    if (move && !dst.exists() && src.renameTo(dst)) {
                        val t = measure(listOf(dst))
                        p.bytes(t.bytes)
                        repeat(t.items) { p.itemDone() }
                        res.done++
                        return true
                    }
                    if (!dst.mkdirs() && !dst.isDirectory) throw IOException("Can't create folder ${dst.name}")
                }
                val kids = src.listFiles() ?: throw IOException("Can't read folder ${src.name}")
                var all = true
                for (c in kids) if (!transfer(c, File(dst, c.name))) all = false
                dst.setLastModified(src.lastModified())
                p.itemDone()
                res.done++
                if (move && all) src.delete()
                return all
            }
            val len = src.length()
            if (move && !dst.exists() && src.renameTo(dst)) {
                p.bytes(len); p.itemDone(); res.done++; res.bytes += len
                return true
            }
            copyFile(src, dst, len)
            if (move && !src.delete()) throw IOException("Copied, but couldn't remove the original ${src.name}")
            p.itemDone(); res.done++; res.bytes += len
            return true
        }

        private fun copyFile(src: File, dst: File, len: Long) {
            val tmp = File(dst.absoluteFile.parentFile, dst.name + ".arcvpart")
            try {
                FileInputStream(src).use { input ->
                    FileOutputStream(tmp).use { out ->
                        val buf = ByteArray(256 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            p.bytes(n.toLong())
                            p.check()
                        }
                    }
                }
                if (tmp.length() != len) throw IOException("Size mismatch after copying ${src.name}")
                if (verify && Hashing.sha256(src) != Hashing.sha256(tmp)) throw IOException("Checksum mismatch after copying ${src.name}")
                if (dst.exists()) dst.delete()
                if (!tmp.renameTo(dst)) throw IOException("Couldn't finalize ${dst.name}")
                dst.setLastModified(src.lastModified())
            } catch (t: Throwable) {
                tmp.delete()
                throw t
            }
        }
    }

    fun delete(files: List<File>, p: Progress): OpResult {
        val res = OpResult()
        val t = measure(files)
        p.total(t.bytes, t.items)
        for (f in files) {
            p.check()
            try { deleteTree(f, p, res) } catch (e: CancellationException) { throw e } catch (e: Exception) { res.fail(f.name, Errors.friendly(e)) }
        }
        return res
    }

    private fun deleteTree(f: File, p: Progress, res: OpResult): Boolean {
        p.check()
        if (isLink(f)) {
            val ok = f.delete()
            p.itemDone()
            if (ok) res.done++ else res.fail(f.name, "Couldn't delete the link")
            return ok
        }
        if (f.isDirectory) {
            var ok = true
            f.listFiles()?.forEach { if (!deleteTree(it, p, res)) ok = false }
            if (ok) { ok = f.delete(); if (!ok) res.fail(f.name, "Couldn't delete folder") }
            p.itemDone()
            if (ok) res.done++
            return ok
        }
        val len = f.length()
        p.current(f.name)
        val ok = f.delete()
        p.bytes(len)
        p.itemDone()
        if (ok) { res.done++; res.bytes += len } else res.fail(f.name, "Couldn't delete (read-only or protected)")
        return ok
    }
}

data class TrashItem(
    val id: String, val name: String, val originalPath: String, val deletedAt: Long,
    val size: Long, val isDir: Boolean, val storedPath: String, val volumeRoot: String,
)

/** Per-volume trash at <volume>/.ARCV_Trash. Metadata is written before the file is moved; moves are renames (no data loss window). */
class Trash(private val roots: () -> List<File>) {
    companion object { const val DIR = ".ARCV_Trash" }

    private fun rootOf(f: File): File? {
        val c = f.absoluteFile.parentFile?.canonicalPath ?: return null
        return roots().map { it.canonicalFile }
            .filter { c == it.path || c.startsWith(it.path + File.separator) }
            .maxByOrNull { it.path.length }
    }

    private fun dirFor(f: File): File? {
        val root = rootOf(f) ?: return null
        val d = File(root, DIR)
        if (!d.isDirectory && !d.mkdirs()) return null
        File(d, "files").mkdirs()
        File(d, "info").mkdirs()
        val nm = File(d, ".nomedia")
        if (!nm.exists()) try { nm.createNewFile() } catch (e: IOException) { /* best effort */ }
        return d
    }

    fun available(f: File): Boolean = dirFor(f)?.canWrite() == true

    private fun infoFile(d: File, id: String) = File(File(d, "info"), "$id.info")
    private fun infoOf(item: TrashItem) = infoFile(File(item.volumeRoot, DIR), item.id)

    fun moveToTrash(f: File, p: Progress): TrashItem {
        val d = dirFor(f) ?: throw IOException("Trash isn't available on this storage")
        if (f.canonicalPath.startsWith(d.canonicalPath)) throw IOException("Already in Trash")
        val id = UUID.randomUUID().toString()
        val stored = File(File(d, "files"), id)
        val size = FileOps.measure(listOf(f)).bytes
        val item = TrashItem(id, f.name, f.absolutePath, System.currentTimeMillis(), size, f.isDirectory, stored.absolutePath, d.absoluteFile.parentFile!!.absolutePath)
        val pr = Properties()
        pr.setProperty("name", item.name)
        pr.setProperty("original", item.originalPath)
        pr.setProperty("deletedAt", item.deletedAt.toString())
        pr.setProperty("size", item.size.toString())
        pr.setProperty("dir", item.isDir.toString())
        OutputStreamWriter(FileOutputStream(infoFile(d, id)), Charsets.UTF_8).use { w -> pr.store(w, null) }
        if (!f.renameTo(stored)) {
            infoFile(d, id).delete()
            throw IOException("Couldn't move ${f.name} to Trash")
        }
        p.bytes(size)
        p.itemDone()
        return item
    }

    fun list(): List<TrashItem> {
        val out = ArrayList<TrashItem>()
        for (r in roots()) {
            val infos = File(File(r, DIR), "info").listFiles() ?: continue
            for (inf in infos) {
                if (!inf.name.endsWith(".info")) continue
                try {
                    val pr = Properties()
                    InputStreamReader(FileInputStream(inf), Charsets.UTF_8).use { rd -> pr.load(rd) }
                    val id = inf.name.removeSuffix(".info")
                    val stored = File(File(File(r, DIR), "files"), id)
                    if (!stored.exists()) { inf.delete(); continue }
                    out.add(TrashItem(id, pr.getProperty("name", id), pr.getProperty("original", ""), pr.getProperty("deletedAt", "0").toLong(),
                        pr.getProperty("size", "0").toLong(), pr.getProperty("dir", "false").toBoolean(), stored.absolutePath, r.absolutePath))
                } catch (e: Exception) { /* unreadable metadata: ignore entry */ }
            }
        }
        return out.sortedByDescending { it.deletedAt }
    }

    fun restore(item: TrashItem): File {
        val stored = File(item.storedPath)
        if (!stored.exists()) throw IOException("This item is no longer in Trash")
        val orig = File(item.originalPath)
        val parent = orig.absoluteFile.parentFile ?: throw IOException("Invalid original location")
        if (!parent.isDirectory && !parent.mkdirs()) throw IOException("The original folder can't be recreated")
        val target = if (orig.exists()) File(parent, Names.uniqueIn(parent, orig.name)) else orig
        if (!stored.renameTo(target)) throw IOException("Couldn't restore ${item.name}")
        infoOf(item).delete()
        return target
    }

    fun purge(item: TrashItem, p: Progress = NoProgress) {
        FileOps.delete(listOf(File(item.storedPath)), p)
        infoOf(item).delete()
    }

    fun purgeOlderThan(days: Int): Int {
        if (days <= 0) return 0
        val cutoff = System.currentTimeMillis() - days * 86_400_000L
        var n = 0
        for (i in list()) if (i.deletedAt < cutoff) { purge(i); n++ }
        return n
    }
}

data class SearchSpec(
    val root: File, val query: String, val kinds: Set<FileKind> = emptySet(), val includeHidden: Boolean = false,
    val minSize: Long = 0, val newerThan: Long = 0,
)

object Searcher {
    /** Iterative DFS; cancellable via [p]; never follows symlinked folders. Returns false when the result limit was reached. */
    fun run(spec: SearchSpec, limit: Int, onHit: (FileEntry) -> Unit, onScanned: (Int) -> Unit, p: Progress): Boolean {
        val glob = Names.glob(spec.query)
        val q = spec.query.trim()
        val stack = ArrayDeque<File>()
        stack.addLast(spec.root)
        var scanned = 0
        var hits = 0
        while (stack.isNotEmpty()) {
            p.check()
            val dir = stack.removeLast()
            val kids = dir.listFiles() ?: continue
            for (k in kids) {
                if (!spec.includeHidden && k.name.startsWith(".")) continue
                scanned++
                if (scanned % 200 == 0) onScanned(scanned)
                val isDir = k.isDirectory
                if (isDir && !FileOps.isLink(k)) stack.addLast(k)
                val nameOk = q.isEmpty() || (if (glob != null) glob.matches(k.name) else k.name.contains(q, ignoreCase = true))
                if (!nameOk) continue
                val e = Lister.entryOf(k)
                if (spec.kinds.isNotEmpty() && e.kind !in spec.kinds) continue
                if (!isDir && e.size < spec.minSize) continue
                if (spec.newerThan > 0 && e.modified < spec.newerThan) continue
                onHit(e)
                hits++
                if (hits >= limit) { onScanned(scanned); return false }
            }
        }
        onScanned(scanned)
        return true
    }
}

class AnalysisResult(
    val rootPath: String, val totalBytes: Long, val files: Int, val dirs: Int,
    val byKind: Map<FileKind, Long>, val largestFiles: List<FileEntry>, val largestFolders: List<Pair<String, Long>>,
)

object Analyzer {
    fun scan(root: File, topN: Int, onScanned: (Int) -> Unit, p: Progress): AnalysisResult {
        var total = 0L
        var files = 0
        var dirs = 0
        val byKind = HashMap<FileKind, Long>()
        val top = java.util.PriorityQueue<FileEntry>(topN + 1, compareBy<FileEntry> { it.size })
        val children = HashMap<String, Long>()
        val rootCanon = root.absolutePath
        val stack = ArrayDeque<File>()
        stack.addLast(root)
        var scanned = 0
        while (stack.isNotEmpty()) {
            p.check()
            val dir = stack.removeLast()
            val kids = dir.listFiles() ?: continue
            for (k in kids) {
                scanned++
                if (scanned % 300 == 0) onScanned(scanned)
                if (FileOps.isLink(k)) continue
                if (k.isDirectory) { dirs++; stack.addLast(k); continue }
                if (!k.isFile) continue
                val len = k.length()
                files++
                total += len
                val e = Lister.entryOf(k)
                byKind[e.kind] = (byKind[e.kind] ?: 0L) + len
                if (top.size < topN) top.add(e) else if (top.peek() != null && len > top.peek()!!.size) { top.poll(); top.add(e) }
                val rel = k.absolutePath.removePrefix(rootCanon).trimStart('/')
                val first = rel.substringBefore('/')
                if (rel.contains('/')) children[first] = (children[first] ?: 0L) + len
            }
        }
        onScanned(scanned)
        val folders = children.entries.sortedByDescending { it.value }.take(topN).map { File(root, it.key).absolutePath to it.value }
        return AnalysisResult(rootCanon, total, files, dirs, byKind, top.sortedByDescending { it.size }, folders)
    }
}

class DupGroup(val size: Long, val files: List<File>) {
    val wasted: Long get() = size * (files.size - 1)
}

object Duplicates {
    /** size -> partial hash (first+last 128 KiB) -> full SHA-256. Progress counts bytes of candidate files whose identity is settled. */
    fun find(root: File, minSize: Long, includeHidden: Boolean, onScanned: (Int) -> Unit, p: Progress): List<DupGroup> {
        val bySize = HashMap<Long, MutableList<File>>()
        val stack = ArrayDeque<File>()
        stack.addLast(root)
        var scanned = 0
        while (stack.isNotEmpty()) {
            p.check()
            val dir = stack.removeLast()
            val kids = dir.listFiles() ?: continue
            for (k in kids) {
                if (!includeHidden && k.name.startsWith(".")) continue
                scanned++
                if (scanned % 300 == 0) onScanned(scanned)
                if (FileOps.isLink(k)) continue
                if (k.isDirectory) { stack.addLast(k); continue }
                if (!k.isFile) continue
                val len = k.length()
                if (len >= minSize && len > 0) bySize.getOrPut(len) { ArrayList() }.add(k)
            }
        }
        onScanned(scanned)
        val cands = bySize.filter { it.value.size > 1 }
        var totalBytes = 0L
        var totalFiles = 0
        for ((s, l) in cands) { totalBytes += s * l.size; totalFiles += l.size }
        p.total(totalBytes, totalFiles)
        val out = ArrayList<DupGroup>()
        for ((size, list) in cands) {
            p.check()
            val byPartial = HashMap<String, MutableList<File>>()
            for (f in list) { p.check(); byPartial.getOrPut(partial(f, size)) { ArrayList() }.add(f) }
            for (pg in byPartial.values) {
                if (pg.size < 2) { p.bytes(size * pg.size); repeat(pg.size) { p.itemDone() }; continue }
                if (size <= 262_144) {
                    out.add(DupGroup(size, pg)); p.bytes(size * pg.size); repeat(pg.size) { p.itemDone() }; continue
                }
                val byFull = HashMap<String, MutableList<File>>()
                for (f in pg) {
                    p.check()
                    byFull.getOrPut(Hashing.sha256(f)) { ArrayList() }.add(f)
                    p.bytes(size); p.itemDone()
                }
                for (g in byFull.values) if (g.size > 1) out.add(DupGroup(size, g))
            }
        }
        return out.sortedByDescending { it.wasted }
    }

    private fun partial(f: File, size: Long): String {
        val md = MessageDigest.getInstance("SHA-256")
        RandomAccessFile(f, "r").use { raf ->
            val buf = ByteArray(131_072)
            val n1 = raf.read(buf)
            if (n1 > 0) md.update(buf, 0, n1)
            if (size > 262_144) {
                raf.seek(size - 131_072)
                val n2 = raf.read(buf)
                if (n2 > 0) md.update(buf, 0, n2)
            }
        }
        return Hashing.hex(md.digest())
    }
}
