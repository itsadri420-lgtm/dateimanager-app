@file:OptIn(ExperimentalMaterial3Api::class)

package de.dateimanager.app.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.dateimanager.app.data.Eintrag
import de.dateimanager.app.data.Kategorie
import de.dateimanager.app.data.alsQuelle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun Liste(vm: AppVM) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    val waehlen = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        vm.importieren(uris)
    }
    var exportDatei by remember { mutableStateOf<Eintrag?>(null) }
    val exportieren = rememberLauncherForActivityResult(ExportVertrag()) { ziel ->
        val e = exportDatei
        if (ziel != null && e != null) vm.exportieren(Uri.fromFile(e.datei), ziel)
        exportDatei = null
    }
    var umbenennen by remember { mutableStateOf<Eintrag?>(null) }
    var loeschen by remember { mutableStateOf<Eintrag?>(null) }
    var neueNotiz by remember { mutableStateOf(false) }
    var sortMenue by remember { mutableStateOf(false) }

    val liste = vm.gefiltert()
    val anzahlen = vm.anzahlen()
    val nachDatum = vm.sortierung == Sortierung.NEU || vm.sortierung == Sortierung.ALT

    fun teilen(e: Eintrag) = scope.launch {
        val ok = Aktionen.teilen(ctx, vm.bib.teilUri(e.datei), e.mime, e.name)
        if (!ok) vm.meldung = "Keine App zum Teilen gefunden"
    }

    fun andereApp(e: Eintrag) = scope.launch {
        val ok = Aktionen.mitAndererApp(ctx, vm.bib.teilUri(e.datei), e.mime, e.name)
        if (!ok) vm.meldung = "Keine passende App gefunden"
    }

    Scaffold(
        containerColor = Farben.hintergrund,
        topBar = {
            Column(
                Modifier
                    .background(Brush.verticalGradient(listOf(Farben.flaeche2, Farben.hintergrund)))
                    .padding(top = 12.dp, bottom = 4.dp)
            ) {
                Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Dateimanager", fontSize = 26.sp, fontWeight = FontWeight.Bold)
                        val gesamt = vm.dateien.sumOf { it.groesse }
                        Text(
                            "${vm.dateien.size} Dateien · ${groesseText(gesamt)}",
                            color = Farben.leise, fontSize = 13.sp
                        )
                    }
                    IconButton(onClick = { neueNotiz = true }) {
                        Icon(Icons.Default.Create, "Neue Textdatei")
                    }
                    Box {
                        IconButton(onClick = { sortMenue = true }) { Icon(Icons.Default.List, "Sortieren") }
                        DropdownMenu(expanded = sortMenue, onDismissRequest = { sortMenue = false }) {
                            Sortierung.entries.forEach { s ->
                                DropdownMenuItem(
                                    text = { Text((if (s == vm.sortierung) "✓  " else "     ") + s.titel) },
                                    onClick = { vm.sortierung = s; sortMenue = false }
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = vm.suche,
                    onValueChange = { vm.suche = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    placeholder = { Text("Dateien durchsuchen …") },
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    trailingIcon = {
                        if (vm.suche.isNotEmpty()) {
                            IconButton(onClick = { vm.suche = "" }) { Icon(Icons.Default.Clear, "Suche löschen") }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Farben.flaeche,
                        unfocusedContainerColor = Farben.flaeche,
                        focusedIndicatorColor = Farben.akzent,
                        unfocusedIndicatorColor = Farben.flaeche2
                    )
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val sichtbar = Kategorie.entries.filter {
                        it == Kategorie.ALLE || it == vm.kategorie || (anzahlen[it] ?: 0) > 0
                    }
                    items(sichtbar, key = { it.name }) { k ->
                        val aktiv = vm.kategorie == k
                        FilterChip(
                            selected = aktiv,
                            onClick = { vm.kategorie = k },
                            label = { Text("${k.symbol} ${k.titel}  ${anzahlen[k] ?: 0}") },
                            shape = RoundedCornerShape(20.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = farbeVon(k).copy(alpha = 0.30f),
                                selectedLabelColor = MaterialTheme.colorScheme.onSurface
                            )
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { waehlen.launch(arrayOf("*/*")) },
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text("Hinzufügen") },
                containerColor = Farben.primaer,
                contentColor = androidx.compose.ui.graphics.Color.White
            )
        }
    ) { pad ->
        if (liste.isEmpty()) {
            LeerHinweis(Modifier.padding(pad), vm.dateien.isEmpty())
        } else {
            LazyColumn(
                Modifier
                    .padding(pad)
                    .fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 100.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (nachDatum) {
                    liste.groupBy { tagTitel(it.geaendert) }.forEach { (titel, gruppe) ->
                        item(key = "kopf-$titel") {
                            Text(
                                titel, color = Farben.akzent, fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp, start = 4.dp)
                            )
                        }
                        items(gruppe, key = { it.datei.path }) { e ->
                            DateiZeile(e, { vm.oeffnen(e) }, { teilen(e) }, { andereApp(e) },
                                { exportDatei = e; exportieren.launch(e.name to e.mime) },
                                { umbenennen = e }, { loeschen = e })
                        }
                    }
                } else {
                    items(liste, key = { it.datei.path }) { e ->
                        DateiZeile(e, { vm.oeffnen(e) }, { teilen(e) }, { andereApp(e) },
                            { exportDatei = e; exportieren.launch(e.name to e.mime) },
                            { umbenennen = e }, { loeschen = e })
                    }
                }
            }
        }
    }

    umbenennen?.let { e ->
        NameDialog(
            titel = "Umbenennen",
            start = e.name,
            knopf = "Speichern",
            onAbbrechen = { umbenennen = null },
            onOk = { vm.umbenennen(e, it); umbenennen = null }
        )
    }
    if (neueNotiz) {
        NameDialog(
            titel = "Neue Textdatei",
            start = "Notiz.txt",
            knopf = "Erstellen",
            onAbbrechen = { neueNotiz = false },
            onOk = { vm.neueTextdatei(it); neueNotiz = false }
        )
    }
    loeschen?.let { e ->
        AlertDialog(
            onDismissRequest = { loeschen = null },
            title = { Text("Datei löschen?") },
            text = { Text("„${e.name}“ wird endgültig aus der Bibliothek gelöscht.") },
            confirmButton = {
                TextButton(onClick = { vm.loeschen(e); loeschen = null }) { Text("Löschen", color = Farben.gefahr) }
            },
            dismissButton = { TextButton(onClick = { loeschen = null }) { Text("Abbrechen") } }
        )
    }
}

@Composable
private fun DateiZeile(
    e: Eintrag,
    onOeffnen: () -> Unit,
    onTeilen: () -> Unit,
    onAndereApp: () -> Unit,
    onExport: () -> Unit,
    onUmbenennen: () -> Unit,
    onLoeschen: () -> Unit
) {
    var menue by remember { mutableStateOf(false) }
    Card(
        onClick = onOeffnen,
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Farben.flaeche)
    ) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Vorschau(e)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(e.name, maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                Text(
                    "${e.kategorie.titel} · ${groesseText(e.groesse)} · ${uhrzeit(e.geaendert)}",
                    color = Farben.leise, fontSize = 12.sp
                )
            }
            IconButton(onClick = onTeilen) { Icon(Icons.Default.Share, "Teilen", tint = Farben.akzent) }
            Box {
                IconButton(onClick = { menue = true }) { Icon(Icons.Default.MoreVert, "Mehr") }
                DropdownMenu(expanded = menue, onDismissRequest = { menue = false }) {
                    DropdownMenuItem(text = { Text("Öffnen") }, onClick = { menue = false; onOeffnen() })
                    DropdownMenuItem(text = { Text("Mit anderer App öffnen") }, onClick = { menue = false; onAndereApp() })
                    DropdownMenuItem(text = { Text("Teilen (WhatsApp, Mail …)") }, onClick = { menue = false; onTeilen() })
                    DropdownMenuItem(text = { Text("Exportieren (Ordner wählen)") }, onClick = { menue = false; onExport() })
                    DropdownMenuItem(text = { Text("Umbenennen") }, onClick = { menue = false; onUmbenennen() })
                    DropdownMenuItem(text = { Text("Löschen", color = Farben.gefahr) }, onClick = { menue = false; onLoeschen() })
                }
            }
        }
    }
}

@Composable
fun Vorschau(e: Eintrag, groesse: androidx.compose.ui.unit.Dp = 52.dp) {
    val bild by produceState<ImageBitmap?>(Vorschaubilder.ausCache(e), Vorschaubilder.schluessel(e)) {
        if (value == null) value = withContext(Dispatchers.IO) { Vorschaubilder.laden(e) }
    }
    Box(
        Modifier
            .size(groesse)
            .clip(RoundedCornerShape(14.dp))
            .background(farbeVon(e.kategorie).copy(alpha = 0.18f)),
        contentAlignment = Alignment.Center
    ) {
        val b = bild
        if (b != null) {
            Image(b, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Text(e.kategorie.symbol, fontSize = 24.sp)
        }
    }
}

@Composable
private fun LeerHinweis(modifier: Modifier, ganzLeer: Boolean) {
    Column(
        modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(if (ganzLeer) "📂" else "🔍", fontSize = 56.sp)
        Spacer(Modifier.height(12.dp))
        Text(
            if (ganzLeer) "Noch keine Dateien" else "Nichts gefunden",
            fontSize = 20.sp, fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(6.dp))
        Text(
            if (ganzLeer) "Tippe auf „Hinzufügen“, teile Dateien aus anderen Apps hierher oder öffne eine Datei mit dem Dateimanager."
            else "Andere Suche oder Kategorie probieren.",
            color = Farben.leise,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}

@Composable
fun NameDialog(titel: String, start: String, knopf: String, onAbbrechen: () -> Unit, onOk: (String) -> Unit) {
    var name by remember { mutableStateOf(start) }
    val gueltig = name.isNotBlank() && !name.contains('/')
    AlertDialog(
        onDismissRequest = onAbbrechen,
        title = { Text(titel) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                label = { Text("Dateiname") },
                isError = !gueltig
            )
        },
        confirmButton = { TextButton(onClick = { onOk(name.trim()) }, enabled = gueltig) { Text(knopf) } },
        dismissButton = { TextButton(onClick = onAbbrechen) { Text("Abbrechen") } }
    )
}


