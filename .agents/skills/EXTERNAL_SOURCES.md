# External Agent Skills Provenance

All external skills below were cloned with `git clone --depth 1` into
`/tmp/monoui-ext-skills` (outside the repository), audited, and copied into
`.agents/skills/` without nested `.git` metadata. Only relevant Android
CLI/testing/emulator subdirectories were kept; unrelated iOS, web, Compose,
Wear, TV, and Car skills were excluded.

| Vendored path | Upstream repository | Upstream skill path | Commit SHA | License |
| :--- | :--- | :--- | :--- | :--- |
| `.agents/skills/android-cli/` | https://github.com/android/skills | `devtools/android-cli/` | `c3391a1fd07434c7d4e4b34838cbca26e5f569d0` | Apache-2.0 (`LICENSE.txt`) |
| `.agents/skills/injecting-input-and-state/` | https://github.com/skydoves/android-testing-skills | `adb/control/injecting-input-and-state/` | `8665ed59643c90eb1056a256a6ddec161aa1cfa1` | Apache-2.0 (`LICENSE`) |
| `.agents/skills/extracting-logs-with-logcat/` | https://github.com/skydoves/android-testing-skills | `adb/observability/extracting-logs-with-logcat/` | `8665ed59643c90eb1056a256a6ddec161aa1cfa1` | Apache-2.0 (`LICENSE`) |
| `.agents/skills/installing-and-managing-apps/` | https://github.com/skydoves/android-testing-skills | `adb/apps/installing-and-managing-apps/` | `8665ed59643c90eb1056a256a6ddec161aa1cfa1` | Apache-2.0 (`LICENSE`) |
| `.agents/skills/android-emulator-skill/` | https://github.com/new-silvermoon/awesome-android-agent-skills | `.github/skills/testing_and_automation/android-emulator-skill/` | `82900eacc8dbe13de93c6310af27b9df4b2bd2f6` | Apache-2.0 (`LICENSE`) |

## Adaptation notes

- **Line-budget compliance:** Upstream `android-cli` and skydoves ADB skills
  exceeded MonoUI's 250-line `SKILL.md` budget. Their high-signal commands and
  tables were condensed into <= 250-line `SKILL.md` files plus `references/*.md`;
  prose was rewritten for MonoUI (`com.monoui.app`) where noted. Upstream license
  files are preserved in each vendored directory.
- **Frontmatter normalization:** names match the vendored directory names;
  descriptions include positive triggers and explicit negative exclusions for
  cross-agent routing.
- **Link cleanup:** upstream cross-links to non-vendored sibling skills were
  removed or pointed to the skills actually vendored here, so no dead relative
  paths remain.
- **android-emulator-skill cleanup and fixes:** stripped `.git`, omitted the
  Windows-only `emu_health_check.ps1` helper, normalized `emu_health_check.sh`
  to `set -euo pipefail` with `${ANDROID_HOME:-}` guards, pipefail-safe
  zero-device counting, and macOS plus Linux SDK probing. Removed the
  angle-bracket serial placeholder and corrected vendored script defects:
  `gesture.py` import and nonzero failure exit, missing `time` import plus
  automatic focus before text in `navigator.py`, Python-side `--grep` filtering,
  `common.ADB_PATH` discovery, tag-plus-priority filtering, and nonzero failure
  propagation in `log_monitor.py`, `/tmp/monoui-qa` output plus device dump
  cleanup and verbose output in `screen_mapper.py`, override-size preference in
  `common.py`, Gradle working directory in `build_and_test.py`, `--list`
  failure propagation in `app_launcher.py`, ANDROID_HOME directory plus
  adb/emulator version validation and JDK 17/javac checks in
  `emu_health_check.sh`, and clean missing-emulator errors plus AVD validation
  and immediate boot-failure detection in `emulator_manage.py`. Removed
  nonfunctional upstream `--json` flags and documentation from
  `app_launcher.py`, `build_and_test.py`, and `emulator_manage.py`, plus other
  unsupported flag claims. Upstream license retained.
- **No fallback needed:** all three upstream repositories were reachable and
  contained valid `SKILL.md` files, so the offline `android-adb-emulator-qa`
  fallback was not required.
