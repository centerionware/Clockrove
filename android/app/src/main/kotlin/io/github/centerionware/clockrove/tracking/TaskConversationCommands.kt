package io.github.centerionware.clockrove.tracking

import android.database.sqlite.SQLiteDatabase
import org.json.JSONArray

/**
 * Runs one task conversation command against the conversation's own content
 * token instead of the global committed-state version. The global version also
 * advances for location samples and timer commits, so checking it rejected
 * comment and photo saves whenever a location point landed while the screen was
 * open. The content token still rejects writes made stale by another comment,
 * photo or archive change.
 */
internal fun TimerRepository.conversationChange(
    id: String,
    version: Long,
    jobId: String,
    taskId: String,
    action: String,
    values: List<Any?>,
    change: (SQLiteDatabase) -> String?,
): TimerRepository.Outcome {
    require(id.isNotBlank())
    val fingerprint = JSONArray(listOf<Any?>(version, action, jobId, taskId) + values).toString()
    val db = helper.writableDatabase
    val outcome: TimerRepository.Outcome
    var changed = false
    db.beginTransaction()
    try {
        priorOutcome(db, id, fingerprint)?.let { db.setTransactionSuccessful(); return it }
        val before = TaskConversationStore.version(db, jobId, taskId)
        val conflict = if (before != version) "STALE_STATE" else change(db)
        val next = if (conflict == null) TaskConversationStore.version(db, jobId, taskId) else before
        changed = conflict == null
        if (changed) db.execSQL("UPDATE state SET version=version+1 WHERE id=1")
        db.execSQL("INSERT INTO commands(id,fingerprint,version,conflict) VALUES (?,?,?,?)",
            arrayOf<Any?>(id, fingerprint, next, conflict))
        outcome = TimerRepository.Outcome(next, conflict)
        db.setTransactionSuccessful()
    } finally { db.endTransaction() }
    if (changed) publishVersion(readSnapshot(db).version)
    return outcome
}
