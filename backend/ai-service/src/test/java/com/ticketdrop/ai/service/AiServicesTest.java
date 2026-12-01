package com.ticketdrop.ai.service;

import com.ticketdrop.ai.dto.AiDtos.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiServicesTest {

    @Mock
    private CoreCatalogClient catalogClient;

    @Mock
    private GeminiLlmClient llmClient;

    private AiConciergeService conciergeService;
    private PricingCopilotService pricingCopilotService;

    @BeforeEach
    void setUp() {
        conciergeService = new AiConciergeService(catalogClient, llmClient);
        pricingCopilotService = new PricingCopilotService(catalogClient, llmClient);
    }

    @Test
    @DisplayName("DropBot Concierge never hallucinates when live catalog is empty")
    void conciergeReturnsEmptySafelyWhenNoLiveEvents() {
        when(catalogClient.fetchLiveEvents()).thenReturn(List.of());
        when(llmClient.getCircuitState()).thenReturn("CLOSED");
        when(llmClient.isConfigured()).thenReturn(true);

        ConciergeResponse response = conciergeService.chat(new ConciergeRequest("Any concerts tonight?", null, null));

        assertThat(response.recommendedEvents()).isEmpty();
        assertThat(response.reply()).containsIgnoringCase("no live ticket drops");
    }

    @Test
    @DisplayName("DropBot parses natural budget ('1000rs') and ranks matching city + budget event first")
    void conciergeRanksCityAndBudgetMatchFirstWithFallback() {
        CoreEventSummary mumbaiExpensive = sampleEvent(
                "Coldplay Arena Night", "Concert", "Mumbai", "DY Patil Stadium",
                "ASSIGNED_SEAT", 450_000L, 100, 40, List.of()
        );
        CoreEventSummary puneBudget = sampleEvent(
                "Pune Indie Sunset", "Concert", "Pune", "Mahalaxmi Lawns",
                "STANDING", 89_900L, 200, 120, List.of()
        );

        when(catalogClient.fetchLiveEvents()).thenReturn(List.of(mumbaiExpensive, puneBudget));
        when(llmClient.getCircuitState()).thenReturn("CLOSED");
        when(llmClient.generateText(anyString(), anyString())).thenReturn(Optional.empty());

        ConciergeResponse response = conciergeService.chat(
                new ConciergeRequest("Show me concerts in Pune under 1000rs", null, null)
        );

        assertThat(response.engineMode()).isEqualTo("RESILIENT_ENGINE");
        assertThat(response.recommendedEvents()).hasSize(2);
        assertThat(response.recommendedEvents().getFirst().title()).isEqualTo("Pune Indie Sunset");
        assertThat(response.recommendedEvents().getFirst().reason()).contains("Matches Pune");
        assertThat(response.recommendedEvents().getFirst().reason()).contains("Fits ₹1000 budget");
        assertThat(response.reply()).contains("Pune Indie Sunset");
        assertThat(response.reply()).contains("₹899");
    }

    @Test
    @DisplayName("DropBot uses live LLM grounded response when available")
    void conciergeUsesLlmGroundedResponseWhenAvailable() {
        CoreEventSummary event = sampleEvent(
                "Sunburn Reload", "Festival", "Goa", "Vagator Hilltop",
                "STANDING", 149_900L, 500, 180, List.of()
        );
        when(catalogClient.fetchLiveEvents()).thenReturn(List.of(event));
        when(llmClient.getCircuitState()).thenReturn("CLOSED");
        when(llmClient.generateText(anyString(), anyString()))
                .thenReturn(Optional.of("Sunburn Reload at Vagator Hilltop, Goa starts at ₹1499 with 180 passes open!"));

        ConciergeResponse response = conciergeService.chat(new ConciergeRequest("Any EDM festival?", null, null));

        assertThat(response.engineMode()).isEqualTo("LLM_GROUNDED");
        assertThat(response.reply()).contains("Sunburn Reload");
        assertThat(response.circuitState()).isEqualTo("CLOSED");
    }

    @Test
    @DisplayName("Pricing Co-Pilot rejects requests without organizer Authorization header")
    void pricingCopilotRequiresAuthHeader() {
        assertThatThrownBy(() -> pricingCopilotService.analyzeEvent(UUID.randomUUID(), "  "))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED));
    }

    @Test
    @DisplayName("Pricing Co-Pilot calculates SURGING +12%, HEALTHY +5%, and EARLY -10% tier recommendations")
    void pricingCopilotComputesAccurateTierYieldMath() {
        UUID eventId = UUID.randomUUID();
        CoreTierSummary vipSurging = new CoreTierSummary(UUID.randomUUID(), "VIP Front", 500_000L, "#f59e0b", 100, 10);     // 90% sold -> +12% = 560,000
        CoreTierSummary goldHealthy = new CoreTierSummary(UUID.randomUUID(), "Gold Pit", 200_000L, "#6366f1", 100, 40);     // 60% sold -> +5% = 210,000
        CoreTierSummary gaEarly = new CoreTierSummary(UUID.randomUUID(), "Early GA", 100_000L, "#10b981", 50, 45);          // 10% sold -> -10% = 90,000

        CoreEventSummary event = new CoreEventSummary(
                eventId, UUID.randomUUID(), "LiveNation Studio", "Neon Bass Arena", "Live EDM",
                "Festival", "Bengaluru", "NICE Grounds", "2026-12-20T19:00:00Z", "STANDING",
                true, true, 1.10, "PUBLISHED", 100_000L, 250, 95,
                List.of(vipSurging, goldHealthy, gaEarly)
        );

        when(catalogClient.fetchOrganizerEvents("Bearer test-jwt")).thenReturn(List.of(event));
        when(llmClient.generateText(anyString(), anyString())).thenReturn(Optional.empty());
        when(llmClient.getCircuitState()).thenReturn("OPEN");

        PricingCopilotResponse response = pricingCopilotService.analyzeEvent(eventId, "Bearer test-jwt");

        assertThat(response.eventId()).isEqualTo(eventId);
        assertThat(response.overallSellThroughPct()).isEqualTo(62);
        assertThat(response.demandLevel()).isEqualTo("HEALTHY");
        assertThat(response.engineMode()).isEqualTo("RESILIENT_ENGINE");
        assertThat(response.circuitState()).isEqualTo("OPEN");
        assertThat(response.tierAdvice()).hasSize(3);

        assertThat(response.tierAdvice().get(0).suggestedPricePaise()).isEqualTo(560_000L);
        assertThat(response.tierAdvice().get(1).suggestedPricePaise()).isEqualTo(210_000L);
        assertThat(response.tierAdvice().get(2).suggestedPricePaise()).isEqualTo(90_000L);
        assertThat(response.actionItems()).hasSize(3);
    }

    private CoreEventSummary sampleEvent(
            String title, String category, String city, String venue,
            String seatingMode, long minPricePaise, int totalSeats, int availableSeats,
            List<CoreTierSummary> tiers
    ) {
        return new CoreEventSummary(
                UUID.randomUUID(), UUID.randomUUID(), "Organizer", title, "Live show",
                category, city, venue, "2026-12-15T18:00:00Z", seatingMode,
                false, true, 1.10, "PUBLISHED", minPricePaise, totalSeats, availableSeats, tiers
        );
    }
}

