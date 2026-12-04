package de.dateimanager.app.data

import android.webkit.MimeTypeMap

enum class Kategorie(val titel: String, val symbol: String) {
    ALLE("Alle", "🗂️"),
    PDF("PDF", "📕"),
    BILD("Bilder", "🖼️"),
    VIDEO("Videos", "🎬"),
    AUDIO("Audio", "🎵"),
    DOKUMENT("Dokumente", "📄"),
    TABELLE("Tabellen", "📊"),
    PRAESENTATION("Präsentationen", "📽️"),
    TEXT("Text & Code", "📝"),
    ARCHIV("Archive", "🗜️"),
    APK("Apps", "📦"),
    SONSTIGE("Sonstige", "📁");

    companion object {
        private val nachEndung: Map<String, Kategorie> = buildMap {
            fun setze(k: Kategorie, vararg e: String) = e.forEach { put(it, k) }
            setze(PDF, "pdf")
            setze(BILD, "jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif", "svg", "ico", "tif", "tiff", "avif")
            setze(VIDEO, "mp4", "mkv", "webm", "3gp", "mov", "avi", "m4v", "ts", "wmv")
            setze(AUDIO, "mp3", "wav", "ogg", "oga", "opus", "m4a", "aac", "flac", "amr", "mid", "midi", "wma")
            setze(DOKUMENT, "doc", "docx", "odt", "rtf", "pages", "epub")
            setze(TABELLE, "xls", "xlsx", "ods", "csv", "tsv", "numbers")
            setze(PRAESENTATION, "ppt", "pptx", "odp", "key")
            setze(
                TEXT, "txt", "md", "markdown", "json", "xml", "html", "htm", "css", "js", "ts", "kt", "kts",
                "java", "py", "c", "cpp", "h", "cs", "go", "rs", "swift", "php", "rb", "sh", "bat", "log",
                "ini", "cfg", "conf", "yml", "yaml", "toml", "sql", "gradle", "properties", "srt", "vtt", "ics", "vcf"
            )
            setze(ARCHIV, "zip", "rar", "7z", "tar", "gz", "tgz", "bz2", "xz")
            setze(APK, "apk", "apks", "xapk")
            // "ts" ist meist Video-Stream; Video gewinnt
            put("ts", VIDEO)
        }

        fun von(name: String, mime: String?): Kategorie {
            nachEndung[endung(name)]?.let { return it }
            val m = mime?.lowercase() ?: return SONSTIGE
            return when {
                m == "application/pdf" -> PDF
                m.startsWith("image/") -> BILD
                m.startsWith("video/") -> VIDEO
                m.startsWith("audio/") -> AUDIO
                m.startsWith("text/") || m.contains("json") || m.contains("xml") -> TEXT
                m.contains("spreadsheet") || m.contains("excel") -> TABELLE
                m.contains("presentation") || m.contains("powerpoint") -> PRAESENTATION
                m.contains("word") || m.contains("opendocument.text") -> DOKUMENT
                m.contains("zip") || m.contains("compressed") || m.contains("archive") -> ARCHIV
                m == "application/vnd.android.package-archive" -> APK
                else -> SONSTIGE
            }
        }
    }
}

fun endung(name: String): String =
    if (name.contains('.')) name.substringAfterLast('.').lowercase() else ""

fun mimeVon(name: String): String {
    val e = endung(name)
    if (e.isEmpty()) return "application/octet-stream"
    MimeTypeMap.getSingleton().getMimeTypeFromExtension(e)?.let { return it }
    return when (e) {
        "md", "markdown", "log", "ini", "cfg", "conf", "yml", "yaml", "toml", "kt", "kts",
        "gradle", "properties", "sh", "bat", "py", "rs", "go", "swift", "cs" -> "text/plain"
        "json" -> "application/json"
        "heic", "heif" -> "image/heif"
        "opus" -> "audio/ogg"
        "apk" -> "application/vnd.android.package-archive"
        else -> "application/octet-stream"
    }
}

/** Welche eingebaute Ansicht passt? */
enum class Ansicht { TEXT, BILD, PDF, VIDEO, AUDIO, INFO }

fun ansichtFuer(name: String, mime: String): Ansicht {
    val e = endung(name)
    val m = mime.lowercase()
    return when {
        e == "pdf" || m == "application/pdf" -> Ansicht.PDF
        e == "svg" || m == "image/svg+xml" -> Ansicht.TEXT
        e in setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif", "avif") || m.startsWith("image/") -> Ansicht.BILD
        m.startsWith("video/") || Kategorie.von(name, null) == Kategorie.VIDEO -> Ansicht.VIDEO
        m.startsWith("audio/") || Kategorie.von(name, null) == Kategorie.AUDIO -> Ansicht.AUDIO
        Kategorie.von(name, null) == Kategorie.TEXT || e == "csv" || e == "tsv" -> Ansicht.TEXT
        m.startsWith("text/") || m.contains("json") || m.endsWith("/xml") || m.contains("javascript") -> Ansicht.TEXT
        else -> Ansicht.INFO
    }
}

