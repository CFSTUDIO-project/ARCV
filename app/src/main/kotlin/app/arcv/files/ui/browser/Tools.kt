package app.arcv.files.ui.browser

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.arcv.files.core.Errors
import app.arcv.files.core.Fmt
import app.arcv.files.core.Kinds
import app.arcv.files.fs.AnalysisResult
import app.arcv.files.fs.Analyzer
import app.arcv.files.fs.DupGroup
import app.arcv.files.fs.Duplicates
import app.arcv.files.fs.Volumes
import app.arcv.files.integration.Shares
import app.arcv.files.ui.icons.ArcvIcons
import app.arcv.files.ui.kit.Btn
import app.arcv.files.ui.kit.BtnKind
import app.arcv.files.ui.kit.Card
import app.arcv.files.ui.kit.Chip
import app.arcv.files.ui.kit.FileGlyph
import app.arcv.files.ui.kit.FolderGlyph
import app.arcv.files.ui.kit.FolderRole
import app.arcv.files.ui.kit.Ico
import app.arcv.files.ui.kit.pressable
import app.arcv.files.ui.kit.IconBtn
import app.arcv.files.ui.kit.ProgressBar
import app.arcv.files.ui.kit.SectionLabel
import app.arcv.files.ui.kit.Seg
import app.arcv.files.ui.theme.Arcv
import app.arcv.files.ui.theme.T
import app.arcv.files.ui.theme.kindColor
import java.io.File
import java.util.concurrent.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ViewerScreen(vm: BrowserViewModel, path: String, modifier: Modifier) {
    val c = Arcv.colors
    val ctx = LocalContext.current
    val f = File(path)
    val bmp by produceState<ImageBitmap?>(null, path) {
        value = withContext(Dispatchers.IO) {
            try {
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(path, o)
                var sample = 1
                while (o.outWidth / sample > 2600 || o.outHeight / sample > 2600) sample *= 2
                var b = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
                if (b != null) {
                    val rot = when (ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) { ExifInterface.ORIENTATION_ROTATE_90 -> 90f; ExifInterface.ORIENTATION_ROTATE_180 -> 180f; ExifInterface.ORIENTATION_ROTATE_270 -> 270f; else -> 0f }
                    if (rot != 0f) b = Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postRotate(rot) }, true)
                }
                b?.asImageBitmap()
            } catch (e: Throwable) { null }
        }
    }
    var scale by remember { mutableFloatStateOf(1f) }
    var off by remember { mutableStateOf(Offset.Zero) }
    var box by remember { mutableStateOf(IntSize.Zero) }
    var chrome by remember { mutableStateOf(true) }
    Box(modifier.background(Color.Black).onSizeChanged { box = it }) {
        val b = bmp
        if (b == null) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Loading…", color = Color.White.copy(alpha = 0.6f), style = T.body) }
        else Image(
            bitmap = b, contentDescription = f.name, contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
                .pointerInput(Unit) { detectTapGestures(onTap = { chrome = !chrome }, onDoubleTap = { scale = if (scale > 1.2f) 1f else 2.5f; off = Offset.Zero }) }
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        scale = (scale * zoom).coerceIn(1f, 8f)
                        val mx = box.width * (scale - 1f) / 2f
                        val my = box.height * (scale - 1f) / 2f
                        off = if (scale <= 1f) Offset.Zero else Offset((off.x + pan.x).coerceIn(-mx, mx), (off.y + pan.y).coerceIn(-my, my))
                    }
                }
                .graphicsLayer { scaleX = scale; scaleY = scale; translationX = off.x; translationY = off.y },
        )
        AnimatedVisibility(chrome, Modifier.align(Alignment.TopCenter), enter = fadeIn() + slideInVertically { -it }, exit = fadeOut() + slideOutVertically { -it }) {
            Row(Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.55f)).statusBarsPadding().height(56.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconBtn(ArcvIcons.Back, "Back", { vm.pop() }, tint = Color.White)
                Column(Modifier.weight(1f).padding(horizontal = 6.dp)) { Text(f.name, color = Color.White, style = T.name, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(Fmt.size(f.length(), vm.settings.decimalUnits) + (b?.let { " · ${it.width}×${it.height}" } ?: ""), color = Color.White.copy(alpha = 0.7f), style = T.meta) }
                IconBtn(ArcvIcons.Share, "Share", { Shares.share(ctx, listOf(f)) }, tint = Color.White)
                IconBtn(ArcvIcons.Open, "Open with", { Shares.open(ctx, f, true) }, tint = Color.White)
            }
        }
    }
}

