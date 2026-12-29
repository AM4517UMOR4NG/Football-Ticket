#!/usr/bin/env python3
"""
FootballTix Defensive Security Audit Script v2 (SAST, Business Logic & Hardening)

Zero-dependency Python 3 static security analyzer tailored for the FootballTix
Spring Boot 3 (Java 17) + static HTML/JS + Docker repository.

Checks performed:
  1. Hardcoded secrets, tokens, keys, fallback JWT secrets, and committed .env files
  2. Default & production Spring configuration hardening (H2 console, prod seeding, JWT fail-fast)
  3. RBAC (@PreAuthorize), OAuth2 pre-account takeover guard, PESSIMISTIC_WRITE seat locking,
     HMAC-signed QR passes, booking anti-hoarding cap/expiration, and real JWT revocation
  4. Java SAST (SQL/JPQL concatenation, command exec, deserialization, XXE, weak crypto, OOM maps)
  5. Dependency EOL check (Spring Boot parent version in pom.xml)
  6. Frontend SAST (eval/document.write, javascript: URIs, HTTP CDN, tabnabbing, innerHTML review)
  7. Dockerfile & GitHub Actions workflow security hygiene
  8. Optional execution of SecurityHardeningTests & ProductionHardeningTests (--run-tests)

Usage:
  python3 scripts/security-audit.py
  python3 scripts/security-audit.py --fail-on MEDIUM
  python3 scripts/security-audit.py --json audit-report.json --markdown audit-report.md
  python3 scripts/security-audit.py --run-tests
"""

from __future__ import annotations

import argparse
import dataclasses
import json
import os
import re
import subprocess
import sys
from datetime import datetime, timezone
from pathlib import Path
from typing import Iterable, List, Optional, Tuple


SEVERITY_ORDER = {"CRITICAL": 4, "HIGH": 3, "MEDIUM": 2, "LOW": 1, "INFO": 0}
ANSI = {
    "CRITICAL": "\033[1;31m",
    "HIGH": "\033[0;31m",
    "MEDIUM": "\033[0;33m",
    "LOW": "\033[0;36m",
    "INFO": "\033[0;34m",
    "PASS": "\033[0;32m",
    "BOLD": "\033[1m",
    "DIM": "\033[2m",
    "RESET": "\033[0m",
}

SKIP_DIRS = {".git", "target", "node_modules", ".idea", ".mvn", "logs", "__pycache__"}
TEXT_EXTS = {
    ".java", ".js", ".html", ".htm", ".css", ".properties", ".yml", ".yaml",
    ".xml", ".json", ".env", ".sh", ".py", ".md", ".txt", ".dockerfile",
}


@dataclasses.dataclass
class Finding:
    rule_id: str
    category: str
    severity: str
    file: str
    line: int
    title: str
    detail: str
    remediation: str


@dataclasses.dataclass
class ControlCheck:
    control_id: str
    category: str
    passed: bool
    summary: str
    detail: str = ""


