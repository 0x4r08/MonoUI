#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd -- "${SCRIPT_DIR}/../../../.." && pwd)"

TMP_DIR="$(mktemp -d "${TMPDIR:-/tmp}/monoui-full-gate.XXXXXX")"
cleanup() {
    rm -rf -- "$TMP_DIR"
}
trap cleanup EXIT

BASELINE_TESTS=120

CHECKS=(
    "Unit tests"
    "Lint release"
    "Release APK"
    "Release AAB"
    "APK budget gate"
    "Play safety audit"
    "Device script syntax"
)
RESULTS=(SKIP SKIP SKIP SKIP SKIP SKIP SKIP)
DETAILS=(
    "not run"
    "not run"
    "not run"
    "not run"
    "not run"
    "not run"
    "not run"
)

print_summary() {
    printf '\n%-22s %-6s %s\n' "Check" "Result" "Detail"
    printf '%-22s %-6s %s\n' "-----" "------" "------"
    local i
    for i in "${!CHECKS[@]}"; do
        printf '%-22s %-6s %s\n' "${CHECKS[$i]}" "${RESULTS[$i]}" "${DETAILS[$i]}"
    done
}

mark_pass() {
    local idx="$1"
    local detail="$2"
    RESULTS[$idx]="PASS"
    DETAILS[$idx]="$detail"
}

fail_gate() {
    local idx="$1"
    local detail="$2"
    local message="$3"
    RESULTS[$idx]="FAIL"
    DETAILS[$idx]="$detail"
    printf 'FAILED: %s — %s\n' "${CHECKS[$idx]}" "$message" >&2
    print_summary
    exit 1
}

java_major_version() {
    local home="$1"
    local java_bin="${home%/}/bin/java"
    if [[ ! -x "$java_bin" ]]; then
        return 1
    fi
    local raw major
    raw="$("$java_bin" -version 2>&1 | awk -F'"' '/version/ {print $2; exit}' || true)"
    if [[ -z "$raw" ]]; then
        return 1
    fi
    if [[ "$raw" == 1.* ]]; then
        major="${raw#1.}"
    else
        major="$raw"
    fi
    major="${major%%.*}"
    major="${major//[^0-9]/}"
    if [[ -z "$major" ]]; then
        return 1
    fi
    printf '%s\n' "$major"
}

detect_jdk17() {
    local candidate=""
    local major=""
    if [[ -n "${JAVA_HOME:-}" ]]; then
        major="$(java_major_version "$JAVA_HOME" 2>/dev/null || true)"
        if [[ -n "$major" && "$major" -ge 17 ]]; then
            export JAVA_HOME="${JAVA_HOME%/}"
            export PATH="${JAVA_HOME}/bin:${PATH}"
            return 0
        fi
    fi
    local candidates=(
        "${HOME:-}/.local/opt/jdk17"
        "/usr/lib/jvm/java-17-openjdk"
        "/usr/lib/jvm/java-17-openjdk-amd64"
        "/usr/lib/jvm/temurin-17-jdk-amd64"
    )
    for candidate in "${candidates[@]}"; do
        if [[ -n "$candidate" && -d "$candidate" ]]; then
            major="$(java_major_version "$candidate" 2>/dev/null || true)"
            if [[ -n "$major" && "$major" -ge 17 ]]; then
                export JAVA_HOME="${candidate%/}"
                export PATH="${JAVA_HOME}/bin:${PATH}"
                return 0
            fi
        fi
    done
    return 1
}

parse_xml_test_stats() {
    local dir="$1"
    python3 - "$dir" <<'PY'
import glob
import os
import sys
import xml.etree.ElementTree as ET

dir_path = sys.argv[1]
files = sorted(glob.glob(os.path.join(dir_path, "TEST-*.xml")))
if not files:
    print("no TEST-*.xml files in " + dir_path, file=sys.stderr)
    sys.exit(1)
totals = {"tests": 0, "skipped": 0, "failures": 0, "errors": 0}
for path in files:
    try:
        root = ET.parse(path).getroot()
    except Exception as exc:
        print("cannot parse %s: %s" % (path, exc), file=sys.stderr)
        sys.exit(2)
    tag = root.tag.rsplit("}", 1)[-1]
    if tag != "testsuite":
        print("unexpected root <%s> in %s" % (tag, path), file=sys.stderr)
        sys.exit(2)
    for key in totals:
        raw = root.attrib.get(key)
        if raw is None:
            print("%s missing %s attribute" % (path, key), file=sys.stderr)
            sys.exit(2)
        try:
            value = int(raw)
        except ValueError:
            print("%s has non-integer %s=%r" % (path, key, raw), file=sys.stderr)
            sys.exit(2)
        if value < 0:
            print("%s has negative %s=%r" % (path, key, raw), file=sys.stderr)
            sys.exit(2)
        totals[key] += value
print("%d %d %d %d" % (
    totals["tests"], totals["skipped"], totals["failures"], totals["errors"]
))
PY
}

