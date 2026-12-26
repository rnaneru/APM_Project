package org.example.vacancyparser.benchmark;

import org.example.vacancyparser.hh.HhRssItem;
import org.example.vacancyparser.hh.HhVacancyDetails;
import org.example.vacancyparser.hh.ParsedVacancy;
import org.example.vacancyparser.hh.SalaryParser;
import org.example.vacancyparser.stub.StubVacancyData;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@State(Scope.Thread)
@Warmup(iterations = 3, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(1)
public class ParsingImplementationsBenchmark {

    @Param({"20", "200", "2000"})
    int batchSize;

    private List<HhRssItem> items;
    private Map<String, HhVacancyDetails> details;

    @Setup
    public void setup() {
        items = new ArrayList<>(batchSize);
        details = new HashMap<>();
        for (int i = 0; i < batchSize; i++) {
            StubVacancyData.StubVacancy vacancy = StubVacancyData.of(100_000_000L + i);
            String externalId = String.valueOf(vacancy.id());
            items.add(new HhRssItem(
                    externalId, vacancy.title(), vacancy.company(), vacancy.city(),
                    vacancy.salaryRaw(), vacancy.salaryFrom(), vacancy.salaryTo(),
                    vacancy.salaryCurrency(), vacancy.publishedAt(),
                    "https://hh.ru/vacancy/" + externalId));
            details.put(externalId, new HhVacancyDetails(
                    vacancy.title(), vacancy.company(), vacancy.city(),
                    vacancy.salaryRaw(), vacancy.salaryFrom(), vacancy.salaryTo(),
                    vacancy.salaryCurrency(),
                    String.join("; ", vacancy.requirements()),
                    "Компания " + vacancy.company() + " ищет специалиста.",
                    String.join(", ", vacancy.skills()),
                    vacancy.publishedAt()));
        }
    }

    @Benchmark
    public List<ParsedVacancy> forLoop() {
        List<ParsedVacancy> result = new ArrayList<>(items.size());
        for (HhRssItem item : items) {
            result.add(process(item));
        }
        return result;
    }

    @Benchmark
    public List<ParsedVacancy> stream() {
        return items.stream()
                .map(this::process)
                .toList();
    }

    @Benchmark
    public List<ParsedVacancy> parallelStream() {
        return items.parallelStream()
                .map(this::process)
                .toList();
    }

    private ParsedVacancy process(HhRssItem item) {
        SalaryParser.Salary salary = SalaryParser.parse(item.salaryRaw());
        HhRssItem reparsed = new HhRssItem(
                item.externalId(), item.title(), item.company(), item.city(),
                item.salaryRaw(), salary.from(), salary.to(), salary.currency(),
                item.publishedAt(), item.url());
        return ParsedVacancy.fromRss(reparsed).withDetails(details.get(item.externalId()));
    }
}