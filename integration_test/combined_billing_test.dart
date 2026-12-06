import 'package:clockrove/app_theme.dart';
import 'package:clockrove/business/billing_mode.dart';
import 'package:clockrove/business/business_api.dart';
import 'package:clockrove/business/job_settings_screen.dart';
import 'package:clockrove/business/report_api.dart';
import 'package:clockrove/business/settings_api.dart';
import 'package:clockrove/business/settings_screen.dart';
import 'package:clockrove/l10n/app_localizations.dart';
import 'package:clockrove/tracking/history_api.dart';
import 'package:clockrove/tracking/timer_api.dart';
import 'package:material_ui/material_ui.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:integration_test/integration_test.dart';

Future<void> _push(
  WidgetTester tester,
  Widget screen, {
  Locale locale = const Locale('en'),
}) async {
  await tester.pumpWidget(
    ProviderScope(
      child: MaterialApp(
        locale: locale,
        supportedLocales: AppLocalizations.supportedLocales,
        localizationsDelegates: const [
          AppLocalizations.delegate,
          ...GlobalMaterialLocalizations.delegates,
        ],
        debugShowCheckedModeBanner: false,
        theme: ClockroveTheme.light(),
        home: Builder(
          builder: (context) => Scaffold(
            body: TextButton(
              onPressed: () => Navigator.push(
                context,
                MaterialPageRoute<void>(builder: (_) => screen),
              ),
              child: const Text('Open'),
            ),
          ),
        ),
      ),
    ),
  );
  await tester.pumpAndSettle();
  await tester.tap(find.text('Open'));
  await tester.pumpAndSettle();
}

Future<void> _waitUntil(
  WidgetTester tester,
  Future<bool> Function() condition,
  String description,
) async {
  final deadline = DateTime.now().add(const Duration(seconds: 15));
  while (!await condition()) {
    if (DateTime.now().isAfter(deadline)) {
      fail('Timed out waiting for $description');
    }
    await tester.pump(const Duration(milliseconds: 100));
  }
}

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

    // Normalize financial defaults so earlier journeys cannot change the fixture.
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
        'minimumBillableHours': '0',
        'minimumTaskFeeMinor': '0',
      }),
    );
    expect(seeded.committed, isTrue);

    // Main Settings selects the new-job default and the hourly rate.
    await _push(tester, const SettingsScreen());
    await tester.tap(find.text('Business and invoices'));
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.text('Default billing mode'),
      300,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.tap(
      find
          .ancestor(
            of: find.text('Default billing mode'),
            matching: find.byType(DropdownButtonFormField<String>),
          )
          .first,
    );
    await tester.pumpAndSettle();
    await tester.tap(find.text('Hourly + per task').last);
    await tester.pumpAndSettle();
    final rate = find.widgetWithText(TextField, 'Default hourly rate (USD)');
    await tester.ensureVisible(rate);
    await tester.enterText(rate, '100.00');
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.text('Save settings'),
      300,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.tap(find.text('Save settings'));
    await tester.pumpAndSettle();
    await _waitUntil(
      tester,
      () async =>
          (await settingsApi.read()).settings.defaultBillingMode ==
          combinedBillingMode,
      'combined settings save',
    );
    final savedSettings = await settingsApi.read();
    expect(savedSettings.settings.defaultBillingMode, combinedBillingMode);
    expect(savedSettings.settings.defaultHourlyMinor, '10000');

    // Keep the financial fixture deterministic regardless of earlier journeys.
    final normalized = await settingsApi.settings(
      'combined-normalize-$suffix',
      savedSettings.version,
      CompanySettings.decode({
        ...savedSettings.settings.encode(),
        'defaultTaxUnits': 0,
        'minimumBillableHours': '0',
        'minimumTaskFeeMinor': '0',
      }),
    );
    expect(normalized.committed, isTrue);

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

    // The per-job screen overrides the inherited combined mode with hourly,
    // then changes it back to combined, proving both selections persist.
    await tester.pumpWidget(const SizedBox.shrink());
    await _push(tester, JobSettingsScreen(jobId: jobId));
    await tester.scrollUntilVisible(
      find.text('Hourly'),
      300,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.tap(find.text('Hourly'));
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.text('Save job settings'),
      300,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.tap(find.text('Save job settings'));
    await tester.pumpAndSettle();
    await _waitUntil(
      tester,
      () async => (await settingsApi.job(jobId)).mode == hourlyBillingMode,
      'hourly job override',
    );

    await tester.pumpWidget(const SizedBox.shrink());
    await _push(tester, JobSettingsScreen(jobId: jobId));
    await tester.scrollUntilVisible(
      find.text('Hourly + per task'),
      300,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.tap(find.text('Hourly + per task'));
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.text('Save job settings'),
      300,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.tap(find.text('Save job settings'));
    await tester.pumpAndSettle();
    await _waitUntil(
      tester,
      () async => (await settingsApi.job(jobId)).mode == combinedBillingMode,
      'combined job override',
    );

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