class SecurityAuditor:
    def __init__(self, repo_root: Path) -> None:
        self.repo_root = repo_root.resolve()
        self.findings: List[Finding] = []
        self.controls: List[ControlCheck] = []

    def rel(self, path: Path) -> str:
        try:
            return path.resolve().relative_to(self.repo_root).as_posix()
        except ValueError:
            return path.as_posix()

    def add_finding(
        self,
        rule_id: str,
        category: str,
        severity: str,
        path: Path,
        line: int,
        title: str,
        detail: str,
        remediation: str,
    ) -> None:
        self.findings.append(
            Finding(
                rule_id=rule_id,
                category=category,
                severity=severity,
                file=self.rel(path),
                line=line,
                title=title,
                detail=detail.strip(),
                remediation=remediation.strip(),
            )
        )

    def add_control(
        self, control_id: str, category: str, passed: bool, summary: str, detail: str = ""
    ) -> None:
        self.controls.append(
            ControlCheck(
                control_id=control_id,
                category=category,
                passed=passed,
                summary=summary,
                detail=detail,
            )
        )

    def iter_files(self, subdir: Optional[str] = None, exts: Optional[set[str]] = None) -> Iterable[Path]:
        base = self.repo_root / subdir if subdir else self.repo_root
        if not base.exists():
            return
        for root, dirs, files in os.walk(base):
            dirs[:] = sorted(d for d in dirs if d not in SKIP_DIRS)
            for fname in sorted(files):
                fpath = Path(root) / fname
                if exts is not None:
                    if fpath.suffix.lower() not in exts and fname not in exts:
                        continue
                yield fpath

    def read_text(self, path: Path) -> Optional[str]:
        try:
            return path.read_text(encoding="utf-8", errors="strict")
        except (UnicodeDecodeError, OSError):
            try:
                return path.read_text(encoding="latin-1")
            except OSError:
                return None

    def parse_properties(self, path: Path) -> dict[str, Tuple[int, str]]:
        content = self.read_text(path) or ""
        props: dict[str, Tuple[int, str]] = {}
        for idx, raw in enumerate(content.splitlines(), start=1):
            stripped = raw.strip()
            if not stripped or stripped.startswith("#") or "=" not in stripped:
                continue
            k, v = stripped.split("=", 1)
            props[k.strip()] = (idx, v.strip())
        return props

    # ------------------------------------------------------------------
    # 1. Secrets, Fallback Keys & Sensitive File Checks
    # ------------------------------------------------------------------
    def check_secrets(self) -> None:
        tracked_env = self.repo_root / ".env"
        if tracked_env.exists():
            self.add_finding(
                "SEC-001",
                "SECRETS",
                "CRITICAL",
                tracked_env,
                1,
                "Active .env file present in repository workspace",
                "Found .env in repository root. Ensure it is git-ignored and never committed.",
                "Verify .env is listed in .gitignore and remove from git index with 'git rm --cached .env' if tracked.",
            )
            self.add_control("CTRL-ENV", "SECRETS", False, "No committed/exposed .env file in root")
        else:
            self.add_control("CTRL-ENV", "SECRETS", True, "No .env file found in repository root")

        secret_patterns: List[Tuple[str, str, str, re.Pattern[str]]] = [
            (
                "SEC-002",
                "CRITICAL",
                "Private key block detected",
                re.compile(r"-----BEGIN (?:RSA |EC |DSA |OPENSSH )?PRIVATE KEY-----"),
            ),
            (
                "SEC-003",
                "CRITICAL",
                "Midtrans Server/Client key detected",
                re.compile(r"\b(?:SB-)?Mid-(?:server|client)-[A-Za-z0-9_-]{12,}\b"),
            ),
            (
                "SEC-004",
                "CRITICAL",
                "AWS Access Key ID detected",
                re.compile(r"\bAKIA[0-9A-Z]{16}\b"),
            ),
            (
                "SEC-005",
                "CRITICAL",
                "GitHub Personal Access Token detected",
                re.compile(r"\b(?:ghp|gho|ghu|ghs|ghr)_[A-Za-z0-9]{30,}\b|\bgithub_pat_[A-Za-z0-9_]{30,}\b"),
            ),
            (
                "SEC-006",
                "HIGH",
                "Google API key pattern detected",
                re.compile(r"\bAIza[0-9A-Za-z_-]{35}\b"),
            ),
            (
                "SEC-007",
                "HIGH",
                "Hardcoded JWT token literal detected",
                re.compile(r"eyJ[A-Za-z0-9_-]{15,}\.eyJ[A-Za-z0-9_-]{15,}\.[A-Za-z0-9_-]{15,}"),
            ),
        ]

        hits_before = len(self.findings)
        for fpath in self.iter_files():
            if fpath.name == "security-audit.py":
                continue
            if fpath.suffix.lower() not in TEXT_EXTS and fpath.name not in {"Dockerfile", ".env.example"}:
                continue
            if "src/test/" in self.rel(fpath):
                continue
            text = self.read_text(fpath)
            if not text:
                continue
            for idx, line in enumerate(text.splitlines(), start=1):
                for rule_id, sev, title, pat in secret_patterns:
                    if pat.search(line):
                        self.add_finding(
                            rule_id,
                            "SECRETS",
                            sev,
                            fpath,
                            idx,
                            title,
                            f"Matched sensitive credential pattern on line {idx}.",
                            "Rotate the exposed credential immediately and inject secrets via environment variables.",
                        )

        # Check for hardcoded fallback JWT secrets across Java, properties, and Compose
        jwt_fallback_ok = True
        jwt_provider = self.repo_root / "src/main/java/com/example/ticketbooking/security/JwtTokenProvider.java"
        if jwt_provider.exists():
            jtext = self.read_text(jwt_provider) or ""
            m_fallback = re.search(r'@Value\s*\(\s*"\$\{app\.jwt\.secret:([^}"]+)\}"\s*\)', jtext)
            if m_fallback:
                jwt_fallback_ok = False
                self.add_finding(
                    "CRIT-002",
                    "SECRETS",
                    "CRITICAL",
                    jwt_provider,
                    1,
                    "Hardcoded fallback JWT secret in JwtTokenProvider",
                    f"Found static fallback secret in @Value annotation: '{m_fallback.group(1)[:24]}...'",
                    "Use `@Value(\"${app.jwt.secret:}\")` with SecureRandom ephemeral dev key and fail-fast in prod.",
                )
            if "SecureRandom" not in jtext or 'Profiles.of("prod")' not in jtext:
                jwt_fallback_ok = False
                self.add_finding(
                    "CRIT-002B",
                    "SECRETS",
                    "HIGH",
                    jwt_provider,
                    1,
                    "JwtTokenProvider missing SecureRandom dev fallback or prod fail-fast guard",
                    "JwtTokenProvider must fail fast in prod if JWT_SECRET is blank/weak and use SecureRandom in dev.",
                    "Validate prod secret strength in @PostConstruct and generate an ephemeral SecureRandom key in dev.",
                )

        dev_props_path = self.repo_root / "src/main/resources/application.properties"
        if dev_props_path.exists():
            dev_props = self.parse_properties(dev_props_path)
            jwt_entry = dev_props.get("app.jwt.secret")
            if jwt_entry and re.search(r":[^}]+}", jwt_entry[1]):
                jwt_fallback_ok = False
                self.add_finding(
                    "CRIT-002C",
                    "SECRETS",
                    "CRITICAL",
                    dev_props_path,
                    jwt_entry[0],
                    "Hardcoded fallback JWT secret in application.properties",
                    f"app.jwt.secret has static fallback '{jwt_entry[1]}'.",
                    "Set `app.jwt.secret=${JWT_SECRET:}` so dev generates an ephemeral SecureRandom key instead of a public secret.",
                )

        compose_path = self.repo_root / "docker-compose.yml"
        if compose_path.exists():
            ctext = self.read_text(compose_path) or ""
            for idx, line in enumerate(ctext.splitlines(), start=1):
                if "JWT_SECRET" in line and re.search(r":-[^}\s\"]+", line):
                    jwt_fallback_ok = False
                    self.add_finding(
                        "CRIT-002D",
                        "SECRETS",
                        "CRITICAL",
                        compose_path,
                        idx,
                        "Hardcoded fallback JWT_SECRET in docker-compose.yml",
                        line.strip(),
                        "Set `JWT_SECRET: \"${JWT_SECRET:-}\"` so Compose never embeds a publicly known static signing secret.",
                    )

        self.add_control(
            "CTRL-SECRETS",
            "SECRETS",
            len(self.findings) == hits_before and jwt_fallback_ok,
            "No hardcoded credentials or static fallback JWT secrets found",
        )

    # ------------------------------------------------------------------
    # 2. Spring Boot Default & Production Config + Seeding Hardening
    # ------------------------------------------------------------------
    def check_spring_config(self) -> None:
        # Check default application.properties does not expose H2 console by default
        dev_props_path = self.repo_root / "src/main/resources/application.properties"
        default_h2_safe = True
        if dev_props_path.exists():
            dev_props = self.parse_properties(dev_props_path)
            h2_entry = dev_props.get("spring.h2.console.enabled")
            if h2_entry and h2_entry[1].lower() == "true":
                default_h2_safe = False
                self.add_finding(
                    "CRIT-003",
                    "CONFIG",
                    "CRITICAL",
                    dev_props_path,
                    h2_entry[0],
                    "H2 console enabled by default in application.properties",
                    "Exposing /h2-console/** by default risks unauthenticated database compromise if deployed without prod profile.",
                    "Set `spring.h2.console.enabled=${H2_CONSOLE_ENABLED:false}` so H2 console is strictly opt-in.",
                )
        self.add_control(
            "CTRL-H2-DEFAULT",
            "CONFIG",
            default_h2_safe,
            "H2 web console is disabled by default in application.properties",
        )

        # Check UserService default admin/cashier seeding is disabled in prod profile
        user_svc = self.repo_root / "src/main/java/com/example/ticketbooking/service/UserService.java"
        seeding_safe = True
        if user_svc.exists():
            utext = self.read_text(user_svc) or ""
            has_prod_guard = 'Profiles.of("prod")' in utext or '@Profile("!prod")' in utext
            has_toggle = "app.seed.default-users" in utext
            if "@PostConstruct" in utext and (not has_prod_guard or not has_toggle):
                seeding_safe = False
                self.add_finding(
                    "CRIT-001",
                    "CONFIG",
                    "CRITICAL",
                    user_svc,
                    1,
                    "Default privileged account seeding is not disabled in production",
                    "UserService @PostConstruct seeds default ADMIN/CASHIER credentials without a prod-profile guard and feature toggle.",
                    "Guard default seeding with `!seedDefaultUsers || environment.acceptsProfiles(Profiles.of(\"prod\"))` and set `app.seed.default-users=false` in production.",
                )

        prod_props = self.repo_root / "src/main/resources/application-prod.properties"
        if not prod_props.exists():
            self.add_finding(
                "CFG-001",
                "CONFIG",
                "HIGH",
                prod_props,
                1,
                "Missing production Spring profile (application-prod.properties)",
                "No dedicated production properties file was found.",
                "Create application-prod.properties with H2 console disabled, strict cookies, and env-backed secrets.",
            )
            return

        props = self.parse_properties(prod_props)
        required_prod_settings = [
            ("spring.h2.console.enabled", "false", "CRITICAL", "H2 web console must be disabled in production"),
            ("app.seed.default-users", "false", "CRITICAL", "Default dev ADMIN/CASHIER seeding must be disabled in production"),
            ("app.payments.allow-simulation", "false", "CRITICAL", "Payment simulation bypass must be disabled in production"),
            ("server.error.include-stacktrace", "never", "MEDIUM", "Stack traces must never be exposed in production responses"),
            ("server.error.include-message", "never", "LOW", "Internal error messages should be hidden in production"),
            ("server.servlet.session.cookie.http-only", "true", "MEDIUM", "Session cookie should set HttpOnly"),
            ("server.servlet.session.cookie.secure", "true", "MEDIUM", "Session cookie should set Secure"),
            ("server.servlet.session.cookie.same-site", "strict", "LOW", "Session cookie should set SameSite=strict"),
        ]

        all_prod_ok = True
        for key, expected, sev, desc in required_prod_settings:
            entry = props.get(key)
            if not entry or entry[1].lower() != expected:
                all_prod_ok = False
                if key == "app.seed.default-users":
                    seeding_safe = False
                self.add_finding(
                    "CFG-002",
                    "CONFIG",
                    sev,
                    prod_props,
                    entry[0] if entry else 1,
                    f"Production misconfiguration: {key}",
                    f"{desc}. Expected '{expected}', got '{entry[1] if entry else '<missing>'}'.",
                    f"Set `{key}={expected}` in src/main/resources/application-prod.properties.",
                )

        self.add_control(
            "CTRL-PROD-SEED",
            "CONFIG",
            seeding_safe,
            "Default ADMIN/CASHIER account seeding is disabled in production",
        )

        jwt_entry = props.get("app.jwt.secret")
        if not jwt_entry or not jwt_entry[1].startswith("${") or ":" in jwt_entry[1]:
            all_prod_ok = False
            self.add_finding(
                "CFG-003",
                "CONFIG",
                "CRITICAL",
                prod_props,
                jwt_entry[0] if jwt_entry else 1,
                "Production JWT secret has hardcoded value or fallback default",
                f"app.jwt.secret is '{jwt_entry[1] if jwt_entry else '<missing>'}'.",
                "Require an environment variable without fallback: `app.jwt.secret=${JWT_SECRET}`.",
            )

        cors_entry = props.get("app.cors.allowed-origins")
        if not cors_entry or "*" in cors_entry[1]:
            all_prod_ok = False
            self.add_finding(
                "CFG-004",
                "CONFIG",
                "HIGH",
                prod_props,
                cors_entry[0] if cors_entry else 1,
                "Permissive or missing CORS configuration in production",
                f"app.cors.allowed-origins is '{cors_entry[1] if cors_entry else '<missing>'}'.",
                "Explicitly specify allowed production origins via `${CORS_ALLOWED_ORIGINS}` without wildcards.",
            )

        self.add_control(
            "CTRL-PROD-PROPS",
            "CONFIG",
            all_prod_ok,
            "Production profile (application-prod.properties) enforces hardened defaults",
        )

        # Check SecurityConfig & CorsConfig
        sec_cfg = self.repo_root / "src/main/java/com/example/ticketbooking/config/SecurityConfig.java"
        if sec_cfg.exists():
            sec_text = self.read_text(sec_cfg) or ""
            has_method_sec = "@EnableMethodSecurity" in sec_text or "@EnableGlobalMethodSecurity" in sec_text
            self.add_control(
                "CTRL-METHOD-SEC",
                "CONFIG",
                has_method_sec,
                "Method-level Spring Security (@EnableMethodSecurity) is enabled",
            )
            if not has_method_sec:
                self.add_finding(
                    "CFG-005",
                    "CONFIG",
                    "CRITICAL",
                    sec_cfg,
                    1,
                    "@EnableMethodSecurity missing on SecurityConfig",
                    "@PreAuthorize annotations across controllers will not be enforced without @EnableMethodSecurity.",
                    "Annotate SecurityConfig with `@EnableMethodSecurity`.",
                )

            has_bcrypt = "BCryptPasswordEncoder" in sec_text
            uses_noop = "NoOpPasswordEncoder" in sec_text
            self.add_control(
                "CTRL-BCRYPT",
                "CONFIG",
                has_bcrypt and not uses_noop,
                "Strong BCryptPasswordEncoder configured (no plaintext/NoOp encoder)",
            )
            if uses_noop or not has_bcrypt:
                self.add_finding(
                    "CFG-006",
                    "CONFIG",
                    "CRITICAL",
                    sec_cfg,
                    1,
                    "Weak or missing password encoder",
                    "BCryptPasswordEncoder was not found or NoOpPasswordEncoder is in use.",
                    "Configure `new BCryptPasswordEncoder()` as the PasswordEncoder bean.",
                )

            h2_isolated = (
                '@Profile("!prod")' in sec_text
                or ("spring.h2.console.enabled" in sec_text and "@ConditionalOnProperty" in sec_text)
            )
            self.add_control(
                "CTRL-H2-ISOLATION",
                "CONFIG",
                h2_isolated,
                "H2 console security filter chain is gated by @ConditionalOnProperty or non-prod @Profile",
            )
            if not h2_isolated and "/h2-console" in sec_text:
                self.add_finding(
                    "CFG-009",
                    "CONFIG",
                    "HIGH",
                    sec_cfg,
                    1,
                    "H2 console filter chain is not conditionally disabled in production",
                    "Found /h2-console matcher without @ConditionalOnProperty or @Profile(\"!prod\").",
                    "Guard the H2 SecurityFilterChain with `@ConditionalOnProperty(name = \"spring.h2.console.enabled\", havingValue = \"true\")`.",
                )

            for idx, line in enumerate(sec_text.splitlines(), start=1):
                if re.search(r"/api/(?:admin|cashier|public/cashier)", line) and "permitAll" in line:
                    self.add_finding(
                        "CFG-007",
                        "CONFIG",
                        "CRITICAL",
                        sec_cfg,
                        idx,
                        "Privileged API path exposed with permitAll()",
                        line.strip(),
                        "Require ADMIN or CASHIER roles on /api/admin/** and /api/cashier/** routes.",
                    )

            has_csp = "contentSecurityPolicy" in sec_text
            has_perm_policy = "Permissions-Policy" in sec_text
            has_hsts = "httpStrictTransportSecurity" in sec_text
            self.add_control(
                "CTRL-SEC-HEADERS",
                "CONFIG",
                has_csp and has_perm_policy and has_hsts,
                "SecurityConfig sets CSP, HSTS, Permissions-Policy, Referrer-Policy, and Frame-Options",
            )
            if not (has_csp and has_perm_policy and has_hsts):
                self.add_finding(
                    "CFG-010",
                    "CONFIG",
                    "MEDIUM",
                    sec_cfg,
                    1,
                    "Missing required HTTP security headers (CSP / Permissions-Policy / HSTS)",
                    "Expected contentSecurityPolicy, Permissions-Policy, and httpStrictTransportSecurity in SecurityConfig.",
                    "Configure CSP, Permissions-Policy, and HSTS headers in SecurityConfig.filterChain.",
                )

        cors_cfg = self.repo_root / "src/main/java/com/example/ticketbooking/config/CorsConfig.java"
        if cors_cfg.exists():
            cors_text = self.read_text(cors_cfg) or ""
            wildcard_with_creds = (
                ('setAllowedOrigins(List.of("*"))' in cors_text or 'addAllowedOrigin("*")' in cors_text)
                and "setAllowCredentials(true)" in cors_text
            )
            self.add_control(
                "CTRL-CORS",
                "CONFIG",
                not wildcard_with_creds,
                "CORS configuration avoids wildcard '*' combined with credentials",
            )
            if wildcard_with_creds:
                self.add_finding(
                    "CFG-008",
                    "CONFIG",
                    "HIGH",
                    cors_cfg,
                    1,
                    "Wildcard CORS origin combined with allowCredentials(true)",
                    "Allowing '*' with credentials undermines cross-origin protection.",
                    "Load explicit allowed origins from `app.cors.allowed-origins`.",
                )

        # Flyway deterministic migrations + Hibernate ddl-auto=validate check
        migrations_dir = self.repo_root / "src/main/resources/db/migration"
        has_v1_sql = migrations_dir.exists() and any(migrations_dir.glob("V1__*.sql"))
        dev_props_map = self.parse_properties(self.repo_root / "src/main/resources/application.properties")
        flyway_enabled = (dev_props_map.get("spring.flyway.enabled") or (0, ""))[1].lower() == "true"
        ddl_validate = (dev_props_map.get("spring.jpa.hibernate.ddl-auto") or (0, ""))[1].lower() == "validate"
        prod_ddl_validate = (props.get("spring.jpa.hibernate.ddl-auto") or (0, ""))[1].lower() == "validate"
        flyway_ok = has_v1_sql and flyway_enabled and ddl_validate and prod_ddl_validate
        self.add_control(
            "CTRL-FLYWAY-VALIDATE",
            "CONFIG",
            flyway_ok,
            "Flyway SQL migrations enabled with strict Hibernate ddl-auto=validate across dev and prod",
        )
        if not flyway_ok:
            self.add_finding(
                "CFG-011",
                "CONFIG",
                "MEDIUM",
                self.repo_root / "src/main/resources/application.properties",
                1,
                "Flyway migrations or strict ddl-auto=validate missing",
                "Expected V1__*.sql migration, spring.flyway.enabled=true, and ddl-auto=validate in dev and prod.",
                "Enable Flyway migrations and set `spring.jpa.hibernate.ddl-auto=validate`.",
            )

        # Actuator safe minimal exposure check (block *, env, heapdump, beans, shutdown, show-details=always)
        dangerous_actuator = {"*", "env", "heapdump", "beans", "shutdown", "threaddump", "mappings", "configprops"}
        actuator_ok = True
        for prop_path, prop_map in [
            (self.repo_root / "src/main/resources/application.properties", dev_props_map),
            (prod_props, props),
        ]:
            exp = (prop_map.get("management.endpoints.web.exposure.include") or (0, ""))[1]
            exposed = {x.strip().lower() for x in exp.split(",") if x.strip()}
            details = (prop_map.get("management.endpoint.health.show-details") or (0, ""))[1].lower()
            if not exposed or (exposed & dangerous_actuator) or details != "never":
                actuator_ok = False
                self.add_finding(
                    "CFG-012",
                    "CONFIG",
                    "HIGH",
                    prop_path,
                    1,
                    "Unsafe Spring Boot Actuator endpoint exposure or health detail leakage",
                    f"exposure='{exp}', show-details='{details}'.",
                    "Restrict `management.endpoints.web.exposure.include=health,info` and `management.endpoint.health.show-details=never`.",
                )
        self.add_control(
            "CTRL-ACTUATOR-SAFE",
            "CONFIG",
            actuator_ok,
            "Actuator exposes only minimal health/info/prometheus probes with show-details=never",
        )

        # Swagger UI / OpenAPI docs must default to disabled in production profile
        swagger_prod_ok = True
        if prod_props.exists():
            api_docs_val = (props.get("springdoc.api-docs.enabled") or (0, ""))[1].strip().lower()
            ui_val = (props.get("springdoc.swagger-ui.enabled") or (0, ""))[1].strip().lower()

            def _defaults_false(val: str) -> bool:
                return val == "false" or bool(re.match(r"^\$\{[a-z0-9_]+:false\}$", val))

            if not (_defaults_false(api_docs_val) and _defaults_false(ui_val)):
                swagger_prod_ok = False
                self.add_finding(
                    "CFG-013",
                    "CONFIG",
                    "HIGH",
                    prod_props,
                    1,
                    "Swagger UI or OpenAPI docs enabled by default in production profile",
                    f"springdoc.api-docs.enabled='{api_docs_val}', springdoc.swagger-ui.enabled='{ui_val}'.",
                    "Set `springdoc.api-docs.enabled=${SWAGGER_ENABLED:false}` and `springdoc.swagger-ui.enabled=${SWAGGER_ENABLED:false}` in application-prod.properties.",
                )
        self.add_control(
            "CTRL-SWAGGER-PROD-OFF",
            "CONFIG",
            swagger_prod_ok,
            "Swagger UI and OpenAPI docs default to disabled in production profile",
        )

    # ------------------------------------------------------------------
    # 3. RBAC, OAuth2, QR Integrity, Booking Anti-DoS & Token Revocation
    # ------------------------------------------------------------------
    def check_authz_and_integrity(self) -> None:
        ctrl_dir = self.repo_root / "src/main/java/com/example/ticketbooking/controller"
        svc_dir = self.repo_root / "src/main/java/com/example/ticketbooking/service"
        sec_dir = self.repo_root / "src/main/java/com/example/ticketbooking/security"

        privileged_controllers = [
            "AdminController.java",
            "AdminDashboardController.java",
            "CashierDashboardController.java",
            "PublicCashierController.java",
            "SecurityMonitoringController.java",
        ]
        rbac_ok = True
        for name in privileged_controllers:
            fpath = ctrl_dir / name
            if not fpath.exists():
                continue
            text = self.read_text(fpath) or ""
            if "@PreAuthorize" not in text:
                rbac_ok = False
                self.add_finding(
                    "AUTHZ-001",
                    "AUTHZ",
                    "CRITICAL",
                    fpath,
                    1,
                    f"Missing @PreAuthorize guard in {name}",
                    "Privileged controller lacks method/class-level @PreAuthorize annotation.",
                    "Add class-level `@PreAuthorize(\"hasRole('ADMIN')\")` or `@PreAuthorize(\"hasAnyRole('CASHIER', 'ADMIN')\")`.",
                )

        for name in ("EventController.java", "LeagueController.java"):
            fpath = ctrl_dir / name
            if not fpath.exists():
                continue
            lines = (self.read_text(fpath) or "").splitlines()
            for idx, line in enumerate(lines):
                if re.search(r"@(?:PostMapping|PutMapping|DeleteMapping|PatchMapping)", line):
                    window = "\n".join(lines[max(0, idx - 2) : min(len(lines), idx + 3)])
                    if "@PreAuthorize" not in window:
                        rbac_ok = False
                        self.add_finding(
                            "AUTHZ-002",
                            "AUTHZ",
                            "HIGH",
                            fpath,
                            idx + 1,
                            f"Mutating endpoint missing @PreAuthorize in {name}",
                            line.strip(),
                            "Protect administrative write endpoints with `@PreAuthorize(\"hasRole('ADMIN')\")`.",
                        )

        self.add_control(
            "CTRL-RBAC",
            "AUTHZ",
            rbac_ok,
            "Privileged controllers and catalog write endpoints enforce @PreAuthorize RBAC",
        )

        # Google OAuth2 pre-account takeover & staff auto-link guard
        auth_ctrl = ctrl_dir / "AuthController.java"
        oauth_safe = True
        if auth_ctrl.exists():
            atext = self.read_text(auth_ctrl) or ""
            if "findOrCreateGoogleUser" in atext:
                checks_password = "getPassword()" in atext and "CONFLICT" in atext
                blocks_staff = '"ADMIN"' in atext and '"CASHIER"' in atext and "FORBIDDEN" in atext
                if not checks_password or not blocks_staff:
                    oauth_safe = False
                    self.add_finding(
                        "HIGH-001",
                        "AUTHZ",
                        "HIGH",
                        auth_ctrl,
                        1,
                        "Google OAuth2 account linking vulnerable to pre-account takeover or staff hijacking",
                        "findOrCreateGoogleUser must block silent linking onto existing password accounts (409) and privileged staff accounts (403).",
                        "Reject auto-linking when `existingUser.getPassword()` is non-blank or role is ADMIN/CASHIER.",
                    )
        self.add_control(
            "CTRL-OAUTH-LINK",
            "AUTHZ",
            oauth_safe,
            "Google OAuth2 prevents pre-account takeover and staff role auto-linking",
        )

        # Seat inventory PESSIMISTIC_WRITE lock + pending cap + scheduled expiration
        event_repo = self.repo_root / "src/main/java/com/example/ticketbooking/repository/EventRepository.java"
        has_lock = event_repo.exists() and "PESSIMISTIC_WRITE" in (self.read_text(event_repo) or "")
        self.add_control(
            "CTRL-SEAT-LOCK",
            "INTEGRITY",
            has_lock,
            "Seat inventory repository uses JPA PESSIMISTIC_WRITE row locking",
        )
        if not has_lock and event_repo.exists():
            self.add_finding(
                "INT-001",
                "INTEGRITY",
                "HIGH",
                event_repo,
                1,
                "Missing PESSIMISTIC_WRITE lock on seat inventory repository",
                "Concurrent ticket purchases may oversell available seats without row locking.",
                "Annotate seat-update lookup with `@Lock(LockModeType.PESSIMISTIC_WRITE)`.",
            )

        booking_svc = svc_dir / "BookingService.java"
        rate_filter = sec_dir / "RateLimitFilter.java"
        booking_dos_ok = True
        if booking_svc.exists():
            btext = self.read_text(booking_svc) or ""
            has_cap = "countByUser_IdAndStatus" in btext and "maxPendingPerUser" in btext
            has_expiry = "@Scheduled" in btext and "expireStalePendingBookings" in btext
            if not has_cap or not has_expiry:
                booking_dos_ok = False
                self.add_finding(
                    "HIGH-003",
                    "INTEGRITY",
                    "HIGH",
                    booking_svc,
                    1,
                    "Booking inventory vulnerable to unpaid seat hoarding DoS",
                    "BookingService lacks a per-user PENDING booking cap or scheduled expiration sweep.",
                    "Enforce `maxPendingPerUser` and run `@Scheduled expireStalePendingBookings()` to restore seats.",
                )
        if rate_filter.exists():
            rtext = self.read_text(rate_filter) or ""
            if '"/api/bookings"' not in rtext:
                booking_dos_ok = False
                self.add_finding(
                    "HIGH-003B",
                    "INTEGRITY",
                    "MEDIUM",
                    rate_filter,
                    1,
                    "POST /api/bookings is not rate-limited in RateLimitFilter",
                    "Unthrottled booking creation enables rapid seat exhaustion.",
                    "Apply per-IP rate limiting to `POST /api/bookings`.",
                )
        self.add_control(
            "CTRL-BOOKING-DOS",
            "INTEGRITY",
            booking_dos_ok,
            "Booking flow enforces pending cap, rate limiting, and scheduled seat expiration",
        )

        # QR pass confirmation gate + HMAC-SHA256 signing
        booking_ctrl = ctrl_dir / "BookingController.java"
        qr_svc = svc_dir / "QrCodeService.java"
        qr_ok = True
        if booking_ctrl.exists():
            bctext = self.read_text(booking_ctrl) or ""
            if "BookingStatus.CONFIRMED" not in bctext or "HttpStatus.CONFLICT" not in bctext:
                qr_ok = False
                self.add_finding(
                    "HIGH-002",
                    "INTEGRITY",
                    "HIGH",
                    booking_ctrl,
                    1,
                    "QR pass endpoint does not restrict issuance to CONFIRMED/COMPLETED bookings",
                    "Unpaid PENDING or CANCELLED bookings could download entry QR passes.",
                    "Return `409 Conflict` unless booking status is CONFIRMED or COMPLETED.",
                )
        if qr_svc.exists():
            qtext = self.read_text(qr_svc) or ""
            if "HmacSHA256" not in qtext or "MessageDigest.isEqual" not in qtext:
                qr_ok = False
                self.add_finding(
                    "HIGH-002B",
                    "INTEGRITY",
                    "HIGH",
                    qr_svc,
                    1,
                    "QR ticket payload is unsigned and vulnerable to offline forgery",
                    "QrCodeService does not embed an HMAC-SHA256 tag or constant-time verification.",
                    "Sign ticket payloads with HMAC-SHA256 and verify signatures via `MessageDigest.isEqual`.",
                )
        self.add_control(
            "CTRL-QR-HMAC",
            "INTEGRITY",
            qr_ok,
            "QR entry passes require CONFIRMED status and embed HMAC-SHA256 signatures",
        )

        # Midtrans webhook signature & amount verification
        payment_ctrl = ctrl_dir / "PaymentController.java"
        midtrans_svc = svc_dir / "MidtransService.java"
        pay_text = (self.read_text(payment_ctrl) or "") + "\n" + (self.read_text(midtrans_svc) or "")
        has_const_time = "MessageDigest.isEqual" in pay_text
        has_amount_check = "gross_amount" in pay_text and "compareTo" in pay_text
        self.add_control(
            "CTRL-WEBHOOK-SIG",
            "INTEGRITY",
            has_const_time and has_amount_check,
            "Midtrans webhook verifies constant-time SHA-512 signature and gross_amount",
        )
        if not has_const_time and payment_ctrl.exists():
            self.add_finding(
                "INT-002",
                "INTEGRITY",
                "HIGH",
                payment_ctrl,
                1,
                "Webhook signature verification does not use constant-time comparison",
                "Using String.equals() for MAC/signature checks leaks timing side-channels.",
                "Compare signature bytes using `MessageDigest.isEqual(...)`.",
            )

        # Real JWT revocation (tokenVersion + force-logout-all + real audit logs)
        admin_ctrl = ctrl_dir / "AdminController.java"
        jwt_filter = sec_dir / "JwtAuthenticationFilter.java"
        revocation_ok = True
        if jwt_filter.exists():
            ftext = self.read_text(jwt_filter) or ""
            if "isGloballyRevoked" not in ftext or "getSafeTokenVersion" not in ftext:
                revocation_ok = False
                self.add_finding(
                    "HIGH-004",
                    "AUTHZ",
                    "HIGH",
                    jwt_filter,
                    1,
                    "JwtAuthenticationFilter does not enforce tokenVersion or global revocation",
                    "Compromised tokens remain valid after password changes or force-logout-all.",
                    "Verify both `isGloballyRevoked(claims)` and per-user `tokenVersion` inside JwtAuthenticationFilter.",
                )
        if admin_ctrl.exists():
            actext = self.read_text(admin_ctrl) or ""
            if "revokeAllTokens()" not in actext:
                revocation_ok = False
                self.add_finding(
                    "HIGH-004B",
                    "AUTHZ",
                    "HIGH",
                    admin_ctrl,
                    1,
                    "Admin force-logout-all endpoint is a non-functional stub",
                    "POST /api/admin/security/force-logout-all does not invoke jwtTokenProvider.revokeAllTokens().",
                    "Wire forceLogoutAll() to `jwtTokenProvider.revokeAllTokens()`.",
                )
            if "192.168.1.100" in actext or "192.168.1.101" in actext:
                revocation_ok = False
                self.add_finding(
                    "HIGH-004C",
                    "AUTHZ",
                    "MEDIUM",
                    admin_ctrl,
                    1,
                    "Admin audit-logs endpoint returns hardcoded dummy entries",
                    "Real security incidents are invisible to administrators.",
                    "Return live bounded audit events from SecurityAuditService.",
                )
        self.add_control(
            "CTRL-JWT-REVOKE",
            "AUTHZ",
            revocation_ok,
            "Real JWT revocation (password change + force-logout-all) and live audit logs are wired",
        )

        # CSV export spreadsheet formula injection protection
        export_svc = svc_dir / "BookingExportService.java"
        csv_util = self.repo_root / "src/main/java/com/example/ticketbooking/util/CsvSanitizer.java"
        csv_ok = True
        if export_svc.exists():
            etext = self.read_text(export_svc) or ""
            ctext = self.read_text(csv_util) or "" if csv_util.exists() else ""
            uses_sanitizer = "CsvSanitizer.escapeCell" in etext
            blocks_triggers = all(
                marker in ctext for marker in ("'='", "'+'", "'-'", "'@'", "'\\t'", "'\\r'")
            )
            if not (uses_sanitizer and blocks_triggers):
                csv_ok = False
                self.add_finding(
                    "INT-003",
                    "INTEGRITY",
                    "MEDIUM",
                    export_svc,
                    1,
                    "CSV booking export lacks OWASP spreadsheet formula injection neutralization",
                    "BookingExportService must format cells via CsvSanitizer neutralizing =, +, -, @, tab, and CR.",
                    "Route all CSV cells through `CsvSanitizer.escapeCell(...)`.",
                )
        self.add_control(
            "CTRL-CSV-SANITIZE",
            "INTEGRITY",
            csv_ok,
            "CSV booking exports enforce RFC-4180 quoting and OWASP formula neutralization",
        )

        # Prometheus scrape endpoint must enforce ADMIN role and never be permitAll
        sec_cfg = self.repo_root / "src/main/java/com/example/ticketbooking/config/SecurityConfig.java"
        prom_rbac_ok = True
        if sec_cfg.exists():
            stext = self.read_text(sec_cfg) or ""
            has_admin_guard = bool(
                re.search(r'"/actuator/prometheus"[^;\n]*\.hasRole\(\s*"ADMIN"\s*\)', stext)
            )
            exposed_public = bool(
                re.search(
                    r'"/actuator/prometheus"(?:(?!\.hasRole|\.hasAnyRole|\.authenticated|\.requestMatchers).)*\.permitAll\(\)',
                    stext,
                    flags=re.DOTALL,
                )
            )
            if not has_admin_guard or exposed_public:
                prom_rbac_ok = False
                self.add_finding(
                    "AUTHZ-003",
                    "AUTHZ",
                    "HIGH",
                    sec_cfg,
                    1,
                    "Prometheus /actuator/prometheus scrape endpoint is missing ADMIN RBAC guard",
                    "SecurityConfig must restrict GET /actuator/prometheus to hasRole(\"ADMIN\") and never permitAll().",
                    "Require `.requestMatchers(antMatcher(HttpMethod.GET, \"/actuator/prometheus\")).hasRole(\"ADMIN\")`.",
                )
        self.add_control(
            "CTRL-PROMETHEUS-RBAC",
            "AUTHZ",
            prom_rbac_ok,
            "Prometheus /actuator/prometheus scrape endpoint strictly enforces ADMIN role",
        )

    # ------------------------------------------------------------------
    # 4. Java SAST & Memory Hygiene Checks
    # ------------------------------------------------------------------
    def check_java_sast(self) -> None:
        java_rules: List[Tuple[str, str, str, re.Pattern[str], str]] = [
            (
                "JAVA-001",
                "CRITICAL",
                "Potential SQL/JPQL injection via string concatenation",
                re.compile(r"(?:@Query|createQuery|createNativeQuery|executeQuery|executeUpdate)\s*\([^)]*\+"),
                "Use bound named parameters (`:param`) or `PreparedStatement` instead of string concatenation.",
            ),
            (
                "JAVA-002",
                "CRITICAL",
                "OS command execution sink detected",
                re.compile(r"\bRuntime\.getRuntime\(\)\.exec\b|\bnew\s+ProcessBuilder\b"),
                "Avoid invoking OS commands from web handlers; strictly allowlist arguments if unavoidable.",
            ),
            (
                "JAVA-003",
                "CRITICAL",
                "Unsafe Java deserialization sink detected",
                re.compile(r"\bnew\s+ObjectInputStream\b|\bXMLDecoder\b"),
                "Replace Java native serialization with typed JSON DTOs (Jackson).",
            ),
            (
                "JAVA-004",
                "HIGH",
                "Potential weak cryptographic hash algorithm (MD5 / SHA-1)",
                re.compile(r'MessageDigest\.getInstance\s*\(\s*"(?:MD5|SHA-1|SHA1)"\s*\)'),
                "Use SHA-256 or SHA-512 for digests and BCrypt/Argon2 for passwords.",
            ),
            (
                "JAVA-005",
                "MEDIUM",
                "Non-cryptographic java.util.Random usage in security/token code",
                re.compile(r"\bnew\s+Random\s*\("),
                "Use `java.security.SecureRandom` for security-sensitive tokens, OTPs, or references.",
            ),
            (
                "JAVA-006",
                "HIGH",
                "Potential XML parser without explicit XXE hardening",
                re.compile(r"\b(?:DocumentBuilderFactory|SAXParserFactory|XMLInputFactory)\.newInstance\s*\("),
                "Disable external entities (`disallow-doctype-decl`) on XML parser factories.",
            ),
        ]

        sensitive_log_re = re.compile(
            r"logger\.(?:info|debug|warn|error|trace)\s*\([^)]*(?:password|jwtSecret|serverKey|authorizationHeader)\s*(?:\+|,)",
            re.IGNORECASE,
        )

        hits_before = len(self.findings)
        for fpath in self.iter_files("src/main/java", {".java"}):
            text = self.read_text(fpath)
            if not text:
                continue
            for idx, line in enumerate(text.splitlines(), start=1):
                stripped = line.strip()
                if stripped.startswith("//") or stripped.startswith("*"):
                    continue
                for rule_id, sev, title, pat, fix in java_rules:
                    if rule_id == "JAVA-005" and not any(
                        part in self.rel(fpath).lower() for part in ("security", "auth", "token", "booking", "payment")
                    ):
                        continue
                    if pat.search(line):
                        self.add_finding(rule_id, "JAVA_SAST", sev, fpath, idx, title, stripped, fix)

                if sensitive_log_re.search(line):
                    self.add_finding(
                        "JAVA-007",
                        "JAVA_SAST",
                        "MEDIUM",
                        fpath,
                        idx,
                        "Potentially sensitive credential/token value passed to logger",
                        stripped,
                        "Redact secrets, passwords, and JWT tokens before logging.",
                    )

        # Check bounded eviction on in-memory security ConcurrentHashMaps
        sec_dir = self.repo_root / "src/main/java/com/example/ticketbooking/security"
        for fname in ("RateLimitFilter.java", "SecurityAuditService.java"):
            fpath = sec_dir / fname
            if fpath.exists():
                text = self.read_text(fpath) or ""
                if "ConcurrentHashMap" in text and "removeIf" not in text:
                    self.add_finding(
                        "MED-001",
                        "JAVA_SAST",
                        "MEDIUM",
                        fpath,
                        1,
                        f"Unbounded in-memory ConcurrentHashMap in {fname}",
                        "Expired IP tracking buckets are never evicted, creating an OOM DoS risk under distributed traffic.",
                        "Add periodic stale-entry eviction using `entrySet().removeIf(...)`.",
                    )

        self.add_control(
            "CTRL-JAVA-SAST",
            "JAVA_SAST",
            len(self.findings) == hits_before,
            "Java backend free of SQL concat, command exec, weak crypto, and unbounded IP maps",
        )

    # ------------------------------------------------------------------
    # 5. Dependency EOL Check (pom.xml)
    # ------------------------------------------------------------------
    def check_dependencies(self) -> None:
        pom = self.repo_root / "pom.xml"
        deps_ok = True
        if pom.exists():
            text = self.read_text(pom) or ""
            m = re.search(
                r"<artifactId>\s*spring-boot-starter-parent\s*</artifactId>\s*<version>\s*(\d+)\.(\d+)\.(\d+)\s*</version>",
                text,
            )
            if m:
                major, minor, patch = int(m.group(1)), int(m.group(2)), int(m.group(3))
                if (major, minor) < (3, 3):
                    deps_ok = False
                    self.add_finding(
                        "HIGH-005",
                        "DEPENDENCIES",
                        "HIGH",
                        pom,
                        1,
                        f"End-of-life Spring Boot parent version ({major}.{minor}.{patch})",
                        "Spring Boot versions below 3.3.x are EOL and miss upstream Spring Security/Tomcat CVE patches.",
                        "Upgrade `spring-boot-starter-parent` to a supported Spring Boot 3.4.x+ release.",
                    )
        self.add_control(
            "CTRL-DEPS-EOL",
            "DEPENDENCIES",
            deps_ok,
            "Spring Boot parent dependency is on a supported, security-patched minor line (3.3+)",
        )

    # ------------------------------------------------------------------
    # 6. Frontend XSS, DOM & Transport Security Checks
    # ------------------------------------------------------------------
    def check_frontend_sast(self) -> None:
        js_danger_rules: List[Tuple[str, str, str, re.Pattern[str], str]] = [
            (
                "FE-001",
                "HIGH",
                "Dynamic code execution sink (eval / new Function)",
                re.compile(r"\beval\s*\(|\bnew\s+Function\s*\("),
                "Eliminate eval/new Function; parse structured data with JSON.parse instead.",
            ),
            (
                "FE-002",
                "HIGH",
                "Dangerous DOM write sink (document.write)",
                re.compile(r"\bdocument\.writeln?\s*\("),
                "Use safe DOM element creation (`document.createElement` + `textContent`).",
            ),
            (
                "FE-003",
                "HIGH",
                "javascript: URI scheme detected",
                re.compile(r"""(?:href|src)\s*=\s*["']\s*javascript:""", re.IGNORECASE),
                "Use `<button type=\"button\">` with an event listener instead of `javascript:` links.",
            ),
        ]

        http_asset_re = re.compile(
            r"""<(?:script|link|iframe|img)\b[^>]*(?:src|href)\s*=\s*["']http://(?!localhost|127\.0\.0\.1)[^"']+["']""",
            re.IGNORECASE,
        )
        blank_anchor_re = re.compile(r"""<a\b[^>]*target\s*=\s*["']_blank["'][^>]*>""", re.IGNORECASE)
        inline_interp_re = re.compile(r"\$\{([^}]+)\}")

        hits_before = len(self.findings)

        for fpath in self.iter_files("src/main/resources/static", {".js", ".html"}):
            text = self.read_text(fpath)
            if not text:
                continue
            lines = text.splitlines()

            for idx, line in enumerate(lines, start=1):
                stripped = line.strip()
                if stripped.startswith("//") or stripped.startswith("*"):
                    continue

                for rule_id, sev, title, pat, fix in js_danger_rules:
                    if pat.search(line):
                        self.add_finding(rule_id, "FRONTEND_SAST", sev, fpath, idx, title, stripped, fix)

                if fpath.suffix == ".html":
                    if http_asset_re.search(line):
                        self.add_finding(
                            "FE-004",
                            "FRONTEND_SAST",
                            "MEDIUM",
                            fpath,
                            idx,
                            "Plaintext HTTP external resource loaded",
                            stripped,
                            "Switch external scripts, stylesheets, and images to HTTPS.",
                        )
                    for m in blank_anchor_re.finditer(line):
                        tag = m.group(0)
                        if not re.search(r"""rel\s*=\s*["'][^"']*(?:noopener|noreferrer)""", tag, re.IGNORECASE):
                            self.add_finding(
                                "FE-005",
                                "FRONTEND_SAST",
                                "LOW",
                                fpath,
                                idx,
                                "External link with target=\"_blank\" missing rel=\"noopener noreferrer\"",
                                tag,
                                "Add `rel=\"noopener noreferrer\"` to prevent reverse tabnabbing.",
                            )

                if fpath.suffix == ".js" and re.search(r"\.(?:innerHTML|outerHTML)\s*=", line):
                    if "return " in stripped or "= ''" in stripped or '= ""' in stripped:
                        continue
                    interps = inline_interp_re.findall(line)
                    unsafe_exprs = []
                    for expr in interps:
                        e = expr.strip()
                        if any(
                            safe in e
                            for safe in (
                                "escapeHtml(", "escapeAttr(", "escape(", "encodeURIComponent(",
                                "Number(", "parseInt(", "parseFloat(", ".toFixed(", ".toLocaleString(",
                                ".length", " ? '", ' ? "', "iconMap[",
                            )
                        ):
                            continue
                        if re.fullmatch(r"[A-Za-z0-9_.]*(?:Count|Total|Price|Seats|Id|Index|Time|Minutes|Percent)", e):
                            continue
                        unsafe_exprs.append(e)
                    if unsafe_exprs:
                        self.add_finding(
                            "FE-006",
                            "FRONTEND_SAST",
                            "LOW",
                            fpath,
                            idx,
                            "Unescaped interpolation in innerHTML/outerHTML (manual review)",
                            f"Expression(s) {', '.join(unsafe_exprs)} assigned via innerHTML: {stripped[:120]}",
                            "Wrap untrusted values with `escapeHtml(...)` or assign via `textContent`.",
                        )

        self.add_control(
            "CTRL-FRONTEND-SAST",
            "FRONTEND_SAST",
            len(self.findings) == hits_before,
            "Frontend static assets free of XSS sinks, HTTP assets, and reverse tabnabbing",
        )

    # ------------------------------------------------------------------
    # 7. Dockerfile & GitHub Actions Hygiene
    # ------------------------------------------------------------------
    def check_container_and_ci(self) -> None:
        dockerfile = self.repo_root / "Dockerfile"
        if dockerfile.exists():
            df_text = self.read_text(dockerfile) or ""
            has_non_root = bool(re.search(r"^\s*USER\s+(?!root\b|0\b)\S+", df_text, re.MULTILINE))
            has_healthcheck = "HEALTHCHECK" in df_text
            has_safe_env = "H2_CONSOLE_ENABLED=false" in df_text and "APP_SEED_DEFAULT_USERS=false" in df_text
            self.add_control(
                "CTRL-DOCKER-HARDENED",
                "CONTAINER_CI",
                has_non_root and has_healthcheck and has_safe_env,
                "Dockerfile runs as non-root with HEALTHCHECK and safe default env toggles",
            )
            if not has_non_root:
                self.add_finding(
                    "OPS-001",
                    "CONTAINER_CI",
                    "MEDIUM",
                    dockerfile,
                    1,
                    "Dockerfile does not switch to a non-root USER",
                    "Running containers as root increases blast radius on container compromise.",
                    "Create a dedicated non-root user and add `USER appuser` before ENTRYPOINT.",
                )
            if not has_safe_env:
                self.add_finding(
                    "OPS-004",
                    "CONTAINER_CI",
                    "HIGH",
                    dockerfile,
                    1,
                    "Dockerfile does not disable H2 console and default dev seeding via ENV defaults",
                    "Running the built image without env overrides could inherit dev settings.",
                    "Set `ENV H2_CONSOLE_ENABLED=false APP_SEED_DEFAULT_USERS=false` in Dockerfile.",
                )

        wf_dir = self.repo_root / ".github/workflows"
        untrusted_ctx_re = re.compile(
            r"\$\{\{\s*github\.event\.(?:issue\.title|issue\.body|pull_request\.title|pull_request\.body|comment\.body|head_commit\.message)\s*\}\}"
        )
        ci_ok = True
        if wf_dir.exists():
            for wf in self.iter_files(".github/workflows", {".yml", ".yaml"}):
                text = self.read_text(wf) or ""
                if "permissions:" not in text:
                    ci_ok = False
                    self.add_finding(
                        "OPS-002",
                        "CONTAINER_CI",
                        "MEDIUM",
                        wf,
                        1,
                        "GitHub Actions workflow missing explicit permissions block",
                        "Default GITHUB_TOKEN permissions may be overly broad.",
                        "Declare explicit least-privilege `permissions: contents: read` at workflow or job level.",
                    )
                for idx, line in enumerate(text.splitlines(), start=1):
                    if untrusted_ctx_re.search(line):
                        ci_ok = False
                        self.add_finding(
                            "OPS-003",
                            "CONTAINER_CI",
                            "HIGH",
                            wf,
                            idx,
                            "Untrusted GitHub event context interpolated directly in workflow",
                            line.strip(),
                            "Pass untrusted event fields through an `env:` variable instead of `${{ ... }}` in `run:`.",
                        )

        self.add_control(
            "CTRL-CI-HYGIENE",
            "CONTAINER_CI",
            ci_ok,
            "GitHub Actions workflows declare least-privilege permissions and avoid script injection",
        )

    # ------------------------------------------------------------------
    # 8. Optional Maven Security Test Suite Runner
    # ------------------------------------------------------------------
    def run_security_tests(self) -> bool:
        mvnw = self.repo_root / ("mvnw.cmd" if os.name == "nt" else "mvnw")
        if not mvnw.exists():
            print("[WARN] Maven Wrapper not found; skipping security test suite.")
            return True
        cmd = [str(mvnw), "-B", "test", "-Dtest=SecurityHardeningTests,ProductionHardeningTests"]
        print(f"\nRunning security test suite: {' '.join(cmd)}")
        proc = subprocess.run(cmd, cwd=self.repo_root)
        ok = proc.returncode == 0
        self.add_control(
            "CTRL-SEC-TESTS",
            "TESTS",
            ok,
            "Automated Spring SecurityHardeningTests & ProductionHardeningTests passed",
            detail=f"Exit code: {proc.returncode}",
        )
        if not ok:
            self.add_finding(
                "TEST-001",
                "TESTS",
                "HIGH",
                self.repo_root / "src/test/java/com/example/ticketbooking/SecurityHardeningTests.java",
                1,
                "Security test suite failed or could not run",
                f"Maven exited with code {proc.returncode}.",
                "Inspect Maven test logs and resolve failing security assertions.",
            )
        return ok

    def run_all(self, run_tests: bool = False) -> None:
        self.check_secrets()
        self.check_spring_config()
        self.check_authz_and_integrity()
        self.check_java_sast()
        self.check_dependencies()
        self.check_frontend_sast()
        self.check_container_and_ci()
        if run_tests:
            self.run_security_tests()
        self.findings.sort(key=lambda f: (-SEVERITY_ORDER[f.severity], f.file, f.line))


