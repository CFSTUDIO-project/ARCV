package app.arcv.files.ui.browser

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.arcv.files.archive.ArchiveFormat
import app.arcv.files.archive.ExtractOptions
import app.arcv.files.archive.Formats
import app.arcv.files.archive.Level
import app.arcv.files.core.Errors
import app.arcv.files.core.FileKind
import app.arcv.files.core.Fmt
import app.arcv.files.core.Names
import app.arcv.files.core.Progress
import app.arcv.files.core.Resolution
import app.arcv.files.data.TagDefs
import app.arcv.files.fs.FileOps
import app.arcv.files.fs.Hashing
import app.arcv.files.fs.Sorter
import app.arcv.files.fs.Volumes
import app.arcv.files.integration.Shares
import app.arcv.files.ops.ConflictAnswer
import app.arcv.files.ops.OpStatus
import app.arcv.files.ops.Operation
import app.arcv.files.ui.icons.ArcvIcons
import app.arcv.files.ui.kit.ArcvModal
import app.arcv.files.ui.kit.ArcvSheet
import app.arcv.files.ui.kit.Btn
import app.arcv.files.ui.kit.BtnKind
import app.arcv.files.ui.kit.Card
import app.arcv.files.ui.kit.Chip
import app.arcv.files.ui.kit.Field
import app.arcv.files.ui.kit.FileGlyph
import app.arcv.files.ui.kit.FolderGlyph
import app.arcv.files.ui.kit.Ico
import app.arcv.files.ui.kit.pressable
import app.arcv.files.ui.kit.IconBtn
import app.arcv.files.ui.kit.ProgressBar
import app.arcv.files.ui.kit.Seg
import app.arcv.files.ui.kit.Toggle
import app.arcv.files.ui.kit.folderRole
import app.arcv.files.ui.theme.Arcv
import app.arcv.files.ui.theme.T
import app.arcv.files.ui.theme.TagColors
import java.io.File
import java.util.Locale
import java.util.concurrent.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

@Composable
fun ModalHost(vm: BrowserViewModel) {
    val m = vm.modal ?: return
    val dismiss: () -> Unit = { vm.dismiss(m) }
    when (m) {
        Modal.NewFolder -> NameDialog("New folder", "Folder name", "", "Create", dismiss) { n -> Names.validate(n) ?: run { vm.newFolder(n); null } }
        Modal.NewFile -> NameDialog("New file", "File name", "untitled.txt", "Create", dismiss) { n -> Names.validate(n) ?: run { vm.newFile(n); null } }
        is Modal.Rename -> NameDialog("Rename", "New name", m.item.name, "Rename", dismiss) { n -> vm.rename(m.item, n) }
        is Modal.BatchRename -> BatchRenameDialog(vm, m, dismiss)
        is Modal.Delete -> DeleteDialog(vm, m, dismiss)
        is Modal.Properties -> PropertiesDialog(vm, m, dismiss)
        is Modal.Compress -> CompressDialog(vm, m, dismiss)
        is Modal.Extract -> ExtractDialog(vm, m, dismiss)
        is Modal.ExtractEntries -> ExtractEntriesSheet(vm, m, dismiss)
        is Modal.Password -> PasswordDialog(vm, m, dismiss)
        is Modal.ArchiveMenu -> ArchiveMenuSheet(vm, m, dismiss)
        is Modal.EntryMenu -> EntryMenuSheet(vm, m, dismiss)
        is Modal.Tags -> TagsSheet(vm, m, dismiss)
        is Modal.PickFolder -> FolderPicker(File(m.start), m.title, { f -> m.onPick(f); dismiss() }, dismiss)
        is Modal.Checksum -> ChecksumDialog(m, dismiss)
        is Modal.ArchiveInfo -> ArchiveInfoDialog(vm, m, dismiss)
        Modal.EmptyTrash -> ConfirmDialog("Empty Trash?", "Everything in Trash will be deleted permanently. This can't be undone.", "Empty Trash", true, dismiss) { vm.emptyTrash() }
        Modal.Operations -> OperationsSheet(vm, dismiss)
        is Modal.Message -> ConfirmDialog(m.title, m.text, "OK", false, dismiss, showCancel = false) { }
    }
}

@Composable
private fun DialogTitle(text: String, sub: String? = null) {
    val c = Arcv.colors
    Text(text, color = c.text, style = T.title.copy(fontSize = 19.sp))
    if (sub != null) Text(sub, color = c.textDim, style = T.body, modifier = Modifier.padding(top = 4.dp))
    Spacer(Modifier.height(14.dp))
}

