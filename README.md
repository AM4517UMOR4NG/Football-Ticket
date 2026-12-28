<div align="center">

<img src="docs/assets/banner.png" alt="FootballTix — Matchday Ticketing Platform Banner" width="100%" />

# FootballTix

**Matchday football ticketing platform engineered with Spring Boot 3, Java 17, concurrency-safe seat locking, Midtrans Snap verification, and ISO/IEC 18004 QR entry passes.**

<p>
  <a href="https://github.com/AM4517UMOR4NG/Football-Ticket/actions/workflows/ci.yml">
    <img src="https://github.com/AM4517UMOR4NG/Football-Ticket/actions/workflows/ci.yml/badge.svg" alt="CI Status" />
  </a>
  <img src="https://img.shields.io/badge/Java-17-ED8B00?style=flat&logo=openjdk&logoColor=white" alt="Java 17" />
  <img src="https://img.shields.io/badge/Spring%20Boot-3.4.5-6DB33F?style=flat&logo=springboot&logoColor=white" alt="Spring Boot 3.4.5" />
  <img src="https://img.shields.io/badge/Docker-Ready-2496ED?style=flat&logo=docker&logoColor=white" alt="Docker Ready" />
  <a href="LICENSE">
    <img src="https://img.shields.io/badge/License-MIT-0e9f57?style=flat" alt="MIT License" />
  </a>
  <a href="CONTRIBUTING.md">
    <img src="https://img.shields.io/badge/PRs-Welcome-0e9f57?style=flat" alt="PRs Welcome" />
  </a>
  <a href="https://github.com/AM4517UMOR4NG/Football-Ticket/stargazers">
    <img src="https://img.shields.io/github/stars/AM4517UMOR4NG/Football-Ticket?style=flat&color=0e9f57" alt="GitHub Stars" />
  </a>
</p>

<p>
  <a href="#why-footballtix">Highlights</a> &bull;
  <a href="#platform-preview">Preview</a> &bull;
  <a href="#architecture">Architecture</a> &bull;
  <a href="#quick-start">Quick Start</a> &bull;
  <a href="#api-reference">API Reference</a> &bull;
  <a href="#security-and-testing">Security &amp; Tests</a> &bull;
  <a href="#contributing">Contributing</a>
</p>

</div>

---

## Why FootballTix?

Most sample ticketing apps stop at basic CRUD. **FootballTix** is built around the real concurrency, payment integrity, and access-control challenges of matchday ticket sales:

- **Zero-Oversell Seat Locking** — Row-level JPA `PESSIMISTIC_WRITE` locks (`EventRepository.findByIdForUpdate`) serialize concurrent seat reservations and restore inventory atomically on cancellation.
- **Cryptographically Verified Payments** — Midtrans Snap integration validates webhooks using constant-time SHA-512 signature checks (`MessageDigest.isEqual`) and exact `gross_amount` matching against stored booking totals.
- **Server-Side ISO/IEC 18004 QR Passes** — Google ZXing generates verifiable PNG matchday passes (`GET /api/bookings/{bookingReference}/qr`) scoped strictly to the ticket owner or authorized stadium staff.
- **Defense-in-Depth Security** — Stateless HS512 JWT + Google OAuth2 (`emailVerified` enforcement), method-level `@PreAuthorize` RBAC (`USER`, `CASHIER`, `ADMIN`), per-IP rate limiting, explicit CORS allowlist, strong password validation, and `prod` H2 isolation.
- **Zero-Build Matchday Frontend** — Responsive 21-page Matchday Editorial interface powered by Tailwind CSS and modular ES6+ JavaScript with XSS-safe DOM rendering and automatic CI syntax validation.
- **Zero-Friction Local & Container Setup** — Boots out of the box with 6 pre-seeded European football leagues and test accounts via either `./mvnw spring-boot:run` or `docker compose up --build`.

---

## Platform Preview

<div align="center">
  <img src="docs/assets/showcase.png" alt="FootballTix Matchday Catalog, Digital QR Pass, and Live Analytics Showcase" width="100%" />
</div>

| Role | Experience & Capabilities | Primary Workspace |
| --- | --- | --- |
| **`USER`** | Browse & search fixtures across 6 leagues, save wishlists, reserve/cancel tickets, pay via Midtrans Snap, view booking history & download QR entry passes, manage profile & password | `index.html`, `events.html`, `user-dashboard.html`, `profile.html` |
| **`CASHIER`** | Look up reservations by booking reference, filter by payment status, verify matchday QR passes, and confirm counter payments | `cashier-dashboard.html` |
| **`ADMIN`** | Full match & league CRUD, platform KPI analytics, user search & moderation, booking management, security audit logs, and maintenance controls | `admin-dashboard.html`, `admin-profile.html` |

