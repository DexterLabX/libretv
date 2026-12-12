#!/usr/bin/env python3
"""Translation coverage report for the English-key i18n system (ui/I18n.kt).

The English source strings are the keys. A key is "covered" when a locale file
translates it. This script scans the Kotlin sources for every key the code can
pass to t()/tf() — string literals plus the dynamic sources (Labelled enums,
the settings Section enum, PlaybackIssue title/body, option card titles,
remote button labels and league names/groups) — and compares them with a
locale JSON (default pt-PT) in both directions:

  missing     keys used by the code with no translation in the locale
  orphans     keys translated in the locale but never used by the code
  mismatches  translations whose %s/%d placeholders differ from the key

It also reports, for every locale file that is due to be removed, the keys
that exist there (with a translation) but not in the kept locale — nothing
should be discarded silently.

Usage:
    python3 tools/i18n_coverage.py [--lang pt-PT] [--removed-only ...]

Exit code 0 when there are no missing keys, orphans or mismatches (and no
invalid JSON), 1 otherwise.
"""

import argparse
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
APP_MAIN = ROOT / "app/src/main/java"
CORE_MAIN = ROOT / "core/src/main/kotlin"
ASSETS = ROOT / "app/src/main/assets/i18n"

STR = r'"((?:\\.|[^"\\])*)"'


def decode(raw: str) -> str:
    """Decode the escapes of a Kotlin string literal body."""
    out = []
    i = 0
    while i < len(raw):
        c = raw[i]
        if c == "\\" and i + 1 < len(raw):
            n = raw[i + 1]
            out.append({"n": "\n", "t": "\t", "r": "\r"}.get(n, n))
            i += 2
        else:
            out.append(c)
            i += 1
    return "".join(out)


def read(path: Path) -> str:
    return path.read_text(encoding="utf-8")


def kotlin_files(*dirs: Path):
    for d in dirs:
        if d.is_dir():
            yield from sorted(d.rglob("*.kt"))


def line_of(text: str, pos: int) -> int:
    return text.count("\n", 0, pos) + 1


def placeholders(s: str):
    """The %s/%d placeholders of a string, as a sorted list (%% is an escape)."""
    s = s.replace("%%", "")
    return sorted(re.findall(r"%(\d+\$)?([sd])", s))


def block_after(text: str, start: int) -> str:
    """Text from the first { at/after start to the matching }, or to a lone ; line."""
    i = text.find("{", start)
    if i < 0:
        return ""
    depth = 0
    for j in range(i, len(text)):
        if text[j] == "{":
            depth += 1
        elif text[j] == "}":
            depth -= 1
            if depth == 0:
                return text[i:j]
    return text[i:]


def collect_keys() -> dict:
    """key -> source description, for every string the code can pass to t()/tf()."""
    keys = {}

    def add(key, where):
        keys.setdefault(decode(key) if "\\" in key else key, where)

    # 1. Literals: t("...") / tf("...", ...)
    lit = re.compile(r"\btf?\s*\(\s*" + STR)
    for path in kotlin_files(APP_MAIN, CORE_MAIN):
        text = read(path)
        rel = path.relative_to(ROOT)
        for m in lit.finditer(text):
            add(m.group(1), f"{rel}:{line_of(text, m.start())}")

    # 2. Labelled enums: first string of each entry (the `english` value).
    for path in kotlin_files(APP_MAIN):
        text = read(path)
        if ": Labelled" not in text:
            continue
        rel = path.relative_to(ROOT)
        for m in re.finditer(r"enum class \w+\([^)]*\)\s*:\s*Labelled\s*\{", text):
            body = block_after(text, m.start())
            body = body.split("companion object")[0]
            # Entries start at the block open or after a comma (one-line enums
            # and several entries per line are common).
            for e in re.finditer(r"[{,]\s*[A-Z][A-Z0-9_]*\(\s*" + STR, body):
                add(e.group(1), f"{rel} (Labelled enum)")

    # 3. Settings Section enum: second string of each entry (the english label).
    settings = APP_MAIN / "io/github/libretv/libretv/ui/settings/SettingsScreen.kt"
    if settings.is_file():
        text = read(settings)
        m = re.search(r"enum class Section[^{]*\{", text)
        if m:
            body = block_after(text, m.start()).split("val label")[0]
            for e in re.finditer(r"[{,]\s*[A-Z]+\(\s*" + STR + r"\s*,\s*" + STR, body):
                add(e.group(2), f"{settings.relative_to(ROOT)} (Section)")

    # 4. PlaybackIssue: title and body of each entry.
    recovery = APP_MAIN / "io/github/libretv/libretv/player/Recovery.kt"
    if recovery.is_file():
        text = read(recovery)
        m = re.search(r"enum class PlaybackIssue[^{]*\{", text)
        if m:
            body = block_after(text, m.start()).split("companion object")[0]
            entries = re.split(r"[{,]\s*[A-Z_]+\(", body)[1:]
            for chunk in entries:
                for s in re.findall(STR, chunk)[:2]:
                    add(s, f"{recovery.relative_to(ROOT)} (PlaybackIssue)")

    # 5. OPTION_CARD_TITLES values (they are the keys passed to t()).
    managers = APP_MAIN / "io/github/libretv/libretv/ui/organise/Managers.kt"
    if managers.is_file():
        text = read(managers)
        m = re.search(r"val OPTION_CARD_TITLES\s*=\s*mapOf\(", text)
        if m:
            end = text.find(")", m.end())
            for e in re.finditer(r'"[^"]*"\s*to\s*' + STR, text[m.end():end]):
                add(e.group(1), f"{managers.relative_to(ROOT)} (OPTION_CARD_TITLES)")

    # 6. RemoteButtons labels and the press-kind names.
    remote = APP_MAIN / "io/github/libretv/libretv/ui/player/RemoteButtons.kt"
    if remote.is_file():
        text = read(remote)
        for e in re.finditer(r"\bto\s+" + STR, text):
            add(e.group(1), f"{remote.relative_to(ROOT)} (RemoteButtons)")

    # 6b. Press-kind names shown in the remote-buttons screen.
    if managers.is_file():
        text = read(managers)
        m = re.search(r"val kinds\s*=\s*listOf\(", text)
        if m:
            end = text.find(")", m.end())
            for e in re.finditer(r"\bto\s+" + STR, text[m.end():end]):
                add(e.group(1), f"{managers.relative_to(ROOT)} (press kind)")

    # 6c. Error strings stored in the database and shown through t(lastError):
    # every string literal assigned to lastError, plus named consts.
    for path in kotlin_files(APP_MAIN):
        text = read(path)
        rel = path.relative_to(ROOT)
        for e in re.finditer(r"lastError\s*=\s*" + STR, text):
            add(e.group(1), f"{rel} (stored error)")
        for e in re.finditer(r'const val CLOCK_WRONG\s*=\s*' + STR, text):
            add(e.group(1), f"{rel} (stored error)")

    # 7. League names and groups (keys for t(), per Leagues.kt).
    leagues = CORE_MAIN / "io/github/libretv/libretv/core/sports/Leagues.kt"
    if leagues.is_file():
        text = read(leagues)
        rel = leagues.relative_to(ROOT)
        # Helper functions (football/cricket/...): name is the 2nd argument,
        # group is the fixed string in the League(...) they build.
        helpers = {}
        for h in re.finditer(
            r"fun (\w+)\([^)]*\)[^{=]*=\s*\n?\s*League\(id,\s*name,\s*" + STR, text
        ):
            helpers[h.group(1)] = decode(h.group(2))
            add(h.group(2), f"{rel} (league group)")
        for name in helpers:
            for e in re.finditer(rf"\b{name}\(\s*{STR}\s*,\s*{STR}", text):
                add(e.group(2), f"{rel} (league name)")
        # Direct League(...) calls: name is the 2nd argument, group the 3rd
        # when it is a literal; a named const group (US) is collected below.
        for e in re.finditer(r"\bLeague\(\s*" + STR + r"\s*,\s*" + STR + r"(?:\s*,\s*" + STR + r")?", text):
            add(e.group(2), f"{rel} (league name)")
            if e.group(3):
                add(e.group(3), f"{rel} (league group)")
        for e in re.finditer(r'private const val US = ' + STR, text):
            add(e.group(1), f"{rel} (league group)")
        # CRICKET_CLASSES are shown in the scores board.
        m = re.search(r"val CRICKET_CLASSES\s*=\s*setOf\(([^)]*)\)", text)
        if m:
            for s in re.findall(STR, m.group(1)):
                add(s, f"{rel} (cricket class)")

    return keys