@Composable
private fun ButtonRow(content: @Composable RowScope.() -> Unit) {
    Spacer(Modifier.height(18.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End), content = content)
}

@Composable
private fun ConfirmDialog(title: String, text: String, ok: String, danger: Boolean, dismiss: () -> Unit, showCancel: Boolean = true, onOk: () -> Unit) {
    ArcvModal(dismiss) { close ->
        DialogTitle(title)
        Text(text, color = Arcv.colors.textDim, style = T.body)
        ButtonRow { if (showCancel) Btn("Cancel", close, kind = BtnKind.Ghost); Btn(ok, { close(); onOk() }, kind = if (danger) BtnKind.Danger else BtnKind.Primary) }
    }
}

@Composable
private fun NameDialog(title: String, hint: String, initial: String, ok: String, dismiss: () -> Unit, onSubmit: (String) -> String?) {
    val c = Arcv.colors
    var text by remember { mutableStateOf(initial) }
    var err by remember { mutableStateOf<String?>(null) }
    ArcvModal(dismiss) { close ->
        DialogTitle(title)
        val go = { val e = onSubmit(text); if (e == null) { close() } else { err = e } }
        Field(text, { text = it; err = null }, Modifier.fillMaxWidth(), hint, error = err != null, onDone = go, focus = true)
        if (err != null) Text(err!!, color = c.error, style = T.meta, modifier = Modifier.padding(top = 6.dp, start = 4.dp))
        ButtonRow { Btn("Cancel", close, kind = BtnKind.Ghost); Btn(ok, go, kind = BtnKind.Primary, enabled = text.isNotBlank()) }
    }
}

@Composable
private fun BatchRenameDialog(vm: BrowserViewModel, m: Modal.BatchRename, dismiss: () -> Unit) {
    val c = Arcv.colors
    var base by remember { mutableStateOf("") }
    var start by remember { mutableStateOf("1") }
    var err by remember { mutableStateOf<String?>(null) }
    ArcvModal(dismiss) { close ->
        DialogTitle("Batch rename", "${m.items.size} items become “name 01”, “name 02”… Extensions are kept.")
        Field(base, { base = it; err = null }, Modifier.fillMaxWidth(), "Base name", error = err != null, focus = true)
        Spacer(Modifier.height(10.dp))
        Field(start, { start = it.filter { ch -> ch.isDigit() }.take(5) }, Modifier.fillMaxWidth(), "Start number", keyboard = KeyboardType.Number)
        if (err != null) Text(err!!, color = c.error, style = T.meta, modifier = Modifier.padding(top = 6.dp, start = 4.dp))
        ButtonRow { Btn("Cancel", close, kind = BtnKind.Ghost); Btn("Rename", { val e = vm.batchRename(m.items, base, start.toIntOrNull() ?: 1); if (e == null) { close() } else { err = e } }, kind = BtnKind.Primary, enabled = base.isNotBlank()) }
    }
}

