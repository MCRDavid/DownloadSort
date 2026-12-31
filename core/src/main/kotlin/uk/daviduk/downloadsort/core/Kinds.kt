package uk.daviduk.downloadsort.core

/** What a file is, going by its name alone. Instant, and good enough to show straight away. */
enum class Kind(val title: String) {
    IMAGE("Picture"), VIDEO("Video"), AUDIO("Sound"), PDF("PDF"), DOCUMENT("Document"), SHEET("Spreadsheet"), SLIDES("Slides"),
    INSTALLER("Android installer"), ARCHIVE("Archive"), WEB("Web page or data"), OTHER("File");

    companion object {
        /** The ending without its dot, in small letters, or nothing. */
        fun ending(name: String): String =
            name.substringAfterLast('.', "").lowercase().takeIf { it.length in 1..12 && it.all(Char::isLetterOrDigit) && !name.startsWith(".$it") }.orEmpty()

        /** [type] is what Android's own list says about the ending, such as "image/png", or null. */
        fun of(name: String, type: String?): Kind = when {
            isInstaller(name) -> INSTALLER
            type == null -> OTHER
            type.startsWith("image/") -> IMAGE
            type.startsWith("video/") -> VIDEO
            type.startsWith("audio/") -> AUDIO
            type.endsWith("/pdf") -> PDF
            listOf("sheet", "excel", "csv").any { it in type } -> SHEET
            listOf("presentation", "powerpoint").any { it in type } -> SLIDES
            listOf("html", "xml", "json", "calendar", "vcard").any { it in type.replace("openxml", "") } -> WEB
            type.startsWith("text/") || listOf("word", "opendocument.text", "epub", "rtf").any { it in type } -> DOCUMENT
            listOf("zip", "rar", "tar", "7z").any { it in type } -> ARCHIVE
            else -> OTHER
        }

        fun isInstaller(name: String) = ending(name).let { it == "xapk" || it.length <= 4 && it.startsWith("apk") }
    }
}

object Names {
    private val COPY = Regex("""(?i)([ _-]*\(\d{1,3}\)|[ _-]+copy( ?\(?\d{1,3}\)?)?)$""")
    private val HALF = setOf("crdownload", "part", "partial", "download", "opdownload", "!ut", "aria2")

    /** The name without "(1)" or "copy", which phones and browsers add to a second download. */
    fun withoutCopyMark(name: String): String {
        val end = Kind.ending(name)
        val stem = if (end.isEmpty()) name else name.dropLast(end.length + 1)
        val plain = COPY.replace(stem, "").ifEmpty { stem }
        return if (end.isEmpty()) plain else "$plain.$end"
    }

    fun hasCopyMark(name: String) = withoutCopyMark(name) != name

    /** Whether this is a download that never finished. Android itself names those ".pending-". */
    fun isUnfinished(name: String) = name.startsWith(".pending-") || name.substringAfterLast('.', "").lowercase() in HALF
}

object Sizes {
    /** As Android writes sizes: 1 MB is 1,000,000 bytes. */
    fun words(bytes: Long): String = when {
        bytes == 1L -> "1 byte"
        bytes < 1_000 -> "$bytes bytes"
        bytes < 999_500 -> "${(bytes + 500) / 1_000} KB"
        bytes < 999_500_000 -> one(bytes, 1_000_000) + " MB"
        else -> one(bytes, 1_000_000_000) + " GB"
    }

    private fun one(bytes: Long, unit: Long): String {
        val tenths = (bytes * 10 + unit / 2) / unit
        return if (tenths >= 100) "${(tenths + 5) / 10}" else "${tenths / 10}.${tenths % 10}"
    }
}
