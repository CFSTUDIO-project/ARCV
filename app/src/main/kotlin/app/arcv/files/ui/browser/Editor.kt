package app.arcv.files.ui.browser

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.arcv.files.ArcvApp
import app.arcv.files.core.Errors
import app.arcv.files.core.Kinds
import app.arcv.files.data.K
import app.arcv.files.ui.icons.ArcvIcons
import app.arcv.files.ui.kit.ArcvModal
import app.arcv.files.ui.kit.Btn
import app.arcv.files.ui.kit.BtnKind
import app.arcv.files.ui.kit.EmptyState
import app.arcv.files.ui.kit.Field
import app.arcv.files.ui.kit.IconBtn
import app.arcv.files.ui.kit.MenuEntry
import app.arcv.files.ui.theme.Arcv
import app.arcv.files.ui.theme.T
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.concurrent.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Single-pass lexer per language family (strings, comments, numbers, identifiers). Not a full parser: nested templates and heredocs are approximated. */
object Syntax {
    class Lang(val keywords: Set<String>, val line: List<String>, val blockStart: String? = null, val blockEnd: String? = null, val quotes: String = "\"'", val triple: Boolean = false, val markup: Boolean = false, val json: Boolean = false, val md: Boolean = false)
    class Pal(val comment: Color, val string: Color, val keyword: Color, val number: Color, val type: Color, val func: Color, val tag: Color, val attr: Color)

    private fun kw(s: String) = s.split(' ').filter { it.isNotEmpty() }.toSet()
    private val kotlin = kw("fun val var class object interface if else when for while do return break continue in is as null true false this super import package typealias override open abstract sealed data enum private public protected internal companion suspend inline try catch finally throw by init constructor where")
    private val java = kw("class interface enum extends implements import package public private protected static final abstract void int long double float boolean char byte short new return if else for while do switch case default break continue try catch finally throw throws this super null true false instanceof synchronized volatile transient var record")
    private val js = kw("function const let var class extends import export from default return if else for while do switch case break continue try catch finally throw new this super null undefined true false typeof instanceof in of async await yield static get set interface type enum implements public private readonly")
    private val py = kw("def class import from as return if elif else for while in not and or is None True False try except finally raise with lambda pass break continue yield global nonlocal assert del async await match case self")
    private val c = kw("auto break case char const continue default do double else enum extern float for goto if inline int long register return short signed sizeof static struct switch typedef union unsigned void volatile while class namespace template typename public private protected virtual new delete this nullptr true false bool using try catch throw fn let mut pub impl trait use mod match loop move ref self Self where as in async await func package import defer go chan select range type var interface map string")
    private val sh = kw("if then else elif fi for while do done case esac function in return export local readonly echo cd exit set unset source alias")
    private val sql = kw("select from where insert into values update set delete create table alter drop index join left right inner outer on group by order having limit offset as and or not null is in like between distinct union all primary key foreign references default unique count sum avg min max SELECT FROM WHERE INSERT INTO VALUES UPDATE SET DELETE CREATE TABLE ALTER DROP JOIN LEFT RIGHT INNER OUTER ON GROUP BY ORDER HAVING LIMIT AS AND OR NOT NULL IS IN LIKE")
    private val css = kw("important inherit initial unset none auto")

