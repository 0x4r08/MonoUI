#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd -- "${SCRIPT_DIR}/.." && pwd)"
APK="${ROOT_DIR}/app/build/outputs/apk/release/app-release.apk"
BACKUP_FILE="${ROOT_DIR}/backup_moto_theme.txt"
PACKAGE="com.monoui.app"
COMPONENT="${PACKAGE}/.MainActivity"
THEME_SETTING="theme_customization_overlay_packages"
ADB="${ADB:-adb}"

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

# 1. ADB connection check.
command -v "$ADB" >/dev/null 2>&1 \
    || fail "adb not found. Install Android platform-tools or set ADB=/path/to/adb."
if ! "$ADB" get-state >/dev/null 2>&1; then
    fail "No ADB device connected or authorized. Connect the Moto G37 Power and allow USB debugging."
fi
log "ADB device connected: $("$ADB" get-state | tr -d '\r')"

if [[ ! -f "$APK" ]]; then
    fail "Release APK missing: ${APK}. Run ./gradlew assembleRelease first."
fi

# 2. Back up the original Motorola theme setting (may legitimately be "null").
"$ADB" shell settings get secure "$THEME_SETTING" | tr -d '\r' > "$BACKUP_FILE"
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

# 4. Cold launch without permission: must not crash.
"$ADB" logcat -c
start_app
sleep 2
assert_no_pattern "FATAL EXCEPTION|AndroidRuntime.*(FATAL|Shutting down VM)|Process: ${PACKAGE}," \
    "FATAL EXCEPTION / AndroidRuntime crash"
log "Cold launch without permission: zero FATAL EXCEPTION / AndroidRuntime crashes."

# 5. Grant WRITE_SECURE_SETTINGS, relaunch, and assert zero SecurityException.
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
log "Relaunch with WRITE_SECURE_SETTINGS: zero SecurityException, zero crashes."

cat <<CHECKLIST

[MonoUI] On-device verification checklist:
  [ ] With a normal install, onboarding offers "Grant via Shizuku" (one on-screen permission prompt, no ADB); ADB remains under Advanced.
  [ ] Header status pill shows MONO ON / MONO OFF and updates after each change.
  [ ] Tap "Pure Monochrome", "Stealth Dark", and "Muted Slate": Quick Settings and Settings switches adopt the palette.
  [ ] Type an invalid hex value: red border + inline error appear, Apply is disabled; valid hex restores live preview.
  [ ] Toggle "Full-Screen Grayscale": icons, photos and album art render in grayscale.
  [ ] Add "Mono Theme" and "Full-Screen Grayscale" Quick Settings tiles; toggling from the lock screen asks to unlock first.
  [ ] Tap "Reset to Default": original SystemUI theme returns and unrelated Motorola keys remain.
  [ ] Original theme backup saved at: ${BACKUP_FILE}
      Manual restore (only when the backup value is not "null"):
        adb shell settings put secure ${THEME_SETTING} "\$(cat ${BACKUP_FILE})"
CHECKLIST
