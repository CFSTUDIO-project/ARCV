package app.arcv.files.data

import android.content.Context
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.setValue
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.arcv.files.fs.SortKey
import app.arcv.files.fs.SortSpec
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

enum class ViewMode { DETAILED, COMPACT, GRID }
enum class ThemeMode { DARK, LIGHT, SYSTEM }
enum class MotionMode { FULL, REDUCED, OFF }
enum class StartMode { LAST, INTERNAL, DOWNLOADS }

data class AppSettings(
    val theme: ThemeMode = ThemeMode.DARK,
    val motion: MotionMode = MotionMode.FULL,
    val haptics: Boolean = true,
    val viewMode: ViewMode = ViewMode.DETAILED,
    val gridSize: Int = 1,
    val sortKey: SortKey = SortKey.NAME,
    val sortAsc: Boolean = true,
    val foldersFirst: Boolean = true,
    val showHidden: Boolean = false,
    val showExtensions: Boolean = true,
    val showCounts: Boolean = true,
    val thumbnails: Boolean = true,
    val decimalUnits: Boolean = false,
    val confirmDelete: Boolean = true,
    val useTrash: Boolean = true,
    val trashDays: Int = 30,
    val start: StartMode = StartMode.LAST,
    val lastPath: String = "",
    val defFormat: String = "ZIP",
    val defLevel: String = "NORMAL",
    val defDestSame: Boolean = true,
    val keepStructure: Boolean = true,
    val bombProtection: Boolean = true,
    val wrap: Boolean = false,
    val fontSize: Int = 14,
    val lineNumbers: Boolean = true,
    val parallel: Int = 2,
    val notify: Boolean = true,
    val verifyCopies: Boolean = false,
) {
    val sort: SortSpec get() = SortSpec(sortKey, sortAsc, foldersFirst)
}

/** Preference keys (stored as strings; typed parsing lives in [Prefs.parse]). */
object K {
    const val THEME = "theme"; const val MOTION = "motion"; const val HAPTICS = "haptics"; const val VIEW = "view"; const val GRID = "grid"
    const val SORT_KEY = "sortKey"; const val SORT_ASC = "sortAsc"; const val FOLDERS_FIRST = "foldersFirst"; const val HIDDEN = "hidden"
    const val EXT = "ext"; const val COUNTS = "counts"; const val THUMBS = "thumbs"; const val DECIMAL = "decimal"; const val CONFIRM = "confirm"
    const val TRASH = "trash"; const val TRASH_DAYS = "trashDays"; const val START = "start"; const val LAST = "last"
    const val DEF_FORMAT = "defFormat"; const val DEF_LEVEL = "defLevel"; const val DEF_SAME = "defSame"; const val KEEP = "keep"; const val BOMB = "bomb"
    const val WRAP = "wrap"; const val FONT = "font"; const val LINES = "lines"; const val PARALLEL = "parallel"; const val NOTIFY = "notify"; const val VERIFY = "verify"
}

private val Context.arcvStore: DataStore<Preferences> by preferencesDataStore(name = "arcv_settings")

class Prefs(private val ctx: Context) {
    val flow: Flow<AppSettings> = ctx.arcvStore.data.map { parse(it) }

    suspend fun put(key: String, value: Any) {
        ctx.arcvStore.edit { it[stringPreferencesKey(key)] = value.toString() }
    }

    private inline fun <reified E : Enum<E>> enumOf(s: String?, def: E): E = try { if (s == null) def else enumValueOf<E>(s) } catch (e: IllegalArgumentException) { def }

