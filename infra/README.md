# Стенд мониторинга: Prometheus + Grafana + Jaeger

## 1. Установка Docker (Fedora 45, выполняется один раз, нужен пароль sudo)

Выполните в своём терминале:

```bash
sudo dnf -y install dnf-plugins-core
sudo dnf config-manager addrepo --from-repofile=https://download.docker.com/linux/fedora/docker-ce.repo
sudo dnf -y install docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin
sudo systemctl enable --now docker
sudo usermod -aG docker "$USER"
```

После `usermod` выйдите из сеанса и войдите снова (или выполните `newgrp docker`),
чтобы запускать docker без sudo. Проверка: `docker run --rm hello-world`.

## 2. Запуск стенда

```bash
cd infra
docker compose up -d
```

| Сервис | Адрес | Назначение |
|---|---|---|
| Prometheus | http://localhost:9090 | сбор метрик с приложения (`/actuator/prometheus`, интервал 5 с) |
| Grafana | http://localhost:3000 | дашборд «Vacancy Parser — Performance» (admin/admin, анонимный доступ включён) |
| Jaeger UI | http://localhost:16686 | распределённый трейсинг (OTLP: gRPC 4317, HTTP 4318) |

Prometheus ходит в приложение на хосте через `host.docker.internal:8080`
(Linux `host-gateway`), поэтому приложение должно быть запущено на порту 8080.

Дашборд и источники данных подхватываются автоматически через provisioning
(`grafana/provisioning`), вручную ничего импортировать не нужно.

## 3. Запуск приложения для стенда

Обычный режим (живой hh.ru):

```bash
./mvnw spring-boot:run
```

Режим нагрузочного тестирования (локальный stub hh.ru, 10 000 вакансий в БД):

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=loadtest
```

С метриками и GC-логом (см. `scripts/run-with-gc-log.sh`):

```bash
./scripts/run-with-gc-log.sh loadtest
```

## 4. Проверка

```bash
curl -s http://localhost:8080/actuator/prometheus | grep parse_
curl -s "http://localhost:9090/api/v1/query?query=parse_success_total"
```

В Grafana откройте дашборд «Vacancy Parser — Performance»: время парсинга
(p50/p95/p99), успешные/ошибочные парсинги, записи в БД, HTTP RPS и latency,
heap, GC, CPU, пул потоков.

## 5. Остановка

```bash
cd infra
docker compose down
```