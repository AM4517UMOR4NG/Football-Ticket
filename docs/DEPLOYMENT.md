# Production Deployment Guide

This checklist covers running FootballTix outside local development.

## 1. Required Environment Variables

Run the application with the `prod` Spring profile (`SPRING_PROFILES_ACTIVE=prod`). Startup will fail fast if `JWT_SECRET` is missing, shorter than 64 bytes, or uses a placeholder value.

| Variable | Required in Prod | Notes |
| --- | --- | --- |
| `SPRING_PROFILES_ACTIVE` | Yes | Set to `prod` |
| `JWT_SECRET` | Yes | Cryptographically random secret, >= 64 characters (e.g., `openssl rand -hex 48`) |
| `APP_BASE_URL` | Yes | Public HTTPS origin (e.g., `https://tickets.yourdomain.com`) |
| `CORS_ALLOWED_ORIGINS` | Yes | Exact comma-separated frontend origins, no wildcards (`*`) |
| `H2_CONSOLE_ENABLED` | Keep `false` | Forced `false` in `application-prod.properties` and `Dockerfile` |
| `APP_SEED_DEFAULT_USERS` | Keep `false` | Default dev `ADMIN`/`CASHIER` seeding is disabled in `prod` |
| `SWAGGER_ENABLED` | Keep `false` | Interactive Swagger UI and `/v3/api-docs` default to `false` in `prod` |
| `MIDTRANS_SERVER_KEY` | For live checkout | Midtrans production Server Key |
| `MIDTRANS_CLIENT_KEY` | For live checkout | Midtrans production Client Key |
| `MIDTRANS_IS_PRODUCTION` | For live checkout | `true` for live Midtrans, `false` for Sandbox |
| `PAYMENT_ALLOW_SIMULATION` | Keep `false` | Forced `false` in `application-prod.properties` |
| `GOOGLE_CLIENT_ID` | Optional | Google OAuth2 Web Client ID (leave empty to disable Google Sign-In) |
| `TRUST_PROXY_HEADERS` | Reverse proxy only | Set `true` only behind a trusted reverse proxy that overwrites `X-Forwarded-For` |

## 2. Database and Flyway Migrations

Local `./mvnw spring-boot:run` uses H2 in-memory storage, while `docker compose up --build` boots a persistent **PostgreSQL 16** container (`postgres` profile). In both modes, Flyway automatically executes `src/main/resources/db/migration/V1__init_schema.sql` and `V2__add_booking_idempotency_key.sql`, and Hibernate verifies schema parity via `spring.jpa.hibernate.ddl-auto=validate`.

For managed PostgreSQL in production (`SPRING_PROFILES_ACTIVE=prod`), provide:

```bash
SPRING_DATASOURCE_URL=jdbc:postgresql://db-host:5432/footballtix
SPRING_DATASOURCE_USERNAME=footballtix
SPRING_DATASOURCE_PASSWORD=<strong-password>
```

## 3. Running the Container Image

Build and run the multi-stage non-root Docker image:

```bash
docker build -t footballtix:1.6.0 .

docker run -d \
  --name footballtix \
  -p 8080:8080 \
  -e SPRING_PROFILES_ACTIVE=prod \
  -e SPRING_DATASOURCE_URL="jdbc:postgresql://db-host:5432/footballtix" \
  -e SPRING_DATASOURCE_USERNAME="footballtix" \
  -e SPRING_DATASOURCE_PASSWORD="$DB_PASSWORD" \
  -e JWT_SECRET="$(openssl rand -hex 48)" \
  -e APP_BASE_URL="https://tickets.example.com" \
  -e CORS_ALLOWED_ORIGINS="https://tickets.example.com" \
  -e MIDTRANS_SERVER_KEY="$MIDTRANS_SERVER_KEY" \
  -e MIDTRANS_CLIENT_KEY="$MIDTRANS_CLIENT_KEY" \
  -e MIDTRANS_IS_PRODUCTION=true \
  -e TRUST_PROXY_HEADERS=true \
  footballtix:1.6.0
```

## 4. Reverse Proxy, TLS, Probes, and Prometheus Metrics

Terminate TLS at Nginx, Caddy, or a cloud load balancer in front of port `8080`:

- Forward `X-Forwarded-For`, `X-Forwarded-Proto: https`, and `X-Request-Id` (set `TRUST_PROXY_HEADERS=true` so rate limiting and security audit logs see real client IPs, while `RequestCorrelationFilter` propagates sanitized `X-Request-Id` headers across SLF4J MDC logs).
- Ensure HTTPS is enforced so `Strict-Transport-Security` (HSTS) and `Secure` cookies take effect.
- Point container and load balancer probes to Spring Boot Actuator endpoints:
  - General health: `GET /actuator/health`
  - Liveness probe: `GET /actuator/health/liveness`
  - Readiness probe: `GET /actuator/health/readiness`
- Scrape Prometheus metrics at `GET /actuator/prometheus` using an `ADMIN` bearer JWT (`Authorization: Bearer <token>`). Custom counters include `footballtix_bookings_placed_total`, `footballtix_bookings_cancelled_total`, `footballtix_bookings_expired_total`, `footballtix_gate_checkins_total`, `footballtix_payments_webhooks_total`, and `footballtix_exports_csv_total` (tagged with `application="footballtix"`).
- Keep `SWAGGER_ENABLED=false` in production so `/swagger-ui.html` and `/v3/api-docs` stay disabled on public deployments.
- Staff CSV booking exports (`GET /api/admin/bookings/export` and `GET /api/cashier/dashboard/bookings/export`) require authenticated `ADMIN` / `CASHIER` JWTs and sanitize all cells via `CsvSanitizer` against spreadsheet formula injection.

## 5. Pre-Release Verification

Run the full local CI suite before tagging a release:

```bash
make check
```

This runs Maven unit, `@DataJpaTest` repository slice, and integration tests with JaCoCo coverage (`./mvnw -B test`), static JS syntax validation (`node --check`), the 27-control static security audit (`python3 scripts/security-audit.py --fail-on MEDIUM`), and the Python auditor self-test suite (`scripts/test_security_audit.py`).
