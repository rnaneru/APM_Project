package org.example.vacancyparser.service;

import lombok.RequiredArgsConstructor;
import org.example.vacancyparser.domain.Vacancy;
import org.example.vacancyparser.dto.PageResponse;
import org.example.vacancyparser.dto.VacancyDto;
import org.example.vacancyparser.dto.VacancyQuery;
import org.example.vacancyparser.repository.VacancyRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.JpaSort;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class VacancyQueryService {

    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 200;

    private static final String EFFECTIVE_SALARY_JPQL =
            "CASE WHEN v.salaryFrom IS NOT NULL AND v.salaryTo IS NOT NULL "
                    + "THEN GREATEST(v.salaryFrom, v.salaryTo) "
                    + "WHEN v.salaryFrom IS NOT NULL THEN v.salaryFrom "
                    + "ELSE v.salaryTo END";

    private final VacancyRepository repository;

    public PageResponse<VacancyDto> find(VacancyQuery query) {
        int page = Math.max(0, query.page());
        int size = query.size() <= 0 ? DEFAULT_PAGE_SIZE : Math.min(query.size(), MAX_PAGE_SIZE);

        Page<Vacancy> result = repository.search(
                trimToNull(query.city()),
                query.minSalary(),
                trimToNull(query.search()),
                PageRequest.of(page, size, buildSort(query.sort(), query.direction())));

        List<VacancyDto> content = result.getContent().stream()
                .map(VacancyQueryService::toDto)
                .toList();
        return PageResponse.of(content, page, size, result.getTotalElements());
    }

    public List<VacancyDto> findTop(int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 1000));
        return repository.findTopByPublishedAt(PageRequest.of(0, safeLimit)).stream()
                .map(VacancyQueryService::toDto)
                .toList();
    }

    private static Sort buildSort(String sort, String direction) {
        String field = sort == null ? "publishedAt" : sort.trim();
        Sort.Direction dir = "asc".equalsIgnoreCase(direction) ? Sort.Direction.ASC : Sort.Direction.DESC;

        if ("salary".equals(field)) {
            // Сентинел вытесняет вакансии без зарплаты в конец при любом направлении.
            double sentinel = dir == Sort.Direction.ASC ? Double.MAX_VALUE : -Double.MAX_VALUE;
            return JpaSort.unsafe(dir, "COALESCE(" + EFFECTIVE_SALARY_JPQL + ", " + sentinel + ")");
        }

        Sort.Order order = switch (field) {
            case "title", "company", "city" ->
                    new Sort.Order(dir, field, Sort.NullHandling.NULLS_LAST).ignoreCase();
            case "createdAt" -> new Sort.Order(dir, "createdAt", Sort.NullHandling.NULLS_LAST);
            default -> new Sort.Order(dir, "publishedAt", Sort.NullHandling.NULLS_LAST);
        };
        return Sort.by(order);
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    public static VacancyDto toDto(Vacancy vacancy) {
        return new VacancyDto(
                vacancy.getId(),
                vacancy.getExternalId(),
                vacancy.getTitle(),
                vacancy.getCompany(),
                vacancy.getCity(),
                vacancy.getSalaryFrom(),
                vacancy.getSalaryTo(),
                vacancy.getSalaryCurrency(),
                vacancy.getSalaryRaw(),
                vacancy.getRequirements(),
                vacancy.getDescription(),
                vacancy.getKeySkills(),
                vacancy.getPublishedAt(),
                vacancy.getFetchedAt(),
                vacancy.getUrl(),
                vacancy.getSource()
        );
    }
}