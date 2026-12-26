# Профилирование vacancy-parser в VisualVM

VisualVM скачан в `tools/visualvm_2110/`. Если каталога нет, скачайте и распакуйте:

```bash
curl -sSL -o tools/visualvm_2110.zip \
  https://github.com/visualvm/visualvm.src/releases/download/2.1.10/visualvm_2110.zip
unzip -q tools/visualvm_2110.zip -d tools
```

## 1. Запуск

```bash
# приложение (в отдельном терминале), с фиксированным heap и GC-логом:
./scripts/run-with-gc-log.sh loadtest before

# VisualVM:
./tools/visualvm_2110/bin/visualvm --jdkhome "$JAVA_HOME"
```

Если `JAVA_HOME` не задан, VisualVM найдёт JDK сам; при проблемах укажите путь к JDK 21+:
`--jdkhome /usr/lib/jvm/java-21-openjdk` (или ваш путь).

В левой панели «Applications» появится процесс `org.example.vacancyparser.VacancyParserApplication`
(или `vacancy-parser-1.0.0.jar`) — откройте его двойным щелчком.

## 2. Что снять во время нагрузки JMeter

Запустите нагрузку параллельно:

```bash
./scripts/run-jmeter.sh before 20 120
```

### Monitor (вкладка Monitor)
- Скриншоты **CPU**, **Heap**, **Threads** во время прогона.
- Кнопка **Perform GC** — принудительная сборка; сравните heap до/после.
- Обратите внимание на частоту «пилы» heap — это частота young-GC.

### Sampler (вкладка Sampler → CPU)
- Нажмите **CPU**, дайте поработать 30–60 с под нагрузкой, затем **Snapshot**.
- Ожидаемые горячие точки до оптимизации:
  - `VacancyQueryService.find` / `buildFilter` / `containsIgnoreCase` — фильтрация всей таблицы в памяти;
  - `StatsService.computeStats` — четыре `parallelStream` по всем сущностям;
  - `Hibernate findAll` — загрузка всех строк на каждый запрос;
  - `ForkJoinPool`-воркеры — параллельные стримы на мелких коллекциях.
- Сохраните snapshot (`Save As…`) в `docs/screenshots/`.

### Threads (вкладка Threads)
- **Thread Dump** — снимите дамп под нагрузкой и в покое.
- Что искать:
  - `hh-parser-*` — пул загрузки RSS;
  - `parse-orchestrator` — единственный потребитель очереди;
  - виртуальные потоки деталей (режим `virtual`);
  - `ForkJoinPool.commonPool-worker-*` — parallelStream;
  - состояния BLOCKED/WAITING на мониторах (`synchronized evictOldJobs`, `ReentrantReadWriteLock` кэша статистики).
- Сохраните дамп в `docs/threaddump-before.txt`.

### Heap Dump
- Кнопка **Heap Dump** на вкладке Monitor (или правой кнопкой по процессу → Heap Dump).
- Откройте дамп, вкладка **Classes** — сортировка по размеру:
  - ожидаемые лидеры до оптимизации: `char[]`/`byte[]`/`String` (тексты вакансий),
    `org.example.vacancyparser.domain.Vacancy`, `VacancyDto`, элементы `ArrayList`;
  - найдите `Vacancy` → правой кнопкой «Show in Instances View» → посмотрите, кто держит ссылки
    (локальные переменные потоков HTTP-запросов).
- Сохраните дамп в `logs/heapdump-before.hprof` (в git не попадает, каталог `logs/` игнорируется).

## 3. Повтор после оптимизации

Повторите те же шаги с меткой `after` (`run-with-gc-log.sh loadtest after`,
`run-jmeter.sh after 20 120`) и сравните:
- CPU-время `VacancyQueryService`/`StatsService` в Sampler;
- размер и «пилу» heap;
- количество живых объектов `Vacancy`/`VacancyDto` в heap dump;
- частоту GC по `logs/gc-before.log` и `logs/gc-after.log`.

Скриншоты складывайте в `docs/screenshots/` — они войдут в презентацию и отчёт.