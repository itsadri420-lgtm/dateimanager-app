package de.dateimanager.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.exifinterface.media.ExifInterface
import de.dateimanager.app.data.Quelle
import de.dateimanager.app.data.endung
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

// ───────────────────────── Bilder ─────────────────────────

private enum class BildSchritt { LINKS, RECHTS, SPIEGELN }

private fun anwenden(b: Bitmap, s: BildSchritt): Bitmap {
    val m = Matrix()
    when (s) {
        BildSchritt.LINKS -> m.postRotate(-90f)
        BildSchritt.RECHTS -> m.postRotate(90f)
        BildSchritt.SPIEGELN -> m.postScale(-1f, 1f)
    }
    return Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true)
}

/** Bild laden, verkleinert auf maxSeite, richtig gedreht. */
private fun ladeBild(ctx: Context, uri: Uri, maxSeite: Int): Bitmap? {
    val cr = ctx.contentResolver
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
    var b: Bitmap? = null
    if (o.outWidth > 0) {
        var s = 1
        while (o.outWidth / s > maxSeite || o.outHeight / s > maxSeite) s *= 2
        b = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = s }) }
    }
    if (b == null && Build.VERSION.SDK_INT >= 28) {
        b = ImageDecoder.decodeBitmap(ImageDecoder.createSource(cr, uri)) { d, info, _ ->
            val gr = maxOf(info.size.width, info.size.height)
            if (gr > maxSeite) d.setTargetSampleSize((gr + maxSeite - 1) / maxSeite)
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        return b
    }
    val roh = b ?: return null
    val exif = try { cr.openInputStream(uri)?.use { ExifInterface(it) } } catch (_: Exception) { null }
    return exifDrehen(roh, exif)
}

@Composable
fun BildAnsicht(vm: AppVM, q: Quelle, onGeaendert: (Boolean) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var bild by remember(q.uri) { mutableStateOf<Bitmap?>(null) }
    var fehler by remember(q.uri) { mutableStateOf<String?>(null) }
    var schritte by remember(q.uri) { mutableStateOf(listOf<BildSchritt>()) }
    var zoom by remember(q.uri) { mutableFloatStateOf(1f) }
    var versatz by remember(q.uri) { mutableStateOf(Offset.Zero) }

    LaunchedEffect(q.uri) {
        try {
            bild = withContext(Dispatchers.IO) { ladeBild(ctx, q.uri, 2048) }
            if (bild == null) fehler = "Bild kann nicht angezeigt werden"
        } catch (e: Throwable) {
            fehler = "Bild kann nicht angezeigt werden"
        }
    }

    val e = endung(q.name)
    val format: Bitmap.CompressFormat? = when (e) {
        "jpg", "jpeg" -> Bitmap.CompressFormat.JPEG
        "png" -> Bitmap.CompressFormat.PNG
        "webp" -> if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
        else -> null
    }

    fun schritt(s: BildSchritt) {
        val b = bild ?: return
        bild = anwenden(b, s)
        schritte = schritte + s
        zoom = 1f; versatz = Offset.Zero
        onGeaendert(true)
    }

    fun speichern() = scope.launch {
        val liste = schritte
        val daten = try {
            withContext(Dispatchers.Default) {
                var voll = ladeBild(ctx, q.uri, 4096) ?: throw IllegalStateException("Bild nicht lesbar")
                liste.forEach { voll = anwenden(voll, it) }
                val aus = ByteArrayOutputStream()
                voll.compress(format ?: Bitmap.CompressFormat.JPEG, 95, aus)
                aus.toByteArray()
            }
        } catch (t: Throwable) {
            vm.meldung = "Speichern fehlgeschlagen: ${t.message ?: "zu wenig Speicher"}"
            return@launch
        }
        val fertig = { schritte = emptyList(); onGeaendert(false) }
        if (format != null) {
            vm.inhaltSpeichern(q, daten, fertig)
        } else {
            val basis = if (e.isEmpty()) q.name else q.name.dropLast(e.length + 1)
            vm.alsKopieSpeichern(q.copy(name = "$basis.jpg", mime = "image/jpeg"), daten, fertig)
        }
    }

    val b = bild
    when {
        fehler != null -> FehlerAnzeige(fehler!!)
        b == null -> Laden()
        else -> Column(Modifier.fillMaxSize()) {
            val zustand = rememberTransformableState { z, p, _ ->
                zoom = (zoom * z).coerceIn(1f, 8f)
                versatz = if (zoom == 1f) Offset.Zero else versatz + p
            }
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(Color.Black)
                    .pointerInput(q.uri) {
                        detectTapGestures(onDoubleTap = {
                            if (zoom > 1f) { zoom = 1f; versatz = Offset.Zero } else zoom = 2.5f
                        })
                    }
                    .transformable(zustand),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    b.asImageBitmap(), q.name,
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer(scaleX = zoom, scaleY = zoom, translationX = versatz.x, translationY = versatz.y),
                    contentScale = ContentScale.Fit
                )
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Farben.flaeche)
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalButton(onClick = { schritt(BildSchritt.LINKS) }, Modifier.weight(1f)) { Text("⟲") }
                FilledTonalButton(onClick = { schritt(BildSchritt.RECHTS) }, Modifier.weight(1f)) { Text("⟳") }
                FilledTonalButton(onClick = { schritt(BildSchritt.SPIEGELN) }, Modifier.weight(1f)) { Text("⇋") }
                Button(
                    onClick = { speichern() },
                    enabled = schritte.isNotEmpty(),
                    modifier = Modifier.weight(2f),
                    colors = ButtonDefaults.buttonColors(containerColor = Farben.primaer)
                ) { Text(if (format != null) "Speichern" else "Als JPG speichern", maxLines = 1) }
            }
        }
    }
}

