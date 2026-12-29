#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd -- "${SCRIPT_DIR}/.." && pwd)"
APK="${ROOT_DIR}/app/build/outputs/apk/release/app-release.apk"
QA_DIR="${TMPDIR:-/tmp}/monoui-qa"
BACKUP_FILE="${QA_DIR}/backup_theme.txt"
PACKAGE="com.monoui.app"
COMPONENT="${PACKAGE}/.MainActivity"
THEME_SETTING="theme_customization_overlay_packages"
ADB="${ADB:-adb}"
mkdir -p "$QA_DIR"

log() {
    printf '[MonoUI] %s\n' "$*"
}

fail() {
    printf '[MonoUI] ERROR: %s\n' "$*" >&2
    exit 1
}

app_logcat() {
    local pid=""
    pid="$("$ADB" shell pidof "$PACKAGE" 2>/dev/null | tr -d '\r' || true)"
    pid="${pid%% *}"
    if [[ -n "$pid" ]]; then
        "$ADB" logcat -d --pid="$pid" -v brief 2>/dev/null || true
    else
        "$ADB" logcat -d -v brief 2>/dev/null || true
    fi
}

assert_no_pattern() {
    local pattern="$1"
    local description="$2"
    local log_text=""
    log_text="$(app_logcat)"
    if printf '%s\n' "$log_text" | grep -E "$pattern" >/dev/null 2>&1; then
        printf '[MonoUI] ERROR: %s found in logcat:\n' "$description" >&2
        printf '%s\n' "$log_text" | grep -E "$pattern" >&2 || true
        exit 1
    fi
}

start_app() {
    local output=""
    output="$("$ADB" shell am start -W -n "$COMPONENT" 2>&1 | tr -d '\r')"
    if printf '%s\n' "$output" | grep -qE '^Error'; then
        fail "Failed to launch ${COMPONENT}: ${output}"
    fi
}

# Reads the theme setting exactly, normalizing the literal "null" to the same token.
read_theme_setting() {
    "$ADB" shell settings get secure "$THEME_SETTING" | tr -d '\r'
}

