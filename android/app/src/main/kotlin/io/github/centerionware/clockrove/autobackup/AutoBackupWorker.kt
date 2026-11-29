package io.github.centerionware.clockrove.autobackup

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.work.Worker
import androidx.work.WorkerParameters
import io.flutter.FlutterInjector
import io.flutter.embedding.engine.FlutterEngine
import io.github.centerionware.clockrove.tracking.BackupHostApi
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit

internal class AutoBackupWorkerStartFailure(
    val code: String,
    cause: Throwable,
) : Exception(cause)

/**
 * Bounded, user-facing codes for failures before Dart can report its own code.
 * The Flutter surface maps these to localized explanations.
 */
internal fun headlessFailureCode(failure: Throwable): String =
    (failure as? AutoBackupWorkerStartFailure)?.code ?: "WORKER_FAILED"

/** Runs even when Clockrove has no Activity, using a short-lived headless engine. */
class AutoBackupWorker(
    appContext: Context,
    params: WorkerParameters,
) : Worker(appContext, params) {
    override fun doWork(): Result {
        val store = AutoBackupSettingsStore(applicationContext)
        val settings = try {
            store.read()
        } catch (_: Exception) {
            return Result.failure()
        }
        if (!settings.enabled) return Result.success()
        val folder = settings.folderUri
        if (folder == null) {
            recordFailure(store, "FOLDER_REQUIRED")
            return Result.failure()
        }
        if (!AutoBackupFolder.hasWritePermission(applicationContext, folder)) {
            recordFailure(store, "FOLDER_UNAVAILABLE")
            return Result.failure()
        }
        val outcome = try {
            runHeadlessBackup()
        } catch (failure: Exception) {
            recordFailure(store, headlessFailureCode(failure))
            return retryOrFail()
        }
        return when {
            outcome == null -> {
                recordFailure(store, "TIMEOUT")
                retryOrFail()
            }
            outcome.ok -> Result.success()
            outcome.retry -> Result.retry()
            else -> Result.failure()
        }
    }

    private fun runHeadlessBackup(): AutoBackupWorkerBridge.Outcome? {
        // FlutterEngine's platform task runner is the Android main thread.
        // Build and destroy it there, then wait on WorkManager's worker thread.
        val session = try {
            onMainThread { createHeadlessSession() }
        } catch (failure: Exception) {
            throw AutoBackupWorkerStartFailure("ENGINE_UNAVAILABLE", failure)
        }
        return try {
            // An engine that never reaches Dart (a missing entrypoint in the
            // release snapshot, for example) would otherwise look like a slow
            // backup and be reported as a timeout many minutes later.
            if (!session.bridge.awaitStarted(ENGINE_START_TIMEOUT_MILLIS)) {
                throw AutoBackupWorkerStartFailure(
                    "ENGINE_UNAVAILABLE",
                    IllegalStateException("The backup engine did not reach Dart"),
                )
            }
            session.bridge.await(DART_TIMEOUT_MILLIS)
        } finally {
            // A completed backup must not be reported as failed just because
            // the headless engine could not be torn down cleanly.
            try {
                onMainThread { session.close() }
            } catch (_: Exception) {
                // The worker host also cleans up on detach.
            }
        }
    }

    private fun createHeadlessSession(): HeadlessSession {
        val bridge = AutoBackupWorkerBridge()
        val engine = FlutterEngine(applicationContext)
        try {
            val backupHost = BackupHostApi(
                applicationContext,
                engine.dartExecutor.binaryMessenger,
            )
            val autoHost = AutoBackupWorkerHostApi(
                applicationContext,
                engine.dartExecutor.binaryMessenger,
                bridge,
            )
            // autoBackupMain lives in the root library so the release snapshot
            // always contains it; see AutoBackupEntrypoint.
            engine.dartExecutor.executeDartEntrypoint(
                AutoBackupEntrypoint.create(
                    FlutterInjector.instance().flutterLoader().findAppBundlePath(),
                ),
            )
            return HeadlessSession(engine, backupHost, autoHost, bridge)
        } catch (failure: Throwable) {
            engine.destroy()
            throw failure
        }
    }

    private fun <T> onMainThread(block: () -> T): T {
        if (Looper.myLooper() == Looper.getMainLooper()) return block()
        val future = CompletableFuture<T>()
        val posted = Handler(Looper.getMainLooper()).post {
            try {
                future.complete(block())
            } catch (error: Throwable) {
                future.completeExceptionally(error)
            }
        }
        if (!posted) throw IllegalStateException("The main thread is unavailable")
        return try {
            future.get(MAIN_THREAD_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        } catch (failure: ExecutionException) {
            throw failure.cause ?: failure
        }
    }

    private class HeadlessSession(
        private val engine: FlutterEngine,
        private val backupHost: BackupHostApi,
        private val autoHost: AutoBackupWorkerHostApi,
        val bridge: AutoBackupWorkerBridge,
    ) {
        fun close() {
            autoHost.detach()
            backupHost.detach()
            engine.destroy()
        }
    }

    private fun retryOrFail(): Result =
        if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.failure()

    private fun recordFailure(store: AutoBackupSettingsStore, code: String) {
        try {
            store.recordResult(success = false, code = code, fileName = null)
        } catch (_: Exception) {
            // The next run reports the same failure from the settings channel.
        }
    }

    private companion object {
        const val ENGINE_START_TIMEOUT_MILLIS = 60L * 1000L
        const val DART_TIMEOUT_MILLIS = 9L * 60L * 1000L
        const val MAIN_THREAD_TIMEOUT_SECONDS = 10L
        const val MAX_ATTEMPTS = 2
    }
}
