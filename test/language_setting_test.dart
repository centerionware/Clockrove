import 'package:clockrove/l10n/app_localizations.dart';
import 'package:clockrove/l10n/language_preference.dart';
import 'package:clockrove/l10n/language_setting.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

void main() {
  testWidgets('Settings exposes and saves every supported language', (
    tester,
  ) async {
    String? stored;
    final messenger = tester.binding.defaultBinaryMessenger;
    messenger.setMockMethodCallHandler(languageChannel, (call) async {
      if (call.method == 'get') return stored;
      expect(call.method, 'set');
      stored = call.arguments as String?;
      return null;
    });
    addTearDown(
      () => messenger.setMockMethodCallHandler(languageChannel, null),
    );

    await tester.pumpWidget(
      const ProviderScope(
        child: MaterialApp(home: Scaffold(body: LanguageSetting())),
      ),
    );
    await tester.pumpAndSettle();
    DropdownButton<String> picker() =>
        tester.widget(find.byType(DropdownButton<String>));

    expect(appLanguages, hasLength(87));
    final choices = picker().items!.map((item) => item.value);
    expect(choices, ['', ...appLanguages.keys]);
    for (final entry in appLanguages.entries) {
      final tag = entry.key;
      final locale = entry.value.$1;
      expect(locale.toLanguageTag(), tag);
      expect(AppLocalizations.delegate.isSupported(locale), isTrue);
      expect(
        AppLocalizations.resolveDeviceLocales(
          [locale],
          AppLocalizations.supportedLocales,
        ),
        locale,
      );
      picker().onChanged!(tag);
      await tester.pumpAndSettle();
      expect(stored, tag);
      expect(picker().value, tag);
    }
    picker().onChanged!('');
    await tester.pumpAndSettle();
    expect(stored, isNull);
    expect(picker().value, '');
  });

  testWidgets('Urdu settings use right-to-left layout', (tester) async {
    await tester.pumpWidget(
      const ProviderScope(
        child: MaterialApp(
          locale: Locale('ur'),
          supportedLocales: [Locale('ur')],
          localizationsDelegates: GlobalMaterialLocalizations.delegates,
          home: Scaffold(body: LanguageSetting()),
        ),
      ),
    );
    await tester.pumpAndSettle();
    final context = tester.element(find.byType(LanguageSetting));
    expect(Directionality.of(context), TextDirection.rtl);
  });
}
