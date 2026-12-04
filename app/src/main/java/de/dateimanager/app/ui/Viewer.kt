@file:OptIn(ExperimentalMaterial3Api::class)

package de.dateimanager.app.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.dateimanager.app.data.Ansicht
import de.dateimanager.app.data.Kategorie
import de.dateimanager.app.data.Quelle
import de.dateimanager.app.data.ansichtFuer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun Viewer(vm: AppVM, q: Quelle) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var erzwungen by remember(q.uri) { mutableStateOf<Ansicht?>(null) }
    val ansicht = erzwungen ?: ansichtFuer(q.name, q.mime)
    var ungespeichert by remember(q.uri) { mutableStateOf(false) }
    var fragen by remember { mutableStateOf(false) }
    var menue by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf(false) }

    val exportieren = rememberLauncherForActivityResult(ExportVertrag()) { ziel ->
        if (ziel != null) vm.exportieren(q.uri, ziel)
    }

    fun zurueck() {
        if (ungespeichert) fragen = true else vm.schliessen()
    }
    BackHandler(enabled = ungespeichert) { fragen = true }

    fun teilen() = scope.launch {
        try {
            if (!Aktionen.teilen(ctx, vm.teilbareUri(q), q.mime, q.name)) vm.meldung = "Keine App zum Teilen gefunden"
        } catch (e: Exception) {
            vm.meldung = "Teilen fehlgeschlagen: ${e.message}"
        }
    }

    fun andereApp() = scope.launch {
        try {
            if (!Aktionen.mitAndererApp(ctx, vm.teilbareUri(q), q.mime, q.name)) vm.meldung = "Keine passende App gefunden"
        } catch (e: Exception) {
            vm.meldung = "Öffnen fehlgeschlagen: ${e.message}"
        }
    }

    Scaffold(
        containerColor = Farben.hintergrund,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Farben.flaeche),
                navigationIcon = {
                    IconButton(onClick = { zurueck() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück") }
                },
                title = {
                    Column {
                        Text(q.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 17.sp)
                        Text(
                            (if (q.datei == null) "Extern · " else "Bibliothek · ") + groesseText(q.groesse) +
                                if (ungespeichert) " · geändert" else "",
                            fontSize = 12.sp, color = if (ungespeichert) Farben.akzent else Farben.leise
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { teilen() }) { Icon(Icons.Default.Share, "Teilen", tint = Farben.akzent) }
                    Box {
                        IconButton(onClick = { menue = true }) { Icon(Icons.Default.MoreVert, "Mehr") }
                        DropdownMenu(expanded = menue, onDismissRequest = { menue = false }) {
                            DropdownMenuItem(text = { Text("Mit anderer App öffnen") }, onClick = { menue = false; andereApp() })
                            if (q.datei == null) {
                                DropdownMenuItem(text = { Text("In Bibliothek speichern") }, onClick = {
                                    menue = false; vm.inBibliothekSpeichern(q)
                                })
                            }
                            DropdownMenuItem(text = { Text("Exportieren (Ordner wählen)") }, onClick = {
                                menue = false; exportieren.launch(q.name to q.mime)
                            })
                            if (ansicht != Ansicht.TEXT) {
                                DropdownMenuItem(text = { Text("Als Text öffnen") }, onClick = {
                                    menue = false; erzwungen = Ansicht.TEXT
                                })
                            }
                            DropdownMenuItem(text = { Text("Dateiinfo") }, onClick = { menue = false; info = true })
                        }
                    }
                }
            )
        }
    ) { pad ->
        Box(
            Modifier
                .padding(pad)
                .fillMaxSize()
        ) {
            when (ansicht) {
                Ansicht.TEXT -> TextEditor(vm, q) { ungespeichert = it }
                Ansicht.BILD -> BildAnsicht(vm, q) { ungespeichert = it }
                Ansicht.PDF -> PdfAnsicht(vm, q) { andereApp() }
                Ansicht.VIDEO -> VideoAnsicht(q) { andereApp() }
                Ansicht.AUDIO -> AudioAnsicht(q)
                Ansicht.INFO -> InfoAnsicht(q, { andereApp() }, { teilen() }, { erzwungen = Ansicht.TEXT })
            }
        }
    }

    if (fragen) {
        AlertDialog(
            onDismissRequest = { fragen = false },
            title = { Text("Änderungen verwerfen?") },
            text = { Text("Du hast ungespeicherte Änderungen. Ohne Speichern gehen sie verloren.") },
            confirmButton = {
                TextButton(onClick = { fragen = false; ungespeichert = false; vm.schliessen() }) {
                    Text("Verwerfen", color = Farben.gefahr)
                }
            },
            dismissButton = { TextButton(onClick = { fragen = false }) { Text("Weiter bearbeiten") } }
        )
    }
    if (info) {
        val k = Kategorie.von(q.name, q.mime)
        AlertDialog(
            onDismissRequest = { info = false },
            title = { Text("Dateiinfo") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    InfoZeile("Name", q.name)
                    InfoZeile("Kategorie", "${k.symbol} ${k.titel}")
                    InfoZeile("Typ", q.mime)
                    InfoZeile("Größe", groesseText(q.groesse))
                    q.datei?.let { InfoZeile("Geändert", datumZeit(it.lastModified())) }
                    InfoZeile("Ort", if (q.datei != null) "Bibliothek dieser App" else "Andere App / Speicher")
                }
            },
            confirmButton = { TextButton(onClick = { info = false }) { Text("OK") } }
        )
    }
}