@Composable
private fun DeleteDialog(vm: BrowserViewModel, m: Modal.Delete, dismiss: () -> Unit) {
    val c = Arcv.colors
    val names = m.items.take(3).joinToString(", ") { it.name } + if (m.items.size > 3) " and ${m.items.size - 3} more" else ""
    ArcvModal(dismiss) { close ->
        DialogTitle(if (m.permanent) "Delete permanently?" else "Move to Trash?", names)
        Text(if (m.permanent) "This can't be undone." else "You can restore ${if (m.items.size == 1) "it" else "them"} from Trash.", color = if (m.permanent) c.error else c.textDim, style = T.body)
        ButtonRow { Btn("Cancel", close, kind = BtnKind.Ghost); Btn(if (m.permanent) "Delete" else "Move to Trash", { close(); vm.confirmDelete(m.items, m.permanent) }, kind = if (m.permanent) BtnKind.Danger else BtnKind.Primary) }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    val c = Arcv.colors
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Text(label, color = c.textDim, style = T.body, modifier = Modifier.width(104.dp))
        Text(value, color = c.text, style = T.body, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun PropertiesDialog(vm: BrowserViewModel, m: Modal.Properties, dismiss: () -> Unit) {
    val dec = vm.settings.decimalUnits
    val files = m.items.mapNotNull { it.file }
    val totals by produceState<FileOps.Totals?>(null, m) { value = withContext(Dispatchers.IO) { FileOps.measure(files) } }
    ArcvModal(dismiss) { close ->
        if (m.items.size == 1) {
            val it1 = m.items[0]
            val f = it1.file
            DialogTitle(it1.name, it1.kind.label)
            InfoRow("Where", f?.absoluteFile?.parent ?: "—")
            InfoRow("Size", totals?.let { Fmt.size(it.bytes, dec) + if (it1.isDir) " · ${Fmt.plural((it.items - 1).coerceAtLeast(0), "item", "items")}" else "" } ?: "Calculating…")
            InfoRow("Modified", Fmt.date(it1.modified))
            if (f != null) InfoRow("Access", (if (f.canRead()) "Read" else "") + (if (f.canWrite()) " · Write" else " · Read-only") + if (f.isHidden || f.name.startsWith(".")) " · Hidden" else "")
        } else {
            DialogTitle("${m.items.size} items")
            InfoRow("Size", totals?.let { Fmt.size(it.bytes, dec) } ?: "Calculating…")
            InfoRow("Contains", totals?.let { Fmt.plural(it.items, "item", "items") } ?: "Calculating…")
        }
        ButtonRow {
            val f = m.items.singleOrNull()?.file
            if (f != null && f.isFile) Btn("Checksum", { close(); vm.modal = Modal.Checksum(f) }, icon = ArcvIcons.Hash)
            Btn("Done", close, kind = BtnKind.Primary)
        }
    }
}

@Composable
private fun ChecksumDialog(m: Modal.Checksum, dismiss: () -> Unit) {
    val c = Arcv.colors
    val ctx = LocalContext.current
    var result by remember { mutableStateOf<Map<String, String>?>(null) }
    var frac by remember { mutableFloatStateOf(0f) }
    var err by remember { mutableStateOf<String?>(null) }
    var expected by remember { mutableStateOf("") }
    LaunchedEffect(m.file) {
        try {
            result = withContext(Dispatchers.IO) {
                val job = coroutineContext[Job]!!
                var tot = 1L
                var done = 0L
                Hashing.digest(m.file, listOf("MD5", "SHA-1", "SHA-256"), object : Progress {
                    override fun total(bytes: Long, items: Int) { tot = bytes.coerceAtLeast(1) }
                    override fun current(name: String) {}
                    override fun bytes(n: Long) { done += n; frac = done.toFloat() / tot }
                    override fun itemDone() {}
                    override fun note(msg: String) {}
                    override fun check() { job.ensureActive() }
                })
            }
        } catch (e: CancellationException) { throw e } catch (e: Exception) { err = Errors.friendly(e) }
    }
    ArcvModal(dismiss) { close ->
        DialogTitle("Checksum", m.file.name)
        val r = result
        if (r == null && err == null) { ProgressBar(frac, Modifier.fillMaxWidth()); Text("Reading ${Fmt.size(m.file.length())}…", color = c.textDim, style = T.meta, modifier = Modifier.padding(top = 8.dp)) }
        if (err != null) Text(err!!, color = c.error, style = T.body)
        if (r != null) {
            for ((k, v) in r) {
                Text(k, color = c.textDim, style = T.label)
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(v, color = c.text, style = T.mono.copy(fontSize = 11.5.sp), modifier = Modifier.weight(1f))
                    IconBtn(ArcvIcons.Copy, "Copy $k", { (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText(k, v)) }, size = 36.dp)
                }
            }
            Field(expected, { expected = it.trim() }, Modifier.fillMaxWidth(), "Paste a checksum to compare")
            val e = expected.lowercase()
            if (e.isNotEmpty()) { val ok = r.values.any { it == e }; Text(if (ok) "Match — the file is identical" else "No match", color = if (ok) c.success else c.error, style = T.body.copy(fontWeight = FontWeight.SemiBold), modifier = Modifier.padding(top = 8.dp)) }
        }
        ButtonRow { Btn("Done", close, kind = BtnKind.Primary) }
    }
}

@Composable
private fun PasswordDialog(vm: BrowserViewModel, m: Modal.Password, dismiss: () -> Unit) {
    val c = Arcv.colors
    var pw by remember { mutableStateOf("") }
    ArcvModal(dismiss) { close ->
        DialogTitle("Password required", m.archive.name)
        if (m.wrong) Text("That password didn't work. Try again.", color = c.error, style = T.body, modifier = Modifier.padding(bottom = 10.dp))
        Field(pw, { pw = it }, Modifier.fillMaxWidth(), "Password", password = true, onDone = { if (pw.isNotEmpty()) { close(); vm.openArchive(m.archive, pw.toCharArray()) } }, focus = true)
        Text("The password is kept in memory only while the archive is open.", color = c.textDim, style = T.meta, modifier = Modifier.padding(top = 8.dp))
        ButtonRow { Btn("Cancel", close, kind = BtnKind.Ghost); Btn("Unlock", { close(); vm.openArchive(m.archive, pw.toCharArray()) }, kind = BtnKind.Primary, enabled = pw.isNotEmpty()) }
    }
}

// ------------------------------------------------------------------------------------------------ compress / extract
@Composable
private fun DestRow(label: String, dest: File, onChange: () -> Unit) {
    val c = Arcv.colors
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.bg.copy(alpha = if (c.dark) 0.5f else 1f)).border(1.dp, c.border, RoundedCornerShape(12.dp)).pressable(true, onChange).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Ico(ArcvIcons.Folder, c.accent, 20.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) { Text(label, color = c.textDim, style = T.meta); Text(dest.absolutePath, color = c.text, style = T.body, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        Text("Change", color = c.accent, style = T.name)
    }
}

@Composable
private fun ToggleRow(label: String, sub: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    val c = Arcv.colors
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(label, color = c.text, style = T.body); if (sub != null) Text(sub, color = c.textDim, style = T.meta) }
        Toggle(checked, onChange)
    }
}

