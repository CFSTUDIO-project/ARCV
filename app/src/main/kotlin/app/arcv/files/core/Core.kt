package app.arcv.files.core

import androidx.compose.foundation.layout.size
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import java.util.concurrent.CancellationException
import org.junit.Assert.fail

/** Coarse file classification used for icons, filters and the storage analyzer. */
enum class FileKind(val label: String) {
    FOLDER("Folder"), ARCHIVE("Archive"), IMAGE("Image"), VIDEO("Video"), AUDIO("Audio"), PDF("PDF document"),
    DOCUMENT("Document"), SHEET("Spreadsheet"), SLIDES("Presentation"), TEXT("Text"), CODE("Source code"),
    APK("Android package"), DATA("Data file"), FONT("Font"), OTHER("File")
}

object Kinds {
    private val table: Map<String, FileKind> = HashMap<String, FileKind>().apply {
        fun add(kind: FileKind, vararg exts: String) { for (e in exts) put(e, kind) }
        add(FileKind.ARCHIVE, "zip", "7z", "rar", "tar", "gz", "tgz", "bz2", "tbz2", "tbz", "xz", "txz", "lz4", "zst",
            "iso", "cab", "z", "lzma", "cpio", "ar", "deb", "rpm", "cbz", "cbr", "jar", "war", "aar", "whl", "001")
        add(FileKind.IMAGE, "jpg", "jpeg", "png", "webp", "gif", "bmp", "svg", "heic", "heif", "avif", "tif", "tiff", "ico", "raw", "dng")
        add(FileKind.VIDEO, "mp4", "mkv", "webm", "mov", "avi", "3gp", "flv", "wmv", "m4v", "ts", "mpg", "mpeg")
        add(FileKind.AUDIO, "mp3", "wav", "flac", "m4a", "ogg", "opus", "aac", "wma", "mid", "amr")
        add(FileKind.PDF, "pdf")
        add(FileKind.DOCUMENT, "doc", "docx", "odt", "rtf", "epub", "pages")
        add(FileKind.SHEET, "xls", "xlsx", "ods", "csv", "tsv", "numbers")
        add(FileKind.SLIDES, "ppt", "pptx", "odp", "key")
        add(FileKind.TEXT, "txt", "md", "markdown", "log", "text", "nfo", "srt", "vtt")
        add(FileKind.CODE, "kt", "kts", "java", "py", "js", "mjs", "jsx", "tsx", "rs", "c", "h", "cpp", "cc", "hpp", "cs", "go",
            "php", "rb", "swift", "sh", "bash", "zsh", "sql", "html", "htm", "css", "scss", "xml", "json", "yaml", "yml", "toml",
            "ini", "gradle", "properties", "lua", "pl", "dart", "vue", "bat", "ps1", "conf", "cfg", "gitignore")
        add(FileKind.APK, "apk", "apks", "xapk", "apkm")
        add(FileKind.DATA, "db", "sqlite", "sqlite3", "bin", "dat", "pem", "crt", "cer", "key", "p12", "jks", "keystore")
        add(FileKind.FONT, "ttf", "otf", "woff", "woff2")
    }

    private val mimes: Map<String, String> = mapOf(
        "zip" to "application/zip", "7z" to "application/x-7z-compressed", "tar" to "application/x-tar",
        "gz" to "application/gzip", "tgz" to "application/gzip", "bz2" to "application/x-bzip2", "xz" to "application/x-xz",
        "rar" to "application/vnd.rar", "apk" to "application/vnd.android.package-archive", "pdf" to "application/pdf",
        "jpg" to "image/jpeg", "jpeg" to "image/jpeg", "png" to "image/png", "webp" to "image/webp", "gif" to "image/gif",
        "svg" to "image/svg+xml", "heic" to "image/heic", "mp4" to "video/mp4", "mkv" to "video/x-matroska",
        "webm" to "video/webm", "mov" to "video/quicktime", "mp3" to "audio/mpeg", "wav" to "audio/wav",
        "flac" to "audio/flac", "m4a" to "audio/mp4", "ogg" to "audio/ogg", "txt" to "text/plain", "md" to "text/markdown",
        "html" to "text/html", "htm" to "text/html", "css" to "text/css", "csv" to "text/csv", "json" to "application/json",
        "xml" to "text/xml", "js" to "text/javascript", "doc" to "application/msword",
        "docx" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "xls" to "application/vnd.ms-excel",
        "xlsx" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "ppt" to "application/vnd.ms-powerpoint",
        "pptx" to "application/vnd.openxmlformats-officedocument.presentationml.presentation",
    )

