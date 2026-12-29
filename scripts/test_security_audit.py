#!/usr/bin/env python3
"""Regression self-tests for scripts/security-audit.py."""

import json
import pathlib
import shutil
import subprocess
import sys
import tempfile
import unittest


REPO_ROOT = pathlib.Path(__file__).resolve().parent.parent
AUDIT_SCRIPT = REPO_ROOT / "scripts" / "security-audit.py"


class SecurityAuditScriptTest(unittest.TestCase):
    def run_audit(self, target_dir: pathlib.Path, *extra_args: str) -> subprocess.CompletedProcess:
        return subprocess.run(
            [sys.executable, str(AUDIT_SCRIPT), "--repo", str(target_dir), "--no-color", *extra_args],
            capture_output=True,
            text=True,
            check=False,
        )

    def test_live_repository_passes_all_27_controls_with_zero_findings(self) -> None:
        with tempfile.NamedTemporaryFile(suffix=".json") as tmp:
            proc = self.run_audit(REPO_ROOT, "--fail-on", "LOW", "--json", tmp.name)
            self.assertEqual(proc.returncode, 0, msg=proc.stdout + proc.stderr)
            report = json.loads(pathlib.Path(tmp.name).read_text(encoding="utf-8"))

        controls = report.get("controls", [])
        self.assertGreaterEqual(len(controls), 27)
        self.assertTrue(all(c["passed"] for c in controls), msg=[c for c in controls if not c["passed"]])
        self.assertEqual(len(report.get("findings", [])), 0)

    def test_detects_missing_csv_formula_neutralization(self) -> None:
        with tempfile.TemporaryDirectory() as tmpdir:
            root = pathlib.Path(tmpdir)
            svc_dir = root / "src/main/java/com/example/ticketbooking/service"
            svc_dir.mkdir(parents=True)
            (svc_dir / "BookingExportService.java").write_text(
                "public class BookingExportService { String export() { return \"raw\"; } }\n",
                encoding="utf-8",
            )
            out_json = root / "report.json"
            proc = self.run_audit(root, "--fail-on", "MEDIUM", "--json", str(out_json))
            self.assertNotEqual(proc.returncode, 0)
            report = json.loads(out_json.read_text(encoding="utf-8"))
            finding_ids = {f["rule_id"] for f in report.get("findings", [])}
            self.assertIn("INT-003", finding_ids)

    def test_detects_committed_env_file(self) -> None:
        with tempfile.TemporaryDirectory() as tmpdir:
            root = pathlib.Path(tmpdir)
            (root / ".env").write_text("JWT_SECRET=insecure\n", encoding="utf-8")
            out_json = root / "report.json"
            proc = self.run_audit(root, "--fail-on", "HIGH", "--json", str(out_json))
            self.assertNotEqual(proc.returncode, 0)
            report = json.loads(out_json.read_text(encoding="utf-8"))
            failed_controls = {c["control_id"] for c in report.get("controls", []) if not c["passed"]}
            self.assertIn("CTRL-ENV", failed_controls)

    def test_detects_public_prometheus_endpoint(self) -> None:
        with tempfile.TemporaryDirectory() as tmpdir:
            root = pathlib.Path(tmpdir)
            cfg_dir = root / "src/main/java/com/example/ticketbooking/config"
            cfg_dir.mkdir(parents=True)
            (cfg_dir / "SecurityConfig.java").write_text(
                'public class SecurityConfig { void cfg() { auth.requestMatchers(antMatcher("/actuator/prometheus")).permitAll(); } }\n',
                encoding="utf-8",
            )
            out_json = root / "report.json"
            proc = self.run_audit(root, "--fail-on", "HIGH", "--json", str(out_json))
            self.assertNotEqual(proc.returncode, 0)
            report = json.loads(out_json.read_text(encoding="utf-8"))
            finding_ids = {f["rule_id"] for f in report.get("findings", [])}
            failed_controls = {c["control_id"] for c in report.get("controls", []) if not c["passed"]}
            self.assertIn("AUTHZ-003", finding_ids)
            self.assertIn("CTRL-PROMETHEUS-RBAC", failed_controls)

    def test_detects_swagger_enabled_by_default_in_prod(self) -> None:
        with tempfile.TemporaryDirectory() as tmpdir:
            root = pathlib.Path(tmpdir)
            res_dir = root / "src/main/resources"
            res_dir.mkdir(parents=True)
            (res_dir / "application-prod.properties").write_text(
                "springdoc.api-docs.enabled=true\nspringdoc.swagger-ui.enabled=${SWAGGER_ENABLED:true}\n",
                encoding="utf-8",
            )
            out_json = root / "report.json"
            proc = self.run_audit(root, "--fail-on", "HIGH", "--json", str(out_json))
            self.assertNotEqual(proc.returncode, 0)
            report = json.loads(out_json.read_text(encoding="utf-8"))
            finding_ids = {f["rule_id"] for f in report.get("findings", [])}
            failed_controls = {c["control_id"] for c in report.get("controls", []) if not c["passed"]}
            self.assertIn("CFG-013", finding_ids)
            self.assertIn("CTRL-SWAGGER-PROD-OFF", failed_controls)


if __name__ == "__main__":
    unittest.main()