def load_locale(path: Path):
    try:
        data = json.loads(read(path))
    except Exception as exc:  # invalid JSON must be reported, not hidden
        print(f"INVALID JSON {path.name}: {exc}", file=sys.stderr)
        return None
    if not isinstance(data, dict) or not all(
        isinstance(k, str) and isinstance(v, str) for k, v in data.items()
    ):
        print(f"INVALID JSON {path.name}: expected an object of string to string", file=sys.stderr)
        return None
    return data


def main():
    ap = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    ap.add_argument("--lang", default="pt-PT", help="locale to check against (default pt-PT)")
    ap.add_argument(
        "--removed-only",
        action="store_true",
        help="also list keys that only removed locale files translate",
    )
    args = ap.parse_args()

    keys = collect_keys()
    locale_path = ASSETS / f"{args.lang}.json"
    locale = load_locale(locale_path)
    if locale is None:
        return 1

    used = set(keys)
    translated = set(locale)
    missing = sorted(used - translated)
    orphans = sorted(translated - used)
    mismatches = [
        k for k in sorted(used & translated)
        if placeholders(k) != placeholders(locale[k])
    ]

    print(f"Code keys: {len(used)}   {args.lang} keys: {len(translated)}")
    print(f"\nMissing in {args.lang} ({len(missing)}): keys the code uses but {args.lang} does not translate")
    for k in missing:
        print(f"  {k!r}   [{keys[k]}]")
    print(f"\nOrphans in {args.lang} ({len(orphans)}): translated but never used by the code")
    for k in orphans:
        print(f"  {k!r}")
    print(f"\nPlaceholder mismatches ({len(mismatches)}):")
    for k in mismatches:
        print(f"  {k!r}  key={placeholders(k)}  {args.lang}={placeholders(locale[k])}  value={locale[k]!r}")

    removed_only = {}
    if args.removed_only:
        print("\nKeys translated only in a file slated for removal (not in the kept locale):")
        kept = {args.lang, "en"}
        for path in sorted(ASSETS.glob("*.json")):
            if path.stem in kept:
                continue
            data = load_locale(path)
            if data is None:
                continue
            only = sorted(set(data) - translated)
            if only:
                removed_only[path.stem] = only
                usable = [k for k in only if k in used]
                print(f"  {path.stem}: {len(only)} keys not in {args.lang} "
                      f"({len(usable)} of them used by the code)")
                for k in usable:
                    print(f"    used {k!r} = {data[k]!r}")

    problems = len(missing) + len(orphans) + len(mismatches)
    print(
        f"\nSummary: {len(missing)} missing, {len(orphans)} orphans, "
        f"{len(mismatches)} mismatches"
        + (f", {sum(len(v) for v in removed_only.values())} removed-only keys" if args.removed_only else "")
    )
    return 1 if problems else 0


if __name__ == "__main__":
    sys.exit(main())
