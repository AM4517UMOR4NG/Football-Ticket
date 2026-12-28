# Security Policy

## Supported Versions

| Version | Supported |
| --- | --- |
| `1.x` / `main` | Yes |

---

## Reporting a Vulnerability

If you discover a security vulnerability in **FootballTix**, please **do not** disclose it in a public GitHub issue or pull request.

Instead, report it privately via one of the following channels:

1. **GitHub Security Advisories** *(preferred)*: Use the **Security -> Advisories -> Report a vulnerability** button on this repository.
2. **Direct Contact**: Email the maintainer at `aekmohop@gmail.com` with subject `[SECURITY] FootballTix — <short summary>`.

Please include:
- A clear description of the vulnerability and potential impact.
- Step-by-step reproduction instructions or a minimal proof of concept.
- Affected endpoint(s), file path(s), or configuration profile(s).

You will receive an acknowledgment within **72 hours**, and we will coordinate disclosure once a fix is verified and released.

---

## Implemented Security Controls

FootballTix ships with defense-in-depth protections across authentication, authorization, payments, and frontend rendering:

- **Authentication & Sessions**: Stateless HS512 JWT authentication (`jjwt 0.11.5`) with mandatory >= 64-byte signing secret in production, Google OAuth2 ID token verification enforcing `emailVerified == true`, and BCrypt password hashing.
- **Role-Based Access Control (RBAC)**: Defense-in-depth via `SecurityConfig` path matchers plus method-level `@PreAuthorize` guards across `USER`, `CASHIER`, and `ADMIN` roles; self-registration strictly enforces the `USER` role.
- **Concurrency & Inventory Integrity**: `PESSIMISTIC_WRITE` row locks on match seat inventory prevent overselling race conditions; atomic seat restoration on cancellation.
- **Payment Webhook Verification**: Constant-time SHA-512 signature validation (`MessageDigest.isEqual`) combined with exact `gross_amount` verification against stored booking totals.
- **Abuse & Web Hardening**: Configurable per-IP rate limiting (`RateLimitFilter`), explicit CORS allowlist, strong password policy validation, XSS-safe DOM escaping in frontend modules, and H2 console disabled under the `prod` profile (`application-prod.properties`).
