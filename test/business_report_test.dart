import 'dart:async';

import 'package:clockrove/app_theme.dart';
import 'package:clockrove/business/archive_screen.dart';
import 'package:clockrove/business/invoice_screen.dart';
import 'package:clockrove/business/lifecycle_api.dart';
import 'package:clockrove/business/report_api.dart';
import 'package:clockrove/business/report_map.dart';
import 'package:clockrove/business/report_screen.dart';
import 'package:clockrove/maps/map_provider_settings.dart';
import 'package:clockrove/maps/work_location_map.dart';
import 'package:clockrove/tracking/timer_api.dart';
import 'package:clockrove/tracking/timer_providers.dart';
import 'package:material_ui/material_ui.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:intl/intl.dart';

import 'support/localized_copy.dart';
import 'support/map_preview.dart';

class _Versions extends TimerApi {
  final versions = StreamController<int>.broadcast();
  @override
  Stream<int> get committedVersions => versions.stream;
}

class _Reports extends ReportApi {
  _Reports(this.versions);
  final _Versions versions;
  final attempts = <(String, int, String)>[];
  int version = 1;
  ReportSelection? exported;
  List<String>? requestedJobs;
  @override
  Future<InvoiceBillingPreview> invoiceBillingPreview(
    ReportSelection selection,
  ) async => InvoiceBillingPreview(
    version: version,
    jobId: 'job',
    jobName: 'Synthetic renovation',
    currency: 'USD',
    taxUnits: 75000,
    subtotal: attempts.isEmpty ? '123.45' : '0.00',
    tax: attempts.isEmpty ? '9.26' : '0.00',
    total: attempts.isEmpty ? '132.71' : '0.00',
    problem: attempts.isEmpty ? null : 'NO_BILLABLE_ITEMS',
    lines: attempts.isEmpty
        ? const [
            InvoiceBillingLine('Install tiles', 'Completed work', '123.45'),
          ]
        : const [],
    excluded: attempts.isEmpty
        ? const []
        : [
            InvoiceCoverageLink(
              attempts.first.$3,
              'INV-1000',
              title: 'Install tiles',
              detail: 'Previously invoiced task',
            ),
          ],
  );
  @override
  Future<ReportContext> context({List<String>? jobIds}) async {
    requestedJobs = jobIds;
    return const ReportContext(
      'UTC',
      [ReportJob('job', 'Synthetic renovation', false)],
      [],
      '2026-09-01',
    );
  }

  @override
  Future<WorkReport> report(ReportSelection s) async => WorkReport(
    version,
    '',
    '',
    [
      const ReportTotal(
        'job',
        'Synthetic renovation',
        'TASK',
        'USD',
        2,
        '3600000',
        null,
        '12345',
        0,
      ),
    ],
    const [],
    [
      const ReportTask(
        'task',
        'job',
        'Install tiles',
        '2026-11-01T12:00:00.000Z',
        'USD',
        '12345',
      ),
    ],
    const [],
    const [],
  );
  @override
  Future<TimerOutcome> prepare(
    String id,
    int expected,
    String invoiceId,
    ReportSelection s, {
    required String languageTag,
  }) async {
    attempts.add((id, expected, invoiceId));
    if (attempts.length == 1) {
      version = 2;
      versions.versions.add(2);
      throw StateError('Synthetic response loss after native commit');
    }
    return const TimerOutcome(2, null);
  }

  @override
  Future<InvoicePage> preview(
    String id,
    int page, {
    required String languageTag,
  }) async =>
      throw StateError('Synthetic unavailable preview; no mocked PDF success');
  @override
  Future<bool> saveCsv(ReportSelection s, int version, bool gps) async {
    exported = s;
    return true;
  }
}

class _LiveReports extends _Reports {
  _LiveReports(super.versions);
  @override
  Future<WorkReport> report(ReportSelection s) async => WorkReport(
    1,
    '',
    '',
    const [],
    const [],
    const [],
    const [],
    const [],
    provisionalPoints: const [
      ReportPoint(
        'live',
        'session',
        'job',
        'Synthetic renovation',
        1000,
        '2026-11-01T00:16:40.000Z',
        1,
        2,
        9,
      ),
    ],
  );
}

