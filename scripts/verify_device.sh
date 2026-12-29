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
VIEW_W=0
VIEW_H=0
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
        "$ADB" logcat -d --pid="$pid" -v brief
    else
        "$ADB" logcat -d -v brief
    fi
}

assert_no_pattern() {
    local pattern="$1"
    local description="$2"
    local log_text=""
    if ! log_text="$(app_logcat)"; then
        fail "Failed to capture logcat while checking ${description}."
    fi
    if grep -E "$pattern" <<<"$log_text" >/dev/null 2>&1; then
        printf '[MonoUI] ERROR: %s found in logcat:\n' "$description" >&2
        grep -E "$pattern" <<<"$log_text" >&2 || true
        exit 1
    fi
}

start_app() {
    local output=""
    output="$("$ADB" shell am start -W -n "$COMPONENT" 2>&1 | tr -d '\r')"
    if grep -qE '^Error' <<<"$output"; then
        fail "Failed to launch ${COMPONENT}: ${output}"
    fi
}

dump_contains_granted() {
    local perm="$1"
    local dump="$2"
    grep -qE "android\.permission\.${perm}: granted=true" <<<"$dump"
}

dump_contains_forbidden() {
    local dump="$1"
    grep -qE "android\.permission\.(READ_MEDIA_IMAGES|READ_EXTERNAL_STORAGE|WRITE_EXTERNAL_STORAGE|INTERNET)" \
        <<<"$dump"
}

theme_setting_matches_tier() {
    local json="$1"
    local sdk="$2"
    if ! grep -Eq 'android\.theme\.customization\.color_source"[[:space:]]*:[[:space:]]*"preset"' \
            <<<"$json"; then
        return 1
    fi
    if (( sdk >= 34 )); then
        grep -Eq 'android\.theme\.customization\.theme_style"[[:space:]]*:[[:space:]]*"MONOCHROMATIC"' \
            <<<"$json" || return 1
        if grep -q 'android\.theme\.customization\.accent_color' <<<"$json"; then
            return 1
        fi
        return 0
    elif (( sdk == 33 )); then
        grep -Eq 'android\.theme\.customization\.theme_style"[[:space:]]*:[[:space:]]*"SPRITZ"' \
            <<<"$json" || return 1
        grep -Eq 'android\.theme\.customization\.system_palette"[[:space:]]*:[[:space:]]*"FFFFFF"' \
            <<<"$json" || return 1
        if grep -q 'android\.theme\.customization\.accent_color' <<<"$json"; then
            return 1
        fi
        return 0
    fi
    grep -Eq 'android\.theme\.customization\.system_palette"[[:space:]]*:[[:space:]]*"FFFFFF"' \
        <<<"$json" || return 1
    grep -Eq 'android\.theme\.customization\.accent_color"[[:space:]]*:[[:space:]]*"FFFFFF"' \
        <<<"$json" || return 1
    if grep -q 'android\.theme\.customization\.theme_style' <<<"$json"; then
        return 1
    fi
    return 0
}

read_theme_setting() {
    "$ADB" shell settings get secure "$THEME_SETTING" | tr -d '\r'
}

permission_is_granted() {
    local perm="$1"
    local dump=""
    if ! dump="$("$ADB" shell dumpsys package "$PACKAGE" 2>/dev/null | tr -d '\r')"; then
        fail "Could not read package dump to verify ${perm}."
    fi
    if [[ -z "$dump" ]]; then
        fail "Empty package dump while verifying ${perm}."
    fi
    dump_contains_granted "$perm" "$dump"
}

wallpaper_state_signature() {
    local dump=""
    if ! dump="$("$ADB" shell dumpsys wallpaper 2>/dev/null | tr -d '\r')"; then
        return 1
    fi
    if [[ -z "$dump" ]]; then
        return 1
    fi
    local signature=""
    signature="$(grep -m 12 -E '^(System|Lock) wallpaper state:|^ User 0: id=' \
        <<<"$dump" || true)"
    if [[ -z "$signature" ]]; then
        return 1
    fi
    printf '%s\n' "$signature"
}

# Prints "x y" for the center of a visible, enabled UI node matching the given text.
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
    if node.attrib.get("enabled") == "false":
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

