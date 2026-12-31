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

CONTENT_COLUMN_CAP_DP=600

api_sdk_at_least() {
    local sdk="${1:-}"
    local floor="${2:-}"
    if [[ ! "$sdk" =~ ^[0-9]+$ || ! "$floor" =~ ^[0-9]+$ ]]; then
        return 1
    fi
    (( sdk >= floor ))
}

api_supported() {
    api_sdk_at_least "${1:-}" 31
}

api_supports_photo_picker() {
    api_sdk_at_least "${1:-}" 33
}

api_supports_native_monochrome() {
    api_sdk_at_least "${1:-}" 33
}

api_supports_predictive_back() {
    api_sdk_at_least "${1:-}" 33
}

api_supports_render_blur() {
    api_sdk_at_least "${1:-}" 31
}

api_supports_app_category() {
    api_sdk_at_least "${1:-}" 26
}

api_requires_edge_to_edge() {
    local sdk="${1:-}"
    local target="${2:-}"
    api_sdk_at_least "$sdk" 35 && api_sdk_at_least "$target" 35
}

api_requires_large_screen_resizability() {
    local sdk="${1:-}"
    local target="${2:-}"
    api_sdk_at_least "$sdk" 36 && api_sdk_at_least "$target" 36
}

content_cap_dp() {
    printf '%s\n' "$CONTENT_COLUMN_CAP_DP"
}

dump_contains_granted() {
    local perm="$1"
    local dump="$2"
    text_matches "android\\.permission\\.${perm}: granted=true" "$dump"
}

FORBIDDEN_PERMISSION_REGEX='android\.permission\.(INTERNET|WRITE_SECURE_SETTINGS|QUERY_ALL_PACKAGES|BIND_ACCESSIBILITY_SERVICE|BIND_NOTIFICATION_LISTENER_SERVICE|SCHEDULE_EXACT_ALARM|ACCESS_COARSE_LOCATION|ACCESS_FINE_LOCATION|READ_MEDIA_IMAGES|READ_EXTERNAL_STORAGE|WRITE_EXTERNAL_STORAGE|REQUEST_DELETE_PACKAGES|RECEIVE_BOOT_COMPLETED|FOREGROUND_SERVICE[^:[:space:]]*)|moe\.shizuku\.manager\.permission\.API_V23'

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

