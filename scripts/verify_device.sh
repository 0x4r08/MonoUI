#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd -- "${SCRIPT_DIR}/.." && pwd)"
APK="${ROOT_DIR}/app/build/outputs/apk/release/app-release.apk"
QA_DIR="${TMPDIR:-/tmp}/monoui-qa"
PACKAGE="com.monoui.app"
MAIN_COMPONENT="${PACKAGE}/.MainActivity"
HOME_COMPONENT="${PACKAGE}/.MonoHomeActivity"
LIVE_SERVICE="${PACKAGE}/.wallpaper.MonoLiveWallpaperService"
ADB="${ADB:-adb}"
AAPT2="${AAPT2:-}"
VIEW_W=0
VIEW_H=0
mkdir -p "$QA_DIR"

cleanup() {
    rm -rf -- "$QA_DIR"
}
trap cleanup EXIT

log() {
    printf '[MonoUI] %s\n' "$*"
}

fail() {
    printf '[MonoUI] ERROR: %s\n' "$*" >&2
    exit 1
}

resolve_adb() {
    if command -v "$ADB" >/dev/null 2>&1; then
        return 0
    fi
    local candidate=""
    for candidate in \
        "${ANDROID_HOME:-}/platform-tools/adb" \
        "${ANDROID_SDK_ROOT:-}/platform-tools/adb" \
        "${HOME:-}/Android/Sdk/platform-tools/adb"; do
        if [[ -n "$candidate" && -x "$candidate" ]]; then
            ADB="$candidate"
            return 0
        fi
    done
    return 1
}

resolve_aapt2() {
    if [[ -n "$AAPT2" && -x "$AAPT2" ]]; then
        return 0
    fi
    if command -v aapt2 >/dev/null 2>&1; then
        AAPT2="$(command -v aapt2)"
        return 0
    fi
    local sdk_root="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
    if [[ -z "$sdk_root" && -d "${HOME:-}/Android/Sdk" ]]; then
        sdk_root="${HOME}/Android/Sdk"
    fi
    if [[ -z "$sdk_root" || ! -d "${sdk_root}/build-tools" ]]; then
        return 1
    fi
    local latest=""
    latest="$(find "${sdk_root}/build-tools" -mindepth 1 -maxdepth 1 -type d 2>/dev/null | sort -V | tail -1 || true)"
    if [[ -n "$latest" && -x "${latest}/aapt2" ]]; then
        AAPT2="${latest}/aapt2"
        return 0
    fi
    return 1
}

text_matches() {
    local pattern="$1"
    local text="$2"
    grep -E -- "$pattern" <<<"$text" >/dev/null 2>&1
}

api_supported() {
    local sdk="${1:-}"
    if [[ ! "$sdk" =~ ^[0-9]+$ ]]; then
        return 1
    fi
    (( sdk >= 31 ))
}

dump_contains_granted() {
    local perm="$1"
    local dump="$2"
    text_matches "android\\.permission\\.${perm}: granted=true" "$dump"
}

FORBIDDEN_PERMISSION_REGEX='android\.permission\.(INTERNET|WRITE_SECURE_SETTINGS|QUERY_ALL_PACKAGES|BIND_ACCESSIBILITY_SERVICE|READ_MEDIA_IMAGES|READ_EXTERNAL_STORAGE|WRITE_EXTERNAL_STORAGE|REQUEST_DELETE_PACKAGES|RECEIVE_BOOT_COMPLETED|FOREGROUND_SERVICE[^:[:space:]]*)|moe\.shizuku\.manager\.permission\.API_V23'

dump_contains_forbidden() {
    local dump="$1"
    text_matches "$FORBIDDEN_PERMISSION_REGEX" "$dump"
}

# Validates aapt2 dump permissions or dumpsys permission output: exactly SET_WALLPAPER.
check_permission_dump_file() {
    local file="$1"
    python3 - "$file" <<'PY'
import re
import sys

path = sys.argv[1]
try:
    text = open(path, "r", encoding="utf-8", errors="replace").read()
except OSError:
    sys.exit(2)
if not text.strip():
    sys.exit(3)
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
allowed = {"android.permission.SET_WALLPAPER"}
perms = {name for name in names if name}
if perms != allowed:
    print("permissions=" + ",".join(sorted(perms)), file=sys.stderr)
    sys.exit(1)
sys.exit(0)
PY
}

