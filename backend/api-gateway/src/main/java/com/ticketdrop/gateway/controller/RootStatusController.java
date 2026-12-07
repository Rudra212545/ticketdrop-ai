package com.ticketdrop.gateway.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import java.util.Map;

@RestController
public class RootStatusController {

    @GetMapping("/")
    public Mono<Map<String, String>> root() {
        return Mono.just(Map.of(
                "service", "ticketdrop-api-gateway",
                "status", "UP",
                "docs", "/api/v1/events"
        ));
    }
}
