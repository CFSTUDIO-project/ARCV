package app.arcv.files.ui.kit

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.ThumbnailUtils
import android.os.Build
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import app.arcv.files.core.FileKind
import app.arcv.files.ui.icons.ArcvIcons
import app.arcv.files.ui.theme.Arcv
import app.arcv.files.ui.theme.TagColors
import app.arcv.files.ui.theme.kindColor
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

enum class FolderRole { PLAIN, DOWNLOADS, DOCUMENTS, PICTURES, CAMERA, MOVIES, MUSIC, ANDROID, TRASH, FAVORITE }

fun folderRole(name: String): FolderRole = when (name) {
    "Download", "Downloads" -> FolderRole.DOWNLOADS
    "Documents" -> FolderRole.DOCUMENTS
    "Pictures" -> FolderRole.PICTURES
    "DCIM" -> FolderRole.CAMERA
    "Movies" -> FolderRole.MOVIES
    "Music" -> FolderRole.MUSIC
    "Android" -> FolderRole.ANDROID
    else -> FolderRole.PLAIN
}

private fun DrawScope.line(a: Offset, b: Offset, color: Color, w: Float) = drawLine(color, a, b, strokeWidth = w, cap = StrokeCap.Round)

/** Folder drawn in a 24-unit design box: back plate, tab, front plate, optional role glyph. */
@Composable
fun FolderGlyph(role: FolderRole, size: Dp, modifier: Modifier = Modifier) {
    val c = Arcv.colors
    Canvas(modifier.size(size)) {
        val s = this.size.minDimension / 24f
        withTransform({ scale(s, s, Offset.Zero) }) {
            drawRoundRect(c.folderBack, Offset(2f, 3.6f), Size(9.6f, 5.6f), CornerRadius(1.8f))
            drawRoundRect(c.folderBack, Offset(2f, 5.6f), Size(20f, 14.4f), CornerRadius(2.4f))
            drawRoundRect(c.folderFront, Offset(2f, 8.4f), Size(20f, 11.6f), CornerRadius(2.4f))
            drawLine(Color.White.copy(alpha = 0.22f), Offset(3.6f, 8.9f), Offset(20.4f, 8.9f), 0.7f, StrokeCap.Round)
            val g = Color.White.copy(alpha = 0.88f)
            val w = 1.3f
            val cx = 12f; val cy = 14.4f
            when (role) {
                FolderRole.DOWNLOADS -> { line(Offset(cx, cy - 2.4f), Offset(cx, cy + 1.8f), g, w); line(Offset(cx - 2f, cy), Offset(cx, cy + 2f), g, w); line(Offset(cx + 2f, cy), Offset(cx, cy + 2f), g, w) }
                FolderRole.DOCUMENTS -> { line(Offset(cx - 2f, cy - 1.6f), Offset(cx + 2f, cy - 1.6f), g, w); line(Offset(cx - 2f, cy + 0.2f), Offset(cx + 2f, cy + 0.2f), g, w); line(Offset(cx - 2f, cy + 2f), Offset(cx + 0.8f, cy + 2f), g, w) }
                FolderRole.PICTURES, FolderRole.CAMERA -> { drawCircle(g, 1.2f, Offset(cx + 1.4f, cy - 1.2f)); val p = Path().apply { moveTo(cx - 3f, cy + 2.4f); lineTo(cx - 0.6f, cy - 0.4f); lineTo(cx + 1.2f, cy + 1.4f); lineTo(cx + 2f, cy + 0.6f); lineTo(cx + 3.4f, cy + 2.4f) }; drawPath(p, g, style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
                FolderRole.MOVIES -> { val p = Path().apply { moveTo(cx - 1.4f, cy - 2.2f); lineTo(cx - 1.4f, cy + 2.2f); lineTo(cx + 2.4f, cy); close() }; drawPath(p, g) }
                FolderRole.MUSIC -> { drawCircle(g, 1.4f, Offset(cx - 1.2f, cy + 1.6f)); line(Offset(cx + 0.2f, cy + 1.6f), Offset(cx + 0.2f, cy - 2.4f), g, w); line(Offset(cx + 0.2f, cy - 2.4f), Offset(cx + 2.6f, cy - 1.4f), g, w) }
                FolderRole.ANDROID -> { drawRoundRect(g, Offset(cx - 2.4f, cy - 0.6f), Size(4.8f, 3.4f), CornerRadius(1f)); drawArc(g, 180f, 180f, true, Offset(cx - 2.4f, cy - 2.8f), Size(4.8f, 4.4f)) }
                FolderRole.TRASH -> { line(Offset(cx - 2.4f, cy - 1.6f), Offset(cx + 2.4f, cy - 1.6f), g, w); line(Offset(cx - 1.6f, cy - 1.6f), Offset(cx - 1.2f, cy + 2.4f), g, w); line(Offset(cx + 1.6f, cy - 1.6f), Offset(cx + 1.2f, cy + 2.4f), g, w); line(Offset(cx - 1.2f, cy + 2.4f), Offset(cx + 1.2f, cy + 2.4f), g, w) }
                FolderRole.FAVORITE -> { val p = Path().apply { for (i in 0 until 10) { val r = if (i % 2 == 0) 2.8f else 1.2f; val a = -Math.PI / 2 + i * Math.PI / 5; val px = cx + (r * Math.cos(a)).toFloat(); val py = cy + (r * Math.sin(a)).toFloat(); if (i == 0) moveTo(px, py) else lineTo(px, py) }; close() }; drawPath(p, g) }
                FolderRole.PLAIN -> {}
            }
        }
    }
}

/** Page icon with folded corner, tinted per kind; a small glyph hints the content type. */
@Composable
fun FileGlyph(kind: FileKind, ext: String, size: Dp, modifier: Modifier = Modifier, showLabel: Boolean = size >= 44.dp) {
    val c = Arcv.colors
    val tint = kindColor(kind, c.dark)
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val s = this.size.minDimension / 24f
            withTransform({ scale(s, s, Offset.Zero) }) {
                val page = Path().apply { moveTo(6.2f, 2.6f); lineTo(14.2f, 2.6f); lineTo(19.6f, 8f); lineTo(19.6f, 20.6f); lineTo(6.2f, 20.6f); close() }
                drawPath(page, tint.copy(alpha = if (c.dark) 0.14f else 0.12f))
                drawPath(page, tint, style = Stroke(1.3f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                val fold = Path().apply { moveTo(14.2f, 2.6f); lineTo(14.2f, 8f); lineTo(19.6f, 8f) }
                drawPath(fold, tint, style = Stroke(1.3f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                val sw = 1.25f
                val st = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
                when (kind) {
                    FileKind.ARCHIVE -> {
                        drawLine(tint, Offset(12.9f, 9.6f), Offset(12.9f, 14.4f), sw, StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(1.1f, 1.1f)))
                        drawRoundRect(tint, Offset(11.7f, 14.8f), Size(2.4f, 3.2f), CornerRadius(0.7f))
                    }
                    FileKind.IMAGE -> { drawCircle(tint, 1.1f, Offset(15.6f, 11.4f)); val p = Path().apply { moveTo(8.4f, 18f); lineTo(11.4f, 13.8f); lineTo(13.4f, 16.2f); lineTo(14.8f, 14.8f); lineTo(17.2f, 18f) }; drawPath(p, tint, style = st) }
                    FileKind.VIDEO -> { val p = Path().apply { moveTo(10.8f, 11.2f); lineTo(10.8f, 17.2f); lineTo(15.8f, 14.2f); close() }; drawPath(p, tint) }
                    FileKind.AUDIO -> { drawCircle(tint, 1.6f, Offset(11.2f, 16.8f)); drawLine(tint, Offset(12.8f, 16.8f), Offset(12.8f, 10.8f), sw, StrokeCap.Round); drawLine(tint, Offset(12.8f, 10.8f), Offset(15.6f, 12f), sw, StrokeCap.Round) }
                    FileKind.CODE -> { val a = Path().apply { moveTo(11f, 11.6f); lineTo(8.8f, 14.4f); lineTo(11f, 17.2f) }; val b = Path().apply { moveTo(14.8f, 11.6f); lineTo(17f, 14.4f); lineTo(14.8f, 17.2f) }; drawPath(a, tint, style = st); drawPath(b, tint, style = st) }
                    FileKind.APK -> { val p = Path().apply { moveTo(12.9f, 10.4f); lineTo(16.6f, 12.5f); lineTo(16.6f, 16.5f); lineTo(12.9f, 18.6f); lineTo(9.2f, 16.5f); lineTo(9.2f, 12.5f); close() }; drawPath(p, tint, style = st) }
                    FileKind.SHEET -> { drawRoundRect(tint, Offset(9f, 11f), Size(7.8f, 7f), CornerRadius(0.8f), style = st); drawLine(tint, Offset(9f, 14.5f), Offset(16.8f, 14.5f), sw); drawLine(tint, Offset(12.9f, 11f), Offset(12.9f, 18f), sw) }
                    FileKind.SLIDES -> { drawRoundRect(tint, Offset(8.8f, 11f), Size(8.2f, 5.6f), CornerRadius(0.8f), style = st); drawLine(tint, Offset(12.9f, 16.6f), Offset(12.9f, 18.4f), sw, StrokeCap.Round) }
                    FileKind.DATA -> { drawOval(tint, Offset(9.4f, 10.6f), Size(7f, 3f), style = st); drawLine(tint, Offset(9.4f, 12.1f), Offset(9.4f, 16.8f), sw); drawLine(tint, Offset(16.4f, 12.1f), Offset(16.4f, 16.8f), sw); drawArc(tint, 0f, 180f, false, Offset(9.4f, 15.3f), Size(7f, 3f), style = st) }
                    FileKind.FONT -> { val p = Path().apply { moveTo(9.2f, 18f); lineTo(12.9f, 10.8f); lineTo(16.6f, 18f) }; drawPath(p, tint, style = st); drawLine(tint, Offset(10.6f, 15.6f), Offset(15.2f, 15.6f), sw, StrokeCap.Round) }
                    else -> { drawLine(tint, Offset(9.2f, 11.6f), Offset(16.6f, 11.6f), sw, StrokeCap.Round); drawLine(tint, Offset(9.2f, 14.4f), Offset(16.6f, 14.4f), sw, StrokeCap.Round); drawLine(tint, Offset(9.2f, 17.2f), Offset(13.6f, 17.2f), sw, StrokeCap.Round) }
                }
            }
        }
        if (showLabel && ext.isNotEmpty() && ext.length <= 4) {
            Text(
                ext.uppercase(), color = tint, fontSize = (size.value * 0.15f).sp, fontWeight = FontWeight.Bold, maxLines = 1,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = size * 0.045f, start = size * 0.1f),
            )
        }
    }
}

@Composable
fun KindGlyph(kind: FileKind, ext: String, role: FolderRole, size: Dp, modifier: Modifier = Modifier) {
    if (kind == FileKind.FOLDER) FolderGlyph(role, size, modifier) else FileGlyph(kind, ext, size, modifier)
}

/** Tag dots shown next to names, like Finder's colored tags. */
@Composable
fun TagDots(mask: Int, modifier: Modifier = Modifier) {
    if (mask == 0) return
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
        for (i in TagColors.indices) if ((mask shr i) and 1 == 1) Box(Modifier.size(9.dp).clip(CircleShape).background(TagColors[i]))
    }
}

object Thumbs {
    private val cache = object : LruCache<String, ImageBitmap>(48 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 4
    }
    private val gate = Semaphore(3)

    private fun keyOf(file: File, modified: Long, px: Int): String = "${file.absolutePath}|$modified|$px"

    /** Memory cache only: no disk access, so it is safe to call while composing. */
    fun peek(file: File, modified: Long, px: Int): ImageBitmap? = cache.get(keyOf(file, modified, px))

    suspend fun load(ctx: Context, file: File, kind: FileKind, modified: Long, px: Int): ImageBitmap? {
        val key = keyOf(file, modified, px)
        cache.get(key)?.let { return it }
        val bmp = withContext(Dispatchers.IO) {
            gate.withPermit {
                try {
                    when (kind) {
                        FileKind.IMAGE -> image(file, px)
                        FileKind.VIDEO -> video(file, px)
                        FileKind.APK -> apkIcon(ctx, file, px)
                        else -> null
                    }?.also { it.prepareToDraw() } // upload to the GPU now, not during the first frame
                } catch (e: Throwable) { null }
            }
        } ?: return null
        val ib = bmp.asImageBitmap()
        cache.put(key, ib)
        return ib
    }

    // Android 10+ reads the embedded camera thumbnail (and honours rotation), which is far faster than decoding the photo.
    private fun image(f: File, px: Int): Bitmap? {
        if (Build.VERSION.SDK_INT >= 29) try { return ThumbnailUtils.createImageThumbnail(f, android.util.Size(px, px), null) } catch (e: Exception) { }
        return decode(f, px)
    }

    private fun video(f: File, px: Int): Bitmap? {
        if (Build.VERSION.SDK_INT >= 29) try { return ThumbnailUtils.createVideoThumbnail(f, android.util.Size(px, px), null) } catch (e: Exception) { }
        return frame(f, px)
    }

    private fun decode(f: File, px: Int): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.absolutePath, o)
        if (o.outWidth <= 0) return null
        var sample = 1
        while (o.outWidth / (sample * 2) >= px && o.outHeight / (sample * 2) >= px) sample *= 2
        val o2 = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeFile(f.absolutePath, o2)
    }

    private fun frame(f: File, px: Int): Bitmap? {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(f.absolutePath)
            val b = r.getFrameAtTime(1_000_000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: r.getFrameAtTime(0)
            if (b != null && b.width > px * 2) Bitmap.createScaledBitmap(b, px, (px * b.height.toFloat() / b.width).toInt().coerceAtLeast(1), true) else b
        } finally { try { r.release() } catch (e: Exception) { } }
    }

    private fun apkIcon(ctx: Context, f: File, px: Int): Bitmap? {
        val pm = ctx.packageManager
        val info = pm.getPackageArchiveInfo(f.absolutePath, 0) ?: return null
        val ai = info.applicationInfo ?: return null
        ai.sourceDir = f.absolutePath
        ai.publicSourceDir = f.absolutePath
        return ai.loadIcon(pm).toBitmap(px, px)
    }
}

