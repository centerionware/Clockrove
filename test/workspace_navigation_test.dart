import 'dart:io';
import 'dart:ui' as ui show Tristate;

import 'package:clockrove/automation/automation_screen.dart';
import 'package:clockrove/automation/automation_api.dart';
import 'package:clockrove/business/archive_screen.dart';
import 'package:clockrove/business/business_api.dart';
import 'package:clockrove/business/business_financial_report_screen.dart';
import 'package:clockrove/business/invoice_history_screen.dart';
import 'package:clockrove/business/job_screen.dart';
import 'package:clockrove/business/job_settings_screen.dart';
import 'package:clockrove/business/quote_screens.dart';
import 'package:clockrove/business/quote_api.dart';
import 'package:clockrove/business/report_screen.dart';
import 'package:clockrove/business/settings_screen.dart';
import 'package:clockrove/business/work_creation_screen.dart';
import 'package:clockrove/help/help_screen.dart';
import 'package:clockrove/l10n/app_localizations.dart';
import 'package:clockrove/l10n/language_preference.dart';
import 'package:clockrove/main.dart';
import 'package:clockrove/navigation/destination_row.dart';
import 'package:clockrove/navigation/workspace_shell.dart';
import 'package:clockrove/navigation/workspace_tabs.dart';
import 'package:clockrove/tracking/history_screen.dart';
import 'package:clockrove/tracking/timer_api.dart';
import 'package:clockrove/tracking/tracking_api.dart';
import 'package:clockrove/tracking/timer_providers.dart';
import 'package:clockrove/tracking/timer_screen.dart';
import 'package:material_ui/material_ui.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:yaml/yaml.dart';

import 'support/map_preview.dart';
import 'support/automation_fixture.dart';

const _job = JobSummary('synthetic-studio', 'Studio renovation');

class _WorkspaceTimer extends TimerApi {
  @override
  Stream<int> get committedVersions => Stream.value(1);

  @override
  Future<TimerSnapshot> snapshot() async =>
      const TimerSnapshot(1, [_job], null);
}

typedef _Destination = (
  IconData icon,
  AppMessage label,
  Type screen,
  String? Function(Widget)? scope,
);

final _more = <_Destination>[
  (Icons.people_outline, AppMessage.customers, CustomersScreen, null),
  (
    Icons.receipt_long,
    AppMessage.invoices,
    InvoiceHistory,
    (screen) => (screen as InvoiceHistory).jobId,
  ),
  (
    Icons.assessment_outlined,
    AppMessage.taxFinances,
    BusinessFinancialReportScreen,
    (screen) => (screen as BusinessFinancialReportScreen).jobId,
  ),
  (Icons.archive_outlined, AppMessage.archivedJobs, ArchiveScreen, null),
  (Icons.settings_outlined, AppMessage.settings, SettingsScreen, null),
  (Icons.help_outline, AppMessage.help, HelpScreen, null),
];

final _jobRoutes = <_Destination>[
  (
    Icons.history,
    AppMessage.historyListTitle,
    HistoryScreen,
    (screen) => (screen as HistoryScreen).jobId,
  ),
  (
    Icons.view_kanban_outlined,
    AppMessage.boardTitle,
    JobBoardScreen,
    (screen) => (screen as JobBoardScreen).jobId,
  ),
  (
    Icons.bar_chart,
    AppMessage.workReport,
    ReportScreen,
    (screen) => (screen as ReportScreen).jobId,
  ),
  (
    Icons.description_outlined,
    AppMessage.quotes,
    QuotesScreen,
    (screen) => (screen as QuotesScreen).jobId,
  ),
  (
    Icons.receipt_long,
    AppMessage.invoices,
    InvoiceHistory,
    (screen) => (screen as InvoiceHistory).jobId,
  ),
  (
    Icons.location_on_outlined,
    AppMessage.automationTitle,
    AutomationScreen,
    (screen) => (screen as AutomationScreen).jobId,
  ),
  (
    Icons.settings_outlined,
    AppMessage.jobSettings,
    JobSettingsScreen,
    (screen) => (screen as JobSettingsScreen).jobId,
  ),
];

