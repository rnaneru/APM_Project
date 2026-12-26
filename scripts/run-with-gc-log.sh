#!/usr/bin/env bash
# Запуск приложения с фиксированным heap, G1GC и логом сборки мусора.
# Использование: ./scripts/run-with-gc-log.sh [профиль] [метка]
# Пример:       ./scripts/run-with-gc-log.sh loadtest before
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
PROFILE="${1:-loadtest}"
LABEL="${2:-$(date +%Y%m%d-%H%M%S)}"
HEAP="${HEAP:-512m}"
GC="${GC:-G1GC}"

cd "$ROOT"
mkdir -p logs data
if [ ! -f target/vacancy-parser-1.0.0.jar ]; then
  ./mvnw -q package -DskipTests
fi

JAVA_BIN="$ROOT/tools/jdk-21.0.13.1+2/bin/java"
[ -x "$JAVA_BIN" ] || JAVA_BIN=java

exec "$JAVA_BIN" \
  -Xms"$HEAP" -Xmx"$HEAP" \
  -XX:+Use"$GC" \
  -Xlog:gc*:file="logs/gc-$LABEL.log":time,uptime,level,tags \
  -XX:+HeapDumpOnOutOfMemoryError \
  -XX:HeapDumpPath=logs \
  -jar target/vacancy-parser-1.0.0.jar \
  --spring.profiles.active="$PROFILE"