*PRE-FLIGHT MANDATE:** Before planning, delegating, or writing any code, read `AGENTS.md` and the current `.agents/skills/` rules. Export `JAVA_HOME=/home/boss/.local/opt/jdk17`, prepend `$JAVA_HOME/bin` to `PATH`, set `PYTHONDONTWRITEBYTECODE=1`, and enforce a `120s` per-command timeout on all shell, Gradle, ADB, and review commands (with explicit cleanup of any emulator/AVD processes and `/tmp/monoui-*` fixtures) so no step stalls. Keep `MonoUI`'s existing release-signing setup intact if present and never read, print, or commit keystore passwords or private keys.

# Master One-Shot Pivot Prompt: MonoUI v1.3.0
## Play Store–Ready, Zero-Shizuku, UPI/BHIM-Safe B&W Launcher + Wallpaper Studio (Android 12–17 / API 31–37)

---

## 1. Fixed Goal & Non-Negotiable Constraints

Pivot **MonoUI v1.2.0** (`com.monoui.app`, baseline commit `cbb20e7`) into **MonoUI v1.3.0**, a **zero-Shizuku, zero-root, zero-Accessibility, zero-runtime-dependency, Play Store–aligned Black & White Launcher + Wallpaper Studio** that:
1. Never triggers UPI/banking tamper checks (e.g., BHIM) caused by Shizuku, debugging flags, or Accessibility services.
2. Turns **100% of installed launchable apps** into uniform black & white icons via an optional built-in **B&W Home Launcher Mode (`CATEGORY_HOME`)**—requiring no external icon pack, no Shizuku, and no `QUERY_ALL_PACKAGES` permission.
3. Provides an optional **Text-Only Minimal Mode** (zero icons, crisp AMOLED typography) inside the launcher.
4. Delivers a complete **B&W Wallpaper Studio** (gallery photo `ColorMatrix` filters + 4 zero-asset procedural AMOLED styles) plus an optional static-render **`MonoLiveWallpaperService`** exposing custom `WallpaperColors` via `onComputeColors()` and `notifyColorsChanged()`.
5. Provides a **1-Tap Native Grayscale Shortcut** opening Android's built-in **Color Correction** / **Accessibility** settings (zero restricted permissions) and **Optional Pinned B&W Shortcuts** (`ShortcutManager.requestPinShortcut`) for users staying on their OEM launcher.
6. Supports **Android 12 through Android 17 (API 31–37)** across phones, foldables, and tablets (`600dp` responsive layout, mandatory edge-to-edge, predictive back).