def print_terminal_report(auditor: SecurityAuditor, use_color: bool = True) -> None:
    def c(key: str, text: str) -> str:
        return f"{ANSI[key]}{text}{ANSI['RESET']}" if use_color else text

    counts = {sev: 0 for sev in SEVERITY_ORDER}
    for f in auditor.findings:
        counts[f.severity] += 1

    passed_ctrl = sum(1 for ctrl in auditor.controls if ctrl.passed)
    total_ctrl = len(auditor.controls)

    print(c("BOLD", "=" * 72))
    print(c("BOLD", "  FootballTix Security Audit Report v2 (SAST & Hardening)"))
    print(c("BOLD", "=" * 72))
    print(f"Repository : {auditor.repo_root}")
    print(f"Timestamp  : {datetime.now(timezone.utc).strftime('%Y-%m-%d %H:%M:%S UTC')}")
    print(f"Controls   : {passed_ctrl}/{total_ctrl} passed")
    print(
        "Findings   : "
        + " | ".join(
            f"{c(sev, sev)}: {counts[sev]}" for sev in ("CRITICAL", "HIGH", "MEDIUM", "LOW", "INFO")
        )
    )
    print("-" * 72)

    print(c("BOLD", "\n[Security Controls Checklist]"))
    for ctrl in auditor.controls:
        badge = c("PASS", "PASS") if ctrl.passed else c("CRITICAL", "FAIL")
        print(f"  [{badge}] {ctrl.control_id:<20} {ctrl.summary}")

    if auditor.findings:
        print(c("BOLD", "\n[Findings Detail]"))
        for f in auditor.findings:
            print(f"\n  [{c(f.severity, f.severity)}] {f.rule_id} | {f.title}")
            print(f"    Location    : {f.file}:{f.line}")
            print(f"    Detail      : {f.detail}")
            print(f"    Remediation : {f.remediation}")
    else:
        print(c("PASS", "\nNo security findings detected across all static checks!"))

    print("\n" + "=" * 72)


