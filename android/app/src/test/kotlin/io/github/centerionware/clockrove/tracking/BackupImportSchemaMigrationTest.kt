package io.github.centerionware.clockrove.tracking

import android.util.Base64
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [24, 35])
class BackupImportSchemaMigrationTest : BackupImportStoreTestBase() {
    private val commentId = "schema16-comment"
    private val removedId = "schema16-deleted-comment"
    private val attachmentId = "schema16-attachment"
    private val taskId = "schema16-task"
    private val fixturePng by lazy {
        Base64.decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAAEElEQVR4AQEFAPr/AP8AAP8FAAH/+lyI0QAAAABJRU5ErkJggg==",
            Base64.DEFAULT,
        )
    }

    @Test
    fun schema16StagesTaskHistoryWithStableRevisionsBeforeTransactionalApply() {
        val records = schema16Rows()
        val before = repository.snapshot()
        val first = stage(16, records)
        assertEquals(16, first.schemaVersion)
        assertFailure("PREVIEW_NOT_READY") {
            importStore.apply(database, first.importId, "unissued-token", before.version)
        }
        val review = importStore.finish(database, first.importId)
        assertEquals(21, review.schemaVersion)
        assertEquals(records.size.toLong(), review.recordCount)
        assertEquals(fixturePng.size.toLong(), review.mediaBytes)
        assertEquals(1L, review.deletedCount)
        assertTrue(conflictDebug(readAllConflicts(first.importId, review)), review.applyReady)
        assertEquals(before, repository.snapshot())
        assertEquals(0L, number("SELECT COUNT(*) FROM task_comments"))
        assertEquals(0L, number("SELECT COUNT(*) FROM task_attachments"))
        assertEquals(0L, number("SELECT COUNT(*) FROM entity_revisions WHERE origin='MIGRATION' AND kind LIKE 'task_%'"))

        repository.createJob("Synthetic work added after preview")
        assertFailure("PREVIEW_STALE") {
            importStore.apply(database, first.importId, review.previewToken, review.localStateVersion)
        }
        assertEquals(0L, number("SELECT COUNT(*) FROM task_comments"))
        assertTrue(importStore.close(first.importId))

        val fresh = stage(16, records)
        val nextReview = importStore.finish(database, fresh.importId)
        assertTrue(conflictDebug(readAllConflicts(fresh.importId, nextReview)), nextReview.applyReady)
        importStore.apply(database, fresh.importId, nextReview.previewToken, nextReview.localStateVersion)
        assertNull(repository.snapshot().running)
        assertEquals("Legacy comment", readRowValues("task_comments", "id", commentId)["body"])
        database.rawQuery("SELECT data FROM task_attachments WHERE id=?", arrayOf(attachmentId)).use { rows ->
            assertTrue(rows.moveToFirst())
            assertArrayEquals(fixturePng, rows.getBlob(0))
        }
        assertEquals(1L, number(
            "SELECT COUNT(*) FROM entity_heads h JOIN entity_revisions r ON r.id=h.revision_id " +
                "WHERE h.kind='task_comment' AND h.entity_id='$removedId' AND r.deleted=1 AND r.origin='MIGRATION'",
        ))
        assertEquals(3L, number(
            "SELECT COUNT(*) FROM entity_revisions WHERE kind IN ('task_comment','task_attachment') AND origin='MIGRATION'",
        ))

        val repeated = stage(16, records)
        val repeatedReview = importStore.finish(database, repeated.importId)
        assertTrue(conflictDebug(readAllConflicts(repeated.importId, repeatedReview)), repeatedReview.applyReady)
        importStore.apply(database, repeated.importId, repeatedReview.previewToken, repeatedReview.localStateVersion)
        assertEquals(3L, number(
            "SELECT COUNT(*) FROM entity_revisions WHERE kind IN ('task_comment','task_attachment') AND origin='MIGRATION'",
        ))
    }

    @Test
    fun legacyMigrationDoesNotRepairInvalidHeadsAndCurrentSchemaRequiresItsOwnHeads() {
        val records = schema16Rows()
        val current = stage(19, records)
        assertFailure("INVALID_REVISION_GRAPH") { importStore.finish(database, current.importId) }
        assertTrue(importStore.close(current.importId))

        val invalidLegacy = stage(16, records + headRecord("task_comment", commentId, "absent-authenticated-revision"))
        assertFailure("INVALID_REVISION_GRAPH") { importStore.finish(database, invalidLegacy.importId) }
        assertTrue(importStore.close(invalidLegacy.importId))
        val orphan = revisionRecord("orphaned-legacy-revision", "task_comment", commentId, jobId)
        val orphanedLegacy = stage(16, records + orphan)
        assertFailure("INVALID_REVISION_GRAPH") { importStore.finish(database, orphanedLegacy.importId) }
        assertEquals(0L, number("SELECT COUNT(*) FROM task_comments"))
        assertEquals(0L, number("SELECT COUNT(*) FROM task_attachments"))
    }

    @Test
    fun schema16BackfillsSingletonSettingsWithoutRevisionHeads() {
        val records = schema16Rows().filterNot { record ->
            val values = record["values"] as? Map<*, *> ?: return@filterNot false
            (record["table"] as? String) in setOf("entity_heads", "entity_revisions") &&
                values["kind"] == "invoice_accounting_settings"
        }
        val started = stage(16, records)
        val review = importStore.finish(database, started.importId)
        val conflict = requireNotNull(findConflict(started.importId, review, "EXISTING_RECORD_DIFFERS"))
        assertEquals(listOf("KEEP_LOCAL", "MERGE_IDENTICAL_CONTENT"), conflict["allowedChoices"])
        importStore.resolveConflict(
            database, started.importId, review.previewToken, review.localStateVersion,
            conflict["conflictId"] as String, "KEEP_LOCAL",
        )
        importStore.apply(database, started.importId, review.previewToken, review.localStateVersion)
        assertEquals(1L, number("SELECT COUNT(*) FROM invoice_accounting_settings WHERE id=1"))
        assertEquals(1L, number(
            "SELECT COUNT(*) FROM entity_heads h JOIN entity_revisions r ON r.id=h.revision_id " +
                "WHERE h.kind='invoice_accounting_settings' AND h.entity_id='1' AND r.origin='MIGRATION'",
        ))
    }

    @Test
    fun futureAndUnsupportedAncientSchemasAreRejectedBeforeStaging() {
        for (version in listOf(15, 22)) {
            assertFailure("SCHEMA_UNSUPPORTED") {
                importStore.begin(database, 1, version, "e".repeat(64), 0, 0, 0)
            }
        }
    }

    @Test
    fun schema17AddsDefaultBillingModeToSettingsAndRevisionPayloads() {
        val snapshot = exportStore.start(database)
        val rows = try {
            readAllRows(snapshot.snapshotId)
        } finally {
            assertTrue(exportStore.close(snapshot.snapshotId))
        }
        val schema17 = rows.map { record ->
            val table = record["table"] as? String
            val rawValues = record["values"] as? Map<*, *> ?: return@map record
            val values = rawValues.entries.associate { it.key.toString() to it.value }.toMutableMap()
            when {
                table == "app_settings" -> {
                    values.remove("default_billing_mode")
                    values.remove("currency_symbols")
                }
                table == "entity_revisions" && values["kind"] == "settings" -> {
                    val payload = values["payload"] as? String ?: return@map record
                    values["payload"] = JSONObject(payload).apply {
                        remove("default_billing_mode")
                        remove("currency_symbols")
                    }.toString()
                }
                else -> return@map record
            }
            record + ("values" to values)
        }
        val started = stage(17, schema17)
        val review = importStore.finish(database, started.importId)
        assertEquals(21, review.schemaVersion)
        assertEquals(0L, review.conflictCount)
        assertTrue(review.applyReady)
        importStore.apply(database, started.importId, review.previewToken, review.localStateVersion)
        assertEquals("HOURLY", readRowValues("app_settings", "id", "1")["default_billing_mode"])
        assertEquals("{}", readRowValues("app_settings", "id", "1")["currency_symbols"])
        val payload = database.rawQuery(
            "SELECT payload FROM entity_revisions WHERE kind='settings' AND payload IS NOT NULL " +
                "ORDER BY changed_ms DESC LIMIT 1",
            null,
        ).use { it.moveToFirst(); JSONObject(it.getString(0)) }
        assertEquals("HOURLY", payload.getString("default_billing_mode"))
        assertEquals("{}", payload.getString("currency_symbols"))
    }

    private fun schema16Rows(): List<Map<String, Any?>> {
        val board = repository.boardSnapshot(jobId).board
        assertNull(repository.saveCard(
            "schema16-add-task", repository.snapshot().version,
            BoardStore.Draft(taskId, jobId, board.columns.first().id, "Legacy task", currency = board.currency),
        ).conflict)
        val snapshot = exportStore.start(database)
        val unchangedTables = try {
            readAllRows(snapshot.snapshotId)
        } finally {
            assertTrue(exportStore.close(snapshot.snapshotId))
        }
        return unchangedTables + listOf(
            stagedRow("task_comments", mapOf(
                "id" to commentId, "task_id" to taskId, "body" to "Legacy comment",
                "created_ms" to now - 30, "updated_ms" to now - 10,
            )),
            stagedRow("task_comment_events", mapOf(
                "id" to "schema16-deletion-event", "task_id" to taskId, "comment_id" to removedId,
                "action" to "DELETED", "recorded_ms" to now - 5,
            )),
            blobRecord("task_attachments", mapOf(
                "id" to attachmentId, "task_id" to taskId, "comment_id" to commentId,
                "mime" to "image/png", "created_ms" to now - 10,
            ), "data", fixturePng.size),
        )
    }

    private fun stage(schema: Int, records: List<Map<String, Any?>>): BackupImportStore.Started {
        val hasMedia = records.any { (it["blobs"] as? List<*>)?.isNotEmpty() == true }
        val started = importStore.begin(
            database, 1, schema, "d".repeat(64), records.size.toLong(),
            if (hasMedia) 1 else 0, if (hasMedia) fixturePng.size.toLong() else 0,
        )
        var ordinal = 0L
        for (page in records.chunked(20)) {
            ordinal = importStore.appendPage(
                started.importId, ordinal, page, encodedAppendRequest(started.importId, ordinal, page),
            )
        }
        if (hasMedia) importStore.writeBlob(started.importId, "a".repeat(43), 0, fixturePng, fixturePng.size)
        return started
    }
}
