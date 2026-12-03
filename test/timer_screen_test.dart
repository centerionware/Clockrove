import 'dart:io';
import 'dart:ui' as ui;

import 'package:clockrove/l10n/app_localizations.dart';
import 'package:clockrove/maps/map_provider_settings.dart';
import 'package:clockrove/maps/work_location_map.dart';
import 'package:clockrove/navigation/workspace_tabs.dart';
import 'package:flutter_map/flutter_map.dart';

import 'support/map_preview.dart';
import 'support/automation_fixture.dart';

import 'package:clockrove/automation/automation_api.dart';

import 'package:clockrove/app_theme.dart';
import 'package:clockrove/tracking/timer_api.dart';
import 'package:clockrove/tracking/timer_providers.dart';
import 'package:clockrove/tracking/timer_screen.dart';
import 'package:clockrove/tracking/tracking_api.dart';
import 'package:material_ui/material_ui.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

class ScreenApi extends TimerApi {
  int version = 1;
  final jobs = [const JobSummary('job-a', 'Synthetic first')];
  RunningSession? running;
  final intents = <TimerAction>[];

  @override
  Stream<int> get committedVersions => const Stream<int>.empty();

  @override
  Future<TimerSnapshot> snapshot() async =>
      TimerSnapshot(version, List.unmodifiable(jobs), running);

  @override
  Future<TimerOutcome> createJob({
    required String id,
    required int version,
    required String jobId,
    required String name,
    String? customerId,
  }) async {
    if (version != this.version) {
      return TimerOutcome(this.version, 'STALE_STATE');
    }
    jobs.add(JobSummary(jobId, name));
    this.version++;
    return TimerOutcome(this.version, null);
  }

  @override
  Future<TimerOutcome> execute({
    required String id,
    required int version,
    required TimerAction action,
    String? jobId,
  }) async {
    if (version != this.version) {
      return TimerOutcome(this.version, 'STALE_STATE');
    }
    intents.add(action);
    running = action == TimerAction.stop
        ? null
        : RunningSession(
            'synthetic-session',
            jobId!,
            jobs.singleWhere((job) => job.id == jobId).name,
            DateTime.utc(2026, 11, 1),
          );
    this.version++;
    return TimerOutcome(this.version, null);
  }
}

class DeniedTrackingApi extends TrackingApi {
  int enableCalls = 0;
  @override
  Stream<String> get health => const Stream<String>.empty();
  @override
  Future<TrackingStatus> status() async =>
      const TrackingStatus('denied', 'STOPPED', true, false);
  @override
  Future<TrackingStatus> enable() async {
    enableCalls++;
    return status();
  }
}

class PreviewTrackingApi extends TrackingApi {
  @override
  Stream<String> get health => const Stream<String>.empty();
  @override
  Future<TrackingStatus> status() async => TrackingStatus(
    'approximate',
    'REQUESTING',
    true,
    true,
    lastObservationUtc: DateTime.now().toUtc().subtract(
      const Duration(minutes: 6),
    ),
    lastAccuracyMeters: 80,
    lastLatitude: 51.5,
    lastLongitude: -0.1,
  );
}

