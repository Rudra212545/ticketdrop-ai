package com.ticketdrop.ai.service;

import com.ticketdrop.ai.dto.AiDtos.*;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class AiConciergeService {

    private static final Pattern BUDGET_PATTERN = Pattern.compile(
            "(?:(?:under|below|max|<=|₹|rs\\.?|inr)\\s*(\\d{2,6})|(\\d{2,6})\\s*(?:rs\\.?|inr|rupees))",
            Pattern.CASE_INSENSITIVE
    );

    private final CoreCatalogClient catalogClient;
    private final GeminiLlmClient llmClient;

    public AiConciergeService(CoreCatalogClient catalogClient, GeminiLlmClient llmClient) {
        this.catalogClient = catalogClient;
        this.llmClient = llmClient;
    }

    public ConciergeResponse chat(ConciergeRequest req) {
        List<CoreEventSummary> liveEvents = catalogClient.fetchLiveEvents();
        String circuitState = llmClient.getCircuitState();

        if (liveEvents.isEmpty()) {
            return new ConciergeResponse(
                    "There are currently no live ticket drops open for booking. Check back soon or explore the Verified Fan Resale Market for upcoming releases!",
                    List.of(),
                    llmClient.isConfigured() ? "LLM_GROUNDED" : "RESILIENT_ENGINE",
                    circuitState
            );
        }

        String query = req.message().toLowerCase(Locale.ROOT);
        Long inferredBudget = req.maxBudgetRupees() != null ? req.maxBudgetRupees() : extractBudgetRupees(query);
        String preferredCity = req.preferredCity() != null && !req.preferredCity().isBlank()
                ? req.preferredCity().toLowerCase(Locale.ROOT)
                : null;

        List<ScoredEvent> ranked = liveEvents.stream()
                .map(ev -> scoreEvent(ev, query, preferredCity, inferredBudget))
                .sorted(Comparator.comparingInt(ScoredEvent::score).reversed()
                        .thenComparingLong(se -> se.event().minPricePaise()))
                .limit(3)
                .toList();

        List<ConciergeEventPick> picks = ranked.stream()
                .map(se -> {
                    CoreEventSummary ev = se.event();
                    return new ConciergeEventPick(
                            ev.id(),
                            ev.title(),
                            ev.city(),
                            ev.venueName(),
                            ev.category(),
                            ev.seatingMode(),
                            ev.minPricePaise(),
                            ev.availableSeats(),
                            ev.totalSeats(),
                            ev.eventStartAt(),
                            se.reason()
                    );
                })
                .toList();

        String catalogContext = buildCatalogContext(ranked.stream().map(ScoredEvent::event).toList());
        String systemPrompt = """
                You are DropBot, the friendly TicketDrop AI Event Concierge. Help fans discover and choose live events.
                Rules:
                1. ONLY recommend events present in the LIVE CATALOG below. NEVER invent events, venues, or prices.
                2. Keep your answer concise (2-4 sentences), warm, and practical, citing exact starting prices in ₹ and live open seats/passes.
                3. Never mention internal model/vendor names (never say Gemini, OpenAI, or Redis).
                """;
        String userPrompt = "Fan question: " + req.message() + "\n\nLIVE CATALOG:\n" + catalogContext;

        Optional<String> llmReply = llmClient.generateText(systemPrompt, userPrompt);
        String reply = llmReply.orElseGet(() -> buildDeterministicReply(req.message(), picks, inferredBudget));
        String mode = llmReply.isPresent() ? "LLM_GROUNDED" : "RESILIENT_ENGINE";

        return new ConciergeResponse(reply, picks, mode, llmClient.getCircuitState());
    }

    private ScoredEvent scoreEvent(CoreEventSummary ev, String query, String preferredCity, Long budgetRupees) {
        int score = 10;
        StringBuilder reason = new StringBuilder();

        String titleLower = ev.title().toLowerCase(Locale.ROOT);
        String descLower = ev.description() != null ? ev.description().toLowerCase(Locale.ROOT) : "";
        String cityLower = ev.city().toLowerCase(Locale.ROOT);
        String catLower = ev.category().toLowerCase(Locale.ROOT);
        String venueLower = ev.venueName().toLowerCase(Locale.ROOT);

        if ((preferredCity != null && cityLower.contains(preferredCity)) || query.contains(cityLower)) {
            score += 35;
            reason.append("Matches ").append(ev.city()).append(" · ");
        }
        if (query.contains(catLower)
                || (query.contains("music") && (catLower.equals("concert") || catLower.equals("festival")))
                || (query.contains("standup") && catLower.equals("comedy"))
                || (query.contains("edm") && catLower.equals("festival"))) {
            score += 30;
            reason.append(ev.category()).append(" match · ");
        }
        if ((query.contains("standing") || query.contains("open") || query.contains("pit"))
                && "STANDING".equalsIgnoreCase(ev.seatingMode())) {
            score += 20;
            reason.append("Open-ground standing · ");
        }
        if ((query.contains("seat") || query.contains("vip") || query.contains("row"))
                && "ASSIGNED_SEAT".equalsIgnoreCase(ev.seatingMode())) {
            score += 20;
            reason.append("Assigned arena seating · ");
        }

        long minRupees = ev.minPricePaise() / 100;
        if (budgetRupees != null) {
            if (minRupees <= budgetRupees) {
                score += 25;
                reason.append("Fits ₹").append(budgetRupees).append(" budget · ");
            } else {
                score -= 15;
            }
        } else if (query.contains("cheap") || query.contains("affordable") || query.contains("budget")) {
            score += (int) Math.max(0, 25 - (minRupees / 200));
            reason.append("Great starting price · ");
        }

        for (String token : query.split("\\s+")) {
            if (token.length() >= 4 && (titleLower.contains(token) || descLower.contains(token) || venueLower.contains(token))) {
                score += 12;
            }
        }

        if (ev.availableSeats() > 0) {
            score += 10;
            reason.append(ev.availableSeats()).append(" ")
                    .append("STANDING".equalsIgnoreCase(ev.seatingMode()) ? "passes" : "seats")
                    .append(" open");
        } else {
            reason.append("Sold out (Waitlist open)");
        }

        return new ScoredEvent(ev, score, reason.toString());
    }

    private Long extractBudgetRupees(String query) {
        Matcher m = BUDGET_PATTERN.matcher(query);
        if (m.find()) {
            try {
                String raw = m.group(1) != null ? m.group(1) : m.group(2);
                return raw != null ? Long.parseLong(raw) : null;
            } catch (NumberFormatException ignored) {
            }
        }
        return null;
    }

    private String buildCatalogContext(List<CoreEventSummary> events) {
        StringBuilder sb = new StringBuilder();
        for (CoreEventSummary ev : events) {
            sb.append("- ").append(ev.title())
                    .append(" | Category: ").append(ev.category())
                    .append(" | City: ").append(ev.city())
                    .append(" | Venue: ").append(ev.venueName())
                    .append(" | Mode: ").append(ev.seatingMode())
                    .append(" | Starting: ₹").append(ev.minPricePaise() / 100)
                    .append(" | Available: ").append(ev.availableSeats()).append("/").append(ev.totalSeats())
                    .append(" | ResaleCap: ").append(ev.resaleEnabled() ? (int) (ev.maxResaleMultiplier() * 100) + "%" : "Off")
                    .append("\n");
        }
        return sb.toString();
    }

    private String buildDeterministicReply(String query, List<ConciergeEventPick> picks, Long budget) {
        String lower = query.toLowerCase(Locale.ROOT).trim();
        boolean isGreeting = lower.startsWith("hi") || lower.startsWith("hello") || lower.startsWith("hey");
        ConciergeEventPick top = picks.getFirst();
        String unit = "STANDING".equalsIgnoreCase(top.seatingMode()) ? "passes" : "seats";
        String modeDesc = "STANDING".equalsIgnoreCase(top.seatingMode())
                ? "an open-ground standing experience"
                : "an assigned-seating arena show";
        long topRupees = top.minPricePaise() / 100;

        StringBuilder sb = new StringBuilder();
        if (isGreeting) {
            sb.append("Hey there! ");
        }

        if (budget != null) {
            if (topRupees <= budget) {
                sb.append("Great news — I checked live inventory under **₹").append(budget)
                        .append("** and found a match for you!\n\n")
                        .append("**").append(top.title()).append("** at ").append(top.venueName())
                        .append(", ").append(top.city()).append(" (").append(modeDesc)
                        .append(") starts at **₹").append(topRupees).append("** with **")
                        .append(top.availableSeats()).append(" ").append(unit).append(" open** right now.");
            } else {
                sb.append("I scanned all live drops under **₹").append(budget)
                        .append("**, and none are priced below that right now. The closest live option is **")
                        .append(top.title()).append("** in ").append(top.city())
                        .append(", starting at **₹").append(topRupees).append("** (")
                        .append(top.availableSeats()).append(" ").append(unit).append(" available).");
            }
        } else if (lower.contains("waitlist") || lower.contains("resale") || lower.contains("how")) {
            sb.append("On TicketDrop AI, your seats are held exclusively for **10 minutes** at checkout. ")
                    .append("If a tier fills up, join **Smart Auto-Waitlist** for automatic 5-minute claim offers, or check the **Verified Resale Market** for organizer price-capped passes.\n\n")
                    .append("Right now, **").append(top.title()).append("** in ").append(top.city())
                    .append(" is live from **₹").append(topRupees).append("**.");
        } else {
            sb.append("I just checked live venue inventory for you! My top pick is **")
                    .append(top.title()).append("** at ").append(top.venueName()).append(", ").append(top.city())
                    .append(" — ").append(modeDesc).append(" starting from **₹").append(topRupees)
                    .append("** with **").append(top.availableSeats()).append(" ").append(unit).append(" open**.");
        }

        if (picks.size() > 1) {
            sb.append("\n\nI've also pulled **").append(picks.size() - 1)
                    .append(" more live drop").append(picks.size() > 2 ? "s" : "")
                    .append("** below so you can compare and jump straight into booking.");
        } else {
            sb.append("\n\nTap **Book Now** on the card below to reserve your spot, or ask me about another city or budget!");
        }
        return sb.toString();
    }

    private record ScoredEvent(CoreEventSummary event, int score, String reason) {}
}

