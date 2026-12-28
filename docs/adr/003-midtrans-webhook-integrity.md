# ADR 003: Midtrans Webhook Verification and Terminal-State Idempotency

- **Status**: Accepted
- **Scope**: `PaymentController`, `MidtransService`, `BookingRepository`

## Context

Midtrans Snap notifies the backend asynchronously via `POST /api/payments/notification`. Because this endpoint must be reachable from the internet without a user JWT, trusting the request payload directly would allow attackers to forge payment confirmations, tamper with `gross_amount`, or replay stale notifications against cancelled orders.

## Decision

1. **Constant-time SHA-512 signature validation**: Compute `SHA-512(order_id + status_code + gross_amount + server_key)` on the server and compare digests with `MessageDigest.isEqual` before reading or mutating booking state. Invalid signatures return `403 Forbidden` and write an audit entry in `SecurityAuditService`.
2. **Exact amount check**: Parse `gross_amount` as `BigDecimal` and verify `compareTo(booking.getTotalAmount()) == 0` to catch price-tampered callbacks (`400 Bad Request`).
3. **Terminal-state idempotency**: Lock the booking row via `findByBookingReferenceForUpdate` and ignore incoming status updates if the booking is already `CANCELLED` or `COMPLETED`. Late `settlement` webhooks cannot resurrect a cancelled reservation whose seats have already been returned to inventory.
4. **No silent auto-confirm fallback**: `POST /api/payments/sync-status/{orderId}` only confirms bookings when Midtrans Core API returns `settlement` or accepted `capture`. Dev simulation is explicitly opt-in (`app.payments.allow-simulation=false` by default and locked to `false` in `application-prod.properties`).

## Consequences

- All payment state transitions are verified server-side and safe under retried or out-of-order webhook deliveries.
- Production deployments must set `MIDTRANS_SERVER_KEY`, `MIDTRANS_CLIENT_KEY`, and `APP_BASE_URL` before enabling live checkout.
