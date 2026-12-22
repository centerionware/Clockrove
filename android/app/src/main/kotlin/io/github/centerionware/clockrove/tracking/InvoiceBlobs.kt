package io.github.centerionware.clockrove.tracking

import android.database.sqlite.SQLiteDatabase
import android.os.ParcelFileDescriptor

/** Keep bounded document bytes out of the metadata cursor's fixed-size window. */
internal object InvoiceBlobs {
    const val MAX_DOCUMENT_BYTES = 20_000_000
    private val blobTargets = mapOf(
        "invoices" to "pdf",
        "invoice_copies" to "pdf",
        "logo_assets" to "bytes",
        "quote_pdfs" to "bytes",
    )
    private val blobColumns = blobTargets.values.toSet()

    fun original(db: SQLiteDatabase, id: String): ByteArray? = read(db, "invoices", "pdf", id, MAX_DOCUMENT_BYTES)
    fun copy(db: SQLiteDatabase, id: String): ByteArray? = read(db, "invoice_copies", "pdf", id, MAX_DOCUMENT_BYTES)
    fun logo(db: SQLiteDatabase, id: String): ByteArray? = read(db, "logo_assets", "bytes", id, ImageLimits.NORMALIZED_BYTES)
    fun quote(db: SQLiteDatabase, id: String): ByteArray? = read(db, "quote_pdfs", "bytes", id, MAX_DOCUMENT_BYTES)

    private fun read(db: SQLiteDatabase, table: String, column: String, id: String, maximum: Int): ByteArray? {
        require(blobTargets[table] == column) { "INVALID_SQL_IDENTIFIER" }
        val size = db.compileStatement(
            "SELECT CASE WHEN ${SqlIdent.quote(column, blobColumns)} IS NULL THEN -1 WHEN typeof(${SqlIdent.quote(column, blobColumns)})='blob' THEN length(${SqlIdent.quote(column, blobColumns)}) ELSE -2 END FROM ${SqlIdent.quote(table, blobTargets.keys)} WHERE id=?"
        ).use {
            it.bindString(1, id); it.simpleQueryForLong()
        }
        if (size == -1L) return null
        check(size in 1..maximum.toLong()) { "INVALID_INVOICE_BLOB" }
        // Small normal documents avoid the descriptor/shared-memory allocation.
        // Their one-column row is bounded independently of payload and logo size.
        if (size <= 65536) return db.rawQuery(
            "SELECT ${SqlIdent.quote(column, blobColumns)} FROM ${SqlIdent.quote(table, blobTargets.keys)} WHERE id=?", arrayOf(id)
        ).use {
            check(it.moveToFirst()); it.getBlob(0).also { bytes -> check(bytes.size.toLong() == size) { "INVOICE_BLOB_CHANGED" } }
        }
        val descriptor = db.compileStatement(
            "SELECT ${SqlIdent.quote(column, blobColumns)} FROM ${SqlIdent.quote(table, blobTargets.keys)} WHERE id=?"
        ).use {
            it.bindString(1, id)
            checkNotNull(it.simpleQueryForBlobFileDescriptor()) { "INVOICE_BLOB_UNAVAILABLE" }
        }
        return ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { input ->
            val bytes = ByteArray(size.toInt())
            var offset = 0
            while (offset < bytes.size) {
                val count = input.read(bytes, offset, bytes.size - offset)
                check(count > 0) { "INVOICE_BLOB_TRUNCATED" }
                offset += count
            }
            check(input.read() == -1) { "INVOICE_BLOB_CHANGED" }
            bytes
        }
    }
}