// ───────────────────────── PDF ─────────────────────────

private class PdfDok(private val pfd: ParcelFileDescriptor) {
    private val r = PdfRenderer(pfd)
    private val sperre = Mutex()
    private var zu = false
    val seiten: Int = r.pageCount

    /** PdfRenderer darf nur eine Seite gleichzeitig – daher Mutex. */
    suspend fun seite(i: Int, breite: Int): Bitmap? = sperre.withLock {
        if (zu) return@withLock null
        withContext(Dispatchers.IO) {
            r.openPage(i).use { p ->
                val h = (breite.toLong() * p.height / p.width.coerceAtLeast(1)).toInt().coerceIn(1, breite * 4)
                val b = Bitmap.createBitmap(breite, h, Bitmap.Config.ARGB_8888)
                b.eraseColor(android.graphics.Color.WHITE)
                p.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                b
            }
        }
    }

    suspend fun schliessen() = sperre.withLock {
        if (!zu) {
            zu = true
            try { r.close() } catch (_: Exception) { }
            try { pfd.close() } catch (_: Exception) { }
        }
    }
}

private fun pdfOeffnen(ctx: Context, vm: AppVM, q: Quelle): PdfDok {
    q.datei?.let { return PdfDok(ParcelFileDescriptor.open(it, ParcelFileDescriptor.MODE_READ_ONLY)) }
    return try {
        val fd = ctx.contentResolver.openFileDescriptor(q.uri, "r") ?: throw IllegalStateException()
        try { PdfDok(fd) } catch (e: Exception) { fd.close(); throw e }
    } catch (e: SecurityException) {
        throw e
    } catch (e: Exception) {
        // Manche Apps liefern nicht durchsuchbare Streams → erst kopieren
        val kopie: File = vm.bib.cacheKopie(q.uri, q.name)
        PdfDok(ParcelFileDescriptor.open(kopie, ParcelFileDescriptor.MODE_READ_ONLY))
    }
}

@Composable
fun PdfAnsicht(vm: AppVM, q: Quelle, onAndereApp: () -> Unit) {
    val ctx = LocalContext.current
    var dok by remember(q.uri) { mutableStateOf<PdfDok?>(null) }
    var fehler by remember(q.uri) { mutableStateOf<String?>(null) }
    var zoom by remember(q.uri) { mutableFloatStateOf(1f) }
    var versatzX by remember(q.uri) { mutableFloatStateOf(0f) }
    var breitePx by remember { mutableFloatStateOf(1f) }
    val liste = rememberLazyListState()
    val dichte = LocalDensity.current
    val renderBreite = with(dichte) { LocalConfiguration.current.screenWidthDp.dp.toPx() }.toInt().coerceIn(600, 1600)

    LaunchedEffect(q.uri) {
        val d = try {
            withContext(Dispatchers.IO) { pdfOeffnen(ctx, vm, q) }
        } catch (e: SecurityException) {
            fehler = "Diese PDF ist passwortgeschützt oder gesperrt. Öffne sie mit einer anderen App."
            return@LaunchedEffect
        } catch (e: Throwable) {
            fehler = "PDF kann nicht angezeigt werden (${e.message ?: "unbekannter Fehler"})."
            return@LaunchedEffect
        }
        dok = d
        try {
            awaitCancellation()
        } finally {
            withContext(NonCancellable) { d.schliessen() }
        }
    }

    val d = dok
    when {
        fehler != null -> FehlerAnzeige(fehler!!, "Mit anderer App öffnen", onAndereApp)
        d == null -> Laden()
        d.seiten == 0 -> FehlerAnzeige("Diese PDF hat keine Seiten.")
        else -> Box(
            Modifier
                .fillMaxSize()
                .background(Color(0xFF2A2F45))
                .onSizeChanged { breitePx = it.width.toFloat() }
                .pointerInput(q.uri) {
                    // Zwei Finger = zoomen, ein Finger (gezoomt) = seitlich verschieben
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        do {
                            val ev = awaitPointerEvent(PointerEventPass.Initial)
                            val finger = ev.changes.count { it.pressed }
                            if (finger >= 2) {
                                zoom = (zoom * ev.calculateZoom()).coerceIn(1f, 5f)
                                ev.changes.forEach { it.consume() }
                            }
                            if (zoom > 1f) {
                                val grenze = (zoom - 1f) * breitePx / 2f
                                versatzX = (versatzX + ev.calculatePan().x).coerceIn(-grenze, grenze)
                            } else {
                                versatzX = 0f
                            }
                        } while (ev.changes.any { it.pressed })
                    }
                }
        ) {
            LazyColumn(
                state = liste,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(scaleX = zoom, scaleY = zoom, translationX = versatzX),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(10.dp)
            ) {
                items(d.seiten) { i ->
                    val seite by produceState<ImageBitmap?>(null, d, i) {
                        value = try { d.seite(i, renderBreite)?.asImageBitmap() } catch (_: Throwable) { null }
                    }
                    val s = seite
                    if (s == null) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .aspectRatio(0.707f)
                                .background(Color.White.copy(alpha = 0.08f))
                        )
                    } else {
                        Image(
                            s, "Seite ${i + 1}",
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(4.dp)),
                            contentScale = ContentScale.FillWidth
                        )
                    }
                }
            }
            Text(
                "Seite ${liste.firstVisibleItemIndex + 1} / ${d.seiten}",
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(16.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.Black.copy(alpha = 0.6f))
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                fontSize = 13.sp, color = Color.White
            )
        }
    }
}