read_viewport() {
    local xml_path="/sdcard/monoui-window.xml"
    local host_xml="${QA_DIR}/window.xml"
    if "$ADB" shell uiautomator dump "$xml_path" >/dev/null 2>&1 \
            && "$ADB" exec-out cat "$xml_path" > "$host_xml" 2>/dev/null; then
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
    fi
    local wm_out=""
    local size_line=""
    local size=""
    wm_out="$("$ADB" shell wm size 2>/dev/null | tr -d '\r' || true)"
    size_line="$(grep -E 'Override size:' <<<"$wm_out" | tail -1 || true)"
    if [[ -z "$size_line" ]]; then
        size_line="$(grep -E 'Physical size:' <<<"$wm_out" | tail -1 || true)"
    fi
    size="${size_line##*: }"
    if [[ "$size" =~ ^[0-9]+x[0-9]+$ ]]; then
        printf '%s %s\n' "${size%x*}" "${size#*x}"
        return 0
    fi
    return 1
}

tap_ui_text() {
    local target_text="$1"
    local center=""
    if (( VIEW_W <= 0 || VIEW_H <= 0 )); then
        return 1
    fi
    local swipe_x=$(( VIEW_W / 2 ))
    local swipe_up_start=$(( VIEW_H * 3 / 4 ))
    local swipe_up_end=$(( VIEW_H / 4 ))
    local nudge_start=$(( VIEW_H * 2 / 3 ))
    local nudge_end=$(( VIEW_H * 11 / 20 ))
    local small_swipe_limit=$(( VIEW_H * 9 / 10 ))
    for _ in 1 2 3 4 5 6 7 8 9 10 11 12 13 14 15 16 17 18 19 20; do
        if center="$(find_ui_center "$target_text")"; then
            break
        fi
        center=""
        "$ADB" shell input swipe "$swipe_x" "$swipe_up_start" "$swipe_x" "$swipe_up_end" 300 \
            >/dev/null 2>&1 || true
        sleep 1
    done
    if [[ -z "$center" ]]; then
        return 1
    fi
    local tap_x tap_y
    read -r tap_x tap_y <<< "$center"
    if (( tap_y > small_swipe_limit )); then
        "$ADB" shell input swipe "$swipe_x" "$nudge_start" "$swipe_x" "$nudge_end" 200 \
            >/dev/null 2>&1 || true
        sleep 1
        if center="$(find_ui_center "$target_text")"; then
            read -r tap_x tap_y <<< "$center"
        fi
    fi
    "$ADB" shell input tap "$tap_x" "$tap_y"
    return 0
}

