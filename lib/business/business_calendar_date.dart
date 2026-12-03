import 'package:flutter/widgets.dart';
import 'package:intl/intl.dart';

/// Formats an ISO calendar date without converting it through a timezone.
String businessCalendarDate(BuildContext context, String value) {
  final match = RegExp(r'^(\d{4})-(\d{2})-(\d{2})$').firstMatch(value);
  if (match == null) return value;
  final date = DateTime(
    int.parse(match[1]!),
    int.parse(match[2]!),
    int.parse(match[3]!),
  );
  return DateFormat.yMMMd(Localizations.localeOf(context).toLanguageTag())
      .format(date);
}
