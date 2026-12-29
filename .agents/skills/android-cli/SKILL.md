---
name: android-cli
description: Use the official Google `android` CLI to manage SDK packages, inspect and build Android projects, run APKs, dump live UI layouts (`android layout`), capture/resolve annotated screenshots, and manage AVDs. Use for SDK, emulator, and APK artifact inspection tasks alongside Gradle; Do NOT use for editing MonoUI Java source, changing Gradle dependencies, or replacing `scripts/verify_device.sh`.
---

# Android CLI (Google upstream, adapted)

Official `android` CLI reference for MonoUI QA and SDK work. Upstream commit and
license are recorded in `../EXTERNAL_SOURCES.md`; command details live in
`references/android-cli-commands.md`.

## Safety boundary

- Never use `android create` or `android build` to overwrite the live MonoUI
  project. Build MonoUI with `./gradlew testDebugUnitTest lintRelease assembleRelease bundleRelease`.
- Never let this skill modify `app/src/main/**` or `app/build.gradle.kts`. It is an
  inspection, emulator, and QA tool.
- Keep generated screenshots and journey reports outside the repo (use `/tmp/monoui-qa`).

## 1. Check or install the CLI

```bash
command -v android && android --version
# Linux x86-64 install (only when missing):
curl -fsSL https://dl.google.com/android/cli/latest/linux_x86_64/install.sh | bash
```

Pass `--sdk=/path/to/Android/sdk` when the SDK is not auto-discovered. Use
`android help COMMAND` for any subcommand's current flags.

## 2. SDK and project inspection

```bash
android sdk list --all
android sdk install platforms/android-36   # MonoUI compileSdk = 36
android describe                            # discover build targets and APK paths
android analyze app/build/outputs/apk/release/app-release.apk
```

`android analyze` inspects APK/AAB/JAR/AAR artifacts and reports size and
packaging details. For MonoUI's APK budget use the repo's deterministic gate:

```bash
.agents/skills/monoui-zero-bloat-java/scripts/check_apk_budget.sh
```

## 3. Live UI inspection on a device or emulator

Use one connected device automatically, or pass `--device=SERIAL` (list serials
with `adb devices`).

```bash
android layout                             # JSON UI tree of visible/interactive nodes
android layout --full                      # include all nodes
android screen capture -o /tmp/monoui-screen.png
android screen capture --annotate -o /tmp/monoui-annotated.png
android screen resolve --screenshot /tmp/monoui-annotated.png --string "#3"
```

Always inspect captured PNGs visually. `layout` nodes expose `text`, `resource-id`,
`content-desc`, `interactions`, `state`, `bounds`, `center`, `off-screen`, `hidden`,
and `disabled`. Refer to `references/android-cli-commands.md` for input mapping.

## 4. Drive MonoUI with exact coordinates

Tap or swipe using `bounds`/`center` values from `android layout`:

```bash
adb shell input tap 540 1200
adb shell input swipe 540 1600 540 600 500
adb shell input text 'MonoUI'
```

MonoUI package is `com.monoui.app`; studio hub component is
`com.monoui.app/.MainActivity` and the B&W HOME launcher is
`com.monoui.app/.MonoHomeActivity`. For foldable/tablet width checks use
`injecting-input-and-state` (`wm size` / `wm density`).

## 5. Run APKs and emulators

```bash
android run --help                         # deploy/launch an APK on a device
android emulator --help                    # AVD lifecycle commands
android help emulator                      # exact flags for your CLI version
android docs search "edge-to-edge Android 16"  # official docs search
```

Do not guess flags when a subcommand differs by version; read `--help` first.

## 6. Journey-test contract

When executing a journey file, evaluate each action sequentially and exactly as
written. Actions that say check or verify inspect the current screen without
interaction; actions that say tap/type perform the UI interaction and verify the
app does not crash. If an action cannot be performed, mark the journey failed.
Report results as PASS/FAIL with commands and screenshots.

## 7. Verification checklist

- [ ] `android layout` returns JSON for `com.monoui.app` on the target device.
- [ ] Screenshots are written under `/tmp/monoui-qa`, not into the repo.
- [ ] `android analyze` reported release APK size matches `check_apk_budget.sh`.
- [ ] No Gradle or AVD command was run in a way that mutates MonoUI source.

## References

- Read `references/android-cli-commands.md` for the full command/flag cheat sheet.
- Read `.agents/skills/injecting-input-and-state/SKILL.md` for `wm size`/`wm density` QA.
- Read `.agents/skills/android-emulator-skill/SKILL.md` for scripted emulator automation.
