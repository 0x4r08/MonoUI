#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd -- "${SCRIPT_DIR}/../../../.." && pwd)"

ROOT_OVERRIDE=""
SRC_OVERRIDE=""
MANIFEST_OVERRIDE=""
GRADLE_OVERRIDE=""
PROGUARD_OVERRIDE=""
PERMISSIONS_FILE=""
APK_PATH=""
AAB_PATH=""

usage() {
    cat <<'USAGE'
Usage: audit_play_safety.sh [options]

Fail-closed Play Store zero-privilege audit for MonoUI v2.0.0.

Options:
  --root DIR             Repository root for default path resolution
  --src DIR              Source tree to scan (default: ROOT/app/src/main)
  --manifest PATH        Manifest XML to audit (default: SRC/AndroidManifest.xml)
  --gradle PATH          Gradle Kotlin DSL file (default: ROOT/app/build.gradle.kts)
  --proguard PATH        ProGuard rules file (default: ROOT/app/proguard-rules.pro)
  --permissions-file F   Audit permission names from an aapt2/dumpsys text file
  --apk PATH             Audit merged permissions with aapt2 dump permissions
  --aab PATH             Verify an AAB exists and is structurally a release bundle
  -h, --help             Show this help

Checks manifest permissions, allowBackup, forbidden source patterns (Shizuku,
shell execution, CONTEXT_INCLUDE_CODE, notification listener/exact-alarm/
location/foreground-service permissions, unhardened SAX/DOM XML parsing), zero
runtime Gradle dependencies, and proguard rules. Prints violations with
file:line and ends with RESULT: PASS or RESULT: FAIL.
USAGE
}

while (( $# > 0 )); do
    case "$1" in
        --root|--src|--manifest|--gradle|--proguard|--permissions-file|--apk|--aab)
            if (( $# < 2 )); then
                printf 'ERROR: %s requires a value\n' "$1" >&2
                exit 2
            fi
            case "$1" in
                --root) ROOT_OVERRIDE="$2" ;;
                --src) SRC_OVERRIDE="$2" ;;
                --manifest) MANIFEST_OVERRIDE="$2" ;;
                --gradle) GRADLE_OVERRIDE="$2" ;;
                --proguard) PROGUARD_OVERRIDE="$2" ;;
                --permissions-file) PERMISSIONS_FILE="$2" ;;
                --apk) APK_PATH="$2" ;;
                --aab) AAB_PATH="$2" ;;
            esac
            shift 2
            ;;
        --root=*|--src=*|--manifest=*|--gradle=*|--proguard=*|--permissions-file=*|--apk=*|--aab=*)
            key="${1%%=*}"
            value="${1#*=}"
            case "$key" in
                --root) ROOT_OVERRIDE="$value" ;;
                --src) SRC_OVERRIDE="$value" ;;
                --manifest) MANIFEST_OVERRIDE="$value" ;;
                --gradle) GRADLE_OVERRIDE="$value" ;;
                --proguard) PROGUARD_OVERRIDE="$value" ;;
                --permissions-file) PERMISSIONS_FILE="$value" ;;
                --apk) APK_PATH="$value" ;;
                --aab) AAB_PATH="$value" ;;
            esac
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

