package org.example.vacancyparser.repository;

import org.example.vacancyparser.domain.Vacancy;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface VacancyRepository extends JpaRepository<Vacancy, Long> {

    Optional<Vacancy> findByExternalId(String externalId);

    List<Vacancy> findAllByExternalIdIn(Collection<String> externalIds);

    long countByCity(String city);

    @Query("SELECT v FROM Vacancy v ORDER BY v.publishedAt DESC NULLS LAST")
    List<Vacancy> findTopByPublishedAt(Pageable pageable);

    @Query("SELECT v FROM Vacancy v WHERE "
            + "(:city IS NULL OR LOWER(v.city) LIKE LOWER(CONCAT('%', :city, '%'))) AND "
            + "(:minSalary IS NULL OR (CASE WHEN v.salaryFrom IS NOT NULL AND v.salaryTo IS NOT NULL "
            + "THEN GREATEST(v.salaryFrom, v.salaryTo) WHEN v.salaryFrom IS NOT NULL "
            + "THEN v.salaryFrom ELSE v.salaryTo END) >= :minSalary) AND "
            + "(:search IS NULL OR LOWER(v.title) LIKE LOWER(CONCAT('%', :search, '%')) "
            + "OR LOWER(v.company) LIKE LOWER(CONCAT('%', :search, '%')) "
            + "OR LOWER(v.requirements) LIKE LOWER(CONCAT('%', :search, '%')) "
            + "OR LOWER(v.keySkills) LIKE LOWER(CONCAT('%', :search, '%')))")
    Page<Vacancy> search(@Param("city") String city,
                         @Param("minSalary") Double minSalary,
                         @Param("search") String search,
                         Pageable pageable);

    @Query("SELECT TRIM(v.city), COUNT(v) FROM Vacancy v "
            + "WHERE v.city IS NOT NULL AND TRIM(v.city) <> '' GROUP BY TRIM(v.city)")
    List<Object[]> countGroupByCity();

    @Query("SELECT TRIM(v.company), COUNT(v) FROM Vacancy v "
            + "WHERE v.company IS NOT NULL AND TRIM(v.company) <> '' GROUP BY TRIM(v.company)")
    List<Object[]> countGroupByCompany();

    @Query(value = "SELECT COUNT(eff), AVG(eff), MIN(eff), MAX(eff) FROM ("
            + "SELECT CASE WHEN salary_from IS NOT NULL AND salary_to IS NOT NULL "
            + "THEN GREATEST(salary_from, salary_to) "
            + "WHEN salary_from IS NOT NULL THEN salary_from "
            + "ELSE salary_to END AS eff FROM vacancies) t "
            + "WHERE eff IS NOT NULL", nativeQuery = true)
    List<Object[]> salarySummary();

    @Query("SELECT v.keySkills FROM Vacancy v WHERE v.keySkills IS NOT NULL AND v.keySkills <> ''")
    List<String> allKeySkills();
}