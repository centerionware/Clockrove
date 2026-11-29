package io.github.centerionware.clockrove.autobackup

import io.flutter.embedding.engine.dart.DartExecutor

/**
 * Points the headless engine at the worker function rather than the app entrypoint.
 *
 * The function is defined in the app's root library, which every release
 * snapshot contains. The two-argument constructor keeps the bundle and function
 * slots unambiguous: Flutter versions have ordered the optional third argument
 * (the Dart library) differently, and a wrong slot starts an engine that runs
 * no Dart at all.
 */
internal object AutoBackupEntrypoint {
    const val DART_FUNCTION = "autoBackupMain"

    fun create(bundlePath: String) = DartExecutor.DartEntrypoint(
        bundlePath,
        DART_FUNCTION,
    )
}
