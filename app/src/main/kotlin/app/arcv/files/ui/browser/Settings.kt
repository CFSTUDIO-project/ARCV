package app.arcv.files.ui.browser

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.arcv.files.ArcvApp
import app.arcv.files.BuildConfig
import app.arcv.files.archive.Formats
import app.arcv.files.archive.Level
import app.arcv.files.core.Progress
import app.arcv.files.data.K
import app.arcv.files.fs.Access
import app.arcv.files.ui.icons.ArcvIcons
import app.arcv.files.ui.kit.Btn
import app.arcv.files.ui.kit.Card
import app.arcv.files.ui.kit.Chip
import app.arcv.files.ui.kit.Ico
import app.arcv.files.ui.kit.IconBtn
import app.arcv.files.ui.kit.SectionLabel
import app.arcv.files.ui.kit.Seg
import app.arcv.files.ui.kit.Toggle
import app.arcv.files.ui.theme.Arcv
import app.arcv.files.ui.theme.T
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive

class JobProgress(private val job: Job, private val onTotal: (Long, Int) -> Unit = { _, _ -> }, private val onBytes: (Long) -> Unit = { }) : Progress {
    override fun total(bytes: Long, items: Int) { onTotal(bytes, items) }
    override fun current(name: String) {}
    override fun bytes(n: Long) { onBytes(n) }
    override fun itemDone() {}
    override fun note(msg: String) {}
    override fun check() { job.ensureActive() }
}

@Composable
fun ScreenScaffold(title: String, onBack: () -> Unit, modifier: Modifier, actions: @Composable RowScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    val c = Arcv.colors
    Column(modifier.background(c.bg)) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().height(56.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBtn(ArcvIcons.Back, "Back", onBack)
            Text(title, color = c.text, style = T.title, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 6.dp))
            actions()
        }
        content()
    }
}

@Composable
private fun SettingCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    SectionLabel(title)
    Card(Modifier.padding(horizontal = 14.dp).fillMaxWidth()) { Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), content = content) }
}

@Composable
private fun SwitchRow(title: String, sub: String?, key: String, value: Boolean) {
    val c = Arcv.colors
    val ctx = LocalContext.current
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { ArcvApp.of(ctx).put(key, !value) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) { Text(title, color = c.text, style = T.body); if (sub != null) Text(sub, color = c.textDim, style = T.meta) }
        Toggle(value) { ArcvApp.of(ctx).put(key, it) }
    }
}

@Composable
private fun ChoiceRow(title: String, sub: String?, key: String, options: List<Pair<String, String>>, current: String) {
    val c = Arcv.colors
    val ctx = LocalContext.current
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(title, color = c.text, style = T.body)
        if (sub != null) Text(sub, color = c.textDim, style = T.meta)
        Spacer(Modifier.height(8.dp))
        Seg(options.map { it.second }, options.indexOfFirst { it.first == current }.coerceAtLeast(0), { ArcvApp.of(ctx).put(key, options[it].first) }, Modifier.fillMaxWidth())
    }
}

@Composable
private fun StatusLine(title: String, ok: Boolean, detail: String, action: String? = null, onAction: () -> Unit = {}) {
    val c = Arcv.colors
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Ico(if (ok) ArcvIcons.CheckCircle else ArcvIcons.Alert, if (ok) c.success else c.warning, 22.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) { Text(title, color = c.text, style = T.body); Text(detail, color = c.textDim, style = T.meta) }
        if (action != null) Btn(action, onAction)
    }
}

@Composable
private fun TextRow(label: String, value: String) {
    val c = Arcv.colors
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) { Text(label, color = c.textDim, style = T.body, modifier = Modifier.width(120.dp)); Text(value, color = c.text, style = T.body, modifier = Modifier.weight(1f)) }
}

