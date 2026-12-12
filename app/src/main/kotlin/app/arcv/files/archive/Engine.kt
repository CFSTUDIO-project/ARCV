package app.arcv.files.archive

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.arcv.files.core.Conflicts
import app.arcv.files.core.Errors
import app.arcv.files.core.Fmt
import app.arcv.files.core.Names
import app.arcv.files.core.OpResult
import app.arcv.files.core.Progress
import app.arcv.files.core.Resolution
import app.arcv.files.fs.FileOps
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.util.Locale
import java.util.concurrent.CancellationException
import net.lingala.zip4j.io.outputstream.ZipOutputStream
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.CompressionLevel
import net.lingala.zip4j.model.enums.CompressionMethod
import net.lingala.zip4j.model.enums.EncryptionMethod
import org.apache.commons.compress.archivers.sevenz.SevenZMethod
import org.apache.commons.compress.archivers.sevenz.SevenZMethodConfiguration
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorOutputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream
import org.apache.commons.compress.compressors.gzip.GzipParameters
import org.apache.commons.compress.compressors.lz4.FramedLZ4CompressorOutputStream
import org.apache.commons.compress.compressors.xz.XZCompressorOutputStream
import org.tukaani.xz.LZMA2Options

data class ExtractOptions(
    /** Archive paths to extract (folders include their contents). Null = everything. */
    val selected: Set<String>? = null,
    /** Folder inside the archive that becomes the destination root (what you were browsing). */
    val stripPrefix: String = "",
    val bombProtection: Boolean = true,
)

object ArchiveExtractor {
    private const val MIB = 1024L * 1024L

    fun extract(s: ArchiveSession, dest: File, o: ExtractOptions, conflicts: Conflicts, p: Progress): OpResult {
        if (!dest.isDirectory && !dest.mkdirs()) throw IOException("Can't create the destination folder")
        val wanted = o.selected?.map { ArchivePaths.norm(it) }?.toSet()
        fun isWanted(path: String): Boolean = wanted == null || wanted.any { w -> path == w || path.startsWith("$w/") }
        val sel = s.entries.filter { isWanted(it.path) }
        val unknown = sel.any { !it.isDir && it.size < 0 }
        val totalBytes = if (unknown) -1L else sel.filter { !it.isDir }.sumOf { it.size }
        p.total(totalBytes, sel.size)
        if (totalBytes > 0) {
            val free = dest.usableSpace
            if (totalBytes + 8 * MIB > free) throw ArchiveError.NoSpace("Needs ${Fmt.size(totalBytes)} but only ${Fmt.size(free)} is free")
        }
        val res = OpResult()
        val prefix = ArchivePaths.norm(o.stripPrefix)
        var sinceCheck = 0L
        s.visit(p) { e, stream ->
            p.check()
            if (!isWanted(e.path)) return@visit true
            var rel = e.path
            if (prefix.isNotEmpty()) {
                if (rel == prefix) return@visit true
                if (rel.startsWith("$prefix/")) rel = rel.substring(prefix.length + 1)
            }
            if (e.isLink) { p.note("Skipped link: ${e.path}"); res.skipped++; return@visit true }
            val target = Names.safeResolve(dest, rel)
            if (target == null) { res.fail(e.path, "Blocked: unsafe path"); return@visit true }
            p.current(e.name)
            if (e.isDir) { target.mkdirs(); p.itemDone(); return@visit true }
            if (o.bombProtection && e.packed > 0 && e.size >= 256 * MIB && e.size / e.packed > 2000) {
                throw ArchiveError.Bomb("${e.name} expands ${e.size / e.packed}× — extraction stopped (zip-bomb protection)")
            }
            var out: File = target
            if (out.exists()) {
                when (conflicts.ask(out.name, out.isDirectory, false)) {
                    Resolution.CANCEL -> throw CancellationException("Cancelled")
                    Resolution.SKIP -> { if (e.size > 0) p.bytes(e.size); p.itemDone(); res.skipped++; return@visit true }
                    Resolution.KEEP_BOTH -> out = File(out.absoluteFile.parentFile, Names.uniqueIn(out.absoluteFile.parentFile!!, out.name))
                    else -> {}
                }
            }
            out.absoluteFile.parentFile?.mkdirs()
            val tmp = File(out.absoluteFile.parentFile, out.name + ".arcvpart")
            var n = 0L
            try {
                FileOutputStream(tmp).use { os ->
                    val ins = stream ?: throw ArchiveError.Corrupt("${e.name}: no data")
                    val buf = ByteArray(128 * 1024)
                    while (true) {
                        val r = try { ins.read(buf) } catch (ex: IOException) { throw s.mapError(e, ex) }
                        if (r < 0) break
                        os.write(buf, 0, r)
                        n += r
                        sinceCheck += r
                        p.bytes(r.toLong())
                        p.check()
                        if (e.size >= 0 && n > e.size) throw ArchiveError.Corrupt("${e.name}: more data than declared")
                        if (sinceCheck > 32 * MIB) {
                            sinceCheck = 0
                            if (dest.usableSpace < 16 * MIB) throw ArchiveError.NoSpace("The destination is almost full")
                        }
                    }
                }
                if (e.size >= 0 && n != e.size) throw ArchiveError.Corrupt("${e.name}: size mismatch")
                if (out.exists()) out.delete()
                if (!tmp.renameTo(out)) throw IOException("Couldn't finalize ${out.name}")
                if (e.modified > 0) out.setLastModified(e.modified)
                res.done++
                res.bytes += n
            } catch (ex: CancellationException) {
                tmp.delete(); throw ex
            } catch (ex: ArchiveError) {
                tmp.delete()
                if (ex is ArchiveError.Corrupt) res.fail(e.path, ex.message ?: "Damaged data") else throw ex
            } catch (ex: IOException) {
                tmp.delete()
                val msg = Errors.friendly(ex)
                if (msg.startsWith("Not enough free space")) throw ArchiveError.NoSpace(msg)
                res.fail(e.path, msg)
            }
            p.itemDone()
            true
        }
        return res
    }
}

