package uk.daviduk.downloadsort.scan

import java.io.File
import java.time.ZoneId
import uk.daviduk.downloadsort.core.EasyWins
import uk.daviduk.downloadsort.core.Look
import uk.daviduk.downloadsort.core.Pace
import uk.daviduk.downloadsort.core.Stopped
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

        check()
        show(ScanProgress("Putting the easy wins together"))
        saveWins(now)
        return ScanResult(seen.size, 0, unreadable, (System.nanoTime() - began) / 1_000_000)
    }

    private fun saveWins(now: Long) =
        db.setWins(EasyWins.find(db.known().map { it.facts }, root.path, now, ZoneId.systemDefault()))
}
