<div align="center">

<img src="docs/assets/banner.png" alt="FootballTix Banner" width="100%" />

# FootballTix

**Full-stack football match ticketing platform built with Spring Boot 3.4, Java 17, JPA row-level seat locking, Midtrans Snap payment verification, and HMAC-signed ZXing QR entry passes.**

<p>
  <a href="https://github.com/AM4517UMOR4NG/Football-Ticket/actions/workflows/ci.yml">
    <img src="https://github.com/AM4517UMOR4NG/Football-Ticket/actions/workflows/ci.yml/badge.svg" alt="CI Status" />
  </a>
  <a href="https://github.com/AM4517UMOR4NG/Football-Ticket/releases/latest">
    <img src="https://img.shields.io/github/v/release/AM4517UMOR4NG/Football-Ticket?style=flat&color=0e9f57" alt="Latest Release" />
  </a>
  <img src="https://img.shields.io/badge/Java-17-ED8B00?style=flat&logo=openjdk&logoColor=white" alt="Java 17" />
  <img src="https://img.shields.io/badge/Spring%20Boot-3.4.5-6DB33F?style=flat&logo=springboot&logoColor=white" alt="Spring Boot 3.4.5" />
  <img src="https://img.shields.io/badge/Docker-Ready-2496ED?style=flat&logo=docker&logoColor=white" alt="Docker Ready" />
  <a href="LICENSE">
    <img src="https://img.shields.io/badge/License-MIT-0e9f57?style=flat" alt="MIT License" />
  </a>
  <a href="https://github.com/AM4517UMOR4NG/Football-Ticket/stargazers">
    <img src="https://img.shields.io/github/stars/AM4517UMOR4NG/Football-Ticket?style=flat&color=0e9f57" alt="GitHub Stars" />
  </a>
</p>

<p>
  <a href="#preview">Preview</a> &bull;
  <a href="#core-features">Features</a> &bull;
  <a href="#architecture">Architecture</a> &bull;
  <a href="#quick-start">Quick Start</a> &bull;
  <a href="#api-reference">API Reference</a> &bull;
  <a href="#security-and-testing">Security &amp; Tests</a> &bull;
  <a href="#documentation">Docs</a>
</p>

</div>

---

## Preview

<div align="center">
  <img src="docs/assets/showcase.png" alt="FootballTix v1.6.0 Live UI Composite: Dark Mode Home, Paginated Match Catalog, Digital QR Pass, and Cashier Gate Check-In Desk" width="100%" />
  <p><sub>Captured directly from a running <b>FootballTix v1.6.0</b> instance: matchday theming, server-side paginated fixtures, ZXing HMAC-SHA256 digital QR passes, and the Cashier Gate Check-In desk.</sub></p>
</div>

### Interface Gallery

