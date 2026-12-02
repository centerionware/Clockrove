import 'package:clockrove/help/help_screen.dart';
import 'package:clockrove/l10n/app_localizations.dart';
import 'package:material_ui/material_ui.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:integration_test/integration_test.dart';

void main() {
  IntegrationTestWidgetsFlutterBinding.ensureInitialized();

  testWidgets('opens installed Help and reads the Android app version', (
    tester,
  ) async {
    await tester.pumpWidget(
      MaterialApp(
        locale: const Locale('en'),
        supportedLocales: AppLocalizations.supportedLocales,
        localizationsDelegates: const [
          AppLocalizations.delegate,
          ...GlobalMaterialLocalizations.delegates,
        ],
        home: const HelpScreen(),
      ),
    );
    await tester.pumpAndSettle();

    final versionValue = await const MethodChannel('clockrove/help/v1')
        .invokeMethod<String>('appVersion');
    expect(versionValue, isNotEmpty);
    await tester.pumpAndSettle();

    final helpList = find.byType(ListView);
    final ready = Stopwatch()..start();
    while (helpList.evaluate().isEmpty && ready.elapsed.inSeconds < 15) {
      await tester.pump(const Duration(milliseconds: 100));
    }
    expect(helpList, findsOneWidget);
    final version = find.text('Clockrove version $versionValue');
    for (
      var attempt = 0;
      attempt < 8 && version.evaluate().isEmpty;
      attempt++
    ) {
      await tester.drag(helpList, const Offset(0, -400));
      await tester.pumpAndSettle();
    }
    expect(version, findsOneWidget);
    final search = find.byType(TextField);
    await tester.drag(helpList, const Offset(0, 1200));
    await tester.pumpAndSettle();
    await tester.enterText(search, 'sample missing topic');
    await tester.pumpAndSettle();
    expect(find.text('No matching help topics.'), findsOneWidget);
    await tester.enterText(search, 'proposed merge');
    await tester.pumpAndSettle();
    await tester.tap(find.text(HelpTopic.backups.title.english));
    await tester.pumpAndSettle();
    expect(find.text(HelpTopic.backups.content), findsOneWidget);
    debugPrint('CLOCKROVE_HELP_NAVIGATION version_and_search=true');
  });
}
