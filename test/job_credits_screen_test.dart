import 'dart:convert';
import 'dart:typed_data';

import 'package:clockrove/business/job_credit_api.dart';
import 'package:clockrove/business/job_credits_screen.dart';
import 'package:clockrove/business/report_api.dart';
import 'package:clockrove/tracking/timer_api.dart';
import 'package:clockrove/tracking/timer_providers.dart';
import 'package:material_ui/material_ui.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

class _CreditsApi extends JobCreditApi {
  _CreditsApi(this.data);
  JobCredits data;
  JobCreditDraft? saved;
  String? updatedFrom;
  JobCreditDraft? updated;
  String? removed;

  JobCreditEntry _entry(JobCreditDraft draft, {String appliedMinor = '0'}) =>
      JobCreditEntry(
        id: draft.creditId,
        amountMinor: draft.amountMinor,
        currency: 'USD',
        received: draft.received,
        timezone: draft.timezone,
        offsetSeconds: 0,
        receivedLabel: '2026-11-01 12:00:00.000 · UTC',
        method: draft.method,
        note: draft.note,
        recorded: data.now,
        appliedMinor: appliedMinor,
      );

  JobCredits _copy({
    required List<JobCreditEntry> entries,
    required String availableMinor,
  }) => JobCredits(
    version: data.version + 1,
    jobId: data.jobId,
    jobName: data.jobName,
    currency: data.currency,
    digits: data.digits,
    timezone: data.timezone,
    now: data.now,
    localNow: data.localNow,
    nowOffsetSeconds: data.nowOffsetSeconds,
    nowLabel: data.nowLabel,
    availableMinor: availableMinor,
    appliedMinor: data.appliedMinor,
    entries: entries,
  );

  @override
  Future<JobCredits> read(String jobId) async => data;

  String? emailed;

  @override
  Future<InvoicePage> receiptPreview(
    String jobId,
    String creditId,
    int page, {
    required String languageTag,
  }) async => InvoicePage(
    page,
    1,
    Uint8List.fromList(
      base64Decode(
        'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==',
      ),
    ),
  );

  @override
  Future<void> emailReceipt(
    String jobId,
    String creditId, {
    required String languageTag,
  }) async {
    emailed = creditId;
  }

  @override
  Future<void> shareReceipt(
    String jobId,
    String creditId, {
    required String languageTag,
  }) async {}

  @override
  Future<bool> saveReceipt(
    String jobId,
    String creditId, {
    required String languageTag,
  }) async => true;

  @override
  Future<TimerOutcome> record(
    String commandId,
    int version,
    JobCreditDraft draft,
  ) async {
    saved = draft;
    final entry = _entry(draft);
    final available =
        BigInt.parse(data.availableMinor) - BigInt.parse(draft.amountMinor);
    data = _copy(
      entries: [entry, ...data.entries],
      availableMinor: (available < BigInt.zero ? BigInt.zero : available)
          .toString(),
    );
    return TimerOutcome(version + 1, null);
  }

  @override
  Future<TimerOutcome> update(
    String commandId,
    int version,
    String originalCreditId,
    JobCreditDraft replacement,
  ) async {
    updatedFrom = originalCreditId;
    updated = replacement;
    final old = data.entries.firstWhere(
      (entry) => entry.id == originalCreditId,
    );
    final entry = _entry(replacement, appliedMinor: old.appliedMinor);
    final available =
        BigInt.parse(data.availableMinor) +
        BigInt.parse(replacement.amountMinor) -
        BigInt.parse(old.amountMinor);
    data = _copy(
      entries: [
        entry,
        ...data.entries.where((entry) => entry.id != originalCreditId),
      ],
      availableMinor: (available < BigInt.zero ? BigInt.zero : available)
          .toString(),
    );
    return TimerOutcome(version + 1, null);
  }

  @override
  Future<TimerOutcome> remove(
    String commandId,
    int version,
    String creditId,
  ) async {
    removed = creditId;
    final old = data.entries.firstWhere((entry) => entry.id == creditId);
    final available =
        BigInt.parse(data.availableMinor) - BigInt.parse(old.amountMinor);
    data = _copy(
      entries: [...data.entries.where((entry) => entry.id != creditId)],
      availableMinor: (available < BigInt.zero ? BigInt.zero : available)
          .toString(),
    );
    return TimerOutcome(version + 1, null);
  }
}

class _Timer extends TimerApi {
  @override
  Stream<int> get committedVersions => const Stream.empty();
}

JobCredits _credits({List<JobCreditEntry> entries = const []}) => JobCredits(
  version: 1,
  jobId: 'job-one',
  jobName: 'Kitchen remodel',
  currency: 'USD',
  digits: 2,
  timezone: 'UTC',
  now: 1793544000000,
  localNow: '2026-11-01T12:00:00.000',
  nowOffsetSeconds: 0,
  nowLabel: '2026-11-01 12:00:00.000 · UTC',
  availableMinor: '5000',
  appliedMinor: '0',
  entries: entries,
);

JobCreditEntry _prior({String appliedMinor = '0'}) => JobCreditEntry(
  id: 'prior',
  amountMinor: '1234',
  currency: 'USD',
  received: 1793544000000,
  timezone: 'UTC',
  offsetSeconds: 0,
  receivedLabel: '2026-11-01 12:00:00.000 · UTC',
  method: 'CHECK',
  note: 'Check #42',
  recorded: 1793544000000,
  appliedMinor: appliedMinor,
);