evaluate_test_results() {
    local dir="$1"
    local stats=""
    local total skipped failures errors executed
    TEST_STATS_DETAIL=""
    TEST_STATS_ERROR=""
    if ! stats="$(parse_xml_test_stats "$dir")"; then
        TEST_STATS_DETAIL="missing or unparseable TEST-*.xml in ${dir}"
        TEST_STATS_ERROR="test result XML missing or unparseable"
        return 2
    fi
    read -r total skipped failures errors <<< "$stats"
    if [[ ! "$total" =~ ^[0-9]+$ || ! "$skipped" =~ ^[0-9]+$ ||
          ! "$failures" =~ ^[0-9]+$ || ! "$errors" =~ ^[0-9]+$ ]]; then
        TEST_STATS_DETAIL="unparseable TEST-*.xml stats: ${stats}"
        TEST_STATS_ERROR="test result XML stats unparseable"
        return 2
    fi
    executed=$(( total - skipped ))
    if (( executed < 0 )); then
        executed=0
    fi
    TEST_STATS_DETAIL="${executed}/${total} executed (${skipped} skipped, ${failures} failures, ${errors} errors; baseline ${BASELINE_TESTS})"
    if (( failures != 0 || errors != 0 )); then
        TEST_STATS_ERROR="unit tests must have 0 failures and 0 errors (got ${failures} failures, ${errors} errors)"
        return 1
    fi
    if (( skipped != 0 )); then
        TEST_STATS_ERROR="unit tests must have 0 skipped tests (got ${skipped} skipped of ${total})"
        return 1
    fi
    if (( executed < BASELINE_TESTS )); then
        TEST_STATS_ERROR="expected at least ${BASELINE_TESTS} executed tests, got ${executed}/${total}"
        return 1
    fi
    return 0
}

count_xml_matches() {
    local file="$1"
    local pattern="$2"
    { grep -oE "$pattern" "$file" || true; } | wc -l | tr -d '[:space:]'
}

