**PRE-FLIGHT MANDATE:** Before running any checks or edits, read `AGENTS.md` and the current `.agents/skills/` rules (`monoui-zero-bloat-java`, `play-store-zero-priv-security`, `android-monet-oem-compat`, `android-bitmap-wallpaper`, `adversarial-android-review`, and the vendored Android testing/emulator skills). Export `JAVA_HOME=/home/boss/.local/opt/jdk17`, prepend `$JAVA_HOME/bin` to `PATH`, export `ANDROID_HOME=/home/boss/Android/Sdk` (and prepend `platform-tools` / `cmdline-tools`), set `PYTHONDONTWRITEBYTECODE=1`, and enforce a `120s` timeout on every shell, Gradle, ADB, and review command (cleaning up all temporary AVDs, emulator PIDs, and `/tmp/monoui-*` fixtures afterward). Never read, print, log, or commit keystore passwords or private keys.

# Pre-Release Full QA & Go/No-Go Verification Prompt: MonoUI v1.3.0
## End-to-End Release Readiness Audit (Binaries, Signing, Play Safety, Multi-API Matrix, Stress/Edge Cases & Hardware Protocol)

---

## 1. Fixed Goal & Core Rules
Execute a ruthless, evidence-backed **pre-release verification pass** on **MonoUI v1.3.0** (`com.monoui.app`, `versionCode = 4`, `versionName = "1.3.0"`, baseline commit `c436816`) and produce an unambiguous **`GO` / `NO-GO`** release verdict.

**Non-Negotiable Rules:**
* **Verify, Don't Trust Prior Reports:** Re-run every gate and runtime assertion fresh against the current working tree. Mark anything you cannot execute in this environment as **`UNTESTED`** or **`BLOCKED`** with the exact reason—never infer or fake a `PASS`.
* **Git-Commit This Prompt First:** Save this prompt verbatim to `PROMPT_PRE_RELEASE_QA.md` in the repo root and immediately commit it (`git add PROMPT_PRE_RELEASE_QA.md && git commit -m "docs: add v1.3.0 pre-release QA and verification prompt"`).
* **Do Not Mutate Production Code Speculatively:** Run the full QA pass strictly read-only first. Only modify source files if a **real defect** is reproduced, and handle every fix in its own commit with a failing-first regression test/fixture.
* **Preserve Published Tags:** Check `git ls-remote --tags origin` before touching any tag. If code changes and `v1.3.0` is NOT on `origin`, re-tag locally only after final `PASS`. If `v1.3.0` IS already on `origin`, bump to `versionCode = 5` / `versionName = "1.3.1"` instead of force-pushing or rewriting a public tag.
* **Zero Secrets in Git/Output:** Never echo password env vars, `.properties` contents, or private key bytes. Only print public metadata (certificate DN, validity dates, SHA-256 fingerprint, APK/AAB SHA-256).

---

## 2. Orchestrator + Sub-Agent Roles (Sequential Fallback Allowed)
* **Orchestrator:** Saves & commits `PROMPT_PRE_RELEASE_QA.md`, checks Git/remote/toolchain/device state, coordinates phases, commits verified fixes only, prints final Go/No-Go report.
* **Sub-Agent A (Build, Signing & Play-Safety Verifier):** Runs Phases 1–2 and returns compact Pass/Fail tables plus exact failing excerpts only.
* **Sub-Agent B (Emulator & Stress QA Engineer):** Runs Phase 3 live matrix, high-res EXIF photo stress, CPU/memory/leak checks, UI layout checks (`360dp` compact phone, standard phone, `600dp+` tablet), and cleans up every emulator/AVD/temp fixture.
* **Sub-Agent C (Fresh Adversarial Reviewer):** Spawned ONLY if any fix is made (or to independently audit `GO` evidence) with zero prior authoring history.
* **Sub-Agent D (Scoped Fixer):** Only invoked on confirmed defects; writes failing-first test/fixture, minimal root-cause fix, hands back to Verifier + fresh Reviewer.

*(If the host tool does not support sub-agents, run each role sequentially with identical strictness.)*

---