app_logcat() {
    local pid=""
    local main_log=""
    local crash_log=""
    pid="$("$ADB" shell pidof "$PACKAGE" 2>/dev/null | tr -d '\r' || true)"
    pid="${pid%% *}"
    if [[ -n "$pid" ]]; then
        main_log="$("$ADB" logcat -d --pid="$pid" -v brief 2>&1)" \
            || fail "Failed to capture main logcat for pid ${pid}."
    else
        main_log="$("$ADB" logcat -d -v brief 2>&1)" \
            || fail "Failed to capture main logcat."
    fi
    crash_log="$("$ADB" logcat -d -b crash -v brief 2>&1)" \
        || fail "Failed to capture crash logcat."
    printf '%s\n%s\n' "$main_log" "$crash_log"
}

assert_no_pattern() {
    local pattern="$1"
    local description="$2"
    local log_text=""
    log_text="$(app_logcat)" || fail "Failed to capture logcat while checking ${description}."
    if text_matches "$pattern" "$log_text"; then
        printf '[MonoUI] ERROR: %s found in logcat:\n' "$description" >&2
        grep -E -- "$pattern" <<<"$log_text" >&2 || true
        exit 1
    fi
}

start_component() {
    local component="$1"
    local output=""
    output="$("$ADB" shell am start -W -n "$component" 2>&1 | tr -d '\r')"
    if text_matches '^Error' "$output"; then
        fail "Failed to launch ${component}: ${output}"
    fi
}

clear_logcat() {
    "$ADB" logcat -c >/dev/null 2>&1 || fail "Failed to clear logcat."
    "$ADB" logcat -b crash -c >/dev/null 2>&1 || true
}

check_dump_ui() {
    local xml_path="/sdcard/monoui-window.xml"
    local host_xml="${QA_DIR}/window.xml"
    if ! "$ADB" shell uiautomator dump "$xml_path" >/dev/null 2>&1; then
        return 1
    fi
    if ! "$ADB" exec-out cat "$xml_path" > "$host_xml" 2>/dev/null; then
        return 1
    fi
    "$ADB" shell rm -f "$xml_path" >/dev/null 2>&1 || true
    printf '%s\n' "$host_xml"
}

read_viewport() {
    local host_xml="$1"
    local dims=""
    dims="$(python3 - "$host_xml" <<'PY'
import re
import sys
import xml.etree.ElementTree as ET

try:
    root = ET.parse(sys.argv[1]).getroot()
except Exception:
    sys.exit(1)
for node in root.iter("node"):
    match = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.attrib.get("bounds", ""))
    if not match:
        continue
    x1, y1, x2, y2 = (int(value) for value in match.groups())
    if x2 > 0 and y2 > 0 and x2 > x1 and y2 > y1:
        print(x2, y2)
        sys.exit(0)
sys.exit(1)
PY
)" || true
    if [[ "$dims" =~ ^[0-9]+[[:space:]][0-9]+$ ]]; then
        printf '%s\n' "$dims"
        return 0
    fi
    return 1
}

