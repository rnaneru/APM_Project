#!/usr/bin/env bash
# Запуск query-service (bounded context: выдача и аналитика), порт 8081.
# Использование: ./scripts/run-query.sh [метка]
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
LABEL="${1:-$(date +%Y%m%d-%H%M%S)}"
HEAP="${HEAP:-512m}"

cd "$ROOT"
mkdir -p logs data
if [ ! -f query-service/target/vacancy-query-service-1.0.0.jar ]; then
  ./mvnw -q -f query-service/pom.xml package -DskipTests
fi

exec ./tools/jdk-21.0.13.1+2/bin/java \
  -Xms"$HEAP" -Xmx"$HEAP" \
  -XX:+UseG1GC \
  -Xlog:gc*:file="logs/gc-query-$LABEL.log":time,uptime,level,tags \
  -jar query-service/target/vacancy-query-service-1.0.0.jar