class TestResult(val tested: Int, val failures: List<String>, val completed: Boolean) {
    val ok: Boolean get() = completed && failures.isEmpty()
}

object ArchiveTester {
    /** Reads and decompresses every entry (CRC / stream checks run inside the codecs). OK only if everything was read. */
    fun test(s: ArchiveSession, p: Progress): TestResult {
        val unknown = s.entries.any { !it.isDir && it.size < 0 }
        p.total(if (unknown) -1L else s.entries.filter { !it.isDir }.sumOf { it.size }, s.entries.size)
        var tested = 0
        val fails = ArrayList<String>()
        var completed = true
        try {
            s.visit(p) { e, stream ->
                p.check()
                p.current(e.name)
                if (stream != null) {
                    try {
                        val buf = ByteArray(128 * 1024)
                        while (true) {
                            val r = stream.read(buf)
                            if (r < 0) break
                            p.bytes(r.toLong())
                            p.check()
                        }
                    } catch (ex: IOException) {
                        fails.add("${e.path} — ${s.mapError(e, ex).message}")
                    }
                }
                tested++
                p.itemDone()
                true
            }
        } catch (ex: CancellationException) {
            throw ex
        } catch (ex: IOException) {
            fails.add(ex.message ?: "Read error")
            completed = false
        }
        return TestResult(tested, fails, completed)
    }
}

enum class Level(val label: String) { STORE("Store"), FAST("Fast"), NORMAL("Normal"), MAX("Maximum"), ULTRA("Ultra") }

class PlanItem(val file: File, val name: String, val isDir: Boolean)

object ArchiveWriter {
    fun plan(sources: List<File>, keepStructure: Boolean, exclude: File?, p: Progress): List<PlanItem> {
        val items = ArrayList<PlanItem>()
        val used = HashSet<String>()
        val excl = try { exclude?.canonicalFile } catch (e: IOException) { null }
        fun flat(f: File): String {
            var n = f.name
            var i = 1
            while (!used.add(n)) { val (b, x) = Names.splitExt(f.name); n = "$b ($i)$x"; i++ }
            return n
        }
        for (src in sources) {
            if (FileOps.isLink(src)) { p.note("Skipped link: ${src.name}"); continue }
            if (src.isFile) { items.add(PlanItem(src, if (keepStructure) src.name else flat(src), false)); continue }
            if (!src.isDirectory) continue
            val stack = ArrayDeque<Pair<File, String>>()
            stack.addLast(src to src.name)
            while (stack.isNotEmpty()) {
                val (dir, rel) = stack.removeLast()
                val kids = dir.listFiles() ?: continue
                if (kids.isEmpty() && keepStructure) items.add(PlanItem(dir, "$rel/", true))
                for (k in kids) {
                    if (FileOps.isLink(k)) { p.note("Skipped link: ${k.name}"); continue }
                    if (excl != null && k.canonicalFile == excl) continue
                    if (k.isDirectory) stack.addLast(k to "$rel/${k.name}")
                    else if (k.isFile) items.add(PlanItem(k, if (keepStructure) "$rel/${k.name}" else flat(k), false))
                }
            }
        }
        items.sortBy { it.name }
        return items
    }

