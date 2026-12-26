package org.example.vacancyparser.service;

import org.example.vacancyparser.domain.Vacancy;
import org.example.vacancyparser.dto.StatsResponse;
import org.example.vacancyparser.repository.VacancyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
class StatsServiceTest {

    @Autowired
    private VacancyRepository repository;

    private StatsService service;

    @BeforeEach
    void setUp() {
        service = new StatsService(repository);
        repository.deleteAll();

        save("1", "Москва", "ООО Ромашка", 200_000.0, 300_000.0, "Java, Spring Boot");
        save("2", " Москва ", "ООО Ромашка", 100_000.0, null, "Java");
        save("3", "Казань", "АО ТехноСфера", null, 150_000.0, "Python, SQL");
        save("4", "Казань", "АО ТехноСфера", null, null, null);
    }

    private void save(String externalId, String city, String company,
                      Double salaryFrom, Double salaryTo, String keySkills) {
        Vacancy vacancy = new Vacancy();
        vacancy.setExternalId(externalId);
        vacancy.setTitle("Вакансия " + externalId);
        vacancy.setCompany(company);
        vacancy.setCity(city);
        vacancy.setSalaryFrom(salaryFrom);
        vacancy.setSalaryTo(salaryTo);
        vacancy.setKeySkills(keySkills);
        vacancy.setUrl("https://hh.ru/vacancy/" + externalId);
        vacancy.setSource("hh.ru");
        Instant now = Instant.now();
        vacancy.setCreatedAt(now);
        vacancy.setUpdatedAt(now);
        vacancy.setFetchedAt(now);
        repository.save(vacancy);
    }

    @Test
    void aggregatesCitiesCompaniesAndSalaries() {
        StatsResponse stats = service.getStats();

        assertThat(stats.totalVacancies()).isEqualTo(4);
        assertThat(stats.byCity()).containsEntry("Москва", 2L).containsEntry("Казань", 2L);
        assertThat(stats.topCompanies()).containsEntry("ООО Ромашка", 2L).containsEntry("АО ТехноСфера", 2L);

        assertThat(stats.salary().withSalary()).isEqualTo(3);
        assertThat(stats.salary().min()).isEqualTo(100_000.0);
        assertThat(stats.salary().max()).isEqualTo(300_000.0);
        assertThat(stats.salary().average()).isEqualTo(183_333.33);
    }

    @Test
    void countsSkillsWithTrimAndSplit() {
        StatsResponse stats = service.getStats();
        assertThat(stats.topSkills())
                .anySatisfy(skill -> {
                    assertThat(skill.skill()).isEqualTo("Java");
                    assertThat(skill.count()).isEqualTo(2);
                })
                .anySatisfy(skill -> {
                    assertThat(skill.skill()).isEqualTo("Spring Boot");
                    assertThat(skill.count()).isEqualTo(1);
                });
    }

    @Test
    void cacheIsInvalidatedExplicitly() {
        StatsResponse first = service.getStats();
        assertThat(first.totalVacancies()).isEqualTo(4);

        save("5", "Тюмень", "ООО Новая", 500_000.0, null, "Go");
        assertThat(service.getStats().totalVacancies()).isEqualTo(4);

        service.invalidate();
        assertThat(service.getStats().totalVacancies()).isEqualTo(5);
    }
}