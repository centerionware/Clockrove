import 'package:material_ui/material_ui.dart';
import 'package:flutter/services.dart';
import 'package:yaml/yaml.dart';

import 'romansh.dart';

part 'app_languages.g.dart';
part 'app_localization_overlays.g.dart';
part 'app_messages.g.dart';

extension AppMessageTranslation on AppMessage {
  String of(BuildContext context) =>
      Localizations.of<AppLocalizations>(
        context,
        AppLocalizations,
      )?.messages[name] ??
      english;

  String format(BuildContext context, Map<String, String> arguments) =>
      of(context).replaceAllMapped(
        AppLocalizations.placeholder,
        (match) => arguments[match[1]] ?? (throw ArgumentError(match[0])),
      );
}

class AppLocalizations {
  const AppLocalizations(this.messages);

  final Map<String, String> messages;

  static final placeholder = RegExp(r'\{([a-zA-Z][a-zA-Z0-9_]*)\}');
  static const delegate = _AppLocalizationsDelegate();
  static final frameworkDelegates = <LocalizationsDelegate<dynamic>>[
    const RomanshDelegate(),
    const RmWidgetsDelegate(),
    ...GlobalMaterialLocalizations.delegates,
    for (final delegate in GlobalMaterialLocalizations.delegates)
      SwissFallback(delegate),
  ];
  static final supportedLocales = [
    for (final (locale, _) in appLanguages.values) locale,
  ];

  static Locale resolveDeviceLocales(
    List<Locale>? preferred,
    Iterable<Locale> supported,
  ) => basicLocaleListResolution([
    for (final locale in preferred ?? const <Locale>[])
      if (locale.languageCode == 'no')
        const Locale('nb')
      else if (locale.languageCode == 'tl')
        const Locale('fil')
      else if (locale.languageCode == 'zh' &&
          locale.countryCode == 'HK' &&
          locale.scriptCode != 'Hans')
        appLanguages['zh-Hant-HK']!.$1
      else if (locale.languageCode == 'zh' &&
          locale.scriptCode == null &&
          const {'TW', 'HK', 'MO'}.contains(locale.countryCode))
        appLanguages['zh-Hant']!.$1
      else
        locale,
  ], supported);

  static Future<Map<String, String>> loadCatalog(String tag) async {
    final base = appRegionalCatalogs[tag] ?? tag;
    final source = await rootBundle.loadString('localizations/$base.yaml');
    final yaml = loadYaml(source);
    final messages = Map<String, String>.from((yaml as YamlMap).cast());
    for (final asset in appLocalizationOverlays[base] ?? const <String>[]) {
      final overlay = loadYaml(await rootBundle.loadString(asset)) as YamlMap;
      for (final entry in overlay.entries) {
        if (messages.containsKey(entry.key)) {
          throw FormatException('Duplicate localization key: ${entry.key}');
        }
        messages[entry.key as String] = entry.value as String;
      }
    }
    if (appRegionalOverrides.contains(tag)) {
      final asset = 'localizations/regions/$tag.yaml';
      final regional = loadYaml(await rootBundle.loadString(asset)) as YamlMap;
      messages.addAll(regional.cast<String, String>());
    }
    return Map<String, String>.unmodifiable(messages);
  }
}

class _AppLocalizationsDelegate
    extends LocalizationsDelegate<AppLocalizations> {
  const _AppLocalizationsDelegate();

  @override
  bool isSupported(Locale locale) =>
      appLanguages.containsKey(locale.toLanguageTag());

  @override
  Future<AppLocalizations> load(Locale locale) async => AppLocalizations(
    await AppLocalizations.loadCatalog(locale.toLanguageTag()),
  );

  @override
  bool shouldReload(_AppLocalizationsDelegate old) => false;
}
