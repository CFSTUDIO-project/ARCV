package app.arcv.files.archive

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import java.io.File
import java.io.FileInputStream
import java.io.IOException

enum class ArchiveFormat(
    val label: String,
    val exts: List<String>,
    val canCreate: Boolean,
    val canPassword: Boolean,
    val canEncrypt: Boolean,
    val supported: Boolean = true,
    val single: Boolean = false,
) {
    ZIP("ZIP", listOf("zip", "jar", "apk", "aar", "xapk", "apks", "apkm", "epub", "docx", "xlsx", "pptx", "odt", "ods", "odp", "cbz", "war", "whl", "kmz"), true, true, true),
    SEVEN_Z("7z", listOf("7z"), true, true, false),
    TAR("TAR", listOf("tar"), true, false, false),
    TAR_GZ("TAR.GZ", listOf("tar.gz", "tgz"), true, false, false),
    TAR_BZ2("TAR.BZ2", listOf("tar.bz2", "tbz2", "tbz"), true, false, false),
    TAR_XZ("TAR.XZ", listOf("tar.xz", "txz"), true, false, false),
    TAR_LZ4("TAR.LZ4", listOf("tar.lz4"), true, false, false),
    GZ("GZ", listOf("gz"), true, false, false, true, true),
    BZ2("BZ2", listOf("bz2"), true, false, false, true, true),
    XZ("XZ", listOf("xz"), true, false, false, true, true),
    LZ4("LZ4", listOf("lz4"), true, false, false, true, true),
    AR("AR / DEB", listOf("deb", "ar", "a"), false, false, false),
    CPIO("CPIO", listOf("cpio"), false, false, false),
    RAR("RAR", listOf("rar"), false, false, false, false);

    val defaultExt: String get() = exts.first()
    val isTar: Boolean get() = this == TAR || this == TAR_GZ || this == TAR_BZ2 || this == TAR_XZ || this == TAR_LZ4
}

object Formats {
    /** Formats offered by the Compress dialog, in display order. */
    val creatable: List<ArchiveFormat> = ArchiveFormat.values().filter { it.canCreate && !it.single }
    val creatableSingle: List<ArchiveFormat> = ArchiveFormat.values().filter { it.canCreate && it.single }

    fun byName(name: String): ArchiveFormat? {
        val low = name.lowercase().removeSuffix(".001")
        var best: ArchiveFormat? = null
        var bestLen = 0
        for (f in ArchiveFormat.values()) for (e in f.exts) {
            if (low.endsWith(".$e") && e.length > bestLen) { best = f; bestLen = e.length }
        }
        return best
    }

    fun isArchiveName(name: String): Boolean = byName(name) != null

    fun sniff(f: File): ArchiveFormat? {
        val head = ByteArray(300)
        val n = FileInputStream(f).use { it.read(head) }
        if (n < 4) return null
        fun starts(vararg b: Int): Boolean = b.indices.all { it < n && (head[it].toInt() and 0xFF) == b[it] }
        return when {
            starts(0x50, 0x4B, 0x03, 0x04) || starts(0x50, 0x4B, 0x05, 0x06) || starts(0x50, 0x4B, 0x07, 0x08) -> ArchiveFormat.ZIP
            starts(0x37, 0x7A, 0xBC, 0xAF, 0x27, 0x1C) -> ArchiveFormat.SEVEN_Z
            starts(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07) -> ArchiveFormat.RAR
            starts(0x1F, 0x8B) -> ArchiveFormat.GZ
            starts(0x42, 0x5A, 0x68) -> ArchiveFormat.BZ2
            starts(0xFD, 0x37, 0x7A, 0x58, 0x5A, 0x00) -> ArchiveFormat.XZ
            starts(0x04, 0x22, 0x4D, 0x18) -> ArchiveFormat.LZ4
            n >= 262 && String(head, 257, 5, Charsets.US_ASCII) == "ustar" -> ArchiveFormat.TAR
            starts(0x21, 0x3C, 0x61, 0x72, 0x63, 0x68, 0x3E) -> ArchiveFormat.AR
            starts(0x30, 0x37, 0x30, 0x37, 0x30) -> ArchiveFormat.CPIO
            else -> null
        }
    }

    /** Content decides; the file name only disambiguates "tar.gz" from "gz". Null = not an archive we know. */
    fun detect(f: File): ArchiveFormat? {
        val magic = try { sniff(f) } catch (e: IOException) { null } ?: return null
        val byName = byName(f.name)
        return when (magic) {
            ArchiveFormat.GZ -> if (byName == ArchiveFormat.TAR_GZ) byName else magic
            ArchiveFormat.BZ2 -> if (byName == ArchiveFormat.TAR_BZ2) byName else magic
            ArchiveFormat.XZ -> if (byName == ArchiveFormat.TAR_XZ) byName else magic
            ArchiveFormat.LZ4 -> if (byName == ArchiveFormat.TAR_LZ4) byName else magic
            else -> magic
        }
    }
}

object ArchivePaths {
    fun norm(raw: String): String = raw.replace('\\', '/').split('/').filter { it.isNotEmpty() && it != "." }.joinToString("/")
    fun parent(p: String): String = p.substringBeforeLast('/', "")
}

data class ArchiveEntry(
    val path: String,
    val isDir: Boolean,
    val size: Long,
    val packed: Long,
    val modified: Long,
    val encrypted: Boolean,
    val isLink: Boolean = false,
    val method: String? = null,
) {
    val name: String get() = path.substringAfterLast('/')
}

sealed class ArchiveError(message: String) : IOException(message) {
    class WrongPassword : ArchiveError("Wrong password, or the data is damaged")
    class PasswordRequired : ArchiveError("This archive is password protected")
    class Unsupported(msg: String) : ArchiveError(msg)
    class Corrupt(msg: String) : ArchiveError(msg)
    class Bomb(msg: String) : ArchiveError(msg)
    class NoSpace(msg: String) : ArchiveError(msg)
}

/** Commons Compress' entry type; aliased because ARCV has its own [ArchiveEntry]. */
typealias CompressEntry = org.apache.commons.compress.archivers.ArchiveEntry