class _UnavailableReports extends _Reports {
  _UnavailableReports(super.versions);
  @override
  Future<WorkReport> report(ReportSelection s) async =>
      throw StateError('Synthetic report unavailable');
}

class _Archive extends LifecycleApi {
  @override
  Future<ArchiveData> archived() async => const ArchiveData(1, [
    ArchivedJob('waiting', 'Synthetic recent archive', 10000, false),
    ArchivedJob('eligible', 'Synthetic older archive', 10000, true),
  ]);
}

void main() {
  testWidgets('failed report keeps date and job selection controls available', (
    tester,
  ) async {
    final versions = _Versions();
    addTearDown(versions.versions.close);
    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          reportApiProvider.overrideWithValue(_UnavailableReports(versions)),
          timerApiProvider.overrideWithValue(versions),
        ],
        child: const MaterialApp(home: ReportScreen(jobId: 'job')),
      ),
    );
    await tester.pumpAndSettle();
    expect(find.text('Choose jobs'), findsOneWidget);
    await tester.tap(find.text('Change dates'));
    await tester.pumpAndSettle();
    expect(find.byType(DateRangePickerDialog), findsOneWidget);
    expect(tester.takeException(), isNull);
  });

  test(
    'display preserves fractional elapsed seconds and selection equality',
    () {
      final fractional = reportDurationParts('600');
      expect(fractional.arguments, {
        'hours': '0',
        'minutes': '0',
        'seconds': '0.6',
      });
      expect(fractional.hasSeconds, isTrue);
      final wholeHour = reportDurationParts('3600000');
      expect(wholeHour.arguments, {
        'hours': '1',
        'minutes': '0',
        'seconds': '0',
      });
      expect(wholeHour.hasSeconds, isFalse);
      expect(
        ReportSelection('2026-11-01', '2026-11-02', 'UTC', ['job']),
        ReportSelection('2026-11-01', '2026-11-02', 'UTC', ['job']),
      );
    },
  );
  test(
    'traces do not bridge session boundaries, long gaps or the antimeridian',
    () {
      ReportPoint point(
        String id,
        String session,
        int time,
        double longitude,
      ) => ReportPoint(
        id,
        session,
        'job',
        'Synthetic',
        time,
        '',
        1,
        longitude,
        10,
      );
      final segments = reportSegments([
        point('a', 'one', 0, 1),
        point('b', 'one', 600000, 2),
        point('c', 'one', 3000000, 3),
        point('d', 'two', 5000, 4),
        point('e', 'two', 10000, 5),
      ]);
      expect(segments.map((s) => s.map((p) => p.id).toList()).toList(), [
        ['a', 'b'],
        ['d', 'e'],
      ]);
      expect(
        reportSegments([
          point('a', 'one', 0, 179),
          point('b', 'one', 600000, -179),
        ]),
        isEmpty,
      );
    },
  );
  testWidgets(
    'invoice response loss survives native refresh and retries original ID, version and invoice',
    (tester) async {
      final versions = _Versions();
      addTearDown(versions.versions.close);
      final api = _Reports(versions);
      await tester.pumpWidget(
        ProviderScope(
          overrides: [
            reportApiProvider.overrideWithValue(api),
            timerApiProvider.overrideWithValue(versions),
          ],
          child: MaterialApp(
            theme: ClockroveTheme.light(),
            home: const ReportScreen(jobId: 'job'),
          ),
        ),
      );
      await tester.pumpAndSettle();
      expect(
        find.text(
          NumberFormat.currency(
            locale: 'en',
            symbol: 'USD',
            decimalDigits: 2,
          ).format(123.45),
        ),
        findsWidgets,
      );
      await tester.scrollUntilVisible(
        find.text(englishCopy(AppMessage.reportExportPdf)),
        200,
        scrollable: find.byType(Scrollable).first,
      );
      await tester.tap(find.text(englishCopy(AppMessage.reportExportPdf)));
      await tester.pumpAndSettle();
      expect(find.text('Review invoice'), findsOneWidget);
      expect(find.text('USD 132.71'), findsOneWidget);
      expect(api.attempts, isEmpty);
      await tester.scrollUntilVisible(
        find.text('Create invoice'),
        150,
        scrollable: find.byType(Scrollable).last,
      );
      await tester.tap(find.text('Create invoice'));
      await tester.pumpAndSettle();
      expect(find.text('Retry same operation'), findsOneWidget);
      expect(api.attempts.length, 1);
      await tester.tap(find.text('Retry same operation'));
      await tester.pumpAndSettle();
      expect(api.attempts.length, 2);
      expect(api.attempts[0], api.attempts[1]);
      expect(find.byType(InvoiceScreen), findsOneWidget);
      expect(find.text('Retry PDF preview'), findsOneWidget);
      expect(tester.takeException(), isNull);
    },
  );
  test('displayPoints keeps live samples out of the finalized point list', () {
    const live = ReportPoint(
      'live',
      'session',
      'job',
      'Synthetic renovation',
      1000,
      '2026-11-01T00:16:40.000Z',
      1,
      2,
      9,
    );
    const report = WorkReport(
      1,
      '',
      '',
      [],
      [],
      [],
      [],
      [],
      provisionalPoints: [live],
    );
    expect(report.points, isEmpty);
    expect(report.displayPoints, [live]);
  });

  testWidgets('running session samples are viewable before clock-out', (
    tester,
  ) async {
    final versions = _Versions();
    addTearDown(versions.versions.close);
    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          reportApiProvider.overrideWithValue(_LiveReports(versions)),
          timerApiProvider.overrideWithValue(versions),
          mapProviderSettingsApiProvider.overrideWithValue(
            const TestMapProviderSettingsApi(),
          ),
          workMapTilesProvider.overrideWithValue((_, _) => SyntheticTiles()),
        ],
        child: const MaterialApp(home: ReportScreen(jobId: 'job')),
      ),
    );
    await tester.pumpAndSettle();
    final label = englishCopy(AppMessage.reportMapSamplesOne, {'count': '1'});
    await tester.scrollUntilVisible(
      find.text(label),
      200,
      scrollable: find.byType(Scrollable).first,
    );
    expect(find.text(label), findsOneWidget);
    await tester.tap(find.text(label));
    await tester.pumpAndSettle();
    final map = tester.widget<ReportMap>(find.byType(ReportMap));
    expect(map.points, isEmpty);
    expect(map.provisionalPoints.map((p) => p.id), ['live']);
    expect(tester.takeException(), isNull);
  });

  testWidgets('CSV exports use exactly the displayed report selection', (
    tester,
  ) async {
    final versions = _Versions();
    addTearDown(versions.versions.close);
    final api = _Reports(versions);
    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          reportApiProvider.overrideWithValue(api),
          timerApiProvider.overrideWithValue(versions),
        ],
        child: const MaterialApp(home: ReportScreen(jobId: 'job')),
      ),
    );
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.text(englishCopy(AppMessage.exportTimesheet)),
      200,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.tap(find.text(englishCopy(AppMessage.exportTimesheet)));
    await tester.pumpAndSettle();
    await tester.tap(find.text(englishCopy(AppMessage.reportExportCsv)));
    await tester.pumpAndSettle();
    expect(api.exported!.jobs, ['job']);
    expect(api.exported!.timezone, 'UTC');
    expect(api.exported!.firstDate, '2026-09-01');
    expect(api.requestedJobs, ['job']);
    expect(find.text('CSV saved.'), findsOneWidget);
  });
  testWidgets(
    'archive exposes destructive deletion only for native eligible jobs',
    (tester) async {
      final versions = _Versions();
      addTearDown(versions.versions.close);
      await tester.pumpWidget(
        ProviderScope(
          overrides: [
            lifecycleApiProvider.overrideWithValue(_Archive()),
            timerApiProvider.overrideWithValue(versions),
          ],
          child: MaterialApp(
            theme: ClockroveTheme.light(),
            home: const ArchiveScreen(),
          ),
        ),
      );
      await tester.pumpAndSettle();
      expect(find.text('Permanently delete job'), findsOneWidget);
      await tester.scrollUntilVisible(
        find.text('Permanently delete job'),
        200,
        scrollable: find.byType(Scrollable).first,
      );
      await tester.tap(find.text('Permanently delete job'));
      await tester.pumpAndSettle();
      expect(find.textContaining('This cannot be undone.'), findsOneWidget);
      expect(find.text('Delete permanently'), findsOneWidget);
      expect(
        find.textContaining(englishCopy(AppMessage.deleteJobWarning)),
        findsOneWidget,
      );
    },
  );
}
