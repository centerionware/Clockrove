package io.github.centerionware.clockrove.tracking

import android.database.sqlite.SQLiteDatabase
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [24, 35])
class CombinedBillingSchemaTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val name = "combined-schema.db"

    @Before fun setup() { app.deleteDatabase(name) }
    @After fun close() { app.deleteDatabase(name) }

    @Test fun schemaSeventeenUpgradeWidensModesAndKeepsCascadeChildren() {
        SQLiteDatabase.openOrCreateDatabase(app.getDatabasePath(name), null).use { db ->
            db.execSQL("PRAGMA foreign_keys=ON")
            db.execSQL("CREATE TABLE customers(id TEXT PRIMARY KEY,name TEXT NOT NULL,email TEXT NOT NULL DEFAULT '',phone TEXT NOT NULL DEFAULT '',address TEXT NOT NULL DEFAULT '',notes TEXT NOT NULL DEFAULT '',archived INTEGER NOT NULL DEFAULT 0)")
            db.execSQL("CREATE TABLE app_settings(id INTEGER PRIMARY KEY CHECK(id=1),currency TEXT NOT NULL)")
            db.execSQL("CREATE TABLE jobs(id TEXT PRIMARY KEY,name TEXT NOT NULL,archived INTEGER NOT NULL DEFAULT 0, archived_ms INTEGER CHECK(archived_ms IS NULL OR archived_ms>=0), color_argb INTEGER NOT NULL DEFAULT 4279724885, billing_mode TEXT NOT NULL DEFAULT 'HOURLY' CHECK(billing_mode IN('HOURLY','TASK')), currency TEXT NOT NULL DEFAULT 'USD', hourly_rate_minor INTEGER CHECK(hourly_rate_minor IS NULL OR (typeof(hourly_rate_minor)='integer' AND hourly_rate_minor>=0)), customer_id TEXT REFERENCES customers(id), customer_email_override TEXT)")
            db.execSQL("CREATE TABLE job_money(id TEXT PRIMARY KEY NOT NULL REFERENCES jobs(id) ON DELETE CASCADE,minor_text TEXT)")
            db.execSQL("CREATE TABLE job_invoice_billing_policy(job_id TEXT PRIMARY KEY NOT NULL REFERENCES jobs(id) ON DELETE CASCADE,hourly_mode TEXT)")
            db.execSQL("CREATE TABLE job_location_recording(job_id TEXT PRIMARY KEY REFERENCES jobs(id) ON DELETE CASCADE,enabled INTEGER NOT NULL)")
            db.execSQL("INSERT INTO app_settings(id,currency) VALUES(1,'USD')")
            db.execSQL("INSERT INTO jobs(id,name,currency,billing_mode) VALUES('job','Synthetic job','USD','TASK')")
            db.execSQL("INSERT INTO job_money(id,minor_text) VALUES('job','12345')")
            db.execSQL("INSERT INTO job_invoice_billing_policy(job_id,hourly_mode) VALUES('job','ROUND_TOTAL_UP')")
            db.execSQL("INSERT INTO job_location_recording(job_id,enabled) VALUES('job',0)")

            db.setForeignKeyConstraintsEnabled(false)
            db.beginTransaction()
            try {
                BusinessSchema.migrateCombinedBilling(db)
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            db.setForeignKeyConstraintsEnabled(true)

            db.rawQuery("SELECT default_billing_mode FROM app_settings WHERE id=1", null).use {
                assertTrue(it.moveToFirst()); assertEquals("HOURLY", it.getString(0))
            }
            db.execSQL("UPDATE jobs SET billing_mode='COMBINED' WHERE id='job'")
            db.rawQuery("SELECT billing_mode FROM jobs WHERE id='job'", null).use {
                assertTrue(it.moveToFirst()); assertEquals("COMBINED", it.getString(0))
            }
            assertEquals(1L, count(db, "job_money"))
            assertEquals(1L, count(db, "job_invoice_billing_policy"))
            assertEquals(1L, count(db, "job_location_recording"))
            db.rawQuery("SELECT minor_text FROM job_money WHERE id='job'", null).use {
                assertTrue(it.moveToFirst()); assertEquals("12345", it.getString(0))
            }
            db.rawQuery("PRAGMA foreign_key_check", null).use { assertFalse(it.moveToFirst()) }
        }
    }

    private fun count(db: SQLiteDatabase, table: String): Long =
        db.rawQuery("SELECT COUNT(*) FROM $table", null).use { it.moveToFirst(); it.getLong(0) }
}
