package app.arcv.files.archive

import androidx.compose.foundation.layout.size
import app.arcv.files.core.NoProgress
import app.arcv.files.core.Progress
import java.io.BufferedInputStream
import java.io.Closeable
import java.io.File
import java.io.FileInputStream
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.exception.ZipException
import net.lingala.zip4j.model.FileHeader
import org.apache.commons.compress.PasswordRequiredException
import org.apache.commons.compress.archivers.ar.ArArchiveInputStream
import org.apache.commons.compress.archivers.cpio.CpioArchiveInputStream
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.sevenz.SevenZMethod
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.apache.commons.compress.compressors.lz4.FramedLZ4CompressorInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream

/** An opened archive: a full entry index plus sequential streaming access. Passwords live only in memory. */
interface ArchiveSession : Closeable {
    val format: ArchiveFormat
    val entries: List<ArchiveEntry>
    val comment: String?
    val encrypted: Boolean get() = entries.any { it.encrypted }

    /** Visits entries in archive order. The stream is null for folders and is valid only inside [cb]. Return false to stop. */
    fun visit(p: Progress, cb: (ArchiveEntry, InputStream?) -> Boolean)

    /** Throws [ArchiveError.WrongPassword] / [ArchiveError.PasswordRequired] before a long extraction starts. */
    fun verifyPassword() {}

    /** Turns a low-level read failure of [e] into a user-meaningful error. */
    fun mapError(e: ArchiveEntry, ex: IOException): IOException =
        if (ex is ArchiveError) ex else if (e.encrypted) ArchiveError.WrongPassword() else ArchiveError.Corrupt("${e.name}: ${ex.message ?: "unreadable data"}")
}

class CountingInputStream(src: InputStream, private val onBytes: (Long) -> Unit) : FilterInputStream(src) {
    override fun read(): Int { val r = super.read(); if (r >= 0) onBytes(1); return r }
    override fun read(b: ByteArray, off: Int, len: Int): Int { val n = super.read(b, off, len); if (n > 0) onBytes(n.toLong()); return n }
    override fun skip(n: Long): Long { val s = super.skip(n); if (s > 0) onBytes(s); return s }
}

object Archives {
    fun open(file: File, password: CharArray?, p: Progress): ArchiveSession {
        val fmt = Formats.detect(file) ?: throw ArchiveError.Unsupported("This file isn't a supported archive")
        return openAs(file, fmt, password, p)
    }

    fun openAs(file: File, fmt: ArchiveFormat, password: CharArray?, p: Progress): ArchiveSession = when (fmt) {
        ArchiveFormat.ZIP -> ZipSession(file, password)
        ArchiveFormat.SEVEN_Z -> SevenZSession(file, password)
        ArchiveFormat.RAR -> throw ArchiveError.Unsupported("RAR isn't supported in this build (see docs/ARCHIVE_SUPPORT_MATRIX.md)")
        else -> SeqSession.scan(file, fmt, p)
    }
}

class ZipSession(private val file: File, private val password: CharArray?) : ArchiveSession {
    override val format = ArchiveFormat.ZIP
    private val zip: ZipFile = if (password != null && password.isNotEmpty()) ZipFile(file, password) else ZipFile(file)
    override val entries: List<ArchiveEntry> = load()
    override val comment: String? get() = try { zip.getComment()?.takeIf { it.isNotBlank() } } catch (e: Exception) { null }

    private fun toEntry(h: FileHeader): ArchiveEntry {
        val dir = h.isDirectory()
        return ArchiveEntry(
            path = ArchivePaths.norm(h.getFileName()), isDir = dir, size = h.getUncompressedSize(), packed = h.getCompressedSize(),
            modified = h.getLastModifiedTimeEpoch(), encrypted = h.isEncrypted(),
            method = if (h.getCompressionMethod().name == "STORE") "Stored" else "Deflate",
        )
    }

    private fun load(): List<ArchiveEntry> {
        try {
            if (!zip.isValidZipFile()) throw ArchiveError.Corrupt("Not a valid ZIP file")
            return zip.getFileHeaders().map { toEntry(it) }
        } catch (e: ZipException) {
            throw ArchiveError.Corrupt(e.message ?: "Can't read ZIP")
        }
    }

