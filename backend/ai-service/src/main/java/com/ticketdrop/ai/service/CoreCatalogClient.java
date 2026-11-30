package com.ticketdrop.ai.service;

import com.ticketdrop.ai.dto.AiDtos.CoreEventSummary;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.List;

/**
 * Inter-service HTTP client calling core-service for real-time grounded event & seat availability.
 * Ensures AI responses NEVER hallucinate fake events or stale seat counts.
 */
@Service
public class CoreCatalogClient {

    private static final Logger log = LoggerFactory.getLogger(CoreCatalogClient.class);
    private final RestClient restClient;

    public CoreCatalogClient(@Value("${app.core-service-url}") String coreServiceUrl) {
        this.restClient = RestClient.builder()
                .baseUrl(coreServiceUrl)
                .build();
    }

    public List<CoreEventSummary> fetchLiveEvents() {
        try {
            List<CoreEventSummary> events = restClient.get()
                    .uri("/api/v1/events")
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
            return events != null ? events : List.of();
        } catch (Exception ex) {
            log.warn("Could not fetch live events from core-service: {}", ex.getMessage());
            return List.of();
        }
    }

    public List<CoreEventSummary> fetchOrganizerEvents(String authorizationHeader) {
        List<CoreEventSummary> events = restClient.get()
                .uri("/api/v1/admin/events")
                .header(HttpHeaders.AUTHORIZATION, authorizationHeader)
                .retrieve()
                .body(new ParameterizedTypeReference<>() {});
        return events != null ? events : List.of();
    }
}