@Composable
private fun CompressDialog(vm: BrowserViewModel, m: Modal.Compress, dismiss: () -> Unit) {
    val c = Arcv.colors
    val s = vm.settings
    val single = m.sources.size == 1 && m.sources[0].isFile
    val fmts = remember { Formats.creatable + if (single) Formats.creatableSingle else emptyList() }
    var fmt by remember { mutableStateOf(fmts.firstOrNull { it.name == s.defFormat } ?: ArchiveFormat.ZIP) }
    var level by remember { mutableStateOf(Level.values().firstOrNull { it.name == s.defLevel } ?: Level.NORMAL) }
    val base = remember { if (m.sources.size == 1) (if (m.sources[0].isDirectory) m.sources[0].name else Names.splitExt(m.sources[0].name).first) else (m.sources.firstOrNull()?.absoluteFile?.parentFile?.name ?: "Archive") }
    var name by remember { mutableStateOf(base) }
    var dest by remember { mutableStateOf((vm.location as? Location.Dir)?.let { File(it.path) } ?: File(Volumes.primaryRoot(), "Download")) }
    var pw by remember { mutableStateOf("") }
    var split by remember { mutableStateOf("") }
    var keep by remember { mutableStateOf(s.keepStructure) }
    var del by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    ArcvModal(dismiss) { close ->
        Column(Modifier.verticalScroll(rememberScrollState()).weight(1f, fill = false)) {
            DialogTitle("Compress", Fmt.plural(m.sources.size, "item", "items"))
            Field(name, { name = it; err = null }, Modifier.fillMaxWidth(), "Archive name", error = err != null)
            if (err != null) Text(err!!, color = c.error, style = T.meta, modifier = Modifier.padding(top = 4.dp, start = 4.dp))
            Spacer(Modifier.height(12.dp))
            Text("FORMAT", color = c.textDim, style = T.label)
            Spacer(Modifier.height(6.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (f in fmts) Chip(f.label, f == fmt, { fmt = f; if (!f.canEncrypt) pw = "" })
            }
            Spacer(Modifier.height(12.dp))
            Text("COMPRESSION", color = c.textDim, style = T.label)
            Spacer(Modifier.height(6.dp))
            Seg(Level.values().map { it.label }, level.ordinal, { level = Level.values()[it] }, Modifier.fillMaxWidth())
            if (level == Level.ULTRA && (fmt == ArchiveFormat.SEVEN_Z || fmt == ArchiveFormat.TAR_XZ || fmt == ArchiveFormat.XZ)) Text("Ultra uses more memory and time.", color = c.warning, style = T.meta, modifier = Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(12.dp))
            if (fmt.canEncrypt) { Field(pw, { pw = it }, Modifier.fillMaxWidth(), "Password (optional) — AES-256", password = true); Spacer(Modifier.height(12.dp)) }
            else Text(if (fmt == ArchiveFormat.SEVEN_Z) "Encrypted 7z can't be created in this build. Use ZIP for password protection." else "${fmt.label} has no password support.", color = c.textDim, style = T.meta, modifier = Modifier.padding(bottom = 12.dp))
            DestRow("Save in", dest) { picking = true }
            Spacer(Modifier.height(8.dp))
            if (!fmt.single) Field(split, { split = it.filter { ch -> ch.isDigit() }.take(6) }, Modifier.fillMaxWidth(), "Split into volumes of … MB (optional)", keyboard = KeyboardType.Number)
            if (!fmt.single) ToggleRow("Keep folder structure", "Off flattens everything into one level", keep) { keep = it }
            ToggleRow("Delete originals afterwards", "Moved to Trash, only after success", del) { del = it }
        }
        ButtonRow {
            Btn("Cancel", close, kind = BtnKind.Ghost)
            Btn("Compress", {
                val e = Names.validate(name)
                val splitMb = split.toLongOrNull() ?: 0L
                if (e != null) err = e
                else {
                    val file = File(dest, Names.uniqueIn(dest, name.trim() + "." + fmt.defaultExt))
                    close()
                    vm.compress(m.sources, file, fmt, level, if (pw.isNotEmpty() && fmt.canEncrypt) pw.toCharArray() else null, keep, splitMb, del)
                }
            }, kind = BtnKind.Primary)
        }
    }
    if (picking) FolderPicker(dest, "Save archive in", { dest = it; picking = false }, { picking = false })
}

@Composable
private fun ExtractDialog(vm: BrowserViewModel, m: Modal.Extract, dismiss: () -> Unit) {
    val c = Arcv.colors
    val parent = m.archive.absoluteFile.parentFile ?: File(Volumes.primaryRoot(), "Download")
    val baseName = remember { val fmt = Formats.byName(m.archive.name); var n = m.archive.name.removeSuffix(".001"); if (fmt != null) for (e in fmt.exts.sortedByDescending { it.length }) if (n.lowercase().endsWith(".$e")) { n = n.substring(0, n.length - e.length - 1); break }; n }
    var mode by remember { mutableStateOf(1) }
    var custom by remember { mutableStateOf(parent) }
    var pw by remember { mutableStateOf("") }
    var picking by remember { mutableStateOf(false) }
    ArcvModal(dismiss) { close ->
        DialogTitle("Extract", m.archive.name)
        Text("DESTINATION", color = c.textDim, style = T.label)
        Spacer(Modifier.height(6.dp))
        Seg(listOf("Here", "New folder", "Choose…"), mode, { mode = it; if (it == 2) picking = true }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        val dest = when (mode) { 0 -> parent; 1 -> File(parent, Names.uniqueIn(parent, baseName)); else -> custom }
        Text(dest.absolutePath, color = c.textDim, style = T.meta, maxLines = 2)
        Spacer(Modifier.height(12.dp))
        Field(pw, { pw = it }, Modifier.fillMaxWidth(), "Password (if the archive is protected)", password = true)
        Text("Files that already exist will ask you what to do.", color = c.textDim, style = T.meta, modifier = Modifier.padding(top = 8.dp))
        ButtonRow { Btn("Cancel", close, kind = BtnKind.Ghost); Btn("Extract", { close(); vm.extract(m.archive, dest, ExtractOptions(), if (pw.isNotEmpty()) pw.toCharArray() else null) }, kind = BtnKind.Primary) }
    }
    if (picking) FolderPicker(custom, "Extract to", { custom = it; mode = 2; picking = false }, { picking = false })
}

@Composable
private fun SheetRow(icon: ImageVector, title: String, sub: String? = null, enabled: Boolean = true, danger: Boolean = false, onClick: () -> Unit) {
    val c = Arcv.colors
    Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).pressable(enabled, onClick).padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Ico(icon, if (!enabled) c.disabled else if (danger) c.error else c.accent, 22.dp)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = if (enabled) (if (danger) c.error else c.text) else c.disabled, style = T.name)
            if (sub != null) Text(sub, color = c.textDim, style = T.meta)
        }
    }
}

