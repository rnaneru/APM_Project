# Чек-лист скриншотов для сдачи

Складывайте файлы в этот каталог (`docs/screenshots/`). Имена ниже ожидаются
отчётом и презентацией.

## Grafana (http://localhost:3000, дашборд «Vacancy Parser — Performance»)

Во время или сразу после прогона нагрузки (`./scripts/run-jmeter.sh after 20 120`):

- [ ] `grafana.png` — общий вид дашборда (время парсинга p50/p95/p99, успех/ошибки,
      записи в БД, HTTP RPS и latency, heap, GC, CPU, пул потоков).
- [ ] `grafana-gc.png` — панели JVM heap и GC крупно (по желанию).

## VisualVM (инструкция: docs/visualvm.md)

- [ ] `visualvm-monitor.png` — вкладка Monitor под нагрузкой (CPU, heap «пила», threads).
- [ ] `visualvm-sampler.png` — CPU Sampler / snapshot горячих методов.
- [ ] `visualvm-threads.png` — вкладка Threads или сохранённый thread dump.
- [ ] `visualvm-heap.png` — heap dump, вкладка Classes (топ по размеру).

## Jaeger (http://localhost:16686)

- [ ] `jaeger.png` — waterfall трейса `parse.job` с этапами
      `parse.rss-fetch-and-parse`, `parse.details-load`, `parse.merge`, `parse.db-save`
      (сервис vacancy-parser, операция POST /api/parse/run-sync или parse.job).
- [ ] `jaeger-search.png` — список трейсов / поиск по сервису (по желанию).

## JMeter (уже есть, скриншоты по желанию)

HTML-отчёты лежат в `jmeter/results/before/report/` и `jmeter/results/after/report/`
(открывать `index.html` в браузере).

- [ ] `jmeter-before.png`, `jmeter-after.png` — дашборды HTML-отчётов (по желанию).

## Prometheus (http://localhost:9090)

- [ ] `prometheus-targets.png` — Status → Targets, таргет vacancy-parser UP (по желанию).