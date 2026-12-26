# Отчёт: управление производительностью vacancy-parser

Итоговое задание по дисциплине «Управление производительностью приложений».
База — проект `vacancy-parser` (многопоточный парсер вакансий hh.ru, Spring Boot 3.5.16, Java 21+).

## 1. Стенд и инструменты

| Инструмент | Версия | Назначение |
|---|---|---|
| JDK | 25.0.5 (Red Hat OpenJDK), target Java 21 | запуск приложения |
| Micrometer + Prometheus registry | Spring Boot Actuator 3.5.16 | метрики приложения |
| Prometheus | v3.4.1 (Docker) | сбор метрик, интервал 5 с |
| Grafana | 12.1.0 (Docker) | дашборд «Vacancy Parser — Performance» |
| VisualVM | 2.1.10 | CPU/heap-профилирование, thread/heap dumps |
| Apache JMeter | 5.6.3 | нагрузочное тестирование |
| JMH | 1.37 | микробенчмарки реализаций парсинга |
| OpenTelemetry + Jaeger | micrometer-tracing-bridge-otel, all-in-one 1.62.0 | распределённый трейсинг |

Инфраструктура поднимается одной командой: `cd infra && docker compose up -d`
(подробности — `infra/README.md`). Prometheus скребёт `host.docker.internal:8080/actuator/prometheus`.

## 2. Шаг 1. Метрики Micrometer + Prometheus

Добавлены зависимости `spring-boot-starter-actuator` и `micrometer-registry-prometheus`.
Кастомные метрики (`metrics/ParseMetrics.java`):

| Метрика | Тип | Теги | Смысл |
|---|---|---|---|
| `parse.duration` | Timer (histogram, p50/p95/p99) | `mode`, `status` | время выполнения парсинга |
| `parse.success.total` | Counter | `mode` | успешные парсинги |
| `parse.errors.total` | Counter | `mode` | ошибочные парсинги |
| `vacancies.saved.total` | Counter | `operation=created/updated` | записи, попавшие в БД |
| `executor_*` | Gauges | `name=hhParserExecutor` | состояние пула парсера |

Встраивание: `ParseJobService.runJob` (время/статус в `finally`), `VacancyIngestionService.saveAll`
(счётчики записей после коммита транзакции). Плюс стандартные метрики Boot:
`http.server.requests` (с percentile-histogram), `jvm.*`, `process.*`, `hikaricp.*`.

Настройки в `application.properties`:

```properties
management.endpoints.web.exposure.include=health,info,metrics,prometheus
management.metrics.tags.application=vacancy-parser
management.metrics.distribution.percentiles-histogram.http.server.requests=true
```

Проверка: `curl -s localhost:8080/actuator/prometheus | grep parse_`.

Дашборд Grafana под нагрузкой (время парсинга, успех/ошибки, записи в БД, HTTP RPS и latency, heap, GC, CPU):

![Grafana dashboard](screenshots/grafana.png)

## 3. Шаг 2. Профилирование и нагрузка

### Нагрузочный стенд (профиль `loadtest`)

Живой hh.ru не подходит для воспроизводимой нагрузки (сеть, антибот, бан IP), поэтому
добавлен локальный stub: `stub/HhStubController` отдаёт RSS и HTML-страницы вакансий
в тех же форматах, что hh.ru (`data-qa`-атрибуты, CDATA-описания), данные детерминированы
(`stub/StubVacancyData`). URL переключаются свойствами `app.parser.rss-base-url` /
`app.parser.vacancy-base-url`. `LoadtestDataSeeder` наполняет БД 10 000 вакансий при старте.

Запуск: `./scripts/run-with-gc-log.sh loadtest <метка>` (jar + `-Xms512m -Xmx512m -XX:+UseG1GC -Xlog:gc*`).

### JMeter

