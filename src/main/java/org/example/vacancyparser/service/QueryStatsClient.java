package org.example.vacancyparser.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
@Slf4j
public class QueryStatsClient {

    private final RestClient restClient;

    public QueryStatsClient(RestClient.Builder builder,
                            @Value("${app.query.base-url:http://localhost:8081}") String baseUrl) {
        this.restClient = builder.baseUrl(baseUrl).build();
    }

    public void invalidateStats() {
        try {
            restClient.post()
                    .uri("/internal/stats/invalidate")
                    .retrieve()
                    .toBodilessEntity();
        } catch (RuntimeException e) {
            log.warn("query-service недоступен для инвалидации кэша статистики: {}", e.getMessage());
        }
    }
}