import 'dart:typed_data';

import 'package:clockrove/backup/backup_archive.dart';
import 'package:clockrove/backup/backup_crypto.dart';
import 'package:clockrove/backup/backup_crypto_v2.dart';
import 'package:clockrove/backup/backup_file_api.dart';
import 'package:clockrove/backup/backup_import_api.dart';
import 'package:clockrove/backup/backup_restore_importer.dart';
import 'package:crypto/crypto.dart' show sha256;
import 'package:cryptography/cryptography.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';

const _password = 'synthetic historical passphrase';
const _values = {'id': 'legacy-job', 'name': 'Historical job'};

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();
  const channel = MethodChannel('clockrove/backup/v1');
  final messenger =
      TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger;

  tearDown(() => messenger.setMockMethodCallHandler(channel, null));

  for (final wrapper in ['plaintext', 'CLKROVE1', 'CLKROVE2']) {
    test(
      'previews a schema-16 $wrapper backup without changing its bytes',
      () async {
        final format = wrapper == 'plaintext' ? 2 : 1;
        final archive = await _historicalArchive(format);
        final file = await _wrap(archive, wrapper);
        final original = Uint8List.fromList(file);
        final source = _Source(file);
        final calls = <String>[];
        messenger.setMockMethodCallHandler(channel, (call) async {
          calls.add(call.method);
          final args = call.arguments as Map;
          switch (call.method) {
            case 'beginBackupImport':
              expect(args['archiveFormatVersion'], format);
              expect(args['schemaVersion'], 16);
              expect(args['archiveDigest'], sha256.convert(archive).toString());
              expect(args['recordCount'], 1);
              return {
                'importId': 'legacy-import',
                'archiveFormatVersion': format,
                'schemaVersion': 16,
                'maxPageBytes': 255 * 1024,
                'maxBlobChunkBytes': maxBackupImportBlobChunkBytes,
                'idleExpiryMillis': 60000,
              };
            case 'appendBackupImportPage':
              expect(args['firstOrdinal'], 0);
              expect(args['records'], [
                {
                  'type': 'row',
                  'table': 'jobs',
                  'values': _values,
                  'blobs': [],
                },
              ]);
              return {'nextOrdinal': 1};
            case 'finishBackupImport':
              return {
                'importId': 'legacy-import',
                'previewToken': 'migrated-preview',
                'schemaVersion': currentBackupImportSchemaVersion,
                'localStateVersion': 7,
                'recordCount': 1,
                'mediaCount': 0,
                'mediaBytes': 0,
                'stagedRecordBytes': 64,
                'addedCount': 1,
                'changedCount': 0,
                'deletedCount': 0,
                'unchangedCount': 0,
                'unresolvedReferenceCount': 0,
                'timeOverlapCount': 0,
                'conflictCount': 0,
                'openSessionCount': 0,
                'localOpenSessionCount': 0,
                'applyReady': true,
              };
            case 'closeBackupImport':
              return {'closed': true};
            default:
              fail('Unexpected native operation: ${call.method}');
          }
        });

        final importer = BackupRestoreImporter(
          api: BackupImportApi(channel: channel),
        );
        final plain = await isPlainBackupArchive(source);
        expect(plain, wrapper == 'plaintext');
        final result = plain
            ? await importer.previewPlainArchive(archive: source)
            : await importer.decryptAndPreview(
                encryptedEnvelope: source,
                password: _password,
              );
        expect(result.preview.schemaVersion, currentBackupImportSchemaVersion);
        expect(result.preview.recordCount, 1);
        expect(await result.close(), isTrue);
        expect(calls, [
          'beginBackupImport',
          'appendBackupImportPage',
          'finishBackupImport',
          'closeBackupImport',
        ]);
        expect(file, original);
      },
    );
  }

  test('rejects a tampered CLKROVE1 envelope before native staging', () async {
    final archive = await _historicalArchive(1);
    final file = await _wrap(archive, 'CLKROVE1');
    file[file.length - 1] ^= 1;
    final calls = <String>[];
    messenger.setMockMethodCallHandler(channel, (call) async {
      calls.add(call.method);
      return null;
    });
    final importer = BackupRestoreImporter(
      api: BackupImportApi(channel: channel),
    );
    await expectLater(
      importer.decryptAndPreview(
        encryptedEnvelope: _Source(file),
        password: _password,
      ),
      throwsA(isA<BackupUnlockException>()),
    );
    expect(calls, isEmpty);
  });
}

