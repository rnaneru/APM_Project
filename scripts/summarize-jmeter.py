#!/usr/bin/env python3
"""Сводная таблица по results.jtl (CSV) для отчёта.

Использование: python3 scripts/summarize-jmeter.py jmeter/results/before/results.jtl [...]
Печатает markdown-таблицу по каждому файлу: count, error%, avg, p90, p95, p99, throughput.
"""
import csv
import math
import sys
from collections import defaultdict


def percentile(sorted_values, pct):
    if not sorted_values:
        return 0.0
    idx = min(len(sorted_values) - 1, math.ceil(pct / 100 * len(sorted_values)) - 1)
    return sorted_values[max(0, idx)]


def summarize(path):
    groups = defaultdict(list)
    timestamps = []
    with open(path, newline="", encoding="utf-8") as f:
        reader = csv.DictReader(f)
        for row in reader:
            groups[row["label"]].append(row)
            timestamps.append(int(row["timeStamp"]))

    duration_s = (max(timestamps) - min(timestamps)) / 1000 if len(timestamps) > 1 else 1
    print(f"\n### {path}  (длительность ~{duration_s:.0f} с)\n")
    print("| Запрос | Count | Error % | Avg, мс | p90, мс | p95, мс | p99, мс | Max, мс | Throughput, 1/с |")
    print("|---|---:|---:|---:|---:|---:|---:|---:|---:|")

    total_count = 0
    total_errors = 0
    for label in sorted(groups):
        rows = groups[label]
        elapsed = sorted(int(r["elapsed"]) for r in rows)
        errors = sum(1 for r in rows if r["success"].lower() != "true")
        count = len(rows)
        total_count += count
        total_errors += errors
        avg = sum(elapsed) / count
        print(
            f"| {label} | {count} | {errors / count * 100:.2f} | {avg:.0f} "
            f"| {percentile(elapsed, 90):.0f} | {percentile(elapsed, 95):.0f} "
            f"| {percentile(elapsed, 99):.0f} | {elapsed[-1]} | {count / duration_s:.1f} |"
        )
    print(
        f"| **Итого** | {total_count} | {total_errors / max(1, total_count) * 100:.2f} "
        f"| — | — | — | — | — | {total_count / duration_s:.1f} |"
    )


if __name__ == "__main__":
    if len(sys.argv) < 2:
        print(__doc__)
        sys.exit(1)
    for path in sys.argv[1:]:
        summarize(path)