### Non-Negotiable Hard Constraints
* **Tech Stack:** Pure **Java 17** + **Pure Android Framework SDK** + **Programmatic Code UI**.
  * `app/src/main/res/layout/` is **STRICTLY FORBIDDEN**.
  * XML is strictly limited to `AndroidManifest.xml`, `res/values/themes.xml`, vector drawables in `res/drawable/`, `res/mipmap-anydpi/ic_launcher.xml`, and `res/xml/mono_live_wallpaper.xml` (required by Android's `WallpaperService` metadata contract).
* **Zero Runtime Dependencies (Restored Full Purity):**
  * `app/build.gradle.kts` MUST have **ZERO** `implementation`, `api`, or `compileOnly` dependencies (remove `dev.rikka.shizuku:api`, `dev.rikka.shizuku:provider`, and `androidx.annotation:annotation`).
  * Only `testImplementation("junit:junit:4.13.2")` and `testImplementation("org.json:json:20240303")` are permitted.
  * Disable `aidl` in `buildFeatures` (`aidl = false` or remove `buildFeatures.aidl = true`).
* **Play Store–Safe Minimal Permissions:**
  * Requested `<uses-permission>` in the **merged** release APK and AAB MUST be **ONLY** `android.permission.SET_WALLPAPER`.
  * **FORBIDDEN** (fail closed if present in source OR merged APK/AAB via `aapt2 dump permissions`):
    * `android.permission.INTERNET`
    * `android.permission.WRITE_SECURE_SETTINGS`
    * `moe.shizuku.manager.permission.API_V23`
    * `android.permission.QUERY_ALL_PACKAGES`
    * `android.permission.BIND_ACCESSIBILITY_SERVICE`
    * `android.permission.READ_MEDIA_IMAGES` / `READ_EXTERNAL_STORAGE` / `WRITE_EXTERNAL_STORAGE`
    * `android.permission.REQUEST_DELETE_PACKAGES` (users uninstall via the **App Info** screen with zero extra permissions)
    * `android.permission.RECEIVE_BOOT_COMPLETED` / foreground service permissions
  * Manifest `<application>` keeps `android:allowBackup="false"` (zero cloud backup of user favorites/wallpaper files).
* **Version & SDK Targets:**
  * `minSdk = 31` (Android 12), `compileSdk = 36`, `targetSdk = 36` (Android 16 — meets Google Play's August 31, 2026 requirement).
  * `versionCode = 4`, `versionName = "1.3.0"`.
* **Binary & Artifact Gates:**
  * Release APK (`assembleRelease`): strictly **under 180,000 bytes (180 KB)** (expected ~75–120 KB after removing Shizuku). Zero bundled PNG/JPG/WebP assets, zero `kotlin/` metadata.
  * Release App Bundle (`bundleRelease`): MUST build cleanly and output `app/build/outputs/bundle/release/app-release.aab` (Google Play submission artifact), passing the exact same permission and R8 hygiene checks.
* **Shizuku Eradication Proof:** Zero remaining occurrences of `shizuku`, `IPrivilegeService`, `WRITE_SECURE_SETTINGS`, `ShizukuGrant`, `pm grant`, or `content update` anywhere in `app/src/main/**`, `app/build.gradle.kts`, or `app/proguard-rules.pro`.

---

## 2. Orchestrator + Sub-Agent Execution Architecture

You are the **Lead Orchestrator**. Inspect the live repository first (`git status`, `app/build.gradle.kts`, `AndroidManifest.xml`, `app/proguard-rules.pro`, existing `core/`, `ui/`, `grant/`, `tiles/`, `.agents/skills/`, `scripts/`), then delegate using specialized **Sub-Agents** with strictly disjoint file ownership. **Only the Orchestrator runs `git` commands.**

| Role | Exclusive File Ownership | Responsibility |
| :--- | :--- | :--- |
| **Orchestrator (You)** | `PROMPT_V1.3.md`, `app/build.gradle.kts`, `app/proguard-rules.pro`, `app/src/main/AndroidManifest.xml`, `app/src/main/res/**`, `AGENTS.md`, `README.md`, `scripts/verify_device.sh`, deletions of legacy Shizuku/tile/theme-override files, all `git` operations | Audits baseline, commits prompt, updates Gradle/Manifest/XML/R8, removes obsolete v1.2 files, updates docs, orchestrates sub-agents, runs commits & `v1.3.0` tag. |
| **Sub-Agent A: Core & TDD Worker** | `app/src/main/java/com/monoui/app/core/**` and `app/src/test/java/com/monoui/app/core/**` | Strict TDD (tests red first → code green): updates `ApiCapabilities`, `OemProfile`, `WallpaperMath`, adds `AppCatalogFilter`, `IconRenderMath`, `MonoPreferences`, `AppCatalog`, `IconGrayscaleRenderer`, `ShortcutPinHelper`, `SystemSettingsNavigator`, updates `WallpaperEngine` (adds app-private live wallpaper export), keeps `ColorMath`. |
| **Sub-Agent B: UI, Launcher & Live Wallpaper Worker** | `app/src/main/java/com/monoui/app/ui/**`, `app/src/main/java/com/monoui/app/MainActivity.java`, `app/src/main/java/com/monoui/app/MonoHomeActivity.java`, `app/src/main/java/com/monoui/app/wallpaper/MonoLiveWallpaperService.java` | Builds `MonoHomeActivity` (B&W launcher + Text-Only Minimal mode + predictive back), `MonoLiveWallpaperService` (`onComputeColors` + static canvas draw), upgraded `PreviewCard` / `WallpaperSectionView` / `HomeSectionView` / `GrayscaleShortcutView`, and clean `MainActivity` studio hub. |
| **Sub-Agent C: Build, Guardrail & Emulator Verifier** | Read-only + Shell / Emulator execution | Runs JVM tests, `lintRelease`, dependency purity check, `assembleRelease`, `bundleRelease`, `aapt2 dump permissions` on APK, APK/AAB byte & entry audits, `audit_play_safety.sh` pos+neg fixtures, `validate_skills.py`, `scripts/verify_device.sh`, and live API 36 emulator E2E + cleanup. Returns compact Pass/Fail report + exact failing lines only. |
| **Sub-Agent D: Adversarial Principal Reviewer** | Read-only (**Fresh Context Window**) | Spawned with **zero prior authoring history**. Audits source, `git diff`, lint report, merged permissions, and Section 7 Rubric. Scopes Round 1 to the full repo delta and subsequent rounds strictly to modified files + callers so reviews stay fast (< 10 min). |
| **Sub-Agent E: Fixer Worker** | Only files named in Reviewer/Verifier defect report | Fixes root causes cleanly and adds failing-first regression unit tests for every logic defect found. |
| **Sub-Agent F: Skills & Guardrail Maintainer** *(Parallel with B after Phase 1 contracts lock)* | `.agents/skills/**` (`monoui-zero-bloat-java`, `android-monet-oem-compat`, `android-bitmap-wallpaper`, `adversarial-android-review`, replaces/updates `shizuku-ipc-hardening` → `play-store-zero-priv-security` + `audit_play_safety.sh`), `scripts/validate_skills.py` | Updates repo skills, guardrails, and validator to enforce the Play-safe zero-Shizuku v1.3.0 baseline (zero `implementation` deps, `audit_play_safety.sh` checking source + `aapt2` merged permissions, APK `< 180 KB`, `res/xml/mono_live_wallpaper.xml` allowed while `res/layout/` forbidden). |

**Graceful Fallback:** If the host runtime does not support spawning sub-agents, run each role sequentially while honoring identical file ownership, TDD ordering, negative fixtures, and fresh-pass hostile review criteria.

---

## 3. Mandatory Git Discipline (Orchestrator Only)
1. **Commit This Prompt While Creating It:** Save this entire prompt verbatim to `PROMPT_V1.3.md` in the repo root and immediately stage and commit it (`git add PROMPT_V1.3.md && git commit -m "docs: add v1.3.0 Play Store zero-Shizuku master prompt"`).
2. **Atomic Phase Commits:** Only commit a phase after **Sub-Agent C** confirms its gates pass.
3. **Separate Fix Commits:** Commit every review-and-fix iteration separately (`fix: resolve v1.3.0 review round N defects`).
4. **Release Key Safety:** Never modify, print, or commit any keystore or `keystore.properties` file. If `build.gradle.kts` already has external release-signing support (`MONOUI_KEYSTORE_PROPS` / `-PrequireReleaseSigning=true`), preserve it unchanged; otherwise retain clean debug signing for local verification with zero hardcoded secrets.
5. **Release Tag:** Tag the final verified commit `v1.3.0` (`git tag v1.3.0`).

---

## 4. Exact Repository Delta

### Files to REMOVE (Zero Dead Shizuku / Privileged Code)
* `app/src/main/aidl/` (entire directory — `IPrivilegeService.aidl`)
* `app/src/main/java/com/monoui/app/grant/` (`ShizukuGranter.java`, `ShizukuGrantService.java`)
* `app/src/main/java/com/monoui/app/tiles/` (`MonoThemeTileService.java`, `GrayscaleTileService.java`)
* `app/src/main/java/com/monoui/app/core/CommandRunner.java`
* `app/src/main/java/com/monoui/app/core/IconCommandParser.java`
* `app/src/main/java/com/monoui/app/core/ThemeEngine.java`
* `app/src/main/java/com/monoui/app/core/ThemeJsonMerger.java`
* `app/src/main/java/com/monoui/app/core/GrayscaleEngine.java`
* `app/src/main/java/com/monoui/app/core/PresetStore.java`
* `app/src/main/java/com/monoui/app/ui/OnboardingView.java`
* `app/src/main/java/com/monoui/app/ui/IconThemeSectionView.java`
* `app/src/main/java/com/monoui/app/core/IconThemeEngine.java`
* `app/src/test/java/com/monoui/app/core/CommandRunnerTest.java`
* `app/src/test/java/com/monoui/app/core/IconCommandParserTest.java`
* `app/src/test/java/com/monoui/app/core/ThemeJsonMergerTest.java`
* `.agents/skills/shizuku-ipc-hardening/` (replaced by `.agents/skills/play-store-zero-priv-security/`)

*(Also check if `ThemeStyle.java` is still used; if unused after removing `ThemeJsonMerger`/`ThemeEngine`, remove it cleanly to avoid dead code.)*

### Files to KEEP, UPDATE, or CREATE
```text
MonoUI/
├── PROMPT_V1.3.md                                              [NEW — committed in Phase 0]
├── AGENTS.md                                                   [UPDATE: v1.3.0 zero-dep Play-safe router]
├── README.md                                                   [UPDATE: normal-user zero-setup guide]
├── scripts/
│   ├── validate_skills.py                                      [UPDATE: Play-safe v1.3.0 contracts]
│   └── verify_device.sh                                        [UPDATE: Play-safe E2E + --self-test]
├── .agents/skills/
│   ├── play-store-zero-priv-security/                          [NEW: replaces shizuku-ipc-hardening]
│   │   ├── SKILL.md
│   │   ├── references/play-policy-checklist.md
│   │   └── scripts/audit_play_safety.sh
│   ├── monoui-zero-bloat-java/                                 [UPDATE: 0 runtime deps, <180KB, AAB]
│   ├── android-monet-oem-compat/                               [UPDATE: zero-priv API 31-37 + OEM shortcuts]
│   ├── android-bitmap-wallpaper/                               [UPDATE: icon grayscale + live wallpaper]
│   └── adversarial-android-review/                             [UPDATE: v1.3.0 Play-safe rubric & gate]
└── app/
    ├── build.gradle.kts                                        [UPDATE: 0 runtime deps, aidl=false, v1.3.0/code 4]
    ├── proguard-rules.pro                                      [UPDATE: keep Main/Home/LiveWallpaper only]
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml                             [UPDATE: SET_WALLPAPER only, HOME + LiveWallpaper + LAUNCHER queries]
        │   ├── res/
        │   │   ├── xml/mono_live_wallpaper.xml                 [NEW: <wallpaper> metadata]
        │   │   ├── values/themes.xml                           [UPDATE: Theme.MonoUI + Theme.MonoUI.Home]
        │   │   ├── drawable/ic_launcher_foreground.xml         [KEEP]
        │   │   ├── drawable/ic_launcher_monochrome.xml         [KEEP]
        │   │   └── mipmap-anydpi/ic_launcher.xml               [KEEP — with <monochrome>]
        │   └── java/com/monoui/app/
        │       ├── MainActivity.java                           [UPDATE: Play-safe Studio Hub]
        │       ├── MonoHomeActivity.java                       [NEW: B&W HOME Launcher + Minimal Text Mode]
        │       ├── wallpaper/
        │       │   └── MonoLiveWallpaperService.java           [NEW: static B&W canvas + onComputeColors()]
        │       ├── core/
        │       │   ├── ApiCapabilities.java                    [UPDATE: zero-priv API 31-37 matrix]
        │       │   ├── OemProfile.java                         [UPDATE: zero-Shizuku OEM settings guidance]
        │       │   ├── ColorMath.java                          [KEEP]
        │       │   ├── WallpaperMath.java                      [UPDATE: add Live Wallpaper seed palette math]
        │       │   ├── AppCatalogFilter.java                   [NEW: pure Java search, sort, buckets, favorites cap]
        │       │   ├── IconRenderMath.java                     [NEW: pure Java sizing, cache budget, badge & shortcut ID]
        │       │   ├── MonoPreferences.java                    [NEW: SharedPreferences for all v1.3 state]
        │       │   ├── AppCatalog.java                         [NEW: queryIntentActivities + LauncherApps live updates]
        │       │   ├── IconGrayscaleRenderer.java              [NEW: off-main ColorMatrix icon rendering + LruCache]
        │       │   ├── WallpaperEngine.java                    [UPDATE: keep photo/procedural + save live wallpaper PNG]
        │       │   ├── ShortcutPinHelper.java                  [NEW: ShortcutManager.requestPinShortcut B&W pins]
        │       │   └── SystemSettingsNavigator.java            [NEW: Color Correction, Home, Wallpaper & App Info intents]
        │       └── ui/
        │           ├── UiFactory.java                          [UPDATE: additive helpers for dock/drawer/sheets]
        │           ├── PreviewCard.java                        [UPDATE: live B&W wallpaper + 4 mono icons + clock]
        │           ├── WallpaperSectionView.java               [UPDATE: static apply + Live Wallpaper color seeds]
        │           └── LauncherAndToolsSectionView.java        [NEW: Default Home, Icon Style, Native Grayscale, Pin note]
        └── src/test/java/com/monoui/app/core/
            ├── ColorMathTest.java                              [KEEP — 18 tests]
            ├── ApiCapabilitiesTest.java                        [UPDATE: zero-priv API 31-37 tests]
            ├── OemProfileTest.java                             [UPDATE: zero-Shizuku OEM tests]
            ├── WallpaperMathTest.java                          [UPDATE: add WallpaperColors seed tests]
            ├── AppCatalogFilterTest.java                       [NEW: adversarial search/sort/favorites tests]
            └── IconRenderMathTest.java                         [NEW: sizing/cache/badge/shortcut-ID tests]

(Note: remove unused res/drawable/ic_tile_mono.xml and res/drawable/ic_tile_gray.xml if Quick Settings tiles are deleted, keeping resources clean.)
5. Extremely Detailed Implementation Specifications
A. Gradle, Manifest, XML & ProGuard (Orchestrator)

    app/build.gradle.kts:

        versionCode = 4, versionName = "1.3.0", minSdk = 31, compileSdk = 36, targetSdk = 36, Java 17.

        Remove aidl = true (set aidl = false or omit buildFeatures).

        dependencies {} contains ONLY:
        Kotlin

        testImplementation("junit:junit:4.13.2")
        testImplementation("org.json:json:20240303")

        Keep isMinifyEnabled = true, isShrinkResources = true, lint { abortOnError = true; checkReleaseBuilds = true }, and preserve any existing external keystore config if already present.

    app/src/main/AndroidManifest.xml:

        Single permission only: <uses-permission android:name="android.permission.SET_WALLPAPER" />.

        <queries> declares ONLY:

            <intent><action android:name="android.intent.action.MAIN" /><category android:name="android.intent.category.LAUNCHER" /></intent> (lets MonoHomeActivity and ShortcutPinHelper discover all launchable apps on Android 11+ without QUERY_ALL_PACKAGES!)

            <intent><action android:name="android.intent.action.MAIN" /><category android:name="android.intent.category.HOME" /></intent>

            <intent><action android:name="android.intent.action.SET_WALLPAPER" /></intent>

            <intent><action android:name="android.provider.action.PICK_IMAGES" /></intent> (keep the exact SDK-verified Photo Picker action already used in v1.2.0!)

            Keep only the OEM wallpaper/personalization <package> entries actually queried by OemProfile / SystemSettingsNavigator.

        <application android:allowBackup="false" android:enableOnBackInvokedCallback="true" android:theme="@style/Theme.MonoUI" ...> (note: android:enableOnBackInvokedCallback="true" explicitly aligns API 33–35 with API 36's default predictive-back behavior; verify no lint warnings).

        Activities:

            MainActivity: android:exported="true", MAIN + LAUNCHER, launchMode="singleTop".

            MonoHomeActivity: android:exported="true", android:theme="@style/Theme.MonoUI.Home", android:launchMode="singleTask", android:clearTaskOnLaunch="true", android:stateNotNeeded="true", android:excludeFromRecents="true", intent filter:
            XML

            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.HOME" />
                <category android:name="android.intent.category.DEFAULT" />
            </intent-filter>

            (Do NOT add CATEGORY_LAUNCHER to MonoHomeActivity — keep one clean MonoUI icon opening MainActivity!)

        Service:

            .wallpaper.MonoLiveWallpaperService: android:exported="true", android:permission="android.permission.BIND_WALLPAPER", android:label="MonoUI B&W Wallpaper":
            XML

            <intent-filter>
                <action android:name="android.service.wallpaper.WallpaperService" />
            </intent-filter>
            <meta-data
                android:name="android.service.wallpaper"
                android:resource="@xml/mono_live_wallpaper" />

        No ShizukuProvider, no TileServices, no AccessibilityService, no BroadcastReceivers exported.

    app/src/main/res/xml/mono_live_wallpaper.xml:
    XML

    <?xml version="1.0" encoding="utf-8"?>
    <wallpaper xmlns:android="[http://schemas.android.com/apk/res/android](http://schemas.android.com/apk/res/android)"
        android:settingsActivity="com.monoui.app.MainActivity"
        android:thumbnail="@mipmap/ic_launcher" />

    app/src/main/res/values/themes.xml:

        Theme.MonoUI: android:Theme.DeviceDefault.DayNight, no action bar/title, #000000 window background, transparent status/nav bars, light-on-dark system bar icons.

        Theme.MonoUI.Home: inherits Theme.MonoUI, overrides android:windowBackground="@android:color/transparent" and android:windowShowWallpaper="true" so the real home/live wallpaper shines cleanly behind MonoUI's launcher.

    app/proguard-rules.pro:

        Remove ALL Shizuku/AIDL/TileService rules.

        Keep MainActivity, MonoHomeActivity, and wallpaper.MonoLiveWallpaperService (including manifest-referenced lifecycle callbacks onCreate, onNewIntent, onDestroy, onCreateEngine, onTrimMemory, onSaveInstanceState, onRestoreInstanceState, onConfigurationChanged, onActivityResult).

B. Pure-JVM Logic Layer — Zero android.* Imports (Sub-Agent A)

    core/ApiCapabilities.java:

        MIN_SUPPORTED_SDK = 31, MAX_TESTED_SDK = 37.

        Pure capability helpers taking int sdkInt (and targetSdk where relevant):

            supportsSystemPhotoPicker(sdkInt) → sdkInt >= 33

            supportsThemedIcons(sdkInt) → sdkInt >= 33

            supportsAutoForcedThemedIcons(sdkInt) → sdkInt >= 36

            supportsPredictiveBackApi(sdkInt) → sdkInt >= 33

            supportsWallpaperColorHints(sdkInt) → sdkInt >= 27 (always true for API 31–37)

            supportsRoleHome(sdkInt) → sdkInt >= 29 (always true for API 31–37)

            requiresEdgeToEdge(sdkInt, targetSdk) → sdkInt >= 35 && targetSdk >= 35

            enforcesLargeScreenResizability(sdkInt, targetSdk) → sdkInt >= 36 && targetSdk >= 36

    core/OemProfile.java:

        Same OemFamily enum (GOOGLE, MOTOROLA, SAMSUNG, XIAOMI, OPLUS, NOTHING, VIVO, GENERIC).

        Remove ALL Shizuku tips (getShizukuSetupTip deleted!).

        Keep getStyleShortcutPackages(OemFamily) for OEM Wallpaper & Style shortcuts.

        Add getGrayscaleGuidance(OemFamily, int sdkInt) giving accurate, concise 1-line instructions (e.g., Samsung: Settings → Accessibility → Vision enhancements → Color correction; Xiaomi HyperOS: Additional settings → Accessibility → Vision → Color correction; Pixel/Motorola/AOSP: Accessibility → Color correction or Digital Wellbeing → Bedtime mode).

        Add getLiveWallpaperColorNote(OemFamily) explaining honestly that some OEM Monet engines ignore pure grey/black/white seeds and fall back to a muted blue, and that color changes usually apply after turning the screen off and back on.

    core/WallpaperMath.java (Extend existing):

        Keep ALL existing BwFilterPreset, ProceduralStyle, WallpaperTarget, buildGrayscaleColorMatrix, applyMatrixToRgb, computeDownsampleFactor, computeCenterCropRect, computeTargetWallpaperBounds, and generateNoisePixels.

        Add enum LiveColorSeed:

            PURE_DARK("Pure Neutral", 0xFF000000, 0xFF1A1A1A, 0xFF404040, true)

            SOFT_SLATE("Cool Slate", 0xFF3E4A59, 0xFF20262E, 0xFF6B7C93, true)

            WARM_ASH("Warm Ash", 0xFF4F4A45, 0xFF24211E, 0xFF8C8279, true)

            MONO_LIGHT("Silver Light", 0xFFE5E5E5, 0xFFBDBDBD, 0xFF757575, false)

        computeLiveWallpaperHints(boolean darkBackground) → returns bitmask (1 = HINT_SUPPORTS_DARK_TEXT when light bg, 2 = HINT_SUPPORTS_DARK_THEME when dark bg — matching WallpaperColors constants HINT_SUPPORTS_DARK_TEXT = 1, HINT_SUPPORTS_DARK_THEME = 2).

        clampScrimAlpha(int percent) → clamps [0, 85] and converts to ARGB black alpha byte (0..217).

    core/AppCatalogFilter.java (Pure Java — Zero android.* Imports):

        Immutable value class AppRecord(String packageName, String className, String label, String componentKey):

            componentKey format: packageName + "/" + className.

        sortAlphabetically(List<AppRecord>): Locale-independent / case-insensitive label sort with componentKey tie-breaker.

        excludePackage(List<AppRecord>, String selfPackage): Filters out MonoUI itself so the app drawer doesn't clutter with a redundant launcher loop.

        filterByQuery(List<AppRecord>, String rawQuery):

            Empty/whitespace query returns all sorted items.

            Case-insensitive substring matching; ranks exact prefix matches first, then word-boundary matches, then substring matches, then alphabetical tie-break.

        bucketHeaderFor(String label): Returns uppercase first ASCII/letter A..Z, or "#" for digits/symbols/empty strings.

        normalizeFavorites(List<String> keys, Set<String> installedKeys, int maxCount): Deduplicates preserving insertion order, drops uninstalled packages, caps at maxCount (6).

        toggleFavorite(List<String> current, String key, int maxCount): Removes if present; appends if absent and below maxCount (returns unchanged + indicates full if already at cap).

    core/IconRenderMath.java (Pure Java — Zero android.* Imports):

        Enum IconVisualStyle: MONO_LIGHT("Light Mono"), MONO_DARK("Dark Plate"), MONO_NOIR("Noir Contrast"), TEXT_ONLY("Text Only").

        computeIconPixelSize(float density, float targetDp): Math.max(48, Math.min(192, Math.round(targetDp * density))) (prevents oversized/tiny icon bitmaps on any density).

        computeCacheByteBudget(long maxHeapBytes): Returns clamped [2 MB, 8 MB] budget (roughly maxHeapBytes / 24) so LruCache stays safe even on low-RAM Android 12–17 phones.

        computeIconByteCount(int width, int height): Math.max(1, width * height * 4) (ARGB_8888).

        buildShortcutId(String componentKey): Sanitizes into deterministic mono_pin_<alnum_underscore> length <= 64 (never contains spaces/slashes/control chars; avoids collisions by appending short 32-bit FNV-1a hex hash of the full componentKey).

        selectBadgeForeground(int plateArgb): Reuses ColorMath.isLightColor to return crisp #000000 or #FFFFFF for text/fallback initials.

        buildFallbackInitial(String label): Safe first uppercase printable char (Unicode-aware via offsetByCodePoints so emojis/surrogate pairs never split into broken chars!).

C. Android Engines (Sub-Agent A)

    core/MonoPreferences.java:

        SharedPreferences ("monoui_prefs", MODE_PRIVATE).

        Persists: favorite_keys (ordered CSV/JSONArray), icon_style (IconVisualStyle), show_clock (true), auto_launch_single_match (false), home_scrim_percent (45), wallpaper_filter (BwFilterPreset), wallpaper_style (ProceduralStyle), wallpaper_target (WallpaperTarget), wallpaper_mode (PHOTO vs PROCEDURAL), live_color_seed (LiveColorSeed), live_wallpaper_uses_photo (boolean), last_photo_uri (String).

        Exposes listener registration helpers so MonoLiveWallpaperService and MonoHomeActivity stay synced live with changes made in MainActivity.

    core/AppCatalog.java:

        Queries launchable apps cleanly using Intent(ACTION_MAIN).addCategory(CATEGORY_LAUNCHER):

            API 33+: pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0)).

            API 31–32: pm.queryIntentActivities(intent, 0).

        Loads labels/componentKeys on a background single-thread ExecutorService, filters out context.getPackageName(), sorts via AppCatalogFilter.

        Registers a LauncherApps.Callback (onPackageAdded, onPackageRemoved, onPackageChanged, onPackageSuspended, onPackageUnsuspended, onPackagesAvailable, onPackagesUnavailable) with a Handler(Looper.getMainLooper()) to refresh the catalog live whenever apps are installed or uninstalled. Unregisters cleanly in onDestroy() inside try/catch (RuntimeException).

    core/IconGrayscaleRenderer.java:

        Backed by LruCache<String, Bitmap> sized via IconRenderMath.computeCacheByteBudget(Runtime.getRuntime().maxMemory()), keyed by componentKey + "|" + iconStyle.name() + "|" + iconPx.

        Off-Main Rendering Only: Decodes/loads Drawable via PackageManager.getActivityIcon(componentName) on a bounded background executor (single/2-thread pool, shut down in onDestroy()).

        Adaptive & Legacy Icon Handling:

            Allocates mutable ARGB_8888 bitmap at iconPx × iconPx.

            For MONO_DARK: draws a sleek rounded dark plate (#141414 with subtle #2E2E2E stroke) and renders the grayscale icon inset neatly (~18% padding) using ColorMatrixColorFilter(WallpaperMath.buildGrayscaleColorMatrix(BwFilterPreset.TRUE_GRAYSCALE)).

            For MONO_NOIR: uses BwFilterPreset.NOIR_HIGH_CONTRAST grayscale matrix.

            For MONO_LIGHT: renders icon directly with TRUE_GRAYSCALE inside clean rounded silhouette (or crisp #F0F0F0 plate if transparent/dark contrast demands it).

            Never calls recycle() on bitmaps stored inside LruCache while visible in views — simply evictAll() on onTrimMemory(TRIM_MEMORY_UI_HIDDEN / RUNNING_CRITICAL) or onDestroy() after clearing bound ImageViews!

        Provides a synchronous/callable renderForShortcut(Context, AppRecord, IconVisualStyle, int px) helper (called from background thread) returning a fresh Bitmap for ShortcutPinHelper.

    core/WallpaperEngine.java (Update):

        Keep existing decodeThumbnailAsync, applyPhotoWallpaperAsync, renderProceduralBitmap, applyProceduralWallpaperAsync, ImageDecoder (ALLOCATOR_SOFTWARE + setMutableRequired(true) + power-of-two setTargetSampleSize), and finally { recycle(); }.

        Add saveLiveWallpaperPhotoAsync(Context appContext, Uri uri, BwFilterPreset preset, int targetW, int targetH, Callback<Boolean>):

            Writes the center-cropped, filtered B&W bitmap safely to app-private internal storage (new File(appContext.getFilesDir(), "live_bw_wallpaper.png"), atomic temp-file-then-rename so the service never reads a half-written PNG!).

            Saves live_wallpaper_uses_photo = true and notifies MonoLiveWallpaperService via a WeakReference/listener registry or SharedPreferences change.

        Add clearLiveWallpaperPhoto(Context appContext) (deletes live_bw_wallpaper.png and sets flag false).

    core/ShortcutPinHelper.java:

        isSupported(Context): Checks ShortcutManager.isRequestPinShortcutSupported().

        pinBlackAndWhiteShortcutAsync(Context appContext, AppRecord app, IconVisualStyle style, Callback<PinResult>):

            Renders fresh B&W bitmap on background thread via IconGrayscaleRenderer.renderForShortcut(...).

            Builds ShortcutInfo with IconRenderMath.buildShortcutId(app.componentKey), short label truncated safely (<= 24 code points), Icon.createWithBitmap(bmp), and explicit launch Intent.

            Posts requestPinShortcut(info, null) back on main thread inside try/catch (IllegalArgumentException | IllegalStateException | SecurityException). Recycles bitmap only if not retained or after handing off.

            Note: If style == TEXT_ONLY, generates a clean minimal monochrome glyph badge (plate + crisp initial) so pinning still works visually.

    core/SystemSettingsNavigator.java:

        openDefaultHomeSettings(Context):

            Uses RoleManager.ROLE_HOME via createRequestRoleIntent(RoleManager.ROLE_HOME) helper returned for Activity.startActivityForResult(...) when available and not already held; falls back to Settings.ACTION_HOME_SETTINGS → Settings.ACTION_SETTINGS.

        openColorCorrectionSettings(Context):

            Check whether Settings.ACTION_COLOR_CORRECTION_SETTINGS resolves in the installed compileSdk 36 android.jar; use the constant if public in SDK 36, else literal "com.android.settings.ACCESSIBILITY_COLOR_SPACE_SETTINGS" only behind resolveActivity + try/catch (ActivityNotFoundException | SecurityException).

            Fallback chain: Settings.ACTION_ACCESSIBILITY_SETTINGS → Settings.ACTION_DISPLAY_SETTINGS → Settings.ACTION_SETTINGS.

        openWallpaperAndStyle(Context, OemProfile.OemFamily): Tries OemProfile.getStyleShortcutPackages(family) → Intent.ACTION_SET_WALLPAPER → Settings.ACTION_DISPLAY_SETTINGS.

        openLiveWallpaperPicker(Context, ComponentName serviceComponent):

            Tries WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER with EXTRA_LIVE_WALLPAPER_COMPONENT.

            Fallback: WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER → Intent.ACTION_SET_WALLPAPER.

        openAppInfo(Context, String packageName): Settings.ACTION_APPLICATION_DETAILS_SETTINGS with Uri.fromParts("package", packageName, null).

D. MonoLiveWallpaperService.java (Sub-Agent B)

    Extends android.service.wallpaper.WallpaperService.

    Battery-Safe Static Rendering: NO Handler.postDelayed animation loop, NO 60fps Choreographer loop! Draws only on:

        onSurfaceCreated / onSurfaceChanged

        onVisibilityChanged(true) (only when dirty flag set)

        SharedPreferences.OnSharedPreferenceChangeListener firing when user changes procedural style, photo, or LiveColorSeed.

    Memory Safety: Decodes filesDir/live_bw_wallpaper.png (if present and live_wallpaper_uses_photo == true) downsampled cleanly to the surface dimensions; recycles decoded bitmap in finally right after canvas.drawBitmap(...). Always calls holder.unlockCanvasAndPost(canvas) inside finally if canvas != null.

    Color Spoofing (onComputeColors()):

        Reads active LiveColorSeed from MonoPreferences.

        Returns new WallpaperColors(Color.valueOf(seed.primaryArgb), Color.valueOf(seed.secondaryArgb), Color.valueOf(seed.tertiaryArgb), WallpaperMath.computeLiveWallpaperHints(seed.darkBackground)).

        When preferences change, calls notifyColorsChanged() on the live Engine safely inside try/catch (RuntimeException) and redraws the surface if visible.

    Cleans up preference listener in onDestroy().

E. MonoHomeActivity.java — The 100% B&W Launcher (Sub-Agent B)

    Theme & Wallpaper: Uses Theme.MonoUI.Home (windowShowWallpaper="true", transparent background). Root FrameLayout applies an AMOLED black scrim layer (Color.argb(clampScrimAlpha(scrimPercent), 0, 0, 0)) over the real wallpaper for effortless legibility.

    Edge-to-Edge & Large Screen: Applies WindowInsets.Type.systemBars() | WindowInsets.Type.ime() non-cumulatively (drawer search responds cleanly to soft keyboard!). Caps centered content column to 600dp on tablets/foldables (>= 600dp).

    Two Clean Modes (Zero Clutter):

        Home Surface:

            Top-right subtle ⋮ / gear pill (48dp target) opening MainActivity (MonoUI Studio).

            Crisp TextClock (HH:mm / system 12h/24h format, pure white #FFFFFF, large lightweight typography) + date line (EEE, d MMM). Zero polling timers!

            Favorites Dock (up to 6 pinned apps): renders either B&W grayscale icons (MONO_LIGHT / MONO_DARK / MONO_NOIR) + optional label, OR clean stacked typography in TEXT_ONLY mode (like Olauncher!).

            Bottom anchored Search / All Apps trigger bar (Search apps… pill + upward chevron). Swiping up anywhere on the home surface (via simple GestureDetector fling check) OR tapping the bar opens the App Drawer!

        Alphabetical App Drawer (Overlay Panel inside MonoHomeActivity):

            Top EditText search bar (filters live via AppCatalogFilter.filterByQuery, keyboard IME_ACTION_GO launches top match). Optional toggle: auto-launch immediately when search narrows to exactly 1 match.

            Scrollable ListView (framework BaseAdapter with ViewHolder recycling — silky smooth even with 150+ apps, zero RecyclerView dependency!) displaying either B&W icon + app label (in icon modes) or pure high-contrast text rows (in TEXT_ONLY mode), plus section headers (A–Z, #).

            Long-Press Action Dialog (AlertDialog): Open, Add to / Remove from Favorites (enforces 6-app cap), Create B&W Shortcut (only if ShortcutPinHelper.isSupported), App Info (where users can uninstall/force-stop).

    Predictive Back (API 36 Safe — No Double-Back Bug!):

        On API 33+ (Build.VERSION.SDK_INT >= 33): register OnBackInvokedCallback (PRIORITY_DEFAULT) via getOnBackInvokedDispatcher(). Callback closes App Drawer / clears search if open; when on the clean Home surface, consumes back silently (never calls finish() on a HOME activity!). Unregister in onDestroy().

        On API 31–32: override onBackPressed() with the exact same close-drawer-or-noop behavior.

        Do NOT also handle KEYCODE_BACK in onKeyDown/onKeyUp (avoids Android 16 double-back bug).

    onNewIntent(): Tapping the system Home button/gesture clears search and smoothly returns to the clean Home surface.

    onTrimMemory() / onDestroy(): Clears ImageView bindings before calling iconRenderer.evictCache() / shutdown() and appCatalog.destroy().

F. MainActivity.java — Studio Hub UI (Sub-Agent B)

Clean AMOLED #000000 scrollable studio capped at 600dp centered width:

    Header: MonoUI + compact status badge (B&W Home Active or Studio Mode + API tier label e.g. Android 16).

    Upgraded PreviewCard.java: Live B&W wallpaper backdrop + minimalist clock + 4 monochrome mock app icons reflecting active IconVisualStyle (Light Mono / Dark Plate / Noir Contrast / Text Only) and live LiveColorSeed accents.

    LauncherAndToolsSectionView.java:

        B&W Home Launcher Card:

            Status line showing whether MonoUI holds ROLE_HOME.

            "Set as Default Home" / "Open B&W Home" button (RoleManager.createRequestRoleIntent(ROLE_HOME) via startActivityForResult, fallback to Settings.ACTION_HOME_SETTINGS).

            Icon Style Chips (Light Mono, Dark Plate, Noir Contrast, Text Only) + Home Wallpaper Dim Slider (0%–85% scrim).

            Auto-launch single search match Switch (guarded by isSyncingUi).

            Concise note explaining Optional Pinned B&W Shortcuts (available via long-press inside the B&W App Drawer) and why OEM launchers stamp a tiny badge on pinned shortcuts.

        Native Full-Screen Grayscale Card:

            "Open Color Correction" button (SystemSettingsNavigator.openColorCorrectionSettings) + concise OEM-specific guidance from OemProfile.getGrayscaleGuidance(...) (zero AccessibilityService!).

        OEM Icon Style Shortcut:

            "Open Wallpaper & Style" button for devices with built-in OS Themed Icons (explains Android 16 QPR2+/17 auto-theming).

    Updated WallpaperSectionView.java:

        Keeps Gallery Photo Picker (ACTION_PICK_IMAGES API 33+, ACTION_OPEN_DOCUMENT API 31–32), 4 B&W filter presets, 4 procedural AMOLED styles, target chips (Both, Home, Lock), and "Apply Static B&W Wallpaper".

        Adds Live B&W Wallpaper (Custom Palette Colors) subsection:

            4 color seed chips (Pure Neutral, Cool Slate, Warm Ash, Silver Light).

            "Set Live B&W Wallpaper" button (saves current photo/procedural choice, triggers ACTION_CHANGE_LIVE_WALLPAPER + EXTRA_LIVE_WALLPAPER_COMPONENT).

            Honest 1-line note from OemProfile.getLiveWallpaperColorNote(...).

    State Preservation: Saves/restores all wallpaper, filter, target, URI, icon style, scrim, and live color seed state in onSaveInstanceState / onRestoreInstanceState. Cleans up executors, cached preview bitmaps, and ImageView bindings in onDestroy().

6. Comprehensive Testing Strategy (HOW to Test & WHAT to Test)

Follow Strict TDD: write all new/updated pure-JVM tests FIRST (confirm red), then implement production code (confirm green).
Gate 1: Adversarial Pure-JVM Unit Tests (./gradlew testDebugUnitTest)

Zero android.* imports inside test targets. ALL 6 suites MUST pass 100%, 0 skipped:

    ColorMathTest.java (18 baseline tests): Preserve verbatim.

    ApiCapabilitiesTest.java: Verify every capability flag across API 31, 32, 33, 34, 35, 36, 37 (supportsSystemPhotoPicker, supportsThemedIcons, supportsAutoForcedThemedIcons, supportsPredictiveBackApi, requiresEdgeToEdge, enforcesLargeScreenResizability, supportsRoleHome).

    OemProfileTest.java: Verify detection across all 8 families (GOOGLE, MOTOROLA, SAMSUNG, XIAOMI, OPLUS, NOTHING, VIVO, GENERIC, null/blank), non-empty shortcut packages, non-empty grayscale guidance for every OEM family, and honest live wallpaper note.

    WallpaperMathTest.java: Keep all existing 20 tests + add LiveColorSeed hint bitmask tests (darkBackground=true → HINT_SUPPORTS_DARK_THEME / 2; false → HINT_SUPPORTS_DARK_TEXT / 1) and clampScrimAlpha boundary tests (-10 → 0, 0 → 0, 50 → 128, 85 → 217, 150 → 217).

    AppCatalogFilterTest.java (NEW):

        Empty/whitespace query returns alphabetically sorted list (case-insensitive, componentKey tie-breaker).

        Self-package excluded cleanly.

        Search ranking: prefix match beats word-boundary match, which beats mid-word substring match; case/leading-space safe; zero matches return empty list.

        bucketHeaderFor: "alpha" → "A", "YouTube" → "Y", "1Password" → "#", "" → "#", null → "#".

        normalizeFavorites: deduplicates preserving order, strips uninstalled keys, enforces 6-item cap.

        toggleFavorite: adds, removes, refuses 7th item cleanly.

    IconRenderMathTest.java (NEW):

        computeIconPixelSize clamps [48, 192] across 0.5x..5.0x densities and rejects/guards <= 0 inputs.

        computeCacheByteBudget clamps [2 MB, 8 MB] across small (16 MB) and huge (512 MB) heaps.

        computeIconByteCount positive integer math.

        buildShortcutId: deterministic, length <= 64, strictly matches ^mono_pin_[a-zA-Z0-9_]+$, distinct IDs for different components sharing prefixes (hash suffix proof!).

        selectBadgeForeground: #FFFFFF on dark plate, #000000 on light plate.

        buildFallbackInitial: normal ASCII, lowercase → uppercase, whitespace-trimmed, empty/null → "?", leading emoji/surrogate pair handled safely without broken UTF-16 halves.

Gate 2: Play-Safety, Zero-Bloat, Build & Bundle Audit (Sub-Agent C)

ALL checks MUST exit 0:

    ./gradlew testDebugUnitTest → 100% pass, 0 skipped/failed/errored.

    ./gradlew lintRelease → 0 errors AND 0 warnings (no lazy suppressions).

    ./gradlew :app:dependencies --configuration releaseRuntimeClasspath → MUST print No dependencies (zero runtime libs!).

    ./gradlew assembleRelease bundleRelease → outputs BOTH app/build/outputs/apk/release/app-release.apk AND app/build/outputs/bundle/release/app-release.aab.

    Merged Permission Audit (REAL binary truth!):

        Run $ANDROID_HOME/build-tools/<latest>/aapt2 dump permissions app/build/outputs/apk/release/app-release.apk.

        Assert the ONLY uses-permission is android.permission.SET_WALLPAPER — zero INTERNET, WRITE_SECURE_SETTINGS, QUERY_ALL_PACKAGES, BIND_ACCESSIBILITY_SERVICE, READ_MEDIA_IMAGES, READ_EXTERNAL_STORAGE, WRITE_EXTERNAL_STORAGE, REQUEST_DELETE_PACKAGES, API_V23.

    APK & AAB Size / Entry Audit:

        stat -c%s app/build/outputs/apk/release/app-release.apk → strictly < 180,000 bytes (180 KB).

        unzip -l on APK confirms zero kotlin/, zero .kotlin_module, zero bundled PNG/JPG/WebP wallpapers, zero res/layout/, zero shizuku classes/assets, and res/xml/mono_live_wallpaper.xml compiled.

        aapt2 dump badging app/build/outputs/apk/release/app-release.apk confirms versionCode='4', versionName='1.3.0', targetSdkVersion:'36', sdkVersion:'31'.

    Play-Safety Static Audit + Negative Fixtures (.agents/skills/play-store-zero-priv-security/scripts/audit_play_safety.sh):

        Positive on live repo → exit 0, prints RESULT: PASS.

        Negative tests in /tmp/monoui-neg-* (cleaned up afterward) MUST ALL exit non-zero:

            Manifest with QUERY_ALL_PACKAGES, INTERNET, WRITE_SECURE_SETTINGS, BIND_ACCESSIBILITY_SERVICE, or allowBackup="true".

            Source file mentioning shizuku, Runtime.getRuntime().exec(, or ProcessBuilder("sh".

            Source directory containing zero Java files (fail closed).

            APK/permission dump containing any forbidden permission.

    check_apk_budget.sh + bash -n scripts/verify_device.sh + scripts/verify_device.sh --self-test + python3 scripts/validate_skills.py: ALL exit 0.

Gate 3: Play-Safe Device Verification Script (scripts/verify_device.sh)

Rewrite scripts/verify_device.sh (device-agnostic, no Shizuku/ADB-grant references, set -euo pipefail, no SIGPIPE grep -q pipelines) to:

    Print manufacturer, model, API (>= 31 check).

    Install app-release.apk (-r), verify aapt2 / dumpsys package shows ONLY SET_WALLPAPER granted and zero forbidden permissions.

    Cold-launch MainActivity → zero FATAL EXCEPTION, zero ANR, zero SecurityException in fail-closed logcat.

    Launch MonoHomeActivity directly → verify clock, search bar, and app drawer render cleanly with zero crash.

    Check dumpsys wallpaper service registration (MonoLiveWallpaperService resolvable).

    Include --self-test mode running offline permission-dump/negative fixtures.

Gate 4: Live Android 16 (API 36) Emulator E2E Verification (Sub-Agent C)

Boot an API 36 emulator (monoui_api36, headless -no-window -gpu swiftshader_indirect, clean shutdown + AVD removal afterward):

    Install app-release.apk and run scripts/verify_device.sh → exit 0.

    Prove Zero-QUERY_ALL_PACKAGES App Visibility: Open MonoHomeActivity's App Drawer and assert third-party/system launcher apps (e.g., Settings, Contacts/Phone, Chrome, etc.) appear without QUERY_ALL_PACKAGES. If feasible, install a tiny test APK (or verify non-system launcher packages already on the emulator image) and confirm it appears cleanly.

    B&W Icon Rendering & Text-Only Mode: Capture uiautomator dumps and screenshots confirming MonoHomeActivity renders B&W icons cleanly, switch to TEXT_ONLY mode and verify zero icons render while labels remain launchable, and verify pinning/unpinning a favorite persists across force-stop/relaunch.

    Predictive Back Proof: Open App Drawer in MonoHomeActivity → send Back key (input keyevent 4) → verify drawer closes while MonoHomeActivity stays alive; send Back again on clean Home surface → verify MonoHomeActivity does NOT exit!

    B&W Wallpaper Studio + Live Wallpaper: Apply a procedural B&W wallpaper (verify dumpsys wallpaper updates cleanly); tap Set Live B&W Wallpaper and verify the system Live Wallpaper preview opens with zero crash.

    Native Grayscale Shortcut: Tap Open Color Correction and verify Settings launches cleanly with zero ActivityNotFoundException.

    Rotation & Tablet Layout Check: Rotate + test 2560x1600 density 320 (>= 600dp) → verify centered 600dp max column, zero crash, state preserved, then reset wm size/wm density.

    Check logcat -b crash → zero FATAL EXCEPTION, zero ANR.

    Kill emulator cleanly and delete temporary AVD/files.

7. High-Grade Adversarial Review Rubric & Self-Healing Loop (Sub-Agent D → E → C)

Run up to 4 iterations until a fresh Sub-Agent D returns VERDICT: PASS with 0 defects across ALL 7 dimensions. (Round 1 audits the full v1.3.0 diff; Rounds 2+ audit all modified files + direct callers + prior defects to stay thorough and fast.)

    Zero-Shizuku, Play Store & UPI/BHIM Purity: Zero shizuku, WRITE_SECURE_SETTINGS, QUERY_ALL_PACKAGES, BIND_ACCESSIBILITY_SERVICE, INTERNET, storage, or REQUEST_DELETE_PACKAGES in source, Gradle, or aapt2 dump permissions; allowBackup="false"; zero implementation deps; aidl disabled.

    Launcher Reliability & UX Craft (MonoHomeActivity): Proper CATEGORY_HOME + singleTask + stateNotNeeded attributes; onNewIntent returns home; API 33+ OnBackInvokedCallback closes drawer/clears search and never exits Home (no double-back bug); live LauncherApps.Callback unregistered in onDestroy(); smooth ListView ViewHolder reuse; >= 48dp touch targets; dp/sp only; 600dp max centered column; crisp TEXT_ONLY mode; favorites survive restart and drop uninstalled apps cleanly.

    Graphics, Caching & Battery Safety: Zero icon decoding, Drawable rasterization, photo decoding, or WallpaperManager.setBitmap() on main thread; LruCache bounded by heap budget and never recycles attached bitmaps; ImageDecoder uses ALLOCATOR_SOFTWARE + setMutableRequired(true) + power-of-two setTargetSampleSize; MonoLiveWallpaperService has zero polling/animation loops and closes Canvas + temp bitmaps in finally; atomic temp-rename write for live_bw_wallpaper.png.

    Universal API 31–37 & OEM Correctness: ROLE_HOME flow with fallback; ACTION_PICK_IMAGES (33+) / ACTION_OPEN_DOCUMENT (31–32); Color Correction intent verified with safe fallback; honest LiveColorSeed Monet caveat and pinned-shortcut badge caveat; zero hardcoded single-device logic.

    Binary, AAB & Build Integrity: Signed release APK < 180 KB; bundleRelease builds clean .aab; lintRelease 0/0; versionCode=4, versionName=1.3.0; zero dead v1.2 files or res/layout/; zero secrets in Git.

    Skills, Docs & Fail-Closed Guardrails: .agents/skills/, AGENTS.md, README.md, scripts/validate_skills.py, audit_play_safety.sh, and scripts/verify_device.sh match live v1.3.0 with zero stale Shizuku claims and passing positive + negative fixtures.

    Test Depth & Zero Regressions: All 6 JVM unit test suites pass 100% with adversarial edge coverage; every logic bug discovered in review gets a failing-first regression test; live API 36 emulator E2E passes cleanly.

Output format required from Reviewer D:
VERDICT: PASS | FAIL + Defects: N + [BLOCKER|MAJOR|MINOR] File:Line — Root Cause — Required Fix.
8. Phased Execution Plan & Final Sign-Off Report

    Phase 0 (Prompt Commit, Purge & Manifest — Orchestrator):

        Audit baseline, save this prompt verbatim to PROMPT_V1.3.md, commit immediately: docs: add v1.3.0 Play Store zero-Shizuku master prompt.

        Delete obsolete Shizuku/AIDL/TileService/ThemeEngine/GrayscaleEngine/PresetStore/Onboarding files; update app/build.gradle.kts (versionCode=4, versionName="1.3.0", zero runtime deps, aidl=false), AndroidManifest.xml, res/xml/mono_live_wallpaper.xml, themes.xml, and proguard-rules.pro. Commit: chore: remove Shizuku and privileged APIs for Play-safe v1.3.0.

    Phase 1 (Core, Math & Strict TDD — Sub-Agent A → Sub-Agent C):

        Write/update all 6 pure-JVM test suites FIRST (confirm red), then implement ApiCapabilities, OemProfile, WallpaperMath, AppCatalogFilter, IconRenderMath, MonoPreferences, AppCatalog, IconGrayscaleRenderer, WallpaperEngine, ShortcutPinHelper, and SystemSettingsNavigator (confirm green).

        Verify ./gradlew testDebugUnitTest via Sub-Agent C.

        Commit: feat: add launcher catalog, grayscale icon renderer, shortcut pin, and Play-safe core.

    Phase 2 (Launcher, Live Wallpaper, Studio UI & Skills Alignment — Sub-Agent B || Sub-Agent F → Orchestrator → Sub-Agent C):

        Dispatch Sub-Agent B (MonoHomeActivity, MonoLiveWallpaperService, PreviewCard, WallpaperSectionView, LauncherAndToolsSectionView, MainActivity) and Sub-Agent F (.agents/skills/ including play-store-zero-priv-security/scripts/audit_play_safety.sh, validate_skills.py) in parallel on disjoint paths.

        Orchestrator updates AGENTS.md, README.md, and scripts/verify_device.sh.

        Dispatch Sub-Agent C to run ALL Gates 1, 2, 3, and 4 (API 36 emulator E2E + cleanup). Fix any failures via Sub-Agent E before committing.

        Commit: feat: build B&W HOME launcher, live wallpaper, studio UI, and Play-safe guardrails.

    Phase 3 (Autonomous Adversarial Review & Self-Healing — Sub-Agent D → E → C):

        Execute Section 7 loop until fresh Sub-Agent D returns VERDICT: PASS (0 defects) and Sub-Agent C confirms all gates pass. Commit each fix round separately.

    Phase 4 (Tag & Final Audit Report — Orchestrator):

        Tag git tag v1.3.0.

        Print concise final sign-off report with:

            v1.2.0 (143,056 bytes) vs v1.3.0 APK byte size (< 180,000 bytes) + .aab bundle path & size

            aapt2 dump permissions exact output (confirming SET_WALLPAPER only)

            releaseRuntimeClasspath result (No dependencies)

            Total JVM unit tests passed by suite (+ regression tests added)

            lintRelease (0 / 0), audit_play_safety.sh pos/neg proofs, validate_skills.py count, verify_device.sh --self-test

            Live API 36 emulator E2E summary (zero-QUERY_ALL_PACKAGES app discovery, B&W + Text-Only modes, predictive back, live wallpaper preview, Color Correction launch, 600dp tablet layout, clean cleanup)

            Number of review rounds + bulleted summary of every defect caught and fixed

            Explicit note on untested surfaces (real BHIM/UPI check on Moto G37 Power hardware + API 31–33 live emulator)


One quick note for your Play Console submission later: even without `QUERY_ALL_PACKAGES`, keep your store listing screenshots and privacy declaration focused cleanly on **B&W Home Launcher & Wallpaper Studio** (no mention of Shizuku or system-override hacks), and test the signed `.apk` on your Moto G37 Power with Shizuku uninstalled and Developer Options off to confirm BHIM opens cleanly.
