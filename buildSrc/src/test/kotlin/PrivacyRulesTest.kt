import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

class PrivacyRulesTest {
    private fun manifest(body: String) = File.createTempFile("manifest", ".xml").apply {
        deleteOnExit()
        writeText("""<manifest xmlns:android="http://schemas.android.com/apk/res/android" xmlns:tools="http://schemas.android.com/tools">$body<application/></manifest>""")
    }

    private val internet = "android.permission.INTERNET"

    @Test fun findsInternetHoweverItIsWritten() {
        for (line in listOf(
            """<uses-permission android:name="$internet"/>""",
            """<uses-permission android:name='$internet'/>""",
            "<uses-permission\n  android:maxSdkVersion=\"40\"\n  android:name=\"$internet\" />",
            """<uses-permission-sdk-23 android:name="$internet"/>""",
        )) assertEquals(listOf(internet), PrivacyRules.unexpected(PrivacyRules.permissions(manifest(line)), listOf("android.permission.USE_BIOMETRIC")))
    }

    @Test fun allowsOnlyTheList() {
        val asked = PrivacyRules.permissions(manifest("""<!-- $internet --><uses-permission android:name="android.permission.USE_BIOMETRIC"/>"""))
        assertEquals(emptyList<String>(), PrivacyRules.unexpected(asked, listOf("android.permission.USE_BIOMETRIC")))
        assertEquals(listOf("android.permission.USE_BIOMETRIC"), PrivacyRules.unexpected(asked, emptyList()))
    }

    @Test fun findsBannedLibrariesAndTheirFamilies() {
        val banned = listOf("com.google.android.gms", "com.microsoft.onnxruntime", "com.google.mlkit")
        val libs = listOf("com.google.android.gms:play-services-base:18.0", "com.microsoft.onnxruntime:onnxruntime-android:1.29.0",
            "com.google.mlkit.vision:text:1.0", "androidx.core:core:1.0", "com.google.android.gmsnot:x:1")
        assertEquals(libs.take(3), PrivacyRules.bannedLibraries(libs, banned))
    }
}