План `jmeter/vacancy-load.jmx`: группа **Readers** (20 потоков: `/answer` с пагинацией,
фильтрами и поиском, `/api/stats`, `/api/vacancies/top`, `/api/vacancies/{id}`) и группа
**Parsers** (3 потока: `POST /api/parse/run-sync` против stub, пауза 500 мс).
Запуск: `./scripts/run-jmeter.sh <метка> [threads] [duration]` — CLI-режим, на выходе
`results.jtl` (CSV) и HTML-отчёт `report/index.html`.

### VisualVM

Снятые артефакты: Monitor, CPU Sampler, thread dump, heap dump (скриншоты ниже).

CPU Sampler (горячие потоки) и Thread Dump под нагрузкой:

![VisualVM CPU Sampler](screenshots/visualvm-sampler.png)

![VisualVM Thread Dump](screenshots/visualvm-threads.png)

### JMH

`src/test/java/.../benchmark/ParsingImplementationsBenchmark.java`: обработка пачки
RSS-элементов (повторный разбор зарплаты `SalaryParser` + слияние с деталями) тремя
реализациями — `for`, `Stream`, `parallelStream`; размеры пачки 20 / 200 / 2000.
Запуск: `./scripts/run-jmh.sh <метка>`.

**Результаты JMH (до оптимизации):**

| Реализация | batchSize | Среднее, мкс/оп | Погрешность |
|---|---:|---:|---:|
| for | 20 | 15,0 | ± 0,2 |
| for | 200 | 139,8 | ± 3,1 |
| for | 2000 | 1302,5 | ± 36,8 |
| Stream | 20 | 15,7 | ± 0,4 |
| Stream | 200 | 155,7 | ± 3,2 |
| Stream | 2000 | 1265,4 | ± 52,1 |
| parallelStream | 20 | 7,9 | ± 0,3 |
| parallelStream | 200 | 35,5 | ± 1,7 |
| parallelStream | 2000 | 243,7 | ± 11,3 |

Вывод: на CPU-ёмкой поэлементной обработке (разбор зарплаты + слияние с деталями)
`parallelStream` выигрывает уже на пачке из 20 элементов (~2x) и даёт ~5,3x на 2000
элементах за счёт утилизации всех ядер. `for` и `Stream` практически идентичны —
накладные расходы стрима на простых операциях пренебрежимы. Для пачек ≤ 20 в
реальном парсере (ограничение `max-details=20`) выигрыш параллелизма невелик и
съедается координацией, поэтому в горячем пути запросов parallelStream был убран
(см. шаг 4), а для парсинга оставлен режим виртуальных потоков.

## 4. Шаг 3. Анализ памяти и GC

Условия: `-Xms512m -Xmx512m -XX:+UseG1GC -Xlog:gc*`, профиль `loadtest`
(10 000 вакансий в H2), нагрузка JMeter 20 читателей + 3 парсера, 120 с.
Сводки: `scripts/gc-summary.py`, логи `logs/gc-before.log`, `logs/gc-after.log`.

| Показатель | До | После |
|---|---:|---:|
| Young GC (пауз) | 2570 | 3080 |
| Full GC (пауз) | **115** | **1** |
| Remark / Cleanup | 308 / 306 | 14 / 14 |
| Суммарное время пауз | **31,6 с** | **7,3 с** |
| Максимальная пауза | 64,5 мс | 48,2 мс |
| Обработано запросов за прогон | 44 887 | 98 205 |

До оптимизации каждый HTTP-запрос материализовал всю таблицу (10 000 сущностей),
что давало огромный allocation rate: heap «пила» от ~7 МБ до 227 МБ между сборками,
G1 не успевал эвакуировать регионы и срывался в **Full GC** (115 раз за ~3 минуты).
После оптимизации на запрос загружается только страница (≤ 20 строк): Full GC исчез,
суммарные паузы упали в 4,3 раза при вдвое большем числе обработанных запросов.

Кто занимает память (jcmd GC.class_histogram под нагрузкой, `docs/class-histogram-*.txt`):

