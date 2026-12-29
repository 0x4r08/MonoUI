#!/usr/bin/env python3
"""
Android Emulator Manager - AVD Lifecycle

List, boot, and shutdown Android Virtual Devices.
"""

import argparse
import sys
import subprocess
import os
from common import run_adb_command

def get_emulator_path():
    """Get path to emulator executable, or None when unavailable."""
    android_home = os.environ.get("ANDROID_HOME")
    if android_home:
        path = os.path.join(android_home, "emulator", "emulator")
        if os.path.exists(path):
            return path

    home = os.path.expanduser("~")
    for path in (
        os.path.join(home, "Library/Android/sdk/emulator/emulator"),
        os.path.join(home, "Android/Sdk/emulator/emulator"),
    ):
        if os.path.exists(path):
            return path

    # Check if emulator is in PATH.
    try:
        subprocess.run(
            ["emulator", "-version"],
            stdout=subprocess.DEVNULL,
            stderr=subprocess.DEVNULL,
            check=True,
            timeout=10,
        )
        return "emulator"
    except (OSError, subprocess.SubprocessError):
        pass

    return None

def list_avds():
    """List available AVDs; return None if the emulator cannot be queried."""
    emu = get_emulator_path()
    if not emu:
        print(
            "Error: emulator executable not found. Set ANDROID_HOME or add emulator to PATH.",
            file=sys.stderr,
        )
        return None
    try:
        res = subprocess.run(
            [emu, "-list-avds"],
            capture_output=True,
            text=True,
            check=True,
            timeout=30,
        )
        return [line.strip() for line in res.stdout.splitlines() if line.strip()]
    except FileNotFoundError:
        print("Error: emulator executable not found: " + emu, file=sys.stderr)
        return None
    except subprocess.CalledProcessError as exc:
        detail = (exc.stderr or exc.stdout or "").strip() or f"exit {exc.returncode}"
        print(f"Error: emulator -list-avds failed: {detail}", file=sys.stderr)
        return None
    except (OSError, subprocess.SubprocessError) as exc:
        print(f"Error: failed to run emulator: {exc}", file=sys.stderr)
        return None

def boot_avd(avd_name):
    """Boot an AVD."""
    emu = get_emulator_path()
    if not emu:
        print(
            "Error: emulator executable not found. Set ANDROID_HOME or add emulator to PATH.",
            file=sys.stderr,
        )
        return False
    print(f"Booting {avd_name}...")
    # Launch in background
    try:
        subprocess.Popen(
            [emu, "-avd", avd_name],
            stdout=subprocess.DEVNULL,
            stderr=subprocess.DEVNULL,
        )
        print(f"Emulator {avd_name} started.")
        return True
    except (OSError, subprocess.SubprocessError) as e:
        print(f"Failed to boot: {e}", file=sys.stderr)
        return False

def shutdown_emulator(serial):
    """Shutdown an emulator instance."""
    try:
        run_adb_command(["emu", "kill"], serial)
        print(f"Shutdown signal sent to {serial}")
        return True
    except (subprocess.CalledProcessError, OSError) as e:
        print(f"Failed to shutdown {serial}: {e}", file=sys.stderr)
        return False

def main():
    parser = argparse.ArgumentParser(description="Manage Android Emulators")
    parser.add_argument("--list", action="store_true", help="List available AVDs")
    parser.add_argument("--boot", help="Boot AVD by name")
    parser.add_argument("--shutdown", help="Shutdown emulator by serial")

    args = parser.parse_args()

    if args.list:
        avds = list_avds()
        if avds is None:
            sys.exit(1)
        print("Available AVDs:")
        if avds:
            for avd in avds:
                print(f"  - {avd}")
        else:
            print("  (none found)")

    elif args.boot:
        if not boot_avd(args.boot):
            sys.exit(1)

    elif args.shutdown:
        # If shutdown arg is provided, treat it as serial if likely
        serial = args.shutdown
        if not shutdown_emulator(serial):
            sys.exit(1)

    else:
        parser.print_help()

if __name__ == "__main__":
    main()
