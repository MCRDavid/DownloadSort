package uk.daviduk.downloadsort

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import uk.daviduk.downloadsort.ui.DownloadSortScreens
import uk.daviduk.downloadsort.ui.DownloadSortTheme

/** Emulator tests only. See src/debug/AndroidManifest.xml. */
class UnlockedForTests : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { DownloadSortTheme { DownloadSortScreens(application as DownloadSortApp, 0) } }
    }
}