run_self_test() {
    local big_granted=""
    local big_forbidden=""
    local big_clean=""
    big_granted="$(python3 - "$PACKAGE" <<'PY'
import sys
print("android.permission.SET_WALLPAPER: granted=true")
filler = "  requested permission filler " + "x" * 80
for _ in range(3000):
    print(filler)
print("package=" + sys.argv[1])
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

    local api33_valid='{"android.theme.customization.system_palette":"FFFFFF","android.theme.customization.color_source":"preset","android.theme.customization.theme_style":"SPRITZ","_applied_timestamp":1}'
    local api33_accent='{"android.theme.customization.system_palette":"FFFFFF","android.theme.customization.accent_color":"FFFFFF","android.theme.customization.color_source":"preset","android.theme.customization.theme_style":"SPRITZ","_applied_timestamp":1}'
    local api33_no_palette='{"android.theme.customization.color_source":"preset","android.theme.customization.theme_style":"SPRITZ","_applied_timestamp":1}'
    local api33_wrong_style='{"android.theme.customization.system_palette":"FFFFFF","android.theme.customization.color_source":"preset","android.theme.customization.theme_style":"MONOCHROMATIC","_applied_timestamp":1}'
    if ! theme_setting_matches_tier "$api33_valid" 33; then
        fail "self-test: valid API 33 theme JSON rejected."
    fi
    if theme_setting_matches_tier "$api33_accent" 33; then
        fail "self-test: API 33 JSON retaining accent_color accepted."
    fi
    if theme_setting_matches_tier "$api33_no_palette" 33; then
        fail "self-test: API 33 JSON without system_palette accepted."
    fi
    if theme_setting_matches_tier "$api33_wrong_style" 33; then
        fail "self-test: API 33 JSON with wrong theme_style accepted."
    fi

    local api31_valid='{"android.theme.customization.system_palette":"FFFFFF","android.theme.customization.accent_color":"FFFFFF","android.theme.customization.color_source":"preset","_applied_timestamp":1}'
    local api31_style='{"android.theme.customization.system_palette":"FFFFFF","android.theme.customization.accent_color":"FFFFFF","android.theme.customization.theme_style":"TONAL_SPOT","android.theme.customization.color_source":"preset","_applied_timestamp":1}'
    local api34_valid='{"android.theme.customization.system_palette":"FFFFFF","android.theme.customization.color_source":"preset","android.theme.customization.theme_style":"MONOCHROMATIC","_applied_timestamp":1}'
    local api34_accent='{"android.theme.customization.system_palette":"FFFFFF","android.theme.customization.accent_color":"FFFFFF","android.theme.customization.color_source":"preset","android.theme.customization.theme_style":"MONOCHROMATIC","_applied_timestamp":1}'
    if ! theme_setting_matches_tier "$api31_valid" 31; then
        fail "self-test: valid API 31 theme JSON rejected."
    fi
    if theme_setting_matches_tier "$api31_style" 31; then
        fail "self-test: API 31 JSON with theme_style accepted."
    fi
    if ! theme_setting_matches_tier "$api34_valid" 34; then
        fail "self-test: valid API 34 theme JSON rejected."
    fi
    if theme_setting_matches_tier "$api34_accent" 34; then
        fail "self-test: API 34 JSON retaining accent_color accepted."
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
if ! read_theme_setting > "$BACKUP_FILE"; then
    fail "Failed to read original ${THEME_SETTING}."
fi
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
if ! permission_is_granted "SET_WALLPAPER"; then
    fail "SET_WALLPAPER is not installed/granted for ${PACKAGE}."
fi
if ! PACKAGE_DUMP="$("$ADB" shell dumpsys package "$PACKAGE" 2>/dev/null | tr -d '\r')"; then
    fail "Could not read package dump for ${PACKAGE}."
fi
if dump_contains_forbidden "$PACKAGE_DUMP"; then
    fail "Forbidden storage/media/INTERNET permission present in installed package."
fi
log "SET_WALLPAPER install grant verified; zero storage/media/INTERNET permissions."

# 5. Cold launch WITHOUT WRITE_SECURE_SETTINGS (revoke first if a prior run granted it): must not crash.
"$ADB" shell pm revoke "$PACKAGE" android.permission.WRITE_SECURE_SETTINGS >/dev/null 2>&1 || true
if permission_is_granted "WRITE_SECURE_SETTINGS"; then
    fail "WRITE_SECURE_SETTINGS is still granted before the permission-less cold launch."
fi
log "Verified WRITE_SECURE_SETTINGS is not granted before cold launch."
"$ADB" logcat -c
start_app
sleep 2
assert_no_pattern "FATAL EXCEPTION|AndroidRuntime.*(FATAL|Shutting down VM)|Process: ${PACKAGE}," \
    "FATAL EXCEPTION / AndroidRuntime crash"
assert_no_pattern "ANR in ${PACKAGE}" "ANR"
log "Cold launch without permission: zero FATAL EXCEPTION / AndroidRuntime crashes / ANR."

# 6. Grant WRITE_SECURE_SETTINGS, verify grant, relaunch, and assert zero SecurityException/crash.
if ! "$ADB" shell pm grant "$PACKAGE" android.permission.WRITE_SECURE_SETTINGS; then
    fail "pm grant WRITE_SECURE_SETTINGS failed."
fi
if ! permission_is_granted "WRITE_SECURE_SETTINGS"; then
    fail "WRITE_SECURE_SETTINGS grant not reflected in package dump."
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

# 7. Apply Pure Monochrome preset first, then a procedural B&W wallpaper through the
# real UI and verify the active preset theme JSON and wallpaper state.
"$ADB" shell input keyevent 4 >/dev/null 2>&1 || true
start_app
sleep 1
if ! VIEWPORT="$(read_viewport)"; then
    fail "Could not determine current viewport bounds from the live UI."
fi
read -r VIEW_W VIEW_H <<< "$VIEWPORT"
if (( VIEW_W <= 0 || VIEW_H <= 0 )); then
    fail "Invalid viewport bounds: ${VIEW_W}x${VIEW_H}."
fi
if ! tap_ui_text "Pure Monochrome"; then
    fail "Could not locate the Pure Monochrome preset in the live UI."
fi
sleep 2
THEME_BEFORE="$(read_theme_setting)"
if ! theme_setting_matches_tier "$THEME_BEFORE" "$DEVICE_SDK"; then
    fail "Pure Monochrome preset JSON did not match the API ${DEVICE_SDK} tier contract: ${THEME_BEFORE}"
fi
WALL_STATE_BEFORE="$(wallpaper_state_signature)" \
    || fail "Could not read wallpaper state before applying the procedural wallpaper."
if ! tap_ui_text "Apply B&W Wallpaper"; then
    fail "Could not locate the Apply B&W Wallpaper control in the live UI."
fi
WALL_STATE_AFTER=""
WALLPAPER_CHANGED=0
for _ in 1 2 3 4 5 6 7 8; do
    sleep 1
    if ! WALL_STATE_AFTER="$(wallpaper_state_signature)"; then
        fail "Could not read wallpaper state after applying the procedural wallpaper."
    fi
    if [[ "$WALL_STATE_AFTER" != "$WALL_STATE_BEFORE" ]]; then
        WALLPAPER_CHANGED=1
        break
    fi
done
if (( WALLPAPER_CHANGED == 0 )); then
    fail "Wallpaper state did not change after tapping Apply B&W Wallpaper."
fi
assert_no_pattern "FATAL EXCEPTION|AndroidRuntime.*(FATAL|Shutting down VM)|Process: ${PACKAGE}," \
    "FATAL EXCEPTION / AndroidRuntime crash after wallpaper apply"
assert_no_pattern "ANR in ${PACKAGE}" "ANR after wallpaper apply"
THEME_AFTER="$(read_theme_setting)"
if [[ "$THEME_BEFORE" != "$THEME_AFTER" ]]; then
    fail "Applying a wallpaper modified ${THEME_SETTING}: before=[${THEME_BEFORE}] after=[${THEME_AFTER}]"
fi
log "Procedural B&W wallpaper applied (state changed) with zero crash; ${THEME_SETTING} preserved."

# 8. Restore the original theme setting with remote-shell-safe quoting and verify readback.
ORIGINAL_SETTING="$(cat "$BACKUP_FILE")"
if [[ "$ORIGINAL_SETTING" == "null" ]]; then
    if ! "$ADB" shell settings delete secure "$THEME_SETTING" >/dev/null 2>&1; then
        fail "Failed to delete ${THEME_SETTING} while restoring factory null."
    fi
else
    REMOTE_BACKUP="/data/local/tmp/monoui-theme-backup.json"
    if ! "$ADB" push "$BACKUP_FILE" "$REMOTE_BACKUP" >/dev/null; then
        fail "Failed to push theme backup for safe restore."
    fi
    if ! "$ADB" shell "settings put secure ${THEME_SETTING} \"\$(cat ${REMOTE_BACKUP})\"" \
            >/dev/null 2>&1; then
        "$ADB" shell rm -f "$REMOTE_BACKUP" >/dev/null 2>&1 || true
        fail "Failed to restore ${THEME_SETTING} with remote-shell-safe quoting."
    fi
    "$ADB" shell rm -f "$REMOTE_BACKUP" >/dev/null 2>&1 || true
fi
if ! RESTORED_SETTING="$(read_theme_setting)"; then
    fail "Failed to read back ${THEME_SETTING} after restore."
fi
if [[ "$RESTORED_SETTING" != "$ORIGINAL_SETTING" ]]; then
    fail "Restore mismatch for ${THEME_SETTING}: expected=[${ORIGINAL_SETTING}] got=[${RESTORED_SETTING}]"
fi
log "Original ${THEME_SETTING} restored and read-back verified."

MANUAL_RESTORE_CMD="adb shell \"settings put secure ${THEME_SETTING} \\\"\\\$(cat /data/local/tmp/monoui-theme-backup.json)\\\"\""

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
        adb push "${BACKUP_FILE}" /data/local/tmp/monoui-theme-backup.json
        ${MANUAL_RESTORE_CMD}
        adb shell rm -f /data/local/tmp/monoui-theme-backup.json
CHECKLIST
