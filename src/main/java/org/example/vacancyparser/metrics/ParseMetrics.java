package org.example.vacancyparser.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
public class ParseMetrics {

    private final MeterRegistry registry;

    public ParseMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    public void recordParse(String mode, boolean success, Duration duration) {
        String status = success ? "success" : "failed";
        Counter.builder(success ? "parse.success.total" : "parse.errors.total")
                .tag("mode", mode)
                .description(success ? "Успешные парсинги" : "Ошибочные парсинги")
                .register(registry)
                .increment();

        Timer.builder("parse.duration")
                .tag("mode", mode)
                .tag("status", status)
                .description("Время выполнения парсинга")
                .publishPercentiles(0.5, 0.95, 0.99)
                .publishPercentileHistogram()
                .register(registry)
                .record(duration);
    }

    public void recordSaved(int created, int updated) {
        if (created > 0) {
            savedCounter("created").increment(created);
        }
        if (updated > 0) {
            savedCounter("updated").increment(updated);
        }
    }

    private Counter savedCounter(String operation) {
        return Counter.builder("vacancies.saved.total")
                .tag("operation", operation)
                .description("Записи, сохранённые в базу данных")
                .register(registry);
    }
}