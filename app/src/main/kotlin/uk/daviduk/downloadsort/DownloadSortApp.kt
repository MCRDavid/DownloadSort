package uk.daviduk.downloadsort

import android.app.Application
import android.content.pm.PackageManager
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class DownloadSortApp : Application() {
    /** Which build this is, such as "pr-1 995d468". Test builds all share one version number. */
    val build by lazy {
        val meta = packageManager.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(PackageManager.GET_META_DATA.toLong())).metaData
        val commit = meta?.getString("downloadsort.commit").orEmpty().removePrefix("sha-").take(7)
        "${meta?.getString("downloadsort.source") ?: BuildConfig.VERSION_NAME} $commit".trim()
    }

    val problems by lazy { Problems(this, build) }

    /** An error in background work is noted for Settings and does not close the app. */
    private val onError = CoroutineExceptionHandler { _, e -> problems.note("had a problem in the background", e) }
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + onError)

    override fun onCreate() {
        super.onCreate()
        problems.watch()
    }
}