@Composable
private fun ExtractEntriesSheet(vm: BrowserViewModel, m: Modal.ExtractEntries, dismiss: () -> Unit) {
    var picking by remember { mutableStateOf(false) }
    val arc = File(m.archive)
    val parent = arc.absoluteFile.parentFile ?: File(Volumes.primaryRoot(), "Download")
    ArcvSheet(dismiss) { close ->
        Text("Extract ${Fmt.plural(m.entries.size, "item", "items")} to…", color = Arcv.colors.text, style = T.title, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
        SheetRow(ArcvIcons.Folder, "Next to the archive", parent.absolutePath) { close(); vm.extractEntries(m.archive, m.entries, parent) }
        SheetRow(ArcvIcons.Download, "Downloads", File(Volumes.primaryRoot(), "Download").absolutePath) { close(); vm.extractEntries(m.archive, m.entries, File(Volumes.primaryRoot(), "Download")) }
        SheetRow(ArcvIcons.FolderPlus, "Choose folder…") { picking = true }
    }
    if (picking) FolderPicker(parent, "Extract to", { picking = false; vm.dismiss(m); vm.extractEntries(m.archive, m.entries, it) }, { picking = false })
}

@Composable
private fun ArchiveMenuSheet(vm: BrowserViewModel, m: Modal.ArchiveMenu, dismiss: () -> Unit) {
    val c = Arcv.colors
    val f = m.item.file ?: return
    val ctx = LocalContext.current
    val fmt = remember(f) { try { Formats.detect(f) } catch (e: Exception) { null } }
    val ok = fmt != null && fmt.supported
    val parent = f.absoluteFile.parentFile ?: f
    val baseName = remember { var n = f.name.removeSuffix(".001"); if (fmt != null) for (e in fmt.exts.sortedByDescending { it.length }) if (n.lowercase().endsWith(".$e")) { n = n.substring(0, n.length - e.length - 1); break }; n }
    ArcvSheet(dismiss) { close ->
        Row(Modifier.padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            FileGlyph(FileKind.ARCHIVE, m.item.ext, 48.dp)
            Spacer(Modifier.width(14.dp))
            Column {
                Text(m.item.name, color = c.text, style = T.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text((fmt?.label ?: "Unknown format") + " · " + Fmt.size(f.length(), vm.settings.decimalUnits), color = c.textDim, style = T.meta)
            }
        }
        if (!ok) Text(if (fmt == ArchiveFormat.RAR) "RAR isn't supported in this build. See docs/ARCHIVE_SUPPORT_MATRIX.md for why and what's planned." else "This file doesn't look like a supported archive.", color = c.warning, style = T.body, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
        SheetRow(ArcvIcons.Archive, "Browse archive", "Look inside without extracting", ok) { close(); vm.openArchive(f) }
        SheetRow(ArcvIcons.Extract, "Extract here", parent.name + "/", ok) { close(); vm.extract(f, parent, ExtractOptions(), null) }
        SheetRow(ArcvIcons.FolderPlus, "Extract to “$baseName/”", "New folder next to the archive", ok) { close(); vm.extract(f, File(parent, Names.uniqueIn(parent, baseName)), ExtractOptions(), null) }
        SheetRow(ArcvIcons.Folder, "Extract…", "Choose destination, password", ok) { close(); vm.modal = Modal.Extract(f) }
        SheetRow(ArcvIcons.CheckCircle, "Test archive", "Verify every file can be read", ok) { close(); vm.testArchive(f, null) }
        SheetRow(ArcvIcons.Open, "Open with…") { close(); if (!Shares.open(ctx, f, true)) vm.toast("No app can open this file") }
        SheetRow(ArcvIcons.Info, "Properties") { close(); vm.modal = Modal.Properties(listOf(m.item)) }
    }
}

@Composable
private fun EntryMenuSheet(vm: BrowserViewModel, m: Modal.EntryMenu, dismiss: () -> Unit) {
    val c = Arcv.colors
    ArcvSheet(dismiss) { close ->
        Row(Modifier.padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            FileGlyph(m.item.kind, m.item.ext, 48.dp)
            Spacer(Modifier.width(14.dp))
            Column { Text(m.item.name, color = c.text, style = T.title, maxLines = 2); Text(Fmt.size(m.item.size, vm.settings.decimalUnits) + (m.item.note?.let { " · $it" } ?: "") + if (m.item.encrypted) " · Encrypted" else "", color = c.textDim, style = T.meta) }
        }
        SheetRow(ArcvIcons.Open, "Open", "Extracts to a temporary folder first") { close(); vm.openEntry(m.item) }
        SheetRow(ArcvIcons.Extract, "Extract…") { close(); vm.modal = Modal.ExtractEntries((vm.location as? Location.Archive)?.archive ?: "", listOf(m.item)) }
    }
}

@Composable
private fun TagsSheet(vm: BrowserViewModel, m: Modal.Tags, dismiss: () -> Unit) {
    val c = Arcv.colors
    var mask by remember { mutableIntStateOf(if (m.items.size == 1) vm.library.tagsOf(m.items[0].id) else 0) }
    ArcvSheet(dismiss) { close ->
        Text("Tags", color = c.text, style = T.title, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
        TagDefs.names.forEachIndexed { i, n ->
            val on = (mask shr i) and 1 == 1
            Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).pressable(true) { mask = mask xor (1 shl i) }.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(14.dp).clip(CircleShape).background(TagColors[i]))
                Spacer(Modifier.width(16.dp))
                Text(n, color = c.text, style = T.name, modifier = Modifier.weight(1f))
                if (on) Ico(ArcvIcons.Check, c.accent, 20.dp)
            }
        }
        Row(Modifier.fillMaxWidth().padding(20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)) {
            Btn("Cancel", close, kind = BtnKind.Ghost)
            Btn("Apply", { vm.applyTags(m.items, mask); close() }, kind = BtnKind.Primary)
        }
    }
}

@Composable
private fun ArchiveInfoDialog(vm: BrowserViewModel, m: Modal.ArchiveInfo, dismiss: () -> Unit) {
    val dec = vm.settings.decimalUnits
    val s = vm.sessionOf(m.archive)
    ArcvModal(dismiss) { close ->
        DialogTitle(File(m.archive).name, "Archive information")
        if (s == null) Text("This archive was closed.", color = Arcv.colors.textDim, style = T.body)
        else {
            val files = s.entries.filter { !it.isDir }
            val unpacked = files.filter { it.size >= 0 }.sumOf { it.size }
            val packed = File(m.archive).length()
            InfoRow("Format", s.format.label)
            InfoRow("Entries", "${Fmt.plural(files.size, "file", "files")}, ${Fmt.plural(s.entries.count { it.isDir }, "folder", "folders")}")
            InfoRow("Packed", Fmt.size(packed, dec))
            InfoRow("Unpacked", if (files.any { it.size < 0 }) "unknown" else Fmt.size(unpacked, dec))
            if (unpacked > 0 && packed > 0) InfoRow("Ratio", String.format(Locale.US, "%.1f×", unpacked.toDouble() / packed))
            InfoRow("Encrypted", if (s.encrypted) "Yes" else "No")
            s.comment?.let { InfoRow("Comment", it) }
        }
        ButtonRow { Btn("Done", close, kind = BtnKind.Primary) }
    }
}

// ------------------------------------------------------------------------------------------------ folder picker
@Composable
fun FolderPicker(start: File, title: String, onPick: (File) -> Unit, onClose: () -> Unit) {
    val c = Arcv.colors
    var cur by remember { mutableStateOf(if (start.isDirectory) start else Volumes.primaryRoot()) }
    var creating by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var tick by remember { mutableIntStateOf(0) }
    val dirs by produceState(emptyList<File>(), cur, tick) {
        value = withContext(Dispatchers.IO) { cur.listFiles()?.filter { it.isDirectory && !it.name.startsWith(".") }?.sortedWith(Comparator { a, b -> Sorter.natural(a.name, b.name) }) ?: emptyList() }
    }
    ArcvSheet(onClose) { close ->
        Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBtn(ArcvIcons.Up, "Parent folder", { cur.parentFile?.let { cur = it } }, enabled = cur.parentFile != null && cur.absolutePath != "/")
            Column(Modifier.weight(1f)) { Text(title, color = c.textDim, style = T.meta); Text(cur.absolutePath, color = c.text, style = T.body.copy(fontWeight = FontWeight.SemiBold), maxLines = 2, overflow = TextOverflow.Ellipsis) }
            IconBtn(ArcvIcons.FolderPlus, "New folder", { creating = !creating })
        }
        AnimatedVisibility(creating) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Field(newName, { newName = it }, Modifier.weight(1f), "Folder name", focus = true)
                Spacer(Modifier.width(8.dp))
                Btn("Create", { if (Names.validate(newName) == null && File(cur, newName.trim()).mkdirs()) { newName = ""; creating = false; tick++ } }, kind = BtnKind.Primary)
            }
        }
        LazyColumn(Modifier.height(320.dp)) {
            if (dirs.isEmpty()) item { Text("No subfolders", color = c.textDim, style = T.body, modifier = Modifier.padding(24.dp)) }
            items(dirs, key = { it.absolutePath }) { d ->
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).pressable(true) { cur = d }.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                    FolderGlyph(folderRole(d.name), 30.dp)
                    Spacer(Modifier.width(14.dp))
                    Text(d.name, color = c.text, style = T.body, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Ico(ArcvIcons.Forward, c.disabled, 16.dp)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)) {
            Btn("Cancel", close, kind = BtnKind.Ghost)
            Btn("Select this folder", { onPick(cur) }, kind = BtnKind.Primary, enabled = cur.canWrite())
        }
    }
}

