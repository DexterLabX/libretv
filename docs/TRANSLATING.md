# Translating LibreTV

LibreTV's menus are translated by looking up the English wording of each text
in a JSON file: `t("Settings")` shows the value of the `"Settings"` key in
`app/src/main/assets/i18n/<language>.json`, and falls back to English when a
key has no translation. English itself is the base language and has no file.

Currently shipped: `pt-PT.json` (European Portuguese). Any device language
that is not offered falls back to English, except Portuguese — any Portuguese
variant (including Brazilian) is shown in European Portuguese.

## Adding a language

1. Copy `app/src/main/assets/i18n/pt-PT.json` to
   `app/src/main/assets/i18n/<tag>.json`, where `<tag>` is the language tag
   (for example `fr`, `es` or `de-DE`).
2. Translate the **values**. Keep the keys exactly as they are — they are the
   English source strings, and changing one breaks the lookup.
3. Register the language in `I18n.LANGUAGES`
   (`app/src/main/java/io/github/libretv/libretv/ui/I18n.kt`) with one entry:
   `"<tag>" to "<the language's own name>"`. That list is the only source of
   truth: the Settings picker, device-language resolution and the tests all
   read it. Nothing else needs to change.
4. Run the validation and coverage checks below, and fix anything they
   report.

## Placeholders

Some keys contain `%s` / `%d` placeholders (also positional, like `%1$s` and
`%2$s`) that `tf()` fills in. Keep the same placeholders, in the same order,
in your translation — the tests compare them with the key. A literal percent
sign is written `%%` and needs no translation change.

Proper names (the app's name, league and provider names, file formats) are
usually kept as they are; translate the generic words around them.

## Checking a translation

```sh
# JSON validity and placeholder match for every shipped locale file:
./gradlew test

# Coverage: keys used by the code without a translation, translated keys no
# longer used, and placeholder mismatches (exit code 0 = clean):
python3 tools/i18n_coverage.py
```

The coverage script scans the Kotlin sources for every key the code can pass
to `t()`/`tf()` — including values that come from enums and lists rather than
string literals — and compares them with the locale file in both directions.
Run it after adding a language and after adding or changing UI texts.

To try a language on a TV or emulator, pick it in
Settings → General → Language. A stored language that is no longer offered
falls back to the TV's language (shown as "TV's language" in the picker)
instead of breaking anything.
