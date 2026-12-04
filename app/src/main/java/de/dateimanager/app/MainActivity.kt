package de.dateimanager.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.core.content.IntentCompat
import de.dateimanager.app.ui.AppVM
import de.dateimanager.app.ui.DmTheme
import de.dateimanager.app.ui.Haupt

class MainActivity : ComponentActivity() {

    private val vm: AppVM by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) verarbeite(intent)
        setContent {
            DmTheme { Haupt(vm) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        verarbeite(intent)
    }

    private fun verarbeite(i: Intent?) {
        if (i == null) return
        when (i.action) {
            // "Öffnen mit …" aus Dateien-App, WhatsApp, Downloads usw.
            Intent.ACTION_VIEW, Intent.ACTION_EDIT -> {
                val uri = i.data ?: return
                vm.externOeffnen(uri, i.type, i.action == Intent.ACTION_EDIT ||
                    (i.flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION) != 0)
            }
            // "Teilen" → "In Dateimanager speichern"
            Intent.ACTION_SEND -> {
                val uri = IntentCompat.getParcelableExtra(i, Intent.EXTRA_STREAM, Uri::class.java)
                    ?: i.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
                if (uri != null) {
                    vm.importieren(listOf(uri))
                } else {
                    val text = i.getStringExtra(Intent.EXTRA_TEXT)
                    if (!text.isNullOrBlank()) vm.textAblegen(text)
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val liste = IntentCompat.getParcelableArrayListExtra(i, Intent.EXTRA_STREAM, Uri::class.java)
                    ?.filterNotNull()
                    ?: (0 until (i.clipData?.itemCount ?: 0)).mapNotNull { i.clipData?.getItemAt(it)?.uri }
                vm.importieren(liste)
            }
        }
    }
}

