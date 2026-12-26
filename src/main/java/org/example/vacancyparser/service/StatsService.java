package org.example.vacancyparser.service;

import lombok.RequiredArgsConstructor;
import org.example.vacancyparser.dto.StatsResponse;
import org.example.vacancyparser.repository.VacancyRepository;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class StatsService {

    private static final int TOP_LIMIT = 10;

    private final VacancyRepository repository;

    private final ReentrantReadWriteLock cacheLock = new ReentrantReadWriteLock();
    private volatile StatsResponse cachedStats;

    public StatsResponse getStats() {
        StatsResponse snapshot = cachedStats;
        if (snapshot != null) {
            return snapshot;
        }

        cacheLock.readLock().lock();
        try {
            if (cachedStats != null) {
                return cachedStats;
            }
        } finally {
            cacheLock.readLock().unlock();
        }

        StatsResponse computed = computeStats();

        cacheLock.writeLock().lock();
        try {
            if (cachedStats == null) {
                cachedStats = computed;
            }
            return cachedStats;
        } finally {
            cacheLock.writeLock().unlock();
        }
    }

    public void invalidate() {
        cacheLock.writeLock().lock();
        try {
            cachedStats = null;
        } finally {
            cacheLock.writeLock().unlock();
        }
    }

    private StatsResponse computeStats() {
        long total = repository.count();

        Map<String, Long> byCity = toCountMap(repository.countGroupByCity());
        Map<String, Long> byCompany = toCountMap(repository.countGroupByCompany());

        List<Object[]> summaryRows = repository.salarySummary();
        Object[] summary = summaryRows.isEmpty() ? new Object[]{0L, null, null, null} : summaryRows.get(0);
        long salaryCount = ((Number) summary[0]).longValue();
        StatsResponse.SalaryStats salaryStats = new StatsResponse.SalaryStats(
                salaryCount,
                salaryCount == 0 ? 0.0 : round(((Number) summary[1]).doubleValue()),
                salaryCount == 0 ? 0.0 : ((Number) summary[2]).doubleValue(),
                salaryCount == 0 ? 0.0 : ((Number) summary[3]).doubleValue()
        );

        Map<String, Long> bySkill = new HashMap<>();
        for (String skills : repository.allKeySkills()) {
            for (String skill : skills.split(",")) {
                String trimmed = skill.trim();
                if (!trimmed.isEmpty()) {
                    bySkill.merge(trimmed, 1L, Long::sum);
                }
            }
        }

        List<StatsResponse.SkillCount> topSkills = bySkill.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .limit(TOP_LIMIT)
                .map(entry -> new StatsResponse.SkillCount(entry.getKey(), entry.getValue()))
                .toList();

        return new StatsResponse(
                total,
                topN(byCity, TOP_LIMIT),
                topN(byCompany, TOP_LIMIT),
                salaryStats,
                topSkills
        );
    }

    private static Map<String, Long> toCountMap(List<Object[]> rows) {
        Map<String, Long> result = new HashMap<>();
        for (Object[] row : rows) {
            result.put((String) row[0], ((Number) row[1]).longValue());
        }
        return result;
    }

    private static Map<String, Long> topN(Map<String, Long> source, int limit) {
        return source.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed()
                        .thenComparing(Map.Entry.comparingByKey(Comparator.naturalOrder())))
                .limit(limit)
                .collect(Collectors.toMap(
                        Map.Entry::getKey,
                        Map.Entry::getValue,
                        (left, right) -> left,
                        LinkedHashMap::new));
    }

    private static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