// ------------------------------------------------------------------------------------------------ storage analyzer
@Composable
fun AnalyzerScreen(vm: BrowserViewModel, modifier: Modifier) {
    val c = Arcv.colors
    val dec = vm.settings.decimalUnits
    var root by remember { mutableStateOf(Volumes.primaryRoot()) }
    var result by remember { mutableStateOf<AnalysisResult?>(null) }
    var scanning by remember { mutableStateOf(false) }
    var scanned by remember { mutableIntStateOf(0) }
    var err by remember { mutableStateOf<String?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    fun start() {
        job?.cancel(); scanning = true; result = null; err = null; scanned = 0
        job = scope.launch {
            try { result = withContext(Dispatchers.IO) { Analyzer.scan(root, 30, { scanned = it }, JobProgress(coroutineContext[Job]!!)) } }
            catch (e: CancellationException) { } catch (e: Exception) { err = Errors.friendly(e) } finally { scanning = false }
        }
    }
    DisposableEffect(Unit) { onDispose { job?.cancel() } }
    ScreenScaffold("Storage analyzer", { vm.pop() }, modifier) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (v in vm.volumes) Chip(v.label, root == v.root, { root = v.root; result = null }, icon = ArcvIcons.Storage)
                (vm.location as? Location.Dir)?.let { l -> Chip("Current folder", root.absolutePath == l.path, { root = File(l.path); result = null }, icon = ArcvIcons.Folder) }
            }
            Text(root.absolutePath, color = c.textDim, style = T.meta)
            if (!scanning) Btn(if (result == null) "Scan" else "Scan again", { start() }, Modifier.fillMaxWidth(), BtnKind.Primary, icon = ArcvIcons.Pie)
            if (scanning) Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp)) { Text("Scanning… $scanned items", color = c.text, style = T.body); Spacer(Modifier.height(10.dp)); ProgressBar(null, Modifier.fillMaxWidth()); Spacer(Modifier.height(10.dp)); Btn("Cancel", { job?.cancel(); scanning = false }, kind = BtnKind.Ghost) } }
            err?.let { Text(it, color = c.error, style = T.body) }
            result?.let { r ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(Fmt.size(r.totalBytes, dec), color = c.text, style = T.title.copy(fontSize = 26.sp))
                        Text("${Fmt.plural(r.files, "file", "files")} in ${Fmt.plural(r.dirs, "folder", "folders")}", color = c.textDim, style = T.body)
                        Spacer(Modifier.height(14.dp))
                        val parts = r.byKind.entries.filter { it.value > 0 }.sortedByDescending { it.value }
                        Row(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(7.dp))) { for (p in parts) Box(Modifier.weight(p.value.toFloat()).fillMaxHeight().background(kindColor(p.key, c.dark))) }
                        Spacer(Modifier.height(12.dp))
                        for (p in parts) Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(kindColor(p.key, c.dark)))
                            Spacer(Modifier.width(10.dp))
                            Text(p.key.label, color = c.text, style = T.body, modifier = Modifier.weight(1f))
                            Text(Fmt.size(p.value, dec), color = c.textDim, style = T.body)
                        }
                    }
                }
                if (r.largestFolders.isNotEmpty()) {
                    SectionLabel("Largest folders", Modifier.padding(horizontal = 0.dp))
                    Card(Modifier.fillMaxWidth()) { for ((p, sz) in r.largestFolders.take(10)) Row(Modifier.fillMaxWidth().pressable(true) { vm.pop(); vm.go(Location.Dir(p)) }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) { FolderGlyph(FolderRole.PLAIN, 28.dp); Spacer(Modifier.width(12.dp)); Text(File(p).name, color = c.text, style = T.body, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis); Text(Fmt.size(sz, dec), color = c.textDim, style = T.body) } }
                }
                if (r.largestFiles.isNotEmpty()) {
                    SectionLabel("Largest files", Modifier.padding(horizontal = 0.dp))
                    Card(Modifier.fillMaxWidth()) { for (e in r.largestFiles.take(15)) Row(Modifier.fillMaxWidth().pressable(true) { vm.pop(); e.file.absoluteFile.parentFile?.let { vm.go(Location.Dir(it.absolutePath)) } }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) { FileGlyph(e.kind, e.ext, 28.dp, showLabel = false); Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f)) { Text(e.name, color = c.text, style = T.body, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(e.file.absoluteFile.parent ?: "", color = c.textDim, style = T.meta, maxLines = 1, overflow = TextOverflow.Ellipsis) }; Text(Fmt.size(e.size, dec), color = c.textDim, style = T.body) } }
                }
            }
        }
    }
}