    private fun parse(p: Preferences): AppSettings {
        fun s(k: String): String? = p[stringPreferencesKey(k)]
        fun b(k: String, d: Boolean): Boolean = s(k)?.toBooleanStrictOrNull() ?: d
        fun i(k: String, d: Int): Int = s(k)?.toIntOrNull() ?: d
        val d = AppSettings()
        return AppSettings(
            theme = enumOf(s(K.THEME), d.theme), motion = enumOf(s(K.MOTION), d.motion), haptics = b(K.HAPTICS, d.haptics),
            viewMode = enumOf(s(K.VIEW), d.viewMode), gridSize = i(K.GRID, d.gridSize).coerceIn(0, 2),
            sortKey = enumOf(s(K.SORT_KEY), d.sortKey), sortAsc = b(K.SORT_ASC, d.sortAsc), foldersFirst = b(K.FOLDERS_FIRST, d.foldersFirst),
            showHidden = b(K.HIDDEN, d.showHidden), showExtensions = b(K.EXT, d.showExtensions), showCounts = b(K.COUNTS, d.showCounts),
            thumbnails = b(K.THUMBS, d.thumbnails), decimalUnits = b(K.DECIMAL, d.decimalUnits), confirmDelete = b(K.CONFIRM, d.confirmDelete),
            useTrash = b(K.TRASH, d.useTrash), trashDays = i(K.TRASH_DAYS, d.trashDays), start = enumOf(s(K.START), d.start), lastPath = s(K.LAST) ?: "",
            defFormat = s(K.DEF_FORMAT) ?: d.defFormat, defLevel = s(K.DEF_LEVEL) ?: d.defLevel, defDestSame = b(K.DEF_SAME, d.defDestSame),
            keepStructure = b(K.KEEP, d.keepStructure), bombProtection = b(K.BOMB, d.bombProtection),
            wrap = b(K.WRAP, d.wrap), fontSize = i(K.FONT, d.fontSize).coerceIn(10, 24), lineNumbers = b(K.LINES, d.lineNumbers),
            parallel = i(K.PARALLEL, d.parallel).coerceIn(1, 3), notify = b(K.NOTIFY, d.notify), verifyCopies = b(K.VERIFY, d.verifyCopies),
        )
    }
}

object TagDefs {
    val names = listOf("Important", "Work", "Home", "School", "Travel", "Personal", "Archive")
}

/** Favorites, color tags and recents. Stored as one small JSON file in app-private storage; paths follow renames/moves. */
class Library(private val ctx: Context, private val scope: CoroutineScope) {
    val favorites = mutableStateListOf<String>()
    val tags = mutableStateMapOf<String, Int>()
    val recents = mutableStateListOf<String>()
    private val file = File(ctx.filesDir, "library.json")
    private var saveJob: Job? = null

    init { load() }

    private fun load() {
        try {
            if (!file.exists()) return
            val o = JSONObject(file.readText())
            o.optJSONArray("favorites")?.let { a -> for (i in 0 until a.length()) favorites.add(a.getString(i)) }
            o.optJSONArray("recents")?.let { a -> for (i in 0 until a.length()) recents.add(a.getString(i)) }
            o.optJSONObject("tags")?.let { t -> for (k in t.keys()) tags[k] = t.getInt(k) }
        } catch (e: Exception) { /* corrupt file: start empty */ }
    }

    private fun save() {
        saveJob?.cancel()
        saveJob = scope.launch(Dispatchers.IO) {
            delay(300)
            try {
                val o = JSONObject()
                o.put("favorites", JSONArray(favorites.toList()))
                o.put("recents", JSONArray(recents.toList()))
                val t = JSONObject()
                for ((k, v) in tags.toMap()) t.put(k, v)
                o.put("tags", t)
                val tmp = File(file.parentFile, "library.json.tmp")
                tmp.writeText(o.toString())
                tmp.renameTo(file)
            } catch (e: Exception) { /* best effort */ }
        }
    }

    fun isFavorite(path: String) = favorites.contains(path)
    fun toggleFavorite(path: String) { if (!favorites.remove(path)) favorites.add(path); save() }
    fun tagsOf(path: String): Int = tags[path] ?: 0
    fun setTags(path: String, mask: Int) { if (mask == 0) tags.remove(path) else tags[path] = mask; save() }
    fun pathsWithTag(id: Int): List<String> = tags.filter { (it.value shr id) and 1 == 1 }.keys.filter { File(it).exists() }
    fun addRecent(path: String) { recents.remove(path); recents.add(0, path); while (recents.size > 40) recents.removeAt(recents.lastIndex); save() }

    fun onMoved(old: String, new: String) {
        val prefix = "$old/"
        for (k in tags.keys.toList()) {
            if (k == old) { tags[new] = tags.remove(k) ?: 0 } else if (k.startsWith(prefix)) { tags[new + "/" + k.substring(prefix.length)] = tags.remove(k) ?: 0 }
        }
        val i = favorites.indexOf(old)
        if (i >= 0) favorites[i] = new
        save()
    }

    fun onDeleted(path: String) {
        tags.remove(path); favorites.remove(path); recents.remove(path)
        for (k in tags.keys.toList()) if (k.startsWith("$path/")) tags.remove(k)
        save()
    }
}
