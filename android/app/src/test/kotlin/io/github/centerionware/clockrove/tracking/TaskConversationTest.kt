package io.github.centerionware.clockrove.tracking

import android.database.sqlite.SQLiteDatabase
import android.util.Base64
import io.flutter.plugin.common.MethodCall
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.zip.CRC32
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [24, 35])
class TaskConversationTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private lateinit var repository: TimerRepository
    private lateinit var job: String
    private lateinit var task: String
    private val version get() = repository.snapshot().version
    private fun conversationVersion() = repository.taskConversation(job, task).version
    private fun png(): ByteArray = Base64.decode(
        "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAAEElEQVR4AQEFAPr/AP8AAP8FAAH/+lyI0QAAAABJRU5ErkJggg==",
        Base64.DEFAULT,
    )
    private fun largePng(): ByteArray {
        val original = png()
        val payload = byteArrayOf('K'.code.toByte(), 0) + ByteArray(2_100_000) { 'A'.code.toByte() }
        val typeAndData = "tEXt".toByteArray(Charsets.US_ASCII) + payload
        val chunk = ByteArrayOutputStream().apply {
            write(ByteBuffer.allocate(4).putInt(payload.size).array())
            write(typeAndData)
            write(ByteBuffer.allocate(4).putInt(CRC32().apply { update(typeAndData) }.value.toInt()).array())
        }.toByteArray()
        val iendOffset = original.size - 12
        return original.copyOfRange(0, iendOffset) + chunk + original.copyOfRange(iendOffset, original.size)
    }
    private fun count(table: String) = SQLiteDatabase.openDatabase(app.getDatabasePath("clockrove.db").path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
        db.rawQuery("SELECT COUNT(*) FROM $table", null).use { it.moveToFirst(); it.getInt(0) }
    }

    private fun headDeleted(kind: String, entityId: String): Long =
        SQLiteDatabase.openDatabase(
            app.getDatabasePath("clockrove.db").path, null, SQLiteDatabase.OPEN_READONLY,
        ).use { db ->
            db.rawQuery(
                "SELECT r.deleted FROM entity_heads h JOIN entity_revisions r ON r.id=h.revision_id " +
                    "WHERE h.kind=? AND h.entity_id=?",
                arrayOf(kind, entityId),
            ).use { rows -> assertTrue(rows.moveToFirst()); rows.getLong(0) }
        }

    private fun headPayload(kind: String, entityId: String): String? =
        SQLiteDatabase.openDatabase(
            app.getDatabasePath("clockrove.db").path, null, SQLiteDatabase.OPEN_READONLY,
        ).use { db ->
            db.rawQuery(
                "SELECT r.payload FROM entity_heads h JOIN entity_revisions r ON r.id=h.revision_id " +
                    "WHERE h.kind=? AND h.entity_id=?",
                arrayOf(kind, entityId),
            ).use { rows ->
                assertTrue(rows.moveToFirst())
                if (rows.isNull(0)) null else rows.getString(0)
            }
        }

    @Before fun setup() {
        app.deleteDatabase("clockrove.db")
        repository = TimerRepository(app, wallClock = { 2_000_000 })
        job = repository.createJob("Synthetic conversation job")
        val board = repository.boardSnapshot(job).board
        task = "conversation-task"
        assertNull(repository.saveCard("conversation-card", version, BoardStore.Draft(
            task, job, board.columns.first().id, "Synthetic tile installation", currency = board.currency,
        )).conflict)
    }
    @After fun close() { repository.close() }

    @Test fun commentsAreOrderedEditableAuditedAndImageOwnershipCascades() {
        val initial = repository.taskConversation(job, task)
        assertNull(repository.saveTaskComment("comment-add", initial.version, job, task, "comment-one", "First private progress note").conflict)
        var conversation = repository.taskConversation(job, task).conversation
        assertEquals("First private progress note", conversation.comments.single().body)
        assertNull(repository.attachTaskImage("image-comment", conversationVersion(), job, task, "comment-one", "image-one", png()).conflict)
        assertNull(repository.attachTaskImage("image-task", conversationVersion(), job, task, null, "image-two", png()).conflict)
        assertArrayEquals(byteArrayOf(137.toByte(), 80, 78, 71, 13, 10, 26, 10), requireNotNull(repository.taskAttachment("image-one")).bytes.copyOfRange(0, 8))
        val dispatch = BusinessDispatch(repository)
        val imageResponse = dispatch.call(MethodCall("taskAttachment", mapOf("attachmentId" to "image-one"))) as Map<*, *>
        assertArrayEquals(requireNotNull(repository.taskAttachment("image-one")).bytes, imageResponse["image"] as ByteArray)
        conversation = repository.taskConversation(job, task).conversation
        assertEquals(1, conversation.comments.single().attachments.size)
        val conversationResponse = dispatch.call(MethodCall("taskConversation", mapOf("jobId" to job, "taskId" to task))) as Map<*, *>
        val comments = conversationResponse["comments"] as List<*>
        assertEquals("First private progress note", (comments.single() as Map<*, *>)["body"])

        assertNull(repository.saveTaskComment("comment-edit", conversationVersion(), job, task, "comment-one", "Edited private progress note").conflict)
        conversation = repository.taskConversation(job, task).conversation
        assertEquals("Edited private progress note", conversation.comments.single().body)
        assertTrue(conversation.comments.single().updatedMillis >= conversation.comments.single().createdMillis)
        assertTrue(conversation.events.any { it.action == "EDITED" })

        assertNull(repository.removeTaskComment("comment-delete", conversationVersion(), job, task, "comment-one").conflict)
        conversation = repository.taskConversation(job, task).conversation
        assertTrue(conversation.comments.isEmpty())
        assertTrue(conversation.events.any { it.action == "DELETED" })
        assertNull(repository.taskAttachment("image-one"))
        assertNotNull(repository.taskAttachment("image-two"))
        assertEquals(1, count("task_attachments"))
        assertEquals(1L, headDeleted("task_comment", "comment-one"))
        assertEquals(1L, headDeleted("task_attachment", "image-one"))
        assertNull(headPayload("task_comment", "comment-one"))
        assertFalse(requireNotNull(headPayload("task_attachment", "image-one")).contains("data"))
        assertEquals(
            "TASK_COMMENT_UNAVAILABLE",
            repository.saveTaskComment(
                "comment-recreate-after-delete", conversationVersion(), job, task, "comment-one", "Do not resurrect this identity",
            ).conflict,
        )
        assertEquals(
            "TASK_IMAGE_ID_EXISTS",
            repository.attachTaskImage(
                "image-recreate-after-delete", conversationVersion(), job, task, null, "image-one", png(),
            ).conflict,
        )

        assertNull(repository.removeCard("remove-parent-task", version, job, task).conflict)
        assertEquals(0, count("task_comments"))
        assertEquals(0, count("task_comment_events"))
        assertEquals(0, count("task_attachments"))
        assertEquals(1L, headDeleted("task_attachment", "image-two"))
    }

    @Test fun schema17UpgradeBackfillsLiveTaskCommentAndAttachmentHeadsIdempotently() {
        assertNull(repository.saveTaskComment(
            "schema17-comment-add", conversationVersion(), job, task, "schema17-comment", "Backfilled note",
        ).conflict)
        assertNull(repository.attachTaskImage(
            "schema17-image-add", conversationVersion(), job, task, "schema17-comment", "schema17-image", png(),
        ).conflict)
        repository.close()

        SQLiteDatabase.openDatabase(
            app.getDatabasePath("clockrove.db").path,
            null,
            SQLiteDatabase.OPEN_READWRITE,
        ).use { db ->
            db.beginTransaction()
            try {
                db.execSQL(
                    "DELETE FROM revision_parents WHERE revision_id IN " +
                        "(SELECT id FROM entity_revisions WHERE kind IN('task_comment','task_attachment')) " +
                        "OR parent_id IN (SELECT id FROM entity_revisions WHERE kind IN('task_comment','task_attachment'))",
                )
                db.execSQL("DELETE FROM entity_heads WHERE kind IN('task_comment','task_attachment')")
                db.execSQL("DELETE FROM entity_revisions WHERE kind IN('task_comment','task_attachment')")
                db.execSQL("DROP TABLE location_deletion_ranges")
                db.version = 16
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }

        repository = TimerRepository(app, wallClock = { 2_000_000 })
        repository.snapshot() // Trigger SQLiteOpenHelper's 16 -> 17 migration before raw reads.
        assertEquals(0L, headDeleted("task_comment", "schema17-comment"))
        assertEquals(0L, headDeleted("task_attachment", "schema17-image"))
        val commentPayload = JSONObject(requireNotNull(headPayload("task_comment", "schema17-comment")))
        assertEquals("Backfilled note", commentPayload.getString("body"))
        val attachmentPayload = JSONObject(requireNotNull(headPayload("task_attachment", "schema17-image")))
        assertEquals("schema17-comment", attachmentPayload.getString("comment_id"))
        assertFalse(attachmentPayload.has("data"))
        val countAfterUpgrade = count("entity_revisions")

        repository.close()
        repository = TimerRepository(app, wallClock = { 2_000_000 })
        assertEquals(countAfterUpgrade, count("entity_revisions"))
    }

    @Test fun normalizedImageBytesAreBoundedAndTaskAllowsAtMostTwentyAttachments() {
        val valid = png()
        assertNotNull(repository.attachTaskImage("invalid-image", conversationVersion(), job, task, null, "invalid", byteArrayOf(1, 2, 3)).conflict)
        for (index in 1..20) {
            assertNull(repository.attachTaskImage("image-$index", conversationVersion(), job, task, null, "image-$index", valid).conflict)
        }
        assertEquals("TASK_IMAGE_LIMIT", repository.attachTaskImage("image-21", conversationVersion(), job, task, null, "image-21", valid).conflict)
        assertEquals(20, repository.taskConversation(job, task).conversation.taskAttachments.size)
    }

    @Test fun selectedImagesCommitTogetherAndKeepSelectionOrder() {
        val valid = png()
        val invalid = byteArrayOf(1, 2, 3)
        val rejected = repository.attachTaskImages(
            "batch-invalid", conversationVersion(), job, task, null,
            listOf("first-selection" to valid, "second-selection" to invalid),
        )
        assertEquals("INVALID_TASK_IMAGE", rejected.conflict)
        assertTrue(repository.taskConversation(job, task).conversation.taskAttachments.isEmpty())

        val selected = listOf("first-selection" to valid, "second-selection" to valid)
        val commandVersion = conversationVersion()
        val accepted = repository.attachTaskImages(
            "batch-valid", commandVersion, job, task, null,
            selected,
        )
        assertNull(accepted.conflict)
        assertEquals(accepted, repository.attachTaskImages("batch-valid", commandVersion, job, task, null, selected))
        assertEquals(
            listOf("first-selection", "second-selection"),
            repository.taskConversation(job, task).conversation.taskAttachments.map { it.id },
        )
    }

    @Test fun openConversationSurvivesLocationSamplesWhileClockedIn() {
        val opened = repository.taskConversation(job, task)
        val stateBeforeClockIn = version
        assertNull(repository.execute(TimerRepository.Command("clock-in-while-commenting", version,
            TimerRepository.Action.START, job, 1_000_000, "UTC", 0, TimerRepository.Origin.MANUAL)).conflict)
        val session = requireNotNull(repository.snapshot().running).id
        assertEquals(
            TimerRepository.SampleResult.RECORDED,
            repository.recordLocation(TimerRepository.LocationPoint(
                "comment-sample-one", session, 1_100_000, 1_100_100, 1.0, 2.0, 4.0,
            )),
        )
        assertTrue(version > stateBeforeClockIn)
        assertEquals(opened.version, repository.taskConversation(job, task).version)

        assertNull(repository.saveTaskComment("comment-while-clocked-in", opened.version, job, task,
            "clocked-in-comment", "Note while clocked in").conflict)
        val withComment = repository.taskConversation(job, task)
        assertEquals("Note while clocked in", withComment.conversation.comments.single().body)

        assertEquals(
            TimerRepository.SampleResult.RECORDED,
            repository.recordLocation(TimerRepository.LocationPoint(
                "comment-sample-two", session, 1_700_000, 1_700_100, 1.0, 2.0, 4.0,
            )),
        )
        assertEquals(withComment.version, repository.taskConversation(job, task).version)
        assertNull(repository.attachTaskImage("image-while-clocked-in", withComment.version, job, task,
            null, "clocked-in-image", png()).conflict)
        assertEquals(
            listOf("clocked-in-image"),
            repository.taskConversation(job, task).conversation.taskAttachments.map { it.id },
        )
    }

    @Test fun conversationTokenStillRejectsWritesStaleFromAnotherCommentChange() {
        val stale = repository.taskConversation(job, task)
        assertNull(repository.saveTaskComment("concurrent-first", stale.version, job, task,
            "concurrent-comment", "First note").conflict)
        assertEquals("STALE_STATE", repository.saveTaskComment("concurrent-second", stale.version, job, task,
            "concurrent-comment-two", "Second note").conflict)
        assertEquals(1, repository.taskConversation(job, task).conversation.comments.size)
    }

    @Test fun schemaUpgradeWidensImageStorageAndPreservesPriorAttachments() {
        val legacyImage = png()
        assertNull(repository.attachTaskImage("legacy-image-add", conversationVersion(), job, task, null, "legacy-image", legacyImage).conflict)
        repository.close()

        SQLiteDatabase.openDatabase(
            app.getDatabasePath("clockrove.db").path,
            null,
            SQLiteDatabase.OPEN_READWRITE,
        ).use { db ->
            db.beginTransaction()
            try {
                db.execSQL("DROP TABLE task_attachments")
                db.execSQL("DROP TABLE actual_costs")
                db.execSQL("DROP TABLE location_deletion_ranges") // Added in schema 16.
                db.execSQL("CREATE TABLE task_attachments(id TEXT PRIMARY KEY,task_id TEXT NOT NULL REFERENCES kanban_cards(id) ON DELETE CASCADE,comment_id TEXT REFERENCES task_comments(id) ON DELETE CASCADE,created_ms INTEGER NOT NULL,mime TEXT NOT NULL CHECK(mime='image/png'),data BLOB NOT NULL CHECK(length(data) BETWEEN 1 AND 2000000))")
                db.execSQL("CREATE INDEX task_attachments_task ON task_attachments(task_id,created_ms,id)")
                db.execSQL("INSERT INTO task_attachments VALUES(?,?,?,?,?,?)", arrayOf("legacy-image", task, null, 1L, "image/png", legacyImage))
                db.version = 12
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }

        repository = TimerRepository(app, wallClock = { 2_000_000 })
        assertArrayEquals(legacyImage, repository.taskAttachment("legacy-image")!!.bytes)
        val largerImage = largePng()
        val added = repository.attachTaskImage(
            "expanded-image-add", conversationVersion(), job, task, null, "expanded-image", largerImage,
        )
        assertNull(added.conflict)
        assertArrayEquals(largerImage, repository.taskAttachment("expanded-image")!!.bytes)
    }
}