def export_json(auditor: SecurityAuditor, out_path: Path) -> None:
    payload = {
        "repository": str(auditor.repo_root),
        "timestamp_utc": datetime.now(timezone.utc).isoformat(),
        "summary": {
            "controls_passed": sum(1 for c in auditor.controls if c.passed),
            "controls_total": len(auditor.controls),
            "findings_by_severity": {
                sev: sum(1 for f in auditor.findings if f.severity == sev)
                for sev in ("CRITICAL", "HIGH", "MEDIUM", "LOW", "INFO")
            },
        },
        "controls": [dataclasses.asdict(c) for c in auditor.controls],
        "findings": [dataclasses.asdict(f) for f in auditor.findings],
    }
    out_path.write_text(json.dumps(payload, indent=2) + "\n", encoding="utf-8")


def export_markdown(auditor: SecurityAuditor, out_path: Path) -> None:
    lines = [
        "# FootballTix Security Audit Report",
        "",
        f"- **Timestamp (UTC)**: `{datetime.now(timezone.utc).strftime('%Y-%m-%d %H:%M:%S UTC')}`",
        f"- **Controls Passed**: `{sum(1 for c in auditor.controls if c.passed)}/{len(auditor.controls)}`",
        f"- **Total Findings**: `{len(auditor.findings)}`",
        "",
        "## Security Controls",
        "",
        "| Status | Control ID | Category | Description |",
        "| --- | --- | --- | --- |",
    ]
    for ctrl in auditor.controls:
        status = "PASS" if ctrl.passed else "FAIL"
        lines.append(f"| **{status}** | `{ctrl.control_id}` | `{ctrl.category}` | {ctrl.summary} |")

    lines.append("")
    lines.append("## Findings")
    lines.append("")
    if not auditor.findings:
        lines.append("No static security findings detected.")
    else:
        lines.extend([
            "| Severity | Rule | Location | Title | Remediation |",
            "| --- | --- | --- | --- | --- |",
        ])
        for f in auditor.findings:
            title = f.title.replace("|", "\\|")
            rem = f.remediation.replace("|", "\\|")
            lines.append(f"| **{f.severity}** | `{f.rule_id}` | `{f.file}:{f.line}` | {title} | {rem} |")

    out_path.write_text("\n".join(lines) + "\n", encoding="utf-8")


