package app.arcv.files.ops

import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.arcv.files.ArcvApp
import app.arcv.files.MainActivity
import app.arcv.files.R
import app.arcv.files.core.Conflicts
import app.arcv.files.core.Errors
import app.arcv.files.core.Fmt
import app.arcv.files.core.OpResult
import app.arcv.files.core.Progress
import app.arcv.files.core.Resolution
import app.arcv.files.data.AppSettings
import java.util.concurrent.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class OpKind(val label: String) {
    COPY("Copy"), MOVE("Move"), DELETE("Delete"), TRASH("Move to Trash"), RESTORE("Restore"), EXTRACT("Extract"),
    COMPRESS("Compress"), TEST("Test"), JOIN("Join volumes"), EMPTY_TRASH("Empty Trash"), IMPORT("Import"),
}

enum class OpStatus { QUEUED, RUNNING, WAITING, SUCCESS, PARTIAL, FAILED, CANCELLED }

data class ConflictAnswer(val resolution: Resolution, val applyToAll: Boolean)

class ConflictRequest(val opTitle: String, val name: String, val targetIsDir: Boolean, val sourceIsDir: Boolean) {
    @Volatile var answer: ConflictAnswer? = null
}

class Operation(
    val id: Long, val kind: OpKind, val title: String, val subtitle: String,
    internal val body: (OpScope) -> OpResult?,
) {
    var status by mutableStateOf(OpStatus.QUEUED)
        internal set
    var doneBytes by mutableLongStateOf(0L)
        internal set
    var totalBytes by mutableLongStateOf(-1L)
        internal set
    var doneItems by mutableIntStateOf(0)
        internal set
    var totalItems by mutableIntStateOf(-1)
        internal set
    var current by mutableStateOf("")
        internal set
    var speed by mutableLongStateOf(0L)
        internal set
    var message by mutableStateOf<String?>(null)
        internal set
    var failures by mutableStateOf<List<String>>(emptyList())
        internal set
    var notes by mutableStateOf<List<String>>(emptyList())
        internal set
    var startedAt = 0L
    var finishedAt = 0L
    var onDone: (() -> Unit)? = null
    internal var job: Job? = null

    val fraction: Float?
        get() = when {
            totalBytes > 0 -> (doneBytes.toFloat() / totalBytes).coerceIn(0f, 1f)
            totalItems > 0 -> (doneItems.toFloat() / totalItems).coerceIn(0f, 1f)
            else -> null
        }
    val active: Boolean get() = status == OpStatus.QUEUED || status == OpStatus.RUNNING || status == OpStatus.WAITING
    val etaSeconds: Long?
        get() {
            if (speed < 64 * 1024 || totalBytes <= 0 || status != OpStatus.RUNNING) return null
            val left = (totalBytes - doneBytes).coerceAtLeast(0)
            val s = left / speed
            return if (s in 1..86_400) s else null
        }
}

/** Bridge between a blocking engine and the observable [Operation]; UI updates are throttled to ~10 Hz. */
class OpScope(private val op: Operation, private val mgr: OperationManager, private val job: Job) : Progress, Conflicts {
    private var lastUi = 0L
    private var lastSpeedAt = SystemClock.elapsedRealtime()
    private var lastSpeedBytes = 0L
    private var ema = 0.0
    private var doneB = 0L
    private var doneI = 0
    private var applyAll: Resolution? = null
    private val noteList = ArrayList<String>()
    var summary: String? = null

    override fun total(bytes: Long, items: Int) { op.totalBytes = bytes; op.totalItems = items }
    override fun current(name: String) { op.current = name }
    override fun bytes(n: Long) { doneB += n; tick() }
    override fun itemDone() { doneI++; tick() }
    override fun note(msg: String) { if (noteList.size < 300) { noteList.add(msg); op.notes = noteList.toList() } }
    override fun check() { job.ensureActive() }

