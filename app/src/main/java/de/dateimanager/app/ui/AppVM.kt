package de.dateimanager.app.ui

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.dateimanager.app.data.Bibliothek
import de.dateimanager.app.data.Eintrag
import de.dateimanager.app.data.Kategorie
import de.dateimanager.app.data.Quelle
import de.dateimanager.app.data.alsQuelle
import de.dateimanager.app.data.mimeVon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Sortierung(val titel: String) {
    NEU("Neueste zuerst"),
    ALT("Älteste zuerst"),
    NAME("Name A–Z"),
    GROESSE("Größte zuerst")
}

class AppVM(app: Application) : AndroidViewModel(app) {

    val bib = Bibliothek(app)

    var dateien by mutableStateOf(listOf<Eintrag>()); private set
    var suche by mutableStateOf("")
    var kategorie by mutableStateOf(Kategorie.ALLE)
    var sortierung by mutableStateOf(Sortierung.NEU)
    var offen by mutableStateOf<Quelle?>(null); private set
    var meldung by mutableStateOf<String?>(null)
    var arbeitet by mutableStateOf(false); private set

    init {
        neuLaden()
    }

    fun neuLaden() {
        viewModelScope.launch {
            dateien = withContext(Dispatchers.IO) { bib.liste() }
        }
    }

    /** Suche + Kategorie + Sortierung anwenden. */
    fun gefiltert(): List<Eintrag> {
        val s = suche.trim()
        val basis = dateien.filter {
            (kategorie == Kategorie.ALLE || it.kategorie == kategorie) &&
                (s.isEmpty() || it.name.contains(s, ignoreCase = true))
        }
        return when (sortierung) {
            Sortierung.NEU -> basis.sortedByDescending { it.geaendert }
            Sortierung.ALT -> basis.sortedBy { it.geaendert }
            Sortierung.NAME -> basis.sortedBy { it.name.lowercase() }
            Sortierung.GROESSE -> basis.sortedByDescending { it.groesse }
        }
    }

    /** Anzahl pro Kategorie (berücksichtigt die Suche). */
    fun anzahlen(): Map<Kategorie, Int> {
        val s = suche.trim()
        val treffer = dateien.filter { s.isEmpty() || it.name.contains(s, ignoreCase = true) }
        val m = treffer.groupingBy { it.kategorie }.eachCount().toMutableMap()
        m[Kategorie.ALLE] = treffer.size
        return m
    }

    private fun arbeite(block: suspend () -> Unit) {
        viewModelScope.launch {
            arbeitet = true
            try {
                block()
            } catch (e: OutOfMemoryError) {
                meldung = "Nicht genug Speicher für diese Datei"
            } catch (e: SecurityException) {
                meldung = "Kein Zugriff auf diese Datei"
            } catch (e: Exception) {
                meldung = e.message ?: "Unbekannter Fehler"
            } finally {
                arbeitet = false
            }
        }
    }

    fun importieren(uris: List<Uri>) {
        if (uris.isEmpty()) return
        arbeite {
            var ok = 0
            var fehler = 0
            withContext(Dispatchers.IO) {
                uris.forEach {
                    try {
                        bib.importieren(it, getApplication<Application>().contentResolver.getType(it))
                        ok++
                    } catch (e: Exception) {
                        fehler++
                    }
                }
            }
            neuLaden()
            kategorie = Kategorie.ALLE
            sortierung = Sortierung.NEU
            meldung = when {
                fehler == 0 && ok == 1 -> "Datei gespeichert ✓"
                fehler == 0 -> "$ok Dateien gespeichert ✓"
                ok == 0 -> "Speichern fehlgeschlagen"
                else -> "$ok gespeichert, $fehler fehlgeschlagen"
            }
        }
    }

    fun textAblegen(text: String) = arbeite {
        val f = withContext(Dispatchers.IO) { bib.textAblegen(text) }
        neuLaden()
        meldung = "Als ${f.name} gespeichert ✓"
    }