def main() -> int:
    default_repo = Path(__file__).resolve().parent.parent
    parser = argparse.ArgumentParser(description="FootballTix Defensive Security Audit Script")
    parser.add_argument("--repo", type=Path, default=default_repo, help="Path to repository root")
    parser.add_argument(
        "--fail-on",
        choices=["CRITICAL", "HIGH", "MEDIUM", "LOW", "NONE"],
        default="HIGH",
        help="Minimum severity level that triggers non-zero exit code (default: HIGH)",
    )
    parser.add_argument("--json", type=Path, help="Optional path to export JSON report")
    parser.add_argument("--markdown", type=Path, help="Optional path to export Markdown report")
    parser.add_argument("--run-tests", action="store_true", help="Also execute Maven security test suites")
    parser.add_argument("--no-color", action="store_true", help="Disable ANSI terminal colors")
    args = parser.parse_args()

    auditor = SecurityAuditor(args.repo)
    auditor.run_all(run_tests=args.run_tests)
    print_terminal_report(auditor, use_color=(not args.no_color and sys.stdout.isatty()))

    if args.json:
        export_json(auditor, args.json)
        print(f"JSON report written to: {args.json}")
    if args.markdown:
        export_markdown(auditor, args.markdown)
        print(f"Markdown report written to: {args.markdown}")

    if args.fail_on == "NONE":
        return 0

    threshold = SEVERITY_ORDER[args.fail_on]
    has_blocking = any(SEVERITY_ORDER[f.severity] >= threshold for f in auditor.findings)
    return 1 if has_blocking else 0


if __name__ == "__main__":
    raise SystemExit(main())
