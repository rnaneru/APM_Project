package org.example.vacancyparser.stub;

import org.example.vacancyparser.config.ParserProperties;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

@RestController
@RequestMapping("/stub")
@Profile("loadtest")
public class HhStubController {

    private static final long RSS_ID_BASE = 100_000_000L;
    private static final DateTimeFormatter PUB_DATE = DateTimeFormatter.ISO_OFFSET_DATE_TIME;

    private final ParserProperties properties;
    private final long responseDelayMs;

    public HhStubController(ParserProperties properties,
                            @Value("${app.loadtest.response-delay-ms:0}") long responseDelayMs) {
        this.properties = properties;
        this.responseDelayMs = responseDelayMs;
    }

    @GetMapping(value = "/search/vacancy/rss", produces = "application/xml;charset=UTF-8")
    public String rss(@RequestParam(name = "text", defaultValue = "Java") String text,
                      @RequestParam(name = "area", defaultValue = "1") int area,
                      @RequestParam(name = "per_page", defaultValue = "20") int perPage,
                      @RequestParam(name = "page", defaultValue = "0") int page) {
        delay();
        int count = Math.max(1, Math.min(perPage, 100));
        int pageNumber = Math.max(0, page);

        StringBuilder xml = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>")
                .append("<rss version=\"2.0\"><channel>")
                .append("<title>Вакансии hh.ru (loadtest stub)</title>")
                .append("<link>").append(properties.rssBaseUrl()).append("</link>")
                .append("<description>Имитация RSS-ленты hh.ru для нагрузочного тестирования</description>");

        for (int i = 0; i < count; i++) {
            long id = RSS_ID_BASE + (long) pageNumber * count + i;
            StubVacancyData.StubVacancy vacancy = StubVacancyData.of(id);
            String link = properties.vacancyBaseUrl() + "/" + id;
            String pubDate = vacancy.publishedAt().atOffset(ZoneOffset.ofHours(3)).format(PUB_DATE);
            xml.append("<item>")
                    .append("<title>").append(vacancy.title()).append("</title>")
                    .append("<link>").append(link).append("</link>")
                    .append("<guid isPermaLink=\"true\">").append(link).append("</guid>")
                    .append("<description><![CDATA[").append(StubVacancyData.rssDescription(vacancy)).append("]]></description>")
                    .append("<pubDate>").append(pubDate).append("</pubDate>")
                    .append("</item>");
        }
        return xml.append("</channel></rss>").toString();
    }

    @GetMapping(value = "/vacancy/{id}", produces = MediaType.TEXT_HTML_VALUE + ";charset=UTF-8")
    public String vacancy(@PathVariable("id") long id) {
        delay();
        return StubVacancyData.detailHtml(StubVacancyData.of(id));
    }

    private void delay() {
        if (responseDelayMs > 0) {
            try {
                Thread.sleep(responseDelayMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }
}