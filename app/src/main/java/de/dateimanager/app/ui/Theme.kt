package de.dateimanager.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import de.dateimanager.app.data.Kategorie

object Farben {
    val hintergrund = Color(0xFF0B1020)
    val flaeche = Color(0xFF141B33)
    val flaeche2 = Color(0xFF1C2546)
    val primaer = Color(0xFF6366F1)
    val akzent = Color(0xFF22D3EE)
    val text = Color(0xFFE6E9F5)
    val leise = Color(0xFF8C93B0)
    val gefahr = Color(0xFFF87171)
}

fun farbeVon(k: Kategorie): Color = when (k) {
    Kategorie.ALLE -> Farben.primaer
    Kategorie.PDF -> Color(0xFFEF4444)
    Kategorie.BILD -> Color(0xFF22C55E)
    Kategorie.VIDEO -> Color(0xFFA855F7)
    Kategorie.AUDIO -> Color(0xFFF59E0B)
    Kategorie.DOKUMENT -> Color(0xFF3B82F6)
    Kategorie.TABELLE -> Color(0xFF10B981)
    Kategorie.PRAESENTATION -> Color(0xFFF97316)
    Kategorie.TEXT -> Color(0xFF22D3EE)
    Kategorie.ARCHIV -> Color(0xFFA3A3A3)
    Kategorie.APK -> Color(0xFF84CC16)
    Kategorie.SONSTIGE -> Color(0xFF64748B)
}

@Composable
fun DmTheme(inhalt: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Farben.primaer,
            onPrimary = Color.White,
            secondary = Farben.akzent,
            onSecondary = Color(0xFF00222A),
            background = Farben.hintergrund,
            onBackground = Farben.text,
            surface = Farben.flaeche,
            onSurface = Farben.text,
            surfaceVariant = Farben.flaeche2,
            onSurfaceVariant = Farben.leise,
            primaryContainer = Color(0xFF2E2F7A),
            onPrimaryContainer = Color.White,
            secondaryContainer = Color(0xFF123E4A),
            onSecondaryContainer = Color.White,
            error = Farben.gefahr
        ),
        content = inhalt
    )
}


