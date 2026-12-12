#!/usr/bin/env python3
"""Gera docs/privacy.html a partir de PRIVACY.md (markdown simples, só stdlib).

Uso: python3 tools/gen_privacy.py — corre da raiz do repo e regrava docs/privacy.html.
"""
import html
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SOURCE = ROOT / "PRIVACY.md"
TARGET = ROOT / "docs" / "privacy.html"


def inline(text):
    text = html.escape(text)
    text = re.sub(r"\*\*(.+?)\*\*", r"<strong>\1</strong>", text)
    text = re.sub(r"\*(.+?)\*", r"<em>\1</em>", text)
    text = re.sub(r"`([^`]+)`", r"<code>\1</code>", text)
    text = re.sub(r"\[([^\]]+)\]\(([^)]+)\)", r'<a href="\2">\1</a>', text)
    return text


def convert(md):
    title = "LibreTV Privacy Policy"
    body = []
    paragraph = []
    items = []

    def flush_paragraph():
        if paragraph:
            body.append("<p>" + inline(" ".join(paragraph)) + "</p>")
            paragraph.clear()

    def flush_list():
        if items:
            body.append("<ul>")
            body.extend(f"  <li>{inline(i)}</li>" for i in items)
            body.append("</ul>")
            items.clear()

    for raw in md.splitlines():
        line = raw.strip()
        if line.startswith("# "):
            flush_paragraph(); flush_list()
            title = line[2:].strip()
            body.append(f"<h1>{inline(title)}</h1>")
        elif line.startswith("## "):
            flush_paragraph(); flush_list()
            body.append(f"<h2>{inline(line[3:].strip())}</h2>")
        elif line.startswith("### "):
            flush_paragraph(); flush_list()
            body.append(f"<h3>{inline(line[4:].strip())}</h3>")
        elif line.startswith("- "):
            flush_paragraph()
            items.append(line[2:].strip())
        elif not line:
            flush_paragraph(); flush_list()
        elif items:
            items[-1] += " " + line  # wrapped list item continuation
        else:
            paragraph.append(line)
    flush_paragraph(); flush_list()
    return title, "\n".join(body)


def main():
    title, body = convert(SOURCE.read_text(encoding="utf-8"))
    page = f"""<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <title>{html.escape(title)}</title>
  <style>
    body {{ max-width: 760px; margin: 2rem auto; padding: 0 1rem; font: 16px/1.6 system-ui, sans-serif; color: #1b1b1b; }}
    h1, h2 {{ line-height: 1.2; }}
    a {{ color: #0a7cc9; }}
  </style>
</head>
<body>
{body}

  <p><a href="index.html">Back to LibreTV</a></p>
</body>
</html>
"""
    TARGET.write_text(page, encoding="utf-8")
    print(f"{TARGET.relative_to(ROOT)} gerado de {SOURCE.relative_to(ROOT)} ({len(page)} bytes)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
