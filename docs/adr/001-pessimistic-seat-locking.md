# ADR 001: Pessimistic Row Locking for Seat Inventory

- **Status**: Accepted
- **Scope**: `EventRepository`, `BookingRepository`, `BookingService`, `PaymentController`

## Context

Match ticket inventory has high contention on a single database row (`events.available_seats`) during popular fixture drops. Reading the seat count, checking availability in Java, and saving the decremented count without row-level coordination allows concurrent requests to read the same balance and oversell the stadium.

## Decision

Use database-level row locks (`@Lock(LockModeType.PESSIMISTIC_WRITE)`) inside `@Transactional` boundaries whenever seat inventory or booking state transitions occur:

- `EventRepository.findByIdForUpdate(Long id)` serializes seat deductions during `BookingService.createBooking` and seat restorations during cancellation or scheduled expiration.
- `BookingRepository.findByIdForUpdate(Long id)` and `findByBookingReferenceForUpdate(String ref)` prevent concurrent double-cancellations or race conditions between manual cancellation and Midtrans webhook delivery.
- To limit seat hoarding from unpaid `PENDING` reservations, `BookingService` enforces a per-user cap (`app.bookings.max-pending-per-user`, default `5`) and runs a scheduled sweep (`expireStalePendingBookings`) to cancel expired reservations and return seats to inventory.

## Alternatives Considered

- **Optimistic locking (`@Version`)**: Lower lock hold time under low contention, but causes high retry churn and user-facing failures when dozens of buyers target the same match simultaneously.
- **Application-level `synchronized` / `ReentrantLock`**: Only protects a single JVM instance and breaks under horizontal scaling.

## Consequences

- Seat counts cannot go negative or exceed `totalSeats` even under concurrent bursts (verified by `FunctionalIntegrityTests.concurrentBookingsNeverOversellAvailableSeats`).
- Transactions holding `FOR UPDATE` locks must stay short; external Midtrans Snap HTTP calls happen only after local inventory state is consistent, and payment settlement updates happen in separate transactions.
