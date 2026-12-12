"""Generate the typed Flutter message keys and English fallback."""

import argparse
import json
import re
from pathlib import Path

from catalog_source import LANGUAGE_TAG, locale_names, read_catalog, regional_catalogs

SOURCE = Path("localizations/en.yaml")
MESSAGES_TARGET = Path("lib/l10n/app_messages.g.dart")
LOCALES_TARGET = Path("lib/l10n/app_languages.g.dart")
OVERLAYS_TARGET = Path("lib/l10n/app_localization_overlays.g.dart")


def generate_messages():
    messages = read_catalog(SOURCE)
    lines = [
        "// Generated from localizations/en.yaml by tool/flutter_catalog.py.",
        "// dart format off",
        "part of 'app_localizations.dart';",
        "",
        "enum AppMessage {",
    ]
    for key, text in messages.items():
        if not re.fullmatch(r"[a-z][a-zA-Z0-9]*", key):
            raise ValueError(f"{SOURCE}: invalid Dart message key {key}")
        if not isinstance(text, str) or not text.strip():
            raise ValueError(f"{SOURCE}: {key} must have a nonempty string value")
        literal = json.dumps(text, ensure_ascii=False).replace("$", r"\$")
        lines.append(f"  {key}({literal}),")
    lines[-1] = lines[-1].removesuffix(",") + ";"
    lines += ["", "  const AppMessage(this.english);", "  final String english;", "}"]
    return "\n".join(lines) + "\n"


def generate_locales():
    names = locale_names()
    catalogs = {path.stem for path in SOURCE.parent.glob("*.yaml")}
    regions = regional_catalogs()
    if catalogs != names.keys() - regions.keys():
        raise ValueError(f"Flutter catalog tags differ: {sorted(catalogs ^ (names.keys() - regions.keys()))}")
    lines = [
        "// Generated from localizations/metadata/languages.yaml.",
        "// dart format off",
        "part of 'app_localizations.dart';",
        "",
        "const appLanguages = {",
    ]
    for tag, name in names.items():
        language, script, region = LANGUAGE_TAG.fullmatch(tag).groups()
        subtags = [f"languageCode: '{language}'"]
        if script:
            subtags.append(f"scriptCode: '{script}'")
        if region:
            subtags.append(f"countryCode: '{region}'")
        locale = f"Locale.fromSubtags({', '.join(subtags)})"
        literal = json.dumps(name, ensure_ascii=False).replace("$", r"\$")
        lines.append(f"  '{tag}': ({locale}, {literal}),")
    lines.append("};")
    lines.extend(["", "const appRegionalCatalogs = <String, String>{"])
    for tag, base in regions.items():
        lines.append(f"  '{tag}': '{base}',")
    lines.extend(["};", "", "const appRegionalOverrides = <String>{"])
    for path in sorted(Path("localizations/regions").glob("*.yaml")):
        base = regions[path.stem]
        parent = read_catalog(SOURCE.with_name(f"{base}.yaml"))
        for key, value in read_catalog(path).items():
            if key not in parent:
                raise ValueError(f"{path}: unknown message {key}")
            if not isinstance(value, str) or not value.strip():
                raise ValueError(f"{path}: empty translation for {key}")
            placeholder = r"\{[a-zA-Z][a-zA-Z0-9_]*\}"
            if sorted(re.findall(placeholder, value)) != sorted(re.findall(placeholder, parent[key])):
                raise ValueError(f"{path}: placeholders differ for {key}")
        lines.append(f"  '{path.stem}',")
    lines.append("};")
    return "\n".join(lines) + "\n"


def generate_overlays():
    names = locale_names()
    lines = [
        "// Generated from localizations/flutter by tool/flutter_catalog.py.",
        "// dart format off",
        "part of 'app_localizations.dart';",
        "",
        "const appLocalizationOverlays = {",
    ]
    for tag in sorted(names.keys() - regional_catalogs().keys()):
        overlays = sorted(
            Path("localizations/flutter", tag).glob("*.yaml"),
        )
        assets = [f"localizations/flutter/{tag}/{path.name}" for path in overlays]
        literal = json.dumps(assets, ensure_ascii=False).replace("$", r"\$")
        lines.append(f"  '{tag}': {literal},")
    lines.append("};")
    return "\n".join(lines) + "\n"


def generate_romansh_labels():
    source = Path("localizations/framework/rm.yaml")
    lines = [
        f"// Generated from {source}.",
        "// dart format off",
        "part of 'romansh.dart';",
        "",
        "mixin _RomanshLabels on DefaultMaterialLocalizations implements WidgetsLocalizations {",
    ]
    for key, text in read_catalog(source).items():
        if not re.fullmatch(r"[a-z][a-zA-Z0-9]*", key) or not isinstance(text, str) or not text.strip():
            raise ValueError(f"{source}: invalid framework message {key}")
        literal = json.dumps(text, ensure_ascii=False).replace("$", r"\$")
        lines.extend(["  @override", f"  String get {key} => {literal};"])
    return "\n".join(lines + ["}", ""])


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--check", action="store_true")
    args = parser.parse_args()
    outputs = {
        Path("lib/l10n/romansh.g.dart"): generate_romansh_labels(),
        MESSAGES_TARGET: generate_messages(),
        LOCALES_TARGET: generate_locales(),
        OVERLAYS_TARGET: generate_overlays(),
    }
    for path, expected in outputs.items():
        if args.check:
            if not path.is_file() or path.read_text(encoding="utf-8") != expected:
                parser.error(f"outdated generated message source: {path}")
        else:
            path.write_text(expected, encoding="utf-8")

if __name__ == "__main__":
    main()
