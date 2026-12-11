import 'dart:typed_data';

import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../tracking/timer_api.dart';
import '../tracking/timer_providers.dart';
import 'report_api.dart';

class JobCreditEntry {
  const JobCreditEntry({
    required this.id,
    required this.amountMinor,
    required this.currency,
    required this.received,
    required this.timezone,
    required this.offsetSeconds,
    required this.receivedLabel,
    required this.method,
    required this.note,
    required this.recorded,
    required this.appliedMinor,
  });
  final String id,
      amountMinor,
      currency,
      timezone,
      receivedLabel,
      method,
      note,
      appliedMinor;
  final int received, offsetSeconds, recorded;
  bool get applied => appliedMinor != '0';
  factory JobCreditEntry.decode(Map<Object?, Object?> value) => JobCreditEntry(
    id: value['id'] as String,
    amountMinor: value['amountMinor'] as String,
    currency: value['currency'] as String,
    received: value['received'] as int,
    timezone: value['timezone'] as String,
    offsetSeconds: value['offsetSeconds'] as int,
    receivedLabel: value['receivedLabel'] as String,
    method: value['method'] as String,
    note: value['note'] as String,
    recorded: value['recorded'] as int,
    appliedMinor: value['appliedMinor'] as String,
  );
}

class JobCredits {
  JobCredits({
    required this.version,
    required this.jobId,
    required this.jobName,
    required this.currency,
    required this.digits,
    required this.timezone,
    required this.now,
    required this.localNow,
    required this.nowOffsetSeconds,
    required this.nowLabel,
    required this.availableMinor,
    required this.appliedMinor,
    required List<JobCreditEntry> entries,
  }) : entries = List.unmodifiable(entries);
  final int version, digits, now, nowOffsetSeconds;
  final String jobId,
      jobName,
      currency,
      timezone,
      localNow,
      nowLabel,
      availableMinor,
      appliedMinor;
  final List<JobCreditEntry> entries;
  factory JobCredits.decode(Map<Object?, Object?> value) => JobCredits(
    version: value['version'] as int,
    jobId: value['jobId'] as String,
    jobName: value['jobName'] as String,
    currency: value['currency'] as String,
    digits: value['digits'] as int,
    timezone: value['timezone'] as String,
    now: value['now'] as int,
    localNow: value['localNow'] as String,
    nowOffsetSeconds: value['nowOffsetSeconds'] as int,
    nowLabel: value['nowLabel'] as String,
    availableMinor: value['availableMinor'] as String,
    appliedMinor: value['appliedMinor'] as String,
    entries: (value['entries'] as List)
        .map((row) => JobCreditEntry.decode(row as Map<Object?, Object?>))
        .toList(),
  );
}

class JobCreditDraft {
  const JobCreditDraft({
    required this.creditId,
    required this.jobId,
    required this.amountMinor,
    required this.received,
    required this.timezone,
    required this.method,
    required this.note,
  });
  final String creditId, jobId, amountMinor, timezone, method, note;
  final int received;
  Map<String, Object?> encode() => {
    'creditId': creditId,
    'jobId': jobId,
    'amountMinor': amountMinor,
    'received': received,
    'timezone': timezone,
    'method': method,
    'note': note,
  };
}

class JobCreditApi {
  const JobCreditApi();
  static const _channel = MethodChannel('clockrove/business/v1');
  static const _documents = MethodChannel('clockrove/documents/v1');
  Future<InvoicePage> receiptPreview(
    String jobId,
    String creditId,
    int page, {
    required String languageTag,
  }) async {
    final value = (await _documents.invokeMapMethod<Object?, Object?>(
      'creditReceiptPreview',
      {
        'jobId': jobId,
        'creditId': creditId,
        'page': page,
        'languageTag': languageTag,
      },
    ))!;
    return InvoicePage(
      value['page'] as int,
      value['pages'] as int,
      value['png'] as Uint8List,
      notice: value['notice'] as String?,
    );
  }

  Future<void> emailReceipt(
    String jobId,
    String creditId, {
    required String languageTag,
  }) => _documents.invokeMethod<void>('emailCreditReceipt', {
    'jobId': jobId,
    'creditId': creditId,
    'languageTag': languageTag,
  });
  Future<void> shareReceipt(
    String jobId,
    String creditId, {
    required String languageTag,
  }) => _documents.invokeMethod<void>('shareCreditReceipt', {
    'jobId': jobId,
    'creditId': creditId,
    'languageTag': languageTag,
  });
  Future<bool> saveReceipt(
    String jobId,
    String creditId, {
    required String languageTag,
  }) async =>
      await _documents.invokeMethod<bool>('saveCreditReceipt', {
        'jobId': jobId,
        'creditId': creditId,
        'languageTag': languageTag,
      }) ??
      false;
  Future<JobCredits> read(String jobId) async => JobCredits.decode(
    (await _channel.invokeMapMethod<Object?, Object?>('jobCredits', {
      'jobId': jobId,
    }))!,
  );
  Future<TimerOutcome> record(
    String commandId,
    int version,
    JobCreditDraft draft,
  ) => _change('recordJobCredit', commandId, version, draft.encode());
  Future<TimerOutcome> update(
    String commandId,
    int version,
    String originalCreditId,
    JobCreditDraft replacement,
  ) => _change('updateJobCredit', commandId, version, {
    'originalCreditId': originalCreditId,
    ...replacement.encode(),
  });
  Future<TimerOutcome> remove(String commandId, int version, String creditId) =>
      _change('removeJobCredit', commandId, version, {'creditId': creditId});

  Future<TimerOutcome> _change(
    String method,
    String commandId,
    int version,
    Map<String, Object?> value,
  ) async {
    final result = (await _channel.invokeMapMethod<Object?, Object?>(method, {
      'id': commandId,
      'version': version,
      'value': value,
    }))!;
    return TimerOutcome(
      result['version'] as int,
      result['conflict'] as String?,
    );
  }
}

final jobCreditApiProvider = Provider<JobCreditApi>(
  (ref) => const JobCreditApi(),
);
final jobCreditsProvider = FutureProvider.family<JobCredits, String>((
  ref,
  jobId,
) {
  ref.watch(timerVersionsProvider);
  return ref.watch(jobCreditApiProvider).read(jobId);
});
