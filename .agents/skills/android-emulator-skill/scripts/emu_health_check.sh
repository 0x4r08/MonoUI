#!/usr/bin/env bash
#
# Android Emulator Testing Environment Health Check
#
# Verifies that all required tools and dependencies are properly installed
# and configured for Android emulator testing.
#
# Usage: bash scripts/emu_health_check.sh [--help]

set -euo pipefail

# Color codes for output
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
NC='\033[0m' # No Color

# Check flags
SHOW_HELP=false

# Parse arguments
for arg in "$@"; do
    case $arg in
        --help|-h)
            SHOW_HELP=true
            shift
            ;;
    esac
done

if [ "$SHOW_HELP" = true ]; then
    cat <<EOF
Android Emulator Testing - Environment Health Check

Verifies that your environment is properly configured for Android emulator testing.

Usage: bash scripts/emu_health_check.sh [options]

Options:
  --help, -h    Show this help message

This script checks for:
  - Android SDK availability (ANDROID_HOME)
  - ADB (Android Debug Bridge) installation
  - Emulator executable availability
  - Java Development Kit (JDK 17+ with javac)
  - Connected Android devices/emulators
  - Python 3 installation (for scripts)

Exit codes:
  0 - All checks passed
  1 - One or more checks failed (see output for details)
EOF
    exit 0
fi

echo -e "${BLUE}━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━${NC}"
echo -e "${BLUE}  Android Emulator Testing - Environment Health Check${NC}"
echo -e "${BLUE}━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━${NC}"
echo ""

CHECKS_PASSED=0
CHECKS_FAILED=0

# Function to print check status
check_passed() {
    echo -e "${GREEN}✓${NC} $1"
    CHECKS_PASSED=$((CHECKS_PASSED + 1))
}

check_failed() {
    echo -e "${RED}✗${NC} $1"
    CHECKS_FAILED=$((CHECKS_FAILED + 1))
}

check_warning() {
    echo -e "${YELLOW}⚠${NC} $1"
}

TOOL_VERSION_OUTPUT=""
verify_tool_version() {
    local name="$1"
    local executable="$2"
    local flag="$3"
    local output=""
    local status=0
    set +e
    output="$("$executable" "$flag" 2>&1)"
    status=$?
    set -e
    if (( status != 0 )); then
        check_failed "$name version command failed (exit $status): $executable $flag"
        return 1
    fi
    local first_line=""
    IFS= read -r first_line <<< "$output" || true
    if [[ -z "$first_line" ]]; then
        check_failed "$name version command produced no output: $executable $flag"
        return 1
    fi
    TOOL_VERSION_OUTPUT="$first_line"
    return 0
}

# Check 1: ANDROID_HOME
echo -e "${BLUE}[1/6]${NC} Checking ANDROID_HOME..."
if [ -n "${ANDROID_HOME:-}" ]; then
    if [ -d "$ANDROID_HOME" ]; then
        check_passed "ANDROID_HOME is set to $ANDROID_HOME"
    else
        check_failed "ANDROID_HOME is not a directory: $ANDROID_HOME"
        echo "       Set ANDROID_HOME to a valid Android SDK directory."
    fi
else
    # Try to guess standard macOS and Linux SDK locations
    for sdk_candidate in "${HOME:-}/Library/Android/sdk" "${HOME:-}/Android/Sdk"; do
        if [ -d "$sdk_candidate" ]; then
            export ANDROID_HOME="$sdk_candidate"
            check_warning "ANDROID_HOME not set, but found valid SDK at $ANDROID_HOME"
            echo "       Exporting for this session."
            break
        fi
    done
    if [ -z "${ANDROID_HOME:-}" ]; then
        check_failed "ANDROID_HOME environment variable not set"
        echo "       Please set ANDROID_HOME to your Android SDK location."
    fi
fi
echo ""

# Check 2: ADB
echo -e "${BLUE}[2/6]${NC} Checking ADB (Android Debug Bridge)..."
if command -v adb &> /dev/null; then
    ADB_BIN="$(command -v adb)"
    if verify_tool_version "ADB" "$ADB_BIN" "--version"; then
        check_passed "ADB is installed ($TOOL_VERSION_OUTPUT)"
        echo "       Path: $ADB_BIN"
    fi
else
    # Check if inside standard path
    if [ -f "${ANDROID_HOME:-}/platform-tools/adb" ]; then
        ADB_BIN="${ANDROID_HOME:-}/platform-tools/adb"
        if verify_tool_version "ADB" "$ADB_BIN" "--version"; then
            export PATH="$PATH:${ANDROID_HOME:-}/platform-tools"
            check_warning "ADB found in SDK but not in PATH. Adding it temporarily."
            check_passed "ADB is installed ($TOOL_VERSION_OUTPUT)"
        fi
    else
        check_failed "ADB command not found"
        echo "       Ensure platform-tools is in your PATH."
    fi
fi
echo ""

# Check 3: Emulator
echo -e "${BLUE}[3/6]${NC} Checking Android Emulator..."
if command -v emulator &> /dev/null; then
    EMULATOR_BIN="$(command -v emulator)"
    if verify_tool_version "Emulator" "$EMULATOR_BIN" "-version"; then
        check_passed "Emulator is installed ($TOOL_VERSION_OUTPUT)"
    fi
