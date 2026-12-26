#!/usr/bin/env bash
# JMH-бенчмарк реализаций парсинга: for / Stream / parallelStream.
# Использование: ./scripts/run-jmh.sh [метка]
# Результат: jmh/results-<метка>.json + текстовая таблица в jmh/console-<метка>.txt
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
LABEL="${1:-$(date +%Y%m%d-%H%M%S)}"
cd "$ROOT"
mkdir -p jmh

./mvnw -q test-compile -DskipTests
./mvnw -q dependency:build-classpath -Dmdep.outputFile=target/jmh-cp.txt

CP="target/classes:target/test-classes:$(cat target/jmh-cp.txt)"
java -cp "$CP" org.openjdk.jmh.Main \
  -rf json -rff "jmh/results-$LABEL.json" \
  ParsingImplementationsBenchmark 2>&1 | tee "jmh/console-$LABEL.txt"

echo
echo "Результаты: jmh/results-$LABEL.json, таблица: jmh/console-$LABEL.txt"