verify_home_ui() {
    local host_xml=""
    if ! host_xml="$(check_dump_ui)"; then
        fail "Could not dump MonoHomeActivity UI hierarchy."
    fi
    python3 - "$host_xml" <<'PY'
import re
import sys
import xml.etree.ElementTree as ET

try:
    root = ET.parse(sys.argv[1]).getroot()
except Exception:
    sys.exit(2)
texts = []
classes = []
for node in root.iter("node"):
    text = node.attrib.get("text", "") or ""
    desc = node.attrib.get("content-desc", "") or ""
    texts.append(text + " " + desc)
    classes.append(node.attrib.get("class", "") or "")
joined = "\n".join(texts)
has_clock = bool(re.search(r"\b\d{1,2}:\d{2}\b", joined))
has_search = "search apps" in joined.lower() or "search" in joined.lower()
if not has_clock or not has_search:
    print("clock=" + str(has_clock) + " search=" + str(has_search), file=sys.stderr)
    sys.exit(1)
sys.exit(0)
PY
    if ! read_viewport "$host_xml" >/dev/null; then
        fail "Could not read viewport from MonoHomeActivity UI."
    fi
    local viewport=""
    viewport="$(read_viewport "$host_xml")"
    read -r VIEW_W VIEW_H <<<"$viewport"
    if (( VIEW_W <= 0 || VIEW_H <= 0 )); then
        fail "Invalid viewport bounds: ${VIEW_W}x${VIEW_H}."
    fi
    local swipe_x=$(( VIEW_W / 2 ))
    local swipe_start=$(( VIEW_H * 3 / 4 ))
    local swipe_end=$(( VIEW_H / 4 ))
    "$ADB" shell input swipe "$swipe_x" "$swipe_start" "$swipe_x" "$swipe_end" 300 \
        >/dev/null 2>&1 || true
    sleep 1
    local drawer_xml=""
    if ! drawer_xml="$(check_dump_ui)"; then
        fail "Could not dump App Drawer UI hierarchy."
    fi
    python3 - "$drawer_xml" <<'PY'
import sys
import xml.etree.ElementTree as ET

try:
    root = ET.parse(sys.argv[1]).getroot()
except Exception:
    sys.exit(2)
found_search_field = False
found_list = False
for node in root.iter("node"):
    cls = node.attrib.get("class", "") or ""
    if "EditText" in cls:
        found_search_field = True
    if "ListView" in cls or "RecyclerView" in cls:
        found_list = True
if not found_search_field or not found_list:
    print("searchField=" + str(found_search_field) + " list=" + str(found_list), file=sys.stderr)
    sys.exit(1)
sys.exit(0)
PY
}

verify_live_wallpaper_registered() {
    local dump=""
    dump="$("$ADB" shell dumpsys package "$PACKAGE" 2>/dev/null | tr -d '\r')" \
        || fail "Could not dump package to verify live wallpaper service."
    if [[ -z "$dump" ]]; then
        fail "Empty package dump while checking live wallpaper service."
    fi
    if ! grep -F 'MonoLiveWallpaperService' <<<"$dump" >/dev/null; then
        fail "MonoLiveWallpaperService missing from installed package."
    fi
    if ! grep -F 'android.service.wallpaper.WallpaperService' <<<"$dump" >/dev/null; then
        fail "WallpaperService intent filter missing from installed package."
    fi
}

install_and_check_permissions() {
    if ! "$ADB" install -r "$APK" >/dev/null; then
        fail "adb install failed for ${APK}."
    fi
    log "Installed ${APK}."
    local package_dump=""
    package_dump="$("$ADB" shell dumpsys package "$PACKAGE" 2>/dev/null | tr -d '\r')" \
        || fail "Could not read package dump for ${PACKAGE}."
    if [[ -z "$package_dump" ]]; then
        fail "Empty package dump for ${PACKAGE}."
    fi
    if ! dump_contains_granted "SET_WALLPAPER" "$package_dump"; then
        fail "SET_WALLPAPER is not installed/granted for ${PACKAGE}."
    fi
    if dump_contains_forbidden "$package_dump"; then
        fail "Forbidden permission present in installed package."
    fi
    if resolve_aapt2; then
        local perm_dump_file="${QA_DIR}/aapt2-permissions.txt"
        if ! "$AAPT2" dump permissions "$APK" >"$perm_dump_file" 2>&1; then
            fail "aapt2 dump permissions failed for ${APK}."
        fi
        if ! check_permission_dump_file "$perm_dump_file"; then
            fail "APK permissions are not exclusively SET_WALLPAPER: $(tr '\n' ' ' < "$perm_dump_file")"
        fi
        log "aapt2 permissions: only android.permission.SET_WALLPAPER."
    else
        log "aapt2 not found; verifying exact SET_WALLPAPER-only permission block via dumpsys package."
    fi
    local dumpsys_perm_file="${QA_DIR}/dumpsys-permissions.txt"
    printf '%s\n' "$package_dump" > "$dumpsys_perm_file"
    if ! check_permission_dump_file "$dumpsys_perm_file"; then
        fail "dumpsys package permissions are not exclusively SET_WALLPAPER."
    fi
    log "SET_WALLPAPER grant verified; zero forbidden permissions."
}