## 3. Phase 0 — Prompt Commit, Baseline & Environment Discovery
1. Save this prompt verbatim to `PROMPT_PRE_RELEASE_QA.md` and commit it (`git add PROMPT_PRE_RELEASE_QA.md && git commit -m "docs: add v1.3.0 pre-release QA and verification prompt"`).
2. Inspect and record:
   * `git status --short`, `git log --oneline -5`, `git tag --list`, `git remote -v`, `git ls-remote --tags origin` (handle offline cleanly as `BLOCKED`).
   * Installed SDK platforms, build-tools latest version, `system-images/`, KVM availability (`/dev/kvm`), and whether `bundletool` is installed.
   * Connected ADB devices (`adb devices -l`): if a physical phone (e.g., Moto G37 Power) is connected, record manufacturer/model/API; do **not** wipe user data or change their default Home role without restoring/asking.
   * Release-signing availability: check (without printing contents) whether `MONOUI_KEYSTORE_PROPS`, `MONOUI_KEYSTORE_PATH`, `/home/boss/.local/share/monoui/keystore.properties`, or `rootProject/keystore.properties` exist.

---

## 4. Phase 1 — Static, Dependency, Signing & Artifact Audit
Run ALL checks cleanly from repo root:
1. **Full Repo Gate & Skills Validator:**
   * `.agents/skills/adversarial-android-review/scripts/run_full_gate.sh` (assert exit `0`; record exact JVM test count across all 6 suites—baseline 79+, 0 skipped/failed/errored; `lintRelease` `0 errors / 0 warnings`).
   * `python3 scripts/validate_skills.py` (assert exit `0`, record exact check count—baseline 258+).
   * `./scripts/verify_device.sh --self-test` (assert `verification_selftest=PASS`).
2. **Play-Safety Static + Negative Fixtures:**
   * Run `.agents/skills/play-store-zero-priv-security/scripts/audit_play_safety.sh` on live repo, `--apk app/build/outputs/apk/release/app-release.apk`, and `--aab app/build/outputs/bundle/release/app-release.aab` (all must exit `0` / `RESULT: PASS`).
   * Re-verify negative fixtures in `/tmp/monoui-qa-neg-*` (cleaned up immediately afterward): manifest with `INTERNET`, `QUERY_ALL_PACKAGES`, `WRITE_SECURE_SETTINGS`, `BIND_ACCESSIBILITY_SERVICE`, `allowBackup="true"`; Java source with `shizuku` or `Runtime.getRuntime().exec(`; empty source dir; `aapt2`/`dumpsys` dump containing `moe.shizuku.manager.permission.API_V23` or custom permission. All must exit non-zero.
3. **Fresh Clean Build of Both Release Artifacts:**
   * Run `./gradlew clean :app:testDebugUnitTest :app:lintRelease :app:assembleRelease :app:bundleRelease` (using `MONOUI_KEYSTORE_PROPS` + `-PrequireReleaseSigning=true` if a release keystore is configured; otherwise note **DEBUG-SIGNED BLOCKER for Play Store!**).
   * If `-PrequireReleaseSigning=true` is wired in `app/build.gradle.kts`, run a negative check with NO keystore env/props and assert Gradle fails nonzero (fail-closed proof).
4. **Binary, Manifest & Permission Truth (`$ANDROID_HOME/build-tools/<latest>/`):**
   * `aapt2 dump permissions app/build/outputs/apk/release/app-release.apk` → MUST list ONLY `android.permission.SET_WALLPAPER`.
   * `aapt2 dump badging app/build/outputs/apk/release/app-release.apk` → verify `package='com.monoui.app'`, `versionCode='4'`, `versionName='1.3.0'`, `sdkVersion:'31'`, `targetSdkVersion:'36'`, `MonoHomeActivity` (`HOME`), `MonoLiveWallpaperService` (`BIND_WALLPAPER`).
   * `stat -c%s` on both `app-release.apk` (`< 180,000` bytes; baseline `123,998`) and `app-release.aab` (baseline `117,849`).
   * `unzip -l` on both APK and AAB: zero `kotlin/`, zero `.kotlin_module`, zero bundled PNG/JPG/WebP, zero `res/layout/`, zero `shizuku` classes/assets, compiled `res/xml/mono_live_wallpaper.xml` present.
   * `zipalign -c -v 4 app/build/outputs/apk/release/app-release.apk` → `Verification successful`.
   * **Signature Audit (Critical Play Gate):**
     * `apksigner verify --verbose --print-certs app/build/outputs/apk/release/app-release.apk`
     * `keytool -printcert -jarfile app/build/outputs/bundle/release/app-release.aab`
     * Record DN, validity range, SHA-256 fingerprint, and **explicitly flag `NO-GO for Play Store` if signed by `CN=Android Debug`**.
   * `sha256sum` of both APK and AAB.
   * If `bundletool` is installed: `bundletool validate --bundle=app/build/outputs/bundle/release/app-release.aab`.
   * `./gradlew :app:dependencies --configuration releaseRuntimeClasspath` → MUST print `No dependencies`.