Future<void> _show(WidgetTester tester, _CreditsApi api) async {
  await tester.pumpWidget(
    ProviderScope(
      overrides: [
        jobCreditApiProvider.overrideWithValue(api),
        timerApiProvider.overrideWithValue(_Timer()),
      ],
      child: const MaterialApp(
        home: JobCreditsScreen(jobId: 'job-one', jobName: 'Kitchen remodel'),
      ),
    ),
  );
  await tester.pumpAndSettle();
}

void main() {
  testWidgets('lists credits and records a cash credit with notes', (
    tester,
  ) async {
    final api = _CreditsApi(_credits(entries: [_prior()]));
    await _show(tester, api);
    expect(find.text('USD 50.00'), findsOneWidget);
    expect(find.text('USD 12.34'), findsOneWidget);
    expect(find.textContaining('Check #42'), findsOneWidget);

    await tester.tap(find.text('Add credit'));
    await tester.pumpAndSettle();
    expect(find.text('Add job credit'), findsOneWidget);
    await tester.enterText(find.byType(TextFormField).first, '25.50');
    await tester.enterText(find.byType(TextFormField).last, 'Deposit received');
    await tester.tap(find.text('Record credit'));
    await tester.pumpAndSettle();

    expect(api.saved?.amountMinor, '2550');
    expect(api.saved?.method, 'CASH');
    expect(api.saved?.note, 'Deposit received');
    expect(api.saved?.jobId, 'job-one');
    expect(find.text('USD 24.50'), findsOneWidget);
    expect(find.text('USD 25.50'), findsOneWidget);
    expect(find.textContaining('Deposit received'), findsOneWidget);
  });

  testWidgets('opens a credit receipt and emails it', (tester) async {
    final api = _CreditsApi(_credits(entries: [_prior()]));
    await _show(tester, api);

    await tester.tap(find.text('USD 12.34'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('View credit receipt'));
    await tester.pumpAndSettle();
    expect(find.text('Credit receipt'), findsOneWidget);

    await tester.tap(find.text('Email credit receipt'));
    await tester.pumpAndSettle();
    expect(api.emailed, 'prior');
    expect(
      find.text('Email app opened with the credit receipt.'),
      findsOneWidget,
    );
  });

  testWidgets('rejects a zero credit before sending a command', (tester) async {
    final api = _CreditsApi(_credits());
    await _show(tester, api);
    await tester.tap(find.text('Add credit'));
    await tester.pumpAndSettle();
    await tester.enterText(find.byType(TextFormField).first, '0');
    await tester.tap(find.text('Record credit'));
    await tester.pumpAndSettle();
    expect(
      find.text('Enter a credit amount greater than zero.'),
      findsOneWidget,
    );
    expect(api.saved, isNull);
  });

  testWidgets('opens actions and edits a credit in place', (tester) async {
    final api = _CreditsApi(_credits(entries: [_prior()]));
    await _show(tester, api);

    await tester.tap(find.text('USD 12.34'));
    await tester.pumpAndSettle();
    expect(find.text('Edit credit'), findsOneWidget);
    expect(find.text('Delete credit'), findsOneWidget);

    await tester.tap(find.text('Edit credit'));
    await tester.pumpAndSettle();
    expect(find.text('Edit job credit'), findsOneWidget);
    expect(
      tester
          .widget<TextFormField>(find.byType(TextFormField).first)
          .controller!
          .text,
      '12.34',
    );
    expect(find.text('Save changes'), findsOneWidget);

    await tester.enterText(find.byType(TextFormField).first, '20.00');
    await tester.tap(find.text('Save changes'));
    await tester.pumpAndSettle();

    expect(api.updatedFrom, 'prior');
    expect(api.updated?.amountMinor, '2000');
    expect(api.updated?.method, 'CHECK');
    expect(api.updated?.note, 'Check #42');
    expect(find.text('USD 20.00'), findsOneWidget);
    expect(find.text('USD 57.66'), findsOneWidget);
    expect(find.textContaining('Check #42'), findsOneWidget);
  });

  testWidgets('deletes a credit after confirmation and updates the balance', (
    tester,
  ) async {
    final api = _CreditsApi(_credits(entries: [_prior()]));
    await _show(tester, api);

    await tester.tap(find.text('USD 12.34'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Delete credit'));
    await tester.pumpAndSettle();
    expect(find.text('Delete this credit?'), findsOneWidget);

    await tester.tap(find.widgetWithText(FilledButton, 'Delete credit'));
    await tester.pumpAndSettle();

    expect(api.removed, 'prior');
    expect(find.text('USD 12.34'), findsNothing);
    expect(find.text('USD 37.66'), findsOneWidget);
    expect(find.text('No credits recorded for this job yet.'), findsOneWidget);
  });

  testWidgets('locks an applied credit from editing and deletion', (
    tester,
  ) async {
    final api = _CreditsApi(_credits(entries: [_prior(appliedMinor: '1234')]));
    await _show(tester, api);
    expect(
      find.textContaining('Applied to an invoice: USD 12.34'),
      findsOneWidget,
    );

    await tester.tap(find.text('USD 12.34'));
    await tester.pumpAndSettle();
    expect(
      find.text(
        'This credit is applied to an invoice. Void that invoice before changing it.',
      ),
      findsOneWidget,
    );
    await tester.tap(find.text('Edit credit'));
    await tester.pumpAndSettle();
    expect(find.text('Edit job credit'), findsNothing);
    expect(api.updatedFrom, isNull);
  });
}