---

## Architecture

### System Overview

```mermaid
flowchart LR
    UI["Matchday Web UI (HTML5 / Tailwind / ES6+)"] --> SEC["Spring Security Chain (CORS + RateLimitFilter + JwtAuthFilter)"]
    SEC --> CTRL["REST Controllers (Auth, Events, Leagues, Bookings, Payments, Admin, Cashier)"]
    CTRL --> SVC["Domain Services (Booking, Midtrans, ZXing QR, User, Event, Wishlist)"]
    SVC --> DB[("H2 / JPA Store (PESSIMISTIC_WRITE Seat Locks)")]
    SVC --> MID["Midtrans Snap API & Signed Webhooks"]
    SVC --> OAUTH["Google OAuth2 Token Verifier"]
    SVC --> QR["Google ZXing PNG QR Generator"]
```

### Ticket Booking, Payment & QR Issuance Flow

```mermaid
sequenceDiagram
    autonumber
    actor Fan as Fan (USER)
    participant API as Booking & Payment API
    participant DB as JPA / H2 (PESSIMISTIC_WRITE)
    participant Midtrans as Midtrans Snap
    participant ZXing as ZXing QR Service

    Fan->>API: POST /api/bookings (JWT + eventId + qty)
    API->>DB: SELECT event FOR UPDATE (row lock)
    DB-->>API: Decrement availableSeats & save PENDING booking
    API->>Midtrans: Create Snap transaction (callback APP_BASE_URL)
    Midtrans-->>API: snapToken
    API-->>Fan: 200 OK (bookingReference + snapToken)

    Fan->>Midtrans: Complete checkout in Snap popup
    Midtrans->>API: POST /api/payments/notification (SHA-512 signature)
    API->>API: Verify constant-time SHA-512 & exact gross_amount
    API->>DB: Mark booking CONFIRMED
    API-->>Midtrans: 200 OK

    Fan->>API: GET /api/bookings/{bookingReference}/qr (JWT)
    API->>API: Verify ticket owner or CASHIER/ADMIN role
    API->>ZXing: Generate ISO/IEC 18004 PNG pass
    ZXing-->>Fan: 200 OK (image/png)
```

---

## Tech Stack

| Layer | Technologies |
| --- | --- |
| **Backend** | Java 17, Spring Boot 3.4.5, Spring Web, Spring Data JPA, Spring Security, Bean Validation |
| **Authentication** | JJWT 0.11.5 (HS512), Google API Client 2.2.0 (`emailVerified` check), BCrypt |
| **Payments & QR** | Midtrans Java Library 3.2.1 (Snap), Google ZXing Core & JavaSE 3.5.3 |
| **Database** | H2 (`mem:testdb` default for instant local dev; console disabled in `prod` profile) |
| **Frontend** | Static HTML5 (21 pages), Tailwind CSS, Barlow & Barlow Condensed typography, Vanilla ES6+ |
| **DevOps & CI** | Multi-stage non-root Docker (Eclipse Temurin 17 Alpine), Docker Compose, GitHub Actions CI |

---

## Quick Start

### Option 1 — Run with Docker Compose (Recommended)

```bash
git clone https://github.com/AM4517UMOR4NG/Football-Ticket.git
cd Football-Ticket
docker compose up --build
```