void main() {
  testWidgets('manual journey keeps New job last', (tester) async {
    final api = ScreenApi();
    final tracking = DeniedTrackingApi();
    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          timerApiProvider.overrideWithValue(api),
          automationApiProvider.overrideWithValue(FixtureAutomationApi()),
          trackingApiProvider.overrideWithValue(tracking),
        ],
        child: MaterialApp(
          debugShowCheckedModeBanner: false,
          theme: ClockroveTheme.light(),
          home: const TimerScreen(),
        ),
      ),
    );
    await tester.pumpAndSettle();
    expect(find.text(AppMessage.idle.english), findsOneWidget);
    final clockIn = find.widgetWithText(
      FilledButton,
      AppMessage.clockIn.english,
    );
    await tester.scrollUntilVisible(clockIn, 200);
    await tester.pumpAndSettle();
    await tester.tap(clockIn);
    await tester.pumpAndSettle();
    expect(
      find.widgetWithText(FilledButton, AppMessage.clockOut.english),
      findsOneWidget,
    );
    await tester.scrollUntilVisible(
      find.text(AppMessage.enableLocation.english),
      200,
    );
    await tester.pumpAndSettle();
    await tester.tap(find.text(AppMessage.enableLocation.english));
    await tester.pumpAndSettle();
    expect(tracking.enableCalls, 0);
    expect(find.text(AppMessage.locationPurpose.english), findsOneWidget);
    await tester.tap(find.text(AppMessage.cancel.english));
    await tester.pumpAndSettle();
    expect(tracking.enableCalls, 0);
    await tester.tap(find.text(AppMessage.enableLocation.english));
    await tester.pumpAndSettle();
    await tester.tap(find.text(AppMessage.continueLabel.english));
    await tester.pumpAndSettle();
    expect(tracking.enableCalls, 1);
    await tester.scrollUntilVisible(
      find.widgetWithText(FilledButton, AppMessage.clockOut.english),
      -200,
    );
    await tester.pumpAndSettle();
    expect(
      tester
          .widget<FilledButton>(
            find.widgetWithText(FilledButton, AppMessage.clockOut.english),
          )
          .onPressed,
      isNotNull,
    );
    await tester.scrollUntilVisible(find.text(AppMessage.newJob.english), 200);
    await tester.pumpAndSettle();
    await tester.tap(find.text(AppMessage.newJob.english));
    await tester.pumpAndSettle();
    await tester.enterText(find.byType(TextField), 'Synthetic second');
    await tester.tap(find.text(AppMessage.create.english));
    await tester.pumpAndSettle();
    final tiles = tester.widgetList<ListTile>(find.byType(ListTile)).toList();
    expect((tiles.last.title! as Text).data, AppMessage.newJob.english);
    final second = find.widgetWithText(ListTile, 'Synthetic second');
    await tester.ensureVisible(second);
    await tester.tap(
      find.descendant(of: second, matching: find.byType(TextButton)),
    );
    await tester.pumpAndSettle();
    final dialog = find.byType(AlertDialog);
    expect(
      find.descendant(of: dialog, matching: find.text('Synthetic first')),
      findsOneWidget,
    );
    expect(
      find.descendant(of: dialog, matching: find.text('Synthetic second')),
      findsOneWidget,
    );
    await tester.tap(
      find.widgetWithText(FilledButton, AppMessage.switchJob.english),
    );
    await tester.pumpAndSettle();
    expect(api.running!.jobId, api.jobs.last.id);
    await tester.scrollUntilVisible(
      find.widgetWithText(FilledButton, AppMessage.clockOut.english),
      -200,
    );
    await tester.pumpAndSettle();
    await tester.tap(
      find.widgetWithText(FilledButton, AppMessage.clockOut.english),
    );
    await tester.pumpAndSettle();
    expect(find.text(AppMessage.idle.english), findsOneWidget);
    expect(api.intents, [
      TimerAction.start,
      TimerAction.switchJob,
      TimerAction.stop,
    ]);
  });
  testWidgets('map outage preserves the running timer and manual clock-out', (
    tester,
  ) async {
    final api = ScreenApi();
    api.running = RunningSession(
      'map-outage-session',
      'job-a',
      'Synthetic first',
      DateTime.now().toUtc().subtract(const Duration(minutes: 20)),
    );
    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          timerApiProvider.overrideWithValue(api),
          automationApiProvider.overrideWithValue(FixtureAutomationApi()),
          trackingApiProvider.overrideWithValue(PreviewTrackingApi()),
          mapProviderSettingsApiProvider.overrideWithValue(
            const TestMapProviderSettingsApi(),
          ),
          workMapTilesProvider.overrideWithValue(
            (_, _) => SyntheticTiles(fail: true),
          ),
        ],
        child: MaterialApp(
          theme: ClockroveTheme.light(),
          home: const TimerScreen(),
        ),
      ),
    );
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.text(AppMessage.viewLocationMap.english),
      200,
    );
    await tester.pumpAndSettle();
    await tester.tap(find.text(AppMessage.viewLocationMap.english));
    await tester.pumpAndSettle();
    await tester.runAsync(
      () => precacheImage(
        MemoryImage(Uint8List(0)),
        tester.element(find.byType(FlutterMap)),
        onError: (_, _) {},
      ),
    );
    await tester.pumpAndSettle();
    expect(find.text(AppMessage.mapUnavailable.english), findsOneWidget);
    expect(api.running!.id, 'map-outage-session');
    expect(api.intents, isEmpty);
    await tester.pageBack();
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.widgetWithText(FilledButton, AppMessage.clockOut.english),
      -200,
    );
    await tester.pumpAndSettle();
    await tester.tap(
      find.widgetWithText(FilledButton, AppMessage.clockOut.english),
    );
    await tester.pumpAndSettle();
    expect(api.running, isNull);
    expect(api.intents, [TimerAction.stop]);
    await tester.pumpWidget(const SizedBox.shrink());
  });
  for (final dark in [false, true]) {
    testWidgets('render clean timer preview ${dark ? "dark" : "light"}', (
      tester,
    ) async {
      await tester.runAsync(() async {
        final sdk = Platform.environment['FLUTTER_ROOT'];
        if (sdk == null) {
          throw StateError('FLUTTER_ROOT must identify the pinned preview SDK');
        }
        final loader = FontLoader('Roboto');
        for (final font in [
          'Roboto-Regular.ttf',
          'Roboto-Medium.ttf',
          'Roboto-Bold.ttf',
        ]) {
          loader.addFont(
            File('$sdk/bin/cache/artifacts/material_fonts/$font')
                .readAsBytes()
                .then(ByteData.sublistView),
          );
        }
        await loader.load();
        final icons = FontLoader('MaterialIcons');
        icons.addFont(
          File(
            '$sdk/bin/cache/artifacts/material_fonts/MaterialIcons-Regular.otf',
          ).readAsBytes().then(ByteData.sublistView),
        );
        await icons.load();
      });
      tester.view.physicalSize = const Size(420, 920);
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.resetPhysicalSize);
      addTearDown(tester.view.resetDevicePixelRatio);
      final api = ScreenApi();
      api.jobs.clear();
      api.jobs.addAll(const [
        JobSummary('studio', 'Studio renovation'),
        JobSummary('north', 'Northside fit-out'),
        JobSummary('admin', 'Planning and admin'),
      ]);
      api.running = RunningSession(
        'preview',
        'studio',
        'Studio renovation',
        DateTime.now().toUtc().subtract(
          const Duration(hours: 1, minutes: 23, seconds: 45),
        ),
      );
      final boundary = GlobalKey();
      await tester.pumpWidget(
        RepaintBoundary(
          key: boundary,
          child: ProviderScope(
            overrides: [
              timerApiProvider.overrideWithValue(api),
              automationApiProvider.overrideWithValue(FixtureAutomationApi()),
              trackingApiProvider.overrideWithValue(PreviewTrackingApi()),
            ],
            child: MaterialApp(
              debugShowCheckedModeBanner: false,
              theme: dark ? ClockroveTheme.dark() : ClockroveTheme.light(),
              home: WorkspaceNavigationHost(child: const TimerScreen()),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();
      expect(tester.takeException(), isNull);
      await tester.runAsync(() async {
        final render =
            boundary.currentContext!.findRenderObject()!
                as RenderRepaintBoundary;
        final image = await render.toImage(pixelRatio: 2);
        final bytes = await image.toByteData(format: ui.ImageByteFormat.png);
        final directory = Directory('build/ui-preview')
          ..createSync(recursive: true);
        await File('${directory.path}/clockrove-${dark ? "dark" : "light"}.png')
            .writeAsBytes(bytes!.buffer.asUint8List());
        image.dispose();
      });
      await tester.scrollUntilVisible(
        find.text(AppMessage.locationTitle.english),
        200,
      );
      await tester.pumpAndSettle();
      await tester.ensureVisible(find.text(AppMessage.disableLocation.english));
      await tester.pumpAndSettle();
      expect(tester.takeException(), isNull);
      await tester.runAsync(() async {
        final render =
            boundary.currentContext!.findRenderObject()!
                as RenderRepaintBoundary;
        final image = await render.toImage(pixelRatio: 2);
        final bytes = await image.toByteData(format: ui.ImageByteFormat.png);
        await File(
          'build/ui-preview/clockrove-location-${dark ? "dark" : "light"}.png',
        ).writeAsBytes(bytes!.buffer.asUint8List());
        image.dispose();
      });
      await tester.pumpWidget(const SizedBox.shrink());
    });
  }

  testWidgets('large text keeps the jobs list usable without overflow', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(400, 900);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    final api = ScreenApi();
    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          timerApiProvider.overrideWithValue(api),
          automationApiProvider.overrideWithValue(FixtureAutomationApi()),
          trackingApiProvider.overrideWithValue(DeniedTrackingApi()),
        ],
        child: MaterialApp(
          debugShowCheckedModeBanner: false,
          theme: ClockroveTheme.light(),
          builder: (context, child) => MediaQuery(
            data: MediaQuery.of(context)
                .copyWith(textScaler: const TextScaler.linear(1.8)),
            child: child!,
          ),
          home: const TimerScreen(),
        ),
      ),
    );
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(find.text(AppMessage.newJob.english), 200);
    await tester.pumpAndSettle();
    expect(tester.takeException(), isNull);
    expect(find.text(AppMessage.newJob.english), findsOneWidget);
    await tester.pumpWidget(const SizedBox.shrink());
  });
}
