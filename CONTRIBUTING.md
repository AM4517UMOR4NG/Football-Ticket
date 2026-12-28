# Contributing to FootballTix

Thank you for your interest in contributing to **FootballTix**! Whether you are fixing a bug, improving documentation, hardening security, or adding a new matchday feature, contributions of all sizes are welcome.

---

## Development Environment

### Prerequisites

- **JDK 17+** (Eclipse Temurin recommended)
- **Node.js 22+** (optional, for frontend JS syntax validation)
- **Docker & Docker Compose** (optional, for containerized runs)

### Local Setup

```bash
git clone https://github.com/AM4517UMOR4NG/Football-Ticket.git
cd Football-Ticket
cp .env.example .env
./mvnw spring-boot:run
```

On Windows PowerShell, use `.\mvnw.cmd spring-boot:run`.

---

## Workflow

1. **Fork** the repository and create a feature or fix branch from `main`:
   ```bash
   git checkout -b feat/your-feature-name
   # or
   git checkout -b fix/short-bug-summary
   ```
2. Keep changes **focused and atomic** — avoid mixing unrelated refactors with bug fixes.
3. Follow **Conventional Commits** for commit messages:
   - `feat(booking): ...`
   - `fix(security): ...`
   - `docs(readme): ...`
   - `test(payment): ...`
   - `ci(workflow): ...`
4. Run all automated checks before opening a Pull Request:
   ```bash
   # Backend build & full JUnit/Spring test suite
   ./mvnw -B test

   # Frontend JavaScript syntax check
   for f in src/main/resources/static/js/*.js; do node --check "$f"; done
   ```
5. Open a Pull Request using the repository PR template and ensure all GitHub Actions CI checks pass.

---

## Coding & Security Guidelines

- **Java / Spring Boot**:
  - Use constructor injection (`@RequiredArgsConstructor`) and keep controllers thin.
  - Guard privileged routes with both `SecurityConfig` matchers and `@PreAuthorize`.
  - Keep database mutations affecting seat inventory inside `@Transactional` with `PESSIMISTIC_WRITE` row locks (`EventRepository.findByIdForUpdate`).
  - Never commit secrets, API keys, or production credentials.
- **Frontend (`src/main/resources/static/`)**:
  - Escape all untrusted API values before injecting into DOM (`escapeHtml` / `textContent`) to prevent XSS.
  - Use `window.Auth.getToken()` / `localStorage` consistently and handle `401`/`403` gracefully.
- **Tests**:
  - Add or update regression tests in `src/test/java/com/example/ticketbooking/` for every bug fix or security change.

---

## Reporting Bugs & Requesting Features

- Found a defect? Open a [Bug Report](.github/ISSUE_TEMPLATE/bug_report.md) with reproduction steps and logs.
- Have an idea? Open a [Feature Request](.github/ISSUE_TEMPLATE/feature_request.md).
- Found a security vulnerability? Please follow [SECURITY.md](SECURITY.md) instead of opening a public issue.
