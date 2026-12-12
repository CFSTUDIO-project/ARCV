package app.arcv.files.ui.browser

import android.provider.Settings
import androidx.compose.ui.geometry.Offset
import app.arcv.files.core.FileKind
import app.arcv.files.fs.Analyzer
import app.arcv.files.fs.Duplicates
import app.arcv.files.fs.Trash
import app.arcv.files.fs.TrashItem
import app.arcv.files.ui.kit.MenuEntry
import java.io.File
import java.util.Properties

sealed interface Location {
    data class Dir(val path: String) : Location
    data class Archive(val archive: String, val inner: String) : Location
    data object Trash : Location
    data class Tag(val id: Int) : Location
    data class Search(val root: String, val query: String) : Location
}

sealed interface Screen {
    data object Browser : Screen
    data class Editor(val path: String) : Screen
    data class Viewer(val path: String) : Screen
    data object Settings : Screen
    data object Analyzer : Screen
    data object Duplicates : Screen
}

data class Item(
    val id: String,
    val name: String,
    val isDir: Boolean,
    val size: Long,
    val modified: Long,
    val kind: FileKind,
    val ext: String,
    val hidden: Boolean = false,
    val file: File? = null,
    val encrypted: Boolean = false,
    val trash: TrashItem? = null,
    val note: String? = null,
)

data class Listing(val location: Location, val items: List<Item>, val dir: Int, val stamp: Long, val error: String? = null)

class Clip(val paths: List<String>, val move: Boolean)

class MenuState(val anchor: Offset, val entries: List<MenuEntry>)

sealed interface Modal {
    data object NewFolder : Modal
    data object NewFile : Modal
    data class Rename(val item: Item) : Modal
    data class BatchRename(val items: List<Item>) : Modal
    data class Delete(val items: List<Item>, val permanent: Boolean) : Modal
    data class Properties(val items: List<Item>) : Modal
    data class Compress(val sources: List<File>) : Modal
    data class Extract(val archive: File) : Modal
    data class ExtractEntries(val archive: String, val entries: List<Item>) : Modal
    data class Password(val archive: File, val wrong: Boolean) : Modal
    data class ArchiveMenu(val item: Item) : Modal
    data class EntryMenu(val item: Item) : Modal
    data class Tags(val items: List<Item>) : Modal
    data class PickFolder(val title: String, val start: String, val onPick: (File) -> Unit) : Modal
    data class Checksum(val file: File) : Modal
    data class ArchiveInfo(val archive: String) : Modal
    data object EmptyTrash : Modal
    data object Operations : Modal
    data class Message(val title: String, val text: String) : Modal
}