class _WorkspaceQuotes extends QuoteApi {
  @override
  Future<QuotePage> page({
    QuoteCursor? before,
    String? status,
    String? jobId,
  }) async => QuotePage({
    'version': 1,
    'today': '2026-12-02',
    'timezone': 'UTC',
    'entries': [],
  });
}

Widget _workspaceApp() => ProviderScope(
  retry: (_, _) => null,
  overrides: [
    quoteApiProvider.overrideWithValue(_WorkspaceQuotes()),
    timerApiProvider.overrideWithValue(_WorkspaceTimer()),
    automationApiProvider.overrideWithValue(FixtureAutomationApi()),
    trackingHealthProvider.overrideWith((ref) => const Stream<String>.empty()),
    boardProvider(_job.id).overrideWith(
      (ref) async =>
          JobBoard(1, _job.id, _job.name, 'USD', 2, false, const [], const []),
    ),
  ],
  child: const ClockroveApp(),
);

// A route can finish opening while its body still animates a loading indicator.
Future<void> _pumpNavigation(WidgetTester tester) async {
  await tester.pump();
  await tester.pump(const Duration(milliseconds: 500));
  await tester.pump();
}

Future<void> _waitForRoute(WidgetTester tester, Finder content) async {
  // Asset replies and UTF-8 decoding can complete outside the fake test
  // clock, with no animation keeping pumpAndSettle active during startup.
  for (
    var attempt = 0;
    attempt < 100 && content.evaluate().isEmpty;
    attempt++
  ) {
    await tester.runAsync(
      () => Future<void>.delayed(const Duration(milliseconds: 10)),
    );
    await tester.pump(const Duration(milliseconds: 10));
  }
  expect(content, findsOneWidget);
  await _pumpNavigation(tester);
}