- **До**: 76 102 экземпляров `Vacancy` (6,7 МБ) при 10 000 строк в таблице —
  ~7,6x дублирование из-за параллельных `findAll()`; 304 532 `Instant`,
  130 767 `Double`, ~42 700 записей Hibernate persistence context.
- **После**: `Vacancy` не входит даже в топ-17 классов; в топе — буферы H2
  и строки ответов. Количество потоков `ForkJoinPool.commonPool` под нагрузкой:
  15 → 0 (parallelStream убран из пути запроса).

Thread dumps под нагрузкой: `docs/threaddump-before.txt`, `docs/threaddump-after.txt`;
heap dump после оптимизации: `logs/heapdump-after.hprof` (анализ в VisualVM).

VisualVM Monitor под нагрузкой («пила» heap — young-GC, CPU, потоки) и Heap Dump
(сводка кучи, лидер по размеру — `byte[]`):

![VisualVM Monitor](screenshots/visualvm-monitor.png)

![VisualVM Heap Dump](screenshots/visualvm-heap.png)

## 5. Шаг 4. Найденные и исправленные проблемы

### 5.1. Полная материализация таблицы на каждый запрос (главная деградация)

**Было**: `VacancyQueryService.find()` и `findTop()` вызывали `repository.findAll()`,
затем фильтровали, сортировали и пагинировали в памяти через `parallelStream`.
`StatsService.computeStats()` тоже читал всю таблицу и гонял по ней четыре
`parallelStream`. При 10 000 строк и 20 параллельных читателях это давало
76 тыс. живых сущностей в heap и 115 Full GC за прогон.

**Стало**:
- `VacancyRepository.search(...)` — JPQL-запрос с фильтрами (city, minSalary, search)
  и `Pageable`: фильтрация, сортировка (`ORDER BY ... NULLS LAST`, для зарплаты —
  `COALESCE(CASE ... GREATEST ... END, sentinel)`) и пагинация
  (`OFFSET ... FETCH FIRST ... ROWS ONLY`) выполняются в БД;
- `findTop()` — `findTopByPublishedAt(Pageable)` с `ORDER BY publishedAt DESC NULLS LAST`;
- `StatsService` — агрегаты в БД: `GROUP BY TRIM(city/company)`, нативный
  `COUNT/AVG/MIN/MAX` по эффективной зарплате; в память грузится только колонка
  `keySkills` (проекция) для разбиения навыков по запятым. Кэш под
  `ReentrantReadWriteLock` сохранён.

Эффективная зарплата `max(salaryFrom, salaryTo)` и семантика «без зарплаты — в конец
списка / не проходит minSalary» сохранены; поведение покрыто тестами
`VacancyQueryServiceTest` (8 тестов) и `StatsServiceTest` (3 теста).

### 5.2. N+1 запросы

Проверено: upsert в `VacancyIngestionService.saveAll` уже батчевый — один
`findAllByExternalIdIn(...)` на пачку вместо `findByExternalId` на каждую вакансию,
запись через `saveAll` с `hibernate.jdbc.batch_size=50`. N+1 отсутствует by design;
в отчётных SQL-логах видно один SELECT существующих + пакетные INSERT/UPDATE.
Дополнительная оптимизация не потребовалась.

### 5.3. Индексы

В `Vacancy` уже объявлены `idx_vacancies_city`, `idx_vacancies_published_at`,
`idx_vacancies_company` и unique-индекс по `external_id`. До оптимизации они
**не использовались**, потому что все запросы были `findAll()`. После переноса
фильтрации/сортировки в БД индексы по city и published_at работают по назначению
(сортировка `publishedAt` и фильтр `city`). Поиск `LIKE '%text%'` индексы не
использует в принципе — это осознанное ограничение текстового поиска.

### 5.4. Частые аллокации

