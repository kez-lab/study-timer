"""Offline checks for the ordinary Android artifacts and the MCP-only test package."""
import os
import re
import shutil
import subprocess
import xml.etree.ElementTree as ET
import zipfile
from pathlib import Path

BASE_ID = "io.github.kezlab.studytimer"
REQUIRED_TESTS = {
    "oneShotInjectionLeavesRetryRealAndRedactsBothReplies",
    "authAndOwnerOperationsAreNeverInterceptedOrRecorded",
    "dashboardErrorsCannotInjectAnAccountOrLedger",
    "ioFailureDoesNotExposeExceptionDetails",
    "shopRestoreRebindsBothMachinesWithoutUploadingOrBuyingTwice",
    "midnightFixtureSplitsOneFocusWithoutCountingPauseOrRest",
    "signingInBlocksCaptureAndEvenAPreviouslyAllowedRestore",
    "busyPausedAndOfflineGuestsCannotBeReplaced",
}


def aapt2():
    local = Path("local.properties")
    match = re.search(r"(?m)^sdk\.dir=(.*)$", local.read_text()) if local.exists() else None
    home = match[1].strip() if match else os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    if home:
        for tool in sorted((Path(home) / "build-tools").glob("*/aapt2"), reverse=True):
            if tool.is_file():
                return str(tool)
    return shutil.which("aapt2") or "aapt2"


def artifacts():
    result = {}
    for name in ("debug", "release", "mcp"):
        isolated = name == "mcp"
        graph = subprocess.check_output([
            "./gradlew", "-q", ":app:dependencies", "--configuration", name + "RuntimeClasspath",
        ], text=True)
        if name + "RuntimeClasspath" not in graph or "FAILED" in graph:
            raise SystemExit(f"Unresolved {name} runtime dependencies")
        modules = sorted(set(re.findall(r"io\.github\.kez-lab:(inapp-mcp[\w.-]*):", graph)))
        if modules != (["inapp-mcp-core"] if isolated else []):
            raise SystemExit(f"Unexpected {name} MCP dependencies {modules}")
        directory = Path("app/build/outputs/apk") / name
        apk, = directory.glob("*.apk")
        manifest = subprocess.check_output([aapt2(), "dump", "badging", apk], text=True)
        app_id = re.search(r"^package: name='([^']+)'", manifest, re.MULTILINE)[1]
        debuggable = "application-debuggable" in manifest.splitlines()
        if app_id != BASE_ID + (".mcp" if isolated else "") or debuggable != (name != "release"):
            raise SystemExit(f"Wrong package or debuggability in {apk.name}")
        # Check every DEX for type descriptors, including references to classes outside the APK.
        markers = [b"Lio/github/kezlab/inappmcp/", b"/McpApplication;", b"/GuestCheckpoints;",
                   b"/StudyNetwork;", b"study_fixture", b"study_status"]
        found = set()
        with zipfile.ZipFile(apk) as archive:
            dex = [entry for entry in archive.namelist() if re.fullmatch(r"classes\d*\.dex", entry)]
            if not dex:
                raise SystemExit(f"Missing DEX in {apk.name}")
            for entry in dex:
                data = archive.read(entry)
                found.update(marker for marker in markers if marker in data)
        if found != (set(markers) if isolated else set()):
            raise SystemExit(f"Unexpected MCP descriptors in {apk.name}: {found}")
        result[name] = {"applicationId": app_id, "debuggable": debuggable, "modules": modules,
                        "dexFiles": len(dex), "inAppMcp": bool(found)}
    return result


def variant_tests(ordinary):
    passed = set()
    for file in Path("app/build/test-results/testMcpUnitTest").glob("TEST-*.xml"):
        for test in ET.parse(file).iter("testcase"):
            if any(test.find(s) is not None for s in ("failure", "error", "skipped")):
                raise SystemExit(f"MCP test did not pass: {test.get('name')}")
            passed.add(test.get("name"))
    missing = (REQUIRED_TESTS | ordinary) - passed
    if missing:
        raise SystemExit(f"Missing MCP variant checks: {missing}")
    return {"androidJvm": len(passed), "additionalTests": sorted(passed - ordinary)}
