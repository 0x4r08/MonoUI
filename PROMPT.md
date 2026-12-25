# Master One-Shot Build Prompt: MonoUI (Orchestrator + Sub-Agent Architecture)

## 1. Fixed Goal & Hard Constraints
Build **MonoUI** (`com.monoui.app`), a production-grade, ultra-lightweight, zero-dependency, offline Android application targeting a **Moto G37 Power** (Android 14/15/16) that delivers:
1. **System-Wide Monochrome & Monet Theme Engine:** Applies true Black & White (`MONOCHROMATIC`) or custom Material You color schemes to `SystemUI` (Quick Settings tiles, volume/brightness sliders, Settings switches) while preserving all unrelated Motorola-specific customization keys (fonts, icon shapes, grid settings).
2. **Hardware Full-Screen Grayscale Controller:** Toggles Android's display daltonizer (`accessibility_display_daltonizer`) so third-party app icons, photos, and album art also render in pure black and white.
3. **Live Interactive Quick Settings Mockup:** Previews accent luminance, tile contrast, slider tint, and switch tint in real time before writing anything to the OS.
4. **Native Quick Settings Tiles:** Two lock-screen-protected tiles (`MonoThemeTileService`, `GrayscaleTileService`) that stay instantaneously synced with changes made inside the app.
5. **Immutable First-Run Backup & Safe Restore:** Snapshots the device's original theme string before the first write (even if factory-null) and restores it cleanly on demand.

**Non-Negotiable Constraints:**
* **Tech Stack:** Pure **Java 17** + **Pure Android Framework SDK** + **Programmatic Code UI** (zero XML layout files; XML is restricted strictly to `AndroidManifest.xml`, `themes.xml`, and vector drawables).
* **Zero Runtime Dependencies:** `app/build.gradle.kts` MUST have **zero** `implementation` dependencies (no `androidx.*`, no `material`, no `kotlin-stdlib`, no `gson`). Only `testImplementation` is permitted.
* **APK Size Gate:** Compiled release APK MUST be strictly **under 500,000 bytes (500 KB)** (target: 150–300 KB).
* **Permissions:** Declare ONLY `android.permission.WRITE_SECURE_SETTINGS`. Zero internet, storage, or background service permissions.
* **SDK Auto-Detection:** Inspect `$ANDROID_HOME/platforms` before writing Gradle configs. Set `compileSdk` and `targetSdk` to the highest installed API level (minimum `34`, preferred `35` or `36`), with `minSdk = 31`. Match the Gradle wrapper and AGP versions to Java 17 and the detected SDK.
* **Installable Release Signing:** Configure `signingConfig = signingConfigs.getByName("debug")` inside `buildTypes.release` so `./gradlew assembleRelease` always outputs a signed, immediately installable `app/build/outputs/apk/release/app-release.apk`.

## 2. Orchestrator + Sub-Agent Execution Architecture
You are the **Lead Orchestrator**. To prevent context bloat, eliminate confirmation bias during code review, and maximize throughput, delegate work to specialized **Sub-Agents** with strict file ownership boundaries.

### Sub-Agent Roster & Strict File Ownership
Never allow two parallel sub-agents to edit the same file. Only the Orchestrator runs `git` commands.