if (( $# > 0 )); then
    if [[ "$1" == "--check-test-results" ]]; then
        if (( $# != 2 )); then
            printf 'ERROR: --check-test-results requires a directory\n' >&2
            exit 2
        fi
        if evaluate_test_results "$2"; then
            printf '%s\n' "$TEST_STATS_DETAIL"
            printf 'RESULT: PASS\n'
            exit 0
        else
            printf '%s\n' "${TEST_STATS_DETAIL:-missing or unparseable TEST-*.xml}" >&2
            printf 'ERROR: %s\n' "${TEST_STATS_ERROR:-test result XML missing or unparseable}" >&2
            printf 'RESULT: FAIL\n'
            exit 1
        fi
    fi
    printf 'ERROR: unknown option: %s\n' "$1" >&2
    exit 2
fi

if ! detect_jdk17; then
    printf 'ERROR: JDK 17+ not found. Point JAVA_HOME at JDK 17 or install one at %s/.local/opt/jdk17, /usr/lib/jvm/java-17-openjdk, /usr/lib/jvm/java-17-openjdk-amd64, or /usr/lib/jvm/temurin-17-jdk-amd64.\n' "${HOME:-}" >&2
    print_summary
    exit 1
fi

# 1. Unit tests
if ( cd "$ROOT_DIR" && ./gradlew testDebugUnitTest --console=plain ); then
    :
else
    fail_gate 0 "Gradle testDebugUnitTest failed" "testDebugUnitTest exited nonzero"
fi
results_dir="$ROOT_DIR/app/build/test-results/testDebugUnitTest"
if evaluate_test_results "$results_dir"; then
    mark_pass 0 "${TEST_STATS_DETAIL}"
    printf 'Unit tests passed: %s\n' "${TEST_STATS_DETAIL}"
else
    fail_gate 0 "${TEST_STATS_DETAIL:-missing or unparseable TEST-*.xml}" "${TEST_STATS_ERROR:-test result XML missing or unparseable}"
fi

# 2. Lint release
if ( cd "$ROOT_DIR" && ./gradlew lintRelease --console=plain ); then
    :
else
    fail_gate 1 "Gradle lintRelease failed" "lintRelease exited nonzero"
fi
lint_xml="$ROOT_DIR/app/build/reports/lint-results-release.xml"
lint_txt="$ROOT_DIR/app/build/reports/lint-results-release.txt"
lint_errors=0
lint_warnings=0
if [[ -f "$lint_xml" ]] && grep -q '<issues' "$lint_xml"; then
    lint_errors="$(count_xml_matches "$lint_xml" 'severity="(Error|Fatal)"')"
    lint_warnings="$(count_xml_matches "$lint_xml" 'severity="Warning"')"
elif [[ -f "$lint_txt" ]] && grep -q "No issues found." "$lint_txt"; then
    lint_errors=0
    lint_warnings=0
else
    fail_gate 1 "lint report missing or unparseable" "lintRelease did not produce a usable report"
fi
if (( lint_errors != 0 || lint_warnings != 0 )); then
    fail_gate 1 "${lint_errors} errors / ${lint_warnings} warnings" "lint must report 0 errors and 0 warnings"
fi
mark_pass 1 "${lint_errors} errors / ${lint_warnings} warnings"
printf 'Lint release passed: %s errors / %s warnings\n' "$lint_errors" "$lint_warnings"

# 3. Release APK
if ( cd "$ROOT_DIR" && ./gradlew assembleRelease --console=plain ); then
    :
else
    fail_gate 2 "Gradle assembleRelease failed" "assembleRelease exited nonzero"
fi
apk_path="$ROOT_DIR/app/build/outputs/apk/release/app-release.apk"
if [[ ! -f "$apk_path" ]]; then
    fail_gate 2 "missing release APK" "assembleRelease did not produce app-release.apk"
fi
apk_bytes="$(wc -c < "$apk_path" | tr -d '[:space:]')"
if [[ ! "$apk_bytes" =~ ^[0-9]+$ ]]; then
    fail_gate 2 "could not determine APK byte size" "wc -c returned a non-numeric size"
fi
if (( apk_bytes >= 320000 )); then
    fail_gate 2 "${apk_bytes} bytes at or above 320000" "release APK must stay strictly below 320000 bytes"
fi
mark_pass 2 "${apk_bytes} bytes"
printf 'Release APK: %s bytes\n' "$apk_bytes"

# 4. Release AAB
if ( cd "$ROOT_DIR" && ./gradlew bundleRelease --console=plain ); then
    :
else
    fail_gate 3 "Gradle bundleRelease failed" "bundleRelease exited nonzero"
fi
aab_path="$ROOT_DIR/app/build/outputs/bundle/release/app-release.aab"
if [[ ! -f "$aab_path" || ! -s "$aab_path" ]]; then
    fail_gate 3 "missing release AAB" "bundleRelease did not produce app-release.aab"
fi
if ! command -v unzip >/dev/null 2>&1; then
    fail_gate 3 "unzip unavailable" "unzip is required to verify release AAB structure"
fi
aab_entries="$TMP_DIR/aab_entries.txt"
if ! unzip -Z1 -- "$aab_path" >"$aab_entries" 2>"$TMP_DIR/aab_unzip_err"; then
    fail_gate 3 "unreadable release AAB" "unzip failed to list app-release.aab entries"
fi
for required_entry in "base/manifest/AndroidManifest.xml" "base/dex/classes.dex"; do
    if ! grep -qxF "$required_entry" "$aab_entries"; then
        fail_gate 3 "AAB missing ${required_entry}" "release AAB structure is incomplete"
    fi
done
aab_bytes="$(wc -c < "$aab_path" | tr -d '[:space:]')"
if [[ ! "$aab_bytes" =~ ^[0-9]+$ ]]; then
    fail_gate 3 "could not determine AAB byte size" "wc -c returned a non-numeric size"
fi
mark_pass 3 "${aab_bytes} bytes"
printf 'Release AAB: %s bytes\n' "$aab_bytes"

# 5. APK budget gate
budget_script="$ROOT_DIR/.agents/skills/monoui-zero-bloat-java/scripts/check_apk_budget.sh"
if [[ ! -x "$budget_script" ]]; then
    fail_gate 4 "missing or non-executable check_apk_budget.sh" "budget script not executable at .agents/skills/monoui-zero-bloat-java/scripts/check_apk_budget.sh"
fi
budget_log="$TMP_DIR/budget.log"
if ( cd "$ROOT_DIR" && "$budget_script" ) >"$budget_log" 2>&1; then
    :
else
    cat "$budget_log" >&2 || true
    fail_gate 4 "check_apk_budget.sh exited nonzero" "budget gate reported failure"
fi
budget_apk_bytes="$(awk -F= '$1 == "apk_bytes" {print $2; exit}' "$budget_log" | tr -d '[:space:]' || true)"
budget_forbidden="$(awk -F= '$1 == "forbidden_deps" {print $2; exit}' "$budget_log" | tr -d '[:space:]' || true)"
if ! grep -qE '^RESULT: PASS[[:space:]]*$' "$budget_log"; then
    cat "$budget_log" >&2 || true
    fail_gate 4 "RESULT: PASS not found" "check_apk_budget.sh did not print RESULT: PASS"
fi
if [[ -z "$budget_apk_bytes" || ! "$budget_apk_bytes" =~ ^[0-9]+$ ]]; then
    cat "$budget_log" >&2 || true
    fail_gate 4 "apk_bytes=N missing from budget output" "check_apk_budget.sh missing machine-readable apk_bytes line"
fi
if [[ -z "$budget_forbidden" || ! "$budget_forbidden" =~ ^[0-9]+$ ]]; then
    cat "$budget_log" >&2 || true
    fail_gate 4 "forbidden_deps=N missing from budget output" "check_apk_budget.sh missing machine-readable forbidden_deps line"
fi
if [[ "$budget_forbidden" != "0" ]]; then
    cat "$budget_log" >&2 || true
    fail_gate 4 "forbidden_deps=${budget_forbidden}" "forbidden runtime dependencies detected"
fi
if [[ "$budget_apk_bytes" != "$apk_bytes" ]]; then
    cat "$budget_log" >&2 || true
    fail_gate 4 "apk_bytes=${budget_apk_bytes} does not match wc -c ${apk_bytes}" "budget script APK byte count mismatch"
fi
mark_pass 4 "0 forbidden deps (apk_bytes=${budget_apk_bytes})"
printf 'APK budget passed: %s forbidden deps, apk_bytes=%s\n' "$budget_forbidden" "$budget_apk_bytes"

# 6. Play safety audit (static source/gradle/manifest + merged APK permissions)
audit_script="$ROOT_DIR/.agents/skills/play-store-zero-priv-security/scripts/audit_play_safety.sh"
if [[ ! -x "$audit_script" ]]; then
    fail_gate 5 "missing or non-executable audit_play_safety.sh" "audit script not executable at .agents/skills/play-store-zero-priv-security/scripts/audit_play_safety.sh"
fi
audit_log="$TMP_DIR/play_audit.log"
if ( cd "$ROOT_DIR" && "$audit_script" --apk "$apk_path" --aab "$aab_path" ) >"$audit_log" 2>&1; then
    :
else
    cat "$audit_log" >&2 || true
    fail_gate 5 "audit_play_safety.sh exited nonzero" "Play safety audit reported failure"
fi
if ! grep -qE '^RESULT: PASS[[:space:]]*$' "$audit_log"; then
    cat "$audit_log" >&2 || true
    fail_gate 5 "RESULT: PASS not found" "audit_play_safety.sh did not print RESULT: PASS"
fi
mark_pass 5 "RESULT: PASS"
printf 'Play safety audit passed: RESULT: PASS\n'

# 7. Device script syntax
verify_script="$ROOT_DIR/scripts/verify_device.sh"
if [[ ! -f "$verify_script" ]]; then
    fail_gate 6 "missing scripts/verify_device.sh" "device verification script missing"
fi
syntax_log="$TMP_DIR/bashn.log"
if bash -n "$verify_script" 2>"$syntax_log"; then
    :
else
    cat "$syntax_log" >&2 || true
    fail_gate 6 "bash -n failed for scripts/verify_device.sh" "device script syntax error"
fi
mark_pass 6 "bash -n passed for scripts/verify_device.sh"
printf 'Device script syntax passed: scripts/verify_device.sh\n'

print_summary
exit 0
