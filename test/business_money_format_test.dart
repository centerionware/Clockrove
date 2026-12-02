import 'package:clockrove/business/business_api.dart';
import 'package:clockrove/business/business_calendar_date.dart';
import 'package:flutter/material.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  Future<String> renderMoney(
    WidgetTester tester, {
    required Locale locale,
    required String currency,
    required String minor,
    required int digits,
  }) async {
    String? result;
    await tester.pumpWidget(
      MaterialApp(
        locale: locale,
        supportedLocales: [locale],
        localizationsDelegates: GlobalMaterialLocalizations.delegates,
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

  testWidgets('formats currency with locale punctuation and code placement', (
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
    expect(french, contains('EUR'));

    final arabic = await renderMoney(
      tester,
      locale: const Locale('ar'),
      currency: 'USD',
      minor: '12345',
      digits: 2,
    );
    expect(arabic, contains('USD'));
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

  testWidgets('formats ISO calendar days without changing the calendar date', (
    tester,
  ) async {
    String? result;
    await tester.pumpWidget(
      MaterialApp(
        locale: const Locale('en'),
        supportedLocales: const [Locale('en')],
        localizationsDelegates: GlobalMaterialLocalizations.delegates,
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
