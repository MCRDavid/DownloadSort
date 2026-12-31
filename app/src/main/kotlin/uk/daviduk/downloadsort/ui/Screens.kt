package uk.daviduk.downloadsort.ui

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uk.daviduk.downloadsort.BuildConfig
import uk.daviduk.downloadsort.DownloadSortApp

@Composable
fun LockScreen(message: String?, onUnlock: () -> Unit) = Surface(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        Text("DownloadSort is locked", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(12.dp))
        if (message != null) { Text(message, textAlign = TextAlign.Center); Spacer(Modifier.height(12.dp)) }
        Button(onUnlock) { Text("Unlock") }
    }
}

/** Which screen is showing, as a path such as "home/settings". */
@Composable
fun DownloadSortScreens(app: DownloadSortApp) {
    var path by rememberSaveable { mutableStateOf("home") }
    // Remembers how far each screen was scrolled while another is open on top of it.
    val places = rememberSaveableStateHolder()
    val back = { val old = path; path = path.substringBeforeLast('/', "home"); if (old != path) places.removeState(old) }
    val open = { next: String -> path = "$path/$next" }
    places.SaveableStateProvider(path) {
        when (path.substringAfterLast('/')) {
            "settings" -> SettingsScreen(app, back)
            else -> HomeScreen(open)
        }
    }
}

@Composable
private fun HomeScreen(open: (String) -> Unit) = Page("DownloadSort", null) { inside ->
    Column(Modifier.padding(inside).verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(12.dp)) {
        Panel {
            Text("Nothing to sort yet", style = MaterialTheme.typography.titleMedium)
            Quiet("This first build is here to try the lock and the installation. It cannot see any files. Scanning comes next.")
        }
        Panel(onClick = { open("settings") }) {
            Text("Settings", style = MaterialTheme.typography.titleMedium)
            Quiet("Last problem, and which build this is.")
        }
    }
}

@Composable
private fun SettingsScreen(app: DownloadSortApp, onBack: () -> Unit) = Page("Settings", onBack) { inside ->
    // Null until read, so the screen is drawn once and not half and then whole.
    val problem by produceState<String?>(null) { value = withContext(Dispatchers.IO) { app.problems.read().orEmpty() } }
    val text = problem ?: return@Page
    Column(Modifier.padding(inside).verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(12.dp)) {
        Panel {
            Text("Last problem", style = MaterialTheme.typography.titleMedium)
            if (text.isEmpty()) Quiet("None noted.") else {
                // The button comes first: a report can be longer than the screen.
                Quiet("DownloadSort leaves out file names. Please check before you share it.")
                CopyButton("Copy problem", text)
                Quiet(text)
            }
        }
        Panel {
            val about = "DownloadSort ${BuildConfig.VERSION_NAME}${if ('-' in BuildConfig.VERSION_NAME) "" else " (${app.build})"}"
            Text("About", style = MaterialTheme.typography.titleMedium)
            Quiet("$about, GPL-3.0. Everything runs on this phone, and the app has no internet permission.")
            CopyButton("Copy version", about)
        }
    }
}

/** Screenshots are blocked, so anything worth sending to somebody needs one of these. */
@Composable
private fun CopyButton(label: String, text: String) {
    val context = LocalContext.current
    TextButton({ context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("DownloadSort", text)) }) { Text(label) }
}
