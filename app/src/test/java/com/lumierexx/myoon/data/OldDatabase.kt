// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.lumierexx.myoon.data.db.MyoonDatabase
import java.io.File
import org.json.JSONObject

/** The app's database as [version] left it, from the exported schema; [fill] puts rows in. */
fun oldDatabase(version: Int, fill: SQLiteDatabase.() -> Unit) {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val schema = JSONObject(File("schemas/${MyoonDatabase::class.java.name}/$version.json").readText()).getJSONObject("database")
    val file = context.getDatabasePath(MyoonDatabase.NAME).apply { parentFile!!.mkdirs(); delete() }
    SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
        val entities = schema.getJSONArray("entities")
        for (i in 0 until entities.length()) {
            val e = entities.getJSONObject(i)
            fun run(sql: String) = db.execSQL(sql.replace("\${TABLE_NAME}", e.getString("tableName")))
            run(e.getString("createSql"))
            e.optJSONArray("indices")?.let { for (j in 0 until it.length()) run(it.getJSONObject(j).getString("createSql")) }
        }
        val setup = schema.getJSONArray("setupQueries")
        for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
        db.version = version
        db.fill()
    }
}

fun SQLiteDatabase.put(table: String, vararg values: Pair<String, Any>) {
    val row = ContentValues()
    for ((k, v) in values) if (v is Long) row.put(k, v) else if (v is Int) row.put(k, v) else row.put(k, v as String)
    insertOrThrow(table, null, row)
}