    private fun tick() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastUi < 100) return
        lastUi = now
        op.doneBytes = doneB
        op.doneItems = doneI
        val dt = now - lastSpeedAt
        if (dt >= 1000) {
            val inst = (doneB - lastSpeedBytes) * 1000.0 / dt
            ema = if (ema == 0.0) inst else ema * 0.7 + inst * 0.3
            op.speed = ema.toLong()
            lastSpeedAt = now
            lastSpeedBytes = doneB
        }
    }

    fun flush() { op.doneBytes = doneB; op.doneItems = doneI }

    override fun ask(name: String, targetIsDir: Boolean, sourceIsDir: Boolean): Resolution {
        applyAll?.let { return it }
        val a = mgr.askConflict(op, name, targetIsDir, sourceIsDir, job)
        if (a.applyToAll && a.resolution != Resolution.CANCEL) applyAll = a.resolution
        return a.resolution
    }
}

class OperationManager(private val app: Application, private val settings: () -> AppSettings) {
    val ops = mutableStateListOf<Operation>()
    var conflict by mutableStateOf<ConflictRequest?>(null)
        private set
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var nextId = 1L
    private val lock = Any()

    fun submit(kind: OpKind, title: String, subtitle: String, onDone: (() -> Unit)? = null, body: (OpScope) -> OpResult?): Operation {
        val op = Operation(nextId++, kind, title, subtitle, body)
        op.onDone = onDone
        ops.add(0, op)
        pump()
        return op
    }

    fun cancel(op: Operation) {
        if (op.status == OpStatus.QUEUED) { op.status = OpStatus.CANCELLED; op.message = "Cancelled" } else op.job?.cancel()
    }

    fun retry(op: Operation) { submit(op.kind, op.title, op.subtitle, op.onDone, op.body) }
    fun clearFinished() { ops.removeAll { !it.active } }
    fun answerConflict(a: ConflictAnswer) { conflict?.answer = a }
    val anyActive: Boolean get() = ops.any { it.active }

    private fun pump() {
        val max = settings().parallel.coerceIn(1, 3)
        var running = ops.count { it.status == OpStatus.RUNNING || it.status == OpStatus.WAITING }
        for (op in ops.reversed()) {
            if (running >= max) break
            if (op.status == OpStatus.QUEUED) { start(op); running++ }
        }
        OperationService.sync(app, ops.any { it.active })
    }

    private fun summaryOf(res: OpResult): String {
        val parts = ArrayList<String>()
        parts.add("${res.done} done")
        if (res.skipped > 0) parts.add("${res.skipped} skipped")
        if (res.failures.isNotEmpty()) parts.add("${res.failures.size} failed")
        return parts.joinToString(" · ")
    }

    private fun start(op: Operation) {
        op.status = OpStatus.RUNNING
        op.startedAt = System.currentTimeMillis()
        op.job = scope.launch {
            val sc = OpScope(op, this@OperationManager, coroutineContext[Job]!!)
            var status = OpStatus.SUCCESS
            var msg: String? = null
            try {
                val res = op.body(sc)
                sc.flush()
                if (res != null) {
                    op.failures = res.failures.take(500)
                    msg = sc.summary ?: summaryOf(res)
                    status = if (res.failures.isEmpty()) OpStatus.SUCCESS else if (res.done > 0) OpStatus.PARTIAL else OpStatus.FAILED
                } else {
                    msg = sc.summary
                }
            } catch (e: CancellationException) {
                status = OpStatus.CANCELLED; msg = "Cancelled"
            } catch (e: Throwable) {
                status = OpStatus.FAILED; msg = Errors.friendly(e)
            }
            withContext(NonCancellable + Dispatchers.Main) {
                op.status = status
                op.message = msg
                op.finishedAt = System.currentTimeMillis()
                if (status == OpStatus.SUCCESS || status == OpStatus.PARTIAL) op.onDone?.invoke()
                if (status == OpStatus.CANCELLED || status == OpStatus.FAILED) op.onDone?.invoke()
                pump()
                if (settings().notify && op.finishedAt - op.startedAt > 4000) OperationService.notifyDone(app, op)
            }
        }
    }