5. **Secret, Stale-Claim & Play-Policy Text Hygiene:**
   * Scan tracked files (`git ls-files`) for `*.jks`, `*.keystore`, `keystore.properties`, `*.pk8`, or password literals.
   * Scan `README.md`, `app/src/main/res/**`, and user-facing strings in `app/src/main/java/**` for any accidental leftover Shizuku/ADB/root/`WRITE_SECURE_SETTINGS` promises that could confuse Play Store reviewers.

---

## 5. Phase 2 — Live Emulator End-to-End & Stress QA Matrix
Test on **API 36** (required) AND check **API 31/32** (Android 12/12L) and **API 33** (Android 13) if system images are already installed (or report cleanly as `UNTESTED` if missing; do not hang on multi-GB downloads without verifying disk space & speed). Use headless `-no-window -no-audio -no-boot-anim -gpu swiftshader_indirect` and always clean up PIDs/AVDs in a `trap`.

### A. API 36 Full Functional + Stress Suite
1. **Script Verification:** Run `./scripts/verify_device.sh` → assert exit `0`.
2. **Cold-Start & Upgrade Hygiene:** Fresh install (`adb install -r`) → launch `MainActivity` and `MonoHomeActivity` → verify zero `FATAL EXCEPTION`, `ANR`, `SecurityException`, or `StrictMode` violations in `logcat -b crash` and app logcat.
3. **Zero-`QUERY_ALL_PACKAGES` App Discovery & Live Refresh:**
   * Confirm launcher apps populate in `MonoHomeActivity` drawer.
   * Install a tiny temporary test APK (`com.example.monoui_probe`), verify it appears live via `LauncherApps.Callback` without force-stopping MonoUI, launch it from the drawer, pin it to favorites, then **uninstall** it and verify it disappears cleanly from both drawer AND favorites (without wiping remaining favorites!).
4. **All 4 Icon Styles & Compact-Width Chip Check:**
   * Cycle `MONO_LIGHT`, `MONO_DARK`, `MONO_NOIR`, and `TEXT_ONLY` in `MainActivity` → verify `MonoHomeActivity` dock and drawer reflect each style cleanly (zero `ImageView` icons in `TEXT_ONLY`, crisp `>= 40dp` icons in icon modes).
   * Test **compact phone (`720x1600 @ 320dpi` = 360dp wide)** and capture UI bounds/screenshot check verifying filter chips (`True Grayscale`, `Noir`, `OLED Dimmed`, `Soft Matte`), procedural swatches (`Pure AMOLED`, `Minimal Grid`, `Mono Noise`, `Vignette Slate`), icon style chips, and primary buttons do not clip awkwardly or drop below `48dp` touch targets. Reset `wm size`/`wm density`.
5. **Favorites Cap & Search Edge Cases:**
   * Pin 6 favorites → attempt to pin a 7th → assert cap enforced cleanly with feedback and no crash; force-stop & relaunch → assert exact order persisted.
   * Search tests: prefix vs mid-word ranking, uppercase/leading whitespace, zero-match empty state, `IME_ACTION_GO` launches top match, **Auto-launch single match** toggle launches immediately when 1 match remains, non-ASCII/emoji query causes no crash.
