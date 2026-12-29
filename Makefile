.PHONY: help run test test-unit test-postgres coverage build audit lint-js check docker-up docker-down clean

MVNW := ./mvnw

help: ## Show available developer tasks
	@grep -E '^[a-zA-Z_-]+:.*?## .*$$' $(MAKEFILE_LIST) | awk 'BEGIN {FS = ":.*?## "}; {printf "  \033[32m%-14s\033[0m %s\n", $$1, $$2}'

run: ## Run FootballTix locally via Spring Boot Maven Wrapper
	$(MVNW) spring-boot:run

test: ## Run full JUnit and Spring Boot integration test suite (H2 + Flyway + JaCoCo)
	$(MVNW) -B test

test-unit: ## Run fast isolated JUnit 5 unit tests without booting full Spring context
	$(MVNW) -B test -Dtest='*Test'

test-postgres: ## Run full integration test suite against PostgreSQL 16 (requires local Postgres)
	$(MVNW) -B test -Dspring.profiles.active=postgres

coverage: test ## Generate JaCoCo HTML & XML coverage report under target/site/jacoco/
	@echo "Coverage report generated at target/site/jacoco/index.html"

build: ## Build runnable Spring Boot JAR (skipping tests)
	$(MVNW) -B package -DskipTests

audit: ## Run 25-control static security audit (SAST) and auditor self-tests
	python3 scripts/security-audit.py --fail-on MEDIUM
	python3 -m unittest discover -s scripts -p 'test_*.py' -v

lint-js: ## Validate JavaScript syntax across all static frontend modules
	@for f in src/main/resources/static/js/*.js; do node --check "$$f" || exit 1; done
	@echo "All frontend JavaScript modules passed syntax validation."

check: test lint-js audit ## Run complete local CI verification (tests + JS syntax + SAST audit)

docker-up: ## Build and start FootballTix via Docker Compose
	docker compose up --build

docker-down: ## Stop and remove Docker Compose containers
	docker compose down

clean: ## Clean Maven build artifacts
	$(MVNW) -B clean
