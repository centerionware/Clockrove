package io.github.centerionware.clockrove.tracking

import android.database.sqlite.SQLiteDatabase
import io.flutter.plugin.common.MethodCall
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class WorkspaceDatabaseCompatibilityTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val database get() = app.getDatabasePath("clockrove.db")
    private val at = 1793494800000L
    private val jobId = "Legacy work 設備"
    private val jobName = "Synthetic legacy work"
    private val pdf = "%PDF-synthetic-frozen-quote".toByteArray()
    private val legacyScope = QuoteScopeStore.Draft(
        "old-accepted", 1, "legacy-scope-job",
        listOf(QuoteScopeStore.Item("line", "legacy-scope-task", "Legacy planned work")),
        "", true, "Legacy scope",
    )
    private lateinit var issued: QuoteStore.Revision
    private lateinit var accepted: QuoteStore.Revision

    @Before fun seedLegacyDatabase() {
        app.deleteDatabase(database.name)
        database.parentFile!!.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(database, null).use { db ->
            db.setForeignKeyConstraintsEnabled(true)
            val schema = javaClass.getResourceAsStream("/schema_v8.json")!!.bufferedReader().use { it.readText() }
            val statements = JSONArray(schema)
            for (index in 0 until statements.length()) db.execSQL(statements.getString(index))
            assertEquals(8, db.version)
            // The quote installer is the unchanged v8-to-v9 migration.
            QuoteStore.install(db)
            db.version = 9
            db.execSQL("INSERT INTO jobs(id,name,currency) VALUES(?,?,'USD')", arrayOf(jobId, jobName))
            db.execSQL("INSERT INTO kanban_columns VALUES('legacy-column',?,'Done',0,1)", arrayOf(jobId))
            db.execSQL(
                "INSERT INTO kanban_cards(id,job_id,column_id,title,position,completed_ms,currency) VALUES('legacy-task',?,'legacy-column','Existing task',0,?,'USD')",
                arrayOf<Any?>(jobId, at),
            )
            db.execSQL(
                "INSERT INTO sessions VALUES('legacy-session',?,?,?,'UTC',0,'MANUAL')",
                arrayOf<Any?>(jobId, at - 3600000, at),
            )
            db.execSQL(
                "INSERT INTO location_points VALUES('legacy-location','legacy-session',?,?,1.0,2.0,3.0)",
                arrayOf(at - 2000, at - 1000),
            )
            val jobReceipt = JSONArray(listOf(0L, "JOB_CREATE", jobId, jobName)).toString()
            db.execSQL("INSERT INTO commands VALUES('legacy-job-create',?,1,NULL)", arrayOf(jobReceipt))
            db.execSQL("UPDATE state SET version=7")
            issued = seedIssuedQuote(db, "old-issued", "Q-1000")
            seedIssuedQuote(db, "old-accepted", "Q-1001")
            assertNull(QuoteStore.decide(db, "old-accepted", 1, "ACCEPTED", "Legacy acceptance", true, at))
            accepted = requireNotNull(QuoteStore.latest(db, "old-accepted"))
            db.execSQL("UPDATE quote_counter SET next_number=1002")
            db.execSQL("INSERT INTO quote_pdfs VALUES('old-accepted:1','old-accepted',1,?)", arrayOf(pdf))
            seedLegacyScope(db)
        }
    }

    @After fun removeDatabase() {
        app.deleteDatabase(database.name)
    }

    @Test fun databaseUpgradeAndReopenPreserveLegacyCommandsQuotesAndWork() {
        withRepository { repo ->
            assertEquals(7L, repo.snapshot().version)
            assertLegacyWork(repo)
            assertEquals(issued, repo.quote("old-issued").latest)
            assertEquals(accepted, repo.quote("old-accepted").latest)
            assertEquals(jobName, repo.quote("old-issued").jobName)
            assertEquals(listOf("old-issued"), repo.quotes(status = "ISSUED", jobId = jobId).page.entries.map { it.id })
            assertEquals(listOf("old-accepted"), repo.quotes(status = "ACCEPTED", jobId = jobId).page.entries.map { it.id })
            assertEquals(mapOf("line" to "legacy-scope-job"), repo.quote("old-accepted").linkedJobs)
            assertArrayEquals(pdf, repo.quoteDocument("old-accepted", 1).pdf)

            // An old client retry omitted customerId. Its receipt keeps the
            // original outcome even though the current state has moved on.
            val legacyRequest = mapOf("id" to "legacy-job-create", "version" to 0L, "jobId" to jobId, "name" to jobName)
            val dispatch = TimerDispatch(repo)
            assertEquals(TimerRepository.Outcome(1L, null), dispatch.call(MethodCall("createJob", legacyRequest)))
            assertEquals(TimerRepository.Outcome(7L, null), repo.applyQuoteScope("legacy-convert", 6L, legacyScope))
            assertEquals(7L, repo.snapshot().version)

            val conversion = QuoteScopeStore.Draft(
                "old-issued", 1, "converted-job",
                listOf(QuoteScopeStore.Item("line", "converted-task", "Quoted part")),
                "", true, "Converted job", acceptRevision = true,
            )
            assertEquals(TimerRepository.Outcome(8L, null), repo.applyQuoteScope("convert", 7L, conversion))
            assertEquals(mapOf("line" to "converted-job"), repo.quote("old-issued").linkedJobs)
            assertLegacyWork(repo)
        }
        withRepository { repo ->
            assertEquals(8L, repo.snapshot().version)
            assertEquals(accepted, repo.quote("old-accepted").latest)
            assertEquals(issued.payload, repo.quote("old-issued").latest?.payload)
            assertEquals("ACCEPTED", repo.quote("old-issued").latest?.decision)
            assertEquals(listOf("old-issued"), repo.quotes(jobId = "converted-job").page.entries.map { it.id })
            assertArrayEquals(pdf, repo.quoteDocument("old-accepted", 1).pdf)
            assertLegacyWork(repo)
        }
        SQLiteDatabase.openDatabase(database.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            assertEquals(17, db.version)
            db.rawQuery("PRAGMA foreign_key_check", null).use { assertFalse(it.moveToFirst()) }
        }
    }

    private fun seedIssuedQuote(db: SQLiteDatabase, id: String, number: String): QuoteStore.Revision {
        val draft = QuoteStore.Draft(
            id, null, jobId, "Synthetic estimate", "USD", 0,
            listOf(QuoteStore.Line("line", "Quoted part", "", "ITEM", "10000", "1200")),
        )
        val payload = JSONObject(mapOf(
            "draft" to JSONObject(draft.encode()), "number" to number, "revision" to 1, "created" to at,
            "digits" to 2, "subtotal" to "12.00", "tax" to "0.00", "total" to "12.00",
            "customer" to "", "email" to "", "customerAddress" to "", "job" to jobName, "company" to "",
            "companyEmail" to "", "companyPhone" to "", "companyAddress" to "", "companyWebsite" to "",
            "style" to "MODERN", "header" to "", "footer" to "", "subject" to "", "body" to "",
        )).toString()
        db.execSQL("INSERT INTO quotes VALUES(?,?,?)", arrayOf<Any?>(id, number, at))
        db.execSQL(
            "INSERT INTO quote_revisions VALUES(?,1,NULL,?,?,NULL,?,NULL)",
            arrayOf<Any?>(id, jobId, payload, at),
        )
        RevisionStore.record(
            db, "quote_revision", "$id:1", jobId,
            mapOf("quote_id" to id, "revision" to 1, "payload" to payload, "logo_id" to null), at,
        )
        return QuoteStore.Revision(id, 1, number, payload, at, null, null)
    }

    private fun seedLegacyScope(db: SQLiteDatabase) {
        db.execSQL("INSERT INTO jobs(id,name,currency,billing_mode) VALUES('legacy-scope-job','Legacy scope','USD','TASK')")
        db.execSQL("INSERT INTO kanban_columns VALUES('legacy-open','legacy-scope-job','To do',0,0)")
        db.execSQL("INSERT INTO kanban_cards(id,job_id,column_id,title,position,currency) VALUES('legacy-scope-task','legacy-scope-job','legacy-open','Legacy planned work',0,'USD')")
        db.execSQL("INSERT INTO quote_scope_lines VALUES('old-accepted','line','legacy-scope-job','legacy-scope-task','ITEM',1,?)", arrayOf(at))
        db.execSQL("INSERT INTO quote_scope_revisions VALUES('old-accepted',1,'line','',?,0,0)", arrayOf(at))
        // Released QUOTE_SCOPE_APPLY receipts had no acceptRevision field.
        val rawReceipt = JSONArray(listOf(
            6L, "QUOTE_SCOPE_APPLY", "old-accepted", 1, "legacy-scope-job",
            JSONArray(listOf(legacyScope.items.single().json())), "", true, "Legacy scope", false, false,
        )).toString()
        db.execSQL("INSERT INTO commands VALUES('legacy-convert',?,7,NULL)", arrayOf(OpaqueReceipt.compact(rawReceipt)))
    }

    private fun assertLegacyWork(repo: TimerRepository) {
        assertEquals(jobName, repo.snapshot().jobs.single { it.id == jobId }.name)
        assertEquals("legacy-task", repo.boardSnapshot(jobId).board.cards.single().id)
        val entry = repo.sessionHistory(jobId).page.entries.single()
        assertEquals("legacy-session", entry.id)
        assertEquals(at - 3600000, entry.start)
        assertEquals(at, entry.end)
        assertEquals("legacy-location", repo.locationPoints(entry.id).single().id)
        assertNull(repo.snapshot().running)
    }

    private fun withRepository(block: (TimerRepository) -> Unit) {
        val repo = TimerRepository(app, wallClock = { at })
        try {
            block(repo)
        } finally {
            repo.close()
        }
    }
}
