#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd -- "${SCRIPT_DIR}/../../../.." && pwd)"

SRC_DIR="${ROOT_DIR}/app/src/main/java"
MANIFEST="${ROOT_DIR}/app/src/main/AndroidManifest.xml"

usage() {
    cat <<'USAGE'
Usage: audit_shizuku_ipc.sh [--src DIR] [--manifest PATH]

Scans production Java for forbidden shell-execution patterns and checks the
AndroidManifest for forbidden permissions and allowBackup="false".
Exit 0 only when no violations are found.
USAGE
}

while (( $# > 0 )); do
    case "$1" in
        --src)
            if (( $# < 2 )); then
                printf 'ERROR: --src requires a directory path\n' >&2
                printf 'RESULT: FAIL\n'
                exit 2
            fi
            SRC_DIR="$2"
            shift 2
            ;;
        --src=*)
            SRC_DIR="${1#--src=}"
            shift
            ;;
        --manifest)
            if (( $# < 2 )); then
                printf 'ERROR: --manifest requires a file path\n' >&2
                printf 'RESULT: FAIL\n'
                exit 2
            fi
            MANIFEST="$2"
            shift 2
            ;;
        --manifest=*)
            MANIFEST="${1#--manifest=}"
            shift
            ;;
        -h|--help)
            usage
            exit 0
            ;;
        *)
            printf 'ERROR: unknown option: %s\n' "$1" >&2
            usage >&2
            printf 'RESULT: FAIL\n'
            exit 2
            ;;
    esac
done

