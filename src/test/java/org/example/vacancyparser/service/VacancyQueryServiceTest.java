package org.example.vacancyparser.service;

import org.example.vacancyparser.domain.Vacancy;
import org.example.vacancyparser.dto.PageResponse;
import org.example.vacancyparser.dto.VacancyDto;
import org.example.vacancyparser.dto.VacancyQuery;
import org.example.vacancyparser.repository.VacancyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
class VacancyQueryServiceTest {

    @Autowired
    private VacancyRepository repository;

    private VacancyQueryService service;

    @BeforeEach
    void setUp() {
        service = new VacancyQueryService(repository);
        repository.deleteAll();

        save("1", "Java-разработчик", "ООО Ромашка", "Москва", 200_000.0, 300_000.0,
                "Spring Boot", Instant.parse("2026-12-10T10:00:00Z"));
        save("2", "python-разработчик", "АО ТехноСфера", "Санкт-Петербург", 100_000.0, null,
                "Django", Instant.parse("2026-12-12T10:00:00Z"));
        save("3", "DevOps-инженер", "ООО Ромашка", "москва", null, 150_000.0,
                "Kubernetes", Instant.parse("2026-12-11T10:00:00Z"));
        save("4", "QA-инженер", "ООО ДатаЛаб", "Казань", null, null,
                "Selenium", Instant.parse("2026-12-13T10:00:00Z"));
        save("5", "Team Lead Java", "ПАО БанкПроект", "Москва", 400_000.0, 500_000.0,
                "Java, Архитектура", null);
    }

    private void save(String externalId, String title, String company, String city,
                      Double salaryFrom, Double salaryTo, String keySkills, Instant publishedAt) {
        Vacancy vacancy = new Vacancy();
        vacancy.setExternalId(externalId);
        vacancy.setTitle(title);
        vacancy.setCompany(company);
        vacancy.setCity(city);
        vacancy.setSalaryFrom(salaryFrom);
        vacancy.setSalaryTo(salaryTo);
        vacancy.setSalaryCurrency(salaryFrom != null || salaryTo != null ? "RUB" : null);
        vacancy.setKeySkills(keySkills);
        vacancy.setRequirements("Опыт разработки");
        vacancy.setDescription("Описание вакансии");
        vacancy.setPublishedAt(publishedAt);
        vacancy.setUrl("https://hh.ru/vacancy/" + externalId);
        vacancy.setSource("hh.ru");
        Instant now = Instant.now();
        vacancy.setCreatedAt(now);
        vacancy.setUpdatedAt(now);
        vacancy.setFetchedAt(now);
        repository.save(vacancy);
    }

    private static VacancyQuery query(int page, int size, String sort, String direction,
                                      String city, Double minSalary, String search) {
        return new VacancyQuery(page, size, sort, direction, city, minSalary, search);
    }

    @Test
    void paginatesAndCountsTotal() {
        PageResponse<VacancyDto> first = service.find(query(0, 2, "title", "asc", null, null, null));
        PageResponse<VacancyDto> second = service.find(query(1, 2, "title", "asc", null, null, null));

        assertThat(first.totalElements()).isEqualTo(5);
        assertThat(first.content()).hasSize(2);
        assertThat(second.content()).hasSize(2);
        assertThat(first.content().get(0).title()).isEqualTo("DevOps-инженер");
        assertThat(second.content().get(1).title()).isEqualTo("QA-инженер");
    }

    @Test
    void filtersByCityCaseInsensitiveSubstring() {
        PageResponse<VacancyDto> result = service.find(query(0, 20, null, null, "МОСК", null, null));
        assertThat(result.content()).extracting(VacancyDto::externalId)
                .containsExactlyInAnyOrder("1", "3", "5");
    }

    @Test
    void filtersByMinSalaryUsingEffectiveSalaryAndExcludesNulls() {
        PageResponse<VacancyDto> result = service.find(query(0, 20, null, null, null, 150_000.0, null));
        assertThat(result.content()).extracting(VacancyDto::externalId)
                .containsExactlyInAnyOrder("1", "3", "5");
    }

    @Test
    void searchesAcrossFieldsCaseInsensitive() {
        PageResponse<VacancyDto> bySkill = service.find(query(0, 20, null, null, null, null, "kuber"));
        assertThat(bySkill.content()).extracting(VacancyDto::externalId).containsExactly("3");

        PageResponse<VacancyDto> byCompany = service.find(query(0, 20, null, null, null, null, "ромашка"));
        assertThat(byCompany.content()).extracting(VacancyDto::externalId)
                .containsExactlyInAnyOrder("1", "3");
    }

    @Test
    void sortsBySalaryDescWithNullsLast() {
        PageResponse<VacancyDto> result = service.find(query(0, 20, "salary", "desc", null, null, null));
        assertThat(result.content()).extracting(VacancyDto::externalId)
                .containsExactly("5", "1", "3", "2", "4");
    }

    @Test
    void sortsBySalaryAscWithNullsLast() {
        PageResponse<VacancyDto> result = service.find(query(0, 20, "salary", "asc", null, null, null));
        assertThat(result.content()).extracting(VacancyDto::externalId)
                .containsExactly("2", "3", "1", "5", "4");
    }

    @Test
    void sortsByPublishedAtDescWithNullsLastByDefault() {
        PageResponse<VacancyDto> result = service.find(query(0, 20, null, null, null, null, null));
        assertThat(result.content()).extracting(VacancyDto::externalId)
                .containsExactly("4", "2", "3", "1", "5");
    }

    @Test
    void findTopReturnsLatestWithNullsLast() {
        List<VacancyDto> top = service.findTop(3);
        assertThat(top).extracting(VacancyDto::externalId).containsExactly("4", "2", "3");
    }
}