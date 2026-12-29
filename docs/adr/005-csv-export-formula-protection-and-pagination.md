# ADR-005: CSV Export Formula-Injection Protection and Allowlist-Sorted Pagination

- **Status**: Accepted
- **Date**: 2026-12-29

## Context

Operations teams (Admins and Cashiers) need downloadable CSV reports of ticket bookings, revenue, and stadium gate check-in timestamps for reconciliation in Excel or Google Sheets. Exporting user-controlled fields (usernames, event titles, venues) without neutralization exposes staff to OWASP CSV Formula Injection (`=CMD|...`, `+SUM(...)`, `@HYPERLINK(...)`).

Additionally, catalog clients need paginated and sorted fixture listings (`GET /api/events/paged`) without risking unbounded page-size DoS (`size=1000000`) or arbitrary sort-property injection.

## Decision

1. **Centralized `CsvSanitizer` Utility**:
   - Every exported cell passes through `CsvSanitizer.escapeCell(value)`, which prefixes leading formula triggers (`=`, `+`, `-`, `@`, `\t`, `\r`) with a single quote (`'`) before applying RFC-4180 double-quote escaping.
   - Both `GET /api/admin/bookings/export` (`ADMIN`) and `GET /api/cashier/dashboard/bookings/export` (`CASHIER`, `ADMIN`) delegate exclusively to `BookingExportService`, returning `text/csv; charset=UTF-8` with `Content-Disposition: attachment`.

2. **Safe Bounded Pagination Envelope (`PageResponseDTO`)**:
   - `GET /api/events/paged` clamps `page >= 0` and `1 <= size <= 50`.
   - `sortBy` is validated against a strict allowlist (`eventDate`, `price`, `title`, `availableSeats`); unrecognized values fall back safely to `eventDate`.

## Consequences

- Finance and gate staff can safely open exported booking reports in spreadsheet software without formula execution risk.
- Paginated catalog queries remain memory-bounded and deterministic across H2 and PostgreSQL 16.
