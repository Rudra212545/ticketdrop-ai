package com.ticketdrop.core.service;

import com.ticketdrop.core.domain.entity.*;
import com.ticketdrop.core.domain.enums.EventStatus;
import com.ticketdrop.core.domain.enums.ResaleStatus;
import com.ticketdrop.core.domain.enums.TicketStatus;
import com.ticketdrop.core.dto.Phase3Dtos.CreateResaleRequest;
import com.ticketdrop.core.exception.ApiException;
import com.ticketdrop.core.repository.ResaleListingRepository;
import com.ticketdrop.core.repository.TicketRepository;
import com.ticketdrop.core.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ResaleServiceTest {

    @Mock private ResaleListingRepository resaleRepository;
    @Mock private TicketRepository ticketRepository;
    @Mock private UserRepository userRepository;
    @Mock private OutboxService outboxService;
    @Mock private StringRedisTemplate redisTemplate;
    @Mock private ValueOperations<String, String> valueOps;

    private QrSigningService qrSigningService;
    private ResaleService resaleService;

    @BeforeEach
    void setUp() {
        qrSigningService = new QrSigningService("UnitTestSecretKeyForTicketDropAi2026UltraSafe");
        resaleService = new ResaleService(
                resaleRepository, ticketRepository, userRepository,
                qrSigningService, outboxService, redisTemplate
        );
    }

    @Test
    void createListing_rejectsAskingPriceAboveOrganizerCap() {
        UUID sellerId = UUID.randomUUID();
        Ticket ticket = buildActiveTicket(sellerId, 100_000L, new BigDecimal("1.10"), true);

        when(ticketRepository.findWithDetailsById(ticket.getId())).thenReturn(Optional.of(ticket));
        when(resaleRepository.existsByTicketIdAndStatus(ticket.getId(), ResaleStatus.ACTIVE)).thenReturn(false);

        // Max allowed is 110,000 paise (₹1,100); asking 150,000 (₹1,500) must fail
        var req = new CreateResaleRequest(ticket.getId(), 150_000L);

        assertThatThrownBy(() -> resaleService.createListing(sellerId, req))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));

        verify(resaleRepository, never()).save(any());
    }

    @Test
    void purchaseListing_revokesOldQrInRedisAndRotatesToNewOwner() {
        UUID sellerId = UUID.randomUUID();
        UUID buyerId = UUID.randomUUID();
        Ticket ticket = buildActiveTicket(sellerId, 150_000L, new BigDecimal("1.10"), true);
        ticket.setStatus(TicketStatus.RESALE_LISTED);
        UUID oldQrTokenId = ticket.getQrTokenId();

        User buyer = new User();
        ReflectionTestUtils.setField(buyer, "id", buyerId);
        buyer.setFullName("Buyer Fan");

        ResaleListing listing = new ResaleListing();
        ReflectionTestUtils.setField(listing, "id", UUID.randomUUID());
        listing.setTicket(ticket);
        listing.setEvent(ticket.getBooking().getEvent());
        listing.setSeller(ticket.getOwner());
        listing.setOriginalPricePaise(150_000L);
        listing.setAskingPricePaise(160_000L);
        listing.setMaxAllowedPricePaise(165_000L);
        listing.setStatus(ResaleStatus.ACTIVE);

        when(resaleRepository.findWithDetailsById(listing.getId())).thenReturn(Optional.of(listing));
        when(userRepository.findById(buyerId)).thenReturn(Optional.of(buyer));
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(resaleRepository.saveAndFlush(any(ResaleListing.class))).thenAnswer(inv -> inv.getArgument(0));

        var result = resaleService.purchaseListing(listing.getId(), buyerId);

        // 1. Old QR revoked immediately in Redis
        verify(valueOps).set(eq("qr:revoked:" + oldQrTokenId), eq("RESALE_TRANSFERRED"), any(Duration.class));
        // 2. Ownership transferred + brand new QR token & signature minted
        assertThat(ticket.getOwner().getId()).isEqualTo(buyerId);
        assertThat(ticket.getQrTokenId()).isNotEqualTo(oldQrTokenId);
        assertThat(ticket.getStatus()).isEqualTo(TicketStatus.ACTIVE);
        assertThat(result.status()).isEqualTo(ResaleStatus.SOLD);
        // 3. Transactional outbox event enqueued
        verify(outboxService).enqueue(eq("RESALE"), eq(listing.getId()), eq("resale.completed"), eq("RESALE_COMPLETED"), any());
    }

    private Ticket buildActiveTicket(UUID ownerId, long pricePaise, BigDecimal cap, boolean resaleEnabled) {
        User owner = new User();
        ReflectionTestUtils.setField(owner, "id", ownerId);
        owner.setFullName("Seller Fan");

        Event event = new Event();
        ReflectionTestUtils.setField(event, "id", UUID.randomUUID());
        event.setTitle("Test Arena Show");
        event.setVenueName("Arena");
        event.setCity("Pune");
        event.setEventStartAt(Instant.now().plusSeconds(86400));
        event.setStatus(EventStatus.PUBLISHED);
        event.setResaleEnabled(resaleEnabled);
        event.setMaxResaleMultiplier(cap);

        SeatTier tier = new SeatTier();
        ReflectionTestUtils.setField(tier, "id", UUID.randomUUID());
        tier.setName("VIP");
        tier.setBasePricePaise(pricePaise);

        Booking booking = new Booking();
        ReflectionTestUtils.setField(booking, "id", UUID.randomUUID());
        booking.setEvent(event);

        Ticket ticket = new Ticket();
        ReflectionTestUtils.setField(ticket, "id", UUID.randomUUID());
        ticket.setBooking(booking);
        ticket.setTier(tier);
        ticket.setPassLabel("V1-1");
        ticket.setOwner(owner);
        ticket.setQrTokenId(UUID.randomUUID());
        ticket.setQrSignature("old-sig");
        ticket.setStatus(TicketStatus.ACTIVE);
        return ticket;
    }
}

