package org.example.vacancyquery.controller;

import lombok.RequiredArgsConstructor;
import org.example.vacancyquery.service.StatsService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/stats")
@RequiredArgsConstructor
public class InternalStatsController {

    private final StatsService statsService;

    @PostMapping("/invalidate")
    public ResponseEntity<Void> invalidate() {
        statsService.invalidate();
        return ResponseEntity.noContent().build();
    }
}