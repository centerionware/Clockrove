import 'package:clockrove/business/report_api.dart';
import 'package:clockrove/business/report_map.dart';
import 'package:clockrove/l10n/app_localizations.dart';
import 'package:clockrove/maps/map_provider_settings.dart';
import 'package:clockrove/maps/work_location_map.dart';
import 'package:flutter/material.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import 'support/localized_copy.dart' show englishCopy;
import 'support/map_preview.dart';

const _finalizedGreen = Color(0xff176b55);
const _provisionalYellow = Color(0xffca8a04);

ReportPoint _point(
  String id,
  String session,
  int measured,
  double latitude,
  double longitude,
) => ReportPoint(
  id,
  session,
  'job',
  'Synthetic job',
  measured,
  '2026-11-01T00:16:40.000Z',
  latitude,
  longitude,
  10,
);

Widget _map({
  Locale? locale,
  required List<ReportPoint> points,
  List<ReportPoint> provisionalPoints = const [],
}) => ProviderScope(
  overrides: [
    mapProviderSettingsApiProvider.overrideWithValue(
      const TestMapProviderSettingsApi(),
    ),
    workMapTilesProvider.overrideWithValue((_, _) => SyntheticTiles()),
  ],
  child: MaterialApp(
    locale: locale,
    supportedLocales: AppLocalizations.supportedLocales,
    localizationsDelegates: [
      if (locale != null) AppLocalizations.delegate,
      ...GlobalMaterialLocalizations.delegates,
    ],
    home: ReportMap(
      points: points,
      provisionalPoints: provisionalPoints,
      timezone: 'UTC',
    ),
  ),
);

void main() {
  for (final entry in appLanguages.entries) {
    testWidgets('report marker announces its action in ${entry.key}', (
      tester,
    ) async {
      final point = _point('done', 'session', 1000, 51.5, -0.1);
      final catalog = (await tester.runAsync(
        () => AppLocalizations.loadCatalog(entry.key),
      ))!;
      await tester.pumpWidget(_map(locale: entry.value.$1, points: [point]));
      await tester.pumpAndSettle();
      final label = catalog[AppMessage.reportMapPointAction.name]!
          .replaceAll('{job}', point.name)
          .replaceAll('{time}', point.label);
      final marker = find.byTooltip(label);
      expect(marker, findsOneWidget);
      expect(tester.getSemantics(marker).tooltip, label);
    });
  }

  testWidgets('opens with only running-session samples and marks them yellow', (
    tester,
  ) async {
    final live = _point('live', 'session-live', 1000, 51.5, -0.1);
    await tester.pumpWidget(_map(points: const [], provisionalPoints: [live]));
    await tester.pumpAndSettle();

    expect(find.text(englishCopy(AppMessage.reportMapNoSamples)), findsNothing);
    final selected = tester.widgetList<Icon>(find.byIcon(Icons.location_on));
    expect(selected, isNotEmpty);
    expect(selected.first.color, _provisionalYellow);
    expect(tester.takeException(), isNull);
  });

  testWidgets('keeps finalized samples green beside provisional samples', (
    tester,
  ) async {
    final finalized = _point('done', 'session-done', 1000, 51.5, -0.1);
    final live = _point('live', 'session-live', 2000, 51.5005, -0.1005);
    await tester.pumpWidget(
      _map(points: [finalized], provisionalPoints: [live]),
    );
    await tester.pumpAndSettle();

    expect(
      find.byWidgetPredicate((w) => w is Icon && w.color == _finalizedGreen),
      findsWidgets,
    );
    expect(
      find.byWidgetPredicate((w) => w is Icon && w.color == _provisionalYellow),
      findsOneWidget,
    );
    expect(tester.takeException(), isNull);
  });
}
