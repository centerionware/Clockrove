import 'dart:io';
import 'dart:typed_data';

import 'package:clockrove/backup/backup_crypto_v2.dart';
import 'package:clockrove/backup/backup_snapshot_exporter.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:integration_test/integration_test.dart';

import 'backup_document_fixture_seed.dart';

void main() {
  IntegrationTestWidgetsFlutterBinding.ensureInitialized();

  testWidgets('export synthetic document picker fixture', (tester) async {
    await tester.runAsync(() async {
      await seedBackupDocumentFixture();

      final backup = await BackupSnapshotExporter().exportStream();
      final file = File(
        '${Directory.systemTemp.path}/clockrove-picker-fixture.clockrove',
      );
      try {
        final sink = _SyntheticFixtureSink(file);
        await for (final chunk in backup.archiveStream) {
          await sink.write(chunk);
        }
        await sink.commit();
        // ignore: avoid_print
        print('CLOCKROVE_DOCUMENT_FIXTURE path=${file.path}');
      } finally {
        await backup.close();
      }
    });
  });
}

final class _SyntheticFixtureSink implements BackupTransactionalByteSink {
  _SyntheticFixtureSink(this.file);

  final File file;
  final _bytes = BytesBuilder(copy: true);

  @override
  Future<void> write(List<int> bytes) async {
    if (_bytes.length + bytes.length > 1024 * 1024) {
      throw StateError('Synthetic document fixture exceeded 1 MiB.');
    }
    _bytes.add(bytes);
  }

  @override
  Future<void> commit() async {
    await file.writeAsBytes(_bytes.takeBytes(), flush: true);
  }

  @override
  Future<void> discard() async {
    _bytes.clear();
    if (await file.exists()) await file.delete();
  }
}
