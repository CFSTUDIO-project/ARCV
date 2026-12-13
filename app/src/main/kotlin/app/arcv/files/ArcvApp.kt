package app.arcv.files

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.arcv.files.data.AppSettings
import app.arcv.files.data.Library
import app.arcv.files.data.Prefs
import app.arcv.files.fs.Access
import app.arcv.files.fs.Trash
import app.arcv.files.fs.Volumes
import app.arcv.files.ops.OperationManager
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class ArcvApp : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    lateinit var prefs: Prefs
        private set
    lateinit var library: Library
        private set
    lateinit var ops: OperationManager
        private set
    lateinit var trash: Trash
        private set
    var settings by mutableStateOf(AppSettings())
        private set

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        library = Library(this, appScope)
        trash = Trash { Volumes.list(this).map { it.root } }
        ops = OperationManager(this) { settings }
        // lastPath is written on every folder change. Leaving it out keeps that write from redrawing the whole screen mid-animation.
        appScope.launch { prefs.flow.map { it.copy(lastPath = "") }.distinctUntilChanged().collect { settings = it } }
        appScope.launch(Dispatchers.IO) {
            try {
                if (Access.has(this@ArcvApp)) trash.purgeOlderThan(settings.trashDays)
                val cutoff = System.currentTimeMillis() - 86_400_000L
                for (d in listOf("preview", "joined", "inbox")) File(cacheDir, d).listFiles()?.forEach { if (it.lastModified() < cutoff) it.deleteRecursively() }
            } catch (e: Exception) { /* housekeeping only */ }
        }
    }

    fun put(key: String, value: Any) { appScope.launch { prefs.put(key, value) } }

    companion object {
        fun of(ctx: Context): ArcvApp = ctx.applicationContext as ArcvApp
    }
}