6. **Wallpaper Studio + Real Photo EXIF & High-Res OOM Stress:**
   * Generate two temporary test photos in `/tmp/monoui-qa/` via Python/Pillow (or pure Python stdlib BMP/PNG/JPEG if Pillow unavailable):
     1. A **large colorful portrait photo** (e.g., `3000x4000` with bright R/G/B quadrants) and push to `/sdcard/Pictures/`.
     2. A **large colorful landscape photo** (e.g., `4000x3000`) and push to `/sdcard/Pictures/`.
   * Pick each through the real system Photo Picker (`ACTION_PICK_IMAGES`), apply with **Noir**, **OLED Dimmed**, and **Soft Matte** across **Both**, **Home**, and **Lock** targets; verify `dumpsys wallpaper` IDs update for the targeted surface only, zero OOM, zero `HARDWARE` bitmap crash, and **rapid double-tap** on Apply never crashes or spawns duplicate jobs.
   * Test all 4 procedural AMOLED styles (`Pure AMOLED`, `Minimal Grid`, `Mono Noise`, `Vignette Slate`).
   * **Rotation / Process-Death Survival:** Rotate landscape while photo + lock target + filter are selected → verify state survives; kill process (`am kill`) after backgrounding and reopen → verify persisted preferences restore cleanly; revoke/delete the pushed photo file → verify reopening studio falls back gracefully with zero crash.
7. **Live Wallpaper (`MonoLiveWallpaperService`) Deep Check:**
   * Save photo to live wallpaper → verify `files/live_bw_wallpaper.png` exists and is non-empty (zero stray `.tmp` files left behind).
   * Apply via **Set Live B&W Wallpaper** → switch across all 4 `LiveColorSeed` chips (`Pure Neutral`, `Cool Slate`, `Warm Ash`, `Silver Light`) → verify `dumpsys wallpaper` reflects `MonoLiveWallpaperService` and zero crashes occur.
   * **Idle Battery/CPU Sanity:** Capture `top -b -n 1` / `dumpsys cpuinfo` and `dumpsys meminfo com.monoui.app` across 10 seconds with screen idle and after turning screen off (`input keyevent 26` → wait → `224`) → confirm no runaway polling/animation loop and no continuous bitmap growth.
   * Clear live wallpaper photo → confirm graceful fallback to procedural wallpaper.
8. **Optional Pinned Shortcuts & System Intents:**
   * Long-press an app in `MonoHomeActivity` drawer → verify `Open`, `Add/Remove Favorites`, `Create B&W Shortcut`, and `App Info` work cleanly with zero crashes.
   * Tap **Open Color Correction** and **Open Wallpaper & Style** and **Set as Default Home** (`ROLE_HOME`) → verify every intent resolves cleanly without `ActivityNotFoundException` or `SecurityException`.
9. **Predictive Back, Home Reset, Memory Trim & Tablet Layout:**
   * Open App Drawer → Back (`input keyevent 4`) closes drawer, `MonoHomeActivity` stays alive; Back again on clean Home surface does NOT exit `MonoHomeActivity`.
   * Send `am send-trim-memory com.monoui.app RUNNING_CRITICAL` → reopen/scroll drawer → confirm zero recycled-bitmap crash and icons rebind cleanly.
   * Test `2560x1600 @ 320dpi` (`800dp` wide tablet) → verify centered `600dp` max column in both `MainActivity` and `MonoHomeActivity`; reset `wm size`/`wm density`.
   * Test **Dark/Light system UI mode toggle** (`cmd uimode night no` → `yes` → restore) → verify AMOLED surfaces and system bar icons stay legible.
10. **Final Crash Check & Clean Teardown:** Inspect `logcat -b crash` (0 FATAL/ANR), remove temp test APK/photos, shut down emulator, delete temporary AVD and `/tmp/monoui-qa-*`.

### B. Legacy API 31–33 Compatibility Pass (If System Images Available)
* **API 31/32 (Android 12/12L):** Confirm `ACTION_OPEN_DOCUMENT` picker launches (never `ACTION_PICK_IMAGES` crash), `onBackPressed()` closes drawer without exiting Home, `ROLE_HOME` works, `MonoLiveWallpaperService` works, zero crash.
* **API 33 (Android 13):** Confirm `ACTION_PICK_IMAGES` launches, `OnBackInvokedCallback` works cleanly, `MonoHomeActivity` drawer/favorites/wallpapers work, zero crash.
* *(If those system images are not installed locally, explicitly list them as **`UNTESTED (system image missing)`** in the final report instead of silently skipping them.)*

