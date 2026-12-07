# TicketDrop AI

> **Distributed Flash-Sale Event Ticketing, Smart Auto-Waitlist, Anti-Scalper Resale Escrow & AI Concierge Platform**

TicketDrop AI is a production-grade **Java 21 / Spring Boot 3.4 / React 19** distributed event ticketing platform engineered for high-contention flash drops, anti-scalper fan protection, real-time seat synchronization, and AI-powered discovery & dynamic pricing.

### Live Deployment
* **Web App (Vercel):** https://ticketdrop-ai.vercel.app *(Custom Domain: `https://ticketdrop-ai.is-a.dev`)*
* **API Gateway (Render Docker Microservices):** https://ticketdrop-api-gateway.onrender.com
* **Cloud Data Layer:** **NeonDB** (PostgreSQL) + **Redis Cloud**
* *Note: Backend microservices run on Render Free Tier containers — the very first request after 15 minutes of inactivity may take ~30–45 seconds to cold-start.*

---

## Core Engineering Highlights

| Real-World Problem | TicketDrop AI Architecture |
| :--- | :--- |
| **Flash-sale crashes & double-booking** | **Redis Distributed Locks (Redisson MultiLock)** + **Virtual Waiting Room** + **JPA Optimistic Locking (`@Version`)** + **Java 21 Virtual Threads** |
| **"Refresh hell" on expired carts** | **Smart Auto-Waitlist** (FIFO queue + 5-min exclusive auto-offer) for both **Assigned Seating** and **Open-Ground Standing** zones |
| **Black-market scalping & fake QR screenshots** | **Price-Capped Resale Escrow Saga** — atomically transfers ownership, immediately revokes old QR in Redis (`qr:revoked:{id}` — O(1) gate check), and mints a fresh **HMAC-SHA256** signed ISO-18004 QR pass |
| **Unreliable event delivery & silent failures** | **Transactional Outbox Pattern** (`outbox_events` poller with retry backoff + **Dead-Letter Queue Console** in Super Admin Portal) |
| **Rigid search & organizer pricing guesswork** | Dedicated **`ai-service`** powered by **Gemini 4 (`gemini-4-hydrogen`)** grounded on live DB inventory, protected by **Resilience4j Circuit Breaker** with zero-downtime deterministic fallback |
| **Gate fraud & slow entry scanning** | **Live Camera Venue QR Scanner** (`html5-qrcode`) supporting webcam, image upload, and manual UUID validation against Redis revocation + single-use DB state |

---

## Microservices & Port Architecture

| Service | Port | Tech Stack & Responsibilities |
| :--- | :--- | :--- |
| **`api-gateway`** | `8080` | Spring Cloud Gateway, Redis atomic Lua rate limiter, centralized routing to `core-service` & `ai-service` |
| **`core-service`** | `8081` | Spring Boot 3.4, Spring Security 6 (JWT + Refresh rotation + Redis blacklist), 3-Role RBAC (`SUPER_ADMIN`, `ADMIN`, `USER`), Flyway (`V1`–`V3`), Events (Assigned & Standing), Redis MultiLock Bookings, SSE live seat stream, Smart Auto-Waitlist, Resale Escrow Saga, HMAC-SHA256 QR Signing & Gate Scanner, Transactional Outbox + DLQ, AOP Audit Logs |
| **`async-worker-service`** | `8082` | Kafka consumer module for distributed async event processing & DLQ replay |
| **`ai-service`** | `8083` | Grounded **DropBot AI Event Concierge** & Organizer **AI Pricing Co-Pilot** (`GeminiLlmClient` + programmatic **Resilience4j CircuitBreaker** + Micrometer/Prometheus) |
| **`frontend`** | `5173` | React 19, TypeScript, Vite, Tailwind CSS v4, TanStack Query, `qrcode.react`, `html5-qrcode` — Light & Dark themes, fully responsive |

---

## Role-Based Portals

* **`USER` (Attendee Portal):**
  * Live event discovery (no hardcoded/fake drops), floating **DropBot AI** concierge widget with live catalog cards & budget matching.
  * Interactive **Assigned Seat Map** & **Open-Ground Standing** zone selector with real-time SSE seat sync and 10-minute exclusive checkout hold.
  * BookMyShow-style **Payment Retry** (bank decline keeps your seat hold intact), **Smart Auto-Waitlist** toggle with auto-popping 5-min exclusive claim modal.
  * Digital **Ticket Wallet** with scannable ISO-18004 QR codes, one-click **Price-Capped Resale Listing**, and dedicated `/settings` Account Management (Profile, Password, GDPR-safe Account Deletion).
* **`ADMIN` (Organizer Studio):**
  * Create & manage **Assigned Seating** and **Open-Ground Standing** events, guarded editing, event lifecycle (`DRAFT` -> `PUBLISHED` -> `COMPLETED` / `CANCELLED` with automatic refund + QR revocation).
  * **AI Pricing Co-Pilot** with live sell-through gauge, projected revenue impact, 3-step executive playbook, and per-tier `RAISE` / `PROMO` / `HOLD` yield recommendations.
  * **Live Camera Venue QR Scanner** for real-time gate admission (`ADMITTED`, `ALREADY_USED`, `REVOKED_RESOLD`, `INVALID_SIGNATURE`).
