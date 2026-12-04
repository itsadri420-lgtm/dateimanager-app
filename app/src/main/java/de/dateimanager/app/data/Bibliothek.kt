package de.dateimanager.app.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class Eintrag(
    val datei: File,
    val name: String,
    val groesse: Long,
    val geaendert: Long,
    val kategorie: Kategorie,
    val mime: String
)

/** Eine geöffnete Datei – entweder aus der Bibliothek (datei != null) oder von einer anderen App. */
data class Quelle(
    val uri: Uri,
    val name: String,
    val mime: String,
    val datei: File?,
    val groesse: Long,
    val bearbeitbar: Boolean
)

fun Eintrag.alsQuelle() = Quelle(Uri.fromFile(datei), name, mime, datei, groesse, true)

/** Die eigene Ablage der App: alle gespeicherten Dateien liegen sicher im App-Speicher. */
class Bibliothek(private val ctx: Context) {

    val ordner: File = File(ctx.filesDir, "bibliothek").apply { mkdirs() }

    fun liste(): List<Eintrag> =
        (ordner.listFiles() ?: emptyArray())
            .filter { it.isFile && !it.name.startsWith(".") }
            .map { eintrag(it) }

    fun eintrag(f: File): Eintrag {
        val mime = mimeVon(f.name)
        return Eintrag(f, f.name, f.length(), f.lastModified(), Kategorie.von(f.name, mime), mime)
    }

