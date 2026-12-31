package uk.daviduk.downloadsort

import android.app.Application
import android.content.pm.PackageManager
import android.os.Environment
import java.io.File
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import uk.daviduk.downloadsort.data.Db
import uk.daviduk.downloadsort.scan.ScanProgress

class DownloadSortApp : Application() {
    /** Which build this is, such as "pr-1 995d468". Test builds all share one version number. */
    val build by lazy {
        val meta = packageManager.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(PackageManager.GET_META_DATA.toLong())).metaData
        val commit = meta?.getString("downloadsort.commit").orEmpty().removePrefix("sha-").take(7)
        "${meta?.getString("downloadsort.source") ?: BuildConfig.VERSION_NAME} $commit".trim()
    }

    val db by lazy { Db(this) }

    /** The folder being sorted. Tests point it at a folder of made-up files. */
    @Volatile var root: File = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)

    /** One long job at a time. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val work = Dispatchers.IO.limitedParallelism(1)

    /** Goes up whenever stored data changes, so screens reload. */
    val changes = MutableStateFlow(0)
    val scan = MutableStateFlow<ScanProgress?>(null)
    val scanMessage = MutableStateFlow<String?>(null)
    fun changed() = changes.update { it + 1 }

    val problems by lazy { Problems(this, build) }

    /** An error in background work is noted for Settings and does not close the app. */
    private val onError = CoroutineExceptionHandler { _, e -> problems.note("had a problem in the background", e) }
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + onError)

    override fun onCreate() {
        super.onCreate()
        problems.watch()
    }
}