// ------------------------------------------------------------------------------------------------ duplicate finder
@Composable
fun DuplicatesScreen(vm: BrowserViewModel, modifier: Modifier) {
    val c = Arcv.colors
    val dec = vm.settings.decimalUnits
    var root by remember { mutableStateOf((vm.location as? Location.Dir)?.let { File(it.path) } ?: Volumes.primaryRoot()) }
    var minKb by remember { mutableIntStateOf(100) }
    var groups by remember { mutableStateOf<List<DupGroup>?>(null) }
    var scanning by remember { mutableStateOf(false) }
    var scanned by remember { mutableIntStateOf(0) }
    var total by remember { mutableLongStateOf(0L) }
    var done by remember { mutableLongStateOf(0L) }
    var err by remember { mutableStateOf<String?>(null) }
    var picked by remember { mutableStateOf<Set<String>>(emptySet()) }
    var job by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    fun start() {
        job?.cancel(); scanning = true; groups = null; err = null; scanned = 0; total = 0; done = 0; picked = emptySet()
        job = scope.launch {
            try {
                groups = withContext(Dispatchers.IO) { Duplicates.find(root, minKb * 1024L, false, { scanned = it }, JobProgress(coroutineContext[Job]!!, { b, _ -> total = b }, { n -> done += n })) }
            } catch (e: CancellationException) { } catch (e: Exception) { err = Errors.friendly(e) } finally { scanning = false }
        }
    }
    DisposableEffect(Unit) { onDispose { job?.cancel() } }
    ScreenScaffold("Duplicate finder", { vm.pop() }, modifier) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (v in vm.volumes) Chip(v.label, root == v.root, { root = v.root }, icon = ArcvIcons.Storage)
                (vm.location as? Location.Dir)?.let { l -> Chip("Current folder", root.absolutePath == l.path, { root = File(l.path) }, icon = ArcvIcons.Folder) }
            }
            Text(root.absolutePath, color = c.textDim, style = T.meta)
            Seg(listOf("≥ 1 KB", "≥ 100 KB", "≥ 1 MB"), when (minKb) { 1 -> 0; 100 -> 1; else -> 2 }, { minKb = when (it) { 0 -> 1; 1 -> 100; else -> 1024 } }, Modifier.fillMaxWidth())
            if (!scanning) Btn(if (groups == null) "Find duplicates" else "Scan again", { start() }, Modifier.fillMaxWidth(), BtnKind.Primary, icon = ArcvIcons.Duplicate)
            if (scanning) Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp)) {
                Text(if (total > 0) "Comparing candidates… ${(done * 100 / total.coerceAtLeast(1)).coerceIn(0, 100)}%" else "Scanning… $scanned items", color = c.text, style = T.body)
                Spacer(Modifier.height(10.dp)); ProgressBar(if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else null, Modifier.fillMaxWidth()); Spacer(Modifier.height(10.dp))
                Btn("Cancel", { job?.cancel(); scanning = false }, kind = BtnKind.Ghost)
            } }
            err?.let { Text(it, color = c.error, style = T.body) }
            groups?.let { gs ->
                if (gs.isEmpty()) EmptyBox("No duplicates found", "Files are compared by size, then by content (SHA-256).")
                else {
                    Text("${Fmt.plural(gs.size, "group", "groups")} · ${Fmt.size(gs.sumOf { it.wasted }, dec)} could be freed", color = c.text, style = T.name)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Btn("Keep oldest", { picked = gs.flatMap { g -> g.files.sortedBy { it.lastModified() }.drop(1) }.map { it.absolutePath }.toSet() })
                        Btn("Clear", { picked = emptySet() }, kind = BtnKind.Ghost)
                    }
                    for (g in gs.take(200)) Card(Modifier.fillMaxWidth()) {
                        Text("${g.files.size} copies · ${Fmt.size(g.size, dec)} each", color = c.textDim, style = T.label, modifier = Modifier.padding(14.dp, 12.dp, 14.dp, 4.dp))
                        for (f in g.files) {
                            val on = picked.contains(f.absolutePath)
                            Row(Modifier.fillMaxWidth().pressable(true) { picked = if (on) picked - f.absolutePath else picked + f.absolutePath }.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(22.dp).clip(RoundedCornerShape(6.dp)).background(if (on) c.accent else Color.Transparent).border(1.5.dp, if (on) c.accent else c.textDim, RoundedCornerShape(6.dp)), contentAlignment = Alignment.Center) { if (on) Ico(ArcvIcons.Check, c.onAccent, 15.dp) }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) { Text(f.name, color = c.text, style = T.body, maxLines = 1, overflow = TextOverflow.Ellipsis); Text((f.absoluteFile.parent ?: "") + " · " + Fmt.dateShort(f.lastModified()), color = c.textDim, style = T.meta, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                    if (picked.isNotEmpty()) Btn("Move ${picked.size} selected to Trash", {
                        val items = picked.map { File(it) }.filter { it.exists() }.map { f -> Item(f.absolutePath, f.name, false, f.length(), f.lastModified(), Kinds.ofName(f.name), Kinds.ext(f.name), false, f) }
                        vm.requestDelete(items)
                    }, Modifier.fillMaxWidth(), BtnKind.Danger, icon = ArcvIcons.Trash)
                }
            }
        }
    }
}

@Composable
private fun EmptyBox(title: String, text: String) {
    val c = Arcv.colors
    Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(20.dp)) { Text(title, color = c.text, style = T.title); Text(text, color = c.textDim, style = T.body, modifier = Modifier.padding(top = 4.dp)) } }
}
