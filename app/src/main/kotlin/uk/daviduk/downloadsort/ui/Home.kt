package uk.daviduk.downloadsort.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Environment
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import uk.daviduk.downloadsort.DownloadSortApp
import uk.daviduk.downloadsort.core.Sizes
import uk.daviduk.downloadsort.data.WinCount
import uk.daviduk.downloadsort.scan.ScanProgress
import uk.daviduk.downloadsort.scan.ScanService

private class Totals(val files: Int, val bytes: Long, val spare: Int, val spareBytes: Long, val wins: List<WinCount>, val scanned: Boolean)

@Composable
fun HomeScreen(app: DownloadSortApp, resumes: Int, onAskPermission: () -> Unit, open: (String) -> Unit) {
    val context = LocalContext.current
    val allowed = remember(resumes) { Environment.isExternalStorageManager() }
    val scan by app.scan.collectAsState()
    val message by app.scanMessage.collectAsState()
    val totals by load(app) { a ->
        val (files, bytes) = a.db.total(); val (spare, spareBytes) = a.db.spare()
        Totals(files, bytes, spare, spareBytes, a.db.wins(), a.db.setting(ScanService.LAST) != null)
    }
    // The scan starts whatever the answer is. Without the permission there is only no notification.
    val notify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ScanService.start(context) }
    val start = {
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) { ScanService.start(context); Unit }
        else { onAskPermission(); notify.launch(Manifest.permission.POST_NOTIFICATIONS) }
    }

    Page("DownloadSort", null) { pad ->
        // Drawn once everything is known. Half a list would jump, and lose where it was scrolled to.
        val t = totals ?: return@Page
        LazyColumn(Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!allowed) item {
                Panel(highlight = true) {
                    Text("Allow access to your files", fontWeight = FontWeight.SemiBold)
                    Text("DownloadSort needs this to see what is in Downloads. Android has no smaller permission that covers every kind of file. The app has no internet access, so nothing can leave your phone.")
                    Button({ context.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}"))) }) { Text("Open the setting") }
                }
            }
            item { ScanPanel(scan, message, allowed, t, start) { ScanService.stop(context) } }
            if (t.files > 0) {
                item {
                    Panel {
                        Text("Easy wins", style = MaterialTheme.typography.titleMedium)
                        Quiet(when {
                            t.wins.isEmpty() && scan != null -> "Still looking."
                            t.wins.isEmpty() -> "None found."
                            t.spare == 0 -> "Nothing here looks safe to delete, but these are worth a look."
                            else -> "${count(t.spare, "file")}, ${Sizes.words(t.spareBytes)}, could probably go. These are suggestions: this version cannot move or delete anything."
                        })
                        t.wins.forEach { w ->
                            HorizontalDivider()
                            Row(Modifier.fillMaxWidth().clickable { open("win:${w.win.name}") }.padding(vertical = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(w.win.title)
                                    if (!w.win.suggestsDelete) Quiet("Worth a look")
                                }
                                Quiet("${count(w.files, "file")}, ${Sizes.words(w.bytes)}")
                            }
                        }
                    }
                }
                item {
                    Panel(onClick = { open("files") }) {
                        Text("All files", style = MaterialTheme.typography.titleMedium)
                        Quiet("${count(t.files, "file")}, ${Sizes.words(t.bytes)}. Search by name.")
                    }
                }
            }
            item {
                Panel(onClick = { open("settings") }) {
                    Text("Settings", style = MaterialTheme.typography.titleMedium)
                    Quiet("Last problem, and which build this is.")
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun ScanPanel(scan: ScanProgress?, message: String?, allowed: Boolean, totals: Totals, start: () -> Unit, stop: () -> Unit) = Panel {
    if (scan != null) {
        Text(scan.stage, style = MaterialTheme.typography.titleMedium)
        if (scan.part != null) LinearProgressIndicator({ scan.part }, Modifier.fillMaxWidth()) else LinearProgressIndicator(Modifier.fillMaxWidth())
        Text(scan.words.ifEmpty { "Working" })
        scan.note?.let { Quiet(it) }
        OutlinedButton(stop) { Text("Stop") }
    } else {
        Text("Scan", style = MaterialTheme.typography.titleMedium)
        if (message != null) Text(message)
        Quiet("Looks through Downloads and its folders. Nothing is moved, changed or deleted.")
        Button(start, enabled = allowed) { Text(if (totals.scanned) "Scan again" else "Start scan") }
    }
}