void main() {
  final metadata = loadYaml(
    File('localizations/metadata/languages.yaml').readAsStringSync(),
  ) as YamlMap;
  test('the navigation matrix covers the registered language tags', () {
    expect(appLanguages.keys, unorderedEquals(metadata.keys));
  });

  for (final available in [true, false]) {
    testWidgets(
      'task widget intent opens ${available ? 'its scoped board' : 'recovery'}',
      (tester) async {
        final dispatcher = tester.binding.platformDispatcher;
        const name = 'Studio & workshop';
        dispatcher.defaultRouteNameTestValue = available
            ? Uri(
                path: '/widget-board',
                queryParameters: {'job': _job.id, 'name': name},
              ).toString()
            : '/widget-unavailable';
        dispatcher.localesTestValue = const [Locale('en')];
        addTearDown(dispatcher.clearAllTestValues);
        await tester.runAsync(() => AppLocalizations.loadCatalog('en'));
        await tester.pumpWidget(_workspaceApp());
        await _waitForRoute(
          tester,
          available
              ? find.byType(JobBoardScreen)
              : find.text(AppMessage.widgetSelectedJobUnavailable.english),
        );
        expect(find.byType(WorkspaceShell), findsNothing);
        if (available) {
          final board = tester.widget<JobBoardScreen>(
            find.byType(JobBoardScreen),
          );
          expect(board.jobId, _job.id);
          expect(board.jobName, name);
          final menu = find.byTooltip(AppMessage.navMenu.english);
          expect(
            find.descendant(of: menu, matching: find.byIcon(Icons.menu)),
            findsOneWidget,
          );
          await tester.tap(menu);
          await _pumpNavigation(tester);
          final reports = find.widgetWithText(
            DestinationRow,
            AppMessage.workReport.english,
          );
          await tester.ensureVisible(reports);
          await tester.tap(reports);
          await _pumpNavigation(tester);
          await _pumpNavigation(tester);
          expect(
            tester.widget<ReportScreen>(find.byType(ReportScreen)).jobId,
            _job.id,
          );
        } else {
          expect(find.byType(JobBoardScreen), findsNothing);
          expect(
            find.text(AppMessage.widgetSelectedJobUnavailable.english),
            findsOneWidget,
          );
        }
        expect(tester.takeException(), isNull);
      },
    );
  }

  for (final tag in metadata.keys.cast<String>()) {
    testWidgets('workspace and job routes stay reachable in $tag', (
      tester,
    ) async {
      final catalog = (await tester.runAsync(
        () => AppLocalizations.loadCatalog(tag),
      ))!;
      final locale = appLanguages[tag]!.$1;
      final rtl = const {'ar', 'fa', 'he', 'ur'}.contains(locale.languageCode);
      // Exercise a stored override when the phone is configured for English.
      final useOverride = tag == 'zh-Hant';
      if (useOverride) {
        await tester.runAsync(() => AppLocalizations.loadCatalog('en'));
      }
      final dispatcher = tester.binding.platformDispatcher;
      dispatcher.localesTestValue = [useOverride ? const Locale('en') : locale];
      dispatcher.textScaleFactorTestValue = 2;
      dispatcher.platformBrightnessTestValue = rtl || tag == 'zh-Hant'
          ? Brightness.dark
          : Brightness.light;
      tester.view.devicePixelRatio = 1;
      tester.view.physicalSize = const Size(360, 800);
      addTearDown(dispatcher.clearAllTestValues);
      addTearDown(tester.view.resetPhysicalSize);
      addTearDown(tester.view.resetDevicePixelRatio);

      final messenger =
          TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger;
      messenger.setMockMethodCallHandler(languageChannel, (call) async {
        expect(call.method, 'get');
        return useOverride ? tag : null;
      });
      addTearDown(
        () => messenger.setMockMethodCallHandler(languageChannel, null),
      );

      final capture = {'en', 'ar', 'de', 'zh-Hans', 'zh-Hant'}.contains(tag);
      if (capture) await tester.runAsync(loadMapPreviewFonts);
      final frame = GlobalKey();
      await tester.pumpWidget(
        RepaintBoundary(key: frame, child: _workspaceApp()),
      );
      final navigation = find.byType(WorkspaceNavigation);
      await _waitForRoute(
        tester,
        find.byElementPredicate(
          (element) =>
              element.widget is WorkspaceNavigation &&
              Localizations.localeOf(element) == locale,
        ),
      );
      expect(Localizations.localeOf(tester.element(navigation)), locale);

      String translation(AppMessage message) {
        expect(catalog, contains(message.name), reason: tag);
        return catalog[message.name]!;
      }

      Future<void> save(String surface) async {
        if (capture) {
          await tester.runAsync(
            () => saveMapPreview(frame, 'clockrove-navigation-$surface-$tag'),
          );
        }
      }

      Future<void> tapRow(IconData icon, AppMessage message) async {
        final label = translation(message);
        final row = find.widgetWithText(DestinationRow, label);
        expect(row, findsOneWidget);
        await tester.ensureVisible(row);
        await _pumpNavigation(tester);
        await expectLater(tester, meetsGuideline(labeledTapTargetGuideline));
        final leading = find.descendant(of: row, matching: find.byIcon(icon));
        final title = find.descendant(of: row, matching: find.text(label));
        expect(leading, findsOneWidget);
        expect(title, findsOneWidget);
        expect(
          tester.getSize(row).height,
          greaterThanOrEqualTo(48),
          reason: '$tag:${message.name}',
        );
        final rowBounds = tester.getRect(row);
        final labelBounds = tester.getRect(title);
        expect(rowBounds.contains(labelBounds.topLeft), isTrue);
        expect(labelBounds.right, lessThanOrEqualTo(rowBounds.right));
        expect(labelBounds.bottom, lessThanOrEqualTo(rowBounds.bottom));
        expect(
          tester.getCenter(leading).dx,
          rtl
              ? greaterThan(tester.getCenter(title).dx)
              : lessThan(tester.getCenter(title).dx),
          reason: '$tag:${message.name}',
        );
        expect(tester.getSemantics(row).label, label);
        await tester.tap(row);
        await _pumpNavigation(tester);
        expect(tester.takeException(), isNull);
      }

      Future<void> select(WorkspaceTab tab) async {
        await tapRow(Icons.menu, AppMessage.navMenu);
        if (tab == WorkspaceTab.time) await save('compact-menu');
        await tapRow(tab.icon, tab.label);
      }

      void checkTraversal(Iterable<_Destination> destinations) {
        final labels = destinations
            .map((destination) => translation(destination.$2))
            .toList();
        final spoken = tester.semantics
            .simulatedAccessibilityTraversal()
            .map((node) => node.label)
            .where(labels.contains);
        expect(spoken, orderedEquals(labels));
      }

      Future<void> tapBack() async {
        final button = find.byType(BackButton);
        final strings = MaterialLocalizations.of(tester.element(button));
        await tester.tap(find.byTooltip(strings.backButtonTooltip));
        await _pumpNavigation(tester);
      }

      Future<void> checkChooser(AppMessage entry, WorkKind initial) async {
        final entryText = find.text(translation(entry));
        await tester.ensureVisible(entryText);
        await _pumpNavigation(tester);
        await tester.tap(entryText);
        await _pumpNavigation(tester);
        Finder choice(WorkKind kind) => find.byKey(ValueKey(kind));
        bool selected(WorkKind kind) {
          final data = tester.getSemantics(choice(kind)).getSemanticsData();
          return data.flagsCollection.isSelected == ui.Tristate.isTrue;
        }

        expect(selected(initial), isTrue);
        expect(
          tester.getRect(choice(WorkKind.job)).bottom,
          lessThanOrEqualTo(tester.getRect(choice(WorkKind.quote)).top),
        );
        for (final kind in [
          initial == WorkKind.job ? WorkKind.quote : WorkKind.job,
          initial,
        ]) {
          final (message, icon) = kind == WorkKind.job
              ? (AppMessage.creationJob, Icons.work_outline)
              : (AppMessage.creationQuote, Icons.description_outlined);
          final label = translation(message);
          final segment = choice(kind);
          final text = find.descendant(of: segment, matching: find.text(label));
          expect(text, findsOneWidget);
          expect(
            find.descendant(of: segment, matching: find.byIcon(icon)),
            findsOneWidget,
          );
          expect(tester.getSemantics(segment).label, label);
          await tester.tap(text);
          await _pumpNavigation(tester);
          expect(selected(kind), isTrue);
          final other = kind == WorkKind.job ? WorkKind.quote : WorkKind.job;
          expect(selected(other), isFalse);
          expect(tester.takeException(), isNull);
        }
        await save('create-${initial.name}');
        await tapBack();
      }

      Future<void> openRoutes(
        Iterable<_Destination> routes, {
        String? expectedJob,
      }) async {
        for (final (icon, label, screen, scope) in routes) {
          await tapRow(icon, label);
          final destination = find.byType(screen);
          expect(destination, findsOneWidget);
          if (scope != null) {
            expect(scope(tester.widget(destination)), expectedJob);
          }
          await expectLater(tester, meetsGuideline(labeledTapTargetGuideline));
          final route = ModalRoute.of(tester.element(destination))!;
          route.navigator!.pop();
          await _pumpNavigation(tester);
          expect(tester.takeException(), isNull);
        }
      }

      await select(WorkspaceTab.time);
      expect(
        tester.widget<TimerScreen>(find.byType(TimerScreen)).jobsOnly,
        false,
      );
      await select(WorkspaceTab.quotes);
      expect(
        tester.widget<QuotesScreen>(find.byType(QuotesScreen)).jobId,
        isNull,
      );
      await checkChooser(AppMessage.quoteCreate, WorkKind.quote);
      await select(WorkspaceTab.reports);
      expect(
        tester.widget<ReportScreen>(find.byType(ReportScreen)).jobId,
        isNull,
      );
      await select(WorkspaceTab.more);
      await save('more');
      if (rtl) checkTraversal(_more);
      await openRoutes(_more);
      await select(WorkspaceTab.jobs);
      expect(
        tester.widget<TimerScreen>(find.byType(TimerScreen)).jobsOnly,
        true,
      );
      await checkChooser(AppMessage.newJob, WorkKind.job);
      await tester.tap(find.text(_job.name));
      await _pumpNavigation(tester);
      expect(tester.widget<JobScreen>(find.byType(JobScreen)).jobId, _job.id);
      await save('job');
      if (rtl) checkTraversal(_jobRoutes);
      await openRoutes(_jobRoutes, expectedJob: _job.id);
      await tapBack();
      expect(find.text(_job.name), findsOneWidget);
      expect(tester.takeException(), isNull);
    });
  }
}
