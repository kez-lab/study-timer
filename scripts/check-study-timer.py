"""Run the Android/JVM and loopback sides of the Study Timer acceptance matrix."""
import hashlib
import json
import os
import re
import subprocess
import unittest
import xml.etree.ElementTree as ET
from pathlib import Path

from check_mcp import REQUIRED_TESTS, artifacts

ROOT = Path(__file__).resolve().parents[1]
MATRIX = {
    "AC-01": ["upgradeKeepsGuestAndPendingRecords"],
    "AC-02": ["midnightClipsActualIntervalsAndCountsOneFocusPerTouchedDay",
              "midnightEndAndDaylightSavingBoundaries"],
    "AC-03": ["pauseGapRestAndOverlap", "test_pause_gaps_and_invalid_intervals",
              "pauseReallyCancelsTheDeadlineAndAReopenDoesNotResumeIt", "immediateResumePreservesOlderPauseGaps"],
    "AC-04": ["test_mutual_consent_and_removal", "test_private_intervals_and_replay"],
    "AC-05": ["test_credentials_logout_and_token_expiry", "logoutWhileLoadingCannotReplaceTheNewOwnersRecords",
              "expiryReturnsToGuestButNetworkLossKeepsTheNotebook", "guestNeverUsesTheConfiguredAccountService",
              "changingServiceOriginIsolatesCredentialsAndAccountData", "failedLoginDoesNotForwardCredentialsOnRedirect"],
    "AC-06": ["test_week_and_midnight_in_viewer_zone", "tiesShareRankAndTheWindowChangesTheOrder"],
    "AC-07": ["test_presence_and_expiry", "presenceExpiresAtTheDeadlineAndPauseIsIdle",
              "test_idle_device_does_not_mask_another_timer"],
    "AC-08": ["test_shop_concurrent_purchase_and_equip", "guestCreditUsesCompletedMinutesAndCannotDoubleCharge",
              "test_no_double_credit_for_overlaps_and_lost_response", "unsentWorkAndGuestPurchasesStayWithTheirOwner",
              "test_different_simultaneous_purchases_cannot_overdraw", "companionFollowsTheActualTimerPhase"],
    "AC-09": ["retrySameSessionAndContinueWithNextOne", "test_lost_response_after_commit",
              "offlineCompletionSurvivesRecreationUntilExplicitRetry"],
    "AC-10": sorted(REQUIRED_TESTS),
}


def require(condition, message):
    if not condition:
        raise SystemExit(message)


def contract():
    wiki = Path("wiki/study-timer.md").read_text()
    block = re.search(r"```mobile-sdd\n(.+?)\n```", wiki, re.DOTALL)
    require(block, "Missing mobile-sdd block")
    spec = json.loads(block[1])
    sources = {"brief": "raw/brief.md", "experiment": "raw/inapp-mcp.md"}
    require(set(spec["requiredSources"]) == sources.keys(), "Missing expected source role")
    claims = {c["id"]: c for c in spec["claims"]}
    rules = {r["id"]: r for r in spec["rules"]}
    for claim in claims.values():
        require(claim["status"] == "supported" and claim["citations"], claim["id"])
        for cite in claim["citations"]:
            start, end = cite["lines"]
            require(cite["path"] == sources.get(cite["role"]), "Invalid source path")
            evidence = Path(cite["path"]).read_text().splitlines()
            require(1 <= start <= end <= len(evidence)
                    and "\n".join(evidence[start - 1:end]) == cite["quote"], f"Source changed for {claim['id']}")
    checked = {step["check"] for scenario in spec["scenarios"] for step in scenario["steps"] if "check" in step}
    require(checked == set(MATRIX) == {c["id"] for c in spec["acceptance"]}, "Update the acceptance matrix")
    for case in spec["acceptance"]:
        refs = rules[case["rule"]]["claims"]
        require(refs and set(refs) <= claims.keys() and case["equals"], case["id"])
    app = Path("app/build.gradle.kts").read_text()
    app_id = next(c for c in spec["acceptance"] if c["id"] == "AC-01")["equals"]["applicationId"]
    require(f'applicationId = "{app_id}"' in app, "Changed Android identity")
    expected = {case["id"]: case["equals"] for case in spec["acceptance"]}
    require(len(expected) == len(spec["acceptance"]), "Duplicate acceptance ID")
    return hashlib.sha256(block[1].encode()).hexdigest(), expected


