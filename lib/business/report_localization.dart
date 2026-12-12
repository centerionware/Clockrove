import 'package:material_ui/material_ui.dart';
import 'package:intl/intl.dart';

import 'business_api.dart';
import '../l10n/app_localizations.dart';

/// Selects a complete translated count message, including its number.
String reportPlural(BuildContext context, AppMessage base, int count) {
  final category = reportPluralCategory(
    Localizations.localeOf(context).languageCode,
    count,
  );
  final name =
      '${base.name}${category[0].toUpperCase()}${category.substring(1)}';
  return AppMessage.values.byName(name).format(context, {
    'count': localizedInteger(context, count),
  });
}

String reportPluralCategory(String lang, int count) => Intl.pluralLogic<String>(
  count,
  locale: lang == 'rm' ? 'en' : lang,
  zero: 'zero',
  one: 'one',
  two: 'two',
  few: 'few',
  many: 'many',
  other: 'other',
  useExplicitNumberCases: false,
);