<table>
  <tr>
    <td width="50%" align="center" valign="top">
      <img src="docs/assets/ui-home-dark.png" alt="FootballTix Dark Mode Matchday Home" width="100%" />
      <br />
      <sub><b>Dark Mode Matchday Home</b><br />High-contrast dark theme with live box office league and fixture counters.</sub>
    </td>
    <td width="50%" align="center" valign="top">
      <img src="docs/assets/ui-home-light.png" alt="FootballTix Light Mode Box Office" width="100%" />
      <br />
      <sub><b>Light Mode Box Office</b><br />Daylight theme powered by the shared <code>layout.js</code> shell and persistent theme toggle.</sub>
    </td>
  </tr>
  <tr>
    <td width="50%" align="center" valign="top">
      <img src="docs/assets/ui-catalog.png" alt="FootballTix Paginated and Sorted Matches Catalog" width="100%" />
      <br />
      <sub><b>Paginated &amp; Sorted Matches Catalog</b><br />Server-side sorting, league filters, configurable page sizes, and Grid/List view switching.</sub>
    </td>
    <td width="50%" align="center" valign="top">
      <img src="docs/assets/ui-checkout.png" alt="FootballTix Ticket Checkout and Seat Allocation" width="100%" />
      <br />
      <sub><b>Ticket Checkout &amp; Live Seat Counts</b><br />Real-time remaining seat availability and order summary backed by <code>PESSIMISTIC_WRITE</code> locks.</sub>
    </td>
  </tr>
  <tr>
    <td width="50%" align="center" valign="top">
      <img src="docs/assets/ui-qr-pass.png" alt="FootballTix My Bookings and HMAC-SHA256 Digital QR Pass" width="100%" />
      <br />
      <sub><b>My Bookings &amp; Digital QR Pass</b><br />Downloadable ISO/IEC 18004 ZXing PNG ticket passes signed with HMAC-SHA256.</sub>
    </td>
    <td width="50%" align="center" valign="top">
      <img src="docs/assets/ui-cashier.png" alt="FootballTix Cashier Gate QR Check-In Desk" width="100%" />
      <br />
      <sub><b>Cashier Gate Check-In Desk</b><br />Live box office KPIs, HMAC QR verification with anti-replay locking, and sanitized CSV export.</sub>
    </td>
  </tr>
  <tr>
    <td width="50%" align="center" valign="top">
      <img src="docs/assets/ui-admin.png" alt="FootballTix Admin Analytics Dashboard" width="100%" />
      <br />
      <sub><b>Admin Analytics Dashboard</b><br />Real-time user and booking charts alongside league/match CRUD, maintenance mode, and JWT revocation.</sub>
    </td>
    <td width="50%" align="center" valign="top">
      <img src="docs/assets/ui-swagger.png" alt="FootballTix Interactive OpenAPI 3 Swagger UI" width="100%" />
      <br />
      <sub><b>Interactive OpenAPI 3 / Swagger UI</b><br />Built-in OAS 3.1 explorer with JWT Bearer auth (disabled by default in <code>prod</code>).</sub>
    </td>
  </tr>
</table>

### Role Workspaces

| Role | Capabilities | Pages |
| --- | --- | --- |
| **`USER`** | Search, sort, and page through fixtures across 6 seeded leagues, manage wishlist, reserve (with `Idempotency-Key` retry protection) and cancel tickets, pay via Midtrans Snap, download HMAC-signed QR passes, manage profile and password | `index.html`, `events.html`, `book-tickets.html`, `bookings.html`, `profile.html` |
| **`CASHIER`** | Look up reservations by booking reference, filter by status, confirm counter payments, verify HMAC-signed matchday QR passes at the gate with anti-double-entry locking, and export sanitized CSV ledgers | `cashier-dashboard.html` |
| **`ADMIN`** | Match and league CRUD, revenue and booking stats, user management, sanitized CSV booking exports, authenticated Prometheus metrics scraping (`/actuator/prometheus`), live security audit logs, maintenance mode (`503`), and global JWT revocation | `admin-dashboard.html`, `admin-profile.html` |

---

## Core Features