    fun langOf(name: String): Lang? = when (Kinds.ext(name)) {
        "kt", "kts" -> Lang(kotlin, listOf("//"), "/*", "*/", "\"'", true)
        "java", "scala", "groovy", "gradle" -> Lang(java + kotlin, listOf("//"), "/*", "*/")
        "js", "mjs", "jsx", "ts", "tsx", "vue" -> Lang(js, listOf("//"), "/*", "*/", "\"'`")
        "py", "rb", "lua", "pl", "r" -> Lang(py, listOf("#"), null, null, "\"'", true)
        "c", "h", "cpp", "cc", "hpp", "cs", "go", "rs", "swift", "dart", "php" -> Lang(c, listOf("//"), "/*", "*/")
        "sh", "bash", "zsh", "bat", "ps1", "conf", "cfg", "ini", "properties", "toml", "yaml", "yml", "gitignore" -> Lang(sh, listOf("#"))
        "sql" -> Lang(sql, listOf("--"), "/*", "*/", "'\"")
        "css", "scss" -> Lang(css, listOf("//"), "/*", "*/")
        "xml", "html", "htm", "svg", "xhtml" -> Lang(emptySet(), emptyList(), markup = true)
        "json" -> Lang(kw("true false null"), emptyList(), json = true)
        "md", "markdown" -> Lang(emptySet(), emptyList(), md = true)
        else -> null
    }

    fun palette(dark: Boolean) = if (dark) Pal(Color(0xFF7D8A9C), Color(0xFFE5B867), Color(0xFFB794F4), Color(0xFFF2A065), Color(0xFF5FC9C0), Color(0xFF7CA6FF), Color(0xFFF07178), Color(0xFFE5B867))
    else Pal(Color(0xFF7A8699), Color(0xFF9A6700), Color(0xFF7C3AED), Color(0xFFC2410C), Color(0xFF0F766E), Color(0xFF2F63E0), Color(0xFFC2273B), Color(0xFF9A6700))

    fun highlight(src: String, lang: Lang, p: Pal): AnnotatedString {
        val b = AnnotatedString.Builder(src)
        val n = src.length
        fun span(col: Color, s: Int, e: Int) { if (e > s) b.addStyle(SpanStyle(color = col), s, e) }
        var i = 0
        if (lang.markup) {
            while (i < n) {
                if (src.startsWith("<!--", i)) { val e = src.indexOf("-->", i).let { if (it < 0) n else it + 3 }; span(p.comment, i, e); i = e }
                else if (src[i] == '<') {
                    val e = src.indexOf('>', i).let { if (it < 0) n else it + 1 }
                    var j = i + 1
                    if (j < e && (src[j] == '/' || src[j] == '?' || src[j] == '!')) j++
                    var k = j
                    while (k < e && (src[k].isLetterOrDigit() || src[k] == '-' || src[k] == ':' || src[k] == '_')) k++
                    span(p.tag, i, k)
                    var q = k
                    while (q < e) {
                        if (src[q] == '"' || src[q] == '\'') { val end = src.indexOf(src[q], q + 1).let { if (it < 0 || it >= e) e else it + 1 }; span(p.string, q, end); q = end }
                        else if (src[q].isLetter()) { var r = q; while (r < e && (src[r].isLetterOrDigit() || src[r] == '-' || src[r] == ':' || src[r] == '_')) r++; span(p.attr, q, r); q = r }
                        else q++
                    }
                    i = e
                } else i++
            }
            return b.toAnnotatedString()
        }
        if (lang.md) {
            var ls = 0
            while (ls < n) {
                val le = src.indexOf('\n', ls).let { if (it < 0) n else it }
                if (src.startsWith("#", ls)) span(p.keyword, ls, le)
                else if (src.startsWith("```", ls)) span(p.comment, ls, le)
                else if (src.startsWith("- ", ls) || src.startsWith("* ", ls)) span(p.number, ls, ls + 1)
                var t = ls
                while (t < le) { if (src[t] == '`') { val e = src.indexOf('`', t + 1); if (e in (t + 1) until le) { span(p.string, t, e + 1); t = e + 1; continue } }; t++ }
                ls = le + 1
            }
            return b.toAnnotatedString()
        }
        while (i < n) {
            val ch = src[i]
            val lc = lang.line.firstOrNull { src.startsWith(it, i) }
            if (lc != null && !(lc == ";" && false)) { val e = src.indexOf('\n', i).let { if (it < 0) n else it }; span(p.comment, i, e); i = e; continue }
            if (lang.blockStart != null && src.startsWith(lang.blockStart, i)) {
                val e = src.indexOf(lang.blockEnd!!, i + lang.blockStart.length).let { if (it < 0) n else it + lang.blockEnd.length }
                span(p.comment, i, e); i = e; continue
            }
            if (lang.quotes.indexOf(ch) >= 0) {
                if (lang.triple && src.startsWith("$ch$ch$ch", i)) {
                    val e = src.indexOf("$ch$ch$ch", i + 3).let { if (it < 0) n else it + 3 }
                    span(p.string, i, e); i = e; continue
                }
                var j = i + 1
                while (j < n && src[j] != ch && (src[j] != '\n' || ch == '`')) { if (src[j] == '\\' && j + 1 < n) j++; j++ }
                val e = if (j < n && src[j] == ch) j + 1 else j
                var q = e
                while (q < n && (src[q] == ' ' || src[q] == '\t')) q++
                val isKey = lang.json && q < n && src[q] == ':'
                span(if (isKey) p.type else p.string, i, e); i = e; continue
            }
            if (ch.isDigit()) {
                var j = i + 1
                while (j < n && (src[j].isLetterOrDigit() || src[j] == '.' || src[j] == '_')) j++
                span(p.number, i, j); i = j; continue
            }
            if (ch.isLetter() || ch == '_' || ch == '$') {
                var j = i + 1
                while (j < n && (src[j].isLetterOrDigit() || src[j] == '_' || src[j] == '$')) j++
                val w = src.substring(i, j)
                if (w in lang.keywords) span(p.keyword, i, j)
                else if (!lang.json) {
                    if (j < n && src[j] == '(') span(p.func, i, j) else if (w[0].isUpperCase() && w.length > 1) span(p.type, i, j)
                }
                i = j; continue
            }
            i++
        }
        return b.toAnnotatedString()
    }
}

