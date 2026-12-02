import 'package:flutter_test/flutter_test.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:flutter/material.dart';
import 'package:clockrove/business/report_localization.dart';

import 'package:clockrove/business/business_calendar_date.dart';
import 'package:clockrove/business/report_screen.dart';

void main() {
  test('report cardinal rules cover English, Arabic, and Russian samples', () {
    expect(reportPluralCategory('en', 0), 'other');
    expect(reportPluralCategory('en', 1), 'one');
    expect(reportPluralCategory('en', 2), 'other');
    expect(reportPluralCategory('ar', 0), 'zero');
    expect(reportPluralCategory('ar', 1), 'one');
    expect(reportPluralCategory('ar', 2), 'two');
    expect(reportPluralCategory('ar', 3), 'few');
    expect(reportPluralCategory('ar', 11), 'many');
    expect(reportPluralCategory('ar', 21), 'many');
    expect(reportPluralCategory('ru', 0), 'many');
    expect(reportPluralCategory('ru', 1), 'one');
    expect(reportPluralCategory('ru', 2), 'few');
    expect(reportPluralCategory('ru', 3), 'few');
    expect(reportPluralCategory('ru', 11), 'many');
    expect(reportPluralCategory('ru', 21), 'one');
  });

  testWidgets('Arabic app locale formats digits and date-only values', (
    tester,
  ) async {
    late String formattedDate;
    late String formattedDuration;
    await tester.pumpWidget(
      MaterialApp(
        locale: const Locale('ar'),
        supportedLocales: const [Locale('ar')],
        localizationsDelegates: GlobalMaterialLocalizations.delegates,
        home: Builder(
          builder: (context) {
            formattedDate = businessCalendarDate(context, '2026-01-01');
            formattedDuration = reportDuration(context, '3723450');
            return const SizedBox.shrink();
          },
        ),
      ),
    );
    await tester.pumpAndSettle();
    expect(formattedDate, isNot('2026-01-01'));
    expect(formattedDuration, contains('١'));
    expect(formattedDuration, contains('٫'));
  });
}
