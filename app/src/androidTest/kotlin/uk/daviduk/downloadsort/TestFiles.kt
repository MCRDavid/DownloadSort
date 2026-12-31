package uk.daviduk.downloadsort

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Made-up files in a folder of their own. Only ever used on an emulator. */
object TestFiles {
    val app get() = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as DownloadSortApp
    val root = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "DownloadSortTest")
    const val DAY = 86_400_000L

    fun reset() {
        check(Build.HARDWARE == "ranchu" || Build.HARDWARE == "goldfish") { "These tests are for an emulator only" }
        check(root.path.endsWith("/Download/DownloadSortTest"))
        root.deleteRecursively(); root.mkdirs()
    }

    fun make(path: String, text: String = path, daysOld: Long = 5): File =
        File(root, path).apply { parentFile!!.mkdirs(); writeText(text); check(setLastModified(System.currentTimeMillis() - daysOld * DAY)) }

    fun zip(path: String, vararg items: Pair<String, String>): File = File(root, path).also { file ->
        ZipOutputStream(file.outputStream()).use { z -> for ((n, t) in items) { z.putNextEntry(ZipEntry(n)); z.write(t.toByteArray()); z.closeEntry() } }
    }

    fun picture(path: String, colour: Int): File = File(root, path).also { file ->
        val b = Bitmap.createBitmap(600, 400, Bitmap.Config.ARGB_8888)
        Canvas(b).apply { drawColor(colour); drawCircle(300f, 200f, 120f, Paint().apply { color = Color.WHITE }) }
        file.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val done = CountDownLatch(1)
        MediaScannerConnection.scanFile(app, arrayOf(file.path), null) { _, _ -> done.countDown() }
        done.await(10, TimeUnit.SECONDS)
    }

    /** Everything about every file that a scan must not change. */
    fun state(): Map<String, String> = root.walkTopDown().filter { it.isFile }.associate { it.path to "${it.length()} ${Files.getLastModifiedTime(it.toPath())}" }
}