- **Concurrency-Safe & Idempotent Bookings**: JPA `PESSIMISTIC_WRITE` row locks (`EventRepository.findByIdForUpdate`) prevent seat overselling during concurrent purchases, while optional per-user `Idempotency-Key` headers (`X-Idempotent-Replayed: true`, `409 Conflict` on payload mismatch) prevent duplicate reservations on network retries. Per-user pending caps (`429`) and a scheduled expiration sweep (`BookingService.expireStalePendingBookings`) stop unpaid seat hoarding.
- **Verified Midtrans Snap Checkout**: Server-to-server webhook handling (`POST /api/payments/notification`) validates constant-time SHA-512 signatures (`MessageDigest.isEqual`), checks exact `gross_amount` equality, and ignores late updates on terminal (`CANCELLED` / `COMPLETED`) bookings.
- **HMAC-Signed QR Passes & Gate Check-In**: Google ZXing generates ISO/IEC 18004 PNG passes (`GET /api/bookings/{bookingReference}/qr`) exclusively for `CONFIRMED` or `COMPLETED` bookings with domain-derived HMAC-SHA256 signatures. At the stadium gate, `POST /api/cashier/dashboard/check-in` verifies signatures, locks the booking row (`PESSIMISTIC_WRITE`), stamps `checkedInAt` / `checkedInBy`, and blocks double-entry replays (`409 Conflict`).
- **Sanitized CSV Reporting & Server-Side Paginated Fixtures**: Staff export booking and gate check-in ledgers (`GET /api/admin/bookings/export`, `GET /api/cashier/dashboard/bookings/export`) with RFC-4180 quoting and OWASP spreadsheet formula neutralization (`CsvSanitizer`), while `events.html` / `events.js` consume `GET /api/events/paged` with server-side sorting, configurable page sizes, and accessible pagination controls (`PageResponseDTO`).
- **PostgreSQL 16 + Multi-Version Flyway Migrations**: Deterministic SQL migrations (`V1__init_schema.sql`, `V2__add_booking_idempotency_key.sql`) run on startup and are strictly enforced by `spring.jpa.hibernate.ddl-auto=validate` on both H2 and live PostgreSQL 16 in CI, Docker Compose, and `prod`.
- **Interactive OpenAPI Docs & Prometheus Observability**: SpringDoc OpenAPI 3 exposes Swagger UI (`/swagger-ui.html`, `/v3/api-docs`, disabled by default in `prod` via `SWAGGER_ENABLED=false`), Micrometer + `TicketingMetrics` export JVM and domain counters (`footballtix_*`) via ADMIN-guarded `GET /actuator/prometheus`, Actuator exposes minimal health/liveness/readiness probes (`show-details=never`), and `RequestCorrelationFilter` attaches a sanitized `X-Request-Id` across response headers, SLF4J MDC logs, and JSON error bodies.
- **Stateless Auth with Active Revocation**: HS512 JWTs with `User.tokenVersion` (immediately revoking old tokens on password change), global admin `force-logout-all`, and hardened Google OAuth2 sign-in (`emailVerified` enforcement plus protection against pre-account takeover and staff auto-linking).
- **Production-Safe Defaults**: H2 console disabled by default (`H2_CONSOLE_ENABLED=false`), dev account seeding locked out in `prod`, fail-fast `JWT_SECRET` validation in `prod`, ephemeral 512-bit `SecureRandom` dev signing keys, and strict HTTP security headers (`CSP`, `HSTS`, `Permissions-Policy`, `X-Frame-Options`).
- **Lean DRY Frontend**: 21 responsive HTML5 pages sharing a unified layout shell (`layout.js` / `window.FT`), compact vanilla ES6+ modules, XSS-safe DOM rendering, and automated JS syntax checks in CI.

---

## Architecture

### System Overview

```mermaid
flowchart LR
    UI["Web UI (HTML5 / Tailwind / ES6+)"] --> SEC["RequestCorrelationFilter (X-Request-Id) + Spring Security + RateLimitFilter"]
    SEC --> CTRL["REST Controllers + Swagger UI + Actuator (/health, ADMIN /prometheus)"]
    CTRL --> SVC["Services (Booking + Idempotency, CSV Export, TicketingMetrics, Midtrans, ZXing QR, User, Event, Wishlist)"]
    SVC --> DB[("PostgreSQL 16 / H2 + Flyway V1/V2 (PESSIMISTIC_WRITE Locks)")]
    SVC --> MID["Midtrans Snap API & Signed Webhooks"]
    SVC --> OAUTH["Google OAuth2 Token Verifier"]
    SVC --> QR["ZXing PNG QR + HMAC-SHA256 Signer & Gate Verifier"]
```

### Ticket Booking, Payment, and Gate Check-In Flow

