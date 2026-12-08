import 'package:clockrove/business/job_credit_api.dart';
import 'package:clockrove/business/job_credits_screen.dart';
import 'package:clockrove/tracking/timer_api.dart';
import 'package:clockrove/tracking/timer_providers.dart';
import 'package:material_ui/material_ui.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

class _CreditsApi extends JobCreditApi {
  _CreditsApi(this.data);
  JobCredits data;
  JobCreditDraft? saved;

  @override
  Future<JobCredits> read(String jobId) async => data;

  @override
  Future<TimerOutcome> record(
    String commandId,
    int version,
    JobCreditDraft draft,
  ) async {
    saved = draft;
    final entry = JobCreditEntry(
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
    );
    final available =
        BigInt.parse(data.availableMinor) - BigInt.parse(draft.amountMinor);
    data = JobCredits(
      version: version + 1,
      jobId: data.jobId,
      jobName: data.jobName,
      currency: data.currency,
      digits: data.digits,
      timezone: data.timezone,
      now: data.now,
      localNow: data.localNow,
      nowOffsetSeconds: data.nowOffsetSeconds,
      nowLabel: data.nowLabel,
      availableMinor: (available < BigInt.zero ? BigInt.zero : available)
          .toString(),
      appliedMinor: data.appliedMinor,
      entries: [entry, ...data.entries],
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
    final api = _CreditsApi(
      _credits(
        entries: const [
          JobCreditEntry(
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
          ),
        ],
      ),
    );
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
}
