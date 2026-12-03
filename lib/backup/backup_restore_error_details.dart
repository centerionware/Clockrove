import 'package:material_ui/material_ui.dart';

import 'package:flutter/services.dart';

import '../l10n/app_localizations.dart';
import 'backup_crypto_v2.dart';
import 'backup_restore_importer.dart';

/// Stable restore code plus an optional structured support identifier, kept copyable
/// so a failed restore can be reported without reproducing the whole archive.
final class BackupRestoreErrorDetails extends StatelessWidget {
  const BackupRestoreErrorDetails({super.key, required this.code, this.detail});

  final String code;
  final String? detail;

  @override
  Widget build(BuildContext context) {
    final detail = this.detail;
    return Padding(
      padding: const EdgeInsets.only(top: 4),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          SelectableText(
            AppMessage.restoreErrorCode.format(context, {'code': code}),
            key: const ValueKey('restore-error-code'),
            style: Theme.of(context).textTheme.bodySmall,
          ),
          if (detail != null) ...[
            const SizedBox(height: 4),
            SelectableText(
              AppMessage.restoreErrorDetails.format(context, {
                'detail': detail,
              }),
              key: const ValueKey('restore-error-details'),
              style: Theme.of(context).textTheme.bodySmall,
            ),
          ],
        ],
      ),
    );
  }
}

AppMessage backupRestoreErrorMessage(Object error) => switch (error) {
  BackupCryptoV2CancelledException() => AppMessage.restoreCancelled,
  BackupUnlockException() => AppMessage.restoreUnlockFailed,
  BackupRestoreImportCleanupException() ||
  BackupCryptoV2CleanupException() => AppMessage.restoreCleanupFailed,
  BackupRestoreReason(:final code) when code.startsWith('schema-') =>
    AppMessage.restoreUnsupportedSchema,
  PlatformException(code: 'SCHEMA_UNSUPPORTED') =>
    AppMessage.restoreUnsupportedSchema,
  BackupRestoreReason(
    code: 'row-limit' || 'media-count-limit' || 'media-bytes-limit',
  ) ||
  PlatformException(
    code: 'SNAPSHOT_LIMIT_EXCEEDED',
  ) => AppMessage.restoreStageLimit,
  PlatformException(code: 'INVALID_REVISION_GRAPH') =>
    AppMessage.restoreInvalidHistory,
  _ => AppMessage.restoreFailed,
};