@Composable
private fun InfoZeile(titel: String, wert: String) {
    Column {
        Text(titel, fontSize = 12.sp, color = Farben.leise)
        Text(wert, fontSize = 15.sp)
    }
}

@Composable
fun Laden() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

@Composable
fun FehlerAnzeige(text: String, knopf: String? = null, onKnopf: () -> Unit = {}) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("⚠️", fontSize = 48.sp)
        Spacer(Modifier.height(12.dp))
        Text(text, textAlign = TextAlign.Center)
        if (knopf != null) {
            Spacer(Modifier.height(16.dp))
            Button(onClick = onKnopf) { Text(knopf) }
        }
    }
}

private const val MAX_TEXT = 2L * 1024 * 1024

@Composable
private fun TextEditor(vm: AppVM, q: Quelle, onGeaendert: (Boolean) -> Unit) {
    var text by remember(q.uri) { mutableStateOf<String?>(null) }
    var original by remember(q.uri) { mutableStateOf("") }
    var fehler by remember(q.uri) { mutableStateOf<String?>(null) }
    var gross by remember { mutableStateOf(false) }

    LaunchedEffect(q.uri) {
        try {
            val t = withContext(Dispatchers.IO) { String(vm.bib.lesen(q.uri, MAX_TEXT), Charsets.UTF_8) }
            text = t
            original = t
        } catch (e: Exception) {
            fehler = e.message ?: "Datei kann nicht gelesen werden"
        }
    }

    val t = text
    when {
        fehler != null -> FehlerAnzeige(fehler!!)
        t == null -> Laden()
        else -> Column(Modifier.fillMaxSize()) {
            val geaendert = t != original
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "${t.lines().size} Zeilen · ${t.length} Zeichen",
                    fontSize = 12.sp, color = Farben.leise, modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { gross = !gross }) { Text(if (gross) "A−" else "A+") }
                if (q.datei == null) {
                    OutlinedButton(onClick = {
                        vm.alsKopieSpeichern(q, t.toByteArray()) { original = t; onGeaendert(false) }
                    }) { Text("Kopie") }
                }
                Button(
                    enabled = geaendert,
                    onClick = { vm.inhaltSpeichern(q, t.toByteArray()) { original = t; onGeaendert(false) } },
                    colors = ButtonDefaults.buttonColors(containerColor = Farben.primaer)
                ) { Text("Speichern") }
            }
            TextField(
                value = t,
                onValueChange = { text = it; onGeaendert(it != original) },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp)
                    .padding(bottom = 8.dp),
                textStyle = TextStyle(
                    fontFamily = FontFamily.Monospace,
                    fontSize = if (gross) 17.sp else 14.sp,
                    color = Farben.text
                ),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                shape = RoundedCornerShape(14.dp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Farben.flaeche,
                    unfocusedContainerColor = Farben.flaeche,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent
                )
            )
        }
    }
}

@Composable
private fun InfoAnsicht(q: Quelle, onAndereApp: () -> Unit, onTeilen: () -> Unit, onAlsText: () -> Unit) {
    val k = Kategorie.von(q.name, q.mime)
    val hinweis = when (k) {
        Kategorie.DOKUMENT -> "Word-/Office-Dokumente öffnest du am besten mit Word, Google Docs oder WPS."
        Kategorie.TABELLE -> "Tabellen öffnest du am besten mit Excel oder Google Tabellen."
        Kategorie.PRAESENTATION -> "Präsentationen öffnest du am besten mit PowerPoint oder Google Präsentationen."
        Kategorie.ARCHIV -> "Archive (ZIP, RAR …) entpackst du mit einer Entpack-App, z. B. „Dateien“ von Google oder ZArchiver."
        Kategorie.APK -> "Tippe auf „Mit anderer App öffnen“, um die App zu installieren. Android fragt dabei einmalig nach der Erlaubnis."
        else -> "Für diesen Dateityp gibt es keine eingebaute Ansicht. Öffne die Datei mit einer passenden App."
    }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(24.dp))
        Text(k.symbol, fontSize = 72.sp)
        Spacer(Modifier.height(12.dp))
        Text(q.name, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Text("${k.titel} · ${groesseText(q.groesse)}", color = Farben.leise)
        Spacer(Modifier.height(20.dp))
        Card(colors = CardDefaults.cardColors(containerColor = Farben.flaeche), shape = RoundedCornerShape(16.dp)) {
            Text(hinweis, Modifier.padding(16.dp))
        }
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = onAndereApp, modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Farben.primaer)
        ) { Text(if (k == Kategorie.APK) "Installieren / Öffnen mit …" else "Mit anderer App öffnen") }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onTeilen, modifier = Modifier.fillMaxWidth()) { Text("Teilen (WhatsApp, Mail …)") }
        Spacer(Modifier.height(8.dp))
        Row {
            TextButton(onClick = onAlsText) { Text("Trotzdem als Text öffnen") }
            Spacer(Modifier.width(4.dp))
        }
    }
}

