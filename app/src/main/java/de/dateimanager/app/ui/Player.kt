package de.dateimanager.app.ui

import android.media.MediaPlayer
import android.widget.MediaController
import android.widget.VideoView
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import de.dateimanager.app.data.Quelle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

// ───────────────────────── Video ─────────────────────────

@Composable
fun VideoAnsicht(q: Quelle, onAndereApp: () -> Unit) {
    var fehler by remember(q.uri) { mutableStateOf(false) }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        if (fehler) {
            FehlerAnzeige("Dieses Video kann hier nicht abgespielt werden.", "Mit anderer App öffnen", onAndereApp)
        } else {
            AndroidView(
                factory = { c ->
                    VideoView(c).apply {
                        val mc = MediaController(c)
                        mc.setAnchorView(this)
                        setMediaController(mc)
                        setOnPreparedListener { start(); mc.show(3000) }
                        setOnErrorListener { _, _, _ -> fehler = true; true }
                        setVideoURI(q.uri)
                    }
                },
                onRelease = { it.stopPlayback() },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

// ───────────────────────── Audio ─────────────────────────

@Composable
fun AudioAnsicht(q: Quelle) {
    val ctx = LocalContext.current
    val spieler = remember(q.uri) { MediaPlayer() }
    var bereit by remember(q.uri) { mutableStateOf(false) }
    var laeuft by remember(q.uri) { mutableStateOf(false) }
    var position by remember(q.uri) { mutableFloatStateOf(0f) }
    var dauer by remember(q.uri) { mutableFloatStateOf(0f) }
    var ziehen by remember { mutableStateOf(false) }
    var fehler by remember(q.uri) { mutableStateOf(false) }

    DisposableEffect(q.uri) {
        onDispose { try { spieler.release() } catch (_: Exception) { } }
    }
    LaunchedEffect(q.uri) {
        try {
            withContext(Dispatchers.IO) {
                spieler.setDataSource(ctx, q.uri)
                spieler.prepare()
            }
            dauer = spieler.duration.toFloat().coerceAtLeast(0f)
            spieler.setOnCompletionListener { laeuft = false }
            bereit = true
            spieler.start()
            laeuft = true
        } catch (e: Exception) {
            fehler = true
        }
        while (true) {
            if (bereit && laeuft && !ziehen) position = spieler.currentPosition.toFloat()
            delay(250)
        }
    }

    if (fehler) {
        FehlerAnzeige("Diese Audiodatei kann hier nicht abgespielt werden.")
        return
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            Modifier
                .size(180.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(Farben.primaer, Farben.akzent))),
            contentAlignment = Alignment.Center
        ) { Text("🎵", fontSize = 72.sp) }
        Spacer(Modifier.height(24.dp))
        Text(q.name, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        Slider(
            value = position.coerceIn(0f, dauer.coerceAtLeast(1f)),
            onValueChange = { ziehen = true; position = it },
            onValueChangeFinished = {
                if (bereit) spieler.seekTo(position.toInt())
                ziehen = false
            },
            valueRange = 0f..dauer.coerceAtLeast(1f),
            enabled = bereit
        )
        Row(Modifier.fillMaxWidth()) {
            Text(zeitText(position.toInt()), fontSize = 12.sp, color = Farben.leise)
            Spacer(Modifier.weight(1f))
            Text(zeitText(dauer.toInt()), fontSize = 12.sp, color = Farben.leise)
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            FilledTonalButton(enabled = bereit, onClick = {
                position = (spieler.currentPosition - 10_000).coerceAtLeast(0).toFloat()
                spieler.seekTo(position.toInt())
            }) { Text("−10 s") }
            Button(
                enabled = bereit,
                onClick = {
                    if (laeuft) { spieler.pause(); laeuft = false } else { spieler.start(); laeuft = true }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Farben.primaer),
                modifier = Modifier.size(72.dp),
                shape = CircleShape,
                contentPadding = PaddingValues(0.dp)
            ) { Text(if (laeuft) "❚❚" else "▶", fontSize = 24.sp) }
            FilledTonalButton(enabled = bereit, onClick = {
                position = (spieler.currentPosition + 10_000).coerceAtMost(spieler.duration).toFloat()
                spieler.seekTo(position.toInt())
            }) { Text("+10 s") }
        }
    }
}

