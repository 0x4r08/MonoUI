#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd -- "${SCRIPT_DIR}/../../../.." && pwd)"

APK=""
ROOT_OVERRIDE=""
MAX_BYTES=320000
FORBIDDEN_DEP_REGEX='androidx\.appcompat|androidx\.activity|androidx\.exifinterface|com\.google\.android\.material|kotlin-stdlib|com\.github\.bumptech\.glide|io\.coil-kt|coil-kt|coil3|com\.google\.code\.gson|(^|[^[:alnum:]_.-])(glide|coil|gson)([^[:alnum:]_.-]|$)|shizuku|rikka'
GRADLE_DEP_REGEX='(^|[^A-Za-z0-9_])(implementation|api|compileOnly|runtimeOnly)([[:space:]]*\(|[[:space:]]+["'"'"'])'
RUNTIME_DEP_LINE_REGEX='^[[:space:]]*([|+\\]-+[[:space:]]+[^[:space:]]+|---[[:space:]]+[^[:space:]]+|[A-Za-z0-9_.-]+:[A-Za-z0-9_.-]+:[^[:space:]]+)'

usage() {
    cat <<'USAGE'
Usage: check_apk_budget.sh [--apk PATH] [--max-bytes N] [--root DIR]

Checks the MonoUI v2.0.0 release APK byte budget (default 320000 bytes, strictly
less; v2.0.0 target 180000-260000 bytes), zero bundled raster/Kotlin/layout
entries, forbidden res/layout directories or symlinks, and zero Gradle runtime
dependencies. Exit 0 only when every check passes.
USAGE
}

while (( $# > 0 )); do
    case "$1" in
        --apk)
            if (( $# < 2 )); then
                printf 'ERROR: --apk requires a path\n' >&2
                exit 2
            fi
            APK="$2"
            shift 2
            ;;
        --apk=*)
            APK="${1#--apk=}"
            shift
            ;;
        --root)
            if (( $# < 2 )); then
                printf 'ERROR: --root requires a directory path\n' >&2
                exit 2
            fi
            ROOT_OVERRIDE="$2"
            shift 2
            ;;
        --root=*)
            ROOT_OVERRIDE="${1#--root=}"
            shift
            ;;
        --max-bytes)
            if (( $# < 2 )); then
                printf 'ERROR: --max-bytes requires a positive integer\n' >&2
                exit 2
            fi
            MAX_BYTES="$2"
            shift 2
            ;;
        --max-bytes=*)
            MAX_BYTES="${1#--max-bytes=}"
            shift
            ;;
        -h|--help)
            usage
            exit 0
            ;;
        *)
            printf 'ERROR: unknown option: %s\n' "$1" >&2
            usage >&2
            exit 2
            ;;
    esac
done

if ! [[ "$MAX_BYTES" =~ ^[0-9]+$ ]] || (( MAX_BYTES <= 0 )); then
    printf 'ERROR: --max-bytes must be a positive integer, got: %s\n' "$MAX_BYTES" >&2
    exit 2
fi