    private fun map(ex: ZipException, enc: Boolean): IOException = when (ex.getType().name) {
        "WRONG_PASSWORD" -> ArchiveError.WrongPassword()
        "CHECKSUM_MISMATCH" -> if (enc) ArchiveError.WrongPassword() else ArchiveError.Corrupt("CRC check failed")
        else -> ArchiveError.Corrupt(ex.message ?: "ZIP error")
    }

    override fun mapError(e: ArchiveEntry, ex: IOException): IOException = if (ex is ZipException) map(ex, e.encrypted) else super.mapError(e, ex)

    override fun verifyPassword() {
        val h = zip.getFileHeaders().firstOrNull { it.isEncrypted() && !it.isDirectory() } ?: return
        if (password == null || password.isEmpty()) throw ArchiveError.PasswordRequired()
        try {
            zip.getInputStream(h).use { s -> s.read() }
        } catch (e: ZipException) {
            throw map(e, true)
        }
    }

    override fun visit(p: Progress, cb: (ArchiveEntry, InputStream?) -> Boolean) {
        for (h in zip.getFileHeaders()) {
            p.check()
            val e = toEntry(h)
            if (e.isDir) { if (!cb(e, null)) return; continue }
            if (e.encrypted && (password == null || password.isEmpty())) throw ArchiveError.PasswordRequired()
            val ins = try { zip.getInputStream(h) } catch (ex: ZipException) { throw map(ex, e.encrypted) }
            try {
                if (!cb(e, ins)) return
            } finally {
                try { ins.close() } catch (ignored: Exception) { }
            }
        }
    }

    override fun close() {}
}

class SevenZSession(private val file: File, private val password: CharArray?) : ArchiveSession {
    override val format = ArchiveFormat.SEVEN_Z
    override val comment: String? = null
    override val entries: List<ArchiveEntry> = openSz().use { sz -> sz.getEntries().map { toEntry(it) } }

    @Suppress("DEPRECATION")
    private fun openSz(): SevenZFile = try {
        if (password != null && password.isNotEmpty()) SevenZFile(file, password) else SevenZFile(file)
    } catch (e: PasswordRequiredException) {
        throw ArchiveError.PasswordRequired()
    } catch (e: IOException) {
        throw if (password != null && password.isNotEmpty()) ArchiveError.WrongPassword() else ArchiveError.Corrupt(e.message ?: "Can't read 7z")
    }

    private fun toEntry(e: SevenZArchiveEntry): ArchiveEntry {
        val methods = e.getContentMethods()?.toList() ?: emptyList()
        val enc = methods.any { it.getMethod() == SevenZMethod.AES256SHA256 }
        return ArchiveEntry(
            path = ArchivePaths.norm(e.getName() ?: ""), isDir = e.isDirectory(), size = if (e.isDirectory()) 0 else e.getSize(), packed = -1,
            modified = if (e.getHasLastModifiedDate()) e.getLastModifiedDate().time else 0L, encrypted = enc,
            method = methods.filter { it.getMethod() != SevenZMethod.AES256SHA256 }.joinToString("+") { it.getMethod().name }.ifBlank { null },
        )
    }

    override fun verifyPassword() {
        if (!encrypted) return
        if (password == null || password.isEmpty()) throw ArchiveError.PasswordRequired()
        var checked = false
        try {
            visit(NoProgress) { e, s ->
                if (s != null && e.size != 0L) { s.read(); checked = true; false } else true
            }
        } catch (e: ArchiveError) {
            throw e
        } catch (e: IOException) {
            throw ArchiveError.WrongPassword()
        }
    }

    override fun visit(p: Progress, cb: (ArchiveEntry, InputStream?) -> Boolean) {
        openSz().use { sz ->
            var cur = sz.getNextEntry()
            while (cur != null) {
                p.check()
                val info = toEntry(cur)
                val ins: InputStream? = if (info.isDir) null else object : InputStream() {
                    override fun read(): Int {
                        val b = ByteArray(1)
                        return if (read(b, 0, 1) <= 0) -1 else b[0].toInt() and 0xFF
                    }
                    override fun read(b: ByteArray, off: Int, len: Int): Int = sz.read(b, off, len)
                }
                if (!cb(info, ins)) return
                cur = sz.getNextEntry()
            }
        }
    }

