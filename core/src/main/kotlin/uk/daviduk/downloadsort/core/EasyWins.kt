package uk.daviduk.downloadsort.core

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Reasons found without any AI, in the order they are shown. */
enum class Win(val title: String, val about: String, /** False when it is only worth a look. */ val suggestsDelete: Boolean) {
    COPY("Exact copies", "The same file, byte for byte, is kept somewhere else in Downloads.", true),
    UNFINISHED("Unfinished downloads", "These never finished and have not changed for at least a day.", true),
    EMPTY("Empty files", "There is nothing in them.", true),
    INSTALLER("App installers", "Files that put an app on the phone. Once the app is on it, they are rarely needed again.", false),
    UNPACKED("Zips that may be unpacked", "A folder with the same name is beside each one. The zip itself is never opened, so check the folder first.", false),
    LARGE("Very large files", "Each is 100 MB or more. Only you know if you still need it.", false),
    TWIN("The same file in two folders", "You may have put it in both on purpose.", false),
    OLD("Untouched for years", "Loose in Downloads and not changed for two years or more.", false),
}

/** Everything known about one file. [sha] is only worked out when another file has the same size. */
class Facts(
    val id: Long, val path: String, val bytes: Long, val modified: Long,
    val sha: String? = null,
) {
    val name get() = path.substringAfterLast('/')
    val folder get() = path.substringBeforeLast('/')
}

class Found(val fileId: Long, val win: Win, val reason: String)

object EasyWins {
    const val LARGE_BYTES = 100_000_000L
    private const val DAY = 86_400_000L
    const val OLD_MS = 730 * DAY
    private val MONTH = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.UK)

    /** [root] is the Downloads folder. A file straight inside it is loose, and one in a folder counts as sorted. */
    fun find(files: List<Facts>, root: String, now: Long, zone: ZoneId): List<Found> {
        val out = ArrayList<Found>()
        fun shown(folder: String) = if (folder == root) "Downloads" else folder.removePrefix("$root/")

        for ((_, same) in files.filter { it.sha != null && it.bytes > 0 }.groupBy { it.sha }) {
            if (same.size < 2) continue
            val keep = same.minWith(
                compareBy<Facts> { it.folder == root }.thenBy { Names.hasCopyMark(it.name) }.thenBy { it.modified }.thenBy { it.path.length }.thenBy { it.path },
            )
            for (f in same) if (f !== keep) {
                // In a folder, a file may belong with its neighbours, so only plain second copies are suggested there.
                val spare = f.folder == root || f.folder == keep.folder && Names.withoutCopyMark(f.name) == Names.withoutCopyMark(keep.name)
                val where = "${keep.name}, in ${shown(keep.folder)}"
                out += if (spare) Found(f.id, Win.COPY, "Same as $where, which stays") else Found(f.id, Win.TWIN, "Same as $where")
            }
        }
        // Every folder with a file somewhere in it.
        val folders = HashSet<String>()
        for (f in files) { var folder = f.folder; while (folder.length > root.length && folders.add(folder)) folder = folder.substringBeforeLast('/') }
        for (f in files) {
            val quiet = now - f.modified
            if (Names.isUnfinished(f.name)) {
                if (quiet >= DAY) out += Found(f.id, Win.UNFINISHED, "Stopped ${month(f.modified, zone)}")
            } else if (f.bytes == 0L) {
                if (quiet >= DAY) out += Found(f.id, Win.EMPTY, "0 bytes")
            }
            // Told by the name alone. This app never opens an installer or asks which apps are on the phone.
            if (Kind.of(f.name) == Kind.INSTALLER && f.bytes > 0 && quiet >= DAY) out += Found(f.id, Win.INSTALLER, "Not needed once the app is installed")
            // Told by the names alone: see docs/DESIGN.md for why no zip is opened here.
            if (Kind.ending(f.name) == "zip" && f.bytes > 0 && f.path.dropLast(4) in folders) out += Found(f.id, Win.UNPACKED, "Beside a folder called ${f.name.dropLast(4)}")
            if (f.bytes >= LARGE_BYTES) out += Found(f.id, Win.LARGE, Sizes.words(f.bytes))
            if (f.folder == root && quiet >= OLD_MS) out += Found(f.id, Win.OLD, "Not changed since ${month(f.modified, zone)}")
        }
        return out
    }

    private fun month(at: Long, zone: ZoneId) = MONTH.format(Instant.ofEpochMilli(at).atZone(zone))
}