case "$SRC_DIR" in
    /*) ;;
    *) SRC_DIR="${PWD}/${SRC_DIR}" ;;
esac
case "$MANIFEST" in
    /*) ;;
    *) MANIFEST="${PWD}/${MANIFEST}" ;;
esac

TMP_DIR="$(mktemp -d "${TMPDIR:-/tmp}/monoui-ipc-audit.XXXXXX")"
cleanup() {
    rm -rf -- "$TMP_DIR"
}
trap cleanup EXIT

if [[ ! -d "$SRC_DIR" ]]; then
    printf 'ERROR: source directory not found: %s\n' "$SRC_DIR" >&2
    printf 'RESULT: FAIL\n'
    exit 1
fi
if [[ ! -f "$MANIFEST" ]]; then
    printf 'ERROR: manifest not found: %s\n' "$MANIFEST" >&2
    printf 'RESULT: FAIL\n'
    exit 1
fi

java_file_count=0
while IFS= read -r -d '' _java_probe; do
    java_file_count=$((java_file_count + 1))
done < <(find "$SRC_DIR" -type f -name '*.java' -print0)

java_issues="${TMP_DIR}/java_issues.txt"
set +e
python3 - "$SRC_DIR" > "$java_issues" <<'PY'
import os
import re
import sys

root = sys.argv[1]
patterns = [
    (
        "Runtime.getRuntime().exec(...) is forbidden; use allowlisted ProcessBuilder(String[])",
        re.compile(r"\bRuntime\s*\.\s*getRuntime\s*\(\s*\)\s*\.\s*exec\s*\("),
    ),
    (
        "Runtime.exec(...) is forbidden; use allowlisted ProcessBuilder(String[])",
        re.compile(r"\bRuntime\s*\.\s*exec\s*\("),
    ),
    (
        "\"sh -c ...\" shell invocation string is forbidden",
        re.compile(r"\"[^\"\n]*\bsh\s+-c\b[^\"\n]*\""),
    ),
    (
        "ProcessBuilder(\"sh\", \"-c\") shell invocation is forbidden",
        re.compile(r"\"sh\"\s*,\s*\"-c\""),
    ),
    (
        "new ProcessBuilder(\"sh\", ...) is forbidden",
        re.compile(r"new\s+ProcessBuilder\s*\(\s*\"sh\""),
    ),
    (
        "/system/bin/sh is forbidden",
        re.compile(r"/system/bin/sh"),
    ),
    (
        "literal \"sh\" shell token is forbidden",
        re.compile(r"\"sh\""),
    ),
    (
        "literal \"-c\" shell flag is forbidden",
        re.compile(r"\"-c\""),
    ),
]

java_files = []
for dirpath, dirnames, filenames in os.walk(root):
    dirnames.sort()
    for filename in sorted(filenames):
        if filename.endswith(".java"):
            java_files.append(os.path.join(dirpath, filename))

for path in java_files:
    try:
        with open(path, "r", encoding="utf-8", errors="replace") as handle:
            content = handle.read()
    except OSError as exc:
        print("%s\t0\tread error: %s" % (path, exc))
        continue
    for message, pattern in patterns:
        for match in pattern.finditer(content):
            line_no = content.count("\n", 0, match.start()) + 1
            print("%s\t%d\t%s" % (path, line_no, message))
PY
java_scan_rc=$?
set -e

java_violations=0
if (( java_scan_rc != 0 )); then
    printf 'ERROR: Java audit scan failed (exit %s)\n' "$java_scan_rc" >&2
    java_violations=1
fi
if (( java_file_count == 0 )); then
    printf 'ERROR: no .java files found under source directory: %s\n' "$SRC_DIR" >&2
    java_violations=$((java_violations + 1))
fi
while IFS=$'\t' read -r java_path java_line java_message; do
    if [[ -n "${java_path:-}" ]]; then
        java_violations=$((java_violations + 1))
        printf 'FORBIDDEN JAVA: %s:%s: %s\n' "$java_path" "$java_line" "$java_message"
    fi
done < "$java_issues"

manifest_issues="${TMP_DIR}/manifest_issues.txt"
manifest_error="${TMP_DIR}/manifest_error.txt"
set +e
python3 - "$MANIFEST" > "$manifest_issues" 2> "$manifest_error" <<'PY'
import sys
import xml.parsers.expat

path = sys.argv[1]
forbidden = {
    "android.permission.INTERNET",
    "android.permission.READ_MEDIA_IMAGES",
    "android.permission.READ_EXTERNAL_STORAGE",
    "android.permission.WRITE_EXTERNAL_STORAGE",
}
issues = []
state = {"app_seen": False, "root_tag": None, "root_line": 1}
ANDROID_NS = "http://schemas.android.com/apk/res/android"
ANDROID_NAME = ANDROID_NS + " name"
ANDROID_ALLOW_BACKUP = ANDROID_NS + " allowBackup"
parser = xml.parsers.expat.ParserCreate(namespace_separator=" ")


def local_name(name):
    if " " in name:
        return name.rsplit(" ", 1)[-1]
    return name.rsplit(":", 1)[-1]


def start_element(name, attrs):
    tag = local_name(name)
    line = parser.CurrentLineNumber
    if state["root_tag"] is None:
        state["root_tag"] = tag
        state["root_line"] = line
    if tag in ("uses-permission", "uses-permission-sdk-23", "uses-permission-sdk-m"):
        permission = attrs.get(ANDROID_NAME)
        if permission in forbidden:
            issues.append((line, "forbidden permission " + permission))
    if tag == "application":
        state["app_seen"] = True
        allow_backup = attrs.get(ANDROID_ALLOW_BACKUP)
        if allow_backup != "false":
            issues.append((line, 'application must declare android:allowBackup="false"'))


parser.StartElementHandler = start_element
try:
    with open(path, "rb") as handle:
        parser.ParseFile(handle)
except (OSError, xml.parsers.expat.ExpatError) as exc:
    print("manifest parse error: " + str(exc), file=sys.stderr)
    sys.exit(2)

if state["root_tag"] != "manifest":
    issues.append((state["root_line"], "manifest root element must be <manifest>"))
if not state["app_seen"]:
    issues.append((0, "manifest has no application element"))

for line, message in issues:
    print(str(line) + "|" + message)
sys.exit(1 if issues else 0)
PY
manifest_rc=$?
set -e

manifest_violations=0
if (( manifest_rc == 0 )); then
    manifest_violations=0
elif (( manifest_rc == 1 )); then
    while IFS='|' read -r line message; do
        if [[ -n "${line:-}" ]]; then
            manifest_violations=$((manifest_violations + 1))
            printf 'FORBIDDEN MANIFEST: %s:%s\n' "$line" "$message"
        fi
    done < "$manifest_issues"
    if (( manifest_violations == 0 )); then
        manifest_violations=1
        printf 'FORBIDDEN MANIFEST: parser reported violations without details\n'
    fi
else
    manifest_violations=1
    printf 'MANIFEST ERROR: %s\n' "$(tr '\n' ' ' < "$manifest_error")" >&2
fi

if (( java_violations == 0 && manifest_violations == 0 )); then
    printf 'java_violations=0\nmanifest_violations=0\nRESULT: PASS\n'
    exit 0
fi
printf 'java_violations=%s\nmanifest_violations=%s\nRESULT: FAIL\n' \
    "$java_violations" "$manifest_violations"
exit 1