Future<Uint8List> _historicalArchive(int format) async {
  final archive = await BackupArchiveCodec.encode(
    schemaVersion: 16,
    stateVersion: 7,
    capturedAtUtcMillis: 1700000000000,
    rows: [const BackupArchiveRow(table: 'jobs', values: _values, blobs: [])],
  );
  if (format == 2) return archive;

  // Format 1 uses the same record encoding. Its 48-byte header stores
  // the record and media section sizes as unsigned 32-bit integers.
  final currentHeader = ByteData.sublistView(archive);
  final legacy = Uint8List(archive.length - 8)
    ..setRange(0, 40, archive)
    ..setRange(48, archive.length - 8, archive, 56);
  ByteData.sublistView(legacy)
    ..setUint16(8, 1)
    ..setUint16(10, 48)
    ..setUint32(40, currentHeader.getUint64(40))
    ..setUint32(44, currentHeader.getUint64(48));
  return legacy;
}

Future<Uint8List> _wrap(Uint8List archive, String wrapper) async {
  if (wrapper == 'plaintext') return archive;
  if (wrapper == 'CLKROVE1') {
    return BackupCrypto.encrypt(password: _password, archive: archive);
  }
  // The first CLKROVE2 writer used a 64-byte header with 32-bit limits.
  // Build the old profile with a fixed salt for this synthetic fixture.
  final salt = List<int>.generate(16, (index) => index);
  final header = Uint8List(64)
    ..setRange(0, 8, 'CLKROVE2'.codeUnits)
    ..setRange(12, 15, [1, 1, 1])
    ..setRange(24, 27, [1, 16, 16])
    ..setRange(40, 56, salt);
  ByteData.sublistView(header)
    ..setUint16(8, 2)
    ..setUint16(10, header.length)
    ..setUint32(16, 19 * 1024)
    ..setUint32(20, 2)
    ..setUint32(28, 64 * 1024)
    ..setUint32(32, 64 * 1024 * 1024)
    ..setUint32(36, 1024);
  final key = await Argon2id(
    memory: 19 * 1024,
    parallelism: 1,
    iterations: 2,
    hashLength: 32,
  ).deriveKeyFromPassword(password: _password, nonce: salt);
  final cipher = AesGcm.with256bits();

  Future<List<int>> seal(int type, int sequence, Uint8List plaintext) async {
    final frame = Uint8List(9)..[0] = type;
    ByteData.sublistView(frame)
      ..setUint32(1, sequence)
      ..setUint32(5, plaintext.length);
    final nonce = Uint8List(12);
    ByteData.sublistView(nonce)
      ..setUint32(0, type)
      ..setUint64(4, sequence);
    final box = await cipher.encrypt(
      plaintext,
      secretKey: key,
      nonce: nonce,
      aad: [...header, ...frame],
    );
    return [...frame, ...box.cipherText, ...box.mac.bytes];
  }

  final manifest = Uint8List(48)
    ..setRange(0, 4, 'END2'.codeUnits)
    ..setRange(16, 48, sha256.convert(archive).bytes);
  ByteData.sublistView(manifest)
    ..setUint32(4, 1)
    ..setUint64(8, archive.length);
  return Uint8List.fromList([
    ...header,
    ...await seal(1, 0, archive),
    ...await seal(0x7f, 1, manifest),
  ]);
}

final class _Source implements BackupEncryptedSource {
  const _Source(this.bytes);

  final Uint8List bytes;

  @override
  int get totalBytes => bytes.length;

  @override
  Stream<List<int>> openRead() async* {
    for (var offset = 0; offset < bytes.length; offset += 5) {
      final end = offset + 5;
      yield Uint8List.sublistView(
        bytes,
        offset,
        end < bytes.length ? end : bytes.length,
      );
    }
  }
}