private class Edit(val at: Int, val removed: String, val added: String, val before: TextRange, val after: TextRange, val time: Long)

private class UndoStack {
    val undo = ArrayList<Edit>()
    val redo = ArrayList<Edit>()
    fun record(old: TextFieldValue, new: TextFieldValue) {
        if (old.text == new.text) return
        val a = old.text
        val b = new.text
        var p = 0
        while (p < a.length && p < b.length && a[p] == b[p]) p++
        var s = 0
        while (s < a.length - p && s < b.length - p && a[a.length - 1 - s] == b[b.length - 1 - s]) s++
        val e = Edit(p, a.substring(p, a.length - s), b.substring(p, b.length - s), old.selection, new.selection, System.currentTimeMillis())
        val last = undo.lastOrNull()
        if (last != null && last.removed.isEmpty() && e.removed.isEmpty() && e.at == last.at + last.added.length && e.time - last.time < 700 && e.added.length == 1 && e.added[0] != '\n') {
            undo[undo.lastIndex] = Edit(last.at, "", last.added + e.added, last.before, e.after, e.time)
        } else undo.add(e)
        if (undo.size > 400) undo.removeAt(0)
        redo.clear()
    }
    fun undo(cur: TextFieldValue): TextFieldValue? {
        val e = undo.removeLastOrNull() ?: return null
        redo.add(e)
        val t = cur.text.substring(0, e.at) + e.removed + cur.text.substring(e.at + e.added.length)
        return TextFieldValue(t, e.before)
    }
    fun redo(cur: TextFieldValue): TextFieldValue? {
        val e = redo.removeLastOrNull() ?: return null
        undo.add(e)
        val t = cur.text.substring(0, e.at) + e.added + cur.text.substring(e.at + e.removed.length)
        return TextFieldValue(t, e.after)
    }
}

private class HighlightTransformation(val build: (String) -> AnnotatedString) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText = TransformedText(build(text.text), OffsetMapping.Identity)
}

private val encodings = listOf("UTF-8", "UTF-16LE", "UTF-16BE", "ISO-8859-1", "windows-1252")