    fun create(sources: List<File>, dest: File, format: ArchiveFormat, level: Level, password: CharArray?, keepStructure: Boolean, p: Progress): OpResult {
        if (!format.canCreate) throw ArchiveError.Unsupported("${format.label} can't be created in this build")
        val res = OpResult()
        val items = plan(sources, keepStructure, dest, p)
        if (items.isEmpty()) throw IOException("Nothing to compress")
        if (format.single && (items.size != 1 || items[0].isDir)) throw IOException("${format.label} can only compress a single file")
        p.total(items.filter { !it.isDir }.sumOf { it.file.length() }, items.size)
        val tmp = File(dest.absoluteFile.parentFile, dest.name + ".arcvpart")
        try {
            when {
                format == ArchiveFormat.ZIP -> writeZip(items, tmp, level, password, p, res)
                format == ArchiveFormat.SEVEN_Z -> write7z(items, tmp, level, p)
                format.single -> writeSingle(items[0], tmp, format, level, p)
                else -> writeTar(items, tmp, format, level, p)
            }
            if (dest.exists()) dest.delete()
            if (!tmp.renameTo(dest)) throw IOException("Couldn't finalize ${dest.name}")
        } catch (t: Throwable) {
            tmp.delete()
            throw t
        }
        res.done = items.size
        res.bytes = dest.length()
        return res
    }

    private fun copyTo(file: File, sink: OutputStream, p: Progress) {
        FileInputStream(file).use { ins ->
            val buf = ByteArray(128 * 1024)
            while (true) {
                val n = ins.read(buf)
                if (n < 0) break
                sink.write(buf, 0, n)
                p.bytes(n.toLong())
                p.check()
            }
        }
    }

    private fun zipLevel(l: Level): CompressionLevel = try {
        CompressionLevel.valueOf(when (l) { Level.STORE -> "NO_COMPRESSION"; Level.FAST -> "FASTEST"; Level.NORMAL -> "NORMAL"; Level.MAX -> "MAXIMUM"; Level.ULTRA -> "ULTRA" })
    } catch (e: IllegalArgumentException) {
        CompressionLevel.FASTEST
    }

    private fun writeZip(items: List<PlanItem>, out: File, level: Level, password: CharArray?, p: Progress, res: OpResult) {
        val enc = password != null && password.isNotEmpty()
        val base = ZipParameters()
        base.setCompressionMethod(CompressionMethod.DEFLATE)
        base.setCompressionLevel(zipLevel(level))
        if (enc) {
            base.setEncryptFiles(true)
            base.setEncryptionMethod(EncryptionMethod.AES)
            base.setAesKeyStrength(AesKeyStrength.KEY_STRENGTH_256)
        }
        val os = FileOutputStream(out)
        val zos = if (password != null && password.isNotEmpty()) ZipOutputStream(os, password) else ZipOutputStream(os)
        zos.use { z ->
            for (item in items) {
                p.check()
                val zp = ZipParameters(base)
                zp.setFileNameInZip(item.name)
                zp.setLastModifiedFileTime(item.file.lastModified())
                if (item.isDir) {
                    zp.setEncryptFiles(false)
                    z.putNextEntry(zp)
                    z.closeEntry()
                    p.itemDone()
                    continue
                }
                p.current(item.file.name)
                z.putNextEntry(zp)
                try {
                    copyTo(item.file, z, p)
                } catch (e: IOException) {
                    res.fail(item.name, Errors.friendly(e))
                } finally {
                    z.closeEntry()
                }
                p.itemDone()
            }
        }
    }

    private fun write7z(items: List<PlanItem>, out: File, level: Level, p: Progress) {
        SevenZOutputFile(out).use { sz ->
            val m = if (level == Level.STORE) SevenZMethodConfiguration(SevenZMethod.COPY)
            // Pass LZMA2Options: commons-compress reads a bare number as the dictionary size, not as a preset.
            else SevenZMethodConfiguration(SevenZMethod.LZMA2, LZMA2Options(when (level) { Level.FAST -> 1; Level.NORMAL -> 5; Level.MAX -> 6; else -> 7 }))
            sz.setContentMethods(listOf(m))
            for (item in items) {
                p.check()
                p.current(item.file.name)
                val e = sz.createArchiveEntry(item.file, item.name.trimEnd('/'))
                sz.putArchiveEntry(e)
                if (!item.isDir) {
                    val sink = object : OutputStream() {
                        override fun write(b: Int) { sz.write(byteArrayOf(b.toByte())) }
                        override fun write(b: ByteArray, off: Int, len: Int) { sz.write(b, off, len) }
                    }
                    copyTo(item.file, sink, p)
                }
                sz.closeArchiveEntry()
                p.itemDone()
            }
            sz.finish()
        }
    }

