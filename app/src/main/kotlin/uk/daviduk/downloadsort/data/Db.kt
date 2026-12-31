package uk.daviduk.downloadsort.data

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import uk.daviduk.downloadsort.core.Facts
import uk.daviduk.downloadsort.core.Found
import uk.daviduk.downloadsort.core.Installer
import uk.daviduk.downloadsort.core.Seen
import uk.daviduk.downloadsort.core.Win

/** One line of a list. */
data class Item(val id: Long, val path: String, val bytes: Long, val modified: Long, val reason: String?) {
    val name get() = path.substringAfterLast('/')
    val folder get() = path.substringBeforeLast('/')
}

class WinCount(val win: Win, val files: Int, val bytes: Long)

/** What is kept about a file between scans. [looked] is false until an installer or zip has been opened. */
class Known(val facts: Facts, val looked: Boolean, val zipSeal: String?)

/**
 * Everything DownloadSort remembers. Kept in the app's own storage and never backed up.
 *
 * Never work anything out inside a transaction: it holds up the whole app. Work first, then save.
 * Changing a table needs a new version number and a step in [onUpgrade], because there is real data
 * in it from the first install.
 */
class Db(context: Context, name: String? = "downloadsort.db") : SQLiteOpenHelper(context, name, null, 1) {
    override fun onConfigure(db: SQLiteDatabase) {
        db.setForeignKeyConstraintsEnabled(true)
        db.enableWriteAheadLogging()
    }

    override fun onCreate(db: SQLiteDatabase) {
        listOf(
            """CREATE TABLE file(
                id INTEGER PRIMARY KEY, path TEXT NOT NULL UNIQUE, bytes INTEGER NOT NULL, modified INTEGER NOT NULL,
                sha TEXT, looked INTEGER NOT NULL DEFAULT 0,
                app TEXT, app_code INTEGER, app_version TEXT,
                unpacked_in TEXT, zip_seal TEXT)""",
            """CREATE TABLE win(
                file_id INTEGER NOT NULL REFERENCES file(id) ON DELETE CASCADE,
                kind TEXT NOT NULL, reason TEXT NOT NULL, PRIMARY KEY(file_id, kind)) WITHOUT ROWID""",
            "CREATE INDEX win_kind ON win(kind)",
            "CREATE TABLE setting(name TEXT PRIMARY KEY, value TEXT NOT NULL)",
        ).forEach(db::execSQL)
    }

    override fun onUpgrade(db: SQLiteDatabase, old: Int, new: Int) = Unit

    private inline fun save(work: (SQLiteDatabase) -> Unit) {
        val db = writableDatabase
        db.beginTransactionNonExclusive()
        try { work(db); db.setTransactionSuccessful() } finally { db.endTransaction() }
    }

    private fun <T> rows(sql: String, vararg args: String, read: (Cursor) -> T): List<T> =
        readableDatabase.rawQuery(sql, args).use { c -> buildList(c.count) { while (c.moveToNext()) add(read(c)) } }

    fun known(): List<Known> = rows("SELECT id, path, bytes, modified, sha, looked, app, app_code, app_version, unpacked_in, zip_seal FROM file") { c ->
        val installer = if (c.isNull(6)) null else Installer(c.getString(6), c.getLong(7), c.getString(8))
        Known(Facts(c.getLong(0), c.getString(1), c.getLong(2), c.getLong(3), c.getString(4), installer, c.getString(9)), c.getInt(5) != 0, c.getString(10))
    }

    /** Makes the list match the folder: [fresh] files are new or have changed, and [gone] ones are no longer there. */
    fun update(fresh: List<Seen>, gone: List<Long>) {
        gone.chunked(BATCH).forEach { ids -> save { db -> ids.forEach { db.execSQL("DELETE FROM file WHERE id=?", arrayOf(it)) } } }
        fresh.chunked(BATCH).forEach { files ->
            save { db ->
                for (f in files) db.execSQL(
                    """INSERT INTO file(path, bytes, modified) VALUES(?,?,?) ON CONFLICT(path) DO UPDATE SET bytes=excluded.bytes, modified=excluded.modified,
                        sha=NULL, looked=0, app=NULL, app_code=NULL, app_version=NULL, unpacked_in=NULL, zip_seal=NULL""",
                    arrayOf<Any>(f.path, f.bytes, f.modified),
                )
            }
        }
    }