```mermaid
sequenceDiagram
    autonumber
    actor Fan as Fan (USER)
    actor Gate as Gate Staff (CASHIER)
    participant API as Booking, Payment & Gate API
    participant DB as PostgreSQL / H2 (PESSIMISTIC_WRITE)
    participant Midtrans as Midtrans Snap
    participant ZXing as ZXing QR Service

    Fan->>API: POST /api/bookings (JWT + Idempotency-Key + eventId + qty)
    API->>DB: Check Idempotency-Key, lock event row FOR UPDATE, enforce pending cap
    DB-->>API: Decrement availableSeats & save PENDING booking
    API->>Midtrans: Create Snap transaction (callback APP_BASE_URL)
    Midtrans-->>API: snapToken
    API-->>Fan: 200 OK (bookingReference + snapToken + X-Request-Id)

    Fan->>Midtrans: Complete payment in Snap checkout
    Midtrans->>API: POST /api/payments/notification (SHA-512 signature)
    API->>API: Verify constant-time SHA-512 & exact gross_amount
    API->>DB: Mark booking CONFIRMED
    API-->>Midtrans: 200 OK

    Fan->>API: GET /api/bookings/{bookingReference}/qr (JWT)
    API->>API: Verify owner/staff & CONFIRMED status
    API->>ZXing: Sign payload (HMAC-SHA256) & render PNG QR
    ZXing-->>Fan: 200 OK (image/png)

    Gate->>API: POST /api/cashier/dashboard/check-in (qrPayload)
    API->>ZXing: Verify HMAC-SHA256 signature & extract REF
    API->>DB: Lock booking row FOR UPDATE, require CONFIRMED -> mark COMPLETED
    DB-->>API: Persist checkedInAt & checkedInBy (replays -> 409 Conflict)
    API-->>Gate: 200 OK (entry receipt)
```

For rationale behind concurrency locking, token revocation, webhook handling, idempotent migrations, CSV export protection, and observability controls, see the [Architecture Decision Records](docs/adr/README.md).

---

## Tech Stack

| Layer | Technologies |
| --- | --- |
| **Backend** | Java 17, Spring Boot 3.4.5, Spring Web, Spring Data JPA, Spring Security, Spring Boot Actuator, SpringDoc OpenAPI 2.8.6, Bean Validation |
| **Authentication** | JJWT 0.13.0 (HS512), Google API Client 2.9.4 (`emailVerified` check), BCrypt |
| **Payments & QR** | Midtrans Java Library 3.2.2 (Snap), Google ZXing Core & JavaSE 3.6.0 |
| **Database & Migrations** | PostgreSQL 16 (`postgres`/`prod` profiles & CI), H2 (`mem:testdb` for local/CI), Flyway (`V1`, `V2`), Hibernate `ddl-auto=validate` |
| **Observability & Quality** | Micrometer Prometheus (`TicketingMetrics`), Actuator Probes, `X-Request-Id` SLF4J MDC Tracing, JaCoCo 0.8.16 Coverage, 63 Java Test Suites, 27-Control SAST Auditor + Self-Tests |
| **Frontend** | Static HTML5 (21 pages), Tailwind CSS, Barlow & Barlow Condensed, Shared `layout.js` Shell & Vanilla ES6+ |
| **DevOps & CI** | Multi-stage non-root Docker (Eclipse Temurin 17 Alpine), Docker Compose (App + PostgreSQL 16), Makefile, Dependabot, 5-Job GitHub Actions CI |

---

## Quick Start

### Option 1: Docker Compose (App + PostgreSQL 16)

```bash
git clone https://github.com/AM4517UMOR4NG/Football-Ticket.git
cd Football-Ticket
docker compose up --build
```

