package app.arcv.files.ui.browser

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.arcv.files.ArcvApp
import app.arcv.files.R
import app.arcv.files.core.FileKind
import app.arcv.files.core.Fmt
import app.arcv.files.core.Names
import app.arcv.files.data.K
import app.arcv.files.data.TagDefs
import app.arcv.files.data.ViewMode
import app.arcv.files.fs.Access
import app.arcv.files.fs.SortKey
import app.arcv.files.fs.Volumes
import app.arcv.files.integration.Shares
import app.arcv.files.ops.OpStatus
import app.arcv.files.ops.Operation
import app.arcv.files.ui.icons.ArcvIcons
import app.arcv.files.ui.kit.ArcvMenu
import app.arcv.files.ui.kit.Btn
import app.arcv.files.ui.kit.BtnKind
import app.arcv.files.ui.kit.Card
import app.arcv.files.ui.kit.EmptyState
import app.arcv.files.ui.kit.Field
import app.arcv.files.ui.kit.Ico
import app.arcv.files.ui.kit.pressable
import app.arcv.files.ui.kit.IconBtn
import app.arcv.files.ui.kit.ItemGlyph
import app.arcv.files.ui.kit.MenuEntry
import app.arcv.files.ui.kit.ProgressBar
import app.arcv.files.ui.kit.SectionLabel
import app.arcv.files.ui.kit.Skeleton
import app.arcv.files.ui.kit.TagDots
import app.arcv.files.ui.kit.ToastHost
import app.arcv.files.ui.kit.folderRole
import app.arcv.files.ui.kit.rememberHaptic
import app.arcv.files.ui.theme.Arcv
import app.arcv.files.ui.theme.T
import app.arcv.files.ui.theme.TagColors
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun Modifier.itemGestures(onTap: () -> Unit, onLong: (Offset) -> Unit): Modifier = composed {
    val tap by rememberUpdatedState(onTap)
    val long by rememberUpdatedState(onLong)
    // A plain holder, not state: the position is only needed at a long press, so scrolling costs nothing.
    val place = remember { arrayOfNulls<LayoutCoordinates>(1) }
    var pressed by remember { mutableStateOf(false) }
    // The short delay keeps rows from flashing when a touch turns into a scroll.
    val shade = animateFloatAsState(if (pressed) 1f else 0f, if (pressed) tween(90, delayMillis = 40) else tween(220), label = "rowpress")
    val tint = Arcv.colors.text
    this.onPlaced { place[0] = it }
        .drawBehind { if (shade.value > 0.01f) drawRect(tint.copy(alpha = 0.09f * shade.value)) }
        .pointerInput(Unit) {
            fun at(p: Offset): Offset = (place[0]?.takeIf { it.isAttached }?.positionInRoot() ?: Offset.Zero) + p
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                if (down.type == PointerType.Mouse && currentEvent.buttons.isSecondaryPressed) {
                    down.consume()
                    long(at(down.position))
                    waitForUpOrCancellation()
                    return@awaitEachGesture
                }
                pressed = true
                try {
                    val up = withTimeout(viewConfiguration.longPressTimeoutMillis) { waitForUpOrCancellation() }
                    if (up != null) { up.consume(); tap() }
                } catch (e: PointerEventTimeoutCancellationException) {
                    long(at(down.position))
                    waitForUpOrCancellation()?.consume()
                } finally {
                    pressed = false
                }
            }
        }
}

private data class Page(val listing: Listing, val mode: ViewMode)

@Composable
fun AppRoot(vm: BrowserViewModel) {
    val c = Arcv.colors; val m = Arcv.motion
    BackHandler(enabled = vm.canBack) { vm.handleBack() }
    Box(Modifier.fillMaxSize().background(c.bg)) {
        BrowserHost(vm)
        AnimatedContent(
            targetState = vm.screen,
            transitionSpec = {
                if (targetState != Screen.Browser) (slideInHorizontally(m.tw(300)) { if (m.slides) it / 5 else 0 } + fadeIn(m.tw(220))) togetherWith fadeOut(m.tw(200))
                else fadeIn(m.tw(200)) togetherWith (slideOutHorizontally(m.tw(260)) { if (m.slides) it / 3 else 0 } + fadeOut(m.tw(200)))
            },
            label = "screen",
        ) { s ->
            val shield = Modifier.fillMaxSize().background(c.bg).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
            when (s) {
                Screen.Browser -> Spacer(Modifier.fillMaxSize())
                is Screen.Editor -> EditorScreen(vm, s.path, shield)
                is Screen.Viewer -> ViewerScreen(vm, s.path, shield)
                Screen.Settings -> SettingsScreen(vm, shield)
                Screen.Analyzer -> AnalyzerScreen(vm, shield)
                Screen.Duplicates -> DuplicatesScreen(vm, shield)
            }
        }
        ModalHost(vm)
        vm.menu?.let { ms -> ArcvMenu(ms.anchor, ms.entries) { vm.menu = null } }
        val busy = vm.busy
        if (busy != null) BusyOverlay(busy) { vm.cancelOpen() }
        ConflictHost(vm)
        ToastHost(vm.toast, { t -> if (vm.toast?.id == t.id) vm.toast = null }, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 76.dp))
    }
}

@Composable
private fun BusyOverlay(text: String, onCancel: () -> Unit) {
    val c = Arcv.colors
    Box(Modifier.fillMaxSize().background(c.scrim).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }, contentAlignment = Alignment.Center) {
        Column(Modifier.padding(24.dp).widthIn(max = 380.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c.surface).border(1.dp, c.border, RoundedCornerShape(22.dp)).padding(20.dp)) {
            Text(text, color = c.text, style = T.name)
            Spacer(Modifier.height(14.dp))
            ProgressBar(null, Modifier.fillMaxWidth())
            Spacer(Modifier.height(14.dp))
            Btn("Cancel", onCancel, Modifier.align(Alignment.End))
        }
    }
}