def compare(expected, observations):
    actual = {}
    for case, metrics in observations:
        row = actual.setdefault(case, {})
        require(not row.keys() & metrics.keys(), f"Repeated observation for {case}")
        row.update(metrics)
    require(actual.keys() == expected.keys(), "Missing or extra observations")
    for case, target in expected.items():
        # Compare JSON types too. In Python, a boolean alone would equal the number 0 or 1.
        require(json.dumps(actual[case], sort_keys=True) == json.dumps(target, sort_keys=True),
                f"{case} observations differ from the contract")
    return actual


class Results(unittest.TextTestResult):
    def __init__(self, *args, **kwargs):
        super().__init__(*args, **kwargs)
        self.passed = set()
        self.observations = []

    def addSuccess(self, test):
        super().addSuccess(test)
        self.passed.add(test.id().split(".")[-1])
        if hasattr(test, "observation"):
            self.observations.append(test.observation)


def jvm_tests(variant, observations):
    android = set()
    for file in Path(f"app/build/test-results/test{variant}UnitTest").glob("TEST-*.xml"):
        suite = ET.parse(file)
        for test in suite.iter("testcase"):
            require(not any(test.find(s) is not None for s in ("failure", "error", "skipped")), test.get("name"))
            android.add(test.get("name"))
        for log in suite.iter("system-out"):
            for line in (log.text or "").splitlines():
                if line.startswith("STUDY_RESULT "):
                    _, case, metrics = line.split(" ", 2)
                    if (case == "AC-10") == (variant == "Mcp"):
                        observations.append((case, json.loads(metrics)))
    return android


def main():
    os.chdir(ROOT)
    output = Path("build/reports/study-timer.json")
    output.parent.mkdir(parents=True, exist_ok=True)
    output.unlink(missing_ok=True)
    digest, expected = contract()
    routing = unittest.TestLoader().discover("scripts", pattern="test_study_mcp.py")
    require(routing.countTestCases() > 0 and unittest.TextTestRunner().run(routing).wasSuccessful(),
            "Study Timer MCP routing tests failed or missing")
    subprocess.run(["./gradlew", ":app:check", ":app:testMcpUnitTest", ":app:lintMcp",
                    ":app:assembleDebug", ":app:assembleRelease", ":app:assembleMcp",
                    ":app:verifyAfsmMmd"], check=True)
    suite = unittest.defaultTestLoader.discover("mock-server")
    result = unittest.TextTestRunner(resultclass=Results).run(suite)
    require(result.wasSuccessful() and not result.skipped, "Server tests failed or skipped")
    observations = list(result.observations)
    android = jvm_tests("Debug", observations)
    isolated = jvm_tests("Mcp", observations)
    require(android <= isolated, "MCP variant must pass the shared tests")
    for case, methods in MATRIX.items():
        missing = set(methods) - (isolated if case == "AC-10" else android | result.passed)
        require(not missing, f"{case} missing passed tests {missing}")
    packages = artifacts()
    mcp = {"androidJvm": len(isolated), "additionalTests": sorted(isolated - android)}
    observations.append(("AC-09", {"inAppMcp": any(packages[v]["inAppMcp"] for v in ("debug", "release"))}))
    observations.append(("AC-10", {k: packages["mcp"][k] for k in ("applicationId", "debuggable", "inAppMcp")}))
    actual = compare(expected, observations)
    report = {"contractSha256": digest, "androidJvm": len(android), "server": result.testsRun,
              "packages": packages, "mcp": mcp,
              "observed": actual, "checks": MATRIX, "deviceJourneys": "separate", "humanReview": "separate"}
    output.write_text(json.dumps(report, indent=2) + "\n")
    print(f"{len(MATRIX)} criteria matched observed results. JVM {len(android)}, server {result.testsRun}.")
    print(f"MCP variant JVM {mcp['androidJvm']} including shared tests. APK isolation verified.")
    print(f"Android UI evidence is separate. Written {output}.")


if __name__ == "__main__":
    main()
