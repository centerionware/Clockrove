import 'package:flutter/widgets.dart';
import 'package:intl/intl.dart';

// intl has no Romansh date data. Use a Swiss numeric calendar date.
DateFormat businessDateFormat(BuildContext context, {bool withTime = false}) {
  final locale = Localizations.localeOf(context);
  if (locale.languageCode == 'rm') {
    return DateFormat(withTime ? 'dd.MM.yyyy HH:mm' : 'dd.MM.yyyy', 'en_US');
  }
  final format = DateFormat.yMMMd(locale.toLanguageTag());
  return withTime ? format.add_jm() : format;
}

/// Formats an ISO calendar date without converting it through a timezone.
String businessCalendarDate(BuildContext context, String value) {
  final match = RegExp(r'^(\d{4})-(\d{2})-(\d{2})$').firstMatch(value);
  if (match == null) return value;
  final date = DateTime(
    int.parse(match[1]!),
    int.parse(match[2]!),
    int.parse(match[3]!),
  );
  return businessDateFormat(context).format(date);
}
