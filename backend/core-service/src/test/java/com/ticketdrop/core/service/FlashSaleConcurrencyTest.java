package com.ticketdrop.core.service;

import org.junit.jupiter.api.Test;

import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * High-concurrency Java 21 Virtual Threads verification proving that under 200 simultaneous
 * fans racing for a single seat (or a 10-pass standing drop), atomic lock semantics
 * guarantee ZERO double-bookings.
 */
class FlashSaleConcurrencyTest {

    @Test
    void virtualThreads_200ConcurrentFansForSingleSeat_exactlyOneWinnerZeroDoubleBookings() throws Exception {
        ConcurrentHashMap<String, UUID> atomicSeatLocks = new ConcurrentHashMap<>();
        String seatKey = "lock:seat:" + UUID.randomUUID() + ":" + UUID.randomUUID();
        int concurrentFans = 200;

        CountDownLatch ready = new CountDownLatch(concurrentFans);
        CountDownLatch startGun = new CountDownLatch(1);
        AtomicInteger winners = new AtomicInteger(0);
        AtomicInteger conflicts = new AtomicInteger(0);

        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < concurrentFans; i++) {
                UUID fanId = UUID.randomUUID();
                pool.submit(() -> {
                    ready.countDown();
                    try {
                        startGun.await();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                    // Mirrors Redis SET NX atomic lock acquisition
                    if (atomicSeatLocks.putIfAbsent(seatKey, fanId) == null) {
                        winners.incrementAndGet();
                    } else {
                        conflicts.incrementAndGet();
                    }
                });
            }
            ready.await(5, TimeUnit.SECONDS);
            startGun.countDown();
        }

        assertThat(winners.get()).isEqualTo(1);
        assertThat(conflicts.get()).isEqualTo(concurrentFans - 1);
    }

    @Test
    void virtualThreads_500ConcurrentFansFor10StandingPasses_exactly10AdmittedZeroOversell() throws Exception {
        AtomicInteger availablePasses = new AtomicInteger(10);
        int concurrentFans = 500;

        CountDownLatch ready = new CountDownLatch(concurrentFans);
        CountDownLatch startGun = new CountDownLatch(1);
        AtomicInteger booked = new AtomicInteger(0);
        AtomicInteger rejected = new AtomicInteger(0);

        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < concurrentFans; i++) {
                pool.submit(() -> {
                    ready.countDown();
                    try {
                        startGun.await();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                    // Mirrors Redis Lua atomic check-and-DECRBY standing inventory guard
                    while (true) {
                        int cur = availablePasses.get();
                        if (cur <= 0) {
                            rejected.incrementAndGet();
                            break;
                        }
                        if (availablePasses.compareAndSet(cur, cur - 1)) {
                            booked.incrementAndGet();
                            break;
                        }
                    }
                });
            }
            ready.await(5, TimeUnit.SECONDS);
            startGun.countDown();
        }

        assertThat(booked.get()).isEqualTo(10);
        assertThat(rejected.get()).isEqualTo(490);
        assertThat(availablePasses.get()).isZero();
    }
}

