import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

/** The privacy rules themselves, kept apart from Gradle so they can be tested. */
object PrivacyRules {
    private const val ANDROID = "http://schemas.android.com/apk/res/android"

    /** Every permission a manifest asks for, however it asks. */
    fun permissions(manifest: File): Set<String> {
        val root = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder().parse(manifest).documentElement
        val all = root.getElementsByTagName("*")
        return (0 until all.length).map { all.item(it) as org.w3c.dom.Element }
            .filter { it.tagName.startsWith("uses-permission") }
            .map { it.getAttributeNS(ANDROID, "name") }.toSortedSet()
    }

    /** Only permissions on the list may be asked for, so a new one is always a choice somebody made. */
    fun unexpected(asked: Set<String>, allowed: Collection<String>): List<String> = asked.filter { it !in allowed }

    /** [libraries] are named group:name:version. A banned name covers its group and everything under it. */
    fun bannedLibraries(libraries: Collection<String>, banned: Collection<String>): List<String> =
        libraries.filter { lib -> banned.any { lib.startsWith("$it:") || lib.startsWith("$it.") } }
}

/** Fails the build when the final merged manifest asks for anything that is not on the list. */
abstract class CheckManifestTask : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val manifest: RegularFileProperty

    @get:Input
    abstract val allowed: ListProperty<String>

    @get:OutputFile
    abstract val report: RegularFileProperty

    @TaskAction
    fun check() {
        val asked = PrivacyRules.permissions(manifest.get().asFile)
        val found = PrivacyRules.unexpected(asked, allowed.get())
        if (found.isNotEmpty()) {
            throw GradleException("The merged manifest asks for $found, which is not on the list in app/build.gradle.kts. This app must never have internet access. See docs/DESIGN.md.")
        }
        report.get().asFile.writeText(asked.joinToString("\n", postfix = "\n"))
    }
}

/** Fails the build when a banned library is in the app, directly or through another library. */
abstract class CheckLibrariesTask : DefaultTask() {
    @get:Input
    abstract val libraries: ListProperty<String>

    @get:Input
    abstract val banned: ListProperty<String>

    @get:OutputFile
    abstract val report: RegularFileProperty

    @TaskAction
    fun check() {
        val found = PrivacyRules.bannedLibraries(libraries.get(), banned.get())
        if (found.isNotEmpty()) throw GradleException("Banned libraries in this app: $found. See docs/DESIGN.md.")
        report.get().asFile.writeText(libraries.get().sorted().joinToString("\n", postfix = "\n"))
    }
}
