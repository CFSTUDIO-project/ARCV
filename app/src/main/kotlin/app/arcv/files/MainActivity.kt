package app.arcv.files

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import app.arcv.files.ui.browser.AppRoot
import app.arcv.files.ui.browser.BrowserViewModel
import app.arcv.files.ui.theme.ArcvTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val vm: BrowserViewModel by viewModels()
    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = ArcvApp.of(this)
        setContent {
            ArcvTheme(app.settings) {
                AppRoot(vm)
                LaunchedEffect(vm.ops.anyActive) { if (vm.ops.anyActive) askNotifications() }
            }
        }
        if (savedInstanceState == null) handle(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(Intent())
        handle(intent)
    }

    override fun onResume() {
        super.onResume()
        vm.refreshAccess()
    }

    private fun handle(i: Intent?) {
        val data = i?.data ?: return
        if (i.action == Intent.ACTION_VIEW) vm.importUri(data)
    }

    /** Asked once, and only when the first long operation starts — never at first launch. */
    private fun askNotifications() {
        if (Build.VERSION.SDK_INT < 33) return
        val prefs = getSharedPreferences("arcv", MODE_PRIVATE)
        if (prefs.getBoolean("asked_notifications", false)) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        prefs.edit().putBoolean("asked_notifications", true).apply()
        notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}