run_self_test() {
    local big_granted=""
    local big_forbidden=""
    local big_clean=""
    big_granted="$(python3 - <<'PY'
print("android.permission.SET_WALLPAPER: granted=true")
filler = "  requested permission filler " + "x" * 80
for _ in range(3000):
    print(filler)
PY
)"
    if ! dump_contains_granted "SET_WALLPAPER" "$big_granted"; then
        fail "self-test: large package dump lost SET_WALLPAPER grant match."
    fi
    if dump_contains_granted "WRITE_SECURE_SETTINGS" "$big_granted"; then
        fail "self-test: false grant match."
    fi
    big_forbidden="$(python3 - <<'PY'
print("android.permission.INTERNET: granted=true")
filler = "  requested permission filler " + "y" * 80
for _ in range(3000):
    print(filler)
PY
)"
    if ! dump_contains_forbidden "$big_forbidden"; then
        fail "self-test: large package dump missed forbidden permission match."
    fi
    big_clean="$(python3 - <<'PY'
filler = "  requested permission filler " + "z" * 80
for _ in range(3000):
    print(filler)
PY
)"
    if dump_contains_forbidden "$big_clean"; then
        fail "self-test: forbidden permission false match on clean dump."
    fi
    local forbidden_samples=""
    for forbidden in \
        "android.permission.QUERY_ALL_PACKAGES" \
        "android.permission.WRITE_SECURE_SETTINGS" \
        "android.permission.BIND_ACCESSIBILITY_SERVICE" \
        "android.permission.READ_MEDIA_IMAGES" \
        "android.permission.REQUEST_DELETE_PACKAGES" \
        "moe.shizuku.manager.permission.API_V23"; do
        forbidden_samples="${forbidden_samples}${forbidden}: granted=true"$'\n'
    done
    if ! dump_contains_forbidden "$forbidden_samples"; then
        fail "self-test: forbidden permission list not detected."
    fi

    local good_perm="${QA_DIR}/good-permissions.txt"
    local bad_perm="${QA_DIR}/bad-permissions.txt"
    local empty_perm="${QA_DIR}/empty-permissions.txt"
    printf "package: %s\nuses-permission: name='android.permission.SET_WALLPAPER'\n" "$PACKAGE" > "$good_perm"
    if ! check_permission_dump_file "$good_perm"; then
        fail "self-test: valid SET_WALLPAPER-only permission dump rejected."
    fi
    printf '%s' "$big_granted" > "$good_perm"
    if ! check_permission_dump_file "$good_perm"; then
        fail "self-test: valid large permission dump rejected."
    fi
    printf '%s' "$big_forbidden" > "$bad_perm"
    if check_permission_dump_file "$bad_perm" 2>/dev/null; then
        fail "self-test: large forbidden permission dump accepted."
    fi
    printf "package: %s\nuses-permission: name='android.permission.SET_WALLPAPER'\nuses-permission: name='android.permission.INTERNET'\n" "$PACKAGE" > "$bad_perm"
    if check_permission_dump_file "$bad_perm" 2>/dev/null; then
        fail "self-test: forbidden INTERNET permission dump accepted."
    fi
    printf "package: %s\nuses-permission: name='android.permission.QUERY_ALL_PACKAGES'\n" "$PACKAGE" > "$bad_perm"
    if check_permission_dump_file "$bad_perm" 2>/dev/null; then
        fail "self-test: QUERY_ALL_PACKAGES permission dump accepted."
    fi
    printf "package: %s\nuses-permission: name='android.permission.SET_WALLPAPER'\nuses-permission: name='moe.shizuku.manager.permission.API_V23'\n" "$PACKAGE" > "$bad_perm"
    if check_permission_dump_file "$bad_perm" 2>/dev/null; then
        fail "self-test: shaded shizuku permission dump accepted."
    fi
    printf "package: %s\nuses-permission: name='android.permission.SET_WALLPAPER'\nuses-permission: name='com.example.CUSTOM_PERMISSION'\n" "$PACKAGE" > "$bad_perm"
    if check_permission_dump_file "$bad_perm" 2>/dev/null; then
        fail "self-test: custom permission dump accepted."
    fi
    printf "package: %s\nuses-permission: name='com.example.ONLY_CUSTOM'\n" "$PACKAGE" > "$bad_perm"
    if check_permission_dump_file "$bad_perm" 2>/dev/null; then
        fail "self-test: dump missing SET_WALLPAPER accepted."
    fi
    printf "    requested permissions:\n      android.permission.SET_WALLPAPER\n    install permissions:\n      android.permission.SET_WALLPAPER: granted=true\n" > "$good_perm"
    if ! check_permission_dump_file "$good_perm"; then
        fail "self-test: valid dumpsys permission block rejected."
    fi
    printf "    requested permissions:\n      android.permission.SET_WALLPAPER\n      moe.shizuku.manager.permission.API_V23\n    install permissions:\n      android.permission.SET_WALLPAPER: granted=true\n" > "$bad_perm"
    if check_permission_dump_file "$bad_perm" 2>/dev/null; then
        fail "self-test: dumpsys shizuku permission block accepted."
    fi
    printf "    requested permissions:\n      android.permission.SET_WALLPAPER\n      com.example.CUSTOM_PERMISSION\n    install permissions:\n      android.permission.SET_WALLPAPER: granted=true\n" > "$bad_perm"
    if check_permission_dump_file "$bad_perm" 2>/dev/null; then
        fail "self-test: dumpsys custom permission block accepted."
    fi
    printf "    requested permissions:\n      android.permission.SET_WALLPAPER\n      com.example.CUSTOM_CAMERA_OVERRIDE: restricted=true\n\n    install permissions:\n      android.permission.SET_WALLPAPER: granted=true, flags=[ USER_SET ]\n" > "$bad_perm"
    if check_permission_dump_file "$bad_perm" 2>/dev/null; then
        fail "self-test: dumpsys restricted custom permission accepted."
    fi
    printf "    requested permissions:\n      android.permission.SET_WALLPAPER\n\n      com.example.CUSTOM_CAMERA_OVERRIDE\n\n    install permissions:\n      android.permission.SET_WALLPAPER: granted=true, flags=[ USER_SET ]\n" > "$bad_perm"
    if check_permission_dump_file "$bad_perm" 2>/dev/null; then
        fail "self-test: blank-line-separated custom permission accepted."
    fi
    printf "    requested permissions:\n      android.permission.SET_WALLPAPER\n    install permissions:\n      android.permission.SET_WALLPAPER: granted=true, flags=[ USER_SET ]\n      moe.shizuku.manager.permission.API_V23: granted=true, flags=[ USER_SET ]\n" > "$bad_perm"
    if check_permission_dump_file "$bad_perm" 2>/dev/null; then
        fail "self-test: dumpsys flags/metadata shizuku permission accepted."
    fi
    printf "    requested permissions:\n      android.permission.SET_WALLPAPER: restricted=true\n\n    install permissions:\n      android.permission.SET_WALLPAPER: granted=true, flags=[ USER_SET ]\n" > "$good_perm"
    if ! check_permission_dump_file "$good_perm"; then
        fail "self-test: realistic dumpsys SET_WALLPAPER-only block rejected."
    fi
    : > "$empty_perm"
    if check_permission_dump_file "$empty_perm" 2>/dev/null; then
        fail "self-test: empty permission dump accepted (must fail closed)."
    fi
    if ! api_supported 31; then
        fail "self-test: API 31 must be supported."
    fi
    if ! api_supported 36; then
        fail "self-test: API 36 must be supported."
    fi
    if ! api_supported 37; then
        fail "self-test: API 37 must be supported."
    fi
    if api_supported 30; then
        fail "self-test: API 30 below floor accepted."
    fi
    if api_supported 0; then
        fail "self-test: API 0 accepted."
    fi
    if api_supported "not-a-number"; then
        fail "self-test: non-numeric API accepted."
    fi
    return 0
}