private fun decode(raw: ByteArray, enc: String): String {
    var off = 0
    if (enc == "UTF-8" && raw.size >= 3 && raw[0] == 0xEF.toByte() && raw[1] == 0xBB.toByte() && raw[2] == 0xBF.toByte()) off = 3
    if (enc.startsWith("UTF-16") && raw.size >= 2 && ((raw[0] == 0xFF.toByte() && raw[1] == 0xFE.toByte()) || (raw[0] == 0xFE.toByte() && raw[1] == 0xFF.toByte()))) off = 2
    return String(raw, off, raw.size - off, Charset.forName(enc))
}

private fun detectEncoding(raw: ByteArray): String {
    if (raw.size >= 2 && raw[0] == 0xFF.toByte() && raw[1] == 0xFE.toByte()) return "UTF-16LE"
    if (raw.size >= 2 && raw[0] == 0xFE.toByte() && raw[1] == 0xFF.toByte()) return "UTF-16BE"
    return try {
        Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(raw)); "UTF-8"
    } catch (e: CharacterCodingException) { "windows-1252" }
}

// Above these sizes a single text field takes seconds to lay out, so the file opens in a line-by-line view first.
private const val PREVIEW_CHARS = 40_000
private const val PREVIEW_LINES = 1_500
private const val ROW_CHARS = 1_000

private class LoadedText(val enc: String, val text: String, val eol: String, val heavy: Boolean)

private class PreviewRow(val line: Int, val text: String)

/** One row per line; very long lines (minified files) are cut so no single row is expensive to lay out. */
private fun rowsOf(text: String): List<PreviewRow> {
    val out = ArrayList<PreviewRow>()
    var number = 1
    var start = 0
    while (true) {
        val nl = text.indexOf('\n', start)
        val end = if (nl < 0) text.length else nl
        var from = start
        do {
            val to = minOf(end, from + ROW_CHARS)
            out.add(PreviewRow(if (from == start) number else 0, text.substring(from, to)))
            from = to
        } while (from < end)
        if (nl < 0) return out
        number++
        start = nl + 1
    }
}

