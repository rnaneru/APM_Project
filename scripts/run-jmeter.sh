#!/usr/bin/env bash
# Нагрузочный тест JMeter в CLI-режиме с HTML-отчётом.
# Использование: ./scripts/run-jmeter.sh <метка> [threads] [duration]
# Пример:       ./scripts/run-jmeter.sh before 20 120
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
JMETER="${JMETER_HOME:-$ROOT/tools/apache-jmeter-5.6.3}/bin/jmeter"
LABEL="${1:-run}"
THREADS="${2:-${THREADS:-20}}"
DURATION="${3:-${DURATION:-120}}"
PARSE_THREADS="${PARSE_THREADS:-3}"
RAMPUP="${RAMPUP:-10}"

OUT="$ROOT/jmeter/results/$LABEL"
if [ -d "$OUT/report" ]; then
  echo "Каталог $OUT/report уже существует — удалите его или выберите другую метку" >&2
  exit 1
fi
mkdir -p "$OUT"

"$JMETER" -n -t "$ROOT/jmeter/vacancy-load.jmx" \
  -Jhost="${HOST:-localhost}" -Jport="${PORT:-8080}" \
  -Jthreads="$THREADS" -JparseThreads="$PARSE_THREADS" \
  -Jduration="$DURATION" -Jrampup="$RAMPUP" \
  -l "$OUT/results.jtl" -j "$OUT/jmeter.log" \
  -e -o "$OUT/report"

echo
echo "Готово:"
echo "  CSV-результаты: $OUT/results.jtl"
echo "  HTML-отчёт:     $OUT/report/index.html"