/** Real thumbnail when available (images, videos, APKs); the kind glyph otherwise. */
@Composable
fun ItemGlyph(file: File?, kind: FileKind, ext: String, role: FolderRole, size: Dp, thumbs: Boolean, modifier: Modifier = Modifier, modified: Long = 0L) {
    val ctx = LocalContext.current
    val px = with(LocalDensity.current) { size.roundToPx() }.coerceAtLeast(48)
    val source = file?.takeIf { thumbs && (kind == FileKind.IMAGE || kind == FileKind.VIDEO || kind == FileKind.APK) && ext != "svg" }
    // Start from the cache so a row scrolled back into view shows its picture at once, without a flash of the icon.
    var bmp by remember(source?.absolutePath, modified, px) { mutableStateOf(source?.let { Thumbs.peek(it, modified, px) }) }
    if (source != null && bmp == null) LaunchedEffect(source.absolutePath, modified, px) { bmp = Thumbs.load(ctx, source, kind, modified, px) }
    val b = bmp
    if (b != null) {
        val c = Arcv.colors
        Box(modifier.size(size).clip(RoundedCornerShape(size * 0.16f)).background(c.elevated).border(1.dp, c.border, RoundedCornerShape(size * 0.16f))) {
            Image(bitmap = b, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            if (kind == FileKind.VIDEO) Box(Modifier.align(Alignment.BottomEnd).padding(3.dp).size(size * 0.3f).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) { Ico(ArcvIcons.Video, Color.White, size * 0.18f) }
        }
    } else KindGlyph(kind, ext, role, size, modifier)
}