if [[ "${1:-}" == "--self-test" ]]; then
    run_self_test
    printf 'verification_selftest=PASS\n'
    exit 0
elif (( $# > 0 )); then
    printf 'ERROR: unknown argument: %s\n' "$1" >&2
    exit 2
fi

# 1. ADB connection and device identity.
resolve_adb || fail "adb not found. Install Android platform-tools or set ADB=/path/to/adb."
if ! "$ADB" get-state >/dev/null 2>&1; then
    fail "No ADB device connected or authorized. Connect an Android device and allow USB debugging."
fi
DEVICE_MANUFACTURER="$("$ADB" shell getprop ro.product.manufacturer | tr -d '\r')"
DEVICE_MODEL="$("$ADB" shell getprop ro.product.model | tr -d '\r')"
DEVICE_SDK="$("$ADB" shell getprop ro.build.version.sdk | tr -d '\r')"
log "ADB device connected: $("$ADB" get-state | tr -d '\r')"
log "Device: ${DEVICE_MANUFACTURER} ${DEVICE_MODEL} (API ${DEVICE_SDK})"
if ! api_supported "$DEVICE_SDK"; then
    fail "MonoUI requires Android 12+ (API 31+); connected device reports API ${DEVICE_SDK}."
fi
if [[ ! -f "$APK" ]]; then
    fail "Release APK missing: ${APK}. Run ./gradlew assembleRelease first."
fi

# 2. Install and verify only SET_WALLPAPER is present/granted, zero forbidden permissions.
install_and_check_permissions

# 3. Cold-launch MainActivity: zero FATAL EXCEPTION / ANR / SecurityException.
"$ADB" shell am force-stop "$PACKAGE" >/dev/null 2>&1 || true
clear_logcat
start_component "$MAIN_COMPONENT"
sleep 2
assert_no_pattern "FATAL EXCEPTION|AndroidRuntime.*(FATAL|Shutting down VM)|Process: ${PACKAGE}," \
    "FATAL EXCEPTION / AndroidRuntime crash (MainActivity)"
assert_no_pattern "ANR in ${PACKAGE}" "ANR (MainActivity)"
assert_no_pattern "SecurityException" "SecurityException (MainActivity)"
log "MainActivity cold launch: zero FATAL EXCEPTION / ANR / SecurityException."

# 4. Launch MonoHomeActivity directly and verify clock, search bar, app drawer.
clear_logcat
start_component "$HOME_COMPONENT"
sleep 2
verify_home_ui
assert_no_pattern "FATAL EXCEPTION|AndroidRuntime.*(FATAL|Shutting down VM)|Process: ${PACKAGE}," \
    "FATAL EXCEPTION / AndroidRuntime crash (MonoHomeActivity)"
assert_no_pattern "ANR in ${PACKAGE}" "ANR (MonoHomeActivity)"
assert_no_pattern "SecurityException" "SecurityException (MonoHomeActivity)"
log "MonoHomeActivity: clock/search/drawer verified with zero crashes."

# 5. Live wallpaper service registration.
verify_live_wallpaper_registered
log "MonoLiveWallpaperService service registration verified."

cat <<'CHECKLIST'

[MonoUI] On-device checklist:
  [ ] Open MonoUI → Set as Default Home → Home role prompt; verify B&W Home icon grid + clock.
  [ ] Open app drawer (swipe up or tap search bar); search filters live; long-press → Open/Favorites/Shortcut/App Info.
  [ ] Long-press app → add favorite (up to 6); uninstall an app and verify it is dropped from favorites.
  [ ] Change Icon Style to Text Only: dock and drawer show text only (zero icons).
  [ ] Press Back in drawer: drawer closes, MonoHomeActivity stays alive; press Back on clean Home: MonoHomeActivity stays alive.
  [ ] Pick a gallery photo, apply a B&W filter; apply pure procedural AMOLED wallpaper; dumpsys wallpaper updates.
  [ ] Tap Set Live B&W Wallpaper: system live wallpaper preview opens; select MonoUI B&W Wallpaper and verify static rendering.
  [ ] Tap Open Color Correction: built-in grayscale/Color Correction settings open without crash.
  [ ] Rotate and test a >=600dp tablet/foldable: centered max-600dp column, zero crash, state preserved.
CHECKLIST
