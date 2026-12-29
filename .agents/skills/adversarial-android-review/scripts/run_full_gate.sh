#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd -- "${SCRIPT_DIR}/../../../.." && pwd)"

TMP_DIR="$(mktemp -d "${TMPDIR:-/tmp}/monoui-full-gate.XXXXXX")"
cleanup() {
    rm -rf -- "$TMP_DIR"
}
trap cleanup EXIT

BASELINE_TESTS=44

CHECKS=(
    "Unit tests"
    "Lint release"
    "Release APK"
    "APK budget gate"
    "Shizuku IPC audit"
    "Device script syntax"
)
RESULTS=(SKIP SKIP SKIP SKIP SKIP SKIP)
DETAILS=(
    "not run"
    "not run"
    "not run"
    "not run"
    "not run"
    "not run"
)

print_summary() {
    printf '\n%-20s %-6s %s\n' "Check" "Result" "Detail"
    printf '%-20s %-6s %s\n' "-----" "------" "------"
    local i
    for i in "${!CHECKS[@]}"; do
        printf '%-20s %-6s %s\n' "${CHECKS[$i]}" "${RESULTS[$i]}" "${DETAILS[$i]}"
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

count_xml_tests() {
    local dir="$1"
    local files=()
    shopt -s nullglob
    files=( "$dir"/TEST-*.xml )
    shopt -u nullglob
    if (( ${#files[@]} == 0 )); then
        return 1
    fi
    local total=0
    local f n
    for f in "${files[@]}"; do
        n="$( { grep -m1 -oE 'tests="[0-9]+"' "$f" || true; } | head -n1 | tr -cd '0-9' )"
        if [[ -z "$n" ]]; then
            return 2
        fi
        total=$(( total + n ))
    done
    printf '%s\n' "$total"
}

count_xml_matches() {
    local file="$1"
    local pattern="$2"
    { grep -oE "$pattern" "$file" || true; } | wc -l | tr -d '[:space:]'
}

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
test_count=""
if ! test_count="$(count_xml_tests "$results_dir")"; then
    fail_gate 0 "TEST-*.xml missing or unparseable in test-results/testDebugUnitTest" "test result XML missing or unparseable"
fi
if (( test_count < BASELINE_TESTS )); then
    fail_gate 0 "${test_count} tests (below ${BASELINE_TESTS} baseline)" "expected at least ${BASELINE_TESTS} tests, got ${test_count}"
fi
mark_pass 0 "${test_count} tests passing (baseline ${BASELINE_TESTS})"
printf 'Unit tests passed: %s tests\n' "$test_count"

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
mark_pass 2 "${apk_bytes} bytes"
printf 'Release APK: %s bytes\n' "$apk_bytes"

# 4. APK budget gate
budget_script="$ROOT_DIR/.agents/skills/monoui-zero-bloat-java/scripts/check_apk_budget.sh"
if [[ ! -x "$budget_script" ]]; then
    fail_gate 3 "missing or non-executable check_apk_budget.sh" "budget script not executable at .agents/skills/monoui-zero-bloat-java/scripts/check_apk_budget.sh"
fi
budget_log="$TMP_DIR/budget.log"
if ( cd "$ROOT_DIR" && "$budget_script" ) >"$budget_log" 2>&1; then
    :
else
    cat "$budget_log" >&2 || true
    fail_gate 3 "check_apk_budget.sh exited nonzero" "budget gate reported failure"
fi
budget_apk_bytes="$(awk -F= '$1 == "apk_bytes" {print $2; exit}' "$budget_log" | tr -d '[:space:]' || true)"
budget_forbidden="$(awk -F= '$1 == "forbidden_deps" {print $2; exit}' "$budget_log" | tr -d '[:space:]' || true)"
if ! grep -qE '^RESULT: PASS[[:space:]]*$' "$budget_log"; then
    cat "$budget_log" >&2 || true
    fail_gate 3 "RESULT: PASS not found" "check_apk_budget.sh did not print RESULT: PASS"
fi
if [[ -z "$budget_apk_bytes" || ! "$budget_apk_bytes" =~ ^[0-9]+$ ]]; then
    cat "$budget_log" >&2 || true
    fail_gate 3 "apk_bytes=N missing from budget output" "check_apk_budget.sh missing machine-readable apk_bytes line"
fi
if [[ -z "$budget_forbidden" || ! "$budget_forbidden" =~ ^[0-9]+$ ]]; then
    cat "$budget_log" >&2 || true
    fail_gate 3 "forbidden_deps=N missing from budget output" "check_apk_budget.sh missing machine-readable forbidden_deps line"
fi
if [[ "$budget_forbidden" != "0" ]]; then
    cat "$budget_log" >&2 || true
    fail_gate 3 "forbidden_deps=${budget_forbidden}" "forbidden runtime dependencies detected"
fi
if [[ "$budget_apk_bytes" != "$apk_bytes" ]]; then
    cat "$budget_log" >&2 || true
    fail_gate 3 "apk_bytes=${budget_apk_bytes} does not match wc -c ${apk_bytes}" "budget script APK byte count mismatch"
fi
mark_pass 3 "0 forbidden deps (apk_bytes=${budget_apk_bytes})"
printf 'APK budget passed: %s forbidden deps, apk_bytes=%s\n' "$budget_forbidden" "$budget_apk_bytes"

# 5. Shizuku IPC audit
audit_script="$ROOT_DIR/.agents/skills/shizuku-ipc-hardening/scripts/audit_shizuku_ipc.sh"
if [[ ! -x "$audit_script" ]]; then
    fail_gate 4 "missing or non-executable audit_shizuku_ipc.sh" "audit script not executable at .agents/skills/shizuku-ipc-hardening/scripts/audit_shizuku_ipc.sh"
fi
audit_log="$TMP_DIR/audit.log"
if ( cd "$ROOT_DIR" && "$audit_script" ) >"$audit_log" 2>&1; then
    :
else
    cat "$audit_log" >&2 || true
    fail_gate 4 "audit_shizuku_ipc.sh exited nonzero" "IPC audit reported failure"
fi
if ! grep -qE '^RESULT: PASS[[:space:]]*$' "$audit_log"; then
    cat "$audit_log" >&2 || true
    fail_gate 4 "RESULT: PASS not found" "audit_shizuku_ipc.sh did not print RESULT: PASS"
fi
mark_pass 4 "RESULT: PASS"
printf 'Shizuku IPC audit passed: RESULT: PASS\n'

# 6. Device script syntax
verify_script="$ROOT_DIR/scripts/verify_device.sh"
if [[ ! -f "$verify_script" ]]; then
    fail_gate 5 "missing scripts/verify_device.sh" "device verification script missing"
fi
syntax_log="$TMP_DIR/bashn.log"
if bash -n "$verify_script" 2>"$syntax_log"; then
    :
else
    cat "$syntax_log" >&2 || true
    fail_gate 5 "bash -n failed for scripts/verify_device.sh" "device script syntax error"
fi
mark_pass 5 "bash -n passed for scripts/verify_device.sh"
printf 'Device script syntax passed: scripts/verify_device.sh\n'

print_summary
exit 0
