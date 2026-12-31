package uk.daviduk.downloadsort

import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import uk.daviduk.downloadsort.core.Stopped
import uk.daviduk.downloadsort.core.Win
import uk.daviduk.downloadsort.data.Db
import uk.daviduk.downloadsort.scan.ScanProgress
import uk.daviduk.downloadsort.scan.Scanner

@RunWith(AndroidJUnit4::class)
class ScanTest {
    private val app get() = TestFiles.app
    private lateinit var db: Db

    @Before fun start() { TestFiles.reset(); app.deleteDatabase("scan-test.db"); db = Db(app, "scan-test.db") }
    @After fun end() { db.close(); app.deleteDatabase("scan-test.db"); TestFiles.reset() }

    private fun scan(stopped: () -> Boolean = { false }, progress: (ScanProgress) -> Unit = {}) =
        Scanner(db, TestFiles.root).scan(stopped, progress = progress)
    private fun names(win: Win) = db.items(win).map { it.name }.toSet()

    @Test fun findsEveryKindOfEasyWin() {
        TestFiles.make("Letter.txt", "dear all"); TestFiles.make("Letter (1).txt", "dear all", 2)
        TestFiles.make("film.mp4.crdownload"); TestFiles.make("nothing.txt", ""); TestFiles.make("ancient.txt", daysOld = 900)
        TestFiles.zip("Trip.zip", "map.txt" to "north", "days/one.txt" to "walk"); TestFiles.make("Trip/map.txt", "north"); TestFiles.make("Trip/days/one.txt", "walk")
        TestFiles.zip("Closed.zip", "x.txt" to "not unpacked")
        // A real installer, only ever told by its name.
        File(app.applicationInfo.sourceDir).copyTo(File(TestFiles.root, "DownloadSort.apk")).setLastModified(System.currentTimeMillis() - 5 * TestFiles.DAY)
        // Damaged or dangerous files must never stop a scan.
        TestFiles.make("broken.apk", "not an app"); TestFiles.make("broken.zip", "not a zip"); TestFiles.zip("escape.zip", "../../../evil.txt" to "x")
        TestFiles.make("odd \u202Etxt.exe \uD83D\uDE00 'quote' %s.pdf"); TestFiles.make("x".repeat(200) + ".pdf")
        val before = TestFiles.state()
        // Android's two ways to ask for a file's time do not agree, which once hid every exact copy.
        val letter = File(TestFiles.root, "Letter.txt")
        Log.i("DownloadSortTest", "one file's time: File says ${letter.lastModified()}, the listing says ${Files.getLastModifiedTime(letter.toPath()).toMillis()}")

        val result = scan()
        assertEquals(before.size, result.files); assertEquals(0, result.unreadable)
        assertEquals(setOf("Letter (1).txt"), names(Win.COPY))
        assertEquals(setOf("DownloadSort.apk", "broken.apk"), names(Win.INSTALLER))
        assertTrue("this build opens no zip", names(Win.UNPACKED).isEmpty())
        assertEquals(setOf("film.mp4.crdownload"), names(Win.UNFINISHED))
        assertEquals(setOf("nothing.txt"), names(Win.EMPTY))
        assertEquals(setOf("ancient.txt"), names(Win.OLD))
        assertEquals("a scan must not touch a file", before, TestFiles.state())

        // A changed file is looked at again, and one that has gone is forgotten.
        TestFiles.make("Letter (1).txt", "dear you", 1); TestFiles.make("Trip/map.txt", "south", 1); File(TestFiles.root, "nothing.txt").delete()
        assertEquals(before.size - 1, scan().files)
        for (w in listOf(Win.COPY, Win.UNPACKED, Win.EMPTY)) assertTrue(w.name, names(w).isEmpty())
    }

    @Test fun tenThousandFiles() {
        val n = 10_000
        // Pairs of the same size: every tenth pair is also the same inside.
        for (i in 0 until n / 2) {
            val folder = if (i % 4 == 0) "Folder ${i % 50}/" else ""
            val text = "file %05d ".format(i).repeat(20)
            TestFiles.make("$folder$i.txt", text, 1L + i % 700)
            TestFiles.make("$i copy.txt", if (i % 10 == 0) text else text.reversed(), 1L + i % 700)
        }
        val before = TestFiles.state()
        // Stopped halfway through reading: what was read is kept.
        var part = 0f
        try { scan({ part > 0.5f }) { p -> if (p.stage.contains("copies")) part = p.part ?: part; }; fail("it was not stopped") } catch (_: Stopped) {}
        val kept = db.known().count { it.facts.sha != null }
        assertTrue("$kept kept", kept in n / 4 until n)
        // The rules that need no reading have already answered.
        assertEquals(n, db.total().first)

        var longest = 0L; var last = SystemClock.elapsedRealtime()
        val second = scan { val now = SystemClock.elapsedRealtime(); longest = maxOf(longest, now - last); last = now }
        assertEquals("it did not carry on", n - kept, second.read)
        assertEquals(n / 20, db.items(Win.COPY).size)
        val third = scan()
        assertEquals("nothing had changed", 0, third.read)
        assertEquals("a scan must not touch a file", before, TestFiles.state())

        val opened = SystemClock.elapsedRealtime(); val all = db.items(); val ms = SystemClock.elapsedRealtime() - opened
        assertEquals(n, all.size)
        Log.i("DownloadSortTest", "10,000 files: rest of the first scan ${second.ms} ms, scan with nothing new ${third.ms} ms, longest without news $longest ms, opening the whole list $ms ms")
        assertTrue("the list took $ms ms", ms < 3000)
    }

    @Test fun losingAccessForgetsNothing() {
        TestFiles.make("a.txt"); scan(); assertEquals(1, db.total().first)
        TestFiles.root.deleteRecursively()
        try { scan(); fail("a missing folder must be an error") } catch (_: java.io.IOException) {}
        assertEquals(1, db.total().first)
        assertNull(db.setting("nothing"))
    }
}
