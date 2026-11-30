package com.ticketdrop.ai.service;

import com.ticketdrop.ai.dto.AiDtos.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class PricingCopilotService {

    private final CoreCatalogClient catalogClient;
    private final GeminiLlmClient llmClient;

    public PricingCopilotService(CoreCatalogClient catalogClient, GeminiLlmClient llmClient) {
        this.catalogClient = catalogClient;
        this.llmClient = llmClient;
    }

    public PricingCopilotResponse analyzeEvent(UUID eventId, String authorizationHeader) {
        if (authorizationHeader == null || authorizationHeader.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Organizer authorization token required.");
        }

        List<CoreEventSummary> myEvents = catalogClient.fetchOrganizerEvents(authorizationHeader);
        CoreEventSummary event = myEvents.stream()
                .filter(e -> e.id().equals(eventId))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Event not found in your organizer studio."));

        int totalSeats = Math.max(1, event.totalSeats());
        int soldSeats = Math.max(0, totalSeats - event.availableSeats());
        int overallPct = (int) Math.round((soldSeats * 100.0) / totalSeats);

        String demandLevel = overallPct >= 75 ? "SURGING"
                : overallPct >= 40 ? "HEALTHY"
                : overallPct >= 15 ? "BUILDING"
                : "EARLY_STAGE";

        List<TierPricingAdvice> tierAdvice = new ArrayList<>();
        StringBuilder metricsContext = new StringBuilder();
        metricsContext.append("Event: ").append(event.title())
                .append(" | Mode: ").append(event.seatingMode())
                .append(" | Status: ").append(event.status())
                .append(" | Overall Sold: ").append(soldSeats).append("/").append(totalSeats)
                .append(" (").append(overallPct).append("%)\nTiers:\n");

        for (CoreTierSummary tier : event.tiers()) {
            int tTotal = Math.max(1, tier.totalSeats());
            int tSold = Math.max(0, tTotal - tier.availableSeats());
            int tPct = (int) Math.round((tSold * 100.0) / tTotal);

            long current = tier.basePricePaise();
            long suggested;
            String rec;

            if (tPct >= 80) {
                suggested = roundToNearestHundredPaise((long) (current * 1.12));
                rec = "High velocity (" + tPct + "% sold). Consider a +12% dynamic tier bump for next release wave.";
            } else if (tPct >= 50) {
                suggested = roundToNearestHundredPaise((long) (current * 1.05));
                rec = "Strong demand (" + tPct + "% sold). Hold or apply a gentle +5% yield optimization.";
            } else if (tPct < 15 && tTotal >= 20) {
                suggested = roundToNearestHundredPaise((long) (current * 0.90));
                rec = "Early inventory (" + tPct + "% sold). Test a limited -10% early-bird promo to accelerate velocity.";
            } else {
                suggested = current;
                rec = "Balanced sell-through (" + tPct + "% sold). Keep current face value steady.";
            }

            tierAdvice.add(new TierPricingAdvice(
                    tier.name(), current, suggested, tPct, tier.availableSeats(), tier.totalSeats(), rec
            ));
            metricsContext.append("- ").append(tier.name())
                    .append(": ₹").append(current / 100)
                    .append(" (").append(tSold).append("/").append(tTotal).append(" sold, ").append(tPct).append("%)\n");
        }

        List<String> actions = new ArrayList<>();
        if (overallPct >= 70) {
            actions.add("Enable Flash-Sale Fair Queue & promote Auto-Waitlist to capture overflow demand.");
            actions.add("Keep resale price cap at " + (int) (event.maxResaleMultiplier() * 100) + "% to protect fan trust during peak demand.");
        } else {
            actions.add("Spotlight your entry tier (₹" + (event.minPricePaise() / 100) + ") on social channels to drive first-wave momentum.");
            actions.add(event.resaleEnabled()
                    ? "Verified Resale is active (" + (int) (event.maxResaleMultiplier() * 100) + "% cap), boosting buyer confidence."
                    : "Consider enabling Verified Fan Resale (110% cap) so hesitant fans feel safe booking early.");
        }
        actions.add("Monitor real-time gate check-ins using the Live Camera QR Scanner on event day.");

        String systemPrompt = """
                You are the TicketDrop AI Pricing Co-Pilot for event organizers.
                Provide a crisp 2-3 sentence executive pricing & demand summary based strictly on the real event metrics below.
                Never invent numbers or mention internal model/vendor names.
                """;
        Optional<String> llmSummary = llmClient.generateText(systemPrompt, metricsContext.toString());
        String summary = llmSummary.orElseGet(() -> buildDeterministicSummary(event, soldSeats, totalSeats, overallPct, demandLevel));
        String mode = llmSummary.isPresent() ? "LLM_GROUNDED" : "RESILIENT_ENGINE";

        return new PricingCopilotResponse(
                event.id(),
                event.title(),
                overallPct,
                demandLevel,
                summary,
                actions,
                tierAdvice,
                mode,
                llmClient.getCircuitState()
        );
    }

    private long roundToNearestHundredPaise(long paise) {
        long rupees = Math.max(99, Math.round(paise / 100.0));
        return rupees * 100L;
    }

    private String buildDeterministicSummary(CoreEventSummary ev, int sold, int total, int pct, String demand) {
        if ("SURGING".equals(demand)) {
            return ev.title() + " is experiencing surging demand at " + pct + "% sell-through (" + sold + "/" + total
                    + " booked). Raising top-tier prices by 10–12% on the next wave while keeping Fair Queue active will maximize revenue without alienating fans.";
        }
        if ("HEALTHY".equals(demand)) {
            return ev.title() + " is tracking steadily at " + pct + "% occupancy (" + sold + "/" + total
                    + " booked). Current tier pricing is well-calibrated—focus on nudging mid-tier conversion and highlighting verified resale safety.";
        }
        return ev.title() + " is currently at " + pct + "% sell-through (" + sold + "/" + total
                + " booked). Consider an early-bird spotlight on your entry tier (₹" + (ev.minPricePaise() / 100)
                + ") to build social proof and accelerate booking velocity.";
    }
}

