# Contributing to FootballTix

Contributions, bug reports, and pull requests are welcome. Please follow the [Code of Conduct](CODE_OF_CONDUCT.md) when participating in issues and reviews.

## Local Setup

### Prerequisites

- JDK 17+ (Eclipse Temurin recommended)
- Node.js 22+ (for frontend JS syntax checks)
- Python 3.10+ (for `scripts/security-audit.py`)
- Docker and Docker Compose (optional)

### Run Locally

```bash
git clone https://github.com/AM4517UMOR4NG/Football-Ticket.git
cd Football-Ticket
cp .env.example .env
./mvnw spring-boot:run
```

On Windows PowerShell, use `.\mvnw.cmd spring-boot:run`. You can also run `make help` to see available shortcut targets.

## Pull Request Workflow

1. Fork the repository and branch from `main`:
   ```bash
   git checkout -b feat/short-description
   # or
   git checkout -b fix/short-description
   ```
2. Keep commits focused and atomic. Avoid mixing unrelated refactors with bug fixes.
3. Use Conventional Commits for commit messages (`feat(...)`, `fix(...)`, `docs(...)`, `test(...)`, `ci(...)`, `chore(...)`).
4. Run all checks before opening a PR:
   ```bash
   make check
   ```
   This executes:
   - `./mvnw -B test` (full unit, `@DataJpaTest` repository slice, and integration suite)
   - `node --check` on every file under `src/main/resources/static/js/`
   - `python3 scripts/security-audit.py --fail-on MEDIUM` (25 static security controls)
   - `python3 -m unittest discover -s scripts -p 'test_*.py' -v` (SAST auditor self-tests)
   - For fast local iteration on isolated unit tests, run `make test-unit`.
5. Fill out the PR template and wait for all required GitHub Actions checks to pass.

## Code and Security Conventions

- **Backend (Java 17 / Spring Boot 3)**:
  - Keep controllers thin and place transactional mutations in services.
  - Guard staff and admin routes in both `SecurityConfig` and `@PreAuthorize`.
  - Use `PESSIMISTIC_WRITE` locks (`EventRepository.findByIdForUpdate`, `BookingRepository.findByIdForUpdate`) for seat inventory and booking transitions.
  - Route any CSV export cell values through `CsvSanitizer.escapeCell(...)` to neutralize spreadsheet formula injection (`=`, `+`, `-`, `@`, tab, CR).
  - Add additive versioned Flyway SQL scripts (`V3__...sql`) for schema changes and ensure Hibernate `ddl-auto=validate` passes on both H2 and PostgreSQL 16.
  - Never commit `.env` files, API keys, or production credentials.
- **Frontend (`src/main/resources/static/`)**:
  - Reuse shared helpers from `window.FT` (`layout.js`) instead of duplicating escaping, currency formatting, or auth logout utilities.
  - Escape untrusted data with `escapeHtml(...)` or assign via `textContent` before DOM insertion.
  - Include `rel="noopener noreferrer"` on external links using `target="_blank"`.
- **Tests**:
  - Add isolated unit tests (`*Test.java`) for controllers, services, security filters, DTO validation, and utilities.
  - Add `@DataJpaTest` slice tests with `@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)` for custom JPQL queries and DB constraints, using unique test prefixes so tests stay isolated on both H2 and PostgreSQL 16.
  - Add regression coverage under `src/test/java/com/example/ticketbooking/` for bug fixes and security changes.

## Issues and Security Reports

- Bugs: use the [Bug Report](.github/ISSUE_TEMPLATE/bug_report.md) template.
- Feature ideas: use the [Feature Request](.github/ISSUE_TEMPLATE/feature_request.md) template.
- Security vulnerabilities: follow [SECURITY.md](SECURITY.md) instead of filing a public issue.