// ------------------------------------------------------------------------------------------------ conflicts & operations
@Composable
fun ConflictHost(vm: BrowserViewModel) {
    val req = vm.ops.conflict ?: return
    val c = Arcv.colors
    var all by remember(req) { mutableStateOf(false) }
    val bothDirs = req.targetIsDir && req.sourceIsDir
    fun answer(r: Resolution) { vm.ops.answerConflict(ConflictAnswer(r, all)) }
    ArcvModal({ }, dismissible = false) { _ ->
        DialogTitle("“${req.name}” already exists", req.opTitle)
        Text(if (bothDirs) "A folder with this name is already here. Merge adds the new files into it." else "Choose what should happen to the existing item.", color = c.textDim, style = T.body)
        Spacer(Modifier.height(8.dp))
        ToggleRow("Apply to all remaining conflicts", null, all) { all = it }
        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (bothDirs) Btn("Merge", { answer(Resolution.MERGE) }, Modifier.fillMaxWidth(), BtnKind.Primary) else Btn("Replace", { answer(Resolution.REPLACE) }, Modifier.fillMaxWidth(), BtnKind.Danger)
            Btn("Keep both", { answer(Resolution.KEEP_BOTH) }, Modifier.fillMaxWidth())
            Btn("Skip", { answer(Resolution.SKIP) }, Modifier.fillMaxWidth())
            Btn("Cancel operation", { answer(Resolution.CANCEL) }, Modifier.fillMaxWidth(), BtnKind.Ghost)
        }
    }
}

