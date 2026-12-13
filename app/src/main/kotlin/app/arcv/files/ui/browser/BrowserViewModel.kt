package app.arcv.files.ui.browser

import android.app.Application
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.arcv.files.ArcvApp
import app.arcv.files.archive.ArchiveError
import app.arcv.files.archive.ArchiveExtractor
import app.arcv.files.archive.ArchiveFormat
import app.arcv.files.archive.ArchivePaths
import app.arcv.files.archive.ArchiveSession
import app.arcv.files.archive.ArchiveTester
import app.arcv.files.archive.ArchiveWriter
import app.arcv.files.archive.Archives
import app.arcv.files.archive.ExtractOptions
import app.arcv.files.archive.Formats
import app.arcv.files.archive.Level
import app.arcv.files.archive.Splitter
import app.arcv.files.core.Errors
import app.arcv.files.core.FileKind
import app.arcv.files.core.Fmt
import app.arcv.files.core.Kinds
import app.arcv.files.core.Names
import app.arcv.files.core.NoProgress
import app.arcv.files.core.OpResult
import app.arcv.files.core.Progress
import app.arcv.files.data.AppSettings
import app.arcv.files.data.K
import app.arcv.files.data.Library
import app.arcv.files.data.StartMode
import app.arcv.files.fs.Access
import app.arcv.files.fs.FileEntry
import app.arcv.files.fs.FileOps
import app.arcv.files.fs.Lister
import app.arcv.files.fs.SearchSpec
import app.arcv.files.fs.Searcher
import app.arcv.files.fs.SortKey
import app.arcv.files.fs.Sorter
import app.arcv.files.fs.TrashItem
import app.arcv.files.fs.Volumes
import app.arcv.files.integration.Shares
import app.arcv.files.ops.OpKind
import app.arcv.files.ops.OperationManager
import app.arcv.files.ui.icons.ArcvIcons
import app.arcv.files.ui.kit.MenuEntry
import app.arcv.files.ui.kit.Toast
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class BrowserViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as ArcvApp
    private val main = Handler(Looper.getMainLooper())
    val library: Library get() = app.library
    val settings: AppSettings get() = app.settings

    class Tab(val id: Int, loc: Location) {
        var location by mutableStateOf(loc)
        val back = ArrayList<Location>()
        val forward = ArrayList<Location>()
    }

    var ready by mutableStateOf(false)
        private set
    var hasAccess by mutableStateOf(Access.has(application))
        private set
    var volumes by mutableStateOf(Volumes.list(application))
        private set
    val tabs = mutableStateListOf<Tab>()
    var activeTab by mutableIntStateOf(0)
        private set
    var listing by mutableStateOf<Listing?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var counts by mutableStateOf<Map<String, Int>>(emptyMap())
        private set
    var selectMode by mutableStateOf(false)
        private set
    var selection by mutableStateOf<Set<String>>(emptySet())
        private set
    var clip by mutableStateOf<Clip?>(null)
        private set
    var modal by mutableStateOf<Modal?>(null)
    var menu by mutableStateOf<MenuState?>(null)
    var toast by mutableStateOf<Toast?>(null)
    val stack = mutableStateListOf<Screen>(Screen.Browser)
    var searchOpen by mutableStateOf(false)
    var query by mutableStateOf("")
    var searching by mutableStateOf(false)
        private set
    var searchScanned by mutableIntStateOf(0)
        private set
    var searchKinds by mutableStateOf<Set<FileKind>>(emptySet())
    var busy by mutableStateOf<String?>(null)
        private set

    private var nextTab = 1
    private var loadJob: Job? = null
    private var countJob: Job? = null
    private var searchJob: Job? = null
    private var openJob: Job? = null
    private val sessions = HashMap<String, ArchiveSession>()
    private val passwords = HashMap<String, CharArray>()
    val scrollMemory = HashMap<String, IntArray>()

    val tab: Tab get() = tabs[activeTab.coerceIn(0, tabs.lastIndex)]
    val location: Location get() = tab.location
    val screen: Screen get() = stack.last()
    val ops: OperationManager get() = app.ops
    val canBack: Boolean get() = stack.size > 1 || searchOpen || selectMode || (ready && tab.back.isNotEmpty())

    init {
        viewModelScope.launch {
            val s = app.prefs.flow.first()
            val start = startPath(s)
            tabs.add(Tab(nextTab++, Location.Dir(start)))
            ready = true
            if (hasAccess) load(tabs[0].location, 0)
        }
    }

    private fun startPath(s: AppSettings): String {
        val primary = Volumes.primaryRoot()
        return when (s.start) {
            StartMode.LAST -> if (s.lastPath.isNotEmpty() && File(s.lastPath).isDirectory) s.lastPath else primary.absolutePath
            StartMode.DOWNLOADS -> File(primary, "Download").let { if (it.isDirectory) it.absolutePath else primary.absolutePath }
            StartMode.INTERNAL -> primary.absolutePath
        }
    }

    // ---------------------------------------------------------------- permission / environment
    fun refreshAccess() {
        val had = hasAccess
        hasAccess = Access.has(app)
        volumes = Volumes.list(app)
        if (hasAccess && (!had || listing == null) && ready) load(tab.location, 0)
    }

    // ---------------------------------------------------------------- navigation
    fun go(loc: Location, push: Boolean = true) {
        val t = tab
        if (push && t.location != loc) { t.back.add(t.location); t.forward.clear() }
        t.location = loc
        load(loc, 1)
    }

    fun back(): Boolean {
        val t = tab
        if (t.back.isEmpty()) return false
        t.forward.add(t.location)
        val l = t.back.removeAt(t.back.lastIndex)
        t.location = l
        load(l, -1)
        return true
    }

    fun forward() {
        val t = tab
        if (t.forward.isEmpty()) return
        t.back.add(t.location)
        val l = t.forward.removeAt(t.forward.lastIndex)
        t.location = l
        load(l, 1)
    }

    fun up() {
        when (val l = tab.location) {
            is Location.Dir -> File(l.path).parentFile?.let { go(Location.Dir(it.absolutePath)) }
            is Location.Archive -> if (l.inner.isEmpty()) File(l.archive).parentFile?.let { go(Location.Dir(it.absolutePath)) } else go(Location.Archive(l.archive, ArchivePaths.parent(l.inner)))
            else -> back()
        }
    }

    fun openPath(path: String) {
        val f = File(path)
        if (f.isDirectory) go(Location.Dir(f.absolutePath)) else f.absoluteFile.parentFile?.let { go(Location.Dir(it.absolutePath)) }
    }

    fun newTab(loc: Location = tab.location) {
        tabs.add(Tab(nextTab++, loc))
        activeTab = tabs.lastIndex
        load(loc, 0)
    }

    fun switchTab(i: Int) { if (i in tabs.indices && i != activeTab) { activeTab = i; load(tab.location, 0) } }

    fun closeTab(i: Int) {
        if (tabs.size <= 1) return
        tabs.removeAt(i)
        activeTab = activeTab.coerceAtMost(tabs.lastIndex).let { if (i < activeTab) it - 1 else it }.coerceIn(0, tabs.lastIndex)
        load(tab.location, 0)
    }

    fun refresh() { if (ready && hasAccess) load(tab.location, 0) }

    fun push(s: Screen) { stack.add(s) }
    fun pop() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }

    /** Returns true when something was undone; false lets the system close the app. */
    fun handleBack(): Boolean {
        if (stack.size > 1) { pop(); return true }
        if (searchOpen) { closeSearch(); return true }
        if (selectMode) { clearSelection(); return true }
        if (tab.back.isNotEmpty()) return back()
        return false
    }

    fun toast(text: String, action: String? = null, onAction: (() -> Unit)? = null) { toast = Toast(text, action, onAction) }

    // ---------------------------------------------------------------- listing
    private fun itemOf(e: FileEntry) = Item(e.path, e.name, e.isDir, e.size, e.modified, e.kind, e.ext, e.hidden, e.file)

    private fun cmp(): Comparator<Item> {
        val s = settings
        val base: Comparator<Item> = when (s.sortKey) {
            SortKey.NAME -> Comparator { a, b -> Sorter.natural(a.name, b.name) }
            SortKey.SIZE -> Comparator { a, b -> a.size.compareTo(b.size) }
            SortKey.DATE -> Comparator { a, b -> a.modified.compareTo(b.modified) }
            SortKey.KIND -> Comparator { a, b -> a.ext.compareTo(b.ext).let { if (it != 0) it else Sorter.natural(a.name, b.name) } }
        }
        val dir = if (s.sortAsc) base else base.reversed()
        return Comparator { a, b -> if (s.foldersFirst && a.isDir != b.isDir) (if (a.isDir) -1 else 1) else dir.compare(a, b) }
    }

    private fun load(loc: Location, dir: Int) {
        loadJob?.cancel(); countJob?.cancel(); searchJob?.cancel()
        selection = emptySet(); selectMode = false; searching = false
        if (loc is Location.Search) { runSearch(loc, dir); return }
        loadJob = viewModelScope.launch {
            loading = true
            val result = try {
                Listing(loc, withContext(Dispatchers.IO) { build(loc) }, dir, System.nanoTime())
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                Listing(loc, emptyList(), dir, System.nanoTime(), Errors.friendly(e))
            }
            listing = result
            loading = false
            if (loc is Location.Dir && result.error == null) {
                app.put(K.LAST, loc.path)
                if (settings.showCounts) startCounts(result.items)
            }
        }
    }

    private fun startCounts(items: List<Item>) {
        counts = emptyMap()
        countJob = viewModelScope.launch(Dispatchers.IO) {
            delay(280) // let the folder transition finish before doing more disk work
            val acc = HashMap<String, Int>()
            var last = SystemClock.elapsedRealtime()
            for (it in items) {
                if (!it.isDir || it.file == null) continue
                acc[it.id] = Lister.childCount(it.file, settings.showHidden)
                val now = SystemClock.elapsedRealtime()
                if (now - last > 350) { last = now; val snap = HashMap(acc); main.post { counts = snap } }
                ensureActive()
            }
            main.post { counts = HashMap(acc) }
        }
    }

    private fun build(loc: Location): List<Item> = when (loc) {
        is Location.Dir -> Sorter.sort(Lister.list(File(loc.path), settings.showHidden), settings.sort).map { itemOf(it) }
        is Location.Archive -> {
            val s = sessions[loc.archive] ?: throw IOException("This archive was closed")
            archiveChildren(s, loc.inner)
        }
        is Location.Trash -> app.trash.list().map { Item(it.id, it.name, it.isDir, if (it.isDir) -1 else it.size, it.deletedAt, if (it.isDir) FileKind.FOLDER else Kinds.ofName(it.name), Kinds.ext(it.name), false, null, false, it, "from " + File(it.originalPath).parent) }
        is Location.Tag -> library.pathsWithTag(loc.id).map { itemOf(Lister.entryOf(File(it))) }.sortedWith(cmp())
        is Location.Search -> emptyList()
    }

    private fun archiveChildren(s: ArchiveSession, inner: String): List<Item> {
        val base = if (inner.isEmpty()) "" else "$inner/"
        val dirs = LinkedHashMap<String, Item>()
        val files = ArrayList<Item>()
        for (e in s.entries) {
            if (!e.path.startsWith(base) || e.path == inner) continue
            val rest = e.path.substring(base.length)
            if (rest.isEmpty()) continue
            val slash = rest.indexOf('/')
            if (slash >= 0) {
                val name = rest.substring(0, slash)
                val id = base + name
                if (!dirs.containsKey(id)) dirs[id] = Item(id, name, true, -1, e.modified, FileKind.FOLDER, "")
            } else if (e.isDir) {
                if (!dirs.containsKey(e.path)) dirs[e.path] = Item(e.path, rest, true, -1, e.modified, FileKind.FOLDER, "")
            } else files.add(Item(e.path, rest, false, e.size, e.modified, Kinds.ofName(rest), Kinds.ext(rest), false, null, e.encrypted, null, e.method))
        }
        val c = cmp()
        return dirs.values.sortedWith(c) + files.sortedWith(c)
    }

    // ---------------------------------------------------------------- search
    fun startSearch(q: String) {
        if (q.isBlank()) return
        val l = tab.location
        val root = when (l) { is Location.Dir -> l.path; is Location.Search -> l.root; else -> Volumes.primaryRoot().absolutePath }
        val loc = Location.Search(root, q.trim())
        if (l is Location.Search) { tab.location = loc; load(loc, 0) } else go(loc)
    }

    fun closeSearch() {
        searchOpen = false
        query = ""
        if (tab.location is Location.Search) { if (!back()) go(Location.Dir(Volumes.primaryRoot().absolutePath), false) }
    }

    private fun runSearch(loc: Location.Search, dir: Int) {
        val hits = ArrayList<Item>()
        listing = Listing(loc, emptyList(), dir, System.nanoTime())
        searching = true
        searchScanned = 0
        loading = false
        val stamp = listing!!.stamp
        searchJob = viewModelScope.launch {
            val job = coroutineContext[Job]!!
            var last = 0L
            val p = object : Progress {
                override fun total(bytes: Long, items: Int) {}
                override fun current(name: String) {}
                override fun bytes(n: Long) {}
                override fun itemDone() {}
                override fun note(msg: String) {}
                override fun check() { job.ensureActive() }
            }
            val limited = withContext(Dispatchers.IO) {
                Searcher.run(SearchSpec(File(loc.root), loc.query, searchKinds, settings.showHidden), 5000, { e ->
                    synchronized(hits) { hits.add(itemOf(e)) }
                    val now = SystemClock.elapsedRealtime()
                    if (now - last > 250) { last = now; val snap = synchronized(hits) { hits.toList() }; main.post { if (tab.location == loc) listing = Listing(loc, snap, 0, stamp) } }
                }, { n -> searchScanned = n }, p)
            }
            val sorted = synchronized(hits) { hits.toList() }.sortedWith(cmp())
            if (tab.location == loc) listing = Listing(loc, sorted, 0, stamp, if (!limited) "Showing the first 5,000 matches" else null)
            searching = false
        }
    }

    // ---------------------------------------------------------------- selection
    fun beginSelect() { selectMode = true }
    fun toggle(id: String) {
        selection = if (selection.contains(id)) selection - id else selection + id
        selectMode = true
    }
    fun selectAll() { selection = listing?.items?.map { it.id }?.toSet() ?: emptySet(); selectMode = true }
    fun invertSelection() { val all = listing?.items?.map { it.id }?.toSet() ?: emptySet(); selection = all - selection; selectMode = true }
    fun clearSelection() { selection = emptySet(); selectMode = false }
    fun selectedItems(): List<Item> = listing?.items?.filter { selection.contains(it.id) } ?: emptyList()
    private fun filesOf(items: List<Item>): List<File> = items.mapNotNull { it.file }

    // ---------------------------------------------------------------- tapping
    private val browseAsArchive = setOf("zip", "7z", "rar", "tar", "gz", "tgz", "bz2", "tbz2", "tbz", "xz", "txz", "lz4", "001", "deb", "cpio", "ar", "cbz")

    fun isArchiveItem(item: Item): Boolean = !item.isDir && item.file != null && (item.ext in browseAsArchive || item.name.lowercase().let { n -> n.endsWith(".tar.gz") || n.endsWith(".tar.bz2") || n.endsWith(".tar.xz") || n.endsWith(".tar.lz4") })

    fun tap(item: Item) {
        if (selectMode) { toggle(item.id); return }
        when (val l = tab.location) {
            is Location.Archive -> if (item.isDir) go(Location.Archive(l.archive, item.id)) else modal = Modal.EntryMenu(item)
            is Location.Trash -> showMenu(item, Offset(80f, 300f))
            else -> {
                val f = item.file ?: return
                when {
                    item.isDir -> go(Location.Dir(f.absolutePath))
                    isArchiveItem(item) -> modal = Modal.ArchiveMenu(item)
                    else -> openFile(f)
                }
            }
        }
    }

    fun openFile(f: File) {
        library.addRecent(f.absolutePath)
        val kind = Kinds.ofName(f.name)
        when {
            Kinds.isTextLike(f.name) && f.length() <= 2_000_000 -> push(Screen.Editor(f.absolutePath))
            kind == FileKind.IMAGE && Kinds.ext(f.name) != "svg" -> push(Screen.Viewer(f.absolutePath))
            else -> if (!Shares.open(app, f)) toast("No app can open this file")
        }
    }

    // ---------------------------------------------------------------- context menu
    fun showMenu(item: Item, anchor: Offset) {
        val multi = selectMode && selection.contains(item.id) && selection.size > 1
        val items = if (multi) selectedItems() else listOf(item)
        menu = MenuState(anchor, entriesFor(item, items))
    }

    private fun entriesFor(item: Item, items: List<Item>): List<MenuEntry> {
        val single = items.size == 1
        val l = tab.location
        val e = ArrayList<MenuEntry>()
        when (l) {
            is Location.Archive -> {
                e.add(MenuEntry(if (item.isDir) "Open" else "Open…", ArcvIcons.Open) { tap(item.also { selection = emptySet() }) })
                e.add(MenuEntry("Extract…", ArcvIcons.Extract) { modal = Modal.ExtractEntries(l.archive, items) })
                e.add(MenuEntry("Select", ArcvIcons.SelectAll) { toggle(item.id) })
            }
            is Location.Trash -> {
                e.add(MenuEntry("Restore", ArcvIcons.Restore) { restore(items) })
                e.add(MenuEntry("Delete permanently", ArcvIcons.Trash, danger = true) { purge(items) })
                e.add(MenuEntry("Select", ArcvIcons.SelectAll, divider = true) { toggle(item.id) })
            }
            else -> {
                val files = filesOf(items)
                if (single) {
                    if (item.isDir) {
                        e.add(MenuEntry("Open", ArcvIcons.Folder) { tap(item) })
                        e.add(MenuEntry("Open in new tab", ArcvIcons.Tabs) { newTab(Location.Dir(item.id)) })
                    } else {
                        if (isArchiveItem(item)) { e.add(MenuEntry("Browse archive", ArcvIcons.Archive) { openArchive(item.file!!) }); e.add(MenuEntry("Extract…", ArcvIcons.Extract) { modal = Modal.Extract(item.file!!) }) }
                        else e.add(MenuEntry("Open", ArcvIcons.Open) { openFile(item.file!!) })
                        e.add(MenuEntry("Open with…", ArcvIcons.Open) { if (!Shares.open(app, item.file!!, true)) toast("No app can open this file") })
                        if (Formats.isArchiveName(item.name) && !isArchiveItem(item)) e.add(MenuEntry("Open as archive", ArcvIcons.Archive) { openArchive(item.file!!) })
                    }
                }
                e.add(MenuEntry("Copy", ArcvIcons.Copy, divider = single) { copySel(false, items) })
                e.add(MenuEntry("Cut", ArcvIcons.Cut) { copySel(true, items) })
                if (single) e.add(MenuEntry("Rename", ArcvIcons.Edit) { modal = Modal.Rename(item) })
                else e.add(MenuEntry("Batch rename", ArcvIcons.Edit) { modal = Modal.BatchRename(items) })
                e.add(MenuEntry("Compress…", ArcvIcons.Compress) { modal = Modal.Compress(files) })
                if (files.all { it.isFile }) e.add(MenuEntry("Share", ArcvIcons.Share) { if (!Shares.share(app, files)) toast("Nothing to share") })
                if (single && item.isDir) {
                    val fav = library.isFavorite(item.id)
                    e.add(MenuEntry(if (fav) "Remove from Favorites" else "Add to Favorites", if (fav) ArcvIcons.StarFilled else ArcvIcons.Star) { library.toggleFavorite(item.id) })
                }
                e.add(MenuEntry("Tags…", ArcvIcons.Tag) { modal = Modal.Tags(items) })
                e.add(MenuEntry("Properties", ArcvIcons.Info) { modal = Modal.Properties(items) })
                e.add(MenuEntry("Select", ArcvIcons.SelectAll, divider = true) { toggle(item.id) })
                e.add(MenuEntry(if (settings.useTrash) "Move to Trash" else "Delete", ArcvIcons.Trash, danger = true) { requestDelete(items) })
            }
        }
        return e
    }

    // ---------------------------------------------------------------- clipboard & file operations
    fun copySel(move: Boolean, items: List<Item> = selectedItems()) {
        val paths = filesOf(items).map { it.absolutePath }
        if (paths.isEmpty()) return
        clip = Clip(paths, move)
        clearSelection()
        toast(if (move) "${Fmt.plural(paths.size, "item", "items")} ready to move — open a folder and tap Paste" else "${Fmt.plural(paths.size, "item", "items")} copied — open a folder and tap Paste")
    }

    fun cancelClip() { clip = null }

    fun paste() {
        val c = clip ?: return
        val l = tab.location as? Location.Dir ?: return
        val dest = File(l.path)
        val srcs = c.paths.map { File(it) }.filter { it.exists() }
        if (srcs.isEmpty()) { clip = null; toast("The copied items no longer exist"); return }
        val move = c.move
        app.ops.submit(if (move) OpKind.MOVE else OpKind.COPY, (if (move) "Moving " else "Copying ") + Fmt.plural(srcs.size, "item", "items"), "to ${dest.name}", onDone = { refresh() }) { sc ->
            val res = FileOps.copy(srcs, dest, move, sc, sc, settings.verifyCopies)
            if (move) for (s in srcs) if (!s.exists()) library.onMoved(s.absolutePath, File(dest, s.name).absolutePath)
            res
        }
        if (move) clip = null
    }

    fun newFolder(name: String) {
        val l = tab.location as? Location.Dir ?: return
        val f = File(l.path, name.trim())
        if (f.exists()) { toast("“${f.name}” already exists"); return }
        if (f.mkdirs()) { toast("Folder created"); refresh() } else toast("Couldn't create the folder here")
    }

    fun newFile(name: String) {
        val l = tab.location as? Location.Dir ?: return
        val f = File(l.path, name.trim())
        if (f.exists()) { toast("“${f.name}” already exists"); return }
        try { if (f.createNewFile()) { toast("File created"); refresh() } else toast("Couldn't create the file") } catch (e: IOException) { toast(Errors.friendly(e)) }
    }

    fun rename(item: Item, newName: String): String? {
        val f = item.file ?: return "Can't rename this item"
        val n = newName.trim()
        Names.validate(n)?.let { return it }
        if (n == f.name) return null
        val target = File(f.absoluteFile.parentFile, n)
        if (target.exists()) return "“$n” already exists"
        if (!f.renameTo(target)) return "Couldn't rename (read-only or protected)"
        library.onMoved(f.absolutePath, target.absolutePath)
        refresh()
        return null
    }

    fun batchRename(items: List<Item>, base: String, startAt: Int): String? {
        Names.validate(base)?.let { return it }
        var n = startAt
        val pad = items.size.toString().length.coerceAtLeast(2)
        val plan = items.mapNotNull { it.file }.map { f -> val ext = if (f.isDirectory) "" else Names.splitExt(f.name).second; f to File(f.absoluteFile.parentFile, "${base.trim()} ${(n++).toString().padStart(pad, '0')}$ext") }
        if (plan.any { it.second.exists() && it.second != it.first }) return "A target name already exists — choose another base name"
        for ((a, b) in plan) { if (!a.renameTo(b)) return "Couldn't rename ${a.name}"; library.onMoved(a.absolutePath, b.absolutePath) }
        refresh()
        return null
    }

    fun requestDelete(items: List<Item>) {
        val trashOk = settings.useTrash && filesOf(items).all { app.trash.available(it) }
        if (trashOk && !settings.confirmDelete) confirmDelete(items, false) else modal = Modal.Delete(items, !trashOk)
    }

    fun confirmDelete(items: List<Item>, permanent: Boolean) {
        val files = filesOf(items)
        if (files.isEmpty()) return
        val n = Fmt.plural(files.size, "item", "items")
        clearSelection()
        if (permanent) {
            app.ops.submit(OpKind.DELETE, "Deleting $n", "permanently", onDone = { refresh() }) { sc ->
                val r = FileOps.delete(files, sc)
                files.filter { !it.exists() }.forEach { library.onDeleted(it.absolutePath) }
                r
            }
        } else {
            val moved = ArrayList<TrashItem>()
            app.ops.submit(OpKind.TRASH, "Moving $n to Trash", "", onDone = {
                refresh()
                if (moved.isNotEmpty()) toast("Moved ${Fmt.plural(moved.size, "item", "items")} to Trash", "Undo") { undoTrash(moved.toList()) }
            }) { sc ->
                val res = OpResult()
                sc.total(0, files.size)
                for (f in files) {
                    sc.check()
                    sc.current(f.name)
                    try { moved.add(app.trash.moveToTrash(f, sc)); res.done++ } catch (e: CancellationException) { throw e } catch (e: Exception) { res.fail(f.name, Errors.friendly(e)) }
                }
                res
            }
        }
    }

    private fun undoTrash(items: List<TrashItem>) {
        app.ops.submit(OpKind.RESTORE, "Restoring ${Fmt.plural(items.size, "item", "items")}", "", onDone = { refresh() }) { sc ->
            val res = OpResult()
            for (t in items) { try { app.trash.restore(t); res.done++ } catch (e: Exception) { res.fail(t.name, Errors.friendly(e)) } }
            res
        }
    }

    fun restore(items: List<Item>) {
        val ts = items.mapNotNull { it.trash }
        clearSelection()
        app.ops.submit(OpKind.RESTORE, "Restoring ${Fmt.plural(ts.size, "item", "items")}", "", onDone = { refresh() }) { sc ->
            val res = OpResult()
            sc.total(0, ts.size)
            for (t in ts) { sc.check(); try { app.trash.restore(t); res.done++ } catch (e: CancellationException) { throw e } catch (e: Exception) { res.fail(t.name, Errors.friendly(e)) }; sc.itemDone() }
            res
        }
    }

    fun purge(items: List<Item>) {
        val ts = items.mapNotNull { it.trash }
        clearSelection()
        app.ops.submit(OpKind.DELETE, "Deleting ${Fmt.plural(ts.size, "item", "items")} permanently", "from Trash", onDone = { refresh() }) { sc ->
            val res = OpResult()
            sc.total(0, ts.size)
            for (t in ts) { sc.check(); try { app.trash.purge(t); res.done++ } catch (e: CancellationException) { throw e } catch (e: Exception) { res.fail(t.name, Errors.friendly(e)) }; sc.itemDone() }
            res
        }
    }

    fun emptyTrash() {
        app.ops.submit(OpKind.EMPTY_TRASH, "Emptying Trash", "", onDone = { refresh() }) { sc ->
            val all = app.trash.list()
            val res = OpResult()
            sc.total(0, all.size)
            for (t in all) { sc.check(); try { app.trash.purge(t); res.done++ } catch (e: CancellationException) { throw e } catch (e: Exception) { res.fail(t.name, Errors.friendly(e)) }; sc.itemDone() }
            res
        }
    }

    fun applyTags(items: List<Item>, mask: Int) { for (i in items) library.setTags(i.id, mask); if (tab.location is Location.Tag) refresh() }

    // ---------------------------------------------------------------- archives
    private fun cacheFile(dir: String, name: String): File { val d = File(app.cacheDir, dir); d.mkdirs(); return File(d, name) }

    /** Joins name.ext.001, .002, … into a cache copy; returns the file to open. */
    private fun withVolumes(f: File, p: Progress): File {
        val parts = Splitter.partsOf(f) ?: return f
        val out = cacheFile("joined", f.name.removeSuffix(".001"))
        Splitter.join(parts, out, p)
        return out
    }

    fun openArchive(file: File, password: CharArray? = null) {
        if (busy != null) return
        busy = "Opening ${file.name}…"
        openJob = viewModelScope.launch {
            while (!ready) delay(50)
            val job = coroutineContext[Job]!!
            var last = 0L
            val p = object : Progress {
                var total = 1L
                var done = 0L
                override fun total(bytes: Long, items: Int) { total = bytes.coerceAtLeast(1) }
                override fun current(name: String) {}
                override fun bytes(n: Long) { done += n; val now = SystemClock.elapsedRealtime(); if (now - last > 150) { last = now; val pct = (done * 100 / total).toInt().coerceIn(0, 100); main.post { if (busy != null) busy = "Reading ${file.name}… $pct%" } } }
                override fun itemDone() {}
                override fun note(msg: String) {}
                override fun check() { job.ensureActive() }
            }
            try {
                val s = withContext(Dispatchers.IO) {
                    val real = withVolumes(file, p)
                    val sess = Archives.open(real, password, p)
                    sess.verifyPassword()
                    sess
                }
                val key = file.absolutePath
                sessions.remove(key)?.close()
                sessions[key] = s
                if (password != null) passwords[key] = password
                go(Location.Archive(key, ""))
            } catch (e: CancellationException) {
                throw e
            } catch (e: ArchiveError.PasswordRequired) {
                modal = Modal.Password(file, false)
            } catch (e: ArchiveError.WrongPassword) {
                modal = Modal.Password(file, password != null)
            } catch (e: Throwable) {
                toast(Errors.friendly(e))
            } finally {
                busy = null
            }
        }
    }

    fun dismiss(m: Modal) { if (modal === m) modal = null }

    fun cancelOpen() { openJob?.cancel(); busy = null }

    fun closeArchive(path: String) { sessions.remove(path)?.close(); passwords.remove(path)?.fill('\u0000') }
    fun sessionOf(path: String): ArchiveSession? = sessions[path]

    fun extract(archive: File, dest: File, o: ExtractOptions, password: CharArray?) {
        val pw = password ?: passwords[archive.absolutePath]
        app.ops.submit(OpKind.EXTRACT, "Extracting ${archive.name}", "to ${dest.name}", onDone = { refresh() }) { sc ->
            val real = withVolumes(archive, sc)
            val s = Archives.open(real, pw, sc)
            try {
                s.verifyPassword()
                ArchiveExtractor.extract(s, dest, o.copy(bombProtection = settings.bombProtection), sc, sc)
            } finally { s.close(); if (real != archive) real.delete() }
        }
    }

    fun extractEntries(archive: String, entries: List<Item>, dest: File) {
        val s = sessions[archive] ?: return
        val base = (tab.location as? Location.Archive)?.inner ?: ""
        val ids = entries.map { it.id }.toSet()
        clearSelection()
        app.ops.submit(OpKind.EXTRACT, "Extracting ${Fmt.plural(entries.size, "item", "items")}", "from ${File(archive).name}", onDone = { refresh() }) { sc ->
            ArchiveExtractor.extract(s, dest, ExtractOptions(ids, base, settings.bombProtection), sc, sc)
        }
    }

    fun openEntry(item: Item) {
        val l = tab.location as? Location.Archive ?: return
        val s = sessions[l.archive] ?: return
        val dir = File(app.cacheDir, "preview/${System.currentTimeMillis()}")
        dir.mkdirs()
        app.ops.submit(OpKind.EXTRACT, "Preparing ${item.name}", "from ${File(l.archive).name}", onDone = {
            val f = File(dir, item.name)
            if (f.exists()) openFile(f)
        }) { sc ->
            ArchiveExtractor.extract(s, dir, ExtractOptions(setOf(item.id), ArchivePaths.parent(item.id), settings.bombProtection), sc, sc)
        }
    }

    fun testArchive(archive: File, password: CharArray?) {
        val pw = password ?: passwords[archive.absolutePath]
        app.ops.submit(OpKind.TEST, "Testing ${archive.name}", "") { sc ->
            val real = withVolumes(archive, sc)
            val s = Archives.open(real, pw, sc)
            try {
                s.verifyPassword()
                val t = ArchiveTester.test(s, sc)
                val r = OpResult()
                r.done = t.tested
                t.failures.forEach { r.failures.add(it) }
                sc.summary = if (t.ok) "Archive is OK — ${Fmt.plural(t.tested, "entry", "entries")} verified" else if (!t.completed) "Test stopped early — the archive is damaged" else "${t.failures.size} problem(s) found"
                r
            } finally { s.close(); if (real != archive) real.delete() }
        }
    }

    fun compress(sources: List<File>, dest: File, fmt: ArchiveFormat, level: Level, password: CharArray?, keep: Boolean, splitMb: Long, deleteSources: Boolean) {
        clearSelection()
        app.ops.submit(OpKind.COMPRESS, "Compressing to ${dest.name}", Fmt.plural(sources.size, "item", "items"), onDone = { refresh() }) { sc ->
            val res = ArchiveWriter.create(sources, dest, fmt, level, password, keep, sc)
            if (splitMb > 0) { sc.current("Splitting into volumes…"); Splitter.split(dest, splitMb * 1024 * 1024, sc) }
            if (deleteSources && res.ok) {
                for (f in sources) { try { if (app.trash.available(f)) app.trash.moveToTrash(f, NoProgress) else FileOps.delete(listOf(f), NoProgress) } catch (e: Exception) { res.notes.add("Couldn't remove ${f.name}") } }
            }
            res
        }
    }

    fun importUri(uri: Uri) {
        if (uri.scheme == "file") { uri.path?.let { openArchive(File(it)) }; return }
        val name = (Shares.displayName(app, uri) ?: "archive").replace(Regex("[/\\\\:*?\"<>|]"), "_")
        val dir = File(app.cacheDir, "inbox").also { it.mkdirs() }
        val dest = File(dir, Names.uniqueIn(dir, name))
        var ok = false
        app.ops.submit(OpKind.IMPORT, "Importing $name", "from another app", onDone = { if (ok && dest.exists()) openArchive(dest) }) { sc ->
            app.contentResolver.openInputStream(uri)?.use { ins ->
                FileOutputStream(dest).use { os ->
                    val buf = ByteArray(256 * 1024)
                    while (true) { val n = ins.read(buf); if (n < 0) break; os.write(buf, 0, n); sc.bytes(n.toLong()); sc.check() }
                }
            } ?: throw IOException("Can't read the shared file")
            ok = true
            val r = OpResult(); r.done = 1; r
        }
    }

    override fun onCleared() { sessions.values.forEach { try { it.close() } catch (e: Exception) { } }; super.onCleared() }
}