@Composable
fun SettingsScreen(vm: BrowserViewModel, modifier: Modifier) {
    val c = Arcv.colors
    val s = vm.settings
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) { tick++; vm.refreshAccess() } }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    ScreenScaffold("Settings", { vm.pop() }, modifier) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 32.dp)) {
            SettingCard("General") {
                ChoiceRow("Open at launch", null, K.START, listOf("LAST" to "Last folder", "INTERNAL" to "Internal", "DOWNLOADS" to "Downloads"), s.start.name)
                ChoiceRow("File sizes", "KiB uses 1024, kB uses 1000", K.DECIMAL, listOf("false" to "Binary (MiB)", "true" to "Decimal (MB)"), s.decimalUnits.toString())
                SwitchRow("Confirm before moving to Trash", "Permanent deletes always ask", K.CONFIRM, s.confirmDelete)
            }
            SettingCard("Appearance & motion") {
                ChoiceRow("Theme", null, K.THEME, listOf("DARK" to "Dark", "LIGHT" to "Light", "SYSTEM" to "System"), s.theme.name)
                ChoiceRow("Animations", "Reduced and Off also remove sliding transitions", K.MOTION, listOf("FULL" to "Full", "REDUCED" to "Reduced", "OFF" to "Off"), s.motion.name)
                SwitchRow("Haptic feedback", "On long-press", K.HAPTICS, s.haptics)
                ChoiceRow("Default view", null, K.VIEW, listOf("DETAILED" to "Detailed", "COMPACT" to "Compact", "GRID" to "Grid"), s.viewMode.name)
                ChoiceRow("Grid icon size", null, K.GRID, listOf("0" to "Small", "1" to "Medium", "2" to "Large"), s.gridSize.toString())
                SwitchRow("Thumbnails", "Images, videos and APK icons", K.THUMBS, s.thumbnails)
            }
            SettingCard("Files") {
                SwitchRow("Show hidden files", null, K.HIDDEN, s.showHidden)
                SwitchRow("Show file extensions", null, K.EXT, s.showExtensions)
                SwitchRow("Show item counts in folders", null, K.COUNTS, s.showCounts)
                SwitchRow("Folders first", null, K.FOLDERS_FIRST, s.foldersFirst)
                ChoiceRow("Sort by", null, K.SORT_KEY, listOf("NAME" to "Name", "SIZE" to "Size", "DATE" to "Date", "KIND" to "Type"), s.sortKey.name)
                SwitchRow("Sort ascending", null, K.SORT_ASC, s.sortAsc)
                SwitchRow("Use Trash", "Off deletes immediately (after confirmation)", K.TRASH, s.useTrash)
                ChoiceRow("Empty Trash after", "Checked each time ARCV starts", K.TRASH_DAYS, listOf("7" to "7 d", "14" to "14 d", "30" to "30 d", "90" to "90 d", "0" to "Never"), s.trashDays.toString())
            }
            SettingCard("Archives") {
                ChoiceRow("Default level", null, K.DEF_LEVEL, Level.values().map { it.name to it.label }, s.defLevel)
                Column(Modifier.padding(vertical = 8.dp)) {
                    Text("Default format", color = c.text, style = T.body)
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (f in Formats.creatable) Chip(f.label, s.defFormat == f.name, { ArcvApp.of(ctx).put(K.DEF_FORMAT, f.name) }) }
                }
                SwitchRow("Keep folder structure", "Used by the Compress dialog", K.KEEP, s.keepStructure)
                SwitchRow("Zip-bomb protection", "Stops entries that expand more than 2000× (≥ 256 MiB)", K.BOMB, s.bombProtection)
                Text("Extraction always blocks paths that escape the destination (Zip-Slip) and never creates symlinks.", color = c.textDim, style = T.meta, modifier = Modifier.padding(bottom = 10.dp))
            }
            SettingCard("Operations") {
                ChoiceRow("Run at the same time", "Extra operations wait in the queue", K.PARALLEL, listOf("1" to "1", "2" to "2", "3" to "3"), s.parallel.toString())
                SwitchRow("Completion notifications", "For operations longer than a few seconds", K.NOTIFY, s.notify)
                SwitchRow("Verify copies with a checksum", "Slower, but proves every copy is bit-identical", K.VERIFY, s.verifyCopies)
            }
            SettingCard("Viewer & editor") {
                SwitchRow("Word wrap", null, K.WRAP, s.wrap)
                SwitchRow("Line numbers", "Shown when word wrap is off", K.LINES, s.lineNumbers)
                ChoiceRow("Font size", null, K.FONT, listOf("12" to "12", "14" to "14", "16" to "16", "18" to "18"), s.fontSize.toString())
            }
            val tickRead = tick
            SettingCard("Access & Android integration") {
                StatusLine("All files access", Access.has(ctx), if (Access.has(ctx)) "Granted" else "Needed to browse and extract anywhere", if (Access.has(ctx)) null else "Grant") { ctx.startActivity(Access.settingsIntent(ctx)) }
                val notif = NotificationManagerCompat.from(ctx).areNotificationsEnabled()
                StatusLine("Notifications", notif, if (notif) "Allowed" else "Off — progress is still visible inside the app", if (notif) null else "Open") { ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)) }
                val prov = try { ctx.packageManager.resolveContentProvider("${ctx.packageName}.documents", 0) != null } catch (e: Exception) { false }
                StatusLine("Document picker source", prov, if (prov) "ARCV appears in the system file picker" else "Provider not registered")
                val handles = try { ctx.packageManager.queryIntentActivities(Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("content://x/a.zip"), "application/zip"), 0).any { it.activityInfo.packageName == ctx.packageName } } catch (e: Exception) { false }
                StatusLine("Open archives from other apps", handles, if (handles) "ARCV can open ZIP, 7z, TAR … sent by other apps" else "Not registered")
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) { Btn("App info", { ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))) }, icon = ArcvIcons.Info) }
                Text("Shizuku / root access: not implemented.", color = c.textDim, style = T.meta, modifier = Modifier.padding(bottom = 10.dp))
                if (tickRead < 0) Spacer(Modifier.height(0.dp))
            }
            SettingCard("About") {
                TextRow("Version", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                TextRow("Build", if (BuildConfig.DEBUG) "Debug" else "Release")
                TextRow("License", "MIT")
                TextRow("Engines", "zip4j · Apache Commons Compress · XZ for Java")
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) { Btn("Open repository", { try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(BuildConfig.REPO_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { vm.toast("No browser available") } }, icon = ArcvIcons.Open) }
                Text("ARCV is offline-first: no ads, no analytics, no network permission.", color = c.textDim, style = T.meta, modifier = Modifier.padding(bottom = 10.dp))
            }
        }
    }
}
