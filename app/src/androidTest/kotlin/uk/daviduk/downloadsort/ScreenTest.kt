package uk.daviduk.downloadsort

import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith

/** Drives the real screens. scripts/emulator-tests.sh runs these one at a time, in order. */
@RunWith(AndroidJUnit4::class)
class ScreenTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instrumentation)
    private val app get() = instrumentation.targetContext.applicationContext as DownloadSortApp
    private val pictures get() = File(app.getExternalFilesDir(null), "shots").apply { mkdirs() }

    private fun start(activity: Class<*>) =
        app.startActivity(Intent(app, activity).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))

    private fun shell(command: String) =
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command)).use { it.readBytes().decodeToString() }

    /** The item with [text] once it has kept still, or null. Lists move while they load, and a tap then goes astray. */
    private fun settled(text: String): UiObject2? = try {
        val before = device.findObject(By.textContains(text))?.visibleBounds
        if (before == null) null else {
            SystemClock.sleep(250)
            device.findObject(By.textContains(text))?.takeIf { it.visibleBounds == before }
        }
    } catch (_: StaleObjectException) { null }

    private fun find(text: String, wait: Long = 15_000): UiObject2 {
        val end = SystemClock.uptimeMillis() + wait
        while (SystemClock.uptimeMillis() < end) {
            settled(text)?.let { return it }
            SystemClock.sleep(300)
        }
        picture("missing-${text.filter { it.isLetterOrDigit() }.take(20)}")
        throw AssertionError("\"$text\" is not on screen. On screen: ${device.findObjects(By.textContains("")).mapNotNull { it.text }.take(40)}")
    }

    /** Drags the list by a third of the screen and lets it come to rest. A tap on a moving list only stops it. */
    private fun drag(down: Boolean) {
        val low = device.displayHeight * 7 / 10; val high = device.displayHeight * 4 / 10
        device.swipe(device.displayWidth / 2, if (down) low else high, device.displayWidth / 2, if (down) high else low, 20)
        device.waitForIdle()
        SystemClock.sleep(800)
    }

    /** Scrolls until [text] shows, first down and then up, because screens stay where they were scrolled to. */
    private fun reach(text: String): UiObject2 {
        device.wait(Until.hasObject(By.textContains(text)), 2000)
        for (down in List(6) { true } + List(8) { false }) {
            try {
                (settled(text) ?: settled(text))?.let {
                    val b = it.visibleBounds
                    if (b.height() > 20 && b.bottom < device.displayHeight * 0.93 && b.top > device.displayHeight * 0.13) return it
                }
            } catch (_: StaleObjectException) { continue }
            drag(down)
        }
        return find(text, 2000)
    }

    private fun picture(name: String) { SystemClock.sleep(700); device.takeScreenshot(File(pictures, "$name.png")) }

    @Test fun step1_noInternet() {
        for (p in listOf("android.permission.INTERNET", "android.permission.ACCESS_NETWORK_STATE"))
            assertEquals(p, PackageManager.PERMISSION_DENIED, app.checkSelfPermission(p))
        try {
            Os.close(Os.socket(OsConstants.AF_INET, OsConstants.SOCK_STREAM, 0))
            fail("Android let the app open a network connection")
        } catch (e: ErrnoException) { assertTrue(e.toString(), e.errno == OsConstants.EPERM || e.errno == OsConstants.EACCES) }
    }

    @Test fun step2_lastProblemLeavesOutFileNames() {
        app.problems.note("had a pretend problem for this test", IllegalStateException("cannot read /sdcard/Download/Secret letter.pdf"))
        start(UnlockedForTests::class.java)
        find("Looks through Downloads")
        reach("Settings").click()
        find("pretend problem"); picture("settings")
        find("IllegalStateException")
        assertFalse("a file name was shown", device.hasObject(By.textContains("Secret")))
        find("Copy problem")
        device.pressBack()
        find("Looks through Downloads")
    }

    @Test fun step3_scanAndLook() {
        TestFiles.reset()
        app.root = TestFiles.root
        TestFiles.make("Letter.txt", "dear all"); TestFiles.make("Letter (1).txt", "dear all", 2)
        TestFiles.make("Film.mp4.crdownload", "half a film"); TestFiles.make("Notes/ancient.txt", daysOld = 900); TestFiles.make("Holiday plan.pdf")
        TestFiles.picture("Beach.png", Color.rgb(230, 140, 40)); TestFiles.picture("Beach (1).png", Color.rgb(230, 140, 40))
        TestFiles.zip("Trip.zip", "map.txt" to "north"); TestFiles.make("Trip/map.txt", "north")
        repeat(30) { TestFiles.make("Bill ${it + 1}.pdf", "bill number $it", 10L + it) }
        val before = TestFiles.state()

        start(UnlockedForTests::class.java)
        find("Start scan").click()
        find("Scan finished", 60_000); find("Exact copies"); picture("home")
        find("could probably go")
        find("Exact copies").click()
        find("Same as Beach.png"); find("which stays"); SystemClock.sleep(1500); picture("copies")
        find("Back").click()

        reach("All files").click()
        find("39 files"); picture("all-files")
        repeat(3) { drag(down = true) }
        assertFalse(device.hasObject(By.textContains("39 files")))
        device.findObject(By.clazz("android.widget.EditText")).text = "plan holi"
        find("Holiday plan.pdf"); find("1 file,"); picture("search")
        assertFalse("other files were found too", device.hasObject(By.textContains("Bill 1")))
        find("Back").click()
        find("All files")
        assertEquals("looking must not touch a file", before, TestFiles.state())
        TestFiles.reset()
    }

    /** Needs the PIN 1234, which the script sets first. */
    @Test fun step4_lockAndScreenshotBlock() {
        start(MainActivity::class.java)
        unlock()
        find("Looks through Downloads", 20_000)
        val shot = instrumentation.uiAutomation.takeScreenshot()
        if (shot != null) {
            // Everything the app draws must come out black.
            val middle = (0 until 400).map { shot.getPixel(shot.width / 20 * (it % 19 + 1), shot.height / 4 + it * shot.height / 1000) }
            assertTrue("the screen could be captured", middle.all { Color.red(it) + Color.green(it) + Color.blue(it) < 12 })
        }
        // Coming straight back can beat Android to stopping the app, so try that as well.
        for (away in listOf(1500L, 0L, 5000L)) {
            device.pressHome()
            SystemClock.sleep(away)
            app.startActivity(app.packageManager.getLaunchIntentForPackage(app.packageName)!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            SystemClock.sleep(2500)
            assertFalse("content showed without unlocking after $away ms away", device.hasObject(By.textContains("Looks through Downloads")))
            unlock()
            find("Looks through Downloads", 20_000)
        }
    }

    private fun unlock() {
        find("Unlock DownloadSort", 20_000)
        SystemClock.sleep(1500)
        shell("input text 1234")
        SystemClock.sleep(300)
        shell("input keyevent 66")
    }
}
