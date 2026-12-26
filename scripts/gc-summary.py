#!/usr/bin/env python3
"""Сводка по GC-логу (-Xlog:gc*): число пауз, суммарное и максимальное время.

Использование: python3 scripts/gc-summary.py logs/gc-before.log [logs/gc-after.log ...]
"""
import re
import sys

PAUSE = re.compile(r"GC\(\d+\) Pause (Young|Full|Remark|Cleanup)[^\n]*?(\d+(?:[.,]\d+)?)ms\s*$")


def summarize(path):
    counts = {}
    times = {}
    max_pause = 0.0
    with open(path, encoding="utf-8", errors="replace") as f:
        for line in f:
            m = PAUSE.search(line)
            if not m:
                continue
            kind = m.group(1)
            ms = float(m.group(2).replace(",", "."))
            counts[kind] = counts.get(kind, 0) + 1
            times[kind] = times.get(kind, 0.0) + ms
            max_pause = max(max_pause, ms)

    total_count = sum(counts.values())
    total_time = sum(times.values())
    print(f"\n### {path}\n")
    print("| Тип паузы | Количество | Суммарно, мс |")
    print("|---|---:|---:|")
    for kind in sorted(counts):
        print(f"| {kind} | {counts[kind]} | {times[kind]:.1f} |")
    print(f"| **Всего** | {total_count} | {total_time:.1f} |")
    print(f"\nМаксимальная пауза: {max_pause:.1f} мс")


if __name__ == "__main__":
    if len(sys.argv) < 2:
        print(__doc__)
        sys.exit(1)
    for path in sys.argv[1:]:
        summarize(path)