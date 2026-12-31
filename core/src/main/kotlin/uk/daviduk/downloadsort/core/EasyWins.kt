package uk.daviduk.downloadsort.core

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Reasons found without any AI, in the order they are shown. */
enum class Win(val title: String, val about: String, /** False when it is only worth a look. */ val suggestsDelete: Boolean) {
    COPY("Exact copies", "The same file, byte for byte, is kept somewhere else in Downloads.", true),
    INSTALLED("Installers for apps you have", "The app is already on this phone, in this version or a newer one.", true),
    UNPACKED("Zips already unpacked", "Everything inside is already beside the zip, compared by checksum.", true),
    UNFINISHED("Unfinished downloads", "These never finished and have not changed for at least a day.", true),
    EMPTY("Empty files", "There is nothing in them.", true),
    LARGE("Very large files", "Each is 100 MB or more. Only you know if you still need it.", false),
    TWIN("The same file in two folders", "You may have put it in both on purpose.", false),
    OLD("Untouched for years", "Loose in Downloads and not changed for two years or more.", false),
}

/** What an installer says it is. */
class Installer(val packageName: String, val code: Long, val version: String)

/** The copy of that app on this phone. */
class InstalledApp(val title: String, val code: Long, val version: String)

/** Everything known about one file. [sha] is only worked out when another file has the same size. */
class Facts(
    val id: Long, val path: String, val bytes: Long, val modified: Long,
    val sha: String? = null, val installer: Installer? = null, val unpackedIn: String? = null,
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
    fun find(files: List<Facts>, root: String, now: Long, zone: ZoneId, installed: (String) -> InstalledApp?): List<Found> {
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
        for (f in files) {
            val quiet = now - f.modified
            if (Names.isUnfinished(f.name)) {
                if (quiet >= DAY) out += Found(f.id, Win.UNFINISHED, "Stopped ${month(f.modified, zone)}")
            } else if (f.bytes == 0L) {
                if (quiet >= DAY) out += Found(f.id, Win.EMPTY, "0 bytes")
            }
            f.installer?.let { i -> installed(i.packageName)?.let { app -> compare(i, app) } }?.let { out += Found(f.id, Win.INSTALLED, it) }
            f.unpackedIn?.let { out += Found(f.id, Win.UNPACKED, "Everything in it is already in ${shown(it)}") }
            if (f.bytes >= LARGE_BYTES) out += Found(f.id, Win.LARGE, Sizes.words(f.bytes))
            if (f.folder == root && quiet >= OLD_MS) out += Found(f.id, Win.OLD, "Not changed since ${month(f.modified, zone)}")
        }
        return out
    }

    /** Null when the installer may still be wanted: a newer version, or another build of the same one, as test builds are. */
    private fun compare(file: Installer, app: InstalledApp): String? = when {
        app.code > file.code -> "You have a newer ${app.title}: ${app.version}. This is ${file.version}"
        app.code == file.code && app.version == file.version -> "${app.title} ${app.version} is installed"
        else -> null
    }

    private fun month(at: Long, zone: ZoneId) = MONTH.format(Instant.ofEpochMilli(at).atZone(zone))
}