| Role | Scope / Exclusive File Ownership | Purpose |
| :--- | :--- | :--- |
| **Orchestrator (You)** | `PROMPT.md`, `.gitignore`, Gradle configs, `AndroidManifest.xml`, `res/`, `proguard-rules.pro`, all `git` operations | Plans phases, scaffolds repo, dispatches sub-agents, enforces contracts, merges outputs, commits after verified gates. |
| **Sub-Agent A: Core TDD Worker** | `app/src/test/java/com/monoui/app/core/*` and `app/src/main/java/com/monoui/app/core/*` | Strict TDD: writes adversarial unit tests first (confirm red), implements pure logic & system engines (confirm green). |
| **Sub-Agent B: UI Worker** *(Parallel with C)* | `app/src/main/java/com/monoui/app/ui/*` and `app/src/main/java/com/monoui/app/MainActivity.java` | Builds AMOLED programmatic Code UI, `PreviewCard`, `OnboardingView`, edge-to-edge insets, state preservation, and listener recursion guards. |
| **Sub-Agent C: Tiles & Script Worker** *(Parallel with B)* | `app/src/main/java/com/monoui/app/tiles/*` and `scripts/verify_device.sh` | Builds lock-screen-guarded, API 34+ safe `TileService` classes and the executable ADB verification script. |
| **Sub-Agent D: Build & Gate Verifier** | Read-only + Shell execution | Runs Gradle tests, Lint, dependency audit, R8 release build, `stat`, `unzip -l`, and `bash -n` in an isolated context. Returns ONLY a compact Pass/Fail matrix + exact failing lines (keeps verbose logs out of Orchestrator context). |
| **Sub-Agent E: Adversarial Principal Reviewer** | Read-only (Fresh Context Window) | Spawned with **zero prior implementation history**. Receives ONLY source files, `git diff`, lint report, and the Section 7 High-Grade Rubric. Hunts ruthlessly for bugs, security holes, lifecycle hazards, and low-effort shortcuts. |
| **Sub-Agent F: Fixer Worker** | Only files listed in Reviewer/Verifier defect report | Applies clean root-cause fixes and adds regression unit tests for every logic bug discovered. |

### Sub-Agent Operational Rules
1. **Fresh Context for Reviews:** Every invocation of **Sub-Agent E (Adversarial Reviewer)** MUST be a fresh sub-agent call with no shared implementation monologue so it cannot rationalize bugs.
2. **Compact Handoffs:** Instruct **Sub-Agent D (Build & Gate Verifier)** to suppress raw verbose logs on pass and return a concise structured report: command, exit code, exact metrics (test count, lint errors/warnings, APK bytes), and verbatim error excerpts only on failure.
3. **Graceful Fallback:** If the host tool environment does not support spawning sub-agents/tasks, execute each role sequentially yourself while strictly honoring the exact same file scopes, isolated verification passes, and hostile review rubric—never skip a role or gate.

## 3. Mandatory Git Discipline (Orchestrator Only)
1. **Commit This Prompt First:** At Phase 0, save this entire prompt verbatim to `PROMPT.md` in the project root alongside `.gitignore` and commit immediately (`git add PROMPT.md .gitignore && git commit -m "docs: add master build prompt and gitignore"`).
2. **Atomic Phase Commits:** After **Sub-Agent D** confirms a phase passes its gates, stage all changes and commit with a conventional commit message before starting the next phase.
3. **Separate Fix Commits:** Every autonomous review-and-fix round MUST be committed separately (`fix: <concise root cause summary from review round N>`) so `git log` proves what was caught and resolved.

