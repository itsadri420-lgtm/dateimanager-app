package de.dateimanager.app.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.LruCache
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.exifinterface.media.ExifInterface
import de.dateimanager.app.MainActivity
import de.dateimanager.app.data.Eintrag
import de.dateimanager.app.data.Kategorie
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val DE = Locale.GERMANY

fun groesseText(bytes: Long): String = when {
    bytes < 0 -> "–"
    bytes < 1024 -> "$bytes B"
    bytes < 1024L * 1024 -> String.format(DE, "%.0f KB", bytes / 1024.0)
    bytes < 1024L * 1024 * 1024 -> String.format(DE, "%.1f MB", bytes / 1048576.0)
    else -> String.format(DE, "%.2f GB", bytes / 1073741824.0)
}

fun uhrzeit(ms: Long): String = SimpleDateFormat("HH:mm", DE).format(Date(ms))

fun datumZeit(ms: Long): String = SimpleDateFormat("dd.MM.yyyy, HH:mm 'Uhr'", DE).format(Date(ms))

/** Überschrift für die Datumsgruppen in der Liste. */
fun tagTitel(ms: Long): String {
    val heute = Calendar.getInstance()
    val tag = Calendar.getInstance().apply { timeInMillis = ms }
    fun gleich(a: Calendar, b: Calendar) =
        a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
    if (gleich(heute, tag)) return "Heute"
    val gestern = (heute.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
    if (gleich(gestern, tag)) return "Gestern"
    val muster = if (heute.get(Calendar.YEAR) == tag.get(Calendar.YEAR)) "EEEE, d. MMMM" else "d. MMMM yyyy"
    return SimpleDateFormat(muster, DE).format(Date(ms))
}

fun zeitText(ms: Int): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}

/** Kleine Vorschaubilder für die Liste (Bilder, Videos, PDFs). */
object Vorschaubilder {
    private val cache = LruCache<String, ImageBitmap>(120)

    fun schluessel(e: Eintrag) = e.datei.path + "|" + e.geaendert

    fun ausCache(e: Eintrag): ImageBitmap? = cache.get(schluessel(e))

    fun laden(e: Eintrag): ImageBitmap? {
        cache.get(schluessel(e))?.let { return it }
        val roh: Bitmap? = try {
            when (e.kategorie) {
                Kategorie.BILD -> bildKlein(e.datei.path, 200)
                Kategorie.VIDEO -> videoBild(e.datei.path)
                Kategorie.PDF -> pdfSeite1(e)
                else -> null
            }
        } catch (t: Throwable) {
            null
        }
        val b = roh ?: return null
        val bild = b.asImageBitmap()
        cache.put(schluessel(e), bild)
        return bild
    }

    private fun bildKlein(pfad: String, ziel: Int): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(pfad, o)
        if (o.outWidth <= 0) return null
        var s = 1
        while (o.outWidth / (s * 2) >= ziel && o.outHeight / (s * 2) >= ziel) s *= 2
        val b = BitmapFactory.decodeFile(pfad, BitmapFactory.Options().apply { inSampleSize = s }) ?: return null
        return exifDrehen(b, try { ExifInterface(pfad) } catch (_: Exception) { null })
    }

    private fun videoBild(pfad: String): Bitmap? {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(pfad)
            val b = r.getFrameAtTime(1_000_000) ?: return null
            val f = 200f / maxOf(b.width, b.height)
            return if (f < 1f) Bitmap.createScaledBitmap(b, (b.width * f).toInt().coerceAtLeast(1), (b.height * f).toInt().coerceAtLeast(1), true) else b
        } finally {
            try { r.release() } catch (_: Exception) { }
        }
    }

    private fun pdfSeite1(e: Eintrag): Bitmap? {
        ParcelFileDescriptor.open(e.datei, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            PdfRenderer(fd).use { r ->
                if (r.pageCount == 0) return null
                r.openPage(0).use { p ->
                    val w = 160
                    val h = (w * p.height / p.width.coerceAtLeast(1)).coerceIn(1, 400)
                    val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    b.eraseColor(Color.WHITE)
                    p.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    return b
                }
            }
        }
    }
}

/** Dreht ein Bild so, wie die Kamera es in den EXIF-Daten vermerkt hat. */
fun exifDrehen(b: Bitmap, exif: ExifInterface?): Bitmap {
    val o = exif?.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        ?: ExifInterface.ORIENTATION_NORMAL
    val m = Matrix()
    when (o) {
        ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
        ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
        ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
        ExifInterface.ORIENTATION_TRANSPOSE -> { m.postRotate(90f); m.postScale(-1f, 1f) }
        ExifInterface.ORIENTATION_TRANSVERSE -> { m.postRotate(270f); m.postScale(-1f, 1f) }
        else -> return b
    }
    return Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true)
}

/** Teilen / Öffnen mit anderen Apps (WhatsApp, Mail, Word, Drive …). */
object Aktionen {
    fun teilen(ctx: Context, uri: Uri, mime: String, name: String): Boolean {
        val i = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, name)
            clipData = ClipData.newUri(ctx.contentResolver, name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return starten(ctx, Intent.createChooser(i, "„$name“ teilen"))
    }

    fun mitAndererApp(ctx: Context, uri: Uri, mime: String, name: String): Boolean {
        val i = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
        val c = Intent.createChooser(i, "„$name“ öffnen mit").apply {
            putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(ComponentName(ctx, MainActivity::class.java)))
        }
        return starten(ctx, c)
    }

    private fun starten(ctx: Context, i: Intent): Boolean = try {
        if (ctx !is Activity) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(i)
        true
    } catch (e: ActivityNotFoundException) {
        false
    }
}

/** Speicherort-Dialog von Android: Name + Dateityp vorgeben, Nutzer wählt Ordner. */
class ExportVertrag : ActivityResultContract<Pair<String, String>, Uri?>() {
    override fun createIntent(context: Context, input: Pair<String, String>): Intent =
        Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType(input.second)
            .putExtra(Intent.EXTRA_TITLE, input.first)

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? =
        if (resultCode == Activity.RESULT_OK) intent?.data else null
}