---

## 6. Phase 3 — Physical Hardware Protocol (Moto G37 Power)
* If `adb devices` shows a physical phone attached: run **only** non-destructive checks (`dumpsys`, `logcat -b crash`, `aapt2` / install check only if explicitly safe) without wiping user favorites or toggling their Developer Options.
* In the final report, always print a **copy-ready Manual Hardware Checklist** covering what **only the human** can verify on the real Moto G37 Power:
  1. **BHIM & UPI Tamper Test:** Uninstall Shizuku (`moe.shizuku.privileged.api`) and any old `v1.2.0` MonoUI, turn **OFF** Developer Options (including USB/Wireless debugging), force-stop & reopen **BHIM** (and one other UPI app if used) → verify normal login/PIN screen with zero root/tamper warning.
  2. **All-Apps Coverage:** Set **MonoUI** as default Home → check `FamApp`, `realme Link`, folders, dock, and **Text Only** mode.
  3. **Real Camera Photos:** Pick 1 portrait + 1 landscape shot directly from the Moto camera roll → verify EXIF orientation, crop framing, and apply speed.
  4. **Hello UI Specifics:** Verify **Open Color Correction** resolves on Hello UI; set **MonoUI B&W Wallpaper**, switch Motorola's **Colours** menu back to **Wallpaper colours** if a Basic colour was pinned, toggle screen off/on, and check palette pickup.
  5. **Gesture Nav & Daily Feel:** Test swipe-up drawer gesture, swipe-home reset, side-swipe back, and 1-day battery usage.
  6. **Play Store Pre-Submission Checklist:** Dedicated upload keystore (non-debug cert), hosted Privacy Policy URL, Data Safety form (`No data collected / No data shared`), clean store screenshots (no Shizuku/system-hack mentions).

---

## 7. Phase 4 — Defect Fix Loop (Only If Issues Are Found)
For every confirmed `BLOCKER` or `MAJOR` (or easy-win `MINOR` UX defect like clipping labels):
1. Log `[Severity] Component — Repro Steps — Expected vs Actual — Root Cause`.
2. Write a **failing-first** unit test or shell fixture (if testable).
3. Apply the minimal root-cause fix (keep `0` runtime deps, `0/0` lint, `< 180 KB` APK, `SET_WALLPAPER` only).
4. Re-run Phase 1 gates + the affected Phase 2 emulator test(s).
5. Commit separately (`fix: <concise root cause>`).
6. Spawn a **fresh Sub-Agent C** reviewing ONLY `git diff`, modified files, and the defect list until `VERDICT: PASS` (0 open defects).

---

## 8. Phase 5 — Final Go / No-Go Release Readiness Report
Return one crisp, honest report containing:
1. **Overall Release Verdict:**
   * **GitHub Release (APK):** `GO` | `NO-GO`
   * **Google Play Store (AAB):** `GO` | `NO-GO` *(explicitly `NO-GO` if debug-signed or missing upload keystore!)*
2. **Artifact & Signing Table:** APK path/bytes/SHA-256, AAB path/bytes/SHA-256, `versionCode`/`versionName`, `minSdk`/`targetSdk`, merged `aapt2 dump permissions`, `releaseRuntimeClasspath`, signing cert DN + SHA-256 (debug vs release cert).
3. **Verification Matrix:** Every check marked `PASS`, `FAIL`, `UNTESTED`, or `BLOCKED` (Phase 1 static/negative proofs, API 36 E2E + stress tests, API 31/32/33 results, physical hardware items).
4. **Defects Found & Fixed** (with commit SHAs and regression tests added), or `None`.
5. **Exact Manual Hardware & Play Console Checklist** remaining before pushing live.
6. Confirmation of clean `git status`, committed `PROMPT_PRE_RELEASE_QA.md`, and zero leftover emulators/AVDs/`/tmp/monoui-*` files.