    /** Datei, die eine andere App mit "Öffnen mit …" geschickt hat. */
    fun externOeffnen(uri: Uri, mimeHinweis: String?, bearbeiten: Boolean) = arbeite {
        val (name, groesse) = withContext(Dispatchers.IO) { bib.info(uri) }
        val cr = getApplication<Application>().contentResolver
        val mime = mimeHinweis?.takeIf { it != "*/*" && it != "application/octet-stream" }
            ?: runCatching { cr.getType(uri) }.getOrNull()
            ?: mimeVon(name)
        offen = Quelle(uri, name, mime, null, groesse, bearbeiten)
    }

    fun oeffnen(e: Eintrag) {
        offen = e.alsQuelle()
    }

    fun schliessen() {
        offen = null
        neuLaden()
    }

    /** Fremde Datei dauerhaft in der eigenen Bibliothek ablegen. */
    fun inBibliothekSpeichern(q: Quelle) = arbeite {
        val f = withContext(Dispatchers.IO) { bib.importieren(q.uri, q.mime) }
        neuLaden()
        offen = bib.eintrag(f).alsQuelle()
        meldung = "In Bibliothek gespeichert ✓"
    }

    /** Geänderten Inhalt speichern. Klappt das Original nicht, wird eine Kopie angelegt. */
    fun inhaltSpeichern(q: Quelle, inhalt: ByteArray, fertig: () -> Unit) = arbeite {
        try {
            withContext(Dispatchers.IO) { bib.schreiben(q, inhalt) }
            meldung = "Gespeichert ✓"
        } catch (e: Exception) {
            val f = withContext(Dispatchers.IO) { bib.neueDatei(q.name, inhalt) }
            offen = bib.eintrag(f).alsQuelle()
            meldung = "Original ist schreibgeschützt – als Kopie „${f.name}“ in der Bibliothek gespeichert"
        }
        neuLaden()
        fertig()
    }

    fun alsKopieSpeichern(q: Quelle, inhalt: ByteArray, fertig: () -> Unit) = arbeite {
        val f = withContext(Dispatchers.IO) { bib.neueDatei(q.name, inhalt) }
        neuLaden()
        offen = bib.eintrag(f).alsQuelle()
        meldung = "Kopie „${f.name}“ gespeichert ✓"
        fertig()
    }

    fun neueTextdatei(name: String) = arbeite {
        val n = name.trim().ifBlank { "Notiz" }.let { if (it.contains('.')) it else "$it.txt" }
        val f = withContext(Dispatchers.IO) { bib.neueDatei(n, ByteArray(0)) }
        neuLaden()
        offen = bib.eintrag(f).alsQuelle()
    }

    fun umbenennen(e: Eintrag, neu: String) = arbeite {
        val f = withContext(Dispatchers.IO) { bib.umbenennen(e.datei, neu) }
        if (offen?.datei == e.datei) offen = bib.eintrag(f).alsQuelle()
        neuLaden()
        meldung = "Umbenannt ✓"
    }

    fun loeschen(e: Eintrag) = arbeite {
        withContext(Dispatchers.IO) { bib.loeschen(e.datei) }
        if (offen?.datei == e.datei) offen = null
        neuLaden()
        meldung = "„${e.name}“ gelöscht"
    }

    /** Kopie in einen frei wählbaren Ordner (Downloads, Google Drive …) schreiben. */
    fun exportieren(von: Uri, nach: Uri) = arbeite {
        withContext(Dispatchers.IO) { bib.kopieren(von, nach) }
        meldung = "Exportiert ✓"
    }

    /** URI, die man anderen Apps geben darf. */
    suspend fun teilbareUri(q: Quelle): Uri = withContext(Dispatchers.IO) {
        val f = q.datei ?: bib.cacheKopie(q.uri, q.name)
        bib.teilUri(f)
    }
}

