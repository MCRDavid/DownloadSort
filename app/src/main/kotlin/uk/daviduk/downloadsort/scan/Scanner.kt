package uk.daviduk.downloadsort.scan

import android.content.pm.PackageManager
import java.io.File
import java.io.IOException
import java.time.ZoneId
import uk.daviduk.downloadsort.core.EasyWins
import uk.daviduk.downloadsort.core.Installer
import uk.daviduk.downloadsort.core.InstalledApp
import uk.daviduk.downloadsort.core.Kind
import uk.daviduk.downloadsort.core.Look
import uk.daviduk.downloadsort.core.Pace
import uk.daviduk.downloadsort.core.Sizes
import uk.daviduk.downloadsort.core.Stopped
import uk.daviduk.downloadsort.core.ZipItem
import uk.daviduk.downloadsort.core.ZipList
import uk.daviduk.downloadsort.data.Db

/** How far a scan is. Holds no file names, because it is also shown in the notification. */
data class ScanProgress(
    val stage: String,
    /** 0 to 1, or null when there is no telling. */
    val part: Float? = null,
    val summary: String = "",
    val left: Long? = null,
    /** Why this stage is slow just now. */
    val note: String? = null,
) {
    val words get() = listOfNotNull(summary.ifEmpty { null }, left?.let(Pace::words)).joinToString(", ")
}

class ScanResult(val files: Int, val read: Int, val unreadable: Int, val ms: Long)

/**
 * Lists the files and finds the easy wins. Only ever reads: nothing is moved, changed or deleted.
 * What it learns is saved as it goes, so a scan that was stopped carries on where it was.
 */
class Scanner(private val db: Db, private val apps: PackageManager, private val root: File) {
    /**
     * [rest] waits when the phone is warm, and says so through the function it is given. [ready] hears when
     * the first answers can be shown, which is long before the scan is over.
     */
    fun scan(
        stopped: () -> Boolean, rest: ((String?) -> Unit) -> Unit = {}, ready: () -> Unit = {},
        now: Long = System.currentTimeMillis(), progress: (ScanProgress) -> Unit,
    ): ScanResult {
        val began = System.nanoTime()
        var unreadable = 0; var read = 0
        var warm: String? = null
        var last = ScanProgress("Listing your files")
        fun show(p: ScanProgress) { last = p; progress(if (warm != null) p.copy(note = warm) else p) }
        fun check() {
            rest { why -> if (why != warm) { warm = why; show(last) } }
            if (stopped()) throw Stopped()
        }

        show(last)
        val seen = Look.list(root, { unreadable++ }, { show(ScanProgress("Listing your files", summary = "%,d so far".format(it))) }, stopped)
        val before = db.known().associateBy { it.facts.path }
        val there = seen.mapTo(HashSet(seen.size * 2)) { it.path }
        db.update(
            fresh = seen.filter { s -> before[s.path]?.facts.let { it == null || it.bytes != s.bytes || it.modified != s.modified } },
            gone = before.values.filter { it.facts.path !in there }.map { it.facts.id },
        )
        // The rules that need no reading give their answers straight away.
        saveWins(now)
        ready()

        // Exact copies. Only files of the same size can be the same, so most are never read.
        val alike = db.known().map { it.facts }.filter { it.bytes > 0 }.groupBy { it.bytes }.values.filter { it.size > 1 }.sortedByDescending { it[0].bytes }
        val todo = alike.filter { group -> group.any { it.sha == null } }
        // Every file is counted, plus its size, so many small ones move the bar as well as one large one.
        val work = todo.sumOf { g -> g.count { it.sha == null } * (COST + g[0].bytes) }.toFloat()
        var done = 0f
        val pace = Pace { System.nanoTime() / 1_000_000 }.apply { start() }
        fun tell(size: Long) = show(ScanProgress(
            "Looking for exact copies", if (work > 0) (done / work).coerceIn(0f, 1f) else null, "", pace.left(done, work),
            if (size >= BIG) "Reading a large file, ${Sizes.words(size)}. The whole file is compared." else null,
        ))
        val waiting = HashMap<Long, String>()
        var saved = System.nanoTime()
        fun saveShas() { if (waiting.isNotEmpty()) db.setSha(waiting); waiting.clear(); saved = System.nanoTime() }
        try {
            for (group in todo) {
                val size = group[0].bytes
                // Large files are first compared by their start and end, which usually settles it.
                val ends = HashMap<Long, String>()
                if (size > 4 * Look.ENDS) for (f in group) { check(); try { ends[f.id] = Look.ends(File(f.path)) } catch (_: IOException) { unreadable++ } }
                val same = ends.values.groupingBy { it }.eachCount()
                for (f in group) if (f.sha == null) {
                    check()
                    val goal = done + COST + size
                    if (size <= 4 * Look.ENDS || (same[ends[f.id]] ?: 0) > 1) try {
                        done += COST
                        val sha = Look.sha(File(f.path), stopped) { n -> done += n; tell(size) }
                        read++
                        // Written to while it was being read, so this answer may be wrong.
                        val file = File(f.path)
                        if (file.length() == size && file.lastModified() == f.modified) waiting[f.id] = sha
                    } catch (_: IOException) { unreadable++ }
                    done = goal
                    tell(size)
                    if (waiting.size >= 200 || System.nanoTime() - saved > SAVE_NS) saveShas()
                }
            }
        } finally { saveShas() }

        val files = db.known()
        val sizes = files.associate { it.facts.path to it.facts.bytes }
        val changed = files.associate { it.facts.path to it.facts.modified }
        val inside = files.filter { k -> Kind.ending(k.facts.name).let { it == "zip" || it == "apk" && !k.looked } }
        pace.start()
        inside.forEachIndexed { n, k ->
            check()
            val file = File(k.facts.path)
            if (Kind.ending(k.facts.name) == "apk") db.setInstaller(k.facts.id, installer(file))
            else {
                val items = try { ZipList.read(file) } catch (_: IOException) { null }
                // Checking the contents means reading them, so an answer is kept until one of the files beside the zip changes.
                val seal = items?.let { seal(file, it, sizes, changed) }
                if (k.facts.bytes >= BIG) show(last.copy(note = "Comparing a large zip, ${Sizes.words(k.facts.bytes)}, with the files beside it."))
                if (!k.looked || seal != k.zipSeal) db.setZip(k.facts.id, items?.let { Look.unpackedIn(file, it, sizes::get, stopped) }, seal)
            }
            show(ScanProgress("Looking at installers and zips", (n + 1f) / inside.size, "%,d of %,d".format(n + 1, inside.size), pace.left(n + 1f, inside.size.toFloat())))
        }

        check()
        show(ScanProgress("Putting the easy wins together"))
        saveWins(now)
        return ScanResult(seen.size, read, unreadable, (System.nanoTime() - began) / 1_000_000)
    }