Устранены вместе с 5.1: больше не создаются 10 000 сущностей + DTO + lowercase-копии
строк на каждый запрос. Подтверждение — гистограммы классов (раздел 4) и падение
allocation rate по GC-логу.

### 5.5. Синхронизация потоков

- `parallelStream` в `VacancyQueryService`/`StatsService` использовал общий
  `ForkJoinPool.commonPool`: 15 воркеров под нагрузкой, конкуренция с парсингом.
  Убран из пути запросов (работа выполняется в БД).
- `synchronized evictOldJobs()` в `ParseJobService` и `ReentrantReadWriteLock` кэша
  статистики оставлены: критические секции короткие (обрезка истории до 50 задач,
  чтение/инвалидация ссылки на кэш), по thread dump'ам блокировок не видно —
  узким местом не являются.
- Бounded-очередь `ParseTaskQueue` (ReentrantLock + Condition) и `Semaphore`
  ограничения параллелизма деталей — штатные механизмы backpressure, не менялись.

## 6. Шаг 5. OpenTelemetry + Jaeger

Зависимости: `micrometer-tracing-bridge-otel`, `opentelemetry-exporter-otlp`.
Экспорт OTLP HTTP в Jaeger (`management.otlp.tracing.endpoint=http://localhost:4318/v1/traces`,
sampling 1.0). Jaeger поднимается в `infra/docker-compose.yml` (`COLLECTOR_OTLP_ENABLED=true`),
UI — http://localhost:16686.

Ручные span'ы этапов парсинга в `ParseJobService.runJob`:

- `parse.job` — вся задача (теги jobId, query, pages);
- `parse.rss-fetch-and-parse` — загрузка и разбор RSS-страниц;
- `parse.details-load` — дочитывание деталей (тег mode: virtual/platform/structured);
- `parse.merge` — слияние RSS и деталей;
- `parse.db-save` — upsert в БД.

Трейс-контекст пробрасывается из HTTP-потока в очередь (`ContextSnapshot` в `submit`)
и в пул `hhParserExecutor` (`fetchRssPages`), поэтому span'ы задачи связаны с исходным
HTTP-запросом. TraceId/spanId добавлены в логи (`logging.pattern.correlation`).

Проверено на работающем стенде (`docker compose up -d`, Jaeger принимает OTLP):

- Prometheus скребёт `/actuator/prometheus`, таргет `vacancy-parser` — **UP**;
  метрика `parse_success_total` доступна в Prometheus.
- Jaeger зарегистрировал сервис `vacancy-parser` и хранит трейсы парсинга.
- Проброс контекста подтверждён: span'ы задачи вложены в HTTP-запрос.
  Реальный трейс `POST /api/parse/run-sync` (traceID `0fbd9f23df0dce09…`):

  ```text
  http post /api/parse/run-sync    10.4 ms
  └─ parse.job                      9.0 ms
     ├─ parse.rss-fetch-and-parse   3.0 ms
     ├─ parse.details-load          3.9 ms
     ├─ parse.merge                 0.0 ms
     └─ parse.db-save               2.0 ms
  ```

- Диаграмма выполнения запроса (waterfall этапов) — в Jaeger UI
  http://localhost:16686, сервис `vacancy-parser`, операция `parse.job`;
  скриншот — `docs/screenshots/jaeger.png`.

Jaeger: поиск трейсов `parse.job` (20 трейсов, по 6 спанов на запрос):

![Jaeger traces](screenshots/jaeger.png)

## 7. Итоги: до / после

Одинаковые условия: профиль `loadtest` (stub hh.ru, 10 000 вакансий),
JMeter 20 читателей + 3 парсера, 120 с, `-Xms512m -Xmx512m -XX:+UseG1GC`.
Полные таблицы: `docs/jmeter-before-summary.md`, `docs/jmeter-after-summary.md`;
HTML-отчёты: `jmeter/results/{before,after}/report/index.html`.