/** Read-only view for big files: only the rows on screen are laid out, so opening and scrolling stay smooth. */
@Composable
private fun TextPreview(text: String, lang: Syntax.Lang?, pal: Syntax.Pal, wrap: Boolean, numbers: Boolean, style: TextStyle, modifier: Modifier) {
    val c = Arcv.colors
    val rows by produceState<List<PreviewRow>?>(null, text) { value = withContext(Dispatchers.Default) { rowsOf(text) } }
    val list = rows
    if (list == null) {
        Box(modifier, contentAlignment = Alignment.Center) { Text("Opening…", color = c.textDim, style = T.body) }
        return
    }
    val longest = remember(list) { list.maxOf { it.text.length } }
    val charWidth = with(LocalDensity.current) { (style.fontSize * 0.62f).toDp() }
    val gutter = charWidth * list.size.toString().length + 20.dp
    val hs = rememberScrollState()
    BoxWithConstraints(modifier) {
        val width = if (wrap) maxWidth else maxOf(maxWidth, charWidth * longest + gutter + 24.dp)
        Box(if (wrap) Modifier else Modifier.horizontalScroll(hs)) {
            LazyColumn(Modifier.width(width).fillMaxHeight(), contentPadding = PaddingValues(vertical = 8.dp)) {
                items(list.size) { i ->
                    val row = list[i]
                    val shown = remember(row, lang, pal) { if (lang != null) Syntax.highlight(row.text, lang, pal) else AnnotatedString(row.text) }
                    Row(Modifier.fillMaxWidth()) {
                        if (numbers) Text(if (row.line > 0) row.line.toString() else "", style = style.copy(color = c.disabled, textAlign = TextAlign.End), modifier = Modifier.width(gutter).padding(end = 10.dp))
                        Text(shown, style = style, modifier = Modifier.weight(1f).padding(horizontal = 10.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun EditorScreen(vm: BrowserViewModel, path: String, modifier: Modifier) {
    val c = Arcv.colors
    val s = Arcv.settings
    val file = remember(path) { File(path) }
    val lang = remember(path) { Syntax.langOf(file.name) }
    val pal = remember(c.dark) { Syntax.palette(c.dark) }
    var raw by remember { mutableStateOf<ByteArray?>(null) }
    var tfv by remember { mutableStateOf(TextFieldValue("")) }
    var original by remember { mutableStateOf("") }
    var enc by remember { mutableStateOf("UTF-8") }
    var eol by remember { mutableStateOf("\n") }
    var bom by remember { mutableStateOf(false) }
    var stamp by remember { mutableLongStateOf(0L) }
    var error by remember { mutableStateOf<String?>(null) }
    var findOpen by remember { mutableStateOf(false) }
    var q by remember { mutableStateOf("") }
    var rep by remember { mutableStateOf("") }
    var cur by remember { mutableIntStateOf(0) }
    var askDiscard by remember { mutableStateOf(false) }
    var askOverwrite by remember { mutableStateOf(false) }
    var preview by remember(path) { mutableStateOf(false) }
    val undo = remember { UndoStack() }
    val scope = rememberCoroutineScope()
    val readOnly = remember(path) { !file.canWrite() }
    val dirty = tfv.text != original

    LaunchedEffect(path) {
        try {
            val bytes = withContext(Dispatchers.IO) { file.readBytes() }
            // Decoding and line-ending cleanup stay off the main thread; only the result is handed to the UI.
            val loaded = withContext(Dispatchers.Default) {
                val e = detectEncoding(bytes)
                val text = decode(bytes, e)
                val norm = text.replace("\r\n", "\n")
                LoadedText(e, norm, if (norm.length != text.length) "\r\n" else "\n", norm.length > PREVIEW_CHARS || norm.count { it == '\n' } >= PREVIEW_LINES)
            }
            raw = bytes; enc = loaded.enc; bom = bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte()
            eol = loaded.eol
            preview = loaded.heavy
            original = loaded.text; tfv = TextFieldValue(loaded.text); stamp = file.lastModified()
        } catch (ex: CancellationException) { throw ex } catch (ex: Exception) { error = Errors.friendly(ex) }
    }

    fun change(v: TextFieldValue) { undo.record(tfv, v); tfv = v }
    fun save(force: Boolean) {
        if (!force && file.lastModified() != stamp) { askOverwrite = true; return }
        val text = tfv.text
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val body = text.replace("\n", eol)
                    val bytes = when (enc) { "UTF-16LE" -> byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + body.toByteArray(Charsets.UTF_16LE); "UTF-16BE" -> byteArrayOf(0xFE.toByte(), 0xFF.toByte()) + body.toByteArray(Charsets.UTF_16BE); "UTF-8" -> (if (bom) byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) else ByteArray(0)) + body.toByteArray(Charsets.UTF_8); else -> body.toByteArray(Charset.forName(enc)) }
                    val tmp = File(file.absoluteFile.parentFile, file.name + ".arcvpart")
                    tmp.writeBytes(bytes)
                    if (!tmp.renameTo(file)) { file.writeBytes(bytes); tmp.delete() }
                }
                original = text; stamp = file.lastModified(); vm.toast("Saved")
            } catch (ex: Exception) { vm.toast("Couldn't save: " + Errors.friendly(ex)) }
        }
    }
    fun exit() { if (dirty) askDiscard = true else vm.pop() }
    BackHandler(enabled = dirty || findOpen) { if (findOpen && !dirty) findOpen = false else askDiscard = true }

    val matches = remember(tfv.text, q) {
        val out = ArrayList<Int>()
        if (q.isNotEmpty() && tfv.text.length < 3_000_000) { var i = tfv.text.indexOf(q, 0, true); while (i >= 0 && out.size < 5000) { out.add(i); i = tfv.text.indexOf(q, i + q.length.coerceAtLeast(1), true) } }
        out
    }
    fun jump(k: Int) { if (matches.isEmpty()) return; cur = ((k % matches.size) + matches.size) % matches.size; val st = matches[cur]; tfv = tfv.copy(selection = TextRange(st, st + q.length)) }
    val big = tfv.text.length > 60_000
    val fontSp = s.fontSize.sp
    val lineH = (s.fontSize * 1.5f).sp
    val trans = remember(lang, matches, cur, pal, big, c.dark) {
        HighlightTransformation { t ->
            val base = if (lang != null && !big) Syntax.highlight(t, lang, pal) else AnnotatedString(t)
            if (matches.isEmpty()) base else buildAnnotatedString {
                append(base)
                matches.forEachIndexed { i, st -> if (st + q.length <= t.length) addStyle(SpanStyle(background = if (i == cur) c.accent.copy(alpha = 0.55f) else c.warning.copy(alpha = 0.30f)), st, st + q.length) }
            }
        }
    }

    ScreenScaffold(file.name + if (dirty) " •" else "", { exit() }, modifier, actions = {
        IconBtn(ArcvIcons.Undo, "Undo", { undo.undo(tfv)?.let { tfv = it } }, enabled = undo.undo.isNotEmpty())
        IconBtn(ArcvIcons.Redo, "Redo", { undo.redo(tfv)?.let { tfv = it } }, enabled = undo.redo.isNotEmpty())
        IconBtn(ArcvIcons.Search, "Find", { preview = false; findOpen = !findOpen }, active = findOpen)
        IconBtn(ArcvIcons.Save, "Save", { save(false) }, enabled = dirty && !readOnly)
        var pos by remember { mutableStateOf(Offset.Zero) }
        IconBtn(ArcvIcons.More, "More", {
            vm.menu = MenuState(pos, listOf(
                MenuEntry(if (s.wrap) "Word wrap: on" else "Word wrap: off", ArcvIcons.Wrap) { vm.getApplication<ArcvApp>().put(K.WRAP, !s.wrap) },
                MenuEntry(if (s.lineNumbers) "Line numbers: on" else "Line numbers: off", ArcvIcons.List) { vm.getApplication<ArcvApp>().put(K.LINES, !s.lineNumbers) },
                MenuEntry("Encoding: $enc", ArcvIcons.Code, divider = true) { val nx = encodings[(encodings.indexOf(enc) + 1) % encodings.size]; enc = nx; val r = raw; if (!dirty && r != null) { val t = decode(r, nx).replace("\r\n", "\n"); original = t; tfv = TextFieldValue(t) }; vm.toast("Encoding: $nx" + if (dirty) " (applies when saving)" else "") },
                MenuEntry("Line endings: ${if (eol == "\n") "LF" else "CRLF"}", ArcvIcons.Swap) { eol = if (eol == "\n") "\r\n" else "\n" },
            ))
        }, modifier = Modifier.onGloballyPositioned { pos = it.positionInRoot() + Offset(-300f, it.size.height.toFloat()) })
    }) {
        AnimatedVisibility(findOpen) {
            Column(Modifier.fillMaxWidth().background(c.surface).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Field(q, { q = it; cur = 0 }, Modifier.weight(1f), "Find", onDone = { jump(cur) }, focus = true)
                    Text(if (matches.isEmpty()) "0" else "${cur + 1}/${matches.size}", color = c.textDim, style = T.meta, modifier = Modifier.padding(horizontal = 8.dp))
                    IconBtn(ArcvIcons.Up, "Previous match", { jump(cur - 1) }, size = 36.dp)
                    IconBtn(ArcvIcons.Down, "Next match", { jump(cur + 1) }, size = 36.dp)
                }
                if (!readOnly) Row(verticalAlignment = Alignment.CenterVertically) {
                    Field(rep, { rep = it }, Modifier.weight(1f), "Replace with")
                    Spacer(Modifier.width(8.dp))
                    Btn("Replace", { if (matches.isNotEmpty()) { val st = matches[cur.coerceIn(0, matches.lastIndex)]; change(TextFieldValue(tfv.text.substring(0, st) + rep + tfv.text.substring(st + q.length), TextRange(st + rep.length))) } })
                    Spacer(Modifier.width(6.dp))
                    Btn("All", { if (q.isNotEmpty()) change(TextFieldValue(tfv.text.replace(q, rep, ignoreCase = true), TextRange(0))) })
                }
            }
        }
        val e = error
        if (e != null) EmptyState(ArcvIcons.Alert, "Can't open this file", e)
        else if (raw == null) Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { Text("Opening…", color = c.textDim, style = T.body) }
        else if (preview) {
            Row(Modifier.fillMaxWidth().background(c.surface).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Large file · fast view", color = c.textDim, style = T.meta, modifier = Modifier.weight(1f))
                Btn(if (readOnly) "Full view" else "Edit", { preview = false })
            }
            TextPreview(tfv.text, lang, pal, s.wrap, s.lineNumbers, T.mono.copy(fontSize = fontSp, lineHeight = lineH, color = c.text), Modifier.weight(1f).fillMaxWidth().navigationBarsPadding())
        }
        else {
            val vs = rememberScrollState()
            val hs = rememberScrollState()
            val lines = remember(tfv.text) { tfv.text.count { it == '\n' } + 1 }
            val numbers = remember(lines) { (1..lines).joinToString("\n") }
            val style = T.mono.copy(fontSize = fontSp, lineHeight = lineH, color = c.text)
            Row(Modifier.weight(1f).fillMaxWidth().verticalScroll(vs).imePadding().navigationBarsPadding()) {
                if (s.lineNumbers && !s.wrap) {
                    Text(numbers, color = c.disabled, style = style.copy(color = c.disabled, textAlign = TextAlign.End), modifier = Modifier.background(c.surface.copy(alpha = 0.6f)).padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 8.dp))
                }
                BoxWithConstraints(Modifier.weight(1f)) {
                    val minW = maxWidth
                    BasicTextField(
                        value = tfv, onValueChange = { change(it) }, readOnly = readOnly, textStyle = style, cursorBrush = SolidColor(c.accent), visualTransformation = trans,
                        modifier = (if (s.wrap) Modifier.fillMaxWidth() else Modifier.horizontalScroll(hs).widthIn(min = minW)).padding(horizontal = 10.dp, vertical = 8.dp).defaultMinSize(minHeight = 300.dp),
                    )
                }
            }
            if (big) Text("Large file: syntax highlighting is off.", color = c.warning, style = T.meta, modifier = Modifier.padding(8.dp))
        }
    }
    if (askDiscard) ArcvModal({ askDiscard = false }) { close ->
        Text("Unsaved changes", color = c.text, style = T.title); Spacer(Modifier.height(8.dp))
        Text("Save your changes to ${file.name} before leaving?", color = c.textDim, style = T.body)
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            Btn("Cancel", close, kind = BtnKind.Ghost)
            Btn("Discard", { close(); vm.pop() }, kind = BtnKind.Danger)
            if (!readOnly) Btn("Save", { close(); save(false); scope.launch { delay(300); vm.pop() } }, kind = BtnKind.Primary)
        }
    }
    if (askOverwrite) ArcvModal({ askOverwrite = false }) { close ->
        Text("File changed on disk", color = c.text, style = T.title); Spacer(Modifier.height(8.dp))
        Text("Another app modified ${file.name} after you opened it. Overwrite it with your version?", color = c.textDim, style = T.body)
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) { Btn("Cancel", close, kind = BtnKind.Ghost); Btn("Overwrite", { close(); save(true) }, kind = BtnKind.Danger) }
    }
}
