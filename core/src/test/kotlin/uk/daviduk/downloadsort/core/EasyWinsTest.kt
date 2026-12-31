package uk.daviduk.downloadsort.core

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.file.Files
import java.time.ZoneId
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class EasyWinsTest {
    @get:Rule val temp = TemporaryFolder()
    private val day = 86_400_000L
    private val now = 1_800_000_000_000L
    private val root = "/d"
    private var ids = 0L
    private fun f(path: String, bytes: Long = 5, age: Long = 30, sha: String? = null, unpacked: String? = null) =
        Facts(++ids, "$root/$path", bytes, now - age * day, sha, unpacked)

    private fun wins(vararg files: Facts): Map<String, List<Win>> {
        val names = files.associate { it.id to it.path.removePrefix("$root/") }
        return EasyWins.find(files.toList(), root, now, ZoneId.of("UTC")).groupBy({ names.getValue(it.fileId) }, { it.win })
    }

    @Test fun kindsComeFromTheName() {
        assertEquals("pdf", Kind.ending("Bill.PDF")); assertEquals("jpeg", Kind.ending("a.b.jpeg"))
        for (n in listOf("README", ".jpg", "x.", "odd.j pg", "v1.2-final")) assertEquals(n, "", Kind.ending(n))
        for ((type, kind) in listOf(
            null to Kind.OTHER, "application/pdf" to Kind.PDF, "image/jpeg" to Kind.IMAGE, "text/csv" to Kind.SHEET, "text/plain" to Kind.DOCUMENT, "text/html" to Kind.WEB,
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document" to Kind.DOCUMENT,
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" to Kind.SHEET,
            "application/vnd.openxmlformats-officedocument.presentationml.presentation" to Kind.SLIDES,
            "application/zip" to Kind.ARCHIVE, "application/octet-stream" to Kind.OTHER,
        )) assertEquals(type, kind, Kind.of("x", type))
        for (n in listOf("a.apk", "a.apks", "a.APKM", "a.xapk")) assertTrue(n, Kind.isInstaller(n))
        for (n in listOf("a.zip", "apk", "a.apkmirror")) assertFalse(n, Kind.isInstaller(n))
        assertEquals("Bill.pdf", Names.withoutCopyMark("Bill (12).pdf"))
        assertEquals("Bill.pdf", Names.withoutCopyMark("Bill - Copy (2).pdf"))
        for (n in listOf("(1).pdf", "Photocopy.pdf", "Budget (2024).pdf", "Bill.pdf")) assertFalse(n, Names.hasCopyMark(n))
        assertTrue(Names.isUnfinished("film.mp4.crdownload")); assertTrue(Names.isUnfinished(".pending-1700000000-a.pdf"))
        assertFalse(Names.isUnfinished("spare part.pdf"))
    }

    @Test fun sizesReadWell() {
        assertEquals(listOf("0 bytes", "1 byte", "999 bytes", "1 KB", "1.0 MB", "9.9 MB", "10 MB", "315 MB", "1.0 GB", "2.5 GB"),
            listOf(0L, 1, 999, 1_000, 999_600, 9_940_000, 9_960_000, 315_300_000, 999_600_000, 2_481_831_936).map(Sizes::words))
    }

    @Test fun oneCopyAlwaysStays() {
        assertEquals(mapOf("Bill (1).pdf" to listOf(Win.COPY)), wins(f("Bill.pdf", age = 3, sha = "a"), f("Bill (1).pdf", age = 9, sha = "a")))
        // The one already put in a folder stays.
        assertEquals(mapOf("Bill.pdf" to listOf(Win.COPY)), wins(f("Bill.pdf", sha = "a"), f("Bills/Bill (1).pdf", sha = "a")))
        // Two folders: worth a look and no more.
        assertEquals(listOf(listOf(Win.TWIN)), wins(f("Bills/a.pdf", sha = "a"), f("Home/a.pdf", sha = "a")).values.toList())
        assertEquals(listOf(listOf(Win.TWIN)), wins(f("site/red.png", sha = "a"), f("site/blue.png", sha = "a")).values.toList())
        assertEquals(mapOf("Bills/a (1).pdf" to listOf(Win.COPY)), wins(f("Bills/a.pdf", sha = "a"), f("Bills/a (1).pdf", sha = "a")))
        assertTrue(wins(f("a.pdf", sha = "a"), f("b.pdf", sha = "b"), f("c.pdf"), f("d.pdf")).isEmpty())
        val random = Random(1)
        repeat(300) {
            val files = List(random.nextInt(2, 9)) { n -> f(listOf("", "A/", "B/").random(random) + "x$n" + listOf("", " (1)").random(random) + ".pdf", age = random.nextLong(1, 90), sha = "abc"[random.nextInt(3)].toString()) }
            val copies = EasyWins.find(files, root, now, ZoneId.of("UTC")).filter { it.win == Win.COPY }.map { it.fileId }.toSet()
            for ((_, same) in files.groupBy { it.sha }) assertTrue(same.any { it.id !in copies })
        }
    }

    @Test fun installersAreToldByNameAndOnlyWorthALook() {
        val found = wins(f("Some app.apk"), f("Folder/bundle.XAPK"), f("today.apk", age = 0), f("empty.apk", 0), f("apk notes.txt"))
        assertEquals(listOf(Win.INSTALLER), found["Some app.apk"]); assertEquals(listOf(Win.INSTALLER), found["Folder/bundle.XAPK"])
        assertEquals(listOf(Win.EMPTY), found["empty.apk"]); assertEquals(3, found.size)
        assertFalse("it cannot know that the app is installed", Win.INSTALLER.suggestsDelete)
    }

    @Test fun theOtherRules() {
        val found = wins(
            f("a.crdownload", 500), f("new.part", 500, age = 0), f("empty.txt", 0), f("fresh.txt", 0, age = 0), f("half.part", 0),
            f("big.mp4", 100_000_000), f("nearly.mp4", 99_999_999), f("old.pdf", age = 731), f("Receipts/old.pdf", age = 731), f("future.pdf", age = -400),
            f("z.zip", unpacked = "/d/z"),
        )
        assertEquals(mapOf("a.crdownload" to listOf(Win.UNFINISHED), "empty.txt" to listOf(Win.EMPTY), "half.part" to listOf(Win.UNFINISHED),
            "big.mp4" to listOf(Win.LARGE), "old.pdf" to listOf(Win.OLD), "z.zip" to listOf(Win.UNPACKED)), found)
    }

    // Real files, all made up.

    private fun make(path: String, text: String = path) = File(temp.root, path).apply { parentFile!!.mkdirs(); writeText(text) }
    private fun zip(path: String, vararg items: Pair<String, String>) = File(temp.root, path).also { file ->
        ZipOutputStream(file.outputStream()).use { z -> for ((n, t) in items) { z.putNextEntry(ZipEntry(n)); if (!n.endsWith("/")) z.write(t.toByteArray()); z.closeEntry() } }
    }

    @Test fun listsFilesAndLeavesHiddenOnesAlone() {
        make("a.txt"); make("Sub/Deep/b.txt"); make(".hidden"); make(".bin/c.txt"); make(".pending-17-d.pdf"); File(temp.root, "none").mkdir()
        Files.createSymbolicLink(File(temp.root, "link").toPath(), File("/etc").toPath())
        val names = Look.list(temp.root).map { it.path.removePrefix(temp.root.path + "/") }.sorted()
        assertEquals(listOf(".pending-17-d.pdf", "Sub/Deep/b.txt", "a.txt"), names)
        assertThrows(IOException::class.java) { Look.list(File(temp.root, "gone")) }
        assertThrows(Stopped::class.java) { Look.list(temp.root, stopped = { true }) }
    }

    @Test fun comparesFiles() {
        val a = make("a", "x".repeat(300_000)); val b = make("b", "x".repeat(150_000) + "y" + "x".repeat(149_999))
        assertEquals(Look.ends(a), Look.ends(b)); assertNotEquals(Look.sha(a), Look.sha(b))
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", Look.sha(make("c", "abc")))
        Look.ends(make("tiny", "z")); assertThrows(Stopped::class.java) { Look.sha(a, { true }) }
    }

    private fun where(z: File): String? {
        val sizes = Look.list(temp.root).associate { it.path to it.bytes }
        return Look.unpackedIn(z, ZipList.read(z), sizes::get)?.removePrefix(temp.root.path)
    }

    @Test fun noticesAFileThatChangedMeanwhile() {
        val file = make("a", "abc")
        // Not on a whole second: two clocks that round differently would call this file changed.
        java.nio.file.Files.setLastModifiedTime(file.toPath(), java.nio.file.attribute.FileTime.fromMillis(1_700_000_000_567))
        val seen = Look.list(temp.root).single { it.path == file.path }
        assertEquals(1_700_000_000_567, seen.modified)
        assertTrue(Look.unchanged(seen.path, seen.bytes, seen.modified))
        assertFalse(Look.unchanged(seen.path, seen.bytes, 1_700_000_000_000)); assertFalse(Look.unchanged(seen.path, 4, seen.modified))
        file.delete(); assertFalse(Look.unchanged(seen.path, seen.bytes, seen.modified))
    }

    @Test fun findsUnpackedZips() {
        val z = zip("Trip.zip", "map.txt" to "north", "days/" to "", "days/one.txt" to "walk", "__MACOSX/._map.txt" to "junk")
        assertNull(where(z))
        make("Trip/map.txt", "north"); assertNull("only half of it is there", where(z))
        val one = make("Trip/days/one.txt", "wade"); assertNull("same size, other contents", where(z))
        one.writeText("walk"); assertEquals("/Trip", where(z))
        val loose = zip("Loose.zip", "note.txt" to "hello"); make("note.txt", "hello"); assertEquals("", where(loose))
        assertNull(where(zip("nothing.zip", "empty.txt" to "").also { make("empty.txt", "") }))
    }

    @Test fun badZipsAreRefused() {
        for (n in listOf("../../evil", "/etc/x", "a/../../b", "..\\up", "C:/x")) {
            assertThrows(n, IOException::class.java) { ZipList.read(zip("bad.zip", n to "x")) }
        }
        assertThrows(IOException::class.java) { ZipList.read(make("not.zip", "this is no zip")) }
        assertThrows(IOException::class.java) { ZipList.read(make("none.zip", "")) }
        val good = zip("good.zip", *Array(20) { "f$it" to "text $it" }).readBytes()
        // However it is cut or changed, it gives an answer or a plain error, and never hangs or runs out of memory.
        val random = Random(7); val file = File(temp.root, "broken.zip")
        repeat(3000) {
            val b = if (it % 3 == 0) good.copyOf(random.nextInt(good.size)) else good.copyOf()
            if (b.isNotEmpty()) repeat(random.nextInt(1, 6)) { b[maxOf(0, b.size - 1 - random.nextInt(minOf(b.size, 1400)))] = random.nextInt().toByte() }
            file.writeBytes(b)
            try { ZipList.read(file) } catch (_: IOException) {}
        }
        // One that claims a list of nearly 4 GB.
        RandomAccessFile(File(temp.root, "claims.zip").apply { writeBytes(good) }, "rw").use { it.seek(it.length() - 10); it.write(byteArrayOf(-2, -1, -1, -1)) }
        assertThrows(IOException::class.java) { ZipList.read(File(temp.root, "claims.zip")) }
    }

    @Test fun tenThousandFilesAreQuick() {
        val files = List(10_000) { n -> f(if (n % 3 == 0) "F${n % 40}/x$n.pdf" else "x$n.pdf", 1000L + n % 700, n % 1500L, sha = if (n % 2 == 0) "s${n % 900}" else null) }
        val start = System.nanoTime()
        val found = EasyWins.find(files, root, now, ZoneId.of("UTC"))
        val ms = (System.nanoTime() - start) / 1_000_000
        assertTrue("$ms ms", ms < 2_000); assertTrue(found.size > 3000)
    }
}
