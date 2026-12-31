package uk.daviduk.downloadsort.core

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.attribute.BasicFileAttributes
import java.security.MessageDigest
import java.util.zip.CRC32

/** A file as the folder lists it. */
class Seen(val path: String, val bytes: Long, val modified: Long)

/** Thrown inside long work when the user pressed Stop. */
class Stopped : Exception("Stopped")

/** Reads folders and files. Nothing here can change, move or delete one. */
object Look {
    private const val DEPTH = 40

    /**
     * Every file under [root]. Hidden files and folders are left out, apart from Android's own
     * unfinished downloads. A folder that cannot be read is counted in [onUnreadable] and skipped,
     * but if [root] itself cannot be read this fails, so a lost permission never looks like an empty folder.
     */
    fun list(root: File, onUnreadable: () -> Unit = {}, onCount: (Int) -> Unit = {}, stopped: () -> Boolean = { false }): List<Seen> {
        val out = ArrayList<Seen>()
        fun folder(dir: Path, depth: Int) {
            Files.newDirectoryStream(dir).use { items ->
                for (item in items) {
                    if (stopped()) throw Stopped()
                    val name = item.fileName.toString()
                    if (name.startsWith(".") && !Names.isUnfinished(name)) continue
                    val a = try { Files.readAttributes(item, BasicFileAttributes::class.java, LinkOption.NOFOLLOW_LINKS) } catch (_: IOException) { continue }
                    if (a.isDirectory) {
                        if (depth < DEPTH) try { folder(item, depth + 1) } catch (_: IOException) { onUnreadable() } catch (_: java.nio.file.DirectoryIteratorException) { onUnreadable() }
                        else onUnreadable()
                    } else if (a.isRegularFile) {
                        out += Seen(item.toString(), a.size(), a.lastModifiedTime().toMillis())
                        if (out.size % 100 == 0) onCount(out.size)
                    }
                }
            }
        }
        folder(root.toPath(), 0)
        return out
    }

    /**
     * True when the file still has the size and time that [list] gave it. Always asked in the same way as
     * [list], because on Android that gives whole seconds, while lastModified on File has the thousandths too.
     */
    fun unchanged(path: String, bytes: Long, modified: Long): Boolean = try {
        val a = Files.readAttributes(File(path).toPath(), BasicFileAttributes::class.java, LinkOption.NOFOLLOW_LINKS)
        a.size() == bytes && a.lastModifiedTime().toMillis() == modified
    } catch (_: IOException) { false }

    /** SHA-256 of the whole file. [onRead] hears of each piece. */
    fun sha(file: File, stopped: () -> Boolean = { false }, onRead: (Int) -> Unit = {}): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val piece = ByteArray(256 * 1024)
            while (true) {
                if (stopped()) throw Stopped()
                val n = input.read(piece)
                if (n < 0) break
                digest.update(piece, 0, n); onRead(n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    const val ENDS = 64 * 1024

    /** The start and end of a file. Two large files that differ here need not be read in full. */
    fun ends(file: File): String = RandomAccessFile(file, "r").use { f ->
        val digest = MessageDigest.getInstance("SHA-256")
        val piece = ByteArray(minOf(ENDS.toLong(), f.length()).toInt())
        f.readFully(piece); digest.update(piece)
        f.seek(f.length() - piece.size); f.readFully(piece); digest.update(piece)
        digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun crc(file: File, stopped: () -> Boolean = { false }): Long {
        val crc = CRC32()
        file.inputStream().use { input ->
            val piece = ByteArray(256 * 1024)
            while (true) {
                if (stopped()) throw Stopped()
                val n = input.read(piece)
                if (n < 0) break
                crc.update(piece, 0, n)
            }
        }
        return crc.value
    }

    /**
     * The folder where everything in [zip] already is, or null. [sizeOf] gives the size of a file that
     * the scan found, and only when every size fits are the files read and compared with the zip's own
     * checksums. The zip is not unpacked.
     */
    fun unpackedIn(zip: File, items: List<ZipItem>, sizeOf: (String) -> Long?, stopped: () -> Boolean = { false }): String? {
        val wanted = items.filterNot { it.name.startsWith("__MACOSX/") || it.name.endsWith(".DS_Store") }
        if (wanted.isEmpty() || wanted.sumOf { it.bytes } == 0L) return null
        val here = zip.parent ?: return null
        val own = "$here/${zip.name.dropLast(Kind.ending(zip.name).length + 1)}"
        return listOf(own, here).firstOrNull { base ->
            wanted.all { sizeOf("$base/${it.name}") == it.bytes } &&
                try { wanted.all { crc(File("$base/${it.name}"), stopped) == it.crc } } catch (_: IOException) { false }
        }
    }
}
