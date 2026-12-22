package io.github.centerionware.clockrove.tracking

import android.content.ContentValues
import android.database.sqlite.SQLiteConstraintException
import org.json.JSONArray
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.UUID

internal const val FIRST_RESTORABLE_BACKUP_SCHEMA = 16

/**
 * Schema 16 exported the same portable tables and columns as schema 17. Its task comments
 * and attachments predate required entity heads. Add only those missing heads, using the
 * authenticated source rows, before the ordinary current-schema validation and preview.
 */
internal fun BackupImportStore.migrateStagedBackup(handle: BackupImportStore.Handle) {
    if (handle.stagedSchemaVersion == BackupExportStore.CURRENT_SCHEMA_VERSION) return
    if (handle.stagedSchemaVersion == 16 && BackupExportStore.CURRENT_SCHEMA_VERSION == 21) {
        migrateSchemaSixteen(handle)
    }
    if (handle.stagedSchemaVersion == 17 && BackupExportStore.CURRENT_SCHEMA_VERSION == 21) {
        migrateSchemaSeventeen(handle)
        handle.stagedSchemaVersion = 18
    }
    // Schema 19 adds job credit tables and schema 20 adds credit voids; neither
    // needs row changes in older archives. Schema 21 adds currency symbol overrides.
    if (handle.stagedSchemaVersion == 18) handle.stagedSchemaVersion = 19
    if (handle.stagedSchemaVersion == 19) handle.stagedSchemaVersion = 20
    if (handle.stagedSchemaVersion == 20 && BackupExportStore.CURRENT_SCHEMA_VERSION == 21) {
        migrateSchemaTwenty(handle)
    }
    check(handle.stagedSchemaVersion == BackupExportStore.CURRENT_SCHEMA_VERSION)
}

