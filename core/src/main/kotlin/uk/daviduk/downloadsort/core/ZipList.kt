package uk.daviduk.downloadsort.core

import java.io.File
import java.io.IOException
import java.util.zip.ZipFile

/** One file inside a zip, as the zip's own list of contents describes it. */
class ZipItem(val name: String, val bytes: Long, val crc: Long)

/**
 * Reads only the list of contents, with Android's own zip reader, and unpacks nothing. The list may be
 * damaged or made to cause harm, so its length is limited and every name is checked.
 */
object ZipList {
    private const val MAX_ITEMS = 50_000

    /** The files inside, without folders. Throws IOException for anything that is not a plain, sound zip. */
    fun read(file: File): List<ZipItem> = try {
        ZipFile(file).use { zip ->
            if (zip.size() > MAX_ITEMS) throw IOException("Too large to check")
            val out = ArrayList<ZipItem>(zip.size())
            for (item in zip.entries()) {
                val name = item.name.replace('\\', '/')
                if (!safe(name)) throw IOException("A name inside is not safe")
                if (name.endsWith('/')) continue
                if (item.size < 0 || item.crc < 0) throw IOException("The list of contents is damaged")
                out += ZipItem(name, item.size, item.crc)
            }
            out
        }
    } catch (e: IllegalArgumentException) {
        // A name that is not text.
        throw IOException("The list of contents is damaged", e)
    } catch (e: OutOfMemoryError) {
        // The reader believes the size that the zip claims for its list. One bad zip must not stop a scan.
        throw IOException("Too large to check", e)
    }

    /** No way out of the folder it is unpacked in. */
    fun safe(name: String): Boolean =
        name.isNotEmpty() && name.length < 1_000 && !name.startsWith('/') && name.none { it == '\u0000' || it == ':' } &&
            name.split('/').none { it == ".." || it == "." }
}