    private fun compressor(fmt: ArchiveFormat, level: Level, sink: OutputStream): OutputStream = when (fmt) {
        ArchiveFormat.TAR_GZ, ArchiveFormat.GZ -> GzipCompressorOutputStream(sink, GzipParameters().also { it.setCompressionLevel(when (level) { Level.STORE -> 0; Level.FAST -> 1; Level.NORMAL -> 6; else -> 9 }) })
        ArchiveFormat.TAR_BZ2, ArchiveFormat.BZ2 -> BZip2CompressorOutputStream(sink, when (level) { Level.STORE, Level.FAST -> 1; Level.NORMAL -> 6; else -> 9 })
        ArchiveFormat.TAR_XZ, ArchiveFormat.XZ -> XZCompressorOutputStream(sink, when (level) { Level.STORE, Level.FAST -> 1; Level.NORMAL -> 5; Level.MAX -> 6; else -> 7 })
        ArchiveFormat.TAR_LZ4, ArchiveFormat.LZ4 -> FramedLZ4CompressorOutputStream(sink)
        else -> sink
    }

    private fun writeTar(items: List<PlanItem>, out: File, fmt: ArchiveFormat, level: Level, p: Progress) {
        val raw = BufferedOutputStream(FileOutputStream(out), 128 * 1024)
        TarArchiveOutputStream(compressor(fmt, level, raw)).use { tar ->
            tar.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
            tar.setBigNumberMode(TarArchiveOutputStream.BIGNUMBER_POSIX)
            for (item in items) {
                p.check()
                p.current(item.file.name)
                val entry = TarArchiveEntry(if (item.isDir && !item.name.endsWith("/")) item.name + "/" else item.name)
                if (!item.isDir) entry.setSize(item.file.length())
                entry.setModTime(item.file.lastModified())
                tar.putArchiveEntry(entry)
                if (!item.isDir) copyTo(item.file, tar, p)
                tar.closeArchiveEntry()
                p.itemDone()
            }
            tar.finish()
        }
    }

    private fun writeSingle(item: PlanItem, out: File, fmt: ArchiveFormat, level: Level, p: Progress) {
        val raw = BufferedOutputStream(FileOutputStream(out), 128 * 1024)
        compressor(fmt, level, raw).use { c ->
            p.current(item.file.name)
            copyTo(item.file, c, p)
        }
        p.itemDone()
    }
}

/** Raw split volumes (name.ext.001, .002, …) as produced by 7-Zip / HJSplit; works for every format. */
object Splitter {
    fun split(src: File, partSize: Long, p: Progress): List<File> {
        require(partSize >= 65_536) { "Volume size must be at least 64 KiB" }
        val parts = ArrayList<File>()
        p.total(src.length(), 0)
        var out: FileOutputStream? = null
        try {
            FileInputStream(src).use { ins ->
                val buf = ByteArray(256 * 1024)
                var idx = 1
                var inPart = 0L
                while (true) {
                    val n = ins.read(buf)
                    if (n < 0) break
                    var off = 0
                    while (off < n) {
                        if (out == null || inPart >= partSize) {
                            out?.close()
                            val f = File(src.absoluteFile.parentFile, String.format(Locale.US, "%s.%03d", src.name, idx++))
                            parts.add(f)
                            out = FileOutputStream(f)
                            inPart = 0
                        }
                        val chunk = minOf((n - off).toLong(), partSize - inPart).toInt()
                        out!!.write(buf, off, chunk)
                        off += chunk
                        inPart += chunk
                        p.bytes(chunk.toLong())
                        p.check()
                    }
                }
            }
            out?.close()
        } catch (t: Throwable) {
            try { out?.close() } catch (ignored: IOException) { }
            parts.forEach { it.delete() }
            throw t
        }
        src.delete()
        return parts
    }

    /** For "x.zip.001" returns [x.zip.001, x.zip.002, …] while consecutive parts exist; otherwise null. */
    fun partsOf(first: File): List<File>? {
        if (!first.name.endsWith(".001")) return null
        val base = first.name.removeSuffix(".001")
        val out = ArrayList<File>()
        var i = 1
        while (true) {
            val f = File(first.absoluteFile.parentFile, String.format(Locale.US, "%s.%03d", base, i))
            if (!f.isFile) break
            out.add(f)
            i++
        }
        return if (out.isEmpty()) null else out
    }

    fun join(parts: List<File>, out: File, p: Progress) {
        p.total(parts.sumOf { it.length() }, parts.size)
        try {
            FileOutputStream(out).use { os ->
                val buf = ByteArray(256 * 1024)
                for (part in parts) {
                    p.current(part.name)
                    FileInputStream(part).use { ins ->
                        while (true) {
                            val n = ins.read(buf)
                            if (n < 0) break
                            os.write(buf, 0, n)
                            p.bytes(n.toLong())
                            p.check()
                        }
                    }
                    p.itemDone()
                }
            }
        } catch (t: Throwable) {
            out.delete()
            throw t
        }
    }
}