| Метрика | До | После | Изменение |
|---|---:|---:|---|
| Throughput общий, запросов/с | 374 | 819 | **2,2x** |
| Обработано запросов (0 ошибок) | 44 887 | 98 205 | 2,2x |
| /answer (page), avg / p95, мс | 63 / 122 | 15 / 31 | **4,2x / 3,9x** |
| /answer (filter+sort), avg / p95, мс | 62 / 121 | 30 / 47 | 2,1x / 2,6x |
| /answer (search), avg / p95, мс | 73 / 133 | 69 / 88 | 1,1x / 1,5x |
| /api/stats, avg / p95, мс | 29 / 114 | 12 / 58 | 2,4x / 2,0x |
| /api/vacancies/top, avg / p95, мс | 64 / 115 | 8 / 18 | **8x / 6,4x** |
| /api/vacancies/{id}, avg / p95, мс | 21 / 46 | 7 / 17 | 3x / 2,7x |
| POST /api/parse/run-sync, avg, мс | 73 | 27 | 2,7x |
| Full GC за прогон | 115 | 1 | **−99%** |
| Суммарные паузы GC, с | 31,6 | 7,3 | **−77%** |
| Живых сущностей Vacancy в heap под нагрузкой | 76 102 | < топа гистограммы | — |

Поиск `search` улучшился скромнее остальных: `LIKE '%...%'` не может использовать
индексы и сканирует таблицу, но теперь сканирование выполняется в БД без
материализации сущностей в JVM.

## 8. Артефакты

- `jmeter/results/before|after/report/index.html` — HTML-отчёты JMeter;
- `jmh/results-before.json`, `jmh/console-before.txt` — JMH;
- `logs/gc-before.log`, `logs/gc-after.log` — логи GC (локально, в git не входят);
- `docs/screenshots/` — скриншоты Grafana, VisualVM, Jaeger;
- `docs/threaddump-actuator.json` — thread dump через `/actuator/threaddump`;
- `docs/presentation.html` — презентация;
- `infra/grafana/dashboards/vacancy-parser.json` — дашборд Grafana.

## 9. Интерпретация thread dump и HTTP-метрик (Actuator)

Эндпоинты открыты: `management.endpoints.web.exposure.include=health,info,metrics,prometheus,threaddump,heapdump`.

**Thread dump** (`GET /actuator/threaddump`, снимок под нагрузкой, `docs/threaddump-actuator.json`):
83 потока; состояния `RUNNABLE=34, WAITING=28, TIMED_WAITING=21`, **BLOCKED=0** —
блокировок на мониторах нет, синхронизация не является узким местом.
По именам видны пулы: `hh-parser-*` (4, загрузка RSS), `http-nio-8080-exec-*` (12,
обработчики запросов), `parse-orchestrator` (1, потребитель очереди),
`ForkJoinPool.commonPool-worker-*` (14). WAITING/TIMED_WAITING — штатное ожидание
задач в очередях и keep-alive, а не contention.

**HTTP-метрики** (`http.server.requests`, percentile-histogram включён):
счётчик запросов и теги `uri`/`status`/`outcome` позволяют разобрать нагрузку по
эндпоинтам (`/api/parse/run-sync`, `/answer`, `/api/stats`, `/stub/...`).
Гистограмма даёт p50/p95/p99 latency по каждому URI (панели Grafana «HTTP RPS» и
«HTTP latency p95»). Рост `COUNT` при стабильном p95 под нагрузкой = деградации нет;
скачок p95 на `/api/parse/run-sync` в начале прогона — холодный старт пула и кэша.

## 10. Микросервисная архитектура и bounded contexts

Проект разделён на два сервиса с выделенными bounded contexts (monorepo, два
Maven-проекта):

| Сервис | Bounded context | Порт | Ответственность |
|---|---|---|---|
| `vacancy-parser` (ingestion) | Сбор и обогащение вакансий | 8080 | RSS/HTML-парсинг, пулы/виртуальные потоки, upsert в БД, очередь задач, планировщик |
| `query-service` | Выдача и аналитика | 8081 | пагинация/фильтры/сортировка, статистика, salary-ForkJoin, кэш статистики |