    fun ext(name: String): String {
        val i = name.lastIndexOf('.')
        return if (i <= 0 || i == name.length - 1) "" else name.substring(i + 1).lowercase()
    }

    fun ofExt(ext: String): FileKind = table[ext.lowercase()] ?: FileKind.OTHER
    fun ofName(name: String): FileKind = ofExt(ext(name))
    fun mime(name: String): String = mimes[ext(name)] ?: if (ofName(name) == FileKind.TEXT || ofName(name) == FileKind.CODE) "text/plain" else "*/*"
    fun isTextLike(name: String): Boolean = ofName(name).let { it == FileKind.TEXT || it == FileKind.CODE }
}

object Fmt {
    private val bin = arrayOf("B", "KiB", "MiB", "GiB", "TiB", "PiB")
    private val dec = arrayOf("B", "kB", "MB", "GB", "TB", "PB")

    fun size(bytes: Long, decimal: Boolean = false): String {
        if (bytes < 0) return "—"
        val base = if (decimal) 1000.0 else 1024.0
        val units = if (decimal) dec else bin
        if (bytes < base) return "$bytes B"
        var v = bytes.toDouble()
        var i = 0
        while (v >= base && i < units.size - 1) { v /= base; i++ }
        val pattern = if (v >= 100) "%.0f %s" else if (v >= 10) "%.1f %s" else "%.2f %s"
        return String.format(Locale.US, pattern, v, units[i])
    }

    fun speed(bps: Long, decimal: Boolean = false): String = size(bps, decimal) + "/s"
    fun plural(n: Int, one: String, many: String): String = if (n == 1) "1 $one" else "$n $many"

    fun duration(totalSec: Long): String {
        val s = totalSec.coerceAtLeast(0)
        val h = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        return when {
            h > 0 -> String.format(Locale.US, "%dh %02dm", h, m)
            m > 0 -> String.format(Locale.US, "%dm %02ds", m, sec)
            else -> "${sec}s"
        }
    }

    fun date(ms: Long): String {
        if (ms <= 0) return "—"
        val z = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
        return DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).format(z)
    }

    fun dateShort(ms: Long, now: Long = System.currentTimeMillis()): String {
        if (ms <= 0) return ""
        val zone = ZoneId.systemDefault()
        val d = Instant.ofEpochMilli(ms).atZone(zone)
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val day = d.toLocalDate()
        return when {
            day == today -> "Today " + DateTimeFormatter.ofPattern("HH:mm").format(d)
            day == today.minusDays(1) -> "Yesterday"
            day.year == today.year -> DateTimeFormatter.ofPattern("MMM d", Locale.getDefault()).format(d)
            else -> DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault()).format(d)
        }
    }
}

object Names {
    private val multiExt = listOf(".tar.gz", ".tar.bz2", ".tar.xz", ".tar.lz4")

    fun splitExt(name: String): Pair<String, String> {
        val low = name.lowercase()
        for (m in multiExt) if (low.endsWith(m) && name.length > m.length) return name.substring(0, name.length - m.length) to name.substring(name.length - m.length)
        val i = name.lastIndexOf('.')
        return if (i <= 0) name to "" else name.substring(0, i) to name.substring(i)
    }

    /** Returns an error message, or null when [raw] is acceptable as a file or folder name. */
    fun validate(raw: String): String? {
        val n = raw.trim()
        if (n.isEmpty()) return "Name can't be empty"
        if (n == "." || n == "..") return "That name isn't allowed"
        if (n.toByteArray(Charsets.UTF_8).size > 255) return "Name is too long"
        for (c in n) if (c == '/' || c == '\\' || c == ':' || c == '*' || c == '?' || c == '"' || c == '<' || c == '>' || c == '|' || c == '\u0000') {
            return "Names can't contain  / \\ : * ? \" < > |"
        }
        return null
    }

