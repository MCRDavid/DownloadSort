package uk.daviduk.downloadsort.scan

import java.io.File
import java.io.IOException
import java.time.ZoneId
import uk.daviduk.downloadsort.core.EasyWins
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
class Scanner(private val db: Db, private val root: File) {
    /**
     * [rest] waits when the phone is warm, and says so through the function it is given. [ready] hears when
     * the first answers can be shown, which is long before the scan is over.
     */
    fun scan(
        stopped: () -> Boolean, rest: ((String?) -> Unit) -> Unit = {}, ready: () -> Unit = {},
        now: Long = System.currentTimeMillis(), progress: (ScanProgress) -> Unit,
    ): ScanResult {
        val began = System.nanoTime()
        var unreadable = 0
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

        val pace = Pace { System.nanoTime() / 1_000_000 }
        val files = db.known()
        val sizes = files.associate { it.facts.path to it.facts.bytes }
        val changed = files.associate { it.facts.path to it.facts.modified }
        val inside = files.filter { k -> Kind.ending(k.facts.name) == "zip" }
        pace.start()
        inside.forEachIndexed { n, k ->
            check()
            val file = File(k.facts.path)
            val items = try { ZipList.read(file) } catch (_: IOException) { null }
            // Checking the contents means reading them, so an answer is kept until one of the files beside the zip changes.
            val seal = items?.let { seal(file, it, sizes, changed) }
            if (k.facts.bytes >= BIG) show(last.copy(note = "Comparing a large zip, ${Sizes.words(k.facts.bytes)}, with the files beside it."))
            if (!k.looked || seal != k.zipSeal) db.setZip(k.facts.id, items?.let { Look.unpackedIn(file, it, sizes::get, stopped) }, seal)
            show(ScanProgress("Looking at zips", (n + 1f) / inside.size, "%,d of %,d".format(n + 1, inside.size), pace.left(n + 1f, inside.size.toFloat())))
        }

        check()
        show(ScanProgress("Putting the easy wins together"))
        saveWins(now)
        return ScanResult(seen.size, 0, unreadable, (System.nanoTime() - began) / 1_000_000)
    }

    private fun saveWins(now: Long) =
        db.setWins(EasyWins.find(db.known().map { it.facts }, root.path, now, ZoneId.systemDefault()))

    /** Changes when any file that could have come from this zip does. Null when none is there. */
    private fun seal(zip: File, items: List<ZipItem>, sizes: Map<String, Long>, changed: Map<String, Long>): String? {
        val bases = listOf(zip.path.substringBeforeLast('.'), zip.parent)
        val near = bases.flatMap { b -> items.map { "$b/${it.name}" } }.filter { it in sizes }
        return if (near.isEmpty()) null else near.fold(1125899906842597L) { h, p -> h * 31 + (p.hashCode().toLong() xor (sizes.getValue(p) * 1_000_003) xor changed.getValue(p)) }.toString()
    }

    private companion object {
        const val BIG = 200_000_000L
    }
}
