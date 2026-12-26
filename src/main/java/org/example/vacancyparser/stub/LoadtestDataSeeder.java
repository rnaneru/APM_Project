package org.example.vacancyparser.stub;

import lombok.extern.slf4j.Slf4j;
import org.example.vacancyparser.hh.ParsedVacancy;
import org.example.vacancyparser.repository.VacancyRepository;
import org.example.vacancyparser.service.VacancyIngestionService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
@Profile("loadtest")
@Slf4j
public class LoadtestDataSeeder {

    private static final long SEED_ID_BASE = 900_000_000L;
    private static final int BATCH_SIZE = 500;

    private final VacancyRepository repository;
    private final VacancyIngestionService ingestionService;
    private final int seedCount;

    public LoadtestDataSeeder(VacancyRepository repository,
                              VacancyIngestionService ingestionService,
                              @Value("${app.loadtest.seed-count:10000}") int seedCount) {
        this.repository = repository;
        this.ingestionService = ingestionService;
        this.seedCount = seedCount;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void seed() {
        long existing = repository.count();
        if (existing >= seedCount) {
            log.info("Loadtest-сидирование пропущено: в базе уже {} вакансий", existing);
            return;
        }

        long start = System.currentTimeMillis();
        List<ParsedVacancy> batch = new ArrayList<>(BATCH_SIZE);
        int total = 0;
        for (long i = existing; i < seedCount; i++) {
            long id = SEED_ID_BASE + i;
            batch.add(StubVacancyData.toParsedVacancy(StubVacancyData.of(id),
                    "https://hh.ru/vacancy/" + id));
            if (batch.size() == BATCH_SIZE) {
                ingestionService.saveAll(batch);
                total += batch.size();
                batch.clear();
            }
        }
        if (!batch.isEmpty()) {
            ingestionService.saveAll(batch);
            total += batch.size();
        }
        log.info("Loadtest-сидирование завершено: {} вакансий за {} мс", total, System.currentTimeMillis() - start);
    }
}