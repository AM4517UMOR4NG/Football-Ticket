# Architecture Decision Records

Key engineering trade-offs made in FootballTix are documented here so contributors can see why the backend is structured the way it is.

| ADR | Title | Status |
| --- | --- | --- |
| [001](001-pessimistic-seat-locking.md) | Pessimistic Row Locking for Seat Inventory | Accepted |
| [002](002-jwt-revocation-and-qr-hmac.md) | Stateless JWT Revocation and HMAC-Signed QR Passes | Accepted |
| [003](003-midtrans-webhook-integrity.md) | Midtrans Webhook Verification and Terminal-State Idempotency | Accepted |
| [004](004-idempotent-booking-and-flyway-migrations.md) | Idempotent Booking Creation and Multi-Version Flyway Migrations | Accepted |
| [005](005-csv-export-formula-protection-and-pagination.md) | CSV Export Formula-Injection Protection and Allowlist-Sorted Pagination | Accepted |
| [006](006-openapi-swagger-and-prometheus-observability.md) | Interactive OpenAPI Docs and ADMIN-Guarded Prometheus Observability | Accepted |
