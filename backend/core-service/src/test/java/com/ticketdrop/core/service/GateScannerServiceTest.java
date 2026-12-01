package com.ticketdrop.core.service;

import com.ticketdrop.core.domain.entity.*;
import com.ticketdrop.core.domain.enums.TicketStatus;
import com.ticketdrop.core.dto.Phase3Dtos.VerifyQrRequest;
import com.ticketdrop.core.repository.OrganizerProfileRepository;
import com.ticketdrop.core.repository.TicketRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class GateScannerServiceTest {

    @Mock private TicketRepository ticketRepository;
    @Mock private OrganizerProfileRepository organizerProfileRepository;
    @Mock private StringRedisTemplate redisTemplate;
    @Mock private ValueOperations<String, String> valueOps;

    private QrSigningService qrSigningService;
    private GateScannerService gateScannerService;

    @BeforeEach
    void setUp() {
        qrSigningService = new QrSigningService("GateScannerSecretKeyForTicketDropAiTests2026");
        gateScannerService = new GateScannerService(
                ticketRepository, organizerProfileRepository, qrSigningService, redisTemplate
        );
    }

    @Test
    void verifyAndAdmit_immediatelyRejectsRevokedQrFromRedis() {
        UUID organizerUserId = UUID.randomUUID();
        OrganizerProfile profile = new OrganizerProfile();
        ReflectionTestUtils.setField(profile, "id", UUID.randomUUID());
        UUID qrTokenId = UUID.randomUUID();

        when(organizerProfileRepository.findByUserId(organizerUserId)).thenReturn(Optional.of(profile));
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get("qr:revoked:" + qrTokenId)).thenReturn("RESALE_TRANSFERRED");

        var res = gateScannerService.verifyAndAdmit(organizerUserId, new VerifyQrRequest(qrTokenId.toString(), null, null));

        assertThat(res.valid()).isFalse();
        assertThat(res.outcome()).isEqualTo("REVOKED");
        verify(ticketRepository, never()).findByQrTokenId(any());
    }

    @Test
    void verifyAndAdmit_admitsValidPassOnceAndBlocksDuplicateEntry() {
        UUID organizerUserId = UUID.randomUUID();
        OrganizerProfile profile = new OrganizerProfile();
        ReflectionTestUtils.setField(profile, "id", UUID.randomUUID());

        User attendee = new User();
        ReflectionTestUtils.setField(attendee, "id", UUID.randomUUID());
        attendee.setFullName("Rudra Fan");

        Event event = new Event();
        ReflectionTestUtils.setField(event, "id", UUID.randomUUID());
        event.setOrganizer(profile);
        event.setTitle("Sunburn Arena");

        SeatTier tier = new SeatTier();
        ReflectionTestUtils.setField(tier, "id", UUID.randomUUID());
        tier.setName("Fan Pit");

        Booking booking = new Booking();
        booking.setEvent(event);

        UUID qrTokenId = UUID.randomUUID();
        Ticket ticket = new Ticket();
        ReflectionTestUtils.setField(ticket, "id", UUID.randomUUID());
        ticket.setBooking(booking);
        ticket.setTier(tier);
        ticket.setPassLabel("Fan Pit · GA");
        ticket.setOwner(attendee);
        ticket.setQrTokenId(qrTokenId);
        ticket.setQrSignature(qrSigningService.sign(qrTokenId, tier.getId().toString(), attendee.getId()));
        ticket.setStatus(TicketStatus.ACTIVE);

        when(organizerProfileRepository.findByUserId(organizerUserId)).thenReturn(Optional.of(profile));
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get("qr:revoked:" + qrTokenId)).thenReturn(null);
        when(ticketRepository.findByQrTokenId(qrTokenId)).thenReturn(Optional.of(ticket));

        // 1st scan -> ADMITTED
        var first = gateScannerService.verifyAndAdmit(
                organizerUserId, new VerifyQrRequest(qrTokenId.toString(), ticket.getQrSignature(), event.getId())
        );
        assertThat(first.valid()).isTrue();
        assertThat(first.outcome()).isEqualTo("ADMITTED");
        assertThat(ticket.getStatus()).isEqualTo(TicketStatus.USED);
        assertThat(ticket.getUsedAt()).isNotNull();

        // 2nd scan -> ALREADY_USED (duplicate entry blocked!)
        ticket.setUsedAt(Instant.now());
        var second = gateScannerService.verifyAndAdmit(
                organizerUserId, new VerifyQrRequest(qrTokenId.toString(), ticket.getQrSignature(), event.getId())
        );
        assertThat(second.valid()).isFalse();
        assertThat(second.outcome()).isEqualTo("ALREADY_USED");
    }
}