This starts PostgreSQL 16 (`postgres:16-alpine`), runs Flyway migrations automatically, validates the JPA schema, and exposes the app at [http://localhost:8080](http://localhost:8080).

### Option 2: Maven Wrapper (Local JDK 17+)

```bash
git clone https://github.com/AM4517UMOR4NG/Football-Ticket.git
cd Football-Ticket

# Linux / macOS
./mvnw spring-boot:run
# or via Makefile
make run

# Windows PowerShell
.\mvnw.cmd spring-boot:run
```

Open [http://localhost:8080](http://localhost:8080).

### Default Local Dev Accounts

Seeded automatically only outside the `prod` profile when `APP_SEED_DEFAULT_USERS=true`:

| Role | Username | Password |
| --- | --- | --- |
| `ADMIN` | `Alogo12` | `Alogo.situ24` |
| `CASHIER` | `cashier1` | `Alogo.situ24` |

> Standard fan (`USER`) accounts can be registered at `/register.html` (`POST /api/auth/register`). Passwords require at least 8 characters with uppercase, lowercase, a digit, and a special character. Self-registration always assigns `USER`.

### Environment Variables

See [`.env.example`](.env.example) for the complete template and [`docs/DEPLOYMENT.md`](docs/DEPLOYMENT.md) for production requirements.

| Variable | Description | Local Default |
| --- | --- | --- |
| `SPRING_PROFILES_ACTIVE` | Active profile (empty for H2, `postgres` for Docker Compose, `prod` for production) | Empty (H2) / `postgres` (`docker-compose.yml`) |
| `SPRING_DATASOURCE_URL` | PostgreSQL JDBC URL (used in `postgres` and `prod` profiles) | `jdbc:postgresql://localhost:5432/footballtix` |
| `SPRING_DATASOURCE_USERNAME` | PostgreSQL username (used in `postgres` and `prod` profiles) | `footballtix` |
| `SPRING_DATASOURCE_PASSWORD` | PostgreSQL password (required in `prod`) | `footballtix` (local Compose only) |
| `APP_BASE_URL` | Public base URL for Midtrans Snap redirect callbacks | `http://localhost:8080` |
| `JWT_SECRET` | HS512 signing key (required in `prod`, >= 64 bytes) | Empty (ephemeral 512-bit `SecureRandom` in dev) |
| `JWT_EXPIRATION` | Token lifetime in milliseconds | `86400000` (24h) |
| `H2_CONSOLE_ENABLED` | Enable `/h2-console` (always `false` in `prod` & `Dockerfile`) | `false` |
| `APP_SEED_DEFAULT_USERS` | Seed local dev `ADMIN`/`CASHIER` (always `false` in `prod`) | `true` (local) / `false` (`Dockerfile`) |
| `SWAGGER_ENABLED` | Enable interactive `/swagger-ui.html` and `/v3/api-docs` (defaults to `false` in `prod`) | `true` (local) / `false` (`prod`) |
| `CORS_ALLOWED_ORIGINS` | Comma-separated allowed browser origins (no `*` in `prod`) | `localhost:3000,8080`, `127.0.0.1:5500` |
| `GOOGLE_CLIENT_ID` | Optional Google OAuth2 Client ID | Empty |
| `MIDTRANS_SERVER_KEY` | Midtrans Snap Server Key | Empty |
| `MIDTRANS_CLIENT_KEY` | Midtrans Snap Client Key | Empty |
| `MIDTRANS_IS_PRODUCTION` | Enable Midtrans production gateway (`true` / `false`) | `false` |
| `PAYMENT_ALLOW_SIMULATION` | Dev simulation toggle (forced `false` in `prod`) | `false` |
| `MAX_PENDING_BOOKINGS_PER_USER` | Unpaid `PENDING` reservation cap per user | `5` |
| `PENDING_BOOKING_TTL_MINUTES` | Auto-expiration window for unpaid `PENDING` reservations | `30` |
| `TRUST_PROXY_HEADERS` | Trust `X-Forwarded-For` behind a trusted reverse proxy | `false` |

---

## API Reference

The full OpenAPI 3.0.3 schema is available in [`docs/openapi.yaml`](docs/openapi.yaml). When running locally (`SWAGGER_ENABLED=true`), interactive Swagger UI is served at [`http://localhost:8080/swagger-ui.html`](http://localhost:8080/swagger-ui.html) with live OpenAPI JSON at `/v3/api-docs` (disabled by default in `prod`).

<details>
<summary><strong>Expand Endpoint Summary</strong></summary>

| Domain | Method & Endpoint | Access |
| --- | --- | --- |
| **Auth** | `POST /api/auth/register`, `POST /api/auth/login`, `POST /api/auth/google`, `GET /api/auth/google/client-id` | Public |
| **Auth** | `GET /api/auth/verify` | Authenticated |
| **Events** | `GET /api/events`, `GET /api/events/paged`, `GET /api/events/upcoming`, `GET /api/events/featured`, `GET /api/events/search`, `GET /api/events/league/{league}`, `GET /api/events/stats`, `GET /api/events/{id}` | Public |
| **Events** | `POST /api/events`, `PUT /api/events/{id}`, `DELETE /api/events/{id}` | `ADMIN` |
| **Leagues** | `GET /api/leagues`, `GET /api/leagues/active`, `GET /api/leagues/{id}`, `GET /api/leagues/search` | Public |
| **Leagues** | `POST /api/leagues`, `PUT /api/leagues/{id}`, `DELETE /api/leagues/{id}` | `ADMIN` |
| **Bookings** | `POST /api/bookings`, `GET /api/bookings/my-bookings`, `POST /api/bookings/{bookingId}/cancel` | Authenticated |
| **Bookings** | `GET /api/bookings/{bookingReference}/qr` | Owner / Staff (`CONFIRMED` only) |
| **Bookings** | `POST /api/bookings/{bookingId}/confirm` | `CASHIER`, `ADMIN` |
| **Payments** | `GET /api/payments/client-key`, `POST /api/payments/notification` | Public / Signed Webhook |
| **Payments** | `GET /api/payments/status/{bookingReference}`, `POST /api/payments/sync-status/{orderId}` | Authenticated |
| **Profile** | `GET /api/profile`, `PUT /api/profile`, `POST /api/profile/change-password`, `GET /api/profile/stats` | Authenticated |
| **Wishlist** | `GET /api/wishlist/my-wishlist`, `POST /api/wishlist/add`, `DELETE /api/wishlist/remove/{eventId}`, `GET /api/wishlist/check/{eventId}` | Authenticated |
| **Cashier** | `GET /api/cashier/dashboard/bookings`, `GET /api/cashier/dashboard/bookings/{bookingReference}`, `GET /api/cashier/dashboard/bookings/status/{status}`, `GET /api/cashier/dashboard/bookings/export`, `POST /api/cashier/dashboard/check-in` | `CASHIER`, `ADMIN` |
| **Admin** | `GET/PUT /api/admin/profile`, `GET /api/admin/stats`, `GET /api/admin/users`, `GET /api/admin/users/search`, `DELETE /api/admin/users/{id}`, `GET /api/admin/bookings`, `GET /api/admin/bookings/export`, `GET /api/admin/audit-logs`, `POST /api/admin/system/maintenance`, `POST /api/admin/security/force-logout-all` | `ADMIN` |
| **Ops** | `GET /actuator/health`, `GET /actuator/health/liveness`, `GET /actuator/health/readiness`, `GET /actuator/info` | Public (read-only probes, `show-details=never`) |
| **Ops** | `GET /actuator/prometheus` | `ADMIN` (Prometheus JVM + `footballtix_*` domain counters) |
| **Docs** | `GET /swagger-ui.html`, `GET /v3/api-docs` | Dev only (`SWAGGER_ENABLED=false` in `prod`) |

</details>

---

## Security and Testing

Every push and pull request runs all five jobs in [GitHub Actions CI](.github/workflows/ci.yml): JDK 17 tests + JaCoCo coverage summary on H2, full integration and `@DataJpaTest` repository slice tests against live **PostgreSQL 16** (`postgres:16-alpine`), multi-stage **Docker Image Build**, frontend JS syntax validation, and the 27-control SAST security audit plus Python auditor self-tests:

```bash
# Run the full local verification suite (tests + JaCoCo + JS syntax + SAST audit + self-tests)
make check

# Or run individual stages:
make test-unit
./mvnw -B test
make test-postgres
make audit
for f in src/main/resources/static/js/*.js; do node --check "$f"; done
```

| Test Suite | Coverage Focus |
| --- | --- |
| [`TicketBookingApplicationTests`](src/test/java/com/example/ticketbooking/TicketBookingApplicationTests.java) | Context boot, Flyway `V1` + `V2` migrations & Hibernate `validate`, Actuator health/liveness/readiness probes, OpenAPI `/v3/api-docs` & ADMIN-guarded `/actuator/prometheus` domain metrics, `X-Request-Id` propagation & injection sanitization, default seeding, login & JWT verification |
| [`SecurityHardeningTests`](src/test/java/com/example/ticketbooking/SecurityHardeningTests.java) | Role escalation blocking, webhook SHA-512 & amount integrity, JWT revocation (`change-password` & `force-logout-all`), maintenance mode, booking anti-hoarding cap & expiration, security headers |
| [`ProductionHardeningTests`](src/test/java/com/example/ticketbooking/controller/ProductionHardeningTests.java) | Google OAuth2 pre-account takeover & staff auto-link prevention, `prod` JWT fail-fast validation, `prod` default seeding lockout |
| [`FunctionalIntegrityTests`](src/test/java/com/example/ticketbooking/FunctionalIntegrityTests.java) | Concurrent seat locking, `Idempotency-Key` replay/conflict/concurrency retries, sanitized CSV export & `/api/events/paged`, cancellation seat restoration, HMAC-signed QR verification, gate check-in anti-double-entry & concurrency |
| **JPA Repository Slice Suites (5 classes)** | `@DataJpaTest` (`Replace.NONE`) tests across `UserRepository`, `LeagueRepository`, `EventRepository`, `BookingRepository` (`PESSIMISTIC_WRITE` + `uk_bookings_user_idempotency`), and `WishlistRepository` executed on both H2 and live PostgreSQL 16 |
| **Controller, Service, Security, Metrics, Entity & DTO Unit Suites (54 classes)** | Fast isolated JUnit 5 + Mockito suites covering all 18 controllers, `BookingService`, `BookingExportService`, `TicketingMetrics`, `OpenApiConfig`, `UserService`, `EventServiceImpl`, `LeagueServiceImpl`, `WishlistService`, `QrCodeService`, `MidtransService`, `JwtTokenProvider`, `JwtAuthenticationFilter`, `RateLimitFilter`, `RequestCorrelationFilter`, `SecurityAuditService`, `PasswordValidationService`, `CsvSanitizer`, `GlobalExceptionHandler`, config classes, JPA entities, and Jakarta Bean Validation |
| **SAST Self-Test Suite (`scripts/test_security_audit.py`)** | Python `unittest` regression tests (5 tests) verifying all 27 static controls pass cleanly on the repo and catch missing CSV formula neutralization, committed `.env` files, public `/actuator/prometheus`, or prod-enabled Swagger UI |

Vulnerability reporting guidelines are documented in [`SECURITY.md`](SECURITY.md).

---

## Documentation

- [`docs/DEPLOYMENT.md`](docs/DEPLOYMENT.md): Production deployment checklist, environment variables, PostgreSQL setup, Prometheus scraping, and TLS reverse proxy guide.
- [`docs/adr/`](docs/adr/README.md): Architecture Decision Records (001-006) covering row locking, JWT revocation & QR signing, webhook integrity, idempotent bookings + Flyway migrations, CSV formula protection + catalog pagination, and Swagger UI + Prometheus observability.
- [`docs/openapi.yaml`](docs/openapi.yaml): OpenAPI 3.0.3 REST contract.
- [`CHANGELOG.md`](CHANGELOG.md): Release history.

---

## Project Structure

```text
Football-Ticket
├── .github/
│   ├── ISSUE_TEMPLATE/        # Bug report, feature request, and issue chooser config
│   ├── workflows/             # 5-job CI pipeline (ci.yml) and release artifact packaging
│   ├── CODEOWNERS
│   ├── dependabot.yml         # Automated Maven, GitHub Actions, and Docker updates
│   └── PULL_REQUEST_TEMPLATE.md
├── docs/
│   ├── adr/                   # Architecture Decision Records (001-006)
│   ├── assets/                # v1.6.0 banner, hero showcase composite, and live UI screenshots
│   ├── DEPLOYMENT.md          # Production deployment checklist
│   └── openapi.yaml           # OpenAPI 3.0.3 specification
├── scripts/
│   ├── security-audit.py      # Zero-dependency 27-control SAST & hardening auditor
│   └── test_security_audit.py # Python unittest self-test suite for the SAST auditor
├── src/
│   ├── main/
│   │   ├── java/com/example/ticketbooking/
│   │   │   ├── config/        # SecurityConfig, OpenApiConfig, CorsConfig, DataInitializer, StaticResourceConfig
│   │   │   ├── controller/    # 18 REST & view controllers for auth, catalog, bookings, payments, admin, cashier
│   │   │   ├── dto/           # Request, response, and PageResponseDTO contracts
│   │   │   ├── entity/        # User, Event, League, Booking, Wishlist JPA entities
│   │   │   ├── exception/     # GlobalExceptionHandler, ResourceNotFoundException, IdempotencyConflictException
│   │   │   ├── metrics/       # TicketingMetrics domain Micrometer/Prometheus counters
│   │   │   ├── repository/    # Spring Data JPA repositories (PESSIMISTIC_WRITE locks)
│   │   │   ├── security/      # RequestCorrelationFilter, JwtTokenProvider, JwtAuthenticationFilter, RateLimitFilter, SecurityAuditService
│   │   │   ├── service/       # Booking, BookingExport, Event, League, Midtrans, ZXing QR, User, Wishlist services
│   │   │   └── util/          # CsvSanitizer (RFC-4180 + OWASP formula neutralization)
│   │   └── resources/
│   │       ├── db/migration/  # Multi-version Flyway SQL migrations (V1, V2)
│   │       ├── application.properties
│   │       ├── application-postgres.properties
│   │       ├── application-prod.properties
│   │       └── static/        # 21 HTML pages sharing layout.js shell, modular CSS & ES6+ JS
│   └── test/java/com/example/ticketbooking/  # 63 unit, @DataJpaTest repository slice, and integration test suites
├── Dockerfile                 # Multi-stage non-root Eclipse Temurin 17 container (/actuator/health)
├── docker-compose.yml         # App + PostgreSQL 16 stack with Actuator & pg_isready healthchecks
├── Makefile                   # Dev, unit test, Postgres, coverage, SAST audit, and Docker shortcuts
├── .editorconfig
├── .env.example
├── CODE_OF_CONDUCT.md
├── CONTRIBUTING.md
├── SECURITY.md
├── CHANGELOG.md
└── LICENSE
```

---

## Contributing & License

Contributions are welcome; see [`CONTRIBUTING.md`](CONTRIBUTING.md) and [`CODE_OF_CONDUCT.md`](CODE_OF_CONDUCT.md).

Licensed under the [MIT License](LICENSE). Copyright &copy; 2026 Alogo Situmorang.
