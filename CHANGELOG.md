# Changelog

All notable changes to **FootballTix** are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

---

## [Unreleased]

### Added
- GitHub Actions CI workflow (`.github/workflows/ci.yml`) running JDK 17 Maven tests, Spring Boot packaging, and Node.js syntax checks across all static JavaScript modules.
- Multi-stage non-root `Dockerfile`, `.dockerignore`, and one-command `docker-compose.yml` for containerized deployment.
- OpenAPI 3.0.3 REST API specification (`docs/openapi.yaml`).
- Open-source community documentation and governance templates (`CONTRIBUTING.md`, `SECURITY.md`, `CHANGELOG.md`, Issue/PR templates, and `.github/dependabot.yml`).
- Widescreen hero banner and UI showcase graphics (`docs/assets/banner.png`, `docs/assets/showcase.png`) plus Mermaid architecture and booking sequence diagrams in `README.md`.
- `APP_BASE_URL` configuration in `.env.example` for configurable Midtrans Snap callback redirects.

### Security & Bug Fixes
- Enforced server-side booking ownership checks, constant-time Midtrans webhook SHA-512 verification, `gross_amount` validation, and `PESSIMISTIC_WRITE` row locking for seat reservations and cancellations.
- Hardened JWT validation, password policy checks, role guards (`@PreAuthorize`), CORS allowlisting, rate-limit key hygiene, and exception handling across Spring Boot controllers and services.
- Resolved XSS sinks, auth state synchronization, QR download/display flows, booking/wishlist state handling, and modal/accessibility defects across all 21 static HTML pages and 23 JavaScript modules.
- Expanded automated test coverage in `SecurityHardeningTests` and `FunctionalIntegrityTests`.

---

## [1.0.0] - 2026-04-01

### Added
- Initial release of **FootballTix** matchday football ticketing platform.
- Spring Boot 3.1.5 / Java 17 backend with H2 JPA storage, 6 seeded football leagues, and automatic dev account seeding.
- JWT + Google OAuth2 authentication and RBAC dashboards for `USER`, `CASHIER`, and `ADMIN`.
- Midtrans Snap payment gateway integration and ZXing ISO/IEC 18004 PNG QR pass generation.
- Matchday Editorial static frontend built with Tailwind CSS and vanilla ES6+ JavaScript.