- Каждый контекст владеет своей моделью и API; общая БД H2 (file, `AUTO_SERVER=TRUE`)
  используется как интеграция: ingestion пишет, query читает (`ddl-auto=none`).
- Межсервисное взаимодействие: после коммита ingestion вызывает
  `POST query:8081/internal/stats/invalidate` (`QueryStatsClient` → `InternalStatsController`)
  для инвалидации кэша статистики — доменное событие через REST, вызов толерантен к
  недоступности query.
- Распределённый трейс проходит через оба сервиса (Jaeger, traceID `7d3e58d0a316…`):
  `vacancy-parser: http post /api/parse/run-sync → parse.job → parse.rss-fetch-and-parse /
  parse.details-load / parse.merge / parse.db-save → http post` →
  `vacancy-query: http post /internal/stats/invalidate`.
- Оба сервиса экспортируют метрики (Prometheus скребёт 8080 и 8081) и трейсы (OTLP→Jaeger).
- Запуск: `./scripts/run-with-gc-log.sh loadtest <метка>` (ingestion) и
  `./scripts/run-query.sh <метка>` (query). JMeter: чтение→8081, парсинг→8080.

## 11. Анализ алгоритмической сложности критических участков

- **`ConcurrentHashMap` вместо `synchronized Map`** (`ParseJobService.jobs`,
  `uniqueItems`, карты деталей в загрузчиках): чтение/запись O(1) в среднем,
  без глобальной блокировки — параллельные читатели не сериализуются, в отличие от
  `Collections.synchronizedMap`, где каждый доступ берёт один монитор.
  Пример: `jobs.put/get` из HTTP-потоков и orchestrator одновременно; thread dump
  подтверждает BLOCKED=0.
- **O(n) полный скан vs O(log n) индекс**: до оптимизации `findAll()` + фильтрация
  в памяти — O(n) на каждый запрос по всей таблице (n=10 000). После — фильтрация и
  сортировка в БД по индексам `city`, `published_at` (B-tree, поиск O(log n)),
  пагинация `OFFSET/FETCH` передаёт только страницу. Индексы объявлены в `Vacancy`
  (`@Index`), уникальный `external_id` даёт O(log n) upsert-поиск вместо O(n).
- **`LIKE '%text%'`** остаётся O(n) сканом (индекс не применим к ведущему `%`) —
  осознанное ограничение текстового поиска; выполняется в БД без материализации в JVM.
- **parallelStream vs for/Stream** (JMH): на CPU-ёмкой поэлементной обработке
  parallelStream даёт ~5,3x на 2000 элементов за счёт утилизации ядер, но в пути
  HTTP-запроса убран (общий commonPool, конкуренция) — работа перенесена в БД.
- **ForkJoinPool + RecursiveTask** (salary-статистика): divide-and-conquer O(n) с
  параллельным сведением, порог 128 — баланс между параллелизмом и накладными расходами.

## 12. Соответствие критериям оценивания

| Критерий | Макс | Покрытие |
|---|---|---|
| Actuator + обзор метрик, thread dump и HTTP-запросы | 5 | §2, §9: health/info/metrics, `/actuator/threaddump` + интерпретация, `http.server.requests` |
| Prometheus + Grafana, JMeter throughput/latency, транзакции, индексы | 7 | §2, §3, §5: registry+дашборд, JMeter before/after, `@Transactional`, `@Index` |
| Кастомные метрики, JMH, анализ GC, графики Grafana | 12 | §2, §3, §4: счётчики+гистограмма, JMH, GC-анализ, скриншоты |
| OTel-трейсинг+логирование, анализ сложности, микросервисы/bounded contexts | 16 | §6, §10, §11: OTel+Jaeger+traceId, два сервиса, анализ сложности |