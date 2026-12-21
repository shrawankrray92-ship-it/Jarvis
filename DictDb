package com.example.jarvis

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.File

class DictDb(private val ctx: Context) {

    private var db: SQLiteDatabase? = null

    private fun open(): SQLiteDatabase? {
        db?.let { return it }
        return try {
            val f = File(ctx.filesDir, "dict.db")
            val updated = ctx.packageManager.getPackageInfo(ctx.packageName, 0).lastUpdateTime
            if (!f.exists() || f.length() == 0L || f.lastModified() < updated) {
                ctx.assets.open("dict.db").use { input ->
                    f.outputStream().use { out -> input.copyTo(out) }
                }
            }
            db = SQLiteDatabase.openDatabase(f.path, null, SQLiteDatabase.OPEN_READONLY)
            db
        } catch (e: Exception) {
            null
        }
    }

    fun available(): Boolean = open() != null

    fun meaning(word: String): String? {
        val d = open() ?: return null
        val w = nfc(word).trim().lowercase()
        if (w.isEmpty()) return null
        try {
            d.rawQuery("SELECT h FROM en WHERE w = ? LIMIT 1", arrayOf(w)).use { c ->
                if (c.moveToFirst()) return c.getString(0)
            }
            d.rawQuery("SELECT e FROM hi WHERE h = ? LIMIT 1", arrayOf(w)).use { c ->
                if (c.moveToFirst()) return c.getString(0)
            }
        } catch (e: Exception) {
            return null
        }
        return null
    }
}
