package com.example.moneytrack

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class DatabaseHelper(context: Context) :
    SQLiteOpenHelper(context, "moneytrack.db", null, 2) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE transactions (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                amount INTEGER NOT NULL,
                type TEXT NOT NULL,
                date TEXT NOT NULL,
                category TEXT NOT NULL DEFAULT 'Lainnya'
            )"""
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Data lama tetap aman: hanya menambah kolom kategori
        if (oldVersion < 2) db.execSQL("ALTER TABLE transactions ADD COLUMN category TEXT NOT NULL DEFAULT 'Lainnya'")
    }

    // id = null berarti transaksi baru, selain itu memperbarui data lama
    fun saveTransaction(id: Int?, title: String, amount: Long, type: String, date: String, category: String) {
        val values = ContentValues().apply {
            put("title", title)
            put("amount", amount)
            put("type", type)
            put("date", date)
            put("category", category)
        }
        if (id == null) writableDatabase.insert("transactions", null, values)
        else writableDatabase.update("transactions", values, "id=?", arrayOf(id.toString()))
    }

    fun getTransactions(): List<Transaction> {
        val result = mutableListOf<Transaction>()
        val cursor = readableDatabase.rawQuery(
            "SELECT id, title, amount, type, date, category FROM transactions ORDER BY id DESC", null
        )
        cursor.use {
            while (it.moveToNext()) {
                result.add(
                    Transaction(
                        it.getInt(0), it.getString(1), it.getLong(2),
                        it.getString(3), it.getString(4), it.getString(5)
                    )
                )
            }
        }
        return result
    }

    fun deleteTransaction(id: Int) {
        writableDatabase.delete("transactions", "id=?", arrayOf(id.toString()))
    }
}
