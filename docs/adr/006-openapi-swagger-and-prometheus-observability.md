# ADR-006: Interactive OpenAPI Docs and ADMIN-Guarded Prometheus Observability

## Status
Accepted

## Context
Developers integrating with FootballTix benefit from live interactive OpenAPI 3 / Swagger UI documentation, and operators running the service in Docker or Kubernetes need Prometheus-format JVM and domain telemetry (booking creation, idempotent replays, cancellations, stale expirations, stadium gate check-ins, payment webhooks, and CSV exports). At the same time, exposing Swagger UI or unauthenticated Prometheus metrics on the public internet widens reconnaissance surface in production.

## Decision
1. **SpringDoc OpenAPI 3 (`springdoc-openapi-starter-webmvc-ui`)**:
   - Register an `OpenApiConfig` bean exposing the `bearerAuth` HTTP JWT scheme so developers can explore and authorize requests at `/swagger-ui.html` and `/v3/api-docs` during local development.
   - Disable both `springdoc.api-docs.enabled` and `springdoc.swagger-ui.enabled` by default in `application-prod.properties` (`${SWAGGER_ENABLED:false}`) so production deployments do not serve interactive API documentation unless explicitly enabled.
2. **Micrometer Prometheus + Domain Counters (`TicketingMetrics`)**:
   - Add `io.micrometer:micrometer-registry-prometheus` and expose `health,info,prometheus` under Spring Boot Actuator while keeping `show-details=never` and `show-components=never`.
   - Restrict `GET /actuator/prometheus` to `hasRole("ADMIN")` in `SecurityConfig` so only authorized scrapers or administrators can read telemetry.
   - Pre-register core `footballtix.*` counters in `TicketingMetrics` (`bookings.placed`, `bookings.cancelled`, `bookings.expired`, `gate.checkins`, `payments.webhooks`, `exports.csv`) so Prometheus `rate()` queries work cleanly from startup and avoid Prometheus 1.x reserved suffixes such as `_created`.

## Consequences
- Local developers gain zero-setup interactive Swagger UI at `/swagger-ui.html`.
- Operations teams can scrape authenticated JVM + business metrics from `/actuator/prometheus` without exposing sensitive endpoints (`env`, `heapdump`, `beans`) or leaking metrics publicly.
- Static security auditing verifies both prod Swagger lockout and ADMIN RBAC enforcement on `/actuator/prometheus`.