## 4. Exact Project Structure
```text
MonoUI/
├── PROMPT.md
├── .gitignore
├── settings.gradle.kts
├── build.gradle.kts
├── scripts/
│   └── verify_device.sh
└── app/
    ├── build.gradle.kts
    ├── proguard-rules.pro
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml
        │   ├── res/
        │   │   ├── drawable/
        │   │   │   ├── ic_tile_mono.xml
        │   │   │   └── ic_tile_gray.xml
        │   │   ├── mipmap-anydpi-v26/
        │   │   │   └── ic_launcher.xml
        │   │   └── values/
        │   │       └── themes.xml
        │   └── java/com/monoui/app/
        │       ├── MainActivity.java
        │       ├── core/
        │       │   ├── ThemeStyle.java
        │       │   ├── ThemeJsonMerger.java
        │       │   ├── ColorMath.java
        │       │   ├── ThemeEngine.java
        │       │   ├── GrayscaleEngine.java
        │       │   └── PresetStore.java
        │       ├── ui/
        │       │   ├── UiFactory.java
        │       │   ├── PreviewCard.java
        │       │   └── OnboardingView.java
        │       └── tiles/
        │           ├── MonoThemeTileService.java
        │           └── GrayscaleTileService.java
        └── test/java/com/monoui/app/core/
            ├── ThemeJsonMergerTest.java
            └── ColorMathTest.java

5. Explicit Implementation Specifications
A. Build, R8 & Manifest (Orchestrator)

    app/build.gradle.kts:

        Java 17 sourceCompatibility and targetCompatibility.

        buildTypes.release: isMinifyEnabled = true, isShrinkResources = true, signingConfig = signingConfigs.getByName("debug"), proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro").

        dependencies: ONLY testImplementation("junit:junit:4.13.2") and testImplementation("org.json:json:20240303").

    proguard-rules.pro: Explicitly keep MainActivity, MonoThemeTileService, and GrayscaleTileService (and their manifest-invoked lifecycle methods) cleanly under R8.

    AndroidManifest.xml:

        Include xmlns:tools="http://schemas.android.com/tools".

        <uses-permission android:name="android.permission.WRITE_SECURE_SETTINGS" tools:ignore="ProtectedPermissions" />

        <application android:allowBackup="false" android:theme="@style/Theme.MonoUI" ...>

        Explicit android:exported on every component.

        Both TileService entries declare android:exported="true", android:permission="android.permission.BIND_QUICK_SETTINGS_TILE", and <action android:name="android.service.quicksettings.action.QS_TILE" />.

    res/values/themes.xml: Inherit android:Theme.DeviceDefault.DayNight.NoActionBar; set pure black #000000 window background and transparent status/navigation bars for edge-to-edge rendering.

B. Core Pure Logic & System Engines (Sub-Agent A — Decoupled Contract)

    Zero Android Imports in Pure Logic: ThemeStyle, ThemeJsonMerger, and ColorMath MUST contain zero android.* imports so they run natively on the JVM.

    Decoupled Tile Sync (Enables Clean Phase 1 Compile & Parallel Phase 2): Inside ThemeEngine and GrayscaleEngine, trigger Quick Settings tile refreshes using string component class names:

        new ComponentName(context.getPackageName(), "com.monoui.app.tiles.MonoThemeTileService")

        new ComponentName(context.getPackageName(), "com.monoui.app.tiles.GrayscaleTileService")

        This prevents compile-time dependency on com.monoui.app.tiles.* during Phase 1.

    ThemeStyle.java:

        Strict enum allowlist: MONOCHROMATIC, SPRITZ, TONAL_SPOT, VIBRANT, EXPRESSIVE.

        Null/case-safe fromString(String name) defaulting to MONOCHROMATIC.

    ThemeJsonMerger.java:

        Keys: android.theme.customization.system_palette, android.theme.customization.theme_style, android.theme.customization.color_source, _applied_timestamp.

        normalizeHex(String rawHex): Rejects null, trims whitespace, strips leading #, uppercases, validates strictly against ^[0-9A-F]{6}$, throws IllegalArgumentException otherwise.

        merge(String existingJson, String hexColor, ThemeStyle style, long timestampMillis):

            Parses existingJson into JSONObject (on null, blank, or malformed/non-object JSON, catches JSONException and initializes new JSONObject()).

            Preserves ALL unrelated existing keys (Motorola fonts, icon shapes, grids, nested values).

            Writes normalized system_palette, style.name(), "preset" for color_source, and timestampMillis for _applied_timestamp.

        stripColorKeys(String existingJson, long timestampMillis): Removes only the 3 color keys, updates _applied_timestamp, preserves everything else.

        extractStyle(String existingJson) & extractPalette(String existingJson): Fault-tolerant readers returning safe defaults on missing/malformed inputs.

    ColorMath.java:

        parseHexToRgb(String hex) → int[]{r, g, b} (reuses strict hex validation).

        toLuminanceGray(int r, int g, int b) → perceptual luminance Math.round(0.299 * r + 0.587 * g + 0.114 * b) clamped [0, 255], packed as 0xFF000000 | (lum << 16) | (lum << 8) | lum.

        isLightColor(int argb) → luminance >= 128 (selects #000000 vs #FFFFFF foreground contrast).

        computePreviewAccent(String hex, ThemeStyle style) → pure grayscale for MONOCHROMATIC, low-saturation blend (75% luminance gray + 25% hue) for SPRITZ, direct RGB for other styles.

    PresetStore.java:

        SharedPreferences ("monoui_prefs", MODE_PRIVATE).

        saveBackupIfAbsent(String rawJson): Uses a boolean sentinel has_backup so even an initially null factory setting is faithfully recorded once and never overwritten on subsequent applies.

        Persists and reads last applied hex (FFFFFF default) and ThemeStyle (MONOCHROMATIC default).

    ThemeEngine.java:

        Setting key: "theme_customization_overlay_packages".

        hasPermission(Context): Checks WRITE_SECURE_SETTINGS.

        applyTheme(Context, String hex, ThemeStyle style): Reads current string → PresetStore.saveBackupIfAbsent → ThemeJsonMerger.merge → writes via Settings.Secure.putString inside try/catch (SecurityException). On success, persists last applied state and calls TileService.requestListeningState(...) for MonoThemeTileService.

        resetToDefault(Context): Restores exact backup (bumping _applied_timestamp so SystemUI reloads immediately), or calls stripColorKeys if backup was null/blank. Syncs MonoThemeTileService.

        isMonochromeActive(Context): Checks if current theme_style is MONOCHROMATIC.

        getCurrentStyle(Context) and getCurrentPalette(Context): Read current live values safely.

    GrayscaleEngine.java:

        isEnabled(ContentResolver): Returns true iff accessibility_display_daltonizer_enabled == 1 AND accessibility_display_daltonizer == 0.

        setEnabled(Context, boolean enable): Wrapped in try/catch (SecurityException). Sets enabled=1, daltonizer=0 when true; enabled=0, daltonizer=-1 when false. On success, calls TileService.requestListeningState(...) for GrayscaleTileService.

C. Programmatic Code UI (Sub-Agent B)

    Visual Craft: AMOLED Black (#000000), Dark Surface Cards (#111111 with 1dp #262626 border and 16dp corner radius), Crisp White (#FFFFFF) primary buttons, High-Contrast Grey (#A0A0A0) secondary text. All dimensions strictly in dp/sp (zero raw pixel magic numbers). All interactive buttons, chips, and switches MUST meet a minimum 48dp touch target height.

    Edge-to-Edge & System Bars: Attach View.OnApplyWindowInsetsListener reading WindowInsets.Type.systemBars() to apply dynamic top/bottom padding without cumulative padding bugs on re-dispatch. Keep status/navigation bar icons light-on-black via WindowInsetsController.

    Configuration-Change & Lifecycle Safety:

        Applying a Monet theme triggers an immediate Android configuration change that destroys and recreates MainActivity. Implement onSaveInstanceState / onRestoreInstanceState so unsaved hex edits and selected ThemeStyle survive seamlessly.

        Sync live permission state, GrayscaleEngine.isEnabled, and PreviewCard inside onResume().

        Guard programmatic Switch.setChecked(...) updates with a boolean isSyncingUi flag so syncing UI state NEVER recursively fires OnCheckedChangeListener and writes back to Settings.Secure.

    OnboardingView.java: Displays selectable monospace ADB command (adb shell pm grant com.monoui.app android.permission.WRITE_SECURE_SETTINGS), "Copy Command" button (ClipboardManager + Toast), and "Verify Permission" button.

    PreviewCard.java: Live Motorola Quick Settings mockup:

        2 squircle tiles: 1 Active (tinted with ColorMath.computePreviewAccent + contrast-aware icon/label via ColorMath.isLightColor) and 1 Inactive (#1C1C1E).

        1 live SeekBar (volume slider) + 1 live Switch tinted dynamically via ColorStateList.

    MainActivity.java:

        Sections: Header (MonoUI + live status pill) → PreviewCard → One-Tap Presets (Pure Monochrome FFFFFF/MONOCHROMATIC, Stealth Dark 1A1A1A/MONOCHROMATIC, Muted Slate 808080/SPRITZ) → Style chips (ThemeStyle.values()) + 6-digit Hex EditText with live inline validation (red border + disabled Apply button on invalid hex) → Hardware Full-Screen Grayscale switch card → Action row (Apply Theme + Reset to Default).

        Catch any runtime permission loss (false return from engine / SecurityException) and switch cleanly back to OnboardingView with a clear Toast—never crash.

D. Quick Settings Tiles & Device Verification Script (Sub-Agent C)

    MonoThemeTileService.java & GrayscaleTileService.java:

        onStartListening(): Sync Tile.STATE_ACTIVE / Tile.STATE_INACTIVE and subtitle (On / Off) with ThemeEngine / GrayscaleEngine, then call updateTile().

        onClick():

            Lock-Screen Guard: if (isLocked()) { unlockAndRun(this::handleToggle); } else { handleToggle(); }.

            API 34+ Safe Missing-Permission Launch: If !ThemeEngine.hasPermission(this), create launch Intent for MainActivity with Intent.FLAG_ACTIVITY_NEW_TASK:

                If Build.VERSION.SDK_INT >= 34: startActivityAndCollapse(PendingIntent.getActivity(this, requestCode, intent, PendingIntent.FLAG_IMMUTABLE)).

                Else: startActivityAndCollapse(intent).

    scripts/verify_device.sh:

        Executable (chmod +x), POSIX-clean (set -euo pipefail), passing bash -n scripts/verify_device.sh.

        Checks ADB connection → backs up theme_customization_overlay_packages to backup_moto_theme.txt → installs app-release.apk → clears logcat → launches MainActivity → sleeps 2s → asserts zero FATAL EXCEPTION / AndroidRuntime crash → grants WRITE_SECURE_SETTINGS → relaunches MainActivity → asserts zero SecurityException → prints concise on-device verification checklist.

6. Automated Testing & Gate Verifier Protocol (Sub-Agent D)
Gate 1: Adversarial JVM Unit Tests (./gradlew testDebugUnitTest)

    ThemeJsonMergerTest.java MUST test:

        Preserves unrelated Motorola keys (font, adaptive_icon_shape, nested/numeric values) during merge.

        Overwrites system_palette, theme_style, color_source ("preset"), and _applied_timestamp.

        Fault tolerance on null, "", "   ", "{broken", and "[]" inputs.

        Hex normalization & rejection: accepts "#ff00aa", " 00ff00 ", "FFFFFF"; rejects null, "", "#FFF", "12345", "1234567", "ZZZZZZ", "#12345G", Unicode/emoji.

        stripColorKeys() removes only the 3 color keys, preserves Motorola keys, and updates _applied_timestamp.

        extractStyle() and extractPalette() handle valid, missing, unknown-style, and corrupt JSON safely.

    ColorMathTest.java MUST test:

        Valid/invalid hex parsing and boundary values (000000, FFFFFF, FF0000, 00FF00, 0000FF).

        Exact perceptual luminance calculation and [0, 255] clamping.

        isLightColor() threshold accuracy (FFFFFF → true, 000000 → false, mid-grey boundary 7F7F7F vs 808080).

        computePreviewAccent() outputs pure R==G==B grayscale for MONOCHROMATIC, desaturated hue for SPRITZ, and full RGB for VIBRANT.

Gate 2: Full Build, Lint, Bloat & Binary Audit

Sub-Agent D runs ALL SIX checks and returns a compact Pass/Fail report:

    ./gradlew testDebugUnitTest → 100% pass, 0 skipped.

    ./gradlew lintRelease → 0 errors AND 0 warnings (no lazy suppressions).

    ./gradlew :app:dependencies --configuration releaseRuntimeClasspath → MUST print No dependencies.

    ./gradlew assembleRelease → succeeds cleanly and outputs app/build/outputs/apk/release/app-release.apk.

    stat -c%s app/build/outputs/apk/release/app-release.apk → strictly < 500,000 bytes (500 KB).

    unzip -l app/build/outputs/apk/release/app-release.apk + bash -n scripts/verify_device.sh → zero accidental library assets, kotlin/ metadata, or shell syntax errors.

7. High-Grade Adversarial Review Rubric & Self-Healing Loop (Sub-Agent E + F)

After Phase 2 passes Gate 2, launch an Autonomous Review & Self-Healing Loop (up to 4 iterations; exit early only when a fresh Sub-Agent E pass certifies 0 defects across all 6 dimensions).
High-Grade Review Rubric (Pass/Fail Per Dimension — Zero Low-Effort Compromises)

Instruct Sub-Agent E (Adversarial Principal Android Security & Systems Engineer) to audit every file, git diff, app/build/reports/lint-results-release.txt, and unzip -l output against:

    Architecture & Zero-Bloat Purity: Zero implementation deps, zero unused imports, zero dead code, zero TODO/FIXME stubs, zero android.* imports in ThemeStyle/ThemeJsonMerger/ColorMath, clean R8 rules.

    System Safety & Security Hardening: Every Settings.Secure write guarded by try/catch (SecurityException); both TileService classes enforce isLocked() → unlockAndRun(...), BIND_QUICK_SETTINGS_TILE, and API 34+ PendingIntent; immutable first-run backup handles factory null via sentinel; strict regex + enum allowlist before every write; resetToDefault() bumps _applied_timestamp even when restoring backup so SystemUI reloads immediately.

    Configuration Change & Lifecycle Resilience: MainActivity preserves state across Monet-triggered Activity recreation (onSaveInstanceState), avoids listener recursion during onResume() sync (isSyncingUi), leaks no static Context/View references, and handles permission revocation mid-session gracefully.

    UI/UX Craft & Edge-to-Edge Precision: Zero raw pixel sizes, all interactive targets >= 48dp, non-cumulative WindowInsets padding, live inline hex validation preventing invalid apply calls, contrast-safe PreviewCard text/icons, immediate Quick Settings tile sync via TileService.requestListeningState.

    Test Depth & Regression Proof: Adversarial edge-case coverage (not just happy paths), and every logic bug discovered in review gets a new regression unit test proving it cannot recur.

    Binary & Build Integrity: Signed release APK < 500 KB, R8-minified, 0 lint errors, 0 lint warnings, zero runtime deps, clean verify_device.sh.

Loop Protocol (Orchestrator-Driven)

    Spawn fresh Sub-Agent E (Adversarial Reviewer) with source files, lint report, APK listing, and the 6-point Rubric. Require a structured response: VERDICT: PASS | FAIL + numbered Defect List ([Severity] File:Line — Root Cause — Required Fix).

    If VERDICT: FAIL:

        Spawn Sub-Agent F (Fixer Worker) scoped strictly to the reported files to apply root-cause fixes and add regression unit tests.

        Spawn Sub-Agent D (Build & Gate Verifier) to re-run ALL Gate 2 checks.

        Orchestrator commits fixes (git add . && git commit -m "fix: resolve review round N defects").

        Loop back to Step 1 with a fresh Sub-Agent E.

    Exit loop ONLY when Sub-Agent E returns VERDICT: PASS with 0 defects AND Sub-Agent D confirms 100% Gate 2 pass.

8. End-to-End Phased Execution Workflow

    Phase 0 (Prompt & Scaffold — Orchestrator):

        git init, save this prompt verbatim to PROMPT.md, create .gitignore, commit: docs: add master build prompt and gitignore.

        Inspect $ANDROID_HOME/platforms, configure Gradle wrapper + build.gradle.kts + app/build.gradle.kts + proguard-rules.pro + AndroidManifest.xml + vector drawables + themes.xml. Commit: chore: init zero-dependency Android project.

    Phase 1 (Core Logic & Strict TDD — Sub-Agent A → Sub-Agent D):

        Dispatch Sub-Agent A to write ThemeJsonMergerTest.java & ColorMathTest.java first (confirm red), then implement com.monoui.app.core.* (confirm green).

        Dispatch Sub-Agent D to run ./gradlew testDebugUnitTest.

        Orchestrator commits: feat: implement core theme and grayscale engines with unit tests.

    Phase 2 (Parallel Feature Build — Sub-Agent B || Sub-Agent C → Sub-Agent D):

        Dispatch Sub-Agent B (UI Worker) and Sub-Agent C (Tiles & Script Worker) in parallel on their strictly disjoint file sets.

        Once both return, dispatch Sub-Agent D to run ALL 6 checks of Gate 2.

        If Gate 2 fails, dispatch Sub-Agent F to fix and re-run Sub-Agent D until green.

        Orchestrator commits UI and Tiles cleanly (feat: build programmatic Code UI, Quick Settings tiles, and ADB verify script).

    Phase 3 (Autonomous Adversarial Review & Self-Healing — Sub-Agent E → F → D):

        Run the Section 7 Review-Fix-Verify loop until a fresh Sub-Agent E returns VERDICT: PASS (0 defects) and Sub-Agent D confirms all Gate 2 checks pass.

    Phase 4 (Final Sign-Off & Tag — Orchestrator):

        Tag release: git tag v1.0.0.

        Print a concise final audit report containing:

            Detected compileSdk / targetSdk

            Total JVM unit tests passed (including regression tests added during review)

            Lint error and warning counts (must be 0 / 0)

            releaseRuntimeClasspath result (No dependencies)

            Exact release APK size in bytes and KB

            Number of autonomous review rounds executed + bulleted summary of every bug caught and fixed
