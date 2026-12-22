import 'package:clockrove/business/business_api.dart';
import 'package:clockrove/business/business_calendar_date.dart';
import 'package:clockrove/business/currency_catalog.dart';
import 'package:clockrove/l10n/app_localizations.dart';
import 'package:flutter/foundation.dart';
import 'package:material_ui/material_ui.dart';
import 'package:flutter_test/flutter_test.dart';

class _LoadedCatalog extends LocalizationsDelegate<AppLocalizations> {
  const _LoadedCatalog(this.messages);

  final Map<String, String> messages;

  @override
  bool isSupported(Locale locale) => true;

  @override
  Future<AppLocalizations> load(Locale locale) =>
      SynchronousFuture(AppLocalizations(messages));

  @override
  bool shouldReload(_LoadedCatalog old) => old.messages != messages;
}

Future<Map<String, String>> _loadCatalog(
  WidgetTester tester,
  Locale locale,
) async => (await tester.runAsync(
  () => AppLocalizations.loadCatalog(locale.toLanguageTag()),
))!;

void main() {
  Future<String> renderMoney(
    WidgetTester tester, {
    required Locale locale,
    required String currency,
    required String minor,
    required int digits,
  }) async {
    String? result;
    final catalog = await _loadCatalog(tester, locale);
    await tester.pumpWidget(
      MaterialApp(
        locale: locale,
        supportedLocales: AppLocalizations.supportedLocales,
        localizationsDelegates: [
          _LoadedCatalog(catalog),
          ...AppLocalizations.frameworkDelegates,
        ],
        home: Builder(
          builder: (context) {
            result = localizedMoney(context, currency, minor, digits);
            return const SizedBox.shrink();
          },
        ),
      ),
    );
    await tester.pumpAndSettle();
    return result!;
  }

  testWidgets('every language loads controls, money and quote dates', (
    tester,
  ) async {
    for (final locale in AppLocalizations.supportedLocales) {
      final money = await renderMoney(
        tester,
        locale: locale,
        currency: 'CHF',
        minor: '12345',
        digits: 2,
      );
      expect(money, isNot(contains('CHF')), reason: locale.toString());
      expect(money, isNotEmpty, reason: locale.toString());
      final context = tester.element(find.byType(SizedBox).last);
      final controls = MaterialLocalizations.of(context);
      final date = businessCalendarDate(context, '2026-12-11');
      expect(date, isNotEmpty);
      final format = businessDateFormat(context, withTime: true);
      expect(format.format(DateTime(2026)), isNotEmpty);
      if (locale.languageCode == 'rm') {
        expect(controls.backButtonTooltip, 'Enavos');
        expect(date, '11.12.2026');
      }
    }
  });

  testWidgets('formats currency with locale punctuation and symbol placement', (
    tester,
  ) async {
    final french = await renderMoney(
      tester,
      locale: const Locale('fr'),
      currency: 'EUR',
      minor: '123456789',
      digits: 2,
    );
    expect(french, contains(',89'));
    expect(french, contains('€'));

    final arabic = await renderMoney(
      tester,
      locale: const Locale('ar'),
      currency: 'USD',
      minor: '12345',
      digits: 2,
    );
    expect(arabic, contains('US\$'));
    expect(arabic, contains('١٢٣'));

    final negative = await renderMoney(
      tester,
      locale: const Locale('en'),
      currency: 'USD',
      minor: '-100',
      digits: 2,
    );
    expect(negative, contains('-'));
    expect(negative, contains('1.00'));
  });

  testWidgets(
    'preserves currency precision and amounts beyond double precision',
    (tester) async {
      final negative = await renderMoney(
        tester,
        locale: const Locale('en'),
        currency: 'USD',
        minor: '-150',
        digits: 2,
      );
      expect(negative, contains('1.50'));
      expect('-'.allMatches(negative), hasLength(1));
      final jpy = await renderMoney(
        tester,
        locale: const Locale('en'),
        currency: 'JPY',
        minor: '1234',
        digits: 0,
      );
      expect(jpy, contains('1,234'));

      final kwd = await renderMoney(
        tester,
        locale: const Locale('en'),
        currency: 'KWD',
        minor: '1234',
        digits: 3,
      );
      expect(kwd, contains('1.234'));

      final huge = await renderMoney(
        tester,
        locale: const Locale('en'),
        currency: 'USD',
        minor: '900719925474099312345',
        digits: 2,
      );
      expect(huge, contains('9,007,199,254,740,993,123.45'));
    },
  );

  testWidgets(
    'currency names and default symbols follow the selected language',
    (tester) async {
      String? name, symbol;
      const locale = Locale('fr');
      final catalog = await _loadCatalog(tester, locale);
      await tester.pumpWidget(
        MaterialApp(
          locale: locale,
          supportedLocales: AppLocalizations.supportedLocales,
          localizationsDelegates: [
            _LoadedCatalog(catalog),
            ...AppLocalizations.frameworkDelegates,
          ],
          home: Builder(
            builder: (context) {
              name = localizedCurrencyName(context, 'USD');
              symbol = localizedCurrencySymbol(context, 'USD');
              return const SizedBox.shrink();
            },
          ),
        ),
      );
      await tester.pumpAndSettle();
      expect(name, 'dollar des États-Unis');
      expect(symbol, r'$US');
    },
  );

  testWidgets('currency symbol overrides change locale-aware money display', (
    tester,
  ) async {
    String? result;
    const locale = Locale('en');
    final catalog = await _loadCatalog(tester, locale);
    await tester.pumpWidget(
      MaterialApp(
        locale: locale,
        supportedLocales: AppLocalizations.supportedLocales,
        localizationsDelegates: [
          _LoadedCatalog(catalog),
          ...AppLocalizations.frameworkDelegates,
        ],
        home: CurrencySymbolScope(
          symbols: const {'USD': 'US\$'},
          child: Builder(
            builder: (context) {
              result = localizedMoney(context, 'USD', '12345', 2);
              return const SizedBox.shrink();
            },
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
    expect(result, contains('US\$'));
    expect(result, contains('123.45'));
  });

  testWidgets('formats ISO calendar days without changing the calendar date', (
    tester,
  ) async {
    String? result;
    await tester.pumpWidget(
      MaterialApp(
        locale: const Locale('en'),
        supportedLocales: const [Locale('en')],
        localizationsDelegates: AppLocalizations.frameworkDelegates,
        home: Builder(
          builder: (context) {
            result = businessCalendarDate(context, '2025-01-01');
            return const SizedBox.shrink();
          },
        ),
      ),
    );
    await tester.pumpAndSettle();
    expect(result, 'Jan 1, 2025');
  });
}
