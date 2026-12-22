package io.github.centerionware.clockrove.tracking

import android.database.sqlite.SQLiteDatabase
import org.json.JSONObject
import java.util.UUID

/** Native transaction helper. Payload erasure is explicit; this is not tamper-proof history. */
internal object RevisionStore {
    private val snapshotTables = setOf(
        "app_settings", "customers", "jobs", "sessions", "work_sites", "kanban_columns",
        "kanban_cards", "task_templates", "invoices", "invoice_task_claims", "invoice_time_claims",
    )

    fun createTables(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE entity_revisions(id TEXT PRIMARY KEY,kind TEXT NOT NULL,entity_id TEXT NOT NULL,job_id TEXT,payload TEXT,deleted INTEGER NOT NULL CHECK(deleted IN(0,1)),changed_ms INTEGER NOT NULL,origin TEXT NOT NULL)")
        db.execSQL("CREATE INDEX revision_entity ON entity_revisions(kind,entity_id)")
        db.execSQL("CREATE INDEX revision_job ON entity_revisions(job_id)")
        db.execSQL("CREATE TABLE revision_parents(revision_id TEXT NOT NULL REFERENCES entity_revisions(id),parent_id TEXT NOT NULL REFERENCES entity_revisions(id),PRIMARY KEY(revision_id,parent_id),CHECK(revision_id!=parent_id))")
        db.execSQL("CREATE TABLE entity_heads(kind TEXT NOT NULL,entity_id TEXT NOT NULL,revision_id TEXT NOT NULL REFERENCES entity_revisions(id),PRIMARY KEY(kind,entity_id))")
    }

    fun record(db: SQLiteDatabase, kind: String, id: String, jobId: String?, values: Map<String, Any?>,
        at: Long, deleted: Boolean = false, origin: String = "MUTATION",
        additionalParents: Set<String> = emptySet()): String {
        val payload = JSONObject(values.toSortedMap()).toString()
        var parent: String? = null
        var currentParents = emptySet<String>()
        db.rawQuery("SELECT r.id,r.payload,r.deleted,r.job_id FROM entity_heads h JOIN entity_revisions r ON r.id=h.revision_id WHERE h.kind=? AND h.entity_id=?", arrayOf(kind, id)).use {
            if (it.moveToFirst()) {
                parent = it.getString(0)
                currentParents = db.rawQuery("SELECT parent_id FROM revision_parents WHERE revision_id=?", arrayOf(parent)).use { parents ->
                    buildSet { while (parents.moveToNext()) add(parents.getString(0)) }
                }
                val sameJob = if (it.isNull(3)) jobId == null else it.getString(3) == jobId
                if (it.getString(1) == payload && it.getInt(2) == (if (deleted) 1 else 0) && sameJob &&
                    additionalParents.all(currentParents::contains)) return requireNotNull(parent)
            }
        }
        val revision = UUID.randomUUID().toString()
        db.execSQL("INSERT INTO entity_revisions VALUES (?,?,?,?,?,?,?,?)",
            arrayOf<Any?>(revision, kind, id, jobId, payload, if (deleted) 1 else 0, at, origin))
        (additionalParents + listOfNotNull(parent)).filter { it != revision }.distinct().sorted().forEach {
            db.execSQL("INSERT INTO revision_parents VALUES (?,?)", arrayOf(revision, it))
        }
        db.execSQL("INSERT OR REPLACE INTO entity_heads VALUES (?,?,?)", arrayOf(kind, id, revision))
        return revision
    }

    fun snapshotRows(db: SQLiteDatabase, table: String, kind: String, columns: List<String>, at: Long,
        jobColumn: String? = null, where: String? = null, args: Array<String>? = null, origin: String = "MUTATION") {
        require(table in snapshotTables && columns.all(SqlIdent::isValid)) { "INVALID_SQL_IDENTIFIER" }
        require(jobColumn == null || jobColumn == "job_id") { "INVALID_SQL_IDENTIFIER" }
        val cursor = when (where) {
            null -> db.rawQuery(
                "SELECT " + SqlIdent.columnsSchema(columns) + " FROM " + SqlIdent.quote(table, snapshotTables) + " ORDER BY id",
                args,
            )
            "id=?" -> db.rawQuery(
                "SELECT " + SqlIdent.columnsSchema(columns) + " FROM " + SqlIdent.quote(table, snapshotTables) + " WHERE id=? ORDER BY id",
                args,
            )
            "job_id=?" -> db.rawQuery(
                "SELECT " + SqlIdent.columnsSchema(columns) + " FROM " + SqlIdent.quote(table, snapshotTables) + " WHERE job_id=? ORDER BY id",
                args,
            )
            else -> error("INVALID_SQL_PREDICATE")
        }
        cursor.use { rows ->
            while (rows.moveToNext()) {
                val values = columns.mapIndexed { index, name -> name to when (rows.getType(index)) {
                    android.database.Cursor.FIELD_TYPE_NULL -> null
                    android.database.Cursor.FIELD_TYPE_INTEGER -> rows.getLong(index)
                    android.database.Cursor.FIELD_TYPE_FLOAT -> rows.getDouble(index)
                    else -> rows.getString(index)
                } }.toMap()
                val id = requireNotNull(values["id"]).toString()
                record(db, kind, id, if (kind == "job") id else jobColumn?.let { values[it] as String? }, values, at, origin = origin)
            }
        }
    }
}