ensure_ui_helper() {
    local helper="${QA_DIR}/ui_helper.py"
    if [[ -f "$helper" ]]; then
        return 0
    fi
    cat > "$helper" <<'PY'
import re
import struct
import sys
import xml.etree.ElementTree as ET
import zlib


def parse_nodes(path):
    try:
        root = ET.parse(path).getroot()
    except Exception:
        return []
    nodes = []
    for node in root.iter("node"):
        match = re.match(r"\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]",
                         node.attrib.get("bounds", ""))
        if not match:
            continue
        x1, y1, x2, y2 = (int(value) for value in match.groups())
        nodes.append({
            "class": node.attrib.get("class", "") or "",
            "text": node.attrib.get("text", "") or "",
            "desc": node.attrib.get("content-desc", "") or "",
            "clickable": node.attrib.get("clickable", "false") == "true",
            "x1": x1, "y1": y1, "x2": x2, "y2": y2,
        })
    return nodes


def onscreen(nodes, width, height):
    result = []
    for node in nodes:
        if node["x2"] <= node["x1"] or node["y2"] <= node["y1"]:
            continue
        cx = (node["x1"] + node["x2"]) // 2
        cy = (node["y1"] + node["y2"]) // 2
        if 0 <= cx < width and 0 <= cy < height:
            result.append(node)
    return result


def center(node):
    return (node["x1"] + node["x2"]) // 2, (node["y1"] + node["y2"]) // 2


def matches(node, mode, value):
    if mode == "text":
        return node["text"] == value
    if mode == "desc":
        return node["desc"] == value
    if mode == "contains":
        low = value.lower()
        return low in (node["text"] + " " + node["desc"]).lower()
    if mode == "class":
        return value in node["class"]
    if mode == "clickable":
        return node["clickable"]
    if mode == "edittext":
        return "EditText" in node["class"]
    return False


def load_png(path):
    data = open(path, "rb").read()
    if data[:8] != b"\x89PNG\r\n\x1a\n":
        raise ValueError("not a PNG")
    pos = 8
    idat = b""
    width = height = depth = color_type = interlace = 0
    while pos + 8 <= len(data):
        length = struct.unpack(">I", data[pos:pos + 4])[0]
        ctype = data[pos + 4:pos + 8]
        chunk = data[pos + 8:pos + 8 + length]
        pos += 12 + length
        if ctype == b"IHDR":
            width, height, depth, color_type, _, _, interlace = struct.unpack(
                ">IIBBBBB", chunk)
        elif ctype == b"IDAT":
            idat += chunk
        elif ctype == b"IEND":
            break
    if depth != 8 or interlace != 0 or color_type not in (2, 6):
        raise ValueError("unsupported PNG format")
    bpp = 4 if color_type == 6 else 3
    stride = width * bpp
    raw = zlib.decompress(idat)
    rows = []
    prev = bytearray(stride)
    index = 0
    for _ in range(height):
        if index >= len(raw):
            break
        filter_type = raw[index]
        index += 1
        line = bytearray(raw[index:index + stride])
        index += stride
        if filter_type == 1:
            for i in range(bpp, stride):
                line[i] = (line[i] + line[i - bpp]) & 0xFF
        elif filter_type == 2:
            for i in range(stride):
                line[i] = (line[i] + prev[i]) & 0xFF
        elif filter_type == 3:
            for i in range(stride):
                left = line[i - bpp] if i >= bpp else 0
                line[i] = (line[i] + ((left + prev[i]) >> 1)) & 0xFF
        elif filter_type == 4:
            for i in range(stride):
                a = line[i - bpp] if i >= bpp else 0
                b = prev[i]
                c = prev[i - bpp] if i >= bpp else 0
                p = a + b - c
                pa = abs(p - a)
                pb = abs(p - b)
                pc = abs(p - c)
                pr = a if (pa <= pb and pa <= pc) else (b if pb <= pc else c)
                line[i] = (line[i] + pr) & 0xFF
        rows.append(line)
        prev = line
    return width, height, bpp, rows


def png_check(png_path, xml_path, width, height):
    nodes = [n for n in onscreen(parse_nodes(xml_path), width, height)
             if "ImageView" in n["class"]]
    boxes = []
    for node in sorted(nodes, key=lambda n: (n["y1"], n["x1"])):
        if node["x2"] - node["x1"] >= 30 and node["y2"] - node["y1"] >= 30:
            boxes.append((node["x1"], node["y1"], node["x2"], node["y2"]))
    boxes = boxes[:3]
    if not boxes:
        print("no icon ImageView nodes found")
        return 1
    iw, ih, bpp, rows = load_png(png_path)
    ok_all = True
    for x1, y1, x2, y2 in boxes:
        x1 = max(0, min(iw - 1, x1))
        y1 = max(0, min(ih - 1, y1))
        x2 = max(x1 + 1, min(iw, x2))
        y2 = max(y1 + 1, min(ih, y2))
        # Sample the local background just outside the icon (wallpaper + scrim)
        # so the proof works on both dark and light wallpapers.
        bg_samples = []
        for sx, sy in ((x1 - 5, (y1 + y2) // 2), (x2 + 5, (y1 + y2) // 2),
                       ((x1 + x2) // 2, y1 - 5), ((x1 + x2) // 2, y2 + 5)):
            if 0 <= sx < iw and 0 <= sy < ih:
                row = rows[sy]
                offset = sx * bpp
                r, g, b = row[offset], row[offset + 1], row[offset + 2]
                bg_samples.append((r * 299 + g * 587 + b * 114) // 1000)
        bg_lum = sum(bg_samples) // max(1, len(bg_samples))
        bg_dark_ceiling = max(64, bg_lum + 45)
        glyph_floor = max(190, bg_lum + 50)
        bright = 0
        background_like = 0
        total = 0
        for yy in range(y1, y2):
            row = rows[yy]
            offset = x1 * bpp
            for _ in range(x1, x2):
                r = row[offset]
                g = row[offset + 1]
                b = row[offset + 2]
                offset += bpp
                lum = (r * 299 + g * 587 + b * 114) // 1000
                total += 1
                if lum >= glyph_floor:
                    bright += 1
                if lum <= bg_dark_ceiling:
                    background_like += 1
        bw = x2 - x1
        bh = y2 - y1
        csize = max(2, min(bw, bh) // 8)
        corner_background_like = 0
        corner_total = 0
        for cx, cy in ((x1, y1), (x2 - csize, y1), (x1, y2 - csize),
                       (x2 - csize, y2 - csize)):
            for yy in range(max(0, cy), min(ih, cy + csize)):
                row = rows[yy]
                offset = max(0, cx) * bpp
                for _ in range(max(0, cx), min(iw, cx + csize)):
                    r = row[offset]
                    g = row[offset + 1]
                    b = row[offset + 2]
                    offset += bpp
                    corner_total += 1
                    lum = (r * 299 + g * 587 + b * 114) // 1000
                    if lum <= bg_dark_ceiling:
                        corner_background_like += 1
        bg_ratio = background_like / max(1, total)
        corner_ratio = corner_background_like / max(1, corner_total)
        passed = bright >= 30 and corner_ratio >= 0.75 and bg_ratio >= 0.10
        print("icon=[%d,%d][%d,%d] bright=%d bgLum=%d bgRatio=%.3f cornerBg=%.3f pass=%s"
              % (x1, y1, x2, y2, bright, bg_lum, bg_ratio, corner_ratio, passed))
        if not passed:
            ok_all = False
    return 0 if ok_all else 1


def main():
    command = sys.argv[1]
    if command == "tap":
        xml, width, height = sys.argv[2], int(sys.argv[3]), int(sys.argv[4])
        mode, value = sys.argv[5], sys.argv[6]
        index = int(sys.argv[7]) if len(sys.argv) > 7 else 0
        matched = [n for n in onscreen(parse_nodes(xml), width, height)
                   if matches(n, mode, value)]
        matched.sort(key=lambda n: (n["y1"], n["x1"]))
        if index >= len(matched):
            return 1
        x, y = center(matched[index])
        print(x, y)
        return 0
    if command == "exists":
        xml, width, height = sys.argv[2], int(sys.argv[3]), int(sys.argv[4])
        mode, value = sys.argv[5], sys.argv[6]
        for node in onscreen(parse_nodes(xml), width, height):
            if matches(node, mode, value):
                print("1")
                return 0
        print("0")
        return 0
    if command == "text_in":
        xml, width, height = sys.argv[2], int(sys.argv[3]), int(sys.argv[4])
        needle = sys.argv[5].lower()
        for node in onscreen(parse_nodes(xml), width, height):
            if needle in (node["text"] + " " + node["desc"]).lower():
                print("1")
                return 0
        print("0")
        return 0
    if command == "tab_tap":
        xml, width, height = sys.argv[2], int(sys.argv[3]), int(sys.argv[4])
        label = sys.argv[5]
        nodes = parse_nodes(xml)
        visible = onscreen(nodes, width, height)
        for node in visible:
            if node["desc"] == "Category tab " + label or node["text"] == label:
                x, y = center(node)
                print("TAP", x, y)
                return 0
        tab_y = None
        for node in nodes:
            if node["desc"].startswith("Category tab") or node["text"] == "All":
                cy = (node["y1"] + node["y2"]) // 2
                if 0 < cy < height:
                    tab_y = cy
                    break
        if tab_y is None:
            return 1
        print("SCROLL", tab_y)
        return 0
    if command == "edit_tap":
        xml, width, height = sys.argv[2], int(sys.argv[3]), int(sys.argv[4])
        index = int(sys.argv[5])
        edits = [n for n in onscreen(parse_nodes(xml), width, height)
                 if "EditText" in n["class"]]
        edits.sort(key=lambda n: (n["y1"], n["x1"]))
        if index >= len(edits):
            return 1
        x, y = center(edits[index])
        print(x, y)
        return 0
    if command == "count_desc":
        xml, width, height = sys.argv[2], int(sys.argv[3]), int(sys.argv[4])
        desc = sys.argv[5]
        count = len([n for n in onscreen(parse_nodes(xml), width, height)
                     if n["desc"] == desc])
        print(count)
        return 0
    if command == "pick_provider":
        xml, width, height = sys.argv[2], int(sys.argv[3]), int(sys.argv[4])
        nodes = [n for n in onscreen(parse_nodes(xml), width, height)
                 if "TextView" in n["class"] and n["text"].strip()]
        excluded = {"Add widget", "Cancel", "Widgets", "+ Add Widget", "+ Stack",
                    "Widget stack"}
        candidates = [n for n in nodes if n["text"].strip() not in excluded]
        preferred = [n for n in candidates if "clock" in n["text"].lower()]
        pool = preferred if preferred else candidates
        if not pool:
            return 1
        pool.sort(key=lambda n: (n["y1"], n["x1"]))
        x, y = center(pool[0])
        print(x, y)
        return 0
    if command == "consent_action":
        xml, width, height = sys.argv[2], int(sys.argv[3]), int(sys.argv[4])
        skip_check = len(sys.argv) > 5 and sys.argv[5] == "button"
        nodes = onscreen(parse_nodes(xml), width, height)
        if not skip_check:
            for node in nodes:
                text = (node["text"] + " " + node["desc"]).lower()
                if "always allow" in text:
                    x, y = center(node)
                    print("CHECK", x, y)
                    return 0
        for node in nodes:
            text = node["text"].strip().lower()
            if text in ("create", "allow", "allow access", "bind", "ok"):
                x, y = center(node)
                print("TAP", x, y)
                return 0
        print("NONE")
        return 0
    if command == "png_check":
        return png_check(sys.argv[2], sys.argv[3], int(sys.argv[4]), int(sys.argv[5]))
    return 2


if __name__ == "__main__":
    sys.exit(main())
PY
}

ui_helper() {
    ensure_ui_helper
    python3 -B "${QA_DIR}/ui_helper.py" "$@"
}

ui_text_in() {
    local xml="$1"
    local needle="$2"
    local found=""
    found="$(ui_helper text_in "$xml" "$VIEW_W" "$VIEW_H" "$needle" 2>/dev/null || true)"
    [[ "$found" == "1" ]]
}

ui_tap_match() {
    local mode="$1"
    local value="$2"
    local index="${3:-0}"
    local xml=""
    xml="$(check_dump_ui)" || return 1
    local xy=""
    xy="$(ui_helper tap "$xml" "$VIEW_W" "$VIEW_H" "$mode" "$value" "$index" 2>/dev/null)" || return 1
    local tap_x tap_y
    read -r tap_x tap_y <<<"$xy"
    "$ADB" shell input tap "$tap_x" "$tap_y" >/dev/null 2>&1 || return 1
    sleep 0.5
    return 0
}

ui_type_edit() {
    local edit_index="$1"
    local value="$2"
    local xml=""
    xml="$(check_dump_ui)" || return 1
    local xy=""
    xy="$(ui_helper edit_tap "$xml" "$VIEW_W" "$VIEW_H" "$edit_index" 2>/dev/null)" || return 1
    local tap_x tap_y
    read -r tap_x tap_y <<<"$xy"
    "$ADB" shell input tap "$tap_x" "$tap_y" >/dev/null 2>&1 || return 1
    sleep 0.3
    "$ADB" shell input text "$value" >/dev/null 2>&1 || return 1
    sleep 0.3
    return 0
}

tap_category_tab() {
    local label="$1"
    local attempt=0
    while (( attempt < 8 )); do
        local xml=""
        xml="$(check_dump_ui)" || return 1
        local action=""
        action="$(ui_helper tab_tap "$xml" "$VIEW_W" "$VIEW_H" "$label" 2>/dev/null)" || return 1
        local kind="" px="" py=""
        read -r kind px py <<<"$action"
        if [[ "$kind" == "TAP" ]]; then
            "$ADB" shell input tap "$px" "$py" >/dev/null 2>&1 || return 1
            sleep 0.8
            return 0
        fi
        if (( attempt < 3 )); then
            local start_x=$(( VIEW_W * 85 / 100 ))
            local end_x=$(( VIEW_W * 15 / 100 ))
            "$ADB" shell input swipe "$start_x" "$px" "$end_x" "$px" 300 \
                >/dev/null 2>&1 || true
        else
            local start_x=$(( VIEW_W * 15 / 100 ))
            local end_x=$(( VIEW_W * 85 / 100 ))
            "$ADB" shell input swipe "$start_x" "$px" "$end_x" "$px" 300 \
                >/dev/null 2>&1 || true
        fi
        sleep 0.8
        attempt=$(( attempt + 1 ))
    done
    return 1
}

verify_frameless_icons() {
    local xml=""
    if ! xml="$(check_dump_ui)"; then
        fail "Could not dump App Page hierarchy for frameless icon check."
    fi
    local shot="${QA_DIR}/frameless-apppage.png"
    "$ADB" exec-out screencap -p > "$shot" 2>/dev/null \
        || fail "Could not capture screenshot for frameless icon check."
    local result=""
    result="$(ui_helper png_check "$shot" "$xml" "$VIEW_W" "$VIEW_H" 2>&1)" \
        || fail "Frameless icon pixel proof failed: ${result}"
    log "Frameless icon pixel proof (App Page): ${result//$'\n'/ | }"
}

pin_dialog_coords() {
    local xml="$1"
    local which="$2"
    if [[ "$which" == "edit0" ]]; then
        ui_helper edit_tap "$xml" "$VIEW_W" "$VIEW_H" 0 2>/dev/null
        return $?
    fi
    if [[ "$which" == "edit1" ]]; then
        ui_helper edit_tap "$xml" "$VIEW_W" "$VIEW_H" 1 2>/dev/null
        return $?
    fi
    ui_helper tap "$xml" "$VIEW_W" "$VIEW_H" text "$which" 0 2>/dev/null
}

leave_and_reopen_app_page_for_pin() {
    # Back from App Page -> Home locks Hidden tab; swipe up empty center -> App Page.
    "$ADB" shell input keyevent 4 >/dev/null 2>&1 || true
    sleep 0.6
    "$ADB" shell input swipe "$(( VIEW_W / 2 ))" "$(( VIEW_H * 55 / 100 ))" \
        "$(( VIEW_W / 2 ))" "$(( VIEW_H * 15 / 100 ))" 300 >/dev/null 2>&1 || true
    sleep 0.8
}

verify_pin_flow() {
    if ! tap_category_tab "Hidden"; then
        fail "Could not reach Hidden Apps tab for PIN verification."
    fi
    sleep 0.5
    local xml=""
    xml="$(check_dump_ui)" || fail "Could not dump Hidden Apps PIN dialog."
    if ui_text_in "$xml" "Set Hidden Apps PIN"; then
        local e0="" e1="" set_xy=""
        e0="$(pin_dialog_coords "$xml" edit0)" || fail "Missing PIN field 1."
        e1="$(pin_dialog_coords "$xml" edit1)" || fail "Missing Confirm PIN field."
        set_xy="$(pin_dialog_coords "$xml" "Set PIN")" || fail "Missing Set PIN button."
        local x y
        read -r x y <<<"$e0"; "$ADB" shell input tap "$x" "$y" >/dev/null 2>&1
        sleep 0.2; "$ADB" shell input text "2468" >/dev/null 2>&1; sleep 0.2
        read -r x y <<<"$e1"; "$ADB" shell input tap "$x" "$y" >/dev/null 2>&1
        sleep 0.2; "$ADB" shell input text "2468" >/dev/null 2>&1; sleep 0.2
        read -r x y <<<"$set_xy"; "$ADB" shell input tap "$x" "$y" >/dev/null 2>&1
        sleep 0.6
        # Leave and re-enter App Page: lockHiddenTab must require PIN again.
        leave_and_reopen_app_page_for_pin
        tap_category_tab "Hidden" || fail "Could not re-open Hidden tab for PIN verify."
        sleep 0.5
        xml="$(check_dump_ui)" || fail "Could not dump Hidden Apps verify dialog."
        if ! ui_text_in "$xml" "Enter your PIN"; then
            fail "Hidden Apps verify dialog did not appear after leaving/re-entering App Page."
        fi
        e0="$(pin_dialog_coords "$xml" edit0)" || fail "Missing PIN field on verify dialog."
        local verify_xy=""
        verify_xy="$(pin_dialog_coords "$xml" "Verify")" || fail "Missing Verify button."
        read -r x y <<<"$e0"; "$ADB" shell input tap "$x" "$y" >/dev/null 2>&1
        sleep 0.2; "$ADB" shell input text "2468" >/dev/null 2>&1; sleep 0.2
        read -r x y <<<"$verify_xy"; "$ADB" shell input tap "$x" "$y" >/dev/null 2>&1
        sleep 0.6
        xml="$(check_dump_ui)" || fail "Could not dump App Page after PIN verify."
        if ui_text_in "$xml" "Enter your PIN"; then
            fail "Correct Hidden Apps PIN did not unlock Hidden tab."
        fi
        # Lock again via page leave/re-enter, then drive 5 wrong attempts with cached coords.
        leave_and_reopen_app_page_for_pin
        tap_category_tab "Hidden" || fail "Could not open Hidden verify dialog for lockout test."
        sleep 0.5
        xml="$(check_dump_ui)" || fail "Could not dump Hidden verify dialog for lockout test."
        e0="$(pin_dialog_coords "$xml" edit0)" || fail "Missing PIN field for lockout test."
        verify_xy="$(pin_dialog_coords "$xml" "Verify")" || fail "Missing Verify button for lockout test."
        local cancel_xy=""
        cancel_xy="$(pin_dialog_coords "$xml" "Cancel")" || fail "Missing Cancel button."
        local attempt=1
        while (( attempt <= 5 )); do
            read -r x y <<<"$e0"; "$ADB" shell input tap "$x" "$y" >/dev/null 2>&1
            sleep 0.15; "$ADB" shell input text "0000" >/dev/null 2>&1; sleep 0.15
            read -r x y <<<"$verify_xy"; "$ADB" shell input tap "$x" "$y" >/dev/null 2>&1
            sleep 0.4
            attempt=$(( attempt + 1 ))
        done
        xml="$(check_dump_ui)" || fail "Could not dump lockout notice after 5 wrong PINs."
        if ! ui_text_in "$xml" "Too many attempts"; then
            fail "Hidden Apps PIN lockout notice did not appear after 5 wrong attempts."
        fi
        read -r x y <<<"$cancel_xy"; "$ADB" shell input tap "$x" "$y" >/dev/null 2>&1 || true
        sleep 0.4
        log "Hidden Apps PIN set/lock-on-leave/verify/lockout-after-5-failures verified."
    else
        if ui_text_in "$xml" "Enter your PIN"; then
            log "Hidden Apps PIN already configured; dismissing verify prompt without mutating user PIN."
            ui_tap_match text "Cancel" || true
            sleep 0.3
        else
            fail "Hidden Apps tab did not show Set PIN or Verify dialog."
        fi
    fi
}

verify_widget_flow() {
    # Assumes current page is Home; swipes right to Widget Page, exercises
    # add-cancel, add (with bind consent if shown), and remove.
    local swipe_y=$(( VIEW_H * 45 / 100 ))
    "$ADB" shell input swipe "$(( VIEW_W * 20 / 100 ))" "$swipe_y" \
        "$(( VIEW_W * 80 / 100 ))" "$swipe_y" 300 >/dev/null 2>&1 || true
    sleep 1
    local xml=""
    xml="$(check_dump_ui)" || fail "Could not dump Widget Page."
    if ! ui_text_in "$xml" "Widgets"; then
        fail "Widget Page not reachable by swiping right from Home."
    fi
    local before_stacks=""
    before_stacks="$(ui_helper count_desc "$xml" "$VIEW_W" "$VIEW_H" "Widget stack")"
    # Cancel path from provider picker.
    ui_tap_match text "+ Add Widget" || fail "Could not open Add Widget picker."
    sleep 0.5
    xml="$(check_dump_ui)" || fail "Could not dump Add Widget picker."
    if ! ui_text_in "$xml" "Add widget"; then
        fail "Add Widget picker dialog did not appear."
    fi
    ui_tap_match text "Cancel" || fail "Could not cancel Add Widget picker."
    sleep 0.5
    xml="$(check_dump_ui)" || fail "Could not dump Widget Page after picker cancel."
    local after_cancel_stacks=""
    after_cancel_stacks="$(ui_helper count_desc "$xml" "$VIEW_W" "$VIEW_H" "Widget stack")"
    if [[ "$after_cancel_stacks" != "$before_stacks" ]]; then
        fail "Widget picker Cancel leaked a widget stack (${before_stacks} -> ${after_cancel_stacks})."
    fi
    # Select a provider; handle ACTION_APPWIDGET_BIND consent if presented.
    ui_tap_match text "+ Add Widget" || fail "Could not re-open Add Widget picker."
    sleep 0.5
    xml="$(check_dump_ui)" || fail "Could not dump Add Widget picker for selection."
    local proxy=""
    proxy="$(ui_helper pick_provider "$xml" "$VIEW_W" "$VIEW_H" 2>/dev/null)" \
        || fail "No widget provider rows found in Add Widget picker."
    local px py
    read -r px py <<<"$proxy"
    "$ADB" shell input tap "$px" "$py" >/dev/null 2>&1 || fail "Could not tap widget provider."
    sleep 1.2
    xml="$(check_dump_ui)" || true
    if [[ -n "$xml" ]] && ui_text_in "$xml" "Always allow"; then
        local consent=""
        consent="$(ui_helper consent_action "$xml" "$VIEW_W" "$VIEW_H" 2>/dev/null || true)"
        local ckind cx cy
        read -r ckind cx cy <<<"$consent"
        if [[ "$ckind" == "CHECK" ]]; then
            "$ADB" shell input tap "$cx" "$cy" >/dev/null 2>&1 || true
            sleep 0.4
            xml="$(check_dump_ui)" || true
            consent="$(ui_helper consent_action "$xml" "$VIEW_W" "$VIEW_H" button 2>/dev/null || true)"
            read -r ckind cx cy <<<"$consent"
        fi
        if [[ "$ckind" == "TAP" ]]; then
            "$ADB" shell input tap "$cx" "$cy" >/dev/null 2>&1 || true
            sleep 1.5
        fi
    fi
    sleep 1
    xml="$(check_dump_ui)" || fail "Could not dump Widget Page after adding widget."
    local after_add_stacks=""
    after_add_stacks="$(ui_helper count_desc "$xml" "$VIEW_W" "$VIEW_H" "Widget stack")"
    if (( after_add_stacks <= before_stacks )); then
        fail "Widget add flow did not produce a new Widget stack (${before_stacks} -> ${after_add_stacks})."
    fi
    # Remove the newly added stack via its Remove button.
    if ui_helper exists "$xml" "$VIEW_W" "$VIEW_H" text "Remove" | grep -q '^1$'; then
        ui_tap_match text "Remove" || fail "Could not tap Remove on widget stack."
        sleep 1
    else
        fail "Widget stack Remove button missing after add."
    fi
    xml="$(check_dump_ui)" || fail "Could not dump Widget Page after removing widget."
    local after_remove_stacks=""
    after_remove_stacks="$(ui_helper count_desc "$xml" "$VIEW_W" "$VIEW_H" "Widget stack")"
    if (( after_remove_stacks >= after_add_stacks )); then
        fail "Widget remove flow did not delete the stack (${after_add_stacks} -> ${after_remove_stacks})."
    fi
    log "Widget add/cancel/remove flow verified (${before_stacks}->${after_add_stacks}->${after_remove_stacks})."
    # Return to Home Page via predictive back.
    "$ADB" shell input keyevent 4 >/dev/null 2>&1 || true
    sleep 1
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
for node in root.iter("node"):
    text = node.attrib.get("text", "") or ""
    desc = node.attrib.get("content-desc", "") or ""
    texts.append(text + " " + desc)
joined = "\n".join(texts)
lowered = joined.lower()
has_clock = bool(re.search(r"\b\d{1,2}:\d{2}\b", joined))
has_search = "search all apps" in lowered or "search apps" in lowered
has_home_page = "home page" in lowered
if not has_clock or not has_search or not has_home_page:
    print("clock=" + str(has_clock) + " search=" + str(has_search)
        + " homePage=" + str(has_home_page), file=sys.stderr)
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

    # Swipe up on the empty Home center to open the Auto-Categorized App Page.
    local swipe_x=$(( VIEW_W / 2 ))
    local swipe_start=$(( VIEW_H * 55 / 100 ))
    local swipe_end=$(( VIEW_H * 15 / 100 ))
    "$ADB" shell input swipe "$swipe_x" "$swipe_start" "$swipe_x" "$swipe_end" 300 \
        >/dev/null 2>&1 || true
    sleep 1
    local app_xml=""
    if ! app_xml="$(check_dump_ui)"; then
        fail "Could not dump App Page UI hierarchy."
    fi
    python3 - "$app_xml" <<'PY'
import sys
import xml.etree.ElementTree as ET

try:
    root = ET.parse(sys.argv[1]).getroot()
except Exception:
    sys.exit(2)
texts = []
has_grid = False
for node in root.iter("node"):
    text = node.attrib.get("text", "") or ""
    desc = node.attrib.get("content-desc", "") or ""
    texts.append(text + " " + desc)
    cls = node.attrib.get("class", "") or ""
    if "GridView" in cls or "ListView" in cls:
        has_grid = True
joined = "\n".join(texts)
lowered = joined.lower()
has_app_page = "app page" in lowered
has_search_trigger = "search all apps" in lowered or "search apps or calculate" in lowered
has_initial_tabs = "category tab all" in lowered and "category tab communication" in lowered
if not has_grid or not has_app_page or not has_search_trigger or not has_initial_tabs:
    print("grid=" + str(has_grid) + " appPage=" + str(has_app_page)
        + " searchTrigger=" + str(has_search_trigger)
        + " initialTabs=" + str(has_initial_tabs), file=sys.stderr)
    sys.exit(1)
sys.exit(0)
PY

    # Category tabs live in a horizontally scrollable thumb-zone strip; swipe the
    # tab row and collect labels across dumps so all core tabs + Hidden are reachable.
    local TAB_LABELS="Communication,Internet,Games,Media,Utilities,Settings,All,Hidden"
    local found_tabs=""
    found_tabs="$(python3 - "$app_xml" "$TAB_LABELS" <<'PY'
import sys
import xml.etree.ElementTree as ET

try:
    root = ET.parse(sys.argv[1]).getroot()
except Exception:
    sys.exit(2)
required = [item for item in sys.argv[2].split(",") if item]
joined = []
for node in root.iter("node"):
    joined.append(node.attrib.get("text", "") or "")
    joined.append(node.attrib.get("content-desc", "") or "")
text = "\n".join(joined).lower()
print(",".join(label for label in required if label.lower() in text))
PY
)"
    local tab_y=""
    tab_y="$(python3 - "$app_xml" <<'PY'
import re
import sys
import xml.etree.ElementTree as ET

try:
    root = ET.parse(sys.argv[1]).getroot()
except Exception:
    sys.exit(2)
for node in root.iter("node"):
    text = node.attrib.get("text", "") or ""
    desc = node.attrib.get("content-desc", "") or ""
    if text != "All" and desc != "Category tab All":
        continue
    match = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.attrib.get("bounds", ""))
    if not match:
        continue
    x1, y1, x2, y2 = (int(value) for value in match.groups())
    if x2 > x1 and y2 > y1:
        print((y1 + y2) // 2)
        sys.exit(0)
sys.exit(1)
PY
)" || fail "Could not locate App Page tab strip."
    local tab_step=3
    while (( tab_step > 0 )); do
        if python3 - "$found_tabs" "$TAB_LABELS" <<'PY'
import sys
found = {item for item in sys.argv[1].split(",") if item}
required = {item for item in sys.argv[2].split(",") if item}
sys.exit(0 if required.issubset(found) else 1)
PY
        then
            break
        fi
        local tab_start=$(( VIEW_W * 88 / 100 ))
        local tab_end=$(( VIEW_W * 12 / 100 ))
        "$ADB" shell input swipe "$tab_start" "$tab_y" "$tab_end" "$tab_y" 350 \
            >/dev/null 2>&1 || true
        sleep 1
        local tabs_xml=""
        if ! tabs_xml="$(check_dump_ui)"; then
            fail "Could not dump App Page tabs after horizontal swipe."
        fi
        found_tabs="$(python3 - "$found_tabs" "$tabs_xml" "$TAB_LABELS" <<'PY'
import sys
import xml.etree.ElementTree as ET

found = {item for item in sys.argv[1].split(",") if item}
required = [item for item in sys.argv[3].split(",") if item]
try:
    root = ET.parse(sys.argv[2]).getroot()
except Exception:
    sys.exit(2)
joined = []
for node in root.iter("node"):
    joined.append(node.attrib.get("text", "") or "")
    joined.append(node.attrib.get("content-desc", "") or "")
text = "\n".join(joined).lower()
for label in required:
    if label.lower() in text:
        found.add(label)
print(",".join(sorted(found)))
PY
)"
        tab_step=$(( tab_step - 1 ))
    done
    if ! python3 - "$found_tabs" "$TAB_LABELS" <<'PY'
import sys
found = {item for item in sys.argv[1].split(",") if item}
required = {item for item in sys.argv[2].split(",") if item}
missing = sorted(required - found)
if missing:
    print("missingTabs=" + ",".join(missing), file=sys.stderr)
    sys.exit(1)
sys.exit(0)
PY
    then
        fail "App Page category tabs unreachable via horizontal tab strip swipe (found=${found_tabs})."
    fi
    # Return the tab strip to its start before opening Search/Calculator.
    "$ADB" shell input swipe "$(( VIEW_W * 12 / 100 ))" "$tab_y" \
        "$(( VIEW_W * 88 / 100 ))" "$tab_y" 250 >/dev/null 2>&1 || true
    sleep 1

    # Tap the App Page search trigger and verify Search + offline Calculator overlay.
    local tap_xy=""
    if ! tap_xy="$(python3 - "$app_xml" "$VIEW_W" "$VIEW_H" <<'PY'
import re
import sys
import xml.etree.ElementTree as ET

xml_path, view_w, view_h = sys.argv[1], int(sys.argv[2]), int(sys.argv[3])
try:
    root = ET.parse(xml_path).getroot()
except Exception:
    sys.exit(2)
for node in root.iter("node"):
    desc = node.attrib.get("content-desc", "") or ""
    text = node.attrib.get("text", "") or ""
    if desc != "Search all apps" and "Search apps or calculate" not in text:
        continue
    match = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.attrib.get("bounds", ""))
    if not match:
        continue
    x1, y1, x2, y2 = (int(value) for value in match.groups())
    if x2 <= x1 or y2 <= y1 or x1 >= view_w or y1 >= view_h:
        continue
    print((x1 + x2) // 2, (y1 + y2) // 2)
    sys.exit(0)
sys.exit(1)
PY
)"; then
        fail "Could not locate Search/Calculator trigger on App Page."
    fi
    local TAP_X TAP_Y
    read -r TAP_X TAP_Y <<<"$tap_xy"
    "$ADB" shell input tap "$TAP_X" "$TAP_Y" >/dev/null 2>&1 \
        || fail "Failed to tap Search/Calculator trigger."
    sleep 1
    local overlay_xml=""
    if ! overlay_xml="$(check_dump_ui)"; then
        fail "Could not dump Search/Calculator overlay hierarchy."
    fi
    python3 - "$overlay_xml" <<'PY'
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
    if "ListView" in cls:
        found_list = True
if not found_search_field or not found_list:
    print("searchField=" + str(found_search_field) + " list=" + str(found_list),
        file=sys.stderr)
    sys.exit(1)
sys.exit(0)
PY
    "$ADB" shell input text "2+3" >/dev/null 2>&1 \
        || fail "Failed to type calculator expression."
    sleep 1
    local calc_xml=""
    if ! calc_xml="$(check_dump_ui)"; then
        fail "Could not dump live Calculator result hierarchy."
    fi
    python3 - "$calc_xml" <<'PY'
import sys
import xml.etree.ElementTree as ET

try:
    root = ET.parse(sys.argv[1]).getroot()
except Exception:
    sys.exit(2)
texts = []
has_calc_desc = False
for node in root.iter("node"):
    texts.append(node.attrib.get("text", "") or "")
    if (node.attrib.get("content-desc", "") or "") == "Calculator result":
        has_calc_desc = True
joined = "\n".join(texts)
if "= 5" not in joined or not has_calc_desc:
    print("calcMissing=(=5:" + str("= 5" in joined) + ", desc:" + str(has_calc_desc) + ")",
        file=sys.stderr)
    sys.exit(1)
sys.exit(0)
PY

    # Close overlay via its Close pill; verify frameless icons + Hidden PIN on App Page.
    if ! ui_tap_match desc "Close search overlay"; then
        ui_tap_match text "Close" || true
    fi
    sleep 0.8
    verify_frameless_icons
    verify_pin_flow
    "$ADB" shell input keyevent 4 >/dev/null 2>&1 || true
    sleep 1
    local back_home_xml=""
    if ! back_home_xml="$(check_dump_ui)"; then
        fail "Could not dump Home Page after predictive back."
    fi
    python3 - "$back_home_xml" <<'PY'
import re
import sys
import xml.etree.ElementTree as ET

try:
    root = ET.parse(sys.argv[1]).getroot()
except Exception:
    sys.exit(2)
texts = []
for node in root.iter("node"):
    texts.append((node.attrib.get("text", "") or "") + " "
        + (node.attrib.get("content-desc", "") or ""))
joined = "\n".join(texts)
lowered = joined.lower()
has_clock = bool(re.search(r"\b\d{1,2}:\d{2}\b", joined))
if "home page" not in lowered or not has_clock or "search" not in lowered:
    print("back did not return to Home Page", file=sys.stderr)
    sys.exit(1)
sys.exit(0)
PY
    verify_widget_flow
    "$ADB" shell input keyevent 4 >/dev/null 2>&1 || true
    sleep 1
    local resumed=""
    resumed="$("$ADB" shell dumpsys activity activities 2>/dev/null | tr -d '\r')" || true
    if ! grep -E 'ResumedActivity|topResumedActivity' <<<"$resumed" \
        | grep -F 'com.monoui.app/.MonoHomeActivity' >/dev/null; then
        fail "Back on clean Home exited or displaced MonoHomeActivity."
    fi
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
        "android.permission.BIND_NOTIFICATION_LISTENER_SERVICE" \
        "android.permission.SCHEDULE_EXACT_ALARM" \
        "android.permission.ACCESS_FINE_LOCATION" \
        "android.permission.ACCESS_COARSE_LOCATION" \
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

    # v2.0.0 capability/gate tier fixtures (API 31-37).
    local sdk=31
    for sdk in 31 32 33 34 35 36 37; do
        if (( sdk >= 33 )); then
            api_supports_photo_picker "$sdk" \
                || fail "self-test: photo picker should be supported at API ${sdk}."
            api_supports_native_monochrome "$sdk" \
                || fail "self-test: native monochrome should be supported at API ${sdk}."
            api_supports_predictive_back "$sdk" \
                || fail "self-test: predictive back should be supported at API ${sdk}."
        else
            if api_supports_photo_picker "$sdk"; then
                fail "self-test: photo picker accepted below API 33 (${sdk})."
            fi
            if api_supports_native_monochrome "$sdk"; then
                fail "self-test: native monochrome accepted below API 33 (${sdk})."
            fi
            if api_supports_predictive_back "$sdk"; then
                fail "self-test: predictive back accepted below API 33 (${sdk})."
            fi
        fi
        api_supports_render_blur "$sdk" \
            || fail "self-test: RenderEffect blur must be supported across API 31-37 (${sdk})."
        api_supports_app_category "$sdk" \
            || fail "self-test: app category must be supported across API 31-37 (${sdk})."
    done
    for sdk in 31 32 33 34; do
        if api_requires_edge_to_edge "$sdk" 36; then
            fail "self-test: edge-to-edge accepted below API 35 (${sdk})."
        fi
    done
    if ! api_requires_edge_to_edge 35 35 || ! api_requires_edge_to_edge 36 36; then
        fail "self-test: edge-to-edge rejected at API 35+/target 35+."
    fi
    if api_requires_edge_to_edge 34 36 || api_requires_edge_to_edge 36 34; then
        fail "self-test: edge-to-edge accepted below API 35 on device or target."
    fi
    for sdk in 31 33 35; do
        if api_requires_large_screen_resizability "$sdk" 36; then
            fail "self-test: 600dp resizability accepted below API 36 (${sdk})."
        fi
    done
    if ! api_requires_large_screen_resizability 36 36 \
        || ! api_requires_large_screen_resizability 37 36; then
        fail "self-test: 600dp resizability rejected at API 36+/target 36+."
    fi
    if api_requires_large_screen_resizability 36 35 \
        || api_requires_large_screen_resizability 35 36; then
        fail "self-test: 600dp resizability accepted below API 36 on device or target."
    fi
    for bad in "" "x" "0" "-1"; do
        if api_supports_render_blur "$bad" || api_supports_photo_picker "$bad" \
            || api_supports_native_monochrome "$bad" || api_requires_edge_to_edge "$bad" 36; then
            fail "self-test: invalid API value '${bad}' accepted by v2 capability gate."
        fi
    done
    if [[ "$(content_cap_dp)" != "600" ]]; then
        fail "self-test: content column cap must be 600dp."
    fi
    if ! grep -q 'MAX_CONTENT_WIDTH_DP = 600f' \
        "${ROOT_DIR}/app/src/main/java/com/monoui/app/ui/UiFactory.java"; then
        fail "self-test: live UiFactory 600dp content cap anchor missing."
    fi
    local api_cap_src="${ROOT_DIR}/app/src/main/java/com/monoui/app/core/ApiCapabilities.java"
    for method in supportsNativeMonochromeLayer supportsRenderEffectBlur \
        supportsAppCategory supportsPredictiveBackApi supportsSystemPhotoPicker; do
        if ! grep -q "$method" "$api_cap_src"; then
            fail "self-test: live ApiCapabilities missing ${method}."
        fi
    done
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

# 4. Launch MonoHomeActivity and verify Left Rail Home, App Page tabs, Search/Calculator, predictive back.
clear_logcat
start_component "$HOME_COMPONENT"
sleep 2
verify_home_ui
assert_no_pattern "FATAL EXCEPTION|AndroidRuntime.*(FATAL|Shutting down VM)|Process: ${PACKAGE}," \
    "FATAL EXCEPTION / AndroidRuntime crash (MonoHomeActivity)"
assert_no_pattern "ANR in ${PACKAGE}" "ANR (MonoHomeActivity)"
assert_no_pattern "SecurityException" "SecurityException (MonoHomeActivity)"
log "MonoHomeActivity: Left Rail Home, App Page tabs, Search/Calculator, and predictive back verified."

# 5. Live wallpaper service registration.
verify_live_wallpaper_registered
log "MonoLiveWallpaperService service registration verified."

cat <<'CHECKLIST'

[MonoUI] On-device checklist (v2.0.0):
  [ ] Open MonoUI Studio -> Icon Packs: Built-in Frameless B&W default; install an icon pack export (e.g. Icon Pack Studio Everywhere Transparently) and select it; verify discovered pack + live 4-icon comparison preview.
  [ ] Optional Force B&W on Pack, Icon Styles (Frameless B&W/Icon Pack/Noir Glyph/Soft Plate/Text Only), Icon Shapes (Frameless/Circle/Squircle/Rounded), Icon Size 32-64dp.
  [ ] Uninstall selected icon pack -> MonoUI falls back to frameless icons without losing slots.
  [ ] Open MonoUI -> Set as Default Home -> Home role prompt; verify LEFT_RAIL Home (clock, date, alarm line, vertical rail, bottom 2x5 grid, search pill).
  [ ] Studio -> Home Layout & Gestures: switch Left Rail / Classic Grid / Bottom Reach / Arch Dock; toggle Widget Page, Alarm Line, Ultra Immersive; adjust blur (0-32px) and scrim (0-85%).
  [ ] Swipe Widget Page <-> Home <-> App Page; swipe up on Home opens App Page; swipe down opens Search/Calculator; pinch toggles Edit Mode.
  [ ] App Page tabs: All, Communication, Internet, Games, Media, Utilities, Settings, custom, Hidden (PIN-gated).
  [ ] Long-press an app: Open / Add to Home / Move to Category / Create Custom Category / Hide / Create B&W Shortcut / App Info.
  [ ] Set a 4-digit Hidden Apps PIN, hide an app, verify it disappears from visible tabs, wrong PIN shows Wrong PIN/lockout after 5 failures, correct PIN reveals it.
  [ ] Create a folder from a Home slot, open it, launch app, edit/remove folder.
  [ ] Configure a double-tap secondary app; open Search overlay and type (24+6)*3 -> = 90 (tap copies); type 1/0 -> Undefined.
  [ ] Widgets: add header weather widget in Edit Mode, add Widget Page widgets, create a 2-item Widget Stack and cycle it, bind a double-tap popup widget, remove widgets and verify no leak/crash.
  [ ] Press Back: closes dialog -> closes Search/Calculator -> exits Edit Mode -> returns to Home Page -> consumes Back on clean Home without exiting.
  [ ] B&W Wallpaper Studio: pick gallery photo, apply B&W filter, apply procedural AMOLED wallpaper (Matte/Noise chip labels clean on 360dp), Set Live B&W Wallpaper.
  [ ] Tap Open Color Correction and Open Wallpaper & Style: built-in/OEM screens open without crash.
  [ ] Rotate and test a >=600dp tablet/foldable: centered max-600dp column, zero crash, state preserved; send RUNNING_CRITICAL trim and scroll App Page with zero recycled-bitmap crash.
CHECKLIST
