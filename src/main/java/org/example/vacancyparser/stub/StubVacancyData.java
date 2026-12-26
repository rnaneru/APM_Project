package org.example.vacancyparser.stub;

import org.example.vacancyparser.hh.ParsedVacancy;
import org.example.vacancyparser.hh.SalaryParser;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

public final class StubVacancyData {

    private static final String[] TITLES = {
            "Java-разработчик", "Backend-разработчик", "Python-разработчик",
            "Frontend-разработчик", "DevOps-инженер", "QA-инженер",
            "Data-инженер", "Системный аналитик", "Team Lead Java", "Go-разработчик"
    };
    private static final String[] COMPANIES = {
            "ООО Ромашка", "АО ТехноСфера", "ООО ДатаЛаб", "ПАО БанкПроект",
            "ООО КлаудСервис", "ООО СофтДев", "АО РитейлГрупп", "ООО ФинТех"
    };
    private static final String[] CITIES = {
            "Москва", "Санкт-Петербург", "Новосибирск", "Екатеринбург",
            "Казань", "Нижний Новгород", "Тюмень", "Самара"
    };
    private static final String[] SKILLS = {
            "Java", "Spring Boot", "PostgreSQL", "Kafka", "Docker",
            "Kubernetes", "Python", "SQL", "Git", "Linux", "REST", "Многопоточность"
    };
    private static final String[] REQUIREMENTS = {
            "Опыт коммерческой разработки от 3 лет",
            "Уверенное знание Java и Spring Boot",
            "Опыт работы с PostgreSQL и SQL",
            "Понимание многопоточности и JVM",
            "Опыт работы с Kafka или RabbitMQ",
            "Знание Docker и Kubernetes",
            "Опыт написания unit- и интеграционных тестов",
            "Понимание REST API и микросервисов"
    };

    private static final Instant BASE_DATE = LocalDate.of(2026, 12, 1).atStartOfDay().toInstant(ZoneOffset.UTC);
    private static final DateTimeFormatter RSS_DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy", Locale.ROOT);

    private StubVacancyData() {
    }

    public record StubVacancy(
            long id,
            String title,
            String company,
            String city,
            String salaryRaw,
            Double salaryFrom,
            Double salaryTo,
            String salaryCurrency,
            List<String> skills,
            List<String> requirements,
            Instant publishedAt
    ) {
    }

    public static StubVacancy of(long id) {
        int idx = (int) Math.floorMod(id, Integer.MAX_VALUE);
        String title = TITLES[idx % TITLES.length];
        String company = COMPANIES[idx % COMPANIES.length];
        String city = CITIES[idx % CITIES.length];

        String salaryRaw;
        if (idx % 7 == 0) {
            salaryRaw = "не указан";
        } else {
            long from = 80_000 + (idx % 12) * 20_000L;
            long to = from + 60_000 + (idx % 5) * 20_000L;
            salaryRaw = "от " + formatNumber(from) + " до " + formatNumber(to) + " ₽";
        }
        SalaryParser.Salary salary = SalaryParser.parse(salaryRaw);

        List<String> skills = List.of(
                SKILLS[idx % SKILLS.length],
                SKILLS[(idx + 3) % SKILLS.length],
                SKILLS[(idx + 7) % SKILLS.length]);
        List<String> requirements = List.of(
                REQUIREMENTS[idx % REQUIREMENTS.length],
                REQUIREMENTS[(idx + 2) % REQUIREMENTS.length],
                REQUIREMENTS[(idx + 5) % REQUIREMENTS.length]);

        Instant publishedAt = BASE_DATE.plusSeconds((idx % 25) * 86_400L + (idx % 24) * 3_600L);

        return new StubVacancy(id, title, company, city, salaryRaw,
                salary.from(), salary.to(), salary.currency(), skills, requirements, publishedAt);
    }

    public static String rssDescription(StubVacancy vacancy) {
        String created = LocalDate.ofInstant(vacancy.publishedAt(), ZoneOffset.UTC).format(RSS_DATE);
        return "<p>Вакансия компании: " + vacancy.company() + "</p>"
                + "<p>Создана: " + created + "</p>"
                + "<p>Регион: " + vacancy.city() + "</p>"
                + "<p>Уровень дохода: " + vacancy.salaryRaw() + "</p>";
    }

    public static String detailHtml(StubVacancy vacancy) {
        StringBuilder skillsHtml = new StringBuilder();
        for (String skill : vacancy.skills()) {
            skillsHtml.append("<span data-qa=\"skills-element\">").append(skill).append("</span>");
        }
        StringBuilder requirementsHtml = new StringBuilder();
        for (String requirement : vacancy.requirements()) {
            requirementsHtml.append("<li>").append(requirement).append("</li>");
        }
        return "<!DOCTYPE html><html lang=\"ru\"><head><meta charset=\"UTF-8\">"
                + "<title>" + vacancy.title() + "</title></head><body>"
                + "<h1 data-qa=\"vacancy-title\">" + vacancy.title() + "</h1>"
                + "<span data-qa=\"vacancy-salary\">" + vacancy.salaryRaw() + "</span>"
                + "<a data-qa=\"vacancy-company-name\">" + vacancy.company() + "</a>"
                + "<p data-qa=\"vacancy-view-raw-address\">" + vacancy.city() + ", улица Примерная, 1</p>"
                + "<div data-qa=\"vacancy-description\">"
                + "<p>Компания " + vacancy.company() + " ищет специалиста в команду.</p>"
                + "<strong>Требования:</strong><ul>" + requirementsHtml + "</ul>"
                + "<strong>Обязанности:</strong><ul><li>Разработка и поддержка backend-сервисов</li>"
                + "<li>Участие в код-ревью и проектировании</li></ul>"
                + "<strong>Условия:</strong><ul><li>Удалённая работа или офис</li><li>ДМС и обучение</li></ul>"
                + "</div>"
                + "<div>" + skillsHtml + "</div>"
                + "</body></html>";
    }

    public static ParsedVacancy toParsedVacancy(StubVacancy vacancy, String url) {
        return new ParsedVacancy(
                String.valueOf(vacancy.id()),
                vacancy.title(),
                vacancy.company(),
                vacancy.city(),
                vacancy.salaryFrom(),
                vacancy.salaryTo(),
                vacancy.salaryCurrency(),
                vacancy.salaryRaw(),
                String.join("; ", vacancy.requirements()),
                "Компания " + vacancy.company() + " ищет специалиста. Требования: "
                        + String.join("; ", vacancy.requirements()),
                String.join(", ", vacancy.skills()),
                vacancy.publishedAt(),
                url
        );
    }

    private static String formatNumber(long value) {
        return String.format(Locale.ROOT, "%,d", value).replace(',', ' ');
    }
}