    internal fun askConflict(op: Operation, name: String, tDir: Boolean, sDir: Boolean, job: Job): ConflictAnswer {
        synchronized(lock) {
            val req = ConflictRequest(op.title, name, tDir, sDir)
            conflict = req
            op.status = OpStatus.WAITING
            try {
                while (req.answer == null) {
                    Thread.sleep(40)
                    job.ensureActive()
                }
                return req.answer!!
            } finally {
                conflict = null
                if (op.status == OpStatus.WAITING) op.status = OpStatus.RUNNING
            }
        }
    }
}

class OperationService : Service() {
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var loop: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannels(this)
        val first = buildNotification(this, null)
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(ID, first, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else startForeground(ID, first)
        } catch (e: Exception) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (loop == null) {
            loop = scope.launch {
                while (true) {
                    val mgr = (application as ArcvApp).ops
                    val act = mgr.ops.filter { it.active }
                    if (act.isEmpty()) {
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                        break
                    }
                    val n = buildNotification(this@OperationService, act.last())
                    try { NotificationManagerCompat.from(this@OperationService).notify(ID, n) } catch (e: SecurityException) { /* no notification permission */ }
                    delay(500)
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() { scope.cancel(); super.onDestroy() }

    companion object {
        private const val CH_OPS = "ops"
        private const val CH_DONE = "done"
        private const val ID = 1001

        fun sync(ctx: Context, active: Boolean) {
            if (!active) return
            try { ContextCompat.startForegroundService(ctx, Intent(ctx, OperationService::class.java)) } catch (e: Exception) { /* operations keep running in-process */ }
        }

        fun ensureChannels(ctx: Context) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            val a = NotificationChannel(CH_OPS, ctx.getString(R.string.channel_ops), NotificationManager.IMPORTANCE_LOW)
            a.description = ctx.getString(R.string.channel_ops_desc)
            nm.createNotificationChannel(a)
            nm.createNotificationChannel(NotificationChannel(CH_DONE, ctx.getString(R.string.channel_done), NotificationManager.IMPORTANCE_DEFAULT))
        }

        private fun contentIntent(ctx: Context): PendingIntent =
            PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        fun buildNotification(ctx: Context, op: Operation?): Notification {
            val b = NotificationCompat.Builder(ctx, CH_OPS)
                .setSmallIcon(R.drawable.ic_stat_arcv).setOngoing(true).setOnlyAlertOnce(true).setContentIntent(contentIntent(ctx))
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            if (op == null) return b.setContentTitle("ARCV is working…").setProgress(0, 0, true).build()
            val f = op.fraction
            b.setContentTitle(op.title)
            val speed = if (op.speed > 0) " · " + Fmt.speed(op.speed) else ""
            b.setContentText((if (f != null) "${(f * 100).toInt()}%" else "Working…") + speed)
            if (f != null) b.setProgress(100, (f * 100).toInt(), false) else b.setProgress(0, 0, true)
            return b.build()
        }

        fun notifyDone(ctx: Context, op: Operation) {
            try {
                val ok = op.status == OpStatus.SUCCESS
                val n = NotificationCompat.Builder(ctx, CH_DONE).setSmallIcon(R.drawable.ic_stat_arcv)
                    .setContentTitle(if (ok) "${op.kind.label} finished" else "${op.kind.label}: ${op.status.name.lowercase().replaceFirstChar { it.uppercase() }}")
                    .setContentText(op.message ?: op.title).setAutoCancel(true).setContentIntent(contentIntent(ctx)).build()
                NotificationManagerCompat.from(ctx).notify(2000 + (op.id % 500).toInt(), n)
            } catch (e: SecurityException) { /* permission not granted */ }
        }
    }
}

