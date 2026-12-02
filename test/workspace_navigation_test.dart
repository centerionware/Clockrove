import 'package:clockrove/l10n/app_localizations.dart';
import 'package:clockrove/navigation/destination_row.dart';
import 'package:clockrove/navigation/workspace_shell.dart';
import 'package:flutter/material.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  for (final language in appLanguages.entries) {
    testWidgets(
      'compact navigation exposes every destination in ${language.key}',
      (tester) async {
        final catalog = (await tester.runAsync(
          () => AppLocalizations.loadCatalog(language.key),
        ))!;
        tester.view.devicePixelRatio = 1;
        tester.view.physicalSize = const Size(360, 800);
        addTearDown(tester.view.resetPhysicalSize);
        addTearDown(tester.view.resetDevicePixelRatio);
        WorkspaceTab? selected;
        await tester.pumpWidget(
          MaterialApp(
            locale: language.value.$1,
            supportedLocales: AppLocalizations.supportedLocales,
            localizationsDelegates: const [
              AppLocalizations.delegate,
              ...GlobalMaterialLocalizations.delegates,
            ],
            builder: (context, child) => MediaQuery(
              data: MediaQuery.of(context)
                  .copyWith(textScaler: const TextScaler.linear(2)),
              child: child!,
            ),
            home: Scaffold(
              bottomNavigationBar: WorkspaceNavigation(
                current: WorkspaceTab.time,
                select: (value) => selected = value,
              ),
            ),
          ),
        );
        await tester.pumpAndSettle();
        for (final tab in WorkspaceTab.values) {
          await tester.tap(find.text(catalog['navMenu']!));
          await tester.pumpAndSettle();
          final row = find.widgetWithText(
            DestinationRow,
            catalog[tab.label.name]!,
          );
          await tester.ensureVisible(row);
          expect(
            find.descendant(of: row, matching: find.byIcon(tab.icon)),
            findsOneWidget,
          );
          await tester.tap(row);
          await tester.pumpAndSettle();
          expect(selected, tab);
          expect(tester.takeException(), isNull);
        }
      },
    );
  }
}