@Composable
private fun BrowserHost(vm: BrowserViewModel) {
    val c = Arcv.colors
    val cfg = LocalConfiguration.current
    val wide = cfg.screenWidthDp >= 720
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    BackHandler(enabled = drawer.isOpen) { scope.launch { drawer.close() } }
    if (!vm.ready) { Box(Modifier.fillMaxSize().background(c.bg)); return }
    if (!vm.hasAccess) { PermissionGate(vm); return }
    val insets = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
    if (wide) {
        Row(insets) {
            Sidebar(vm, Modifier.width(264.dp).fillMaxHeight()) { }
            Box(Modifier.width(1.dp).fillMaxHeight().background(c.border.copy(alpha = 0.6f)))
            BrowserPane(vm, Modifier.weight(1f).fillMaxHeight(), null)
            if (cfg.screenWidthDp >= 1000) { Box(Modifier.width(1.dp).fillMaxHeight().background(c.border.copy(alpha = 0.6f))); Inspector(vm, Modifier.width(300.dp).fillMaxHeight()) }
        }
    } else {
        ModalNavigationDrawer(
            drawerState = drawer,
            drawerContent = {
                ModalDrawerSheet(modifier = Modifier.width(300.dp), drawerShape = RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp), drawerContainerColor = c.surface, drawerContentColor = c.text) {
                    Sidebar(vm, Modifier.fillMaxSize()) { scope.launch { drawer.close() } }
                }
            },
            scrimColor = c.scrim,
            content = { Box(insets) { BrowserPane(vm, Modifier.fillMaxSize()) { scope.launch { drawer.open() } } } },
        )
    }
}

@Composable
private fun PermissionGate(vm: BrowserViewModel) {
    val c = Arcv.colors
    val ctx = LocalContext.current
    val legacy = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { vm.refreshAccess() }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(28.dp).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(Modifier.size(84.dp).clip(CircleShape).background(c.selection), contentAlignment = Alignment.Center) { Ico(ArcvIcons.Shield, c.accent, 40.dp) }
        Spacer(Modifier.height(22.dp))
        Text("Allow access to your files", color = c.text, style = T.title.copy(fontSize = 22.sp), textAlign = TextAlign.Center)
        Spacer(Modifier.height(10.dp))
        Text("ARCV is a file manager, so it needs access to all files on your device to browse, extract and compress archives anywhere.", color = c.textDim, style = T.body, textAlign = TextAlign.Center)
        Spacer(Modifier.height(18.dp))
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (l in listOf("Works fully offline — no analytics, no ads, no accounts", "Your files never leave the device", "You can revoke access any time in system settings")) {
                    Row(verticalAlignment = Alignment.Top) { Ico(ArcvIcons.Check, c.success, 18.dp, Modifier.padding(top = 2.dp)); Spacer(Modifier.width(10.dp)); Text(l, color = c.text, style = T.body) }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
        Btn(if (Build.VERSION.SDK_INT >= 30) "Open settings" else "Allow access", {
            if (Build.VERSION.SDK_INT >= 30) { try { ctx.startActivity(Access.settingsIntent(ctx)) } catch (e: Exception) { ctx.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) } }
            else legacy.launch(arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE))
        }, Modifier.fillMaxWidth(), BtnKind.Primary)
        if (Build.VERSION.SDK_INT >= 30) { Spacer(Modifier.height(10.dp)); Text("Turn on “Allow access to manage all files”, then come back.", color = c.textDim, style = T.meta, textAlign = TextAlign.Center) }
    }
}

// ------------------------------------------------------------------------------------------------ sidebar
private class SideDisk(val space: Map<String, Pair<Long, Long>> = emptyMap(), val folders: List<Pair<String, File>> = emptyList(), val favorites: List<String> = emptyList())