else
    if [ -f "${ANDROID_HOME:-}/emulator/emulator" ]; then
        EMULATOR_BIN="${ANDROID_HOME:-}/emulator/emulator"
        if verify_tool_version "Emulator" "$EMULATOR_BIN" "-version"; then
            export PATH="$PATH:${ANDROID_HOME:-}/emulator"
            check_warning "Emulator found in SDK but not in PATH. Adding it temporarily."
            check_passed "Emulator is installed ($TOOL_VERSION_OUTPUT)"
        fi
    else
        check_failed "Emulator command not found"
        echo "       Ensure emulator is in your PATH."
    fi
fi
echo ""

# Check 4: Java (JDK 17+ with javac)
echo -e "${BLUE}[4/6]${NC} Checking Java (JDK 17+)..."
if command -v java &> /dev/null; then
    JAVA_OUTPUT=$(java -version 2>&1 || true)
    JAVA_VERSION=$(printf '%s\n' "$JAVA_OUTPUT" | head -n 1 || true)
    JAVA_RAW=$(printf '%s\n' "$JAVA_OUTPUT" | awk -F'"' '/version/ {print $2; exit}' || true)
    JAVA_MAJOR=""
    if [[ -n "$JAVA_RAW" ]]; then
        if [[ "$JAVA_RAW" == 1.* ]]; then
            JAVA_MAJOR="${JAVA_RAW#1.}"
        else
            JAVA_MAJOR="$JAVA_RAW"
        fi
        JAVA_MAJOR="${JAVA_MAJOR%%.*}"
        JAVA_MAJOR="${JAVA_MAJOR//[^0-9]/}"
    fi
    if [[ -z "$JAVA_MAJOR" ]]; then
        check_failed "Unable to determine Java version ($JAVA_VERSION)"
        echo "       JDK 17+ is required for MonoUI Gradle builds."
    elif (( JAVA_MAJOR < 17 )); then
        check_failed "Java ${JAVA_RAW:-unknown} is too old; JDK 17+ required ($JAVA_VERSION)"
        echo "       Point JAVA_HOME/PATH at a JDK 17+ installation (e.g. \$HOME/.local/opt/jdk17)."
    else
        JAVAC_PATH=""
        if [[ -n "${JAVA_HOME:-}" && -x "${JAVA_HOME}/bin/javac" ]]; then
            JAVAC_PATH="${JAVA_HOME}/bin/javac"
        elif command -v javac &> /dev/null; then
            JAVAC_PATH="$(command -v javac)"
        else
            JAVA_BIN_PATH="$(command -v java)"
            JAVA_BIN_DIR="$(dirname -- "$JAVA_BIN_PATH")"
            if [[ -x "${JAVA_BIN_DIR}/javac" ]]; then
                JAVAC_PATH="${JAVA_BIN_DIR}/javac"
            fi
        fi
        if [[ -n "$JAVAC_PATH" ]]; then
            check_passed "Java $JAVA_MAJOR installed with javac ($JAVA_VERSION, $JAVAC_PATH)"
        else
            check_failed "Java $JAVA_MAJOR found but javac not found; a full JDK 17+ is required"
            echo "       Ensure javac is in PATH or \$JAVA_HOME/bin/javac."
        fi
    fi
else
    check_failed "Java not found (JDK 17+ with javac required)"
    echo "       A JDK 17+ is required for Android development."
fi
echo ""

# Check 5: Python 3
echo -e "${BLUE}[5/6]${NC} Checking Python 3..."
if command -v python3 &> /dev/null; then
    PYTHON_VERSION=$(python3 --version)
    check_passed "Python 3 is installed ($PYTHON_VERSION)"
else
    check_failed "Python 3 not found"
    echo "       Required for skill scripts."
fi
echo ""

# Check 6: Connected Devices
echo -e "${BLUE}[6/6]${NC} Checking connected devices..."
if command -v adb &> /dev/null; then
    DEVICE_LIST=$(adb devices 2>/dev/null || true)
    DEVICE_COUNT=$(printf '%s\n' "$DEVICE_LIST" | awk 'NR>1 && $2 == "device" {count++} END {print count + 0}')

    if [ "$DEVICE_COUNT" -gt 0 ]; then
        check_passed "Found $DEVICE_COUNT connected device(s)"
        echo ""
        echo "       Connected devices:"
        printf '%s\n' "$DEVICE_LIST" | awk 'NR>1 && $2 == "device" {print}' | while IFS= read -r line; do
            echo "       - $line"
        done
    else
        check_warning "No devices connected or emulators booted"
        echo "       Boot an emulator to begin testing."
        echo "       Use 'emulator -list-avds' to see available AVDs."
    fi
else
    check_failed "Cannot check devices (adb not found)"
fi
echo ""

# Summary
echo -e "${BLUE}━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━${NC}"
echo -e "${BLUE}  Summary${NC}"
echo -e "${BLUE}━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━${NC}"
echo ""
echo -e "Checks passed: ${GREEN}$CHECKS_PASSED${NC}"
if [ "$CHECKS_FAILED" -gt 0 ]; then
    echo -e "Checks failed: ${RED}$CHECKS_FAILED${NC}"
    echo ""
    echo -e "${YELLOW}Action required:${NC} Fix the failed checks above before testing"
    exit 1
else
    echo ""
    echo -e "${GREEN}✓ Environment is ready for Android emulator testing${NC}"
    exit 0
fi
