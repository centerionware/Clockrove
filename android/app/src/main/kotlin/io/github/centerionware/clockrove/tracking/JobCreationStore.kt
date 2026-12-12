package io.github.centerionware.clockrove.tracking

import android.content.Context
import android.database.sqlite.SQLiteDatabase

internal object JobCreationStore {
    fun create(db: SQLiteDatabase, id: String, name: String, customerId: String?, at: Long, strings: Context): String? {
        if (id.isBlank() || id.length > 128 || name.isBlank() || name.length > 240) return "INVALID_JOB"
        if (db.rawQuery(
            "SELECT id FROM jobs WHERE id=? UNION ALL SELECT entity_id FROM entity_heads WHERE kind='job' AND entity_id=? UNION ALL SELECT id FROM job_deletions WHERE id=? LIMIT 1",
            arrayOf(id, id, id)
        ).use { it.moveToFirst() }) return "JOB_ID_EXISTS"
        if (customerId != null && !db.rawQuery(
            "SELECT 1 FROM customers WHERE id=? AND archived=0", arrayOf(customerId)
        ).use { it.moveToFirst() }) return "CUSTOMER_UNAVAILABLE"
        db.execSQL("INSERT INTO jobs(id,name,customer_id,currency,billing_mode) SELECT ?,?,?,currency,default_billing_mode FROM app_settings WHERE id=1",
            arrayOf<Any?>(id, name.trim(), customerId))
        BusinessSchema.seedBoard(db, id, at, strings)
        RevisionStore.snapshotRows(db, "jobs", "job", BusinessSchema.jobColumns, at,
            where = "id=?", args = arrayOf(id), origin = "MANUAL")
        return null
    }
}