@Composable
private fun SideRow(label: String, selected: Boolean, onClick: () -> Unit, icon: ImageVector? = null, dot: Color? = null, sub: String? = null, frac: Float? = null, tint: Color? = null) {
    val c = Arcv.colors; val m = Arcv.motion
    val bg by animateColorAsState(if (selected) c.selection else Color.Transparent, m.tw(140), label = "sidebg")
    Column(Modifier.padding(horizontal = 10.dp, vertical = 1.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(bg).pressable(true, onClick).padding(horizontal = 12.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) Ico(icon, tint ?: if (selected) c.accent else c.textDim, 21.dp)
            if (dot != null) Box(Modifier.padding(horizontal = 6.dp).size(10.dp).clip(CircleShape).background(dot))
            Spacer(Modifier.width(14.dp))
            Text(label, color = if (selected) c.text else c.text.copy(alpha = 0.92f), style = T.body.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (frac != null) { Spacer(Modifier.height(8.dp)); ProgressBar(frac, Modifier.fillMaxWidth().padding(start = 35.dp), height = 4.dp) }
        if (sub != null) Text(sub, color = c.textDim, style = T.meta, modifier = Modifier.padding(start = 35.dp, top = 4.dp), maxLines = 1)
    }
}

@Composable
fun Sidebar(vm: BrowserViewModel, modifier: Modifier, onNavigate: () -> Unit) {
    val c = Arcv.colors
    val loc = vm.location
    fun dirSel(path: String) = loc is Location.Dir && loc.path == path
    // Free space and folder checks touch the disk, so they run off the main thread and refresh after each folder load.
    val favorites = vm.library.favorites.toList()
    val disk by produceState(SideDisk(), vm.volumes, favorites, vm.listing?.stamp) {
        val volumes = vm.volumes
        value = withContext(Dispatchers.IO) {
            SideDisk(volumes.associate { it.root.absolutePath to (it.free to it.total) }, Volumes.standardFolders(), favorites.filter { File(it).isDirectory })
        }
    }
    Column(modifier.background(c.surface).statusBarsPadding().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp)) {
        Row(Modifier.padding(start = 20.dp, top = 18.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_stat_arcv), null, tint = c.accent, modifier = Modifier.size(38.dp))
            Spacer(Modifier.width(8.dp))
            Text("ARCV", color = c.text, style = T.title.copy(fontSize = 20.sp, letterSpacing = 1.2.sp))
        }
        SectionLabel("Locations")
        for (v in vm.volumes) {
            val space = disk.space[v.root.absolutePath]
            val used = if (space != null && space.second > 0) 1f - space.first.toFloat() / space.second else 0f
            SideRow(v.label, loc is Location.Dir && loc.path.startsWith(v.root.absolutePath) && vm.volumes.none { o -> o !== v && o.root.absolutePath.length > v.root.absolutePath.length && loc.path.startsWith(o.root.absolutePath) },
                { vm.go(Location.Dir(v.root.absolutePath)); onNavigate() }, icon = if (v.primary) ArcvIcons.Storage else ArcvIcons.SdCard,
                sub = space?.let { "${Fmt.size(it.first, vm.settings.decimalUnits)} free of ${Fmt.size(it.second, vm.settings.decimalUnits)}" } ?: " ", frac = used)
        }
        SectionLabel("Favorites")
        for ((label, f) in disk.folders) {
            val icon = when (label) { "Downloads" -> ArcvIcons.Download; "Documents" -> ArcvIcons.Document; "Pictures", "Camera" -> ArcvIcons.Image; "Movies" -> ArcvIcons.Video; else -> ArcvIcons.Music }
            SideRow(label, dirSel(f.absolutePath), { vm.go(Location.Dir(f.absolutePath)); onNavigate() }, icon = icon)
        }
        for (p in disk.favorites) SideRow(File(p).name, dirSel(p), { vm.go(Location.Dir(p)); onNavigate() }, icon = ArcvIcons.StarFilled, tint = c.warning)
        SectionLabel("Tags")
        TagDefs.names.forEachIndexed { i, n -> SideRow(n, loc == Location.Tag(i), { vm.go(Location.Tag(i)); onNavigate() }, dot = TagColors[i]) }
        SectionLabel("Tools")
        SideRow("Trash", loc == Location.Trash, { vm.go(Location.Trash); onNavigate() }, icon = ArcvIcons.Trash)
        SideRow("Storage analyzer", false, { vm.push(Screen.Analyzer); onNavigate() }, icon = ArcvIcons.Pie)
        SideRow("Duplicate finder", false, { vm.push(Screen.Duplicates); onNavigate() }, icon = ArcvIcons.Duplicate)
        SideRow("Settings", false, { vm.push(Screen.Settings); onNavigate() }, icon = ArcvIcons.Sliders)
    }
}

// ------------------------------------------------------------------------------------------------ pane
@Composable
private fun BrowserPane(vm: BrowserViewModel, modifier: Modifier, onMenu: (() -> Unit)?) {
    val c = Arcv.colors
    Box(modifier.background(c.bg)) {
        Column(Modifier.fillMaxSize()) {
            Toolbar(vm, onMenu)
            PathBar(vm)
            LoadingLine(vm)
            AnimatedVisibility(vm.tabs.size > 1, enter = expandVertically(Arcv.motion.tw(200)) + fadeIn(), exit = shrinkVertically(Arcv.motion.tw(160)) + fadeOut()) { TabStrip(vm) }
            Box(Modifier.weight(1f).fillMaxWidth()) { ListingContent(vm) }
            BottomBar(vm)
        }
        OpsPill(vm, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 68.dp))
    }
}

/** Thin bar while a folder takes more than a moment to read, so a slow folder never looks frozen. */
@Composable
private fun LoadingLine(vm: BrowserViewModel) {
    val loading = vm.loading
    var show by remember { mutableStateOf(false) }
    LaunchedEffect(loading) { if (loading) { delay(140); show = true } else show = false }
    Box(Modifier.fillMaxWidth().height(2.dp)) { if (show) ProgressBar(null, Modifier.fillMaxWidth(), height = 2.dp) }
}

@Composable
private fun Toolbar(vm: BrowserViewModel, onMenu: (() -> Unit)?) {
    val c = Arcv.colors; val m = Arcv.motion
    val mode = when { vm.selectMode -> 1; vm.searchOpen -> 2; else -> 0 }
    Box(Modifier.fillMaxWidth().background(c.bg).statusBarsPadding().height(56.dp)) {
        AnimatedContent(targetState = mode, transitionSpec = { fadeIn(m.tw(160)) togetherWith fadeOut(m.tw(120)) }, label = "toolbar") { md ->
            when (md) {
                1 -> SelectionTop(vm)
                2 -> SearchTop(vm)
                else -> NormalTop(vm, onMenu)
            }
        }
    }
}

@Composable
private fun NormalTop(vm: BrowserViewModel, onMenu: (() -> Unit)?) {
    val c = Arcv.colors
    val s = vm.settings
    val loc = vm.location
    var sortPos by remember { mutableStateOf(Offset.Zero) }
    var morePos by remember { mutableStateOf(Offset.Zero) }
    Row(Modifier.fillMaxSize().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onMenu != null) IconBtn(ArcvIcons.Menu, "Open sidebar", onMenu)
        IconBtn(ArcvIcons.Back, "Back", { vm.back() }, enabled = vm.tab.back.isNotEmpty())
        if (onMenu == null) IconBtn(ArcvIcons.Forward, "Forward", { vm.forward() }, enabled = vm.tab.forward.isNotEmpty())
        Text(titleOf(vm, loc), color = c.text, style = T.title, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
        IconBtn(ArcvIcons.Search, "Search", { vm.searchOpen = true })
        IconBtn(when (s.viewMode) { ViewMode.DETAILED -> ArcvIcons.ViewDetailed; ViewMode.COMPACT -> ArcvIcons.ViewCompact; ViewMode.GRID -> ArcvIcons.ViewGrid }, "Change view", {
            val next = ViewMode.values()[(s.viewMode.ordinal + 1) % 3]
            vm.toast("View: " + next.name.lowercase().replaceFirstChar { it.uppercase() })
            app(vm).put(K.VIEW, next.name)
        })
        IconBtn(ArcvIcons.Sort, "Sort", { vm.menu = MenuState(sortPos, sortEntries(vm)) }, modifier = Modifier.onGloballyPositioned { sortPos = it.positionInRoot() + Offset(0f, it.size.height.toFloat()) })
        IconBtn(ArcvIcons.More, "More", { vm.menu = MenuState(morePos, moreEntries(vm)) }, modifier = Modifier.onGloballyPositioned { morePos = it.positionInRoot() + Offset(0f, it.size.height.toFloat()) })
    }
}

