package uk.daviduk.downloadsort.core

/** What a file is, going by its name alone. Instant, and good enough to show straight away. */
enum class Kind(val title: String, private vararg val endings: String) {
    IMAGE("Picture", "jpg", "jpeg", "png", "gif", "webp", "heic", "heif", "avif", "bmp", "dng", "svg", "tif", "tiff"),
    VIDEO("Video", "mp4", "mkv", "mov", "webm", "avi", "3gp", "m4v", "ts"),
    AUDIO("Sound", "mp3", "m4a", "ogg", "opus", "wav", "flac", "aac", "amr", "mid"),
    PDF("PDF", "pdf"),
    DOCUMENT("Document", "doc", "docx", "odt", "rtf", "txt", "md", "pages", "epub", "mobi", "azw3"),
    SHEET("Spreadsheet", "xls", "xlsx", "ods", "csv", "tsv", "numbers"),
    SLIDES("Slides", "ppt", "pptx", "odp", "key"),
    INSTALLER("Android installer", "apk", "apks", "apkm", "xapk"),
    ARCHIVE("Archive", "zip", "rar", "7z", "tar", "gz", "tgz", "bz2", "xz", "zst"),
    PROGRAM("Computer program or disk", "exe", "msi", "dmg", "pkg", "deb", "rpm", "iso", "img", "appimage", "jar"),
    WEB("Web page or data", "html", "htm", "mht", "mhtml", "json", "xml", "yaml", "yml", "ics", "vcf", "log"),
    OTHER("File");

    companion object {
        private val byEnding = entries.flatMap { k -> k.endings.map { it to k } }.toMap()

        /** The ending without its dot, in small letters, or nothing. */
        fun ending(name: String): String =
            name.substringAfterLast('.', "").lowercase().takeIf { it.length in 1..12 && it.all(Char::isLetterOrDigit) && !name.startsWith(".$it") }.orEmpty()

        fun of(name: String): Kind = byEnding[ending(name)] ?: OTHER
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
