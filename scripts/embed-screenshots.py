#!/usr/bin/env python3
"""Встраивает скриншоты из docs/screenshots/ в docs/presentation.html как data-URI."""
import base64
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SHOTS = ROOT / "docs" / "screenshots"
HTML = ROOT / "docs" / "presentation.html"


def data_uri(name):
    raw = (SHOTS / name).read_bytes()
    return "data:image/png;base64," + base64.b64encode(raw).decode("ascii")


def img(name, alt):
    return f'<img src="{data_uri(name)}" alt="{alt}">'


html = HTML.read_text(encoding="utf-8")

css = """
  .shots { display: flex; gap: 1vw; flex-wrap: wrap; justify-content: center; margin-top: 0.6em; }
  .shots img { max-height: 40vh; max-width: 100%; object-fit: contain; border-radius: 8px; border: 1px solid #334155; }
"""
html = html.replace("</style>", css + "</style>", 1)

replacements = {
    "Скриншот дашборда Grafana": '<div class="shots">' + img("grafana.png", "Grafana") + "</div>",
    "Скриншоты VisualVM": '<div class="shots">' + img("visualvm-monitor.png", "VisualVM Monitor")
        + img("visualvm-heap.png", "VisualVM Heap Dump") + "</div>",
    "Диаграмма трейса из Jaeger": '<div class="shots">' + img("jaeger.png", "Jaeger") + "</div>",
}


def repl(match):
    block = match.group(0)
    for key, value in replacements.items():
        if key in block:
            return value
    return block


html = re.sub(r'<div class="shot">.*?</div>', repl, html, flags=re.DOTALL)
HTML.write_text(html, encoding="utf-8")
print("Встроено скриншотов:", len(replacements))
print("Размер HTML:", HTML.stat().st_size, "байт")