import 'package:clockrove/business/billing_mode.dart';
import 'package:clockrove/business/business_api.dart';
import 'package:clockrove/business/report_api.dart';
import 'package:clockrove/business/settings_api.dart';
import 'package:clockrove/tracking/history_api.dart';
import 'package:clockrove/tracking/timer_api.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:integration_test/integration_test.dart';

JobPreferences _withMode(JobPreferences value, String mode) => JobPreferences(
  version: value.version,
  id: value.id,
  name: value.name,
  color: value.color,
  mode: mode,
  currency: value.currency,
  digits: value.digits,
  archived: value.archived,
  effectiveEmail: value.effectiveEmail,
  archivedMillis: value.archivedMillis,
  canDelete: value.canDelete,
  rate: value.rate,
  effectiveRate: value.effectiveRate,
  customerId: value.customerId,
  emailOverride: value.emailOverride,
  taxUnits: value.taxUnits,
  effectiveTaxUnits: value.effectiveTaxUnits,
  locationRecordingOverride: value.locationRecordingOverride,
  effectiveLocationRecording: value.effectiveLocationRecording,
  hourlyBillingMode: value.hourlyBillingMode,
  minimumBillableHours: value.minimumBillableHours,
  minimumTaskFeeMinor: value.minimumTaskFeeMinor,
  effectiveHourlyBillingMode: value.effectiveHourlyBillingMode,
  effectiveMinimumBillableHours: value.effectiveMinimumBillableHours,
  effectiveMinimumTaskFeeMinor: value.effectiveMinimumTaskFeeMinor,
);

String _date(DateTime value) =>
    '${value.year.toString().padLeft(4, '0')}-'
    '${value.month.toString().padLeft(2, '0')}-'
    '${value.day.toString().padLeft(2, '0')}';

void main() {
  IntegrationTestWidgetsFlutterBinding.ensureInitialized();

  testWidgets('combined billing saves defaults and invoices both bases', (
    tester,
  ) async {
    final settingsApi = const BusinessSettingsApi();
    final timerApi = const TimerApi();
    final businessApi = const BusinessApi();
    final historyApi = const HistoryApi();
    final reportApi = const ReportApi();
    final suffix = DateTime.now().microsecondsSinceEpoch;
    final jobId = 'combined-job-$suffix';
    final jobName = 'Synthetic combined renovation $suffix';

    // Normalize financial defaults and choose combined as the new-job default.
    final initial = await settingsApi.read();
    final seeded = await settingsApi.settings(
      'combined-seed-$suffix',
      initial.version,
      CompanySettings.decode({
        ...initial.settings.encode(),
        'fractionDigits': initial.settings.digits,
        'currency': 'USD',
        'defaultHourlyMinor': '10000',
        'defaultTaxUnits': 0,
        'defaultBillingMode': combinedBillingMode,
        'minimumBillableHours': '0',
        'minimumTaskFeeMinor': '0',
      }),
    );
    expect(seeded.committed, isTrue);
    final savedSettings = await settingsApi.read();
    expect(savedSettings.settings.defaultBillingMode, combinedBillingMode);
    expect(savedSettings.settings.defaultHourlyMinor, '10000');

    // A new job inherits the combined default.
    final beforeJob = await timerApi.snapshot();
    final created = await timerApi.createJob(
      id: 'combined-create-$suffix',
      version: beforeJob.version,
      jobId: jobId,
      name: jobName,
    );
    expect(created.committed, isTrue);
    expect((await settingsApi.job(jobId)).mode, combinedBillingMode);

    // The per-job override persists hourly, then combined again.
    final inherited = await settingsApi.job(jobId);
    final hourlySave = await settingsApi.saveJob(
      'combined-hourly-$suffix',
      _withMode(inherited, hourlyBillingMode),
    );
    expect(hourlySave.committed, isTrue);
    final hourly = await settingsApi.job(jobId);
    expect(hourly.mode, hourlyBillingMode);
    final combinedSave = await settingsApi.saveJob(
      'combined-job-$suffix',
      _withMode(hourly, combinedBillingMode),
    );
    expect(combinedSave.committed, isTrue);
    expect((await settingsApi.job(jobId)).mode, combinedBillingMode);

    // Seed one completed priced task and one finalized hour.
    final board = await businessApi.board(jobId);
    final done = board.columns.firstWhere((column) => column.completed);
    final task = await businessApi.saveCard(
      'combined-task-$suffix',
      board,
      TaskCard(
        id: 'combined-task-card-$suffix',
        columnId: done.id,
        title: 'Synthetic combined task',
        description: '',
        position: 0,
        billable: true,
        currency: 'USD',
        priceMinor: '1000',
      ),
    );
    expect(task.committed, isTrue);
    final beforeSession = await timerApi.snapshot();
    final end = DateTime.now().millisecondsSinceEpoch;
    final start = end - const Duration(hours: 1).inMilliseconds;
    final session = await historyApi.create(
      'combined-session-$suffix',
      beforeSession.version,
      HistoryDraft(
        sessionId: 'combined-work-$suffix',
        jobId: jobId,
        start: start,
        end: end,
        timezone: 'UTC',
        offsetSeconds: 0,
      ),
    );
    expect(session.committed, isTrue);

    // Native report and invoice compute the hourly plus task total.
    final context = await reportApi.context(jobIds: [jobId]);
    final selection = ReportSelection(
      _date(DateTime.now().subtract(const Duration(days: 2))),
      _date(DateTime.now()),
      context.timezone,
      [jobId],
    );
    final report = await reportApi.report(selection);
    final total = report.totals.single;
    expect(total.mode, combinedBillingMode);
    expect(total.duration, '3600000');
    expect(total.amount, '11000');
    final preview = await reportApi.invoiceBillingPreview(selection);
    expect(preview.problem, isNull);
    expect(preview.subtotal, '110.00');
    expect(
      preview.lines.map((line) => line.title),
      containsAll(['Finalized work', 'Synthetic combined task']),
    );
    final prepared = await reportApi.prepare(
      'combined-invoice-$suffix',
      report.version,
      'combined-invoice-$suffix',
      selection,
      languageTag: 'en',
    );
    expect(prepared.committed, isTrue);
    final invoices = await reportApi.invoices(jobId);
    expect(invoices.single.total, '110.00');

    debugPrint(
      'CLOCKROVE_COMBINED_BILLING settings=true job=true invoice=true',
    );
  });
}
