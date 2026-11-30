package com.ticketdrop.ai.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

public final class AiDtos {
    private AiDtos() {}

    public record ConciergeRequest(
            @NotBlank String message,
            String preferredCity,
            Long maxBudgetRupees
    ) {}

    public record ConciergeEventPick(
            UUID id,
            String title,
            String city,
            String venueName,
            String category,
            String seatingMode,
            long minPricePaise,
            int availableSeats,
            int totalSeats,
            String eventStartAt,
            String reason
    ) {}

    public record ConciergeResponse(
            String reply,
            List<ConciergeEventPick> recommendedEvents,
            String engineMode,
            String circuitState
    ) {}

    public record PricingAnalysisRequest(
            @NotNull UUID eventId
    ) {}

    public record TierPricingAdvice(
            String tierName,
            long currentPricePaise,
            long suggestedPricePaise,
            int sellThroughPct,
            int availableSeats,
            int totalSeats,
            String recommendation
    ) {}

    public record PricingCopilotResponse(
            UUID eventId,
            String eventTitle,
            int overallSellThroughPct,
            String demandLevel,
            String summary,
            List<String> actionItems,
            List<TierPricingAdvice> tierAdvice,
            String engineMode,
            String circuitState
    ) {}

    public record AiStatusResponse(
            boolean llmConfigured,
            String circuitState,
            String activeEngine
    ) {}

    // Mirror of core-service EventSummary JSON
    public record CoreTierSummary(
            UUID id,
            String name,
            long basePricePaise,
            String colorCode,
            int totalSeats,
            int availableSeats
    ) {}

    public record CoreEventSummary(
            UUID id,
            UUID organizerId,
            String organizerName,
            String title,
            String description,
            String category,
            String city,
            String venueName,
            String eventStartAt,
            String seatingMode,
            boolean flashSaleEnabled,
            boolean resaleEnabled,
            double maxResaleMultiplier,
            String status,
            long minPricePaise,
            int totalSeats,
            int availableSeats,
            List<CoreTierSummary> tiers
    ) {}
}

