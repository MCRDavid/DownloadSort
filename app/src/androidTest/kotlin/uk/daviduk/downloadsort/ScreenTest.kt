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
        find("Nothing to sort yet"); picture("home")
        find("Settings").click()
        find("pretend problem"); picture("settings")
        find("IllegalStateException")
        assertFalse("a file name was shown", device.hasObject(By.textContains("Secret")))
        find("Copy problem")
        device.pressBack()
        find("Nothing to sort yet")
    }

    /** Needs the PIN 1234, which the script sets first. */
    @Test fun step3_lockAndScreenshotBlock() {
        start(MainActivity::class.java)
        unlock()
        find("Nothing to sort yet", 20_000)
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
            assertFalse("content showed without unlocking after $away ms away", device.hasObject(By.textContains("Nothing to sort yet")))
            unlock()
            find("Nothing to sort yet", 20_000)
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