private fun BackupImportStore.migrateSchemaSixteen(handle: BackupImportStore.Handle) {
    check(handle.stagedSchemaVersion == 16 && BackupExportStore.CURRENT_SCHEMA_VERSION == 21)
    val staging = handle.database
    var ordinal = handle.expected.recordCount
    var stagedBytes = handle.rawBytes
    fun append(table: String, values: Map<String, Any?>) {
        val row = normalizeRecord(handle, mapOf(
            "type" to "row", "table" to table, "values" to values, "blobs" to emptyList<Any>(),
        ))
        stagedBytes = Math.addExact(stagedBytes, row.rowBytes.toLong() + Int.SIZE_BYTES)
        if (stagedBytes > BackupExportStore.MAX_SNAPSHOT_BYTES) {
            throw BackupImportStore.Failure("SNAPSHOT_LIMIT_EXCEEDED", "The backup exceeds supported staging limits.")
        }
        val content = ContentValues().apply {
            put("ordinal", ordinal++)
            put("table_name", row.table)
            put("primary_key", row.primaryKeyJson)
            put("row_json", row.rowJson)
        }
        try {
            staging.insertOrThrow("import_rows", null, content)
        } catch (_: SQLiteConstraintException) {
            invalidRevisionGraph("schema-16-migration-duplicate")
        }
    }

    fun backfill(kind: String, id: String, jobId: String?, payload: Map<String, Any?>, changed: Long, deleted: Boolean) {
        if (stagedEntityHead(handle, kind, id) != null) return
        val orphanedRevision = staging.rawQuery(
            "SELECT 1 FROM schema_16_task_revisions WHERE kind=? AND entity_id=?",
            arrayOf(kind, id),
        ).use { it.moveToFirst() }
        if (orphanedRevision) invalidRevisionGraph("schema-16-existing-revision-without-head")
        val payloadJson = JSONObject(payload.toSortedMap()).toString()
        // An unchanged legacy snapshot produces the same root every time, even in a
        // different installation. Keep coordinates and attachment bytes out of revision data.
        val identity = JSONArray(listOf("clockrove-backup-schema-16", kind, id, jobId, payloadJson, changed, deleted))
        val digest = MessageDigest.getInstance("SHA-256").digest(identity.toString().toByteArray(StandardCharsets.UTF_8))
        val revisionId = UUID.nameUUIDFromBytes(digest).toString()
        append("entity_revisions", mapOf(
            "id" to revisionId, "kind" to kind, "entity_id" to id, "job_id" to jobId,
            "payload" to payloadJson, "deleted" to if (deleted) 1 else 0, "changed_ms" to changed,
            "origin" to "MIGRATION",
        ))
        append("entity_heads", mapOf("kind" to kind, "entity_id" to id, "revision_id" to revisionId))
    }

    staging.beginTransaction()
    try {
        val kinds = setOf("task_comment", "task_attachment")
        staging.execSQL("CREATE TABLE schema_16_task_revisions(kind TEXT NOT NULL,entity_id TEXT NOT NULL,PRIMARY KEY(kind,entity_id))")
        forEachImportedValues(handle, "entity_revisions") { row ->
            val kind = row["kind"] as? String ?: return@forEachImportedValues
            if (kind in kinds) {
                staging.execSQL(
                    "INSERT OR IGNORE INTO schema_16_task_revisions VALUES(?,?)",
                    arrayOf(kind, revisionString(row["entity_id"])),
                )
            }
        }
        for (kind in kinds) {
            val table = BackupImportStore.revisionDataTables.getValue(kind)
            val columns = BackupImportStore.revisionDataColumns.getValue(kind)
            val timestamp = if (kind == "task_comment") "updated_ms" else "created_ms"
            forEachImportedValues(handle, table) { row ->
                val id = revisionString(row["id"])
                if (stagedEntityHead(handle, kind, id) == null) {
                    val taskId = revisionString(row["task_id"])
                    val jobId = stagedTaskOwner(handle, taskId)
                    backfill(kind, id, jobId, columns.associateWith { row[it] }, revisionInteger(row[timestamp]), false)
                }
            }
        }
        // Archive ordering is unrelated to deletion time. Keep the latest event for
        // each removed comment, matching the on-device upgrade's tombstone projection.
        staging.execSQL("CREATE TABLE schema_16_deleted_comments(id TEXT PRIMARY KEY,task_id TEXT NOT NULL,recorded_ms INTEGER NOT NULL)")
        forEachImportedValues(handle, "task_comment_events") { row ->
            if (row["action"] != "DELETED") return@forEachImportedValues
            val id = revisionString(row["comment_id"])
            if (stagedIdentifierExists(handle, "task_comments", id)) return@forEachImportedValues
            val taskId = revisionString(row["task_id"])
            val recorded = revisionInteger(row["recorded_ms"])
            staging.execSQL(
                "INSERT OR IGNORE INTO schema_16_deleted_comments VALUES(?,?,?)",
                arrayOf<Any>(id, taskId, recorded),
            )
            staging.execSQL(
                "UPDATE schema_16_deleted_comments SET task_id=?,recorded_ms=? WHERE id=? AND recorded_ms<?",
                arrayOf<Any>(taskId, recorded, id, recorded),
            )
        }
        staging.rawQuery("SELECT id,task_id,recorded_ms FROM schema_16_deleted_comments ORDER BY id", null).use { rows ->
            while (rows.moveToNext()) {
                val id = rows.getString(0)
                val taskId = rows.getString(1)
                backfill("task_comment", id, taskId, mapOf("id" to id, "task_id" to taskId), rows.getLong(2), true)
            }
        }
        // Schema 16 inserted the singleton settings defaults with plain SQL, before
        // their tables were wired to the revision store. Give each surviving row the
        // root revision the current importer requires.
        for (kind in listOf(
            "invoice_accounting_settings", "billing_tax_settings",
            "invoice_billing_defaults", "location_recording_settings",
        )) {
            val table = BackupImportStore.revisionDataTables.getValue(kind)
            val columns = BackupImportStore.revisionDataColumns.getValue(kind)
            forEachImportedValues(handle, table) { row ->
                val id = (row["id"] as? Number)?.toLong()?.toString()
                    ?: revisionString(row["id"])
                if (stagedEntityHead(handle, kind, id) == null) {
                    backfill(kind, id, null, columns.associateWith { row[it] }, 0L, false)
                }
            }
        }
        staging.execSQL("DROP TABLE schema_16_deleted_comments")
        staging.execSQL("DROP TABLE schema_16_task_revisions")
        if (handle.databaseFile.length() > BackupImportStore.MAX_STAGE_DATABASE_BYTES ||
            stagedPhysicalBytes(handle) > BackupImportStore.MAX_STAGE_PHYSICAL_BYTES) {
            throw BackupImportStore.Failure("SNAPSHOT_LIMIT_EXCEEDED", "The backup staging database exceeds its limit.")
        }
        staging.setTransactionSuccessful()
    } finally {
        staging.endTransaction()
    }
    handle.stagedSchemaVersion = 17
}

/**
 * Schema 18 adds the default job billing mode. Older settings rows and their
 * revision payloads must carry the same explicit default so import validation
 * compares identical projections and merge keeps the new field.
 */
