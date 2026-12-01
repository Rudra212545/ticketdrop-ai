package com.ticketdrop.core.service;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class QrSigningServiceTest {

    private final QrSigningService signer = new QrSigningService(
            "TestSigningSecretKeyForTicketDropAiUnitTests2026SuperSecure"
    );

    @Test
    void signAndVerify_succeedsForExactPayload() {
        UUID tokenId = UUID.randomUUID();
        String resourceId = UUID.randomUUID().toString();
        UUID ownerId = UUID.randomUUID();

        String sig = signer.sign(tokenId, resourceId, ownerId);

        assertThat(sig).isNotBlank();
        assertThat(signer.verify(tokenId, resourceId, ownerId, sig)).isTrue();
    }

    @Test
    void verify_rejectsTamperedOwnerOrTokenOrSignature() {
        UUID tokenId = UUID.randomUUID();
        String resourceId = UUID.randomUUID().toString();
        UUID ownerId = UUID.randomUUID();

        String sig = signer.sign(tokenId, resourceId, ownerId);

        assertThat(signer.verify(tokenId, resourceId, UUID.randomUUID(), sig)).isFalse();
        assertThat(signer.verify(UUID.randomUUID(), resourceId, ownerId, sig)).isFalse();
        assertThat(signer.verify(tokenId, resourceId, ownerId, sig + "tampered")).isFalse();
        assertThat(signer.verify(tokenId, resourceId, ownerId, "")).isFalse();
    }
}