    private fun saveWins(now: Long) =
        db.setWins(EasyWins.find(db.known().map { it.facts }, root.path, now, ZoneId.systemDefault(), ::installed))

    /** Changes when any file that could have come from this zip does. Null when none is there. */
    private fun seal(zip: File, items: List<ZipItem>, sizes: Map<String, Long>, changed: Map<String, Long>): String? {
        val bases = listOf(zip.path.substringBeforeLast('.'), zip.parent)
        val near = bases.flatMap { b -> items.map { "$b/${it.name}" } }.filter { it in sizes }
        return if (near.isEmpty()) null else near.fold(1125899906842597L) { h, p -> h * 31 + (p.hashCode().toLong() xor (sizes.getValue(p) * 1_000_003) xor changed.getValue(p)) }.toString()
    }

    /** What an APK says about itself. Android's own reader is used, and a damaged file simply says nothing. */
    private fun installer(file: File): Installer? = try {
        apps.getPackageArchiveInfo(file.path, PackageManager.PackageInfoFlags.of(0))?.let { Installer(it.packageName, it.longVersionCode, it.versionName.orEmpty().take(60)) }
    } catch (_: Exception) { null } catch (_: OutOfMemoryError) { null } catch (_: StackOverflowError) { null }

    /** The installed app's own name is used, never the one in the file. */
    private fun installed(packageName: String): InstalledApp? = try {
        val info = apps.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
        InstalledApp(info.applicationInfo?.loadLabel(apps)?.toString() ?: packageName, info.longVersionCode, info.versionName.orEmpty().take(60))
    } catch (_: PackageManager.NameNotFoundException) { null }

    private companion object {
        const val COST = 200_000L
        const val BIG = 200_000_000L
        const val SAVE_NS = 2_000_000_000L
    }
}