private fun app(vm: BrowserViewModel): ArcvApp = vm.getApplication()

private fun titleOf(vm: BrowserViewModel, loc: Location): String = when (loc) {
    is Location.Dir -> if (loc.path == Volumes.primaryRoot().absolutePath) "Internal storage" else File(loc.path).name.ifEmpty { "Storage" }
    is Location.Archive -> if (loc.inner.isEmpty()) File(loc.archive).name else loc.inner.substringAfterLast('/')
    Location.Trash -> "Trash"
    is Location.Tag -> TagDefs.names[loc.id]
    is Location.Search -> "Search"
}

private fun sortEntries(vm: BrowserViewModel): List<MenuEntry> {
    val s = vm.settings
    val a = app(vm)
    fun key(k: SortKey, label: String) = MenuEntry(label, if (s.sortKey == k) ArcvIcons.Check else null) { a.put(K.SORT_KEY, k.name) }
    return listOf(
        key(SortKey.NAME, "Name"), key(SortKey.SIZE, "Size"), key(SortKey.DATE, "Date modified"), key(SortKey.KIND, "Type"),
        MenuEntry(if (s.sortAsc) "Ascending" else "Descending", if (s.sortAsc) ArcvIcons.Up else ArcvIcons.Down, divider = true) { a.put(K.SORT_ASC, !s.sortAsc) },
        MenuEntry("Folders first", if (s.foldersFirst) ArcvIcons.Check else null) { a.put(K.FOLDERS_FIRST, !s.foldersFirst) },
    )
}

private fun moreEntries(vm: BrowserViewModel): List<MenuEntry> {
    val s = vm.settings
    val a = app(vm)
    val dir = vm.location is Location.Dir
    return listOf(
        MenuEntry("New folder", ArcvIcons.FolderPlus, enabled = dir) { vm.modal = Modal.NewFolder },
        MenuEntry("New file", ArcvIcons.FilePlus, enabled = dir) { vm.modal = Modal.NewFile },
        MenuEntry("New tab", ArcvIcons.Tabs) { vm.newTab() },
        MenuEntry("Select items", ArcvIcons.SelectAll, divider = true) { vm.beginSelect() },
        MenuEntry(if (s.showHidden) "Hide hidden files" else "Show hidden files", if (s.showHidden) ArcvIcons.EyeOff else ArcvIcons.Eye) { a.put(K.HIDDEN, !s.showHidden) },
        MenuEntry("Archive information", ArcvIcons.Info, enabled = vm.location is Location.Archive) { (vm.location as? Location.Archive)?.let { vm.modal = Modal.ArchiveInfo(it.archive) } },
        MenuEntry("Refresh", ArcvIcons.Refresh) { vm.refresh() },
        MenuEntry("Empty Trash", ArcvIcons.Trash, danger = true, enabled = vm.location == Location.Trash, divider = true) { vm.modal = Modal.EmptyTrash },
        MenuEntry("Settings", ArcvIcons.Sliders) { vm.push(Screen.Settings) },
    )
}

@Composable
private fun SelectionTop(vm: BrowserViewModel) {
    val c = Arcv.colors
    val items = vm.selectedItems()
    val total = items.filter { !it.isDir && it.size >= 0 }.sumOf { it.size }
    Row(Modifier.fillMaxSize().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBtn(ArcvIcons.Close, "Cancel selection", { vm.clearSelection() })
        Column(Modifier.weight(1f).padding(horizontal = 6.dp)) {
            Text("${vm.selection.size} selected", color = c.text, style = T.title)
            if (total > 0) Text(Fmt.size(total, vm.settings.decimalUnits), color = c.textDim, style = T.meta)
        }
        IconBtn(ArcvIcons.SelectAll, "Select all", { vm.selectAll() })
        IconBtn(ArcvIcons.Swap, "Invert selection", { vm.invertSelection() })
    }
}

@Composable
private fun SearchTop(vm: BrowserViewModel) {
    val c = Arcv.colors
    val kinds = listOf(FileKind.IMAGE, FileKind.VIDEO, FileKind.AUDIO, FileKind.ARCHIVE, FileKind.DOCUMENT)
    Row(Modifier.fillMaxSize().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBtn(ArcvIcons.Back, "Close search", { vm.closeSearch() })
        Field(vm.query, { vm.query = it }, Modifier.weight(1f), "Search here — use * and ? as wildcards", onDone = { vm.startSearch(vm.query) }, leading = ArcvIcons.Search, focus = true)
        Spacer(Modifier.width(4.dp))
        IconBtn(ArcvIcons.Check, "Search", { vm.startSearch(vm.query) })
    }
}