make_abs() {
    local value="$1"
    if [[ -z "$value" ]]; then
        printf ''
    elif [[ "$value" == /* ]]; then
        printf '%s\n' "$value"
    else
        printf '%s/%s\n' "$PWD" "$value"
    fi
}

SRC_PATH="$(make_abs "${SRC_OVERRIDE:-${ROOT_DIR}/app/src/main}")"
MANIFEST_PATH="$(make_abs "${MANIFEST_OVERRIDE:-${ROOT_DIR}/app/src/main/AndroidManifest.xml}")"
GRADLE_PATH="$(make_abs "${GRADLE_OVERRIDE:-${ROOT_DIR}/app/build.gradle.kts}")"
PROGUARD_PATH="$(make_abs "${PROGUARD_OVERRIDE:-${ROOT_DIR}/app/proguard-rules.pro}")"
PERMISSIONS_FILE="$(make_abs "$PERMISSIONS_FILE")"
APK_PATH="$(make_abs "$APK_PATH")"
AAB_PATH="$(make_abs "$AAB_PATH")"

TMP_DIR="$(mktemp -d "${TMPDIR:-/tmp}/monoui-play-audit.XXXXXX")"
cleanup() {
    rm -rf -- "$TMP_DIR"
}
trap cleanup EXIT

FAILURES=0

record_failure() {
    FAILURES=$((FAILURES + 1))
    printf 'VIOLATION: %s\n' "$*"
}

if ! command -v python3 >/dev/null 2>&1; then
    printf 'VIOLATION: python3 is required for the fail-closed static audit\n'
    printf 'RESULT: FAIL\n'
    exit 1
fi

static_out="${TMP_DIR}/static.out"
static_err="${TMP_DIR}/static.err"
set +e
python3 -B - "$SRC_PATH" "$MANIFEST_PATH" "$GRADLE_PATH" "$PROGUARD_PATH" "$PERMISSIONS_FILE" >"$static_out" 2>"$static_err" <<'PY'
import os
import re
import sys
import xml.etree.ElementTree as ET

src_path, manifest_path, gradle_path, proguard_path, permissions_file = sys.argv[1:6]
ALLOWED_PERMISSION = "android.permission.SET_WALLPAPER"
ANDROID_NS = "{http://schemas.android.com/apk/res/android}"

violations = []


def violation(message):
    violations.append(message)


def local_tag(tag):
    return tag.rsplit("}", 1)[-1] if isinstance(tag, str) else ""


def line_for(content, index):
    return content.count("\n", 0, index) + 1


def parse_permission_names(text):
    names = set()
    for match in re.finditer(
            r"(?im)^\s*uses-permission(?:-[A-Za-z0-9_-]+)*\s*:\s*name\s*=\s*"
            r"(['\"])([^'\"]+)\1", text):
        names.add(match.group(2).strip())
    for match in re.finditer(
            r"(?m)^\s*([A-Za-z0-9_][A-Za-z0-9_.]*\.[A-Za-z0-9_.]+)\s*:\s*"
            r"(?:granted|requested|restricted)\s*=\s*(?:true|false)\b.*$", text):
        names.add(match.group(1).strip())
    in_block = False
    block_indent = 0
    for raw_line in text.splitlines():
        stripped = raw_line.strip()
        if not stripped:
            # Real dumpsys output can contain blank lines inside permission blocks.
            continue
        indent = len(raw_line) - len(raw_line.lstrip())
        if stripped.lower().endswith("permissions:"):
            in_block = True
            block_indent = indent
            continue
        if not in_block:
            continue
        if indent <= block_indent:
            in_block = False
            continue
        match = re.match(
            r"^([A-Za-z0-9_][A-Za-z0-9_.]*\.[A-Za-z0-9_.]+)(?:\s*:.*)?$",
            stripped,
        )
        if match:
            names.add(match.group(1).strip())
    return sorted(name for name in names if name)


# ---------------------------------------------------------------------------
# Source audit: zero Shizuku family, privileged/shell patterns in any file.
# ---------------------------------------------------------------------------
if not os.path.isdir(src_path):
    violation("source directory not found: %s" % src_path)
else:
    files = []
    java_count = 0
    for dirpath, dirnames, filenames in os.walk(src_path, followlinks=False):
        dirnames[:] = sorted(d for d in dirnames if d != ".git")
        for filename in sorted(filenames):
            full = os.path.join(dirpath, filename)
            if os.path.islink(full) and not os.path.exists(full):
                violation("%s:1: broken symlink in source tree" % full)
                continue
            if os.path.isfile(full):
                files.append(full)
                if filename.endswith(".java"):
                    java_count += 1
                if filename.endswith(".aidl"):
                    violation("%s:1: forbidden AIDL interface in zero-privilege source tree" % full)
    if java_count == 0:
        violation("no .java files found under %s" % src_path)

    forbidden_patterns = [
        ("shizuku reference", re.compile(r"shizuku", re.IGNORECASE)),
        ("IPrivilegeService reference", re.compile(r"iprivilegeservice", re.IGNORECASE)),
        ("WRITE_SECURE_SETTINGS reference",
         re.compile(r"write[_\s-]*secure[_\s-]*settings", re.IGNORECASE)),
        ("ShizukuGrant reference", re.compile(r"shizukugrant", re.IGNORECASE)),
        ("pm grant shell command", re.compile(r"\bpm\s+grant\b", re.IGNORECASE)),
        ("content update shell command", re.compile(r"\bcontent\s+update\b", re.IGNORECASE)),
        ("ProcessBuilder shell execution", re.compile(r"\bprocessbuilder\b", re.IGNORECASE)),
        ("sh -c shell execution", re.compile(r"(?<![A-Za-z0-9_])sh\s+-c(?![A-Za-z0-9_])",
                                          re.IGNORECASE)),
        ("/system/bin/sh shell path", re.compile(r"/system/bin/sh\b", re.IGNORECASE)),
        ('literal "sh" shell token', re.compile(r"""["']sh["']""", re.IGNORECASE)),
        ('literal "-c" shell token', re.compile(r"""["']-c["']""", re.IGNORECASE)),
        ("Runtime.getRuntime().exec shell execution",
         re.compile(r"runtime\s*\.\s*getruntime\s*\(\s*\)\s*\.\s*exec\s*\(", re.IGNORECASE)),
        ("Runtime.exec shell execution",
         re.compile(r"runtime\s*\.\s*exec\s*\(", re.IGNORECASE)),
        ("CONTEXT_INCLUDE_CODE flag reference",
         re.compile(r"context_include_code", re.IGNORECASE)),
        ("BIND_NOTIFICATION_LISTENER_SERVICE reference",
         re.compile(r"bind_notification_listener_service", re.IGNORECASE)),
        ("SCHEDULE_EXACT_ALARM reference",
         re.compile(r"schedule_exact_alarm", re.IGNORECASE)),
        ("ACCESS_COARSE_LOCATION reference",
         re.compile(r"access_coarse_location", re.IGNORECASE)),
        ("ACCESS_FINE_LOCATION reference",
         re.compile(r"access_fine_location", re.IGNORECASE)),
        ("FOREGROUND_SERVICE reference",
         re.compile(r"foreground[_\s-]*service", re.IGNORECASE)),
    ]
    for path in files:
        try:
            with open(path, "r", encoding="utf-8", errors="replace") as handle:
                content = handle.read()
        except OSError as exc:
            violation("%s:1: could not read source file (%s)" % (path, exc))
            continue
        content_lines = content
        for label, pattern in forbidden_patterns:
            seen_lines = set()
            for match in pattern.finditer(content_lines):
                lineno = line_for(content_lines, match.start())
                key = (lineno, label)
                if key in seen_lines:
                    continue
                seen_lines.add(key)
                snippet = content_lines.splitlines()[lineno - 1].strip()
                if len(snippet) > 120:
                    snippet = snippet[:117] + "..."
                violation("%s:%d: forbidden source pattern (%s): %s" % (
                    path, lineno, label, snippet))
        if path.endswith(".java"):
            xml_hardening_checks = (
                (
                    "SAXParserFactory.newInstance",
                    re.compile(r"saxparserfactory\s*\.\s*newinstance\s*\(",
                               re.IGNORECASE),
                ),
                (
                    "DocumentBuilderFactory.newInstance",
                    re.compile(r"documentbuilderfactory\s*\.\s*newinstance\s*\(",
                               re.IGNORECASE),
                ),
            )
            for factory_label, factory_pattern in xml_hardening_checks:
                factory_match = factory_pattern.search(content_lines)
                if not factory_match:
                    continue
                if ("disallow-doctype-decl" not in content_lines
                        or "FEATURE_SECURE_PROCESSING" not in content_lines):
                    lineno = line_for(content_lines, factory_match.start())
                    violation(
                        "%s:%d: unhardened XML parsing (%s requires both "
                        "disallow-doctype-decl and FEATURE_SECURE_PROCESSING)" % (
                            path, lineno, factory_label))

# ---------------------------------------------------------------------------
# Manifest audit: exact android namespace, only SET_WALLPAPER, allowBackup.
# ---------------------------------------------------------------------------
if not os.path.isfile(manifest_path):
    violation("manifest not found: %s" % manifest_path)
else:
    try:
        tree = ET.parse(manifest_path)
        root = tree.getroot()
    except Exception as exc:
        violation("%s:1: XML parse error: %s" % (manifest_path, exc))
        root = None
    if root is not None:
        if local_tag(root.tag) != "manifest":
            violation("%s:1: manifest root element must be <manifest>, got <%s>" % (
                manifest_path, local_tag(root.tag)))
        allowed_seen = False
        for element in root.iter():
            if local_tag(element.tag) not in (
                    "uses-permission", "uses-permission-sdk-23", "uses-permission-sdk-m"):
                continue
            name = element.get(ANDROID_NS + "name")
            if name is None or not name.strip():
                violation("%s:1: uses-permission missing android:name" % manifest_path)
                continue
            name = name.strip()
            if name != ALLOWED_PERMISSION:
                violation("%s: FORBIDDEN MANIFEST: forbidden permission %s" % (
                    manifest_path, name))
            else:
                allowed_seen = True
        if not allowed_seen:
            violation("%s:1: FORBIDDEN MANIFEST: missing required %s" % (
                manifest_path, ALLOWED_PERMISSION))
        applications = [e for e in root.iter() if local_tag(e.tag) == "application"]
        if not applications:
            violation('%s:1: FORBIDDEN MANIFEST: application must set android:allowBackup="false"'
                      % manifest_path)
        else:
            backup_values = [app.get(ANDROID_NS + "allowBackup") for app in applications]
            if any(value != "false" for value in backup_values):
                violation('%s:1: FORBIDDEN MANIFEST: application must set '
                          'android:allowBackup="false" exactly under the android namespace'
                          % manifest_path)

# ---------------------------------------------------------------------------
# Permissions text audit (aapt2 or dumpsys permission lines).
# ---------------------------------------------------------------------------
if permissions_file:
    if not os.path.isfile(permissions_file):
        violation("permissions file not found: %s" % permissions_file)
    else:
        try:
            with open(permissions_file, "r", encoding="utf-8", errors="replace") as handle:
                permission_text = handle.read()
        except OSError as exc:
            violation("%s:1: could not read permissions file (%s)" % (
                permissions_file, exc))
        else:
            names = parse_permission_names(permission_text)
            if not names:
                violation("%s:1: no permission entries found (fail closed)" % (
                    permissions_file))
            else:
                for name in names:
                    if name != ALLOWED_PERMISSION:
                        violation("%s:1: FORBIDDEN PERMISSIONS: forbidden permission %s" % (
                            permissions_file, name))
                if ALLOWED_PERMISSION not in names:
                    violation("%s:1: FORBIDDEN PERMISSIONS: missing required %s" % (
                        permissions_file, ALLOWED_PERMISSION))

# ---------------------------------------------------------------------------
# Gradle audit: zero runtime dependencies, only allowed test deps, aidl off.
# ---------------------------------------------------------------------------
if not os.path.isfile(gradle_path):
    violation("Gradle file not found: %s" % gradle_path)
else:
    try:
        with open(gradle_path, "r", encoding="utf-8", errors="replace") as handle:
            gradle_raw = handle.read()
    except OSError as exc:
        violation("%s:1: could not read Gradle file (%s)" % (gradle_path, exc))
        gradle_raw = ""
    if gradle_raw:
        gradle_no_block = re.sub(
            r"/\*.*?\*/",
            lambda match: "\n" * match.group(0).count("\n"),
            gradle_raw,
            flags=re.DOTALL,
        )
        gradle_lines = []
        for raw_line in gradle_no_block.splitlines():
            gradle_lines.append(re.sub(r"//.*$", "", raw_line))
        gradle_clean = "\n".join(gradle_lines)

        if re.search(r"\baidl\s*=\s*true\b", gradle_clean):
            violation("%s:1: aidl must be false or absent in v2.0.0" % gradle_path)
        elif re.search(r"\baidl\b", gradle_clean) and not re.search(
                r"\baidl\s*=\s*false\b", gradle_clean):
            violation("%s:1: aidl must be explicitly false or absent" % gradle_path)

        forbidden_configs = (
            "implementation", "api", "compileOnly", "runtimeOnly",
            "androidTestImplementation", "debugImplementation",
            "releaseImplementation", "testRuntimeOnly", "annotationProcessor",
            "kapt", "ksp", "classpath",
        )
        for lineno, line in enumerate(gradle_lines, 1):
            for config in forbidden_configs:
                pattern = r"(?<![A-Za-z0-9_.])" + re.escape(config) + r"\b"
                if re.search(pattern, line):
                    violation("%s:%d: forbidden Gradle dependency configuration '%s' "
                              "(zero runtime dependencies required)" % (
                                  gradle_path, lineno, config))
            if re.search(r"(?<![A-Za-z0-9_])add\s*\(\s*[\"']", line):
                for config in forbidden_configs:
                    if re.search(
                            r"add\s*\(\s*[\"']" + re.escape(config) + r"[\"']", line):
                        violation("%s:%d: forbidden add(\"%s\", ...) dependency" % (
                            gradle_path, lineno, config))
                        break
            for match in re.finditer(
                    r"(?<![A-Za-z0-9_])testImplementation\s*\(", line):
                tail = line[match.end():]
                quoted = re.findall(r"[\"']([^\"']+)[\"']", tail)
                if not quoted:
                    violation("%s:%d: testImplementation must declare a pinned allowed "
                              "artifact" % (gradle_path, lineno))
                for artifact in quoted:
                    if artifact not in ("junit:junit:4.13.2", "org.json:json:20240303"):
                        violation("%s:%d: forbidden testImplementation artifact %s" % (
                            gradle_path, lineno, artifact))
            if re.search(r"(?<![A-Za-z0-9_])testImplementation\b", line) and \
                    not re.search(r"(?<![A-Za-z0-9_])testImplementation\s*\(", line):
                violation("%s:%d: malformed testImplementation declaration" % (
                    gradle_path, lineno))

# ---------------------------------------------------------------------------
# Proguard audit: zero Shizuku/privileged keep rules.
# ---------------------------------------------------------------------------
if not os.path.isfile(proguard_path):
    violation("Proguard file not found: %s" % proguard_path)
else:
    try:
        with open(proguard_path, "r", encoding="utf-8", errors="replace") as handle:
            proguard_text = handle.read()
    except OSError as exc:
        violation("%s:1: could not read Proguard file (%s)" % (proguard_path, exc))
        proguard_text = ""
    proguard_pattern = re.compile(
        r"shizuku|iprivilegeservice|shizukugrant|write[_\s-]*secure[_\s-]*settings",
        re.IGNORECASE,
    )
    for match in proguard_pattern.finditer(proguard_text):
        lineno = line_for(proguard_text, match.start())
        violation("%s:%d: forbidden Shizuku/privileged rule" % (proguard_path, lineno))

for message in violations:
    print("VIOLATION: " + message)
if violations:
    print("Static audit violations: %d" % len(violations))
    sys.exit(1)
print("Static audit checks passed.")
sys.exit(0)
PY
static_rc=$?
set -e
cat "$static_out"
if [[ -s "$static_err" ]]; then
    cat "$static_err" >&2
fi
if (( static_rc != 0 )); then
    FAILURES=$((FAILURES + 1))
fi

find_aapt2_in_sdk() {
    local sdk="$1"
    local candidate=""
    local build_tools=""
    [[ -d "$sdk/build-tools" ]] || return 1
    while IFS= read -r build_tools; do
        [[ -n "$build_tools" ]] || continue
        candidate="${build_tools}/aapt2"
        if [[ -x "$candidate" ]]; then
            printf '%s\n' "$candidate"
            return 0
        fi
    done < <(find "$sdk/build-tools" -mindepth 1 -maxdepth 1 -type d -print 2>/dev/null | sort -V -r)
    return 1
}

find_aapt2() {
    local env_sdks=()
    if [[ -n "${ANDROID_HOME:-}" ]]; then
        env_sdks+=("${ANDROID_HOME}")
    fi
    if [[ -n "${ANDROID_SDK_ROOT:-}" ]]; then
        env_sdks+=("${ANDROID_SDK_ROOT}")
    fi
    local sdk=""
    for sdk in "${env_sdks[@]}"; do
        if find_aapt2_in_sdk "$sdk"; then
            return 0
        fi
    done
    local path_aapt2=""
    if command -v aapt2 >/dev/null 2>&1; then
        path_aapt2="$(command -v aapt2)"
        if [[ -n "$path_aapt2" && -x "$path_aapt2" ]]; then
            printf '%s\n' "$path_aapt2"
            return 0
        fi
    fi
    local extra_sdks=()
    local local_props="${ROOT_DIR}/local.properties"
    if [[ -f "$local_props" ]]; then
        local sdk_line=""
        sdk_line="$(grep -E '^[[:space:]]*sdk\.dir[[:space:]]*=' "$local_props" | head -n 1 || true)"
        if [[ -n "$sdk_line" ]]; then
            sdk_line="${sdk_line#*=}"
            sdk_line="${sdk_line#"${sdk_line%%[![:space:]]*}"}"
            sdk_line="${sdk_line%"${sdk_line##*[![:space:]]}"}"
            sdk_line="${sdk_line//\\:/:}"
            if [[ -n "$sdk_line" ]]; then
                extra_sdks+=("$sdk_line")
            fi
        fi
    fi
    if [[ -n "${HOME:-}" ]]; then
        extra_sdks+=("${HOME}/Android/Sdk" "${HOME}/.android/sdk")
    fi
    extra_sdks+=("/opt/android-sdk" "/usr/local/android-sdk")
    for sdk in "${extra_sdks[@]}"; do
        if find_aapt2_in_sdk "$sdk"; then
            return 0
        fi
    done
    return 1
}

audit_permission_text() {
    local label="$1"
    local text_file="$2"
    python3 -B - "$label" "$text_file" <<'PY'
import re
import sys

label, path = sys.argv[1:3]
allowed = "android.permission.SET_WALLPAPER"
with open(path, "r", encoding="utf-8", errors="replace") as handle:
    text = handle.read()


def parse_permission_names(value):
    names = set()
    for match in re.finditer(
            r"(?im)^\s*uses-permission(?:-[A-Za-z0-9_-]+)*\s*:\s*name\s*=\s*"
            r"(['\"])([^'\"]+)\1", value):
        names.add(match.group(2).strip())
    for match in re.finditer(
            r"(?m)^\s*([A-Za-z0-9_][A-Za-z0-9_.]*\.[A-Za-z0-9_.]+)\s*:\s*"
            r"(?:granted|requested|restricted)\s*=\s*(?:true|false)\b.*$", value):
        names.add(match.group(1).strip())
    in_block = False
    block_indent = 0
    for raw_line in value.splitlines():
        stripped = raw_line.strip()
        if not stripped:
            # Real dumpsys output can contain blank lines inside permission blocks.
            continue
        indent = len(raw_line) - len(raw_line.lstrip())
        if stripped.lower().endswith("permissions:"):
            in_block = True
            block_indent = indent
            continue
        if not in_block:
            continue
        if indent <= block_indent:
            in_block = False
            continue
        match = re.match(
            r"^([A-Za-z0-9_][A-Za-z0-9_.]*\.[A-Za-z0-9_.]+)(?:\s*:.*)?$",
            stripped,
        )
        if match:
            names.add(match.group(1).strip())
    return sorted(name for name in names if name)


names = parse_permission_names(text)
failed = False
if not names:
    print("VIOLATION: %s: no permission entries found (fail closed)" % label)
    failed = True
else:
    for name in names:
        if name != allowed:
            print("VIOLATION: FORBIDDEN APK: %s: forbidden permission %s" % (label, name))
            failed = True
    if allowed not in names:
        print("VIOLATION: FORBIDDEN APK: %s: missing required %s" % (label, allowed))
        failed = True
sys.exit(1 if failed else 0)
PY
}

if [[ -n "$PERMISSIONS_FILE" && ! -f "$PERMISSIONS_FILE" ]]; then
    : # Already reported by the static Python audit.
fi

if [[ -n "$APK_PATH" ]]; then
    if [[ ! -f "$APK_PATH" || ! -s "$APK_PATH" ]]; then
        record_failure "APK not found or empty: ${APK_PATH}"
    else
        AAPT2_BIN="$(find_aapt2 || true)"
        if [[ -z "$AAPT2_BIN" ]]; then
            record_failure "aapt2 not found (set ANDROID_HOME or install build-tools); cannot verify APK permissions (fail closed)"
        else
            apk_dump="${TMP_DIR}/apk_permissions.txt"
            set +e
            "$AAPT2_BIN" dump permissions "$APK_PATH" >"$apk_dump" 2>"${TMP_DIR}/aapt_err"
            aapt_rc=$?
            set -e
            if (( aapt_rc != 0 )); then
                record_failure "aapt2 dump permissions failed for ${APK_PATH}: $(tr '\n' ' ' < "${TMP_DIR}/aapt_err")"
            elif [[ ! -s "$apk_dump" ]]; then
                record_failure "aapt2 dump permissions produced no output for ${APK_PATH}"
            else
                set +e
                audit_permission_text "$APK_PATH" "$apk_dump"
                perms_rc=$?
                set -e
                if (( perms_rc != 0 )); then
                    FAILURES=$((FAILURES + 1))
                fi
            fi
        fi
    fi
fi

audit_aab_manifest() {
    local aab_file="$1"
    python3 -B - "$aab_file" <<'PY'
import sys
import xml.etree.ElementTree as ET
import zipfile

aab_file = sys.argv[1]
ALLOWED_PERMISSION = "android.permission.SET_WALLPAPER"
ANDROID_NS = "http://schemas.android.com/apk/res/android"
violations = []


def violation(message):
    violations.append(message)


def varint(data, index):
    result = 0
    shift = 0
    while True:
        if index >= len(data):
            raise ValueError("truncated varint")
        byte = data[index]
        index += 1
        result |= (byte & 0x7F) << shift
        if not (byte & 0x80):
            return result, index
        shift += 7
        if shift > 70:
            raise ValueError("varint too long")


def fields(data):
    index = 0
    result = []
    while index < len(data):
        key, index = varint(data, index)
        field_num = key >> 3
        wire_type = key & 7
        if wire_type == 0:
            value, index = varint(data, index)
            result.append((field_num, wire_type, value))
        elif wire_type == 1:
            if index + 8 > len(data):
                raise ValueError("truncated fixed64")
            result.append((field_num, wire_type, data[index:index + 8]))
            index += 8
        elif wire_type == 2:
            length, index = varint(data, index)
            if index + length > len(data):
                raise ValueError("truncated bytes")
            result.append((field_num, wire_type, data[index:index + length]))
            index += length
        elif wire_type == 5:
            if index + 4 > len(data):
                raise ValueError("truncated fixed32")
            result.append((field_num, wire_type, data[index:index + 4]))
            index += 4
        else:
            raise ValueError("unsupported wire type")
    return result


def parse_node(data):
    element = None
    text = None
    for field_num, wire_type, value in fields(data):
        if wire_type != 2:
            continue
        if field_num == 1:
            element = parse_element(value)
        elif field_num == 2:
            text = value.decode("utf-8")
    return {"element": element, "text": text}


def parse_element(data):
    name = ""
    attributes = []
    children = []
    for field_num, wire_type, value in fields(data):
        if wire_type != 2:
            continue
        if field_num == 3:
            name = value.decode("utf-8")
        elif field_num == 4:
            attributes.append(parse_attribute(value))
        elif field_num == 5:
            children.append(parse_node(value))
    return {"name": name, "attributes": attributes, "children": children}


def parse_attribute(data):
    namespace = ""
    name = ""
    value = ""
    for field_num, wire_type, raw in fields(data):
        if wire_type != 2:
            continue
        if field_num == 1:
            namespace = raw.decode("utf-8")
        elif field_num == 2:
            name = raw.decode("utf-8")
        elif field_num == 3:
            value = raw.decode("utf-8")
    return {"namespace": namespace, "name": name, "value": value}


def attr_value(element, name):
    for attr in element["attributes"]:
        if attr["namespace"] == ANDROID_NS and attr["name"] == name:
            return attr["value"]
    return None


def validate_proto(root):
    if root is None or root.get("element") is None:
        violation("AAB manifest root element is missing")
        return
    manifest = root["element"]
    if manifest["name"] != "manifest":
        violation("AAB manifest root element must be manifest, got %s" % (
            manifest["name"] or "(empty)"))
        return
    permission_names = []
    application = None
    for child in manifest["children"]:
        element = child.get("element")
        if element is None:
            continue
        if element["name"] in (
                "uses-permission", "uses-permission-sdk-23", "uses-permission-sdk-m"):
            value = attr_value(element, "name")
            if not value:
                violation("AAB uses-permission missing android:name")
            else:
                permission_names.append(value)
        elif element["name"] == "application":
            application = element
    if ALLOWED_PERMISSION not in permission_names:
        violation("FORBIDDEN AAB: missing required %s" % ALLOWED_PERMISSION)
    for name in sorted(set(permission_names)):
        if name != ALLOWED_PERMISSION:
            violation("FORBIDDEN AAB: forbidden permission %s" % name)
    if application is None:
        violation('FORBIDDEN AAB: application must set android:allowBackup="false"')
    elif attr_value(application, "allowBackup") != "false":
        violation('FORBIDDEN AAB: application must set android:allowBackup="false" '
                  'exactly under the android namespace')


def local_tag(tag):
    return tag.rsplit("}", 1)[-1] if isinstance(tag, str) else ""


def validate_xml(root):
    if local_tag(root.tag) != "manifest":
        violation("AAB manifest root element must be manifest, got %s" % local_tag(root.tag))
        return
    permission_names = []
    application = None
    for child in list(root):
        tag = local_tag(child.tag)
        if tag in ("uses-permission", "uses-permission-sdk-23", "uses-permission-sdk-m"):
            value = child.get("{%s}name" % ANDROID_NS)
            if not value:
                violation("AAB uses-permission missing android:name")
            else:
                permission_names.append(value.strip())
        elif tag == "application":
            application = child
    if ALLOWED_PERMISSION not in permission_names:
        violation("FORBIDDEN AAB: missing required %s" % ALLOWED_PERMISSION)
    for name in sorted(set(permission_names)):
        if name != ALLOWED_PERMISSION:
            violation("FORBIDDEN AAB: forbidden permission %s" % name)
    if application is None or application.get("{%s}allowBackup" % ANDROID_NS) != "false":
        violation('FORBIDDEN AAB: application must set android:allowBackup="false" '
                  'exactly under the android namespace')


try:
    with zipfile.ZipFile(aab_file) as archive:
        manifest_bytes = archive.read("base/manifest/AndroidManifest.xml")
except Exception as exc:
    violation("could not read AAB manifest (fail closed): %s" % exc)
    manifest_bytes = None

if manifest_bytes is not None:
    parsed = False
    try:
        validate_proto(parse_node(manifest_bytes))
        parsed = True
    except Exception:
        parsed = False
    if not parsed:
        try:
            validate_xml(ET.fromstring(manifest_bytes))
            parsed = True
        except Exception as exc:
            violation("could not parse AAB manifest (fail closed): %s" % exc)
    if not parsed:
        violation("AAB manifest verification failed closed")

for message in violations:
    print("VIOLATION: %s: %s" % (aab_file, message))
sys.exit(1 if violations else 0)
PY
}

if [[ -n "$AAB_PATH" ]]; then
    if [[ ! -f "$AAB_PATH" || ! -s "$AAB_PATH" ]]; then
        record_failure "AAB not found or empty: ${AAB_PATH}"
    elif ! command -v unzip >/dev/null 2>&1; then
        record_failure "unzip is required to verify AAB structure (fail closed)"
    else
        aab_entries="${TMP_DIR}/aab_entries.txt"
        set +e
        unzip -Z1 -- "$AAB_PATH" >"$aab_entries" 2>"${TMP_DIR}/aab_err"
        unzip_rc=$?
        set -e
        if (( unzip_rc != 0 )); then
            record_failure "AAB is not a readable zip archive: ${AAB_PATH}"
        else
            missing_entries=0
            for required in "base/manifest/AndroidManifest.xml" "base/dex/classes.dex"; do
                if ! grep -qxF "$required" "$aab_entries"; then
                    record_failure "AAB missing required entry ${required}: ${AAB_PATH}"
                    missing_entries=1
                fi
            done
            if (( missing_entries == 0 )); then
                set +e
                audit_aab_manifest "$AAB_PATH"
                aab_manifest_rc=$?
                set -e
                if (( aab_manifest_rc != 0 )); then
                    FAILURES=$((FAILURES + 1))
                fi
            fi
        fi
    fi
fi

if (( FAILURES == 0 )); then
    printf 'RESULT: PASS\n'
    exit 0
fi
printf 'RESULT: FAIL\n'
exit 1