private fun BackupImportStore.migrateSchemaSeventeen(handle: BackupImportStore.Handle) {
    val staging = handle.database
    val settingsRows = mutableListOf<Pair<Long, String>>()
    val revisionRows = mutableListOf<Pair<Long, String>>()
    staging.rawQuery(
        "SELECT ordinal,row_json FROM import_rows WHERE table_name IN ('app_settings','entity_revisions') ORDER BY ordinal",
        null,
    ).use { rows ->
        while (rows.moveToNext()) {
            val ordinal = rows.getLong(0)
            val json = JSONObject(rows.getString(1))
            val table = json.getString("table")
            val values = json.getJSONObject("values")
            var changed = false
            if (table == "app_settings" && !values.has("default_billing_mode")) {
                values.put("default_billing_mode", BillingMode.HOURLY)
                changed = true
            }
            if (table == "entity_revisions" && values.optString("kind") == "settings" && !values.isNull("payload")) {
                val payload = JSONObject(values.getString("payload"))
                if (!payload.has("default_billing_mode")) {
                    // Revision payloads are stored with sorted keys so returning
                    // an old payload must reproduce that exact ordering.
                    val sorted = (payload.keys().asSequence().toList() + "default_billing_mode").sorted()
                    val rebuilt = JSONObject().apply {
                        sorted.forEach { key ->
                            put(key, if (key == "default_billing_mode") BillingMode.HOURLY else payload.get(key))
                        }
                    }
                    values.put("payload", rebuilt.toString())
                    changed = true
                }
            }
            if (changed) {
                json.put("values", values)
                if (table == "app_settings") settingsRows.add(ordinal to json.toString())
                else revisionRows.add(ordinal to json.toString())
            }
        }
    }
    staging.beginTransaction()
    try {
        (settingsRows + revisionRows).forEach { (ordinal, rowJson) ->
            staging.execSQL("UPDATE import_rows SET row_json=? WHERE ordinal=?", arrayOf<Any>(rowJson, ordinal))
        }
        staging.setTransactionSuccessful()
    } finally {
        staging.endTransaction()
    }
}

private fun BackupImportStore.migrateSchemaTwenty(handle: BackupImportStore.Handle) {
    check(handle.stagedSchemaVersion == 20 && BackupExportStore.CURRENT_SCHEMA_VERSION == 21)
    val staging = handle.database
    val settingsRows = mutableListOf<Pair<Long, String>>()
    val revisionRows = mutableListOf<Pair<Long, String>>()
    staging.rawQuery(
        "SELECT ordinal,row_json FROM import_rows WHERE table_name IN ('app_settings','entity_revisions') ORDER BY ordinal",
        null,
    ).use { rows ->
        while (rows.moveToNext()) {
            val ordinal = rows.getLong(0)
            val json = JSONObject(rows.getString(1))
            val table = json.getString("table")
            val values = json.getJSONObject("values")
            var changed = false
            if (table == "app_settings" && !values.has("currency_symbols")) {
                values.put("currency_symbols", "{}")
                changed = true
            }
            if (table == "entity_revisions" && values.optString("kind") == "settings" && !values.isNull("payload")) {
                val payload = JSONObject(values.getString("payload"))
                if (!payload.has("currency_symbols")) {
                    val sorted = (payload.keys().asSequence().toList() + "currency_symbols").sorted()
                    val rebuilt = JSONObject().apply {
                        sorted.forEach { key ->
                            put(key, if (key == "currency_symbols") "{}" else payload.get(key))
                        }
                    }
                    values.put("payload", rebuilt.toString())
                    changed = true
                }
            }
            if (changed) {
                json.put("values", values)
                if (table == "app_settings") settingsRows.add(ordinal to json.toString())
                else revisionRows.add(ordinal to json.toString())
            }
        }
    }
    staging.beginTransaction()
    try {
        (settingsRows + revisionRows).forEach { (ordinal, rowJson) ->
            staging.execSQL("UPDATE import_rows SET row_json=? WHERE ordinal=?", arrayOf<Any>(rowJson, ordinal))
        }
        staging.setTransactionSuccessful()
    } finally {
        staging.endTransaction()
    }
    handle.stagedSchemaVersion = 21
}

private fun BackupImportStore.stagedTaskOwner(handle: BackupImportStore.Handle, taskId: String): String =
    handle.database.rawQuery(
        "SELECT row_json FROM import_rows WHERE table_name='kanban_cards' AND primary_key=?",
        arrayOf(JSONArray(listOf(taskId)).toString()),
    ).use { rows ->
        if (!rows.moveToFirst()) invalidRevisionGraph("schema-16-migration-task:$taskId")
        val row = JSONObject(rows.getString(0)).getJSONObject("values")
        revisionString(jsonValue(row.opt("job_id")))
    }