    /** Name und Größe einer fremden Datei (content://) ermitteln. */
    fun info(uri: Uri): Pair<String, Long> {
        var name: String? = null
        var groesse = -1L
        if (uri.scheme == "file") {
            val f = File(uri.path ?: "")
            return f.name.ifBlank { "Datei" } to f.length()
        }
        try {
            ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val n = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val s = c.getColumnIndex(OpenableColumns.SIZE)
                    if (n >= 0 && !c.isNull(n)) name = c.getString(n)
                    if (s >= 0 && !c.isNull(s)) groesse = c.getLong(s)
                }
            }
        } catch (_: Exception) {
        }
        val roh = name ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Datei"
        return sicher(roh) to groesse
    }

    /** Kopiert eine fremde Datei in die Bibliothek. */
    fun importieren(uri: Uri, mimeHinweis: String? = null): File {
        var (name, _) = info(uri)
        if (endung(name).isEmpty() && mimeHinweis != null) {
            android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeHinweis)?.let { name = "$name.$it" }
        }
        val ziel = frei(name)
        val tmp = File(ordner, ".import-${System.nanoTime()}")
        try {
            val ein = ctx.contentResolver.openInputStream(uri)
                ?: throw FileNotFoundException("Datei kann nicht gelesen werden")
            ein.use { i -> tmp.outputStream().use { o -> i.copyTo(o, 64 * 1024) } }
            if (!tmp.renameTo(ziel)) throw IOException("Speichern fehlgeschlagen")
            ziel.setLastModified(System.currentTimeMillis())
            return ziel
        } finally {
            if (tmp.exists()) tmp.delete()
        }
    }

    fun neueDatei(name: String, inhalt: ByteArray): File {
        val ziel = frei(sicher(name))
        schreibeSicher(ziel, inhalt)
        return ziel
    }

    fun textAblegen(text: String): File {
        val stempel = SimpleDateFormat("dd.MM.yyyy HH-mm", Locale.GERMANY).format(Date())
        return neueDatei("Text $stempel.txt", text.toByteArray())
    }

    fun umbenennen(f: File, neuerName: String): File {
        val n = sicher(neuerName.trim())
        if (n.isBlank()) throw IOException("Name darf nicht leer sein")
        if (n == f.name) return f
        val ziel = File(ordner, n)
        if (ziel.exists()) throw IOException("Eine Datei mit diesem Namen gibt es schon")
        if (!f.renameTo(ziel)) throw IOException("Umbenennen fehlgeschlagen")
        return ziel
    }

    fun loeschen(f: File) {
        if (!f.delete() && f.exists()) throw IOException("Löschen fehlgeschlagen")
    }

    /** URI, die andere Apps (WhatsApp usw.) lesen dürfen. */
    fun teilUri(f: File): Uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", f)

    /** Fremde Datei in den Cache kopieren, damit sie sicher geteilt werden kann. */
    fun cacheKopie(uri: Uri, name: String): File {
        val ordner = File(ctx.cacheDir, "teilen").apply { mkdirs() }
        ordner.listFiles()?.forEach { if (System.currentTimeMillis() - it.lastModified() > 86_400_000L) it.delete() }
        val ziel = File(ordner, sicher(name))
        val ein = ctx.contentResolver.openInputStream(uri) ?: throw FileNotFoundException("Datei kann nicht gelesen werden")
        ein.use { i -> ziel.outputStream().use { o -> i.copyTo(o) } }
        return ziel
    }

    fun kopieren(von: Uri, nach: Uri) {
        val ein = ctx.contentResolver.openInputStream(von) ?: throw FileNotFoundException("Quelle nicht lesbar")
        val aus = ctx.contentResolver.openOutputStream(nach, "w") ?: throw FileNotFoundException("Ziel nicht beschreibbar")
        ein.use { i -> aus.use { o -> i.copyTo(o, 64 * 1024) } }
    }

    /** Inhalt in Bibliotheksdatei oder fremde Datei schreiben. */
    fun schreiben(q: Quelle, inhalt: ByteArray) {
        val f = q.datei
        if (f != null) {
            schreibeSicher(f, inhalt)
            return
        }
        val versuch = try {
            ctx.contentResolver.openOutputStream(q.uri, "wt")
        } catch (e: IllegalArgumentException) {
            ctx.contentResolver.openOutputStream(q.uri, "w")
        } catch (e: FileNotFoundException) {
            ctx.contentResolver.openOutputStream(q.uri, "w")
        }
        val aus = versuch ?: throw IOException("Datei ist schreibgeschützt")
        aus.use { it.write(inhalt) }
    }

    fun lesen(uri: Uri, maxBytes: Long): ByteArray {
        val ein = ctx.contentResolver.openInputStream(uri) ?: throw FileNotFoundException("Datei kann nicht gelesen werden")
        ein.use { i ->
            val puffer = java.io.ByteArrayOutputStream()
            val b = ByteArray(64 * 1024)
            var gesamt = 0L
            while (true) {
                val n = i.read(b)
                if (n < 0) break
                gesamt += n
                if (gesamt > maxBytes) throw IOException("Datei ist zu groß für den Editor")
                puffer.write(b, 0, n)
            }
            return puffer.toByteArray()
        }
    }

    /** Erst in Temp-Datei schreiben, dann ersetzen – so geht bei Abstürzen nichts kaputt. */
    private fun schreibeSicher(ziel: File, inhalt: ByteArray) {
        val tmp = File(ziel.parentFile, ".tmp-${System.nanoTime()}")
        tmp.writeBytes(inhalt)
        if (!tmp.renameTo(ziel)) {
            tmp.delete()
            throw IOException("Speichern fehlgeschlagen")
        }
        ziel.setLastModified(System.currentTimeMillis())
    }

    private fun frei(name: String): File {
        val n = sicher(name).ifBlank { "Datei" }
        var f = File(ordner, n)
        if (!f.exists()) return f
        val e = endung(n)
        val basis = if (e.isEmpty()) n else n.dropLast(e.length + 1)
        var i = 2
        while (f.exists()) {
            f = File(ordner, if (e.isEmpty()) "$basis ($i)" else "$basis ($i).$e")
            i++
        }
        return f
    }

    private fun sicher(name: String): String =
        name.replace(Regex("[/\\\\:*?\"<>|\\u0000]"), "_").trim().trimStart('.').take(150)
}


