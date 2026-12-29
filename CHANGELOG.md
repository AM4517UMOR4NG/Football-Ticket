# Changelog

All notable changes to FootballTix are documented in this file.

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project uses [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [1.6.0] - 2026-12-29

### Added
- Interactive SpringDoc OpenAPI 3 & Swagger UI (`springdoc-openapi-starter-webmvc-ui 2.8.6`, `OpenApiConfig` with `bearerAuth` HTTP JWT scheme) served at `/swagger-ui.html` and `/v3/api-docs` in local development and disabled by default in `prod` (`${SWAGGER_ENABLED:false}`).
- Micrometer Prometheus registry (`micrometer-registry-prometheus`) and custom domain counters in `TicketingMetrics` (`footballtix.bookings.placed`, `footballtix.bookings.cancelled`, `footballtix.bookings.expired`, `footballtix.gate.checkins`, `footballtix.payments.webhooks`, `footballtix.exports.csv`) exposed via ADMIN-guarded `GET /actuator/prometheus` (`hasRole("ADMIN")`).
- Server-side paginated and sorted Matches catalog UI in `events.html` and `events.js` consuming `GET /api/events/paged` with sort selector (`eventDate`, `price`, `availableSeats`, `title`), page size selector (`6`, `9`, `12`), live results summary, and accessible pagination bar.
- Architecture Decision Record `docs/adr/006-openapi-swagger-and-prometheus-observability.md`, unit tests (`OpenApiConfigTest`, `TicketingMetricsTest`), and end-to-end integration coverage in `TicketBookingApplicationTests` (**63 Java test classes** total).
- SAST controls #26 (`CTRL-SWAGGER-PROD-OFF`) and #27 (`CTRL-PROMETHEUS-RBAC`) in `scripts/security-audit.py` plus negative regression tests in `scripts/test_security_audit.py` (5 self-tests).
- Surefire JUnit failure annotations in `.github/workflows/ci.yml` for faster CI diagnostics.

### Changed
- Updated `.env.example`, `docs/DEPLOYMENT.md`, and `README.md` for `v1.6.0`.

## [1.5.0] - 2026-12-29

### Added
- Sanitized RFC-4180 CSV booking exports (`GET /api/admin/bookings/export` and `GET /api/cashier/dashboard/bookings/export`) backed by `CsvSanitizer` (OWASP formula injection neutralization for leading `=`, `+`, `-`, `@`, `\t`, `\r`) and `BookingExportService`, wired to Export CSV controls on both Admin and Cashier dashboards.
- Paginated, sorted, and filterable match catalog endpoint (`GET /api/events/paged`) returning `PageResponseDTO<EventDTO>` with bounded page size (`1..50`) and a strict sort allowlist (`eventDate`, `price`, `title`, `availableSeats`).
- Architecture Decision Record `docs/adr/005-csv-export-formula-protection-and-pagination.md` and updated OpenAPI 3.0.3 contracts in `docs/openapi.yaml`.
- 43 new Java test suites bringing total backend coverage to **61 test classes**, including all 18 controller unit suites, `BookingServiceTest`, `UserServiceTest`, `JwtAuthenticationFilterTest`, `UserPrincipalTest`, config/entity/DTO/Bean Validation suites, 5 `@DataJpaTest` repository slice suites verified against Flyway on both H2 and PostgreSQL 16, and security/export edge-case suites.
- SAST control #25 (`CTRL-CSV-SANITIZE`) in `scripts/security-audit.py` and a Python `unittest` self-test suite (`scripts/test_security_audit.py`) integrated into GitHub Actions CI and `Makefile`.
- Fast `make test-unit` target in `Makefile`.

### Changed
- Stabilized integration tests (`SecurityHardeningTests`, `FunctionalIntegrityTests`) by isolating the background `@Scheduled` pending-booking sweep interval during test execution.
- Streamlined `login.js` and `register.js` and delegated shared escaping, auth, and currency formatting helpers in `profile.js`, `admin-profile.js`, `admin-dashboard.js`, `events.js`, and `bookings.js` to `window.FT` (`layout.js`).
- Updated `CONTRIBUTING.md`, `docs/DEPLOYMENT.md`, and `README.md` for `v1.5.0`.

## [1.4.0] - 2026-12-29

### Added
- 12 focused JUnit 5 + Mockito unit test suites covering `JwtTokenProvider`, `PasswordValidationService`, `RequestCorrelationFilter`, `RateLimitFilter`, `SecurityAuditService`, `UserDetailsServiceImpl`, `QrCodeService`, `MidtransService`, `GlobalExceptionHandler`, `EventServiceImpl`, `LeagueServiceImpl`, and `WishlistService`.

### Changed
- Upgraded JJWT (`jjwt-api`, `jjwt-impl`, `jjwt-jackson`) from `0.11.5` to `0.13.0` and migrated `JwtTokenProvider` to the JJWT 0.13 fluent builder/parser API.
- Upgraded dependencies via Dependabot: `google-api-client` (`2.9.4`), `com.midtrans:java-library` (`3.2.2`), `jacoco-maven-plugin` (`0.8.16`), and Maven Wrapper (`3.10.3`).
- Grouped `io.jsonwebtoken:*` and `com.google.zxing:*` updates and pinned `eclipse-temurin` to the Java 17 LTS line in `.github/dependabot.yml`.
- Refactored `book-tickets.js` (removing 600+ lines of unused admin panel and speech-synthesis code), `wishlist.js`, and `cashier-dashboard.js` to reuse shared helpers from `layout.js`.
- Updated `docs/DEPLOYMENT.md` and `README.md` with Actuator liveness/readiness probe URLs, `X-Request-Id` proxy forwarding, and updated dependency versions.

## [1.3.0] - 2026-12-28

### Added
- Per-user `Idempotency-Key` support on `POST /api/bookings` (`X-Idempotent-Replayed: true` on safe retries, `409 Conflict` on payload mismatch, race-safe locking + unique DB constraint) backed by Flyway migration `V2__add_booking_idempotency_key.sql` and wired into `book-tickets.js`.
- Architecture Decision Record `docs/adr/004-idempotent-booking-and-flyway-migrations.md` and updated OpenAPI contract in `docs/openapi.yaml`.
- Spring Boot Actuator minimal health, liveness, and readiness probes (`/actuator/health`, `/actuator/health/liveness`, `/actuator/health/readiness`, `/actuator/info` with `show-details=never`) integrated into `Dockerfile` and `docker-compose.yml` healthchecks.
- `RequestCorrelationFilter` propagating or generating sanitized `X-Request-Id` headers across SLF4J MDC console logs, HTTP responses, CORS exposed headers, and `GlobalExceptionHandler` JSON error bodies.
- Live **PostgreSQL 16 + Flyway Integration** job (`postgres:16-alpine` service container), **Docker Image Build** verification job, and **JaCoCo coverage summary** in `.github/workflows/ci.yml`.
- Automated weekly dependency updates via `.github/dependabot.yml` (Maven, GitHub Actions, Docker).
- Upgraded `scripts/security-audit.py` to 24 static controls with `CTRL-FLYWAY-VALIDATE` and `CTRL-ACTUATOR-SAFE`.

### Changed
- Deduplicated over 120 KB of legacy discarded `<nav>` / `<footer>` shell markup across 16 `layout.js`-managed HTML pages and removed duplicate inline CSS from `contactus.html`, making Java the #1 language across the repository.
- Hardened test event queries in `SecurityHardeningTests` to be independent of PostgreSQL MVCC physical tuple ordering.

## [1.2.0] - 2026-12-28

### Added
- Stadium Gate QR Check-In API (`POST /api/cashier/dashboard/check-in`) verifying HMAC-SHA256 QR signatures with `PESSIMISTIC_WRITE` row locking, recording `checked_in_at` / `checked_in_by`, logging `TICKET_CHECKED_IN` audit events, and blocking double-entry replays (`409 Conflict`).
- Cashier Dashboard Gate QR Check-In Desk UI and direct row check-in button in `cashier-dashboard.html` / `cashier-dashboard.js`, plus OpenAPI contract documentation in `docs/openapi.yaml`.
- PostgreSQL 16 runtime support (`org.postgresql:postgresql`, `application-postgres.properties`, and PostgreSQL service in `docker-compose.yml`).
- Deterministic Flyway schema migrations (`src/main/resources/db/migration/V1__init_schema.sql`) enforced by `spring.jpa.hibernate.ddl-auto=validate` on both H2 and PostgreSQL.
- Automated integration tests covering HMAC QR check-in verification, concurrent double-scan locking, and Flyway schema migration history.

### Changed
- Cut frontend JavaScript footprint by more than 50% (over 8,400 lines removed) by deleting orphaned static assets (`global.js`, `refund-policy.js`, `index2.js`, `cashier-dashboard.css`, `landing.css`), consolidating shared helpers in `layout.js`, and rewriting bloated page scripts cleanly.
- Replaced placeholder team names and broken asset paths in `AboutController` with clean profile records.

## [1.1.0] - 2026-12-28

### Added
- GitHub Actions CI pipeline (`.github/workflows/ci.yml`) running JDK 17 Maven tests, JAR packaging, frontend JS syntax checks, and static security auditing (`scripts/security-audit.py`).
- Release workflow (`.github/workflows/maven-publish.yml`) attaching verified executable JARs and `SHA256SUMS.txt` to GitHub Releases.
- Multi-stage non-root `Dockerfile`, `.dockerignore`, `docker-compose.yml`, `Makefile`, and `.editorconfig`.
- OpenAPI 3.0.3 API specification (`docs/openapi.yaml`), Architecture Decision Records (`docs/adr/`), and production deployment guide (`docs/DEPLOYMENT.md`).
- Community standards: `CODE_OF_CONDUCT.md`, `CONTRIBUTING.md`, `SECURITY.md`, `.github/CODEOWNERS`, and structured Issue/PR templates.
- Automated regression suites in `SecurityHardeningTests`, `ProductionHardeningTests`, and `FunctionalIntegrityTests`.

### Security
- Upgraded `spring-boot-starter-parent` from EOL `3.1.5` to `3.4.5` and removed conflicting Servlet API 5.0.0 override.
- Disabled default `ADMIN`/`CASHIER` seeding when `prod` profile is active or `APP_SEED_DEFAULT_USERS=false`.
- Removed hardcoded fallback JWT secrets; added fail-fast validation in `prod` (`>= 64` bytes, rejects placeholders) and ephemeral 512-bit `SecureRandom` dev keys.
- Disabled H2 web console by default (`H2_CONSOLE_ENABLED=false`).
- Implemented real JWT revocation via `User.tokenVersion` (on password change) and `POST /api/admin/security/force-logout-all`, live maintenance mode (`503`), and bounded in-memory audit logs.
- Restricted QR pass generation to `CONFIRMED`/`COMPLETED` bookings (`409` otherwise) and embedded HMAC-SHA256 signatures verified via `MessageDigest.isEqual`.
- Blocked Google OAuth2 pre-account takeover (`409` on existing password accounts) and privileged staff auto-linking (`403`).
- Added per-user `PENDING` booking cap (`429`), `POST /api/bookings` and `POST /api/profile/change-password` rate limiting, scheduled stale booking expiration, and bounded IP map eviction.
- Added `Content-Security-Policy`, `Permissions-Policy`, and `Strict-Transport-Security` headers and sanitized unexpected `RuntimeException` error bodies.
- Fixed XSS sinks, broken SRI hashes, missing `rel="noopener noreferrer"` attributes, and state/modal bugs across static HTML and JavaScript modules.

## [1.0.0] - 2026-04-01

### Added
- Initial release of FootballTix with Spring Boot 3 / Java 17 backend, H2 JPA storage, and 6 seeded football leagues.
- JWT and Google OAuth2 authentication with `USER`, `CASHIER`, and `ADMIN` roles.
- Midtrans Snap payment integration and ZXing ISO/IEC 18004 PNG QR code generation.
- Static HTML5, Tailwind CSS, and vanilla ES6+ frontend across 21 pages.