if [[ -n "$ROOT_OVERRIDE" ]]; then
    case "$ROOT_OVERRIDE" in
        /*) ;;
        *) ROOT_OVERRIDE="${PWD}/${ROOT_OVERRIDE}" ;;
    esac
    if [[ ! -d "$ROOT_OVERRIDE" ]]; then
        printf 'ERROR: --root directory not found: %s\n' "$ROOT_OVERRIDE" >&2
        exit 2
    fi
    ROOT_DIR="$ROOT_OVERRIDE"
fi

if [[ -z "$APK" ]]; then
    APK="${ROOT_DIR}/app/build/outputs/apk/release/app-release.apk"
fi
case "$APK" in
    /*) ;;
    *) APK="${PWD}/${APK}" ;;
esac

TMP_DIR="$(mktemp -d "${TMPDIR:-/tmp}/monoui-apk-budget.XXXXXX")"
cleanup() {
    rm -rf -- "$TMP_DIR"
}
trap cleanup EXIT

APK_BYTES=0
FORBIDDEN_DEPS=0
FAILURES=0

record_failure() {
    FAILURES=$((FAILURES + 1))
    printf 'FAIL: %s\n' "$*" >&2
}

print_summary_and_exit() {
    local result="$1"
    printf 'apk_bytes=%s\n' "$APK_BYTES"
    printf 'forbidden_deps=%s\n' "$FORBIDDEN_DEPS"
    printf 'RESULT: %s\n' "$result"
    if [[ "$result" == "PASS" ]]; then
        exit 0
    fi
    exit 1
}

detect_java_major() {
    local java_bin="$1"
    local version_line=""
    if [[ ! -x "$java_bin" ]]; then
        printf '0\n'
        return 0
    fi
    version_line="$("$java_bin" -version 2>&1 | grep -m1 -E 'version[[:space:]]+"' || true)"
    local re_legacy='version[[:space:]]+"1\.([0-9]+)'
    local re_modern='version[[:space:]]+"([0-9]+)'
    if [[ "$version_line" =~ $re_legacy ]]; then
        printf '%s\n' "${BASH_REMATCH[1]}"
    elif [[ "$version_line" =~ $re_modern ]]; then
        printf '%s\n' "${BASH_REMATCH[1]}"
    else
        printf '0\n'
    fi
}

find_jdk17() {
    local candidate=""
    local major=""
    if [[ -n "${JAVA_HOME:-}" && -x "${JAVA_HOME}/bin/java" ]]; then
        major="$(detect_java_major "${JAVA_HOME}/bin/java")"
        if (( major >= 17 )); then
            printf '%s\n' "$JAVA_HOME"
            return 0
        fi
    fi
    local candidates=()
    if [[ -n "${HOME:-}" ]]; then
        candidates+=("${HOME}/.local/opt/jdk17")
    fi
    candidates+=(
        "/usr/lib/jvm/java-17-openjdk"
        "/usr/lib/jvm/java-17-openjdk-amd64"
        "/usr/lib/jvm/temurin-17-jdk-amd64"
    )
    for candidate in "${candidates[@]}"; do
        if [[ -x "${candidate}/bin/java" ]]; then
            major="$(detect_java_major "${candidate}/bin/java")"
            if (( major >= 17 )); then
                printf '%s\n' "$candidate"
                return 0
            fi
        fi
    done
    return 1
}

if [[ ! -f "$APK" ]]; then
    record_failure "APK not found: $APK"
    print_summary_and_exit FAIL
fi

APK_BYTES="$(wc -c < "$APK" | tr -d '[:space:]')"
printf 'APK: %s (%s bytes, max %s)\n' "$APK" "$APK_BYTES" "$MAX_BYTES"
if (( APK_BYTES >= MAX_BYTES )); then
    record_failure "APK size ${APK_BYTES} bytes is at or above max-bytes ${MAX_BYTES}"
fi

if ! command -v unzip >/dev/null 2>&1; then
    record_failure "unzip is required to inspect APK entries"
else
    if ! unzip -Z1 -- "$APK" > "${TMP_DIR}/apk_entries" 2> "${TMP_DIR}/unzip_err"; then
        record_failure "unzip failed to list APK entries: $(tr '\n' ' ' < "${TMP_DIR}/unzip_err")"
    else
        bad_entries="$(
            grep -Ei '(^|/)res/layout[^/]*/|(^|/)kotlin/|\.kotlin_module$|\.(png|jpe?g|webp)$' \
                "${TMP_DIR}/apk_entries" || true
        )"
        if [[ -n "$bad_entries" ]]; then
            record_failure "APK contains forbidden bundled raster, Kotlin, or res/layout entries:"
            while IFS= read -r entry; do
                [[ -n "$entry" ]] && printf '  %s\n' "$entry" >&2
            done <<< "$bad_entries"
        fi
    fi
fi

