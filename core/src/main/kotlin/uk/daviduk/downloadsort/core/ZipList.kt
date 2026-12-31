package uk.daviduk.downloadsort.core

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile

/** One file inside a zip, as the zip's own list of contents describes it. */
class ZipItem(val name: String, val bytes: Long, val crc: Long)

/**
 * Reads only the list at the end of a zip, and unpacks nothing. The list may be damaged or
 * made to cause harm, so its size and length are limited and every name is checked.
 */
object ZipList {
    private const val MAX_LIST = 16 * 1024 * 1024
    private const val MAX_ITEMS = 50_000
    private const val END = 0x06054b50
    private const val ITEM = 0x02014b50

    /** The files inside, without folders. Throws IOException for anything that is not a plain, sound zip. */
    fun read(file: File): List<ZipItem> = RandomAccessFile(file, "r").use { f ->
        val tail = ByteArray(minOf(f.length(), 22L + 65_535).toInt())
        f.seek(f.length() - tail.size); f.readFully(tail)
        val end = (tail.size - 22 downTo 0).firstOrNull { int(tail, it) == END } ?: throw IOException("Not a zip")
        val count = short(tail, end + 10)
        val size = int(tail, end + 12).toLong() and 0xffffffffL
        val start = int(tail, end + 16).toLong() and 0xffffffffL
        // The larger kind of zip (over 4 GB or 65,535 files) is left alone.
        if (count == 0xffff || size == 0xffffffffL || start == 0xffffffffL) throw IOException("Too large to check")
        if (count > MAX_ITEMS || size > MAX_LIST || start + size > f.length()) throw IOException("The list of contents is not believable")
        val list = ByteArray(size.toInt())
        f.seek(start); f.readFully(list)

        val out = ArrayList<ZipItem>(count)
        var i = 0
        repeat(count) {
            if (i + 46 > list.size || int(list, i) != ITEM) throw IOException("The list of contents is damaged")
            val nameSize = short(list, i + 28)
            val next = i + 46 + nameSize + short(list, i + 30) + short(list, i + 32)
            if (next > list.size) throw IOException("The list of contents is damaged")
            val name = String(list, i + 46, nameSize, Charsets.UTF_8).replace('\\', '/')
            if (!safe(name)) throw IOException("A name inside is not safe")
            if (!name.endsWith('/')) {
                out += ZipItem(name, int(list, i + 24).toLong() and 0xffffffffL, int(list, i + 16).toLong() and 0xffffffffL)
            }
            i = next
        }
        out
    }

    /** No way out of the folder it is unpacked in. */
    fun safe(name: String): Boolean =
        name.isNotEmpty() && name.length < 1_000 && !name.startsWith('/') && name.none { it == '\u0000' || it == ':' } &&
            name.split('/').none { it == ".." || it == "." }

    private fun short(b: ByteArray, i: Int) = (b[i].toInt() and 255) or ((b[i + 1].toInt() and 255) shl 8)
    private fun int(b: ByteArray, i: Int) = short(b, i) or (short(b, i + 2) shl 16)
}
