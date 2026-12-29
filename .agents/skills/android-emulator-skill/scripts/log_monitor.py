#!/usr/bin/env python3
"""
Android Log Monitor - ADB Logcat Wrapper

Monitor device logs with filtering.
"""

import argparse
import re
import sys
import subprocess
from common import resolve_serial, run_adb_command, ADB_PATH

def main():
    parser = argparse.ArgumentParser(description="Monitor Android Logs")
    parser.add_argument("--package", help="Filter by package name (requires app to be running)")
    parser.add_argument("--tag", help="Filter by tag")
    parser.add_argument("--priority", choices=["V", "D", "I", "W", "E", "F"], default="V", help="Minimum priority")
    parser.add_argument("--grep", help="Grep filter")
    parser.add_argument("--clear", "-c", action="store_true", help="Clear logs first")
    parser.add_argument("--serial", "-s", help="Device serial")

    args = parser.parse_args()

    try:
        serial = resolve_serial(args.serial)
    except (RuntimeError, OSError) as e:
        print(f"Error: {e}", file=sys.stderr)
        sys.exit(1)

    if args.clear:
        try:
            run_adb_command(["logcat", "-c"], serial)
        except (subprocess.CalledProcessError, OSError) as e:
            print(f"Error: failed to clear logs: {e}", file=sys.stderr)
            sys.exit(1)
        print("Logs cleared.")

    if args.tag:
        cmd = ["logcat", "-v", "color", "-s", f"{args.tag}:{args.priority}", "*:S"]
    else:
        cmd = ["logcat", "-v", "color", f"*:{args.priority}"]

    full_cmd = [ADB_PATH]
    if serial:
        full_cmd.extend(["-s", serial])
    full_cmd.extend(cmd)

    if args.package:
        # Get PID of package
        try:
            res = run_adb_command(["shell", "pidof", args.package], serial, check=False)
            pid = res.stdout.strip()
            if pid:
                print(f"Filtering for package {args.package} (PID: {pid})")
                full_cmd.append(f"--pid={pid}")
            else:
                print(f"Package {args.package} not running. Showing all logs.")
        except Exception:
            pass
            
    pattern = None
    if args.grep:
        try:
            pattern = re.compile(args.grep)
        except re.error as e:
            print(f"Error: invalid --grep regex: {e}", file=sys.stderr)
            sys.exit(1)

    print(f"Running: {' '.join(full_cmd)}")
    process = None
    try:
        # Use subprocess directly to stream and filter --grep in Python.
        process = subprocess.Popen(
            full_cmd,
            stdout=subprocess.PIPE,
            stderr=sys.stderr,
            text=True,
            bufsize=1,
        )
        for line in process.stdout:
            if pattern is None or pattern.search(line):
                sys.stdout.write(line)
                sys.stdout.flush()
        return_code = process.wait()
        if return_code != 0:
            print(f"Error: adb logcat exited with code {return_code}", file=sys.stderr)
            sys.exit(return_code if return_code > 0 else 1)
    except KeyboardInterrupt:
        if process is not None:
            try:
                process.terminate()
            except Exception:
                pass
        sys.exit(0)
    except OSError as e:
        print(f"Error: failed to run adb: {e}", file=sys.stderr)
        sys.exit(1)

if __name__ == "__main__":
    main()
