# Security Policy

## Supported Versions

| Version | Supported |
| --- | --- |
| `1.1.x` / `main` | Yes |
| `< 1.1.0` | No |

## Reporting a Vulnerability

Do not disclose security vulnerabilities in public GitHub issues or pull requests.

Report them privately through one of these channels:

1. **GitHub Security Advisories (preferred)**: Open a private report via **Security -> Advisories -> Report a vulnerability** in this repository.
2. **Email**: Send details to `aekmohop@gmail.com` with subject `[SECURITY] FootballTix: <short summary>`.

Include reproduction steps, affected endpoints or files, and expected impact. Reports are acknowledged within 72 hours.

## Security Controls

- **Authentication and Sessions**: Stateless HS512 JWT (`jjwt 0.11.5`) with fail-fast secret validation (`>= 64` bytes, no placeholders) in `prod` and ephemeral 512-bit `SecureRandom` keys in dev. Password changes increment `users.token_version` to revoke older tokens immediately, and `POST /api/admin/security/force-logout-all` revokes all active sessions.
- **Google OAuth2**: Enforces `emailVerified == true`, blocks silent auto-linking onto existing password accounts (`409 Conflict`), and rejects staff (`ADMIN`/`CASHIER`) OAuth login (`403 Forbidden`).
- **Authorization (RBAC)**: Enforced in both `SecurityConfig` and `@PreAuthorize` across `USER`, `CASHIER`, and `ADMIN` roles. Public registration always assigns `USER`.
- **Inventory and Booking Integrity**: `PESSIMISTIC_WRITE` row locks prevent seat overselling, per-user pending booking limits (`429`) plus scheduled expiration prevent seat hoarding, and cancellations for started events are blocked for regular users.
- **Payments and QR Passes**: Midtrans webhooks are verified via constant-time SHA-512 (`MessageDigest.isEqual`) and exact `gross_amount` checks. QR passes are issued only for `CONFIRMED`/`COMPLETED` bookings and signed with HMAC-SHA256.
- **HTTP Hardening and Static Checks**: `Content-Security-Policy`, `Permissions-Policy`, `Strict-Transport-Security`, `X-Frame-Options`, `X-Content-Type-Options`, `Referrer-Policy`, explicit CORS allowlist, per-IP rate limiting with bounded map eviction, H2 console disabled by default, and automated static security scanning via `scripts/security-audit.py` on every CI run.