    override fun close() {}
}

/** TAR family, AR/DEB, CPIO and single-stream compressors (GZ/BZ2/XZ/LZ4): sequential streams, indexed once. */
class SeqSession(private val file: File, override val format: ArchiveFormat, override val entries: List<ArchiveEntry>) : ArchiveSession {
    override val comment: String? = null

    class Reader(val next: () -> CompressEntry?, private val stream: InputStream) : Closeable {
        val input: InputStream get() = stream
        override fun close() { stream.close() }
    }

    override fun visit(p: Progress, cb: (ArchiveEntry, InputStream?) -> Boolean) {
        openSeq(file, format) { }.use { r ->
            if (format.single) {
                if (!cb(entries[0], r.input)) return
                return
            }
            var cur = r.next()
            while (cur != null) {
                p.check()
                val info = toEntry(cur)
                if (!cb(info, if (info.isDir) null else r.input)) return
                cur = r.next()
            }
        }
    }

    override fun close() {}

    companion object {
        const val MAX_ENTRIES = 2_000_000

        fun toEntry(e: CompressEntry): ArchiveEntry {
            val link = e is TarArchiveEntry && (e.isSymbolicLink || e.isLink)
            return ArchiveEntry(
                path = ArchivePaths.norm(e.getName() ?: ""), isDir = e.isDirectory(), size = if (e.isDirectory()) 0 else e.getSize(),
                packed = -1, modified = e.getLastModifiedDate()?.time ?: 0L, encrypted = false, isLink = link,
            )
        }

        fun openSeq(file: File, format: ArchiveFormat, count: (Long) -> Unit): Reader {
            val base: InputStream = BufferedInputStream(CountingInputStream(FileInputStream(file), count), 64 * 1024)
            try {
                val dec: InputStream = when (format) {
                    ArchiveFormat.TAR, ArchiveFormat.AR, ArchiveFormat.CPIO -> base
                    ArchiveFormat.TAR_GZ, ArchiveFormat.GZ -> GzipCompressorInputStream(base, true)
                    ArchiveFormat.TAR_BZ2, ArchiveFormat.BZ2 -> BZip2CompressorInputStream(base, true)
                    ArchiveFormat.TAR_XZ, ArchiveFormat.XZ -> XZCompressorInputStream(base, true)
                    ArchiveFormat.TAR_LZ4, ArchiveFormat.LZ4 -> FramedLZ4CompressorInputStream(base, true)
                    else -> throw ArchiveError.Unsupported("${format.label} isn't readable")
                }
                if (format.single) return Reader({ null }, dec)
                return when (format) {
                    ArchiveFormat.AR -> { val a = ArArchiveInputStream(dec); Reader({ a.getNextEntry() }, a) }
                    ArchiveFormat.CPIO -> { val c = CpioArchiveInputStream(dec); Reader({ c.getNextEntry() }, c) }
                    else -> { val t = TarArchiveInputStream(dec); Reader({ t.getNextEntry() }, t) }
                }
            } catch (e: ArchiveError) {
                base.close(); throw e
            } catch (e: IOException) {
                base.close(); throw ArchiveError.Corrupt(e.message ?: "Can't read ${format.label}")
            }
        }

        fun singleName(file: File, format: ArchiveFormat): String {
            val low = file.name.lowercase()
            for (e in format.exts) if (low.endsWith(".$e")) return file.name.substring(0, file.name.length - e.length - 1)
            return file.name + ".out"
        }

        fun scan(file: File, format: ArchiveFormat, p: Progress): SeqSession {
            p.total(file.length(), 0)
            val list = ArrayList<ArchiveEntry>()
            openSeq(file, format) { n -> p.bytes(n); p.check() }.use { r ->
                if (format.single) {
                    list.add(ArchiveEntry(singleName(file, format), false, -1, file.length(), file.lastModified(), false))
                } else {
                    var cur = r.next()
                    while (cur != null) {
                        p.check()
                        list.add(toEntry(cur))
                        if (list.size > MAX_ENTRIES) throw ArchiveError.Bomb("This archive has more than $MAX_ENTRIES entries")
                        cur = r.next()
                    }
                }
            }
            return SeqSession(file, format, list)
        }
    }
}
