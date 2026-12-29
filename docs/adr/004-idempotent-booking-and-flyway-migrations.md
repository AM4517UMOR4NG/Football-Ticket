# ADR-004: Idempotent Booking Creation and Multi-Version Flyway Migrations

- **Status**: Accepted
- **Date**: 2026-12-28

## Context

High-demand match ticket drops often cause fans on unstable mobile networks to retry `POST /api/bookings` after client timeouts or double clicks. Without request idempotency, retries create duplicate `PENDING` bookings, over-deduct seat inventory, and risk double charges in Midtrans Snap.

At the same time, evolving the schema from H2 development to PostgreSQL 16 in production requires deterministic, versioned DDL migrations rather than Hibernate auto-DDL (`ddl-auto=update`).

## Decision

1. **Multi-Version Flyway Migrations with Strict Hibernate Validation**:
   - `V1__init_schema.sql` establishes the core relational schema (`leagues`, `users`, `events`, `bookings`, `wishlists`, foreign keys, and indexes) using portable ANSI SQL compatible with both H2 2.x and PostgreSQL 16.
   - `V2__add_booking_idempotency_key.sql` adds `bookings.idempotency_key VARCHAR(128)` with a composite unique constraint `uk_bookings_user_idempotency (user_id, idempotency_key)`.
   - `spring.jpa.hibernate.ddl-auto=validate` is enforced across default H2 tests, PostgreSQL 16 CI integration tests, and production deployments so schema drift fails immediately at startup.

2. **Per-User `Idempotency-Key` Semantics on `POST /api/bookings`**:
   - Clients may pass an optional `Idempotency-Key` header (`^[A-Za-z0-9._:-]{8,128}$`).
   - Fast-path lookups return the existing booking (`X-Idempotent-Replayed: true`) before acquiring row locks or evaluating the pending-booking cap, so retrying an already-accepted checkout never fails with `429`.
   - Under concurrent duplicate retries for the same event, threads serialize on `EventRepository.findByIdForUpdate` (`PESSIMISTIC_WRITE`) and re-check `(user_id, idempotency_key)` after acquiring the lock, avoiding duplicate inserts cleanly.
   - Reusing an `Idempotency-Key` with a different `eventId` or `numberOfTickets` throws `IdempotencyConflictException` (`409 Conflict`), preventing silent mismatch bugs.
   - If two concurrent requests reuse the same key across different events, the database constraint `uk_bookings_user_idempotency` guarantees atomicity and `BookingController` translates the constraint violation into a replay or `409 Conflict`.

## Consequences

- Network retries during matchday spikes cannot double-book seats or create duplicate payment tokens.
- Both H2 and PostgreSQL 16 run identical versioned DDL migrations validated by Hibernate on every CI build.
- Clients that do not send `Idempotency-Key` remain 100% backward compatible because SQL `UNIQUE` constraints allow multiple `NULL` values.