    fun setSha(shas: Map<Long, String>) = save { db -> shas.forEach { (id, sha) -> db.execSQL("UPDATE file SET sha=? WHERE id=?", arrayOf<Any>(sha, id)) } }

    fun setInstaller(id: Long, i: Installer?) =
        writableDatabase.execSQL("UPDATE file SET looked=1, app=?, app_code=?, app_version=? WHERE id=?", arrayOf<Any?>(i?.packageName, i?.code, i?.version, id))

    fun setZip(id: Long, unpackedIn: String?, seal: String?) =
        writableDatabase.execSQL("UPDATE file SET looked=1, unpacked_in=?, zip_seal=? WHERE id=?", arrayOf<Any?>(unpackedIn, seal, id))

    fun setWins(found: List<Found>) = save { db ->
        db.execSQL("DELETE FROM win")
        db.compileStatement("INSERT INTO win(file_id, kind, reason) VALUES(?,?,?)").use { s ->
            for (f in found) { s.bindLong(1, f.fileId); s.bindString(2, f.win.name); s.bindString(3, f.reason); s.executeInsert() }
        }
    }

    fun wins(): List<WinCount> = rows("SELECT kind, COUNT(*), SUM(bytes) FROM win JOIN file ON id=file_id GROUP BY kind") { c ->
        WinCount(Win.valueOf(c.getString(0)), c.getInt(1), c.getLong(2))
    }.sortedBy { it.win }

    /** Files and bytes suggested for deleting, counting a file once however many reasons it has. */
    fun spare(): Pair<Int, Long> {
        val kinds = Win.entries.filter { it.suggestsDelete }.joinToString(",") { "'${it.name}'" }
        return rows("SELECT COUNT(*), COALESCE(SUM(bytes), 0) FROM file WHERE id IN (SELECT file_id FROM win WHERE kind IN ($kinds))") { it.getInt(0) to it.getLong(1) }.single()
    }

    fun total(): Pair<Int, Long> = rows("SELECT COUNT(*), COALESCE(SUM(bytes), 0) FROM file") { it.getInt(0) to it.getLong(1) }.single()

    /** Biggest first. */
    fun items(win: Win): List<Item> = rows("SELECT id, path, bytes, modified, reason FROM win JOIN file ON id=file_id WHERE kind=? ORDER BY bytes DESC, path", win.name, read = ::item)

    /** Every file, with its most useful reason if it has one. */
    fun items(): List<Item> {
        val reasons = HashMap<Long, Pair<Win, String>>()
        rows("SELECT file_id, kind, reason FROM win") { Triple(it.getLong(0), Win.valueOf(it.getString(1)), it.getString(2)) }
            .forEach { (id, win, reason) -> if (reasons[id].let { it == null || win < it.first }) reasons[id] = win to reason }
        return rows("SELECT id, path, bytes, modified, NULL FROM file ORDER BY modified DESC, path", read = ::item).map { i -> reasons[i.id]?.let { i.copy(reason = it.second) } ?: i }
    }

    private fun item(c: Cursor) = Item(c.getLong(0), c.getString(1), c.getLong(2), c.getLong(3), c.getString(4))

    fun setting(name: String): String? = rows("SELECT value FROM setting WHERE name=?", name) { it.getString(0) }.firstOrNull()
    fun setSetting(name: String, value: String) = writableDatabase.execSQL("INSERT OR REPLACE INTO setting(name, value) VALUES(?,?)", arrayOf<Any>(name, value))

    private companion object { const val BATCH = 500 }
}