* **`SUPER_ADMIN` (Platform Operations):**
  * Organizer onboarding & approval, platform governance, immutable **AOP Audit Logs**, and **Transactional Outbox & DLQ Console** with one-click retry/replay.

---

## Automated Testing & Concurrency Verification

### 1. JUnit 5 Backend Test Suite (13 / 13 Passing)

```powershell
cd backend
.\mvnw.cmd test -pl core-service,ai-service
```

| Module | Test Suite | What It Verifies |
| :--- | :--- | :--- |
| `core-service` | `FlashSaleConcurrencyTest` | **200 concurrent Java 21 Virtual Threads** racing for 1 seat (exactly 1 winner, 0 double-bookings) + **500 concurrent Virtual Threads** racing for 10 standing passes (exactly 10 booked, 0 oversells) |
| `core-service` | `ResaleServiceTest` | Rejects above-cap scalping (`400 Bad Request`), verifies atomic escrow transfer, Redis `qr:revoked:*` invalidation, QR token rotation, and Outbox enqueue |
| `core-service` | `GateScannerServiceTest` | O(1) Redis revocation rejection (`REVOKED_RESOLD`), valid first-time check-in (`ADMITTED` -> `USED`), and duplicate entry rejection (`ALREADY_USED`) |
| `core-service` | `QrSigningServiceTest` | HMAC-SHA256 QR payload signing & cryptographic tamper rejection |
| `ai-service` | `AiServicesTest` | Zero-hallucination empty catalog handling, natural budget parsing (`"1000rs"`), LLM grounded mode, Resilience4j fallback mode, and Pricing Co-Pilot `+12% / +5% / -10%` yield math |

### 2. Flash-Sale Load Testing Benchmarks

* **Zero-Install Node.js 20+ Stress Runner** (runs immediately against live `localhost:8080`):
  ```powershell
  # 200 concurrent fans hitting the live catalog
  node benchmarks/flash-sale-load-test.mjs --mode=catalog --concurrency=200

  # 100 concurrent lock requests competing for a standing tier or assigned seat
  node benchmarks/flash-sale-load-test.mjs --mode=lock --concurrency=100 --eventId=<UUID> --tierId=<UUID> --token=<JWT>
  ```
* **k6 Industry-Standard Load Test Script:**
  ```powershell
  k6 run -e BASE_URL=http://localhost:8080 -e VUS=200 benchmarks/flash-sale-k6.js
  ```

---

## Local Development Setup

### Prerequisites
* **Java 21** (Temurin JDK 21) — Maven Wrapper (`mvnw.cmd` / `./mvnw`) included
* **Node.js 20+** & `npm`
* **PostgreSQL 16+** (e.g. NeonDB) & **Redis 7+** (e.g. Redis Cloud)
* Optional: **Gemini API Key** (`GEMINI_API_KEY`, model `gemini-4-hydrogen`) in root `.env` (git-ignored)

### Start Services (4 Terminals)

```powershell
# Terminal 1 — Core Service (port 8081)
cd backend/core-service
..\mvnw.cmd spring-boot:run "-Dspring-boot.run.jvmArguments=-Xmx256m"

# Terminal 2 — API Gateway (port 8080)
cd backend/api-gateway
..\mvnw.cmd spring-boot:run "-Dspring-boot.run.jvmArguments=-Xmx192m"

# Terminal 3 — AI Service (port 8083)
cd backend/ai-service
..\mvnw.cmd spring-boot:run "-Dspring-boot.run.jvmArguments=-Xmx192m"

# Terminal 4 — React 19 Frontend (port 5173)
cd frontend
npm install
npm run dev
```

---

## Repository Structure

```text
ticketdrop-ai/
├── docs/                          # PRD, HLD, LLD (DB & Redis), API/Kafka Contracts, Roadmap
├── benchmarks/                    # k6 & Node.js 20+ flash-sale concurrency load-test scripts
├── infra/                         # Docker Compose, Prometheus, Grafana configs
├── backend/                       # Maven Multi-Module Project (Java 21 + Spring Boot 3.4)
│   ├── common-events/             # Shared event contracts & correlation headers
│   ├── api-gateway/               # Spring Cloud Gateway + Redis atomic Lua rate limiter
│   ├── core-service/              # Core ticketing, Redis locks, waitlist, resale escrow, QR scanner
│   ├── async-worker-service/      # Kafka consumers & DLQ workers
│   └── ai-service/                # DropBot Concierge & Pricing Co-Pilot + Resilience4j
└── frontend/                      # React 19 + TypeScript + Tailwind v4 Portals
```

---

## Engineering Documentation

1. [01-PRD.md](docs/01-PRD.md) — Product Requirements & Role Matrix
2. [02-HLD.md](docs/02-HLD.md) — High-Level Microservices, AI & Observability Architecture
3. [03-LLD-DATABASE-AND-REDIS.md](docs/03-LLD-DATABASE-AND-REDIS.md) — PostgreSQL Schema, State Machines & Redis Key Design
4. [04-API-AND-KAFKA-CONTRACTS.md](docs/04-API-AND-KAFKA-CONTRACTS.md) — REST/SSE API Contracts & Event Schemas
5. [05-ROADMAP-AND-TESTING.md](docs/05-ROADMAP-AND-TESTING.md) — Build Roadmap & Concurrency Testing Strategy