@Composable
private fun PathBar(vm: BrowserViewModel) {
    val c = Arcv.colors
    val loc = vm.location
    val segs = remember(loc, vm.volumes) { segmentsOf(vm, loc) }
    val ls = rememberLazyListState()
    LaunchedEffect(segs.size, loc) { if (segs.isNotEmpty()) ls.animateScrollToItem(segs.lastIndex) }
    if (vm.searchOpen && loc is Location.Search) { SearchStatus(vm); return }
    LazyRow(Modifier.fillMaxWidth().height(40.dp), state = ls, contentPadding = PaddingValues(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        itemsIndexed(segs) { i, sgm ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (i > 0) Ico(ArcvIcons.Forward, c.disabled, 14.dp)
                val last = i == segs.lastIndex
                Box(Modifier.clip(RoundedCornerShape(8.dp)).pressable(sgm.second != null) { sgm.second?.invoke() }.padding(horizontal = 8.dp, vertical = 6.dp)) {
                    Text(sgm.first, color = if (last) c.text else c.textDim, style = T.body.copy(fontWeight = if (last) FontWeight.SemiBold else FontWeight.Normal), maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun SearchStatus(vm: BrowserViewModel) {
    val c = Arcv.colors
    Row(Modifier.fillMaxWidth().height(40.dp).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(if (vm.searching) "Searching… ${vm.searchScanned} items checked" else "Found ${vm.listing?.items?.size ?: 0} results · ${vm.searchScanned} items checked", color = c.textDim, style = T.meta, modifier = Modifier.weight(1f))
        if (vm.searching) Box(Modifier.width(80.dp)) { ProgressBar(null, Modifier.fillMaxWidth(), height = 3.dp) }
    }
}

private fun segmentsOf(vm: BrowserViewModel, loc: Location): List<Pair<String, (() -> Unit)?>> = when (loc) {
    is Location.Dir -> {
        val vol = vm.volumes.filter { loc.path.startsWith(it.root.absolutePath) }.maxByOrNull { it.root.absolutePath.length }
        val out = ArrayList<Pair<String, (() -> Unit)?>>()
        if (vol != null) {
            out.add(vol.label to { vm.go(Location.Dir(vol.root.absolutePath)) })
            var cur = vol.root
            for (part in loc.path.removePrefix(vol.root.absolutePath).split('/').filter { it.isNotEmpty() }) { cur = File(cur, part); val p = cur.absolutePath; out.add(part to { vm.go(Location.Dir(p)) }) }
        } else out.add(loc.path to null)
        out
    }
    is Location.Archive -> {
        val out = ArrayList<Pair<String, (() -> Unit)?>>()
        out.add(File(loc.archive).name to { vm.go(Location.Archive(loc.archive, "")) })
        var acc = ""
        for (part in loc.inner.split('/').filter { it.isNotEmpty() }) { acc = if (acc.isEmpty()) part else "$acc/$part"; val p = acc; out.add(part to { vm.go(Location.Archive(loc.archive, p)) }) }
        out
    }
    Location.Trash -> listOf("Trash" to null)
    is Location.Tag -> listOf("Tag" to null, TagDefs.names[loc.id] to null)
    is Location.Search -> listOf("Results for “${loc.query}”" to null)
}

@Composable
private fun TabStrip(vm: BrowserViewModel) {
    val c = Arcv.colors; val m = Arcv.motion
    LazyRow(Modifier.fillMaxWidth().height(44.dp), contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        itemsIndexed(vm.tabs, key = { _, t -> t.id }) { i, t ->
            val on = i == vm.activeTab
            val bg by animateColorAsState(if (on) c.surface else Color.Transparent, m.tw(150), label = "tab")
            Row(Modifier.animateItem().clip(RoundedCornerShape(10.dp)).background(bg).border(1.dp, if (on) c.border else Color.Transparent, RoundedCornerShape(10.dp)).pressable(true) { vm.switchTab(i) }.padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(titleOf(vm, t.location), color = if (on) c.text else c.textDim, style = T.body, maxLines = 1, modifier = Modifier.widthIn(max = 150.dp))
                IconBtn(ArcvIcons.Close, "Close tab", { vm.closeTab(i) }, size = 32.dp, tint = c.textDim)
            }
        }
    }
}

// ------------------------------------------------------------------------------------------------ listing
@Composable
private fun ListingContent(vm: BrowserViewModel) {
    val m = Arcv.motion
    val l = vm.listing
    val mode = vm.settings.viewMode
    if (l == null) { Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { repeat(9) { Skeleton(Modifier.fillMaxWidth().height(52.dp)) } }; return }
    AnimatedContent(
        targetState = Page(l, mode),
        contentKey = { Pair(it.listing.location, it.mode) },
        transitionSpec = {
            val same = initialState.listing.location == targetState.listing.location
            val d = targetState.listing.dir
            if (same || !m.slides) fadeIn(m.tw(180)) togetherWith fadeOut(m.tw(120))
            else {
                // The old list leaves quickly and the new one settles a moment later,
                // which also hides the one heavy frame where the new rows are first composed.
                val side = if (d >= 0) 1 else -1
                (slideInHorizontally(m.tw(300)) { side * it / 9 } + fadeIn(m.tw(220, delay = 40))) togetherWith
                    (slideOutHorizontally(m.tw(220)) { -side * it / 14 } + fadeOut(m.tw(90)))
            }
        },
        label = "listing",
    ) { page -> ListBody(vm, page.listing, page.mode) }
}

@Composable
private fun ListBody(vm: BrowserViewModel, l: Listing, mode: ViewMode) {
    val loc = l.location
    if (l.items.isEmpty()) {
        when {
            l.error != null -> EmptyState(ArcvIcons.Alert, "Can't open this folder", l.error, action = "Try again", onAction = { vm.refresh() })
            loc is Location.Search -> if (!vm.searching) EmptyState(ArcvIcons.Search, "No results", "Nothing matches “${loc.query}” here. Wildcards: * and ?")
            loc == Location.Trash -> EmptyState(ArcvIcons.Trash, "Trash is empty", "Items you delete are kept here for ${vm.settings.trashDays} days.")
            loc is Location.Tag -> EmptyState(ArcvIcons.Tag, "No files with this tag", "Long-press a file and choose Tags… to add one.")
            else -> EmptyState(ArcvIcons.Folder, "This folder is empty", "Create a folder or paste items here.")
        }
        return
    }
    val key = loc.toString()
    val saved = vm.scrollMemory[key]
    val selecting = vm.selectMode
    val sel = vm.selection
    val s = vm.settings
    val bottom = PaddingValues(top = 4.dp, bottom = 120.dp)
    if (mode == ViewMode.GRID) {
        val min = when (s.gridSize) { 0 -> 84.dp; 2 -> 128.dp; else -> 104.dp }
        val gs = rememberLazyGridState(saved?.get(0) ?: 0, saved?.get(1) ?: 0)
        DisposableEffect(key) { onDispose { vm.scrollMemory[key] = intArrayOf(gs.firstVisibleItemIndex, gs.firstVisibleItemScrollOffset) } }
        LazyVerticalGrid(GridCells.Adaptive(min), Modifier.fillMaxSize(), gs, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
            items(l.items, key = { it.id }, contentType = { 1 }) { item -> GridCell(vm, item, sel.contains(item.id), selecting, Modifier.animateItem()) }
            item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(110.dp)) }
        }
    } else {
        val ls = rememberLazyListState(saved?.get(0) ?: 0, saved?.get(1) ?: 0)
        DisposableEffect(key) { onDispose { vm.scrollMemory[key] = intArrayOf(ls.firstVisibleItemIndex, ls.firstVisibleItemScrollOffset) } }
        LazyColumn(Modifier.fillMaxSize(), ls, contentPadding = bottom) {
            if (l.error != null) item { Text(l.error, color = Arcv.colors.warning, style = T.meta, modifier = Modifier.padding(16.dp, 4.dp)) }
            items(l.items, key = { it.id }, contentType = { 0 }) { item -> FileRow(vm, item, sel.contains(item.id), selecting, mode == ViewMode.COMPACT, Modifier.animateItem()) }
        }
    }
}

private fun displayName(vm: BrowserViewModel, item: Item): String = if (!vm.settings.showExtensions && !item.isDir && item.trash == null) Names.splitExt(item.name).first.ifEmpty { item.name } else item.name

private fun metaOf(vm: BrowserViewModel, item: Item, count: Int?): String {
    val dec = vm.settings.decimalUnits
    val parts = ArrayList<String>()
    if (item.isDir) {
        if (item.trash == null && count != null && count >= 0 && vm.location is Location.Dir) parts.add(Fmt.plural(count, "item", "items"))
    } else if (item.size >= 0) parts.add(Fmt.size(item.size, dec))
    if (item.modified > 0) parts.add(Fmt.dateShort(item.modified))
    item.note?.let { parts.add(it) }
    if (vm.location is Location.Search) item.file?.absoluteFile?.parent?.let { parts.add(it) }
    return parts.joinToString(" · ")
}

@Composable
private fun SelectBadge(selected: Boolean, visible: Boolean, modifier: Modifier = Modifier) {
    val c = Arcv.colors; val m = Arcv.motion
    AnimatedVisibility(visible, modifier, enter = scaleIn(m.sp(), initialScale = 0.4f) + fadeIn(m.tw(120)), exit = scaleOut(m.tw(120), targetScale = 0.4f) + fadeOut(m.tw(100))) {
        Box(Modifier.size(22.dp).clip(CircleShape).background(if (selected) c.accent else c.bg.copy(alpha = 0.85f)).border(1.5.dp, if (selected) c.accent else c.textDim, CircleShape), contentAlignment = Alignment.Center) {
            if (selected) Ico(ArcvIcons.Check, c.onAccent, 15.dp)
        }
    }
}

@Composable
private fun FileRow(vm: BrowserViewModel, item: Item, selected: Boolean, selecting: Boolean, compact: Boolean, modifier: Modifier) {
    val c = Arcv.colors; val m = Arcv.motion
    val haptic = rememberHaptic()
    val bg by animateColorAsState(if (selected) c.selection else Color.Transparent, m.tw(140), label = "rowbg")
    val glyph = if (compact) 32.dp else 44.dp
    // Counts arrive in batches; only a row whose own number changed redraws.
    val count by remember(item.id) { derivedStateOf { vm.counts[item.id] } }
    Row(
        modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 1.dp).clip(RoundedCornerShape(12.dp)).background(bg)
            .itemGestures({ vm.tap(item) }, { a -> haptic(); vm.showMenu(item, a) })
            .padding(horizontal = 8.dp, vertical = if (compact) 6.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(glyph)) {
            ItemGlyph(item.file, item.kind, item.ext, folderRole(item.name), glyph, vm.settings.thumbnails, modified = item.modified)
            SelectBadge(selected, selecting, Modifier.align(Alignment.BottomEnd).offset(4.dp, 4.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(displayName(vm, item), color = c.text, style = T.name, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                TagDots(vm.library.tagsOf(item.id), Modifier.padding(start = 8.dp))
                if (item.encrypted) Ico(ArcvIcons.Lock, c.warning, 14.dp, Modifier.padding(start = 6.dp))
            }
            if (!compact) { val meta = metaOf(vm, item, count); if (meta.isNotEmpty()) Text(meta, color = c.textDim, style = T.meta, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        if (compact) Text(if (item.isDir) "" else Fmt.size(item.size, vm.settings.decimalUnits), color = c.textDim, style = T.meta)
    }
}

@Composable
private fun GridCell(vm: BrowserViewModel, item: Item, selected: Boolean, selecting: Boolean, modifier: Modifier) {
    val c = Arcv.colors; val m = Arcv.motion
    val haptic = rememberHaptic()
    val bg by animateColorAsState(if (selected) c.selection else Color.Transparent, m.tw(140), label = "cellbg")
    val glyph = when (vm.settings.gridSize) { 0 -> 52.dp; 2 -> 88.dp; else -> 68.dp }
    val count by remember(item.id) { derivedStateOf { vm.counts[item.id] } }
    Column(
        modifier.padding(4.dp).clip(RoundedCornerShape(14.dp)).background(bg).itemGestures({ vm.tap(item) }, { a -> haptic(); vm.showMenu(item, a) }).padding(horizontal = 4.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box { ItemGlyph(item.file, item.kind, item.ext, folderRole(item.name), glyph, vm.settings.thumbnails, modified = item.modified); SelectBadge(selected, selecting, Modifier.align(Alignment.TopEnd)) }
        Spacer(Modifier.height(6.dp))
        Text(displayName(vm, item), color = c.text, style = T.meta.copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium), maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        val sub = if (item.isDir) count?.takeIf { it >= 0 && vm.location is Location.Dir }?.let { Fmt.plural(it, "item", "items") } else if (item.size >= 0) Fmt.size(item.size, vm.settings.decimalUnits) else null
        if (sub != null) Text(sub, color = if (item.isDir) c.accent else c.textDim, style = T.meta.copy(fontSize = 11.sp), maxLines = 1)
        TagDots(vm.library.tagsOf(item.id), Modifier.padding(top = 3.dp))
    }
}

// ------------------------------------------------------------------------------------------------ bottom bars
@Composable
private fun BottomBar(vm: BrowserViewModel) {
    val c = Arcv.colors; val m = Arcv.motion
    val state = when { vm.selectMode -> 2; vm.clip != null && vm.location is Location.Dir -> 1; else -> 0 }
    Box(Modifier.fillMaxWidth().background(c.surface).border(1.dp, c.border.copy(alpha = 0.5f)).navigationBarsPadding()) {
        AnimatedContent(targetState = state, transitionSpec = { (slideInVertically(m.tw(220)) { it / 2 } + fadeIn(m.tw(180))) togetherWith fadeOut(m.tw(120)) }, label = "bottom") { st ->
            when (st) {
                2 -> SelectionBar(vm)
                1 -> PasteBar(vm)
                else -> StatusBar(vm)
            }
        }
    }
}

@Composable
private fun StatusBar(vm: BrowserViewModel) {
    val c = Arcv.colors
    val l = vm.listing
    val loc = vm.location
    val n = l?.items?.size ?: 0
    val dec = vm.settings.decimalUnits
    val session = if (loc is Location.Archive) vm.sessionOf(loc.archive) else null
    // Asking for free space, or adding up a big archive, would stall a frame, so it happens off the main thread.
    val extra by produceState("", loc, l?.stamp, dec) {
        value = withContext(Dispatchers.IO) {
            when (loc) {
                is Location.Dir -> try { Fmt.size(File(loc.path).usableSpace, dec) + " available" } catch (e: Exception) { "" }
                is Location.Archive -> session?.let { a -> "${a.format.label} · ${Fmt.size(a.entries.filter { !it.isDir && it.size >= 0 }.sumOf { it.size }, dec)} unpacked" } ?: ""
                else -> ""
            }
        }
    }
    Box(Modifier.fillMaxWidth().height(40.dp), contentAlignment = Alignment.Center) {
        Text(listOf(Fmt.plural(n, "item", "items"), extra).filter { it.isNotEmpty() }.joinToString(" · "), color = c.textDim, style = T.meta, maxLines = 1)
    }
}

@Composable
private fun PasteBar(vm: BrowserViewModel) {
    val c = Arcv.colors
    val clip = vm.clip ?: return
    Row(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Ico(if (clip.move) ArcvIcons.Cut else ArcvIcons.Copy, c.accent, 22.dp)
        Spacer(Modifier.width(10.dp))
        Text("${Fmt.plural(clip.paths.size, "item", "items")} · ${if (clip.move) "Move" else "Copy"}", color = c.text, style = T.body, modifier = Modifier.weight(1f))
        Btn("Paste here", { vm.paste() }, kind = BtnKind.Primary, icon = ArcvIcons.Paste)
        IconBtn(ArcvIcons.Close, "Cancel", { vm.cancelClip() })
    }
}

@Composable
private fun BarAction(icon: ImageVector, label: String, onClick: () -> Unit, enabled: Boolean = true, tint: Color = Arcv.colors.text, modifier: Modifier = Modifier) {
    val c = Arcv.colors
    Column(modifier.heightIn(min = 56.dp).clip(RoundedCornerShape(12.dp)).pressable(enabled, onClick).padding(horizontal = 4.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Ico(icon, if (enabled) tint else c.disabled, 22.dp)
        Text(label, color = if (enabled) c.textDim else c.disabled, style = T.meta.copy(fontSize = 11.sp), maxLines = 1)
    }
}

@Composable
private fun SelectionBar(vm: BrowserViewModel) {
    val loc = vm.location
    val items = vm.selectedItems()
    val has = items.isNotEmpty()
    var morePos by remember { mutableStateOf(Offset.Zero) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        when (loc) {
            is Location.Archive -> {
                BarAction(ArcvIcons.Extract, "Extract", { vm.modal = Modal.ExtractEntries(loc.archive, items) }, has, modifier = Modifier.weight(1f))
                BarAction(ArcvIcons.SelectAll, "All", { vm.selectAll() }, modifier = Modifier.weight(1f))
            }
            Location.Trash -> {
                BarAction(ArcvIcons.Restore, "Restore", { vm.restore(items) }, has, modifier = Modifier.weight(1f))
                BarAction(ArcvIcons.Trash, "Delete", { vm.purge(items) }, has, Arcv.colors.error, Modifier.weight(1f))
                BarAction(ArcvIcons.SelectAll, "All", { vm.selectAll() }, modifier = Modifier.weight(1f))
            }
            else -> {
                BarAction(ArcvIcons.Copy, "Copy", { vm.copySel(false) }, has, modifier = Modifier.weight(1f))
                BarAction(ArcvIcons.Cut, "Cut", { vm.copySel(true) }, has, modifier = Modifier.weight(1f))
                BarAction(ArcvIcons.Compress, "Compress", { vm.modal = Modal.Compress(items.mapNotNull { it.file }) }, has, modifier = Modifier.weight(1f))
                BarAction(ArcvIcons.Share, "Share", { val f = items.mapNotNull { it.file }; if (f.any { it.isDirectory }) vm.toast("Folders can't be shared directly — compress them first") else if (!Shares.share(app(vm), f)) vm.toast("Nothing to share") }, has, modifier = Modifier.weight(1f))
                BarAction(ArcvIcons.Trash, "Delete", { vm.requestDelete(items) }, has, Arcv.colors.error, Modifier.weight(1f))
                BarAction(ArcvIcons.More, "More", {
                    vm.menu = MenuState(morePos, listOf(
                        MenuEntry("Tags…", ArcvIcons.Tag, enabled = has) { vm.modal = Modal.Tags(items) },
                        MenuEntry(if (items.size > 1) "Batch rename" else "Rename", ArcvIcons.Edit, enabled = has) { vm.modal = if (items.size > 1) Modal.BatchRename(items) else Modal.Rename(items[0]) },
                        MenuEntry("Properties", ArcvIcons.Info, enabled = has) { vm.modal = Modal.Properties(items) },
                    ))
                }, modifier = Modifier.weight(1f).onGloballyPositioned { morePos = it.positionInRoot() - Offset(120f, 320f) })
            }
        }
    }
}

// ------------------------------------------------------------------------------------------------ operations pill
@Composable
private fun OpsPill(vm: BrowserViewModel, modifier: Modifier) {
    val c = Arcv.colors; val m = Arcv.motion
    val ops = vm.ops.ops
    val active = ops.filter { it.active }
    var hold by remember { mutableStateOf(false) }
    LaunchedEffect(active.isEmpty(), ops.size) { if (active.isEmpty() && ops.isNotEmpty()) { hold = true; delay(4500); hold = false } }
    val shown = active.isNotEmpty() || hold
    val op = active.lastOrNull() ?: ops.firstOrNull()
    AnimatedVisibility(shown && op != null, modifier, enter = slideInVertically(m.tw(260)) { it } + fadeIn(m.tw(200)), exit = slideOutVertically(m.tw(200)) { it } + fadeOut(m.tw(160))) {
        if (op != null) {
            val f = op.fraction
            val done = !op.active
            val col = when (op.status) { OpStatus.SUCCESS -> c.success; OpStatus.FAILED -> c.error; OpStatus.PARTIAL -> c.warning; OpStatus.CANCELLED -> c.textDim; else -> c.accent }
            Row(
                Modifier.padding(horizontal = 14.dp).widthIn(max = 520.dp).fillMaxWidth().shadow(14.dp, RoundedCornerShape(18.dp), ambientColor = Color.Black, spotColor = Color.Black)
                    .clip(RoundedCornerShape(18.dp)).background(c.elevated).border(1.dp, c.border, RoundedCornerShape(18.dp)).pressable(true) { vm.modal = Modal.Operations }.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Ico(when (op.status) { OpStatus.SUCCESS -> ArcvIcons.CheckCircle; OpStatus.FAILED -> ArcvIcons.ErrorCircle; OpStatus.PARTIAL -> ArcvIcons.Alert; OpStatus.CANCELLED -> ArcvIcons.Close; else -> ArcvIcons.Clock }, col, 24.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(op.title, color = c.text, style = T.body.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (!done) { Spacer(Modifier.height(6.dp)); ProgressBar(f, Modifier.fillMaxWidth(), col, 5.dp) }
                    Text(if (done) (op.message ?: op.status.name.lowercase()) else statusLine(vm, op), color = c.textDim, style = T.meta, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                }
                if (!done) IconBtn(ArcvIcons.Close, "Cancel operation", { vm.ops.cancel(op) }, size = 36.dp)
            }
        }
    }
}

fun statusLine(vm: BrowserViewModel, op: Operation): String {
    val dec = vm.settings.decimalUnits
    val f = op.fraction
    val parts = ArrayList<String>()
    parts.add(when (op.status) { OpStatus.QUEUED -> "Waiting"; OpStatus.WAITING -> "Needs your answer"; else -> if (f != null) "${(f * 100).toInt()}%" else "Working…" })
    if (op.totalBytes > 0) parts.add("${Fmt.size(op.doneBytes, dec)} of ${Fmt.size(op.totalBytes, dec)}") else if (op.totalItems > 0) parts.add("${op.doneItems} of ${op.totalItems} items")
    if (op.speed > 0 && op.status == OpStatus.RUNNING) parts.add(Fmt.speed(op.speed, dec))
    op.etaSeconds?.let { parts.add(Fmt.duration(it) + " left") }
    return parts.joinToString(" · ")
}

// ------------------------------------------------------------------------------------------------ inspector (wide screens)
@Composable
private fun Inspector(vm: BrowserViewModel, modifier: Modifier) {
    val c = Arcv.colors
    val items = vm.selectedItems()
    val it1 = items.singleOrNull()
    Column(modifier.background(c.surface).statusBarsPadding().navigationBarsPadding().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (it1 == null) {
            Spacer(Modifier.height(40.dp))
            Ico(ArcvIcons.Info, c.disabled, 36.dp)
            Spacer(Modifier.height(10.dp))
            Text(if (items.isEmpty()) "Select an item to see its details" else "${items.size} items selected", color = c.textDim, style = T.body, textAlign = TextAlign.Center)
        } else {
            ItemGlyph(it1.file, it1.kind, it1.ext, folderRole(it1.name), 120.dp, vm.settings.thumbnails, modified = it1.modified)
            Spacer(Modifier.height(14.dp))
            Text(it1.name, color = c.text, style = T.title, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Text(it1.kind.label + if (it1.size >= 0) " · " + Fmt.size(it1.size, vm.settings.decimalUnits) else "", color = c.textDim, style = T.body)
            Spacer(Modifier.height(4.dp))
            Text(Fmt.date(it1.modified), color = c.textDim, style = T.meta)
            Spacer(Modifier.height(18.dp))
            Btn("Properties", { vm.modal = Modal.Properties(listOf(it1)) }, Modifier.fillMaxWidth(), icon = ArcvIcons.Info)
        }
    }
}