@Composable
private fun OperationsSheet(vm: BrowserViewModel, dismiss: () -> Unit) {
    val c = Arcv.colors
    val ops = vm.ops.ops
    ArcvSheet(dismiss) { close ->
        Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Operations", color = c.text, style = T.title, modifier = Modifier.weight(1f))
            if (ops.any { !it.active }) Btn("Clear finished", { vm.ops.clearFinished() }, kind = BtnKind.Ghost)
        }
        if (ops.isEmpty()) Text("Nothing running. Copies, extractions and compressions show up here with real progress.", color = c.textDim, style = T.body, modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp))
        Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (op in ops.toList()) OpCard(vm, op)
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun OpCard(vm: BrowserViewModel, op: Operation) {
    val c = Arcv.colors
    var open by remember(op.id) { mutableStateOf(false) }
    val col = when (op.status) { OpStatus.SUCCESS -> c.success; OpStatus.FAILED -> c.error; OpStatus.PARTIAL -> c.warning; OpStatus.CANCELLED -> c.textDim; else -> c.accent }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(op.title, color = c.text, style = T.name, maxLines = 2)
                    if (op.subtitle.isNotEmpty()) Text(op.subtitle, color = c.textDim, style = T.meta, maxLines = 1)
                }
                if (op.active) IconBtn(ArcvIcons.Close, "Cancel", { vm.ops.cancel(op) }, size = 36.dp)
                else if (op.status != OpStatus.SUCCESS) IconBtn(ArcvIcons.Refresh, "Retry", { vm.ops.retry(op) }, size = 36.dp)
            }
            if (op.active) { Spacer(Modifier.height(8.dp)); ProgressBar(op.fraction, Modifier.fillMaxWidth(), col) }
            Spacer(Modifier.height(6.dp))
            Text(if (op.active) statusLine(vm, op) else (op.message ?: op.status.name.lowercase().replaceFirstChar { it.uppercase() }), color = if (op.active) c.textDim else col, style = T.meta)
            if (op.active && op.current.isNotEmpty()) Text(op.current, color = c.disabled, style = T.meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val details = op.failures + op.notes
            if (!op.active && details.isNotEmpty()) {
                Text(if (open) "Hide details" else "Show ${details.size} detail(s)", color = c.accent, style = T.meta.copy(fontWeight = FontWeight.SemiBold), modifier = Modifier.padding(top = 8.dp).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { open = !open })
                AnimatedVisibility(open) { Column(Modifier.padding(top = 6.dp)) { for (d in details.take(40)) Text("• $d", color = c.textDim, style = T.meta, modifier = Modifier.padding(vertical = 1.dp)) } }
            }
        }
    }
}
