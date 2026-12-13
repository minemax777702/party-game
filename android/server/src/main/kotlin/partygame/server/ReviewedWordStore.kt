package partygame.server

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.util.Locale

internal class ReviewedWordStore(private val file: File) : AutoCloseable {
    private var database: SQLiteDatabase? = null

    private fun open(): SQLiteDatabase {
        database?.let { return it }
        return SQLiteDatabase.openOrCreateDatabase(file, null).also { db ->
            try {
                db.execSQL("CREATE TABLE IF NOT EXISTS reviewed_words (word TEXT PRIMARY KEY NOT NULL, confirmed_at INTEGER NOT NULL)")
                database = db
            } catch (error: Exception) {
                db.close()
                throw error
            }
        }
    }

    @Synchronized fun contains(word: String): Boolean =
        open().rawQuery("SELECT 1 FROM reviewed_words WHERE word = ? LIMIT 1", arrayOf(word)).use { it.moveToFirst() }

    @Synchronized fun remember(words: Set<String>) {
        val valid = words.filter { it.length in 3..64 && it.all { letter -> letter in 'а'..'я' } }
        if (valid.isEmpty()) return
        val db = open()
        val timestamp = System.currentTimeMillis()
        db.beginTransaction()
        try {
            for (word in valid) {
                val values = ContentValues().apply {
                    put("word", word)
                    put("confirmed_at", timestamp)
                }
                db.insertWithOnConflict("reviewed_words", null, values, SQLiteDatabase.CONFLICT_IGNORE)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    @Synchronized fun search(query: String, offset: Int, limit: Int = 50): List<String> {
        require(offset >= 0 && limit in 1..100)
        val normalized = query.trim().lowercase(Locale.ROOT).replace('ё', 'е')
        return open().rawQuery(
            "SELECT word FROM reviewed_words WHERE instr(word, ?) > 0 OR ? = '' ORDER BY word LIMIT ? OFFSET ?",
            arrayOf(normalized, normalized, limit.toString(), offset.toString())
        ).use { cursor ->
            buildList { while (cursor.moveToNext()) add(cursor.getString(0)) }
        }
    }

    @Synchronized fun count(query: String): Int {
        val normalized = query.trim().lowercase(Locale.ROOT).replace('ё', 'е')
        return open().rawQuery(
            "SELECT COUNT(*) FROM reviewed_words WHERE instr(word, ?) > 0 OR ? = ''",
            arrayOf(normalized, normalized)
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getInt(0) else 0 }
    }

    @Synchronized fun delete(word: String): Boolean =
        open().delete("reviewed_words", "word = ?", arrayOf(word)) > 0

    @Synchronized override fun close() {
        database?.close()
        database = null
    }
}
