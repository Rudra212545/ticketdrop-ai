package com.ticketdrop.ai.controller;

import com.ticketdrop.ai.dto.AiDtos.*;
import com.ticketdrop.ai.service.AiConciergeService;
import com.ticketdrop.ai.service.GeminiLlmClient;
import com.ticketdrop.ai.service.PricingCopilotService;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/ai")
public class AiController {

    private final AiConciergeService conciergeService;
    private final PricingCopilotService pricingCopilotService;
    private final GeminiLlmClient llmClient;

    public AiController(
            AiConciergeService conciergeService,
            PricingCopilotService pricingCopilotService,
            GeminiLlmClient llmClient
    ) {
        this.conciergeService = conciergeService;
        this.pricingCopilotService = pricingCopilotService;
        this.llmClient = llmClient;
    }

    @GetMapping("/status")
    public ResponseEntity<AiStatusResponse> status() {
        boolean configured = llmClient.isConfigured();
        return ResponseEntity.ok(new AiStatusResponse(
                configured,
                llmClient.getCircuitState(),
                configured ? "LLM_GROUNDED" : "RESILIENT_ENGINE"
        ));
    }

    @PostMapping("/concierge")
    public ResponseEntity<ConciergeResponse> concierge(@Valid @RequestBody ConciergeRequest request) {
        return ResponseEntity.ok(conciergeService.chat(request));
    }

    @PostMapping("/pricing-copilot")
    public ResponseEntity<PricingCopilotResponse> pricingCopilot(
            @Valid @RequestBody PricingAnalysisRequest request,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authHeader
    ) {
        return ResponseEntity.ok(pricingCopilotService.analyzeEvent(request.eventId(), authHeader));
    }
}