Open [http://localhost:8080](http://localhost:8080) once the container healthcheck turns healthy.

### Option 2 — Run Locally with Maven Wrapper

**Prerequisites:** JDK 17+ (Maven is bundled via `./mvnw`).

```bash
git clone https://github.com/AM4517UMOR4NG/Football-Ticket.git
cd Football-Ticket

# Linux / macOS
./mvnw spring-boot:run

# Windows PowerShell
.\mvnw.cmd spring-boot:run
```

Open [http://localhost:8080](http://localhost:8080).

### Default Development Accounts

Automatically seeded on startup for local testing:

| Role | Username | Password |
| --- | --- | --- |
| `ADMIN` | `Alogo12` | `Alogo.situ24` |
| `CASHIER` | `cashier1` | `Alogo.situ24` |

> Standard fan (`USER`) accounts can be registered via `/register.html` (`POST /api/auth/register`). Passwords must be at least 8 characters and include uppercase, lowercase, a number, and a special character. Self-registration strictly enforces the `USER` role.

### Environment Configuration

Dev defaults work out of the box. For custom or production deployments, configure environment variables based on [`.env.example`](.env.example):

| Variable | Description | Dev Default |
| --- | --- | --- |
| `APP_BASE_URL` | Public base URL for Midtrans Snap redirect callbacks | `http://localhost:8080` |
| `JWT_SECRET` | HS512 signing key (**required in prod**, min. 64 bytes) | Dev fallback in `application.properties` |
| `JWT_EXPIRATION` | JWT lifetime in milliseconds | `86400000` (24h) |
| `CORS_ALLOWED_ORIGINS` | Comma-separated allowed browser origins | `localhost:3000,8080`, `127.0.0.1:5500` |
| `GOOGLE_CLIENT_ID` | Optional Google Sign-In OAuth2 Client ID | Empty |
| `MIDTRANS_SERVER_KEY` | Midtrans Snap Server Key | Empty |
| `MIDTRANS_CLIENT_KEY` | Midtrans Snap Client Key | Empty |
| `MIDTRANS_IS_PRODUCTION` | Enable Midtrans production gateway (`true` / `false`) | `false` |
| `PAYMENT_ALLOW_SIMULATION` | Allow simulated payment fallback (keep `false` in prod) | `false` |
| `TRUST_PROXY_HEADERS` | Trust `X-Forwarded-For` behind a trusted reverse proxy | `false` |

---

## API Reference

The complete OpenAPI 3.0.3 contract (schemas, JWT bearer auth, and endpoints) is available in [`docs/openapi.yaml`](docs/openapi.yaml).

<details>
<summary><strong>Expand Core API Endpoint Summary</strong></summary>

| Domain | Method & Endpoint | Access |
| --- | --- | --- |
| **Auth** | `POST /api/auth/register`, `POST /api/auth/login`, `POST /api/auth/google`, `GET /api/auth/google/client-id` | Public |
| **Auth** | `GET /api/auth/verify` | Authenticated |
| **Events** | `GET /api/events`, `GET /api/events/upcoming`, `GET /api/events/featured`, `GET /api/events/search`, `GET /api/events/league/{league}`, `GET /api/events/stats`, `GET /api/events/{id}` | Public |
| **Events** | `POST /api/events`, `PUT /api/events/{id}`, `DELETE /api/events/{id}` | `ADMIN` |
| **Leagues** | `GET /api/leagues`, `GET /api/leagues/active`, `GET /api/leagues/{id}`, `GET /api/leagues/search` | Public |
| **Leagues** | `POST /api/leagues`, `PUT /api/leagues/{id}`, `DELETE /api/leagues/{id}` | `ADMIN` |
| **Bookings** | `POST /api/bookings`, `GET /api/bookings/my-bookings`, `POST /api/bookings/{bookingId}/cancel` | Authenticated |
| **Bookings** | `GET /api/bookings/{bookingReference}/qr` | Ticket Owner / Staff |
| **Bookings** | `POST /api/bookings/{bookingId}/confirm` | `CASHIER`, `ADMIN` |
| **Payments** | `GET /api/payments/client-key`, `POST /api/payments/notification` | Public / Signed Webhook |
| **Payments** | `GET /api/payments/status/{bookingReference}`, `POST /api/payments/sync-status/{orderId}` | Authenticated |
| **Profile** | `GET /api/profile`, `PUT /api/profile`, `POST /api/profile/change-password`, `GET /api/profile/stats` | Authenticated |
| **Wishlist** | `GET /api/wishlist/my-wishlist`, `POST /api/wishlist/add`, `DELETE /api/wishlist/remove/{eventId}`, `GET /api/wishlist/check/{eventId}` | Authenticated |
| **Cashier** | `GET /api/cashier/dashboard/bookings`, `GET /api/cashier/dashboard/bookings/{bookingReference}`, `GET /api/cashier/dashboard/bookings/status/{status}` | `CASHIER`, `ADMIN` |
| **Admin** | `GET/PUT /api/admin/profile`, `GET /api/admin/stats`, `GET /api/admin/users`, `GET /api/admin/users/search`, `DELETE /api/admin/users/{id}`, `GET /api/admin/bookings`, `GET /api/admin/audit-logs` | `ADMIN` |

</details>

---

## Security and Testing

### Automated Verification

Every push and pull request is automatically verified by [GitHub Actions CI](.github/workflows/ci.yml):

```bash
# Run Spring Boot context, security hardening, and functional integrity tests
./mvnw -B test

# Run zero-dependency static security & hardening audit
python3 scripts/security-audit.py --fail-on MEDIUM

# Validate syntax across all frontend ES6+ JavaScript modules
for f in src/main/resources/static/js/*.js; do node --check "$f"; done
```

| Test Suite | Coverage Focus |
| --- | --- |
| [`TicketBookingApplicationTests`](src/test/java/com/example/ticketbooking/TicketBookingApplicationTests.java) | Application context boot & bean wiring |
| [`SecurityHardeningTests`](src/test/java/com/example/ticketbooking/SecurityHardeningTests.java) | Role escalation prevention, webhook SHA-512/amount integrity, JWT revocation (`change-password` & `force-logout-all`), maintenance mode, booking anti-hoarding cap & auto-expiration |
| [`ProductionHardeningTests`](src/test/java/com/example/ticketbooking/controller/ProductionHardeningTests.java) | Google OAuth2 pre-account takeover & staff auto-link blocking, `prod` JWT fail-fast validation, `prod` default seeding lockout |
| [`FunctionalIntegrityTests`](src/test/java/com/example/ticketbooking/FunctionalIntegrityTests.java) | Concurrent seat locking, cancellation restoration, HMAC-signed QR verification, wishlist & dashboard flows |

For responsible vulnerability reporting and full defense-in-depth details, see [`SECURITY.md`](SECURITY.md).

---

## Project Structure

```text
Football-Ticket
├── .github/
│   ├── ISSUE_TEMPLATE/        # Bug report & feature request templates
│   ├── workflows/             # CI test/lint pipeline & Maven release publishing
│   └── PULL_REQUEST_TEMPLATE.md
├── docs/
│   ├── assets/                # Widescreen hero banner & UI showcase graphics
│   └── openapi.yaml           # OpenAPI 3.0.3 REST API specification
├── src/
│   ├── main/
│   │   ├── java/com/example/ticketbooking/
│   │   │   ├── config/        # SecurityConfig, CorsConfig, DataInitializer, StaticResourceConfig
│   │   │   ├── controller/    # Auth, Event, League, Booking, Payment, Profile, Wishlist, Admin, Cashier
│   │   │   ├── dto/           # Request & response contracts
│   │   │   ├── entity/        # User, Event, League, Booking, Wishlist JPA entities
│   │   │   ├── exception/     # GlobalExceptionHandler & domain exceptions
│   │   │   ├── repository/    # Spring Data JPA repositories (PESSIMISTIC_WRITE seat locks)
│   │   │   ├── security/      # JWT provider/filter, RateLimitFilter, PasswordValidationService
│   │   │   └── service/       # Booking, Event, League, Midtrans, ZXing QR, User, Wishlist services
│   │   └── resources/
│   │       ├── application.properties
│   │       ├── application-prod.properties
│   │       └── static/        # 21 HTML pages, modular CSS & ES6+ JS
│   └── test/java/com/example/ticketbooking/
│       ├── TicketBookingApplicationTests.java
│       ├── SecurityHardeningTests.java
│       └── FunctionalIntegrityTests.java
├── Dockerfile                 # Multi-stage non-root Eclipse Temurin 17 container
├── docker-compose.yml         # One-command local launch
├── .env.example               # Environment variable reference
├── CONTRIBUTING.md
├── SECURITY.md
├── CHANGELOG.md
└── LICENSE
```

---

## Roadmap

- [ ] PostgreSQL + Flyway production migration profile alongside H2 dev mode
- [ ] Stadium section / interactive seat-map selection per match tier
- [ ] Email & PDF ticket pass delivery with embedded QR code
- [ ] Swagger UI interactive explorer bundled with `docs/openapi.yaml`

---

## Contributing

Contributions, bug reports, and feature ideas are warmly welcome! Please read [`CONTRIBUTING.md`](CONTRIBUTING.md) before opening a pull request, and check [`CHANGELOG.md`](CHANGELOG.md) for recent changes.

## License

Licensed under the [MIT License](LICENSE). Copyright &copy; 2026 Alogo Situmorang.

---

<div align="center">
  <strong>If you found FootballTix helpful or inspiring, consider giving it a star on GitHub!</strong>
</div>
