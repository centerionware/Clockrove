import 'package:flutter/foundation.dart';
import 'package:intl/intl.dart' show DateFormat;
import 'package:material_ui/material_ui.dart';

part 'romansh.g.dart';

/// Material has no built-in Romansh delegate.
class RomanshDelegate extends LocalizationsDelegate<MaterialLocalizations> {
  const RomanshDelegate();

  @override
  bool isSupported(Locale locale) => locale.languageCode == 'rm';

  @override
  Future<MaterialLocalizations> load(Locale locale) =>
      SynchronousFuture<MaterialLocalizations>(_RomanshMaterial());

  @override
  bool shouldReload(RomanshDelegate old) => false;
}

class RmWidgetsDelegate extends LocalizationsDelegate<WidgetsLocalizations> {
  const RmWidgetsDelegate();

  @override
  bool isSupported(Locale locale) => locale.languageCode == 'rm';

  @override
  Future<WidgetsLocalizations> load(Locale locale) =>
      SynchronousFuture<WidgetsLocalizations>(_RomanshMaterial());

  @override
  bool shouldReload(RmWidgetsDelegate old) => false;
}

/// Supply Swiss conventions for missing framework delegates (e.g. Cupertino).
class SwissFallback extends LocalizationsDelegate<Object> {
  const SwissFallback(this.delegate);
  final LocalizationsDelegate<dynamic> delegate;

  @override
  Type get type => delegate.type;

  @override
  bool isSupported(Locale locale) =>
      locale.languageCode == 'rm' &&
      delegate.isSupported(const Locale('de', 'CH'));

  @override
  Future<Object> load(Locale locale) async =>
      await delegate.load(const Locale('de', 'CH')) as Object;

  @override
  bool shouldReload(SwissFallback old) => false;
}

class _RomanshMaterial extends DefaultMaterialLocalizations
    with _RomanshLabels {
  final _date = DateFormat('dd.MM.yyyy', 'en_US');

  @override
  TextDirection get textDirection => TextDirection.ltr;

  @override
  String get dateSeparator => '.';

  @override
  int get firstDayOfWeekIndex => 1;

  @override
  List<String> get narrowWeekdays => const ['D', 'G', 'M', 'M', 'G', 'V', 'S'];

  @override
  String formatCompactDate(DateTime date) => _date.format(date);

  @override
  DateTime? parseCompactDate(String? inputString) =>
      inputString == null ? null : _date.tryParseStrict(inputString);

  @override
  String formatFullDate(DateTime date) => _date.format(date);

  @override
  String formatMediumDate(DateTime date) => _date.format(date);

  @override
  String formatShortDate(DateTime date) => _date.format(date);

  @override
  String formatMonthYear(DateTime date) =>
      DateFormat('MM.yyyy', 'en_US').format(date);

  @override
  String formatShortMonthDay(DateTime date) =>
      DateFormat('dd.MM.', 'en_US').format(date);

  @override
  TimeOfDayFormat timeOfDayFormat({bool alwaysUse24HourFormat = false}) =>
      TimeOfDayFormat.HH_colon_mm;
}