    /** "name (1).ext", "name (2).ext", … until nothing with that name exists in [dir]. */
    fun uniqueIn(dir: File, name: String): String {
        if (!File(dir, name).exists()) return name
        val (base, ext) = splitExt(name)
        var i = 1
        while (true) {
            val cand = "$base ($i)$ext"
            if (!File(dir, cand).exists()) return cand
            i++
        }
    }

    /**
     * Zip-Slip guard: resolves an archive entry path below [root], or returns null when the entry is absolute,
     * contains "..", looks like a drive path, or would end up outside [root] after canonicalisation.
     */
    fun safeResolve(root: File, rel: String): File? {
        val p = rel.replace('\\', '/')
        val parts = p.split('/').filter { it.isNotEmpty() && it != "." }
        if (parts.isEmpty()) return null
        if (p.startsWith("/") && parts.isEmpty()) return null
        if (parts.any { it == ".." || it.indexOf('\u0000') >= 0 }) return null
        val first = parts[0]
        if (first.length >= 2 && first[1] == ':' && first[0].isLetter()) return null
        return try {
            val target = File(root, parts.joinToString("/"))
            val rc = root.canonicalPath
            val tc = target.canonicalPath
            if (tc == rc || tc.startsWith(rc + File.separator)) target else null
        } catch (e: IOException) {
            null
        }
    }

    /** "*.zip", "report??.pdf" style wildcards -> Regex; null when [q] has no wildcard. */
    fun glob(q: String): Regex? {
        if (q.none { it == '*' || it == '?' }) return null
        val sb = StringBuilder()
        for (ch in q) when (ch) {
            '*' -> sb.append(".*")
            '?' -> sb.append('.')
            else -> sb.append(Regex.escape(ch.toString()))
        }
        return Regex(sb.toString(), RegexOption.IGNORE_CASE)
    }
}

object Errors {
    fun friendly(e: Throwable): String {
        val m = e.message ?: ""
        return when {
            m.contains("ENOSPC", true) || m.contains("No space left", true) -> "Not enough free space on the destination"
            m.contains("EACCES", true) || m.contains("Permission denied", true) -> "Permission denied"
            m.contains("EROFS", true) || m.contains("Read-only", true) -> "The destination is read-only"
            m.contains("ENOENT", true) || e is FileNotFoundException -> "File or folder not found"
            m.contains("ENAMETOOLONG", true) -> "Name is too long for this storage"
            e is OutOfMemoryError -> "Not enough memory for this archive"
            m.isNotBlank() -> m
            else -> e.javaClass.simpleName
        }
    }
}

/** Real work counters for an operation. Engines report only what they actually processed. */
interface Progress {
    fun total(bytes: Long, items: Int)
    fun current(name: String)
    fun bytes(n: Long)
    fun itemDone()
    fun note(msg: String)
    /** Throws CancellationException when the user cancelled. Called inside every copy loop. */
    fun check()
}

object NoProgress : Progress {
    override fun total(bytes: Long, items: Int) {}
    override fun current(name: String) {}
    override fun bytes(n: Long) {}
    override fun itemDone() {}
    override fun note(msg: String) {}
    override fun check() {}
}

enum class Resolution { REPLACE, KEEP_BOTH, SKIP, MERGE, CANCEL }

interface Conflicts {
    fun ask(name: String, targetIsDir: Boolean, sourceIsDir: Boolean): Resolution
}

class FixedConflicts(private val answer: Resolution) : Conflicts {
    override fun ask(name: String, targetIsDir: Boolean, sourceIsDir: Boolean): Resolution = answer
}

class OpResult {
    var done = 0
    var skipped = 0
    var bytes = 0L
    val failures = ArrayList<String>()
    val notes = ArrayList<String>()
    fun fail(name: String, reason: String) { failures.add("$name — $reason") }
    val ok: Boolean get() = failures.isEmpty()
}