layout_found=0
while IFS= read -r -d '' layout_path; do
    layout_found=1
    if [[ -L "$layout_path" ]]; then
        printf 'FAIL: forbidden res/layout symlink: %s\n' "$layout_path" >&2
    else
        printf 'FAIL: forbidden res/layout directory: %s\n' "$layout_path" >&2
    fi
done < <(
    find "$ROOT_DIR" \
        \( -type d \( -name .git -o -name build -o -name .gradle -o -name .idea \) -prune \) -o \
        \( \( -type d -o -type l \) -path '*/res/layout*' -print0 \)
)
if (( layout_found )); then
    record_failure "A res/layout directory or symlink exists in the repository (outside .git and build outputs)"
fi

GRADLE_STATIC_BAD=0
FORBIDDEN_DEPS=0
gradle_file="${ROOT_DIR}/app/build.gradle.kts"
if [[ -f "$gradle_file" ]]; then
    if ! command -v sed >/dev/null 2>&1; then
        record_failure "sed is required to audit app/build.gradle.kts dependencies"
    else
        gradle_bad="$(
            sed -E 's://.*$::' "$gradle_file" \
                | grep -En -- "$GRADLE_DEP_REGEX" || true
        )"
        if [[ -n "$gradle_bad" ]]; then
            GRADLE_STATIC_BAD="$(printf '%s\n' "$gradle_bad" | wc -l | tr -d '[:space:]')"
            FORBIDDEN_DEPS="$GRADLE_STATIC_BAD"
            record_failure "Forbidden runtime dependency declaration in app/build.gradle.kts:"
            printf '%s\n' "$gradle_bad" >&2
        fi
    fi
fi

JDK_HOME="$(find_jdk17 || true)"
if [[ -z "$JDK_HOME" ]]; then
    record_failure "JDK 17+ not found. Set JAVA_HOME to a JDK 17+ installation or install one at \$HOME/.local/opt/jdk17 or /usr/lib/jvm/java-17-openjdk."
else
    export JAVA_HOME="$JDK_HOME"
    export PATH="${JAVA_HOME}/bin:${PATH}"
    deps_file="${TMP_DIR}/dependencies.txt"
    set +e
    (
        cd -- "$ROOT_DIR" &&
        ./gradlew --console=plain :app:dependencies --configuration releaseRuntimeClasspath
    ) > "$deps_file" 2>&1
    gradle_status=$?
    set -e
    if (( gradle_status != 0 )); then
        record_failure "Gradle dependency query failed (exit ${gradle_status})"
        tail -n 20 "$deps_file" >&2 || true
    else
        deps_bad_count="$(grep -Ec -- "$FORBIDDEN_DEP_REGEX" "$deps_file" || true)"
        deps_tree_count="$(grep -Ec -- "$RUNTIME_DEP_LINE_REGEX" "$deps_file" || true)"
        FORBIDDEN_DEPS=$((deps_bad_count + deps_tree_count + GRADLE_STATIC_BAD))
        if (( FORBIDDEN_DEPS > 0 )); then
            record_failure "Unexpected runtime dependency artifacts in releaseRuntimeClasspath (zero runtime dependencies required):"
            grep -En -- "$FORBIDDEN_DEP_REGEX" "$deps_file" >&2 || true
            grep -En -- "$RUNTIME_DEP_LINE_REGEX" "$deps_file" >&2 || true
            if [[ -n "${gradle_bad:-}" ]]; then
                printf '%s\n' "$gradle_bad" >&2
            fi
        fi
        if (( deps_tree_count == 0 )) && ! grep -q 'No dependencies' "$deps_file"; then
            FORBIDDEN_DEPS=$((FORBIDDEN_DEPS + 1))
            record_failure "releaseRuntimeClasspath output did not report 'No dependencies' and listed no parseable dependency tree (fail closed)"
        fi
    fi
fi

if (( FAILURES == 0 )); then
    print_summary_and_exit PASS
fi
print_summary_and_exit FAIL
