"""Generate Android string resources from the checked-in locale catalogs."""

import argparse
import re
from pathlib import Path
from xml.sax.saxutils import escape

from catalog_source import locale_names, read_catalog, regional_catalogs

CATALOGS = Path("localizations/android")
RESOURCES = Path("android/app/src/main/res")


def resource_xml(messages, english, aliases):
    rows = []
    for key, value in messages.items():
        if not isinstance(value, str) or not value.strip():
            raise ValueError(f"{key}: expected nonempty copy")
        if key in aliases:
            names = list(dict.fromkeys(re.findall(r"\{([a-z_]+)\}", english[key])))
            if names:
                # Android String.format needs literal percent signs escaped when arguments exist.
                value = value.replace("%", "%%")
            for index, name in enumerate(names, start=1):
                value = value.replace("{" + name + "}", f"%{index}$s")
        quoted = escape(value.replace("\\", "\\\\").replace('"', '\\"').replace("\n", "\\n"))
        rows.append(f'    <string name="{key}">"{quoted}"</string>')
    return (
        '<?xml version="1.0" encoding="utf-8"?>\n'
        '<!-- Generated from localizations/android by tool/android_catalog.py. -->\n'
        '<resources>\n' + "\n".join(rows) + "\n</resources>\n"
    )


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--check", action="store_true")
    args = parser.parse_args()
    regions = regional_catalogs()
    overrides = {path.stem for path in (CATALOGS / "regions").glob("*.yaml")}
    if overrides - regions.keys():
        parser.error(f"Unknown Android regions: {sorted(overrides - regions.keys())}")

    def catalog(tag):
        base = regions.get(tag, tag)
        messages = read_catalog(CATALOGS / f"{base}.yaml")
        flutter = read_catalog(CATALOGS.parent / f"{base}.yaml")
        if tag in regions:
            regional = CATALOGS.parent / "regions" / f"{tag}.yaml"
            if regional.exists():
                flutter.update(read_catalog(regional))
            if tag in overrides:
                messages.update(read_catalog(CATALOGS / "regions" / f"{tag}.yaml"))
        resolved = {}
        aliases = set()
        for key, value in messages.items():
            alias = re.fullmatch(r"@flutter:([a-z][a-zA-Z0-9]*)", value)
            if alias:
                aliases.add(key)
                reference = alias[1]
                if reference not in flutter:
                    parser.error(
                        f"{CATALOGS / f'{tag}.yaml'}: {key} references missing Flutter key {reference}"
                    )
                value = flutter[reference]
            resolved[key] = value
        return resolved, aliases, flutter

    english, _, _ = catalog("en")
    tags = locale_names().keys() - regions.keys()
    actual_tags = {path.stem for path in CATALOGS.glob("*.yaml")}
    if tags != actual_tags:
        parser.error(f"Android catalog tags differ: {sorted(tags ^ actual_tags)}")
    stale = []
    for tag in sorted(tags | regions.keys()):
        source = CATALOGS / f"{tag}.yaml"
        messages, aliases, flutter = catalog(tag)
        if messages.keys() != english.keys():
            parser.error(f"{source}: catalog keys differ from English")
        for key, value in messages.items():
            arguments = r"%[1-9][0-9]*\$s|\{[a-z_]+\}"
            if sorted(re.findall(arguments, value)) != sorted(re.findall(arguments, english[key])):
                parser.error(f"{source}: format arguments differ for {key}")
        for native_key, flutter_key in (
            ("invoice_email_default_subject", "invoiceEmailDefaultSubject"),
            ("invoice_email_default_body", "invoiceEmailDefaultBody"),
        ):
            if messages[native_key] != flutter.get(flutter_key):
                parser.error(f"{source}: {native_key} differs from the Flutter editor")
        # Android inherits unchanged strings from the language resource directory.
        if tag in regions:
            parent, _, _ = catalog(regions[tag])
            messages = {k: v for k, v in messages.items() if v != parent[k]}
            if not messages:
                continue
        # Android resource lookup uses legacy ISO codes, including on API 24.
        language = {"he": "iw", "id": "in"}.get(tag, tag)
        qualifier = f"b+{tag.replace('-', '+')}" if "-" in tag else language
        directory = "values" if tag == "en" else f"values-{qualifier}"
        target = RESOURCES / directory / "widget_catalog.xml"
        xml = resource_xml(messages, english, aliases)
        if args.check:
            if not target.is_file() or target.read_text(encoding="utf-8") != xml:
                stale.append(str(target))
        else:
            target.parent.mkdir(parents=True, exist_ok=True)
            target.write_text(xml, encoding="utf-8")
    if stale:
        parser.error(f"outdated generated resources: {', '.join(stale)}")


if __name__ == "__main__":
    main()