# Prints "x y" for the center of a visible UI node matching the given text, or exits 1.
find_ui_center() {
    local target_text="$1"
    local xml_path="/sdcard/monoui-window.xml"
    local host_xml="${QA_DIR}/window.xml"
    if ! "$ADB" shell uiautomator dump "$xml_path" >/dev/null 2>&1; then
        return 1
    fi
    if ! "$ADB" exec-out cat "$xml_path" > "$host_xml" 2>/dev/null; then
        return 1
    fi
    python3 - "$target_text" "$host_xml" <<'PY'
import re
import sys
import xml.etree.ElementTree as ET

target = sys.argv[1]
try:
    root = ET.parse(sys.argv[2]).getroot()
except Exception:
    sys.exit(1)
for node in root.iter("node"):
    if node.attrib.get("text") != target:
        continue
    bounds = node.attrib.get("bounds", "")
    match = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", bounds)
    if not match:
        continue
    x1, y1, x2, y2 = (int(value) for value in match.groups())
    if x2 <= x1 or y2 <= y1:
        continue
    print((x1 + x2) // 2, (y1 + y2) // 2)
    sys.exit(0)
sys.exit(1)
PY
}

# 1. ADB connection and device identity.
command -v "$ADB" >/dev/null 2>&1 \
    || fail "adb not found. Install Android platform-tools or set ADB=/path/to/adb."
if ! "$ADB" get-state >/dev/null 2>&1; then
    fail "No ADB device connected or authorized. Connect an Android device and allow USB debugging."
fi
DEVICE_MANUFACTURER="$("$ADB" shell getprop ro.product.manufacturer | tr -d '\r')"
DEVICE_MODEL="$("$ADB" shell getprop ro.product.model | tr -d '\r')"
DEVICE_SDK="$("$ADB" shell getprop ro.build.version.sdk | tr -d '\r')"
log "ADB device connected: $("$ADB" get-state | tr -d '\r')"
log "Device: ${DEVICE_MANUFACTURER} ${DEVICE_MODEL} (API ${DEVICE_SDK})"
if [[ ! "$DEVICE_SDK" =~ ^[0-9]+$ ]] || (( DEVICE_SDK < 31 )); then
    fail "MonoUI requires Android 12+ (API 31+); connected device reports API ${DEVICE_SDK}."
fi

if [[ ! -f "$APK" ]]; then
    fail "Release APK missing: ${APK}. Run ./gradlew assembleRelease first."
fi

# 2. Back up the original theme setting (may legitimately be "null").
read_theme_setting > "$BACKUP_FILE"
if [[ "$(cat "$BACKUP_FILE")" == "null" ]]; then
    log "Original ${THEME_SETTING} was null; factory-null recorded in ${BACKUP_FILE}."
else
    log "Original ${THEME_SETTING} backed up to ${BACKUP_FILE}."
fi

# 3. Install the signed release APK.
if ! "$ADB" install -r "$APK" >/dev/null; then
    fail "adb install failed for ${APK}."
fi
log "Installed ${APK}."

# 4. Verify install-time SET_WALLPAPER grant (no runtime dialog / storage permissions).
PACKAGE_DUMP="$("$ADB" shell dumpsys package "$PACKAGE" | tr -d '\r' || true)"
if ! printf '%s\n' "$PACKAGE_DUMP" | grep -q "android.permission.SET_WALLPAPER"; then
    fail "SET_WALLPAPER is not requested/installed for ${PACKAGE}."
fi
if ! printf '%s\n' "$PACKAGE_DUMP" | grep -qE "android\.permission\.SET_WALLPAPER: granted=true|SET_WALLPAPER: granted=true"; then
    fail "SET_WALLPAPER is not installed/granted for ${PACKAGE}."
fi
if printf '%s\n' "$PACKAGE_DUMP" | grep -qE "android.permission.(READ_MEDIA_IMAGES|READ_EXTERNAL_STORAGE|WRITE_EXTERNAL_STORAGE|INTERNET)"; then
    fail "Forbidden storage/media/INTERNET permission present in installed package."
fi
log "SET_WALLPAPER install grant verified; zero storage/media/INTERNET permissions."

# 5. Cold launch without permission: must not crash.
"$ADB" logcat -c
start_app
sleep 2
assert_no_pattern "FATAL EXCEPTION|AndroidRuntime.*(FATAL|Shutting down VM)|Process: ${PACKAGE}," \
    "FATAL EXCEPTION / AndroidRuntime crash"
assert_no_pattern "ANR in ${PACKAGE}" "ANR"
log "Cold launch without permission: zero FATAL EXCEPTION / AndroidRuntime crashes / ANR."

# 6. Grant WRITE_SECURE_SETTINGS, relaunch, and assert zero SecurityException/crash.
if ! "$ADB" shell pm grant "$PACKAGE" android.permission.WRITE_SECURE_SETTINGS; then
    fail "pm grant WRITE_SECURE_SETTINGS failed."
fi
"$ADB" shell am force-stop "$PACKAGE"
"$ADB" logcat -c
start_app
sleep 2
assert_no_pattern "SecurityException" "SecurityException after permission grant"
assert_no_pattern "FATAL EXCEPTION|AndroidRuntime.*(FATAL|Shutting down VM)|Process: ${PACKAGE}," \
    "FATAL EXCEPTION / AndroidRuntime crash after relaunch"
assert_no_pattern "ANR in ${PACKAGE}" "ANR after relaunch"
log "Relaunch with WRITE_SECURE_SETTINGS: zero SecurityException, zero crashes."

tap_ui_text() {
    local target_text="$1"
    local center=""
    for _ in 1 2 3 4 5 6 7 8 9 10 11 12 13 14 15 16 17 18 19 20; do
        if center="$(find_ui_center "$target_text")"; then
            break
        fi
        center=""
        "$ADB" shell input swipe 540 1800 540 600 300 >/dev/null 2>&1 || true
        sleep 1
    done
    if [[ -z "$center" ]]; then
        return 1
    fi
    local tap_x tap_y
    read -r tap_x tap_y <<< "$center"
    if (( tap_y > 2150 )); then
        "$ADB" shell input swipe 540 1600 540 1100 200 >/dev/null 2>&1 || true
        sleep 1
        if center="$(find_ui_center "$target_text")"; then
            read -r tap_x tap_y <<< "$center"
        fi
    fi
    "$ADB" shell input tap "$tap_x" "$tap_y"
    return 0
}

# 7. Apply Pure Monochrome preset first, then a procedural B&W wallpaper through
# the real UI and verify the active preset theme JSON survives the wallpaper apply.
"$ADB" shell input keyevent 4 >/dev/null 2>&1 || true
start_app
sleep 1
if ! tap_ui_text "Pure Monochrome"; then
    fail "Could not locate the Pure Monochrome preset in the live UI."
fi
sleep 2
THEME_BEFORE="$(read_theme_setting)"
if ! printf '%s\n' "$THEME_BEFORE" | grep -Eq 'color_source"[[:space:]]*:[[:space:]]*"preset"'; then
    fail "Applying Pure Monochrome did not write color_source=preset: ${THEME_BEFORE}"
fi
if ! tap_ui_text "Apply B&W Wallpaper"; then
    fail "Could not locate the Apply B&W Wallpaper control in the live UI."
fi
sleep 3
assert_no_pattern "FATAL EXCEPTION|AndroidRuntime.*(FATAL|Shutting down VM)|Process: ${PACKAGE}," \
    "FATAL EXCEPTION / AndroidRuntime crash after wallpaper apply"
assert_no_pattern "ANR in ${PACKAGE}" "ANR after wallpaper apply"
THEME_AFTER="$(read_theme_setting)"
if [[ "$THEME_BEFORE" != "$THEME_AFTER" ]]; then
    fail "Applying a wallpaper modified ${THEME_SETTING}: before=[${THEME_BEFORE}] after=[${THEME_AFTER}]"
fi
log "Procedural B&W wallpaper applied with zero crash; ${THEME_SETTING} preserved."

# 8. Restore the original theme setting (best effort) so the device is not left changed.
ORIGINAL_SETTING="$(cat "$BACKUP_FILE")"
if [[ "$ORIGINAL_SETTING" == "null" ]]; then
    "$ADB" shell settings delete secure "$THEME_SETTING" >/dev/null 2>&1 || true
else
    "$ADB" shell settings put secure "$THEME_SETTING" "$ORIGINAL_SETTING" >/dev/null 2>&1 || true
fi
log "Original ${THEME_SETTING} restore attempted from ${BACKUP_FILE}."

cat <<CHECKLIST

[MonoUI] On-device verification checklist:
  [ ] With a normal install, onboarding offers "Grant via Shizuku" (one on-screen permission prompt, no ADB); ADB remains under Advanced.
  [ ] OEM-specific Shizuku setup tips appear on HyperOS/ColorOS when applicable.
  [ ] Header shows the detected Android tier and OEM compatibility note appears when applicable.
  [ ] Tap "Pure Monochrome", "Stealth Dark", and "Muted Slate": theme styling updates; API 31-32 uses legacy accent_color, API 33 maps Monochrome to SPRITZ, API 34+ writes MONOCHROMATIC.
  [ ] Type an invalid hex value: red border + inline error appear, Apply is disabled; valid hex restores live preview.
  [ ] Toggle "Full-Screen Grayscale": icons, photos and album art render in grayscale.
  [ ] B&W Wallpaper Studio: Pick Photo (Photo Picker API 33+ / Open Document API 31-32), choose a filter, apply to Both/Home/Lock; procedural swatches apply with zero bundled image assets.
  [ ] B&W Icons: on API 31-32 the card explains themed icons require Android 13+; on API 33+ "Enable B&W Icons" is a best-effort Shizuku toggle and "Open Icon Style" opens the OEM-aware settings/wallpaper fallback.
  [ ] "Run Full B&W Setup" applies Monochrome + B&W wallpaper + B&W icons while skipping unsupported or Shizuku-unavailable steps.
  [ ] Add "Mono Theme" and "Full-Screen Grayscale" Quick Settings tiles; toggling from the lock screen asks to unlock first.
  [ ] Rotate the device and trigger a Monet-triggered recreation: hex/style, wallpaper filter/design/target, picked URI state and icon UI state survive.
  [ ] Tap "Reset to Default": original SystemUI theme returns and unrelated OEM keys remain.
  [ ] Original theme backup saved at: ${BACKUP_FILE}
      Manual restore (only when the backup value is not "null"):
        adb shell settings put secure ${THEME_SETTING} "\$(cat ${BACKUP_FILE})"
CHECKLIST
