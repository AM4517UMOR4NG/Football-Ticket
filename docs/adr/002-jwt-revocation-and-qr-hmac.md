# ADR 002: Stateless JWT Revocation and HMAC-Signed QR Passes

- **Status**: Accepted
- **Scope**: `JwtTokenProvider`, `JwtAuthenticationFilter`, `User`, `UserService`, `AdminController`, `QrCodeService`, `BookingController`

## Context

Stateless HS512 JWTs keep API authentication simple, but introduce two operational gaps if left unmodified:

1. Changing a compromised password or triggering an emergency admin logout does not invalidate tokens already issued until their 24-hour TTL expires.
2. Entry QR codes encoded as plain text (`FOOTBALLTIX|REF:...|STATUS:...`) can be altered offline with any QR generator if gate scanners do not check an online database on every scan.

## Decision

1. **Per-user token versioning (`users.token_version`)**: Every JWT carries a `tv` claim matching the user's current `tokenVersion`. `UserService.changePassword` increments `tokenVersion`, and `JwtAuthenticationFilter` rejects tokens whose `tv` does not match the database record loaded via `UserDetailsServiceImpl`.
2. **Global emergency revocation (`iat_ms`)**: Every JWT embeds a monotonic millisecond `iat_ms` claim. `POST /api/admin/security/force-logout-all` advances `globalRevokedBeforeMs` in `JwtTokenProvider`, immediately invalidating all older tokens.
3. **Ephemeral dev keys and fail-fast prod secrets**: Leaving `JWT_SECRET` unset in local dev generates a fresh 512-bit `SecureRandom` key per JVM boot instead of falling back to a public hardcoded string. Under the `prod` profile, startup fails if `JWT_SECRET` is missing, shorter than 64 bytes, or matches known placeholder text.
4. **Confirmed-only HMAC-SHA256 QR passes**: `GET /api/bookings/{ref}/qr` rejects `PENDING` and `CANCELLED` bookings with `409 Conflict`. `QrCodeService` derives a domain-separated 256-bit key (`footballtix-qr-ticket-pass-v1`) from the active server key and appends a 128-bit HMAC-SHA256 hex tag (`|SIG:...`), verified with `MessageDigest.isEqual`.

## Consequences

- Password resets and admin force-logout take effect immediately without requiring Redis or a token denylist table for single-node deployments.
- Multi-instance deployments share per-user `tokenVersion` via the database; global revocation (`force-logout-all`) would move to a shared store (PostgreSQL/Redis) when scaling horizontally.
- Offline or gate-side verifiers with access to the derived key can detect forged ticket quantities or statuses immediately.
