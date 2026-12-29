**PRE-FLIGHT MANDATE:** Before planning, delegating, or writing any code, read `AGENTS.md` and load all relevant skills from `.agents/skills/` (`monoui-zero-bloat-java`, `android-monet-oem-compat`, `shizuku-ipc-hardening`, `android-bitmap-wallpaper`, `adversarial-android-review`, plus the vendored Android testing/emulator skills). Enforce their rules, `references/`, and guardrail scripts (`run_full_gate.sh`, `check_apk_budget.sh`, `audit_shizuku_ipc.sh`) across every phase and sub-agent. For all Gradle/shell/review sub-agents, export `JAVA_HOME=/home/boss/.local/opt/jdk17` and `PYTHONDONTWRITEBYTECODE=1`, and enforce a `120s` timeout on shell commands (with explicit cleanup of any emulator/AVD processes) so no audit stalls.

# Master One-Shot Upgrade Prompt: MonoUI v1.2.0
## Universal Cross-Device Edition (Android 12–17 / API 31–37) — B&W Wallpaper Studio, B&W Icons & OEM Compatibility Layer

---

## 1. Fixed Goal & Non-Negotiable Constraints

Upgrade the existing **MonoUI v1.1.0** Android repository (`com.monoui.app`) into **MonoUI v1.2.0**, transforming it from a Motorola-oriented utility into a **universal, device-agnostic Black & White Theme Studio** supporting **all Android devices running Android 12 through Android 17 (API 31–37)**—phones, foldables, and tablets—while preserving v1.1.0's working Shizuku permission flow, SystemUI Monet engine, Hardware Grayscale engine, and Quick Settings tiles.

### Capabilities to Deliver in v1.2.0
1. **Universal Version Tiering (API 31–37):**
   * **API 31–32 (Android 12/12L):** Automatically writes legacy `android.theme.customization.accent_color` alongside `system_palette` (omitting unsupported `theme_style`), uses `ACTION_OPEN_DOCUMENT` for gallery picking, and hides unsupported OS Themed Icons controls with a clear note pointing to Hardware Grayscale.
   * **API 33 (Android 13):** Uses `theme_style` and safely maps the Monochrome preset to `SPRITZ` (the lowest-chroma style supported on API 33, since `MONOCHROMATIC` debuted in API 34), enables `ACTION_PICK_IMAGES`, and enables Themed Icons controls.
   * **API 34–35 (Android 14–15):** Full native `MONOCHROMATIC` `theme_style`, API 34+ `PendingIntent` Quick Settings tile launches, and edge-to-edge compliance.
   * **API 36–37 (Android 16–17):** Full `MONOCHROMATIC`, automatic themed-icon awareness (explaining that Android 16 QPR2+/17 auto-themes even third-party icons without monochrome assets), and responsive large-screen/foldable layout support (`600dp` max centered column).
2. **Universal OEM Compatibility Layer (Zero Hardcoded Single-Phone Assumptions):**
   * Detect device manufacturer/brand (`Pixel`, `Motorola`, `Nothing`, `Samsung`, `Xiaomi/Redmi/POCO`, `OnePlus/OPPO/Realme`, `Vivo/iQOO`, `Generic AOSP`) via a pure-Java `OemProfile` registry.
   * Provide vendor-aware Wallpaper & Style / Icon Style shortcut chains with guaranteed fallbacks.
   * Surface concise, truthful, non-blocking inline compatibility hints where an OEM restricts non-root theming (e.g., Samsung One UI Color Palette / One UI 8.5+ Dual Messenger revert warning; Xiaomi HyperOS "USB debugging (Security settings)" Shizuku hint).
3. **Black & White Wallpaper Studio:**
   * Convert any user-selected gallery photo into a B&W wallpaper on a background thread (`ImageDecoder` + `ColorMatrix` + `Canvas` + `WallpaperManager`) with 4 presets (`True Grayscale`, `Noir`, `OLED Dimmed`, `Soft Matte`).
   * Generate 4 zero-asset procedural AMOLED B&W wallpapers (`Pure AMOLED`, `Minimal Grid`, `Mono Noise`, `Vignette Slate`) adapted cleanly to any phone, foldable, or tablet display aspect ratio.
   * Support targeting **Both (`Home + Lock`)**, **Home Only**, or **Lock Only** without overwriting MonoUI's active `"color_source": "preset"` Monet theme.
4. **Universal Black & White Icons Controller:**
   * Dynamically resolve the active default home launcher package on any device.
   * Attempt a best-effort, injection-proof **Themed Icons** toggle via the existing Shizuku `UserService` (`content update` against `<launcherPkg>.grid_control/icon_themed`) with anti-false-positive output parsing.
   * Offer a **1-Tap Open Icon Style** OEM-aware fallback shortcut when the launcher blocks programmatic writes or Shizuku is not running.
   * Upgrade MonoUI's own launcher icon (`ic_launcher.xml`) with a crisp `<monochrome>` adaptive vector layer.
5. **Unified "One-Tap Full B&W Setup" & Upgraded Live Preview:**
   * Top-level quick action coordinating SystemUI Monochrome + B&W Wallpaper + B&W Themed Icons.
   * Upgraded `PreviewCard` showing the active B&W wallpaper backdrop + 4 monochrome mock app icons alongside the Quick Settings tiles, volume slider, and switch.

### Non-Negotiable Hard Constraints
* **Tech Stack:** Pure **Java 17** + **Pure Android Framework SDK** + **Programmatic Code UI**. Zero XML layout files (`res/layout/` must NOT exist; XML is restricted strictly to `AndroidManifest.xml`, `themes.xml`, and vector drawables).
* **SDK Targets:** `minSdk = 31`. Auto-detect highest installed SDK in `$ANDROID_HOME/platforms` (`compileSdk` / `targetSdk` preferred `36` or `37`, minimum `35`).
* **Strict Dependency Freeze:** Do **NOT** add any new `implementation` dependencies beyond the exact Shizuku libraries already in v1.1.0.
  * **FORBIDDEN:** `androidx.activity`, `androidx.appcompat`, `androidx.exifinterface`, `material`, `glide`, `coil`, `kotlin-stdlib`, `gson`.
* **Minimal Permissions:** Add **ONLY** `<uses-permission android:name="android.permission.SET_WALLPAPER" />` (install-time permission, zero runtime dialog). NEVER add `READ_MEDIA_IMAGES`, `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE`, or `INTERNET`.
* **APK Size Gate:** Signed, R8-minified release APK (`assembleRelease`) MUST remain strictly **under 200,000 bytes (200 KB)** (target: 120–170 KB). Zero bundled PNG/JPG/WebP wallpapers in `res/`.
* **Zero Regressions:** All existing v1.1.0 tests, Shizuku onboarding/grant/re-grant flows, Monet theming, Hardware Grayscale, rotation survival, and Quick Settings tiles MUST keep passing cleanly.

---

## 2. Orchestrator + Sub-Agent Execution Architecture

You are the **Lead Orchestrator**. Inspect the existing v1.1.0 repository baseline first (existing `Shizuku` AIDL/`UserService` class names, package structure, current test count, and release APK size), then execute via specialized **Sub-Agents** with strict file ownership.

### Sub-Agent Roster & Exclusive File Ownership
Never allow two parallel sub-agents to edit the same file. **Only the Orchestrator runs `git` commands.**

| Role | Exclusive File Ownership | Responsibility |
| :--- | :--- | :--- |
| **Orchestrator (You)** | `PROMPT_V1.2.md`, `AndroidManifest.xml`, `proguard-rules.pro`, `res/drawable/ic_launcher_monochrome.xml`, `res/mipmap-anydpi-v26/ic_launcher.xml`, `scripts/verify_device.sh`, all `git` operations | Audits v1.1.0 baseline, updates manifest/R8/adaptive icon, dispatches sub-agents, enforces every gate, commits per phase, tags `v1.2.0`. |
| **Sub-Agent A: Core, Compat & TDD Worker** | `app/src/test/java/com/monoui/app/core/*`, `app/src/main/java/com/monoui/app/core/ApiCapabilities.java`, `OemProfile.java`, `WallpaperMath.java`, `IconCommandParser.java`, `ThemeJsonMerger.java` (API 31–33 compatibility upgrade), `ThemeEngine.java`, `WallpaperEngine.java`, `IconThemeEngine.java`, and existing Shizuku AIDL/`UserService` files | Strict TDD: writes adversarial pure-JVM unit tests first (confirm red), implements API 31–37 tiering, OEM registry, wallpaper engine, and hardened Shizuku `setThemedIcons` IPC (confirm green). |
| **Sub-Agent B: Responsive UI Worker** | `app/src/main/java/com/monoui/app/ui/WallpaperSectionView.java`, `IconThemeSectionView.java`, `PreviewCard.java`, `UiFactory.java` (additive helpers), `OnboardingView.java` (OEM Shizuku tip), `MainActivity.java` | Builds responsive AMOLED Code UI (`600dp` max centered column for tablets/foldables), version-aware controls, OEM compatibility notice, Photo Picker integration, state preservation, and async loading/double-tap guards. |
| **Sub-Agent C: Build, Gate & Emulator Verifier** | Read-only + Shell / Emulator execution | Runs JVM tests, `lintRelease`, dependency diff, `assembleRelease`, APK byte/entry audit, `bash -n`, and live emulator verification + AVD cleanup. Returns ONLY a compact Pass/Fail metrics report + exact failing lines. |
| **Sub-Agent D: Adversarial Principal Reviewer** | Read-only (**Fresh Context Window**) | Spawned with **zero prior implementation history**. Receives ONLY modified/added files, `git diff`, lint report, APK listing, and Section 7 Rubric. |
| **Sub-Agent E: Fixer Worker** | Only files named in Reviewer/Verifier defect list | Fixes root causes cleanly and adds regression unit tests for every logic defect discovered. |

### Operational Rules
1. **Baseline First:** Inspect v1.1.0 files before writing code so all edits integrate cleanly with existing class/package names.
2. **Fresh Context for Reviews:** Every invocation of **Sub-Agent D** MUST be a fresh sub-agent call with zero implementation monologue.
3. **Graceful Fallback:** If the host tool cannot spawn sub-agents, execute each role sequentially yourself while strictly honoring the same file ownership, TDD order, gates, and hostile review rubric.

---

## 3. Mandatory Git Discipline (Orchestrator Only)
1. **Commit This Prompt First:** Save this prompt verbatim to `PROMPT_V1.2.md` and commit immediately (`git add PROMPT_V1.2.md && git commit -m "docs: add v1.2.0 universal Android 12-17 upgrade prompt"`).
2. **Atomic Phase Commits:** Commit each phase ONLY after **Sub-Agent C** confirms its gates pass.
3. **Separate Fix Commits:** Commit every autonomous review-and-fix round separately (`fix: resolve v1.2.0 review round N defects`).
4. **Release Tag:** Tag the final verified commit `v1.2.0` (`git tag v1.2.0`).

---

## 4. Exact Repository Delta
```text
MonoUI/
├── PROMPT_V1.2.md                                              [NEW]
├── scripts/verify_device.sh                                    [UPDATE: device-agnostic checks]
└── app/
    ├── proguard-rules.pro                                      [UPDATE if AIDL/UserService changes]
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml                             [UPDATE: SET_WALLPAPER + HOME/OEM <queries>]
        │   ├── aidl/...                                        [UPDATE: add setThemedIcons to existing AIDL]
        │   ├── res/
        │   │   ├── drawable/ic_launcher_monochrome.xml         [NEW: crisp B&W adaptive icon vector]
        │   │   └── mipmap-anydpi-v26/ic_launcher.xml           [UPDATE: add <monochrome> layer]
        │   └── java/com/monoui/app/
        │       ├── MainActivity.java                           [UPDATE: responsive layout, Wallpaper, Icons, Full B&W]
        │       ├── core/
        │       │   ├── ApiCapabilities.java                    [NEW: pure Java, API 31-37 capability matrix]
        │       │   ├── OemProfile.java                         [NEW: pure Java, cross-OEM registry & hints]
        │       │   ├── ThemeJsonMerger.java                    [UPDATE: API 31-32 accent_color & API 33 SPRITZ]
        │       │   ├── ThemeEngine.java                        [UPDATE: pass Build.VERSION.SDK_INT to merger]
        │       │   ├── WallpaperMath.java                      [NEW: pure Java, zero android.*]
        │       │   ├── IconCommandParser.java                  [NEW: pure Java, zero android.*]
        │       │   ├── WallpaperEngine.java                    [NEW: ImageDecoder + Canvas + WallpaperManager]
        │       │   └── IconThemeEngine.java                    [NEW: universal launcher detect + Shizuku + OEM fallback]
        │       ├── shizuku/...                                 [UPDATE: hardened setThemedIcons IPC]
        │       └── ui/
        │           ├── OnboardingView.java                     [UPDATE: Xiaomi/OEM-specific Shizuku note]
        │           ├── PreviewCard.java                        [UPDATE: B&W wallpaper backdrop + 4 mono icons]
        │           ├── WallpaperSectionView.java               [NEW: picker, filters, procedural swatches, apply]
        │           └── IconThemeSectionView.java               [NEW: API/OEM-aware icon controls & shortcut]
        └── test/java/com/monoui/app/core/
            ├── ApiCapabilitiesTest.java                        [NEW: API 31-37 matrix unit tests]
            ├── OemProfileTest.java                             [NEW: OEM detection & intent priority unit tests]
            ├── ThemeJsonMergerTest.java                        [UPDATE: add API 31/32/33/34+ merge tests]
            ├── WallpaperMathTest.java                          [NEW: adversarial graphics/crop/noise tests]
            └── IconCommandParserTest.java                      [NEW: command injection & anti-false-positive tests]

5. Extremely Detailed Implementation Specifications
A. Manifest, Adaptive Icon & ProGuard (Orchestrator)

    AndroidManifest.xml:

        Add <uses-permission android:name="android.permission.SET_WALLPAPER" />.

        Inside <queries>, retain Shizuku queries and add universal intents + major OEM wallpaper/personalization packages (needed for resolveActivity on Android 11+):

            <intent><action android:name="android.intent.action.MAIN" /><category android:name="android.intent.category.HOME" /></intent>

            <intent><action android:name="android.intent.action.SET_WALLPAPER" /></intent>

            <package> entries for OEM Wallpaper/Personalization packages: com.google.android.apps.wallpaper, com.android.wallpaper, com.motorola.personalize, com.samsung.android.app.dressroom, com.samsung.android.themestore, com.android.thememanager, com.miui.miwallpaper, com.oplus.wallpapers, com.heytap.themestore, com.nothing.wallpaper, com.bbk.theme.

        Verify android:allowBackup="false", zero internet/storage permissions, and explicit android:exported on all components.

    Adaptive Monochrome Launcher Icon:

        Create res/drawable/ic_launcher_monochrome.xml (108dp viewport, clean minimalist monochrome mark inside the 66dp safe zone, #FFFFFF fill).

        Update res/mipmap-anydpi-v26/ic_launcher.xml to include <monochrome android:drawable="@drawable/ic_launcher_monochrome" />.

    proguard-rules.pro: Ensure R8 preserves the updated Shizuku AIDL stub/proxy and UserService methods cleanly.

B. Pure Logic Layer — Zero android.* Imports (Sub-Agent A)
1. core/ApiCapabilities.java

Pure Java capability matrix parameterized by int sdkInt (testable for every API level 31..37+ on JVM):

    MIN_SUPPORTED_SDK = 31, MAX_TESTED_SDK = 37.

    supportsThemeStyle(int sdkInt) → sdkInt >= 33 (Android 13+).

    supportsMonochromaticStyle(int sdkInt) → sdkInt >= 34 (Android 14+).

    requiresLegacyAccentKey(int sdkInt) → sdkInt <= 32 (Android 12/12L).

    supportsSystemPhotoPicker(int sdkInt) → sdkInt >= 33 (Android 13+).

    supportsThemedIcons(int sdkInt) → sdkInt >= 33 (Android 13+).

    supportsAutoForcedThemedIcons(int sdkInt) → sdkInt >= 36 (Android 16 QPR2+/17).

    requiresTilePendingIntent(int sdkInt) → sdkInt >= 34 (Android 14+).

    resolveEffectiveStyle(ThemeStyle requested, int sdkInt):

        If sdkInt <= 32: returns ThemeStyle.TONAL_SPOT (legacy mode; theme_style not written).

        If sdkInt == 33 and requested == ThemeStyle.MONOCHROMATIC: returns ThemeStyle.SPRITZ (safe low-chroma fallback for Android 13).

        Otherwise returns requested (or MONOCHROMATIC if null and sdkInt >= 34).

    availableStyles(int sdkInt): Returns exact list of ThemeStyle values supported on that API level (empty/hidden on API 31–32; excludes MONOCHROMATIC on API 33; full list on API 34+).

2. core/OemProfile.java

Pure Java OEM detector parameterized by (String manufacturer, String brand, int sdkInt) (zero android.os.Build direct calls inside logic; provide a thin factory fromDevice() or pass Build.MANUFACTURER, Build.BRAND, Build.VERSION.SDK_INT from Android callers):

    Enum OemFamily: GOOGLE, MOTOROLA, SAMSUNG, XIAOMI, OPLUS (OnePlus/OPPO/Realme), NOTHING, VIVO (Vivo/iQOO), GENERIC.

    detect(String manufacturer, String brand) (case-insensitive, null-safe):

        "google" → GOOGLE

        "motorola" / "moto" → MOTOROLA

        "samsung" → SAMSUNG

        "xiaomi" / "redmi" / "poco" → XIAOMI

        "oneplus" / "oppo" / "realme" → OPLUS

        "nothing" / "cmf" → NOTHING

        "vivo" / "iqoo" → VIVO

        Everything else → GENERIC.

    getStyleShortcutPackages(OemFamily family): Ordered array of vendor personalization/wallpaper packages to attempt before ACTION_SET_WALLPAPER and ACTION_DISPLAY_SETTINGS (e.g., SAMSUNG → ["com.samsung.android.app.dressroom", "com.samsung.android.themestore"]; XIAOMI → ["com.android.thememanager", "com.miui.miwallpaper"]; OPLUS → ["com.oplus.wallpapers", "com.heytap.themestore"]; MOTOROLA → ["com.motorola.personalize", "com.google.android.apps.wallpaper"]; NOTHING → ["com.nothing.wallpaper", "com.google.android.apps.wallpaper"]; VIVO → ["com.bbk.theme"]; GOOGLE/GENERIC → ["com.google.android.apps.wallpaper", "com.android.wallpaper"]).

    getThemeCompatibilityNote(OemFamily family, int sdkInt):

        SAMSUNG: Concise note explaining One UI's own Quick Settings follow Samsung Color Palette (Google & Material You apps update immediately), and on Android 16+/One UI 8.5+ an active Dual Messenger profile can revert palette updates.

        XIAOMI: Concise note explaining HyperOS/MIUI Control Center uses its own skin while Material You apps update cleanly, and Hardware Grayscale converts the entire screen to B&W.

        OPLUS / VIVO: Concise note explaining Material You apps update immediately and Hardware Grayscale gives full-screen B&W.

        GOOGLE / MOTOROLA / NOTHING / GENERIC: null (or API 31–33 version note if sdkInt < 34, e.g., Android 13 uses low-chroma Spritz; Android 12 uses accent palette + Hardware Grayscale).

    getShizukuSetupTip(OemFamily family):

        XIAOMI: "HyperOS/MIUI tip: Enable 'USB debugging (Security settings)' in Developer Options if Shizuku grant is blocked."

        OPLUS: "OxygenOS/ColorOS tip: Enable 'Disable permission monitoring' in Developer Options if Shizuku grant is blocked."

        Others: null.

3. core/ThemeJsonMerger.java (API 31–37 Compatibility Upgrade)

Keep existing v1.1.0 signatures intact (defaulting to API 34+ behavior so existing tests stay green) and add API-aware overload mergeForApi(String existingJson, String hexColor, ThemeStyle style, long timestampMillis, int sdkInt):

    API 31–32 (requiresLegacyAccentKey): Writes android.theme.customization.system_palette, android.theme.customization.accent_color (same normalized 6-char hex), android.theme.customization.color_source = "preset", and _applied_timestamp. Removes/does NOT write android.theme.customization.theme_style (unsupported on Android 12).

    API 33: Resolves effectiveStyle = ApiCapabilities.resolveEffectiveStyle(style, 33) (maps MONOCHROMATIC → SPRITZ), writes system_palette, theme_style, color_source = "preset", _applied_timestamp, and removes legacy accent_color.

    API 34+: Writes system_palette, theme_style (including MONOCHROMATIC), color_source = "preset", _applied_timestamp, and removes legacy accent_color.

    stripColorKeys(...): Removes system_palette, accent_color, theme_style, and color_source while preserving ALL unrelated OEM keys (Motorola fonts, Samsung/Nothing/Pixel keys) and updating _applied_timestamp.

4. core/WallpaperMath.java (Zero android.* Imports)

    Enums BwFilterPreset (TRUE_GRAYSCALE, NOIR_HIGH_CONTRAST, OLED_DIMMED, SOFT_MATTE), ProceduralStyle (PURE_AMOLED, MINIMAL_GRID, MONO_NOISE, VIGNETTE_SLATE), WallpaperTarget (BOTH, HOME, LOCK).

    buildGrayscaleColorMatrix(BwFilterPreset preset) → exact 20-float Rec.601 luminance (0.299, 0.587, 0.114) + contrast/brightness matrix.

    applyMatrixToRgb(float[] matrix, int r, int g, int b) → rounds and clamps each channel to [0, 255].

    computeDownsampleFactor(int srcW, int srcH, int reqW, int reqH) → largest power-of-two >= 1 keeping decoded image >= target dimensions while preventing OOM on 50MP/108MP photos.

    computeCenterCropRect(int srcW, int srcH, int targetW, int targetH) → exact [left, top, right, bottom] centered crop matching target aspect ratio; validates all args > 0.

    computeTargetWallpaperBounds(int windowW, int windowH, int desiredMinW, int desiredMinH, boolean isTabletOrLargeScreen):

        Fallback (1080, 2400) if window bounds <= 0.

        Large-Screen / Foldable / Tablet Aware: If isTabletOrLargeScreen (smallest screen width >= 600dp), preserve the natural display aspect ratio (windowW, windowH) (capped at max 3840px on longest side to prevent OOM); on standard phones, normalize to portrait (Math.min(windowW, windowH), Math.max(windowW, windowH)) so wallpapers never stretch if applied while temporarily rotated to landscape.

    generateNoisePixels(int width, int height, int seed, int minLum, int maxLum) → deterministic xorshift32 PRNG (nonzero seed guard), clamped [0, 255], packed 0xFF000000 | (lum << 16) | (lum << 8) | lum.

5. core/IconCommandParser.java (Zero android.* Imports)

    Enum IconToggleStatus: APPLIED, UNSUPPORTED_ANDROID_VERSION, SHIZUKU_UNAVAILABLE, OEM_LAUNCHER_BLOCKED, INVALID_LAUNCHER, TIMEOUT, ERROR.

    sanitizeLauncherPackage(String pkg): Strict regex ^[a-zA-Z][a-zA-Z0-9_]*(\.[a-zA-Z][a-zA-Z0-9_]*)+$, length <= 128, rejects null/empty/shell metacharacters/path traversal/Unicode.

    buildContentUpdateArgs(String launcherPkg, boolean enable): Exact 6-element ProcessBuilder array ["content", "update", "--uri", "content://" + safePkg + ".grid_control/icon_themed", "--bind", "boolean_value:b:" + enable]. NEVER sh -c.

    parseCommandOutput(int exitCode, String stdout, String stderr): Anti-false-positive parser that catches content update failures even when exitCode == 0 (error while accessing provider, securityexception, permission denial, exception, could not find provider, failed, unknown url → OEM_LAUNCHER_BLOCKED).

C. System & Background Engines (Sub-Agent A)

    core/WallpaperEngine.java:

        Single-thread ExecutorService shut down cleanly in MainActivity.onDestroy(), posting UI callbacks via Handler(Looper.getMainLooper()).

        Resolves target bounds from WindowManager.getCurrentWindowMetrics() + Configuration.smallestScreenWidthDp >= 600 via WallpaperMath.computeTargetWallpaperBounds(...).

        Decodes gallery URIs via ImageDecoder with ImageDecoder.ALLOCATOR_SOFTWARE and setTargetSampleSize(...) (auto-handles EXIF orientation, avoids HARDWARE bitmap crashes and OOMs).

        Center-crops via WallpaperMath.computeCenterCropRect, draws with ColorMatrixColorFilter, applies via WallpaperManager.setBitmap(out, null, true, flags).

        Generates PURE_AMOLED, MINIMAL_GRID, MONO_NOISE (bulk bitmap.setPixels), and VIGNETTE_SLATE (RadialGradient) procedurally with zero bundled assets.

        Recycles every temporary Bitmap inside finally. Never alters theme_customization_overlay_packages.

    Hardened Shizuku UserService Extension + core/IconThemeEngine.java:

        Extend existing Shizuku AIDL with String setThemedIcons(String launcherPkg, boolean enable);.

        Inside UserService: build args via IconCommandParser.buildContentUpdateArgs, execute via ProcessBuilder(args), enforce 5-second timeout (destroyForcibly() on timeout), bound stdout/stderr reads to 4096 chars, parse via IconCommandParser.parseCommandOutput.

        IconThemeEngine:

            Short-circuits with UNSUPPORTED_ANDROID_VERSION on API 31–32 (!ApiCapabilities.supportsThemedIcons).

            Detects active default home launcher via PackageManager.resolveActivity(ACTION_MAIN + CATEGORY_HOME, MATCH_DEFAULT_ONLY) (ignoring "android" resolver activity).

            Binds Shizuku UserService on background thread, unbinds cleanly in finally.

            openThemedIconSettings(Context, OemProfile.OemFamily): Tries OemProfile.getStyleShortcutPackages(family) launch/set-wallpaper intents in order → generic Intent.ACTION_SET_WALLPAPER → Settings.ACTION_DISPLAY_SETTINGS, catching ActivityNotFoundException | SecurityException at every step.

D. Responsive Cross-Device Programmatic Code UI (Sub-Agent B)

Maintain the exact v1.1.0 AMOLED visual style (#000000, #111111 cards with 1dp #262626 border and 16dp corners, #FFFFFF primary buttons, #A0A0A0 secondary text, dp/sp units only, >= 48dp touch targets).

    Large-Screen / Foldable Responsiveness (Android 16/17 Compliant):

        Wrap main content inside a centered container capped at 600dp maximum width on tablets/foldables (Math.min(availableWidthPx, dp(600))) so MonoUI looks intentional on every screen size from compact phones to unfolded foldables and tablets.

        Use Flow/wrapping horizontal rows or HorizontalScrollView for preset/style chips so narrow displays never clip text.

    Version- & OEM-Aware UI Adaptation:

        Header & Compat Banner: Shows detected device/Android tier cleanly (e.g., Android 16 • Native Monochrome or Android 12 • Legacy Palette). If OemProfile.getThemeCompatibilityNote(...) is non-null, render a compact, dismissible or subtle info pill inside the Theme section (never spammy).

        OnboardingView (OnboardingView.java): If OemProfile.getShizukuSetupTip(...) is non-null (Xiaomi/OnePlus/OPPO/Realme), display that 1-line OEM tip cleanly inside the Shizuku onboarding card.

        Theme Style Chips: Populate exclusively from ApiCapabilities.availableStyles(Build.VERSION.SDK_INT) so users on Android 12 or 13 are never offered broken/unsupported styles.

    Upgraded PreviewCard.java:

        Renders the selected procedural B&W style or live ColorMatrixColorFilter-tinted gallery thumbnail behind the Quick Settings tiles, volume slider, switch, and a bottom row of 4 monochrome squircle mock app icons.

    New WallpaperSectionView.java:

        Photo Picker button (MediaStore.ACTION_PICK_IMAGES when ApiCapabilities.supportsSystemPhotoPicker and resolvable, else Intent.ACTION_OPEN_DOCUMENT image/*), Clear Photo pill, 4 filter chips (True Grayscale, Noir, OLED Dimmed, Soft Matte), 4 procedural swatches (Pure AMOLED, Minimal Grid, Mono Noise, Vignette Slate), target chips (Both, Home, Lock), and double-tap-guarded "Apply B&W Wallpaper" button.

    New IconThemeSectionView.java:

        Shows detected launcher label.

        On API 31–32: cleanly explains "Themed icons require Android 13+. Use Hardware Grayscale above to turn all icons B&W."

        On API 33+: shows "Enable B&W Icons" (Shizuku best-effort toggle) + "Open Icon Style" (OEM-aware shortcut). On API 36+, notes that Android 16+/17 auto-themes even third-party icons once enabled; on API 33–35, notes that Hardware Grayscale covers remaining non-adaptive icons.

    Updated MainActivity.java:

        Adds top-level "One-Tap Full B&W Setup" card coordinating SystemUI Monochrome + B&W Wallpaper + B&W Icons (gracefully skipping unsupported steps by API level or unavailable Shizuku without failing).

        Preserves all wallpaper/icon/theme UI state across rotation and Monet-triggered Activity recreation (onSaveInstanceState).

        Recycles cached preview Bitmaps and calls wallpaperEngine.shutdown() in onDestroy().

6. Comprehensive Testing Strategy (HOW to Test & WHAT to Test)

Follow Strict TDD: write all new JVM unit tests FIRST, confirm they fail (Red), implement production code until 100% pass (Green), then verify all build, lint, binary, and emulator gates.
Gate 1: Adversarial JVM Unit Tests (./gradlew testDebugUnitTest)

Keep all existing v1.1.0 tests 100% passing AND add/update these 5 test suites:

    ApiCapabilitiesTest.java MUST test:

        Exact feature flags for every API level 31, 32, 33, 34, 35, 36, 37.

        resolveEffectiveStyle(MONOCHROMATIC, 33) → SPRITZ; resolveEffectiveStyle(MONOCHROMATIC, 34) → MONOCHROMATIC; resolveEffectiveStyle(MONOCHROMATIC, 37) → MONOCHROMATIC.

        availableStyles(31) is empty; availableStyles(33) contains SPRITZ and excludes MONOCHROMATIC; availableStyles(34..37) includes MONOCHROMATIC.

    OemProfileTest.java MUST test:

        Accurate detection for "Google", "motorola", "SAMSUNG", "Xiaomi", "Redmi", "POCO", "OnePlus", "OPPO", "realme", "Nothing", "vivo", "iQOO", unknown brand "Fairphone" → GENERIC, plus null/blank inputs → GENERIC.

        Non-empty shortcut package lists for every OemFamily (no null/blank package names).

        Non-null compatibility note for SAMSUNG (mentioning Color Palette / Dual Messenger on API 36+) and XIAOMI; non-null Shizuku tip for XIAOMI and OPLUS.

    ThemeJsonMergerTest.java (Extended) MUST test:

        mergeForApi(..., 31) and mergeForApi(..., 32) write both system_palette AND accent_color, set color_source = "preset", preserve unrelated OEM keys, and do NOT write theme_style.

        mergeForApi(..., 33) with MONOCHROMATIC writes theme_style = "SPRITZ" and removes legacy accent_color.

        mergeForApi(..., 34) and mergeForApi(..., 37) write theme_style = "MONOCHROMATIC" and remove legacy accent_color.

        stripColorKeys(...) strips accent_color as well as system_palette, theme_style, and color_source.

    WallpaperMathTest.java MUST test:

        Grayscale invariant (R' == G' == B', clamped [0, 255]) across all BwFilterPreset values and primary/arbitrary/boundary RGB colors; preset contrast/brightness differentiation; null fallback.

        computeDownsampleFactor for tiny, exact, 4K, 108MP (12000x9000), and invalid <= 0 inputs.

        computeCenterCropRect for portrait, landscape, square, ultrawide, foldable, and 1x1 inputs (aspect ratio within 2%, bounds valid, symmetric centering); IllegalArgumentException on <= 0.

        computeTargetWallpaperBounds for phone rotated landscape (2400, 1080, false) → (1080, 2400), tablet landscape (2560, 1600, true) → (2560, 1600), oversized 8K tablet capped <= 3840, and invalid bounds fallback.

        generateNoisePixels determinism, alpha 0xFF, R == G == B, bounds [minLum, maxLum], and seed == 0 guard.

    IconCommandParserTest.java MUST test:

        Valid packages (com.motorola.launcher3, com.sec.android.app.launcher, com.miui.home, com.android.launcher3, com.google.android.apps.nexuslauncher) accepted.

        Injection/malformed payloads (null, "", "single", "com.foo; rm -rf /", "com.foo && id", "com.foo$(id)", "com.foo\id`", "com.foo..bar", 129-char name, Unicode/emoji) rejected with IllegalArgumentException`.

        Exact 6-element ProcessBuilder arg array construction.

        Anti-false-positive output parsing: exit 0 + empty → APPLIED; exit 0 + "Error while accessing provider" / "SecurityException" / "Permission Denial" → OEM_LAUNCHER_BLOCKED; exit 1 + "Could not find provider" → OEM_LAUNCHER_BLOCKED; exit 1 + generic stderr → ERROR; null stdout/stderr safe.

Gate 2: Static Analysis, Dependency Freeze & Binary Audit (Sub-Agent C)

ALL SIX commands MUST pass cleanly:

    ./gradlew testDebugUnitTest → 100% pass, 0 skipped.

    ./gradlew lintRelease → 0 errors AND 0 warnings (zero lazy suppressions).

    ./gradlew :app:dependencies --configuration releaseRuntimeClasspath → MUST match the exact v1.1.0 Shizuku dependency set (zero newly added libraries).

    ./gradlew assembleRelease → outputs signed app/build/outputs/apk/release/app-release.apk.

    stat -c%s app/build/outputs/apk/release/app-release.apk → strictly < 200,000 bytes (200 KB).

    unzip -l app/build/outputs/apk/release/app-release.apk + bash -n scripts/verify_device.sh → zero bundled PNG/JPG wallpapers, zero unintended libraries, ic_launcher_monochrome.xml compiled, clean shell syntax.

Gate 3: Device-Agnostic Verification Script (scripts/verify_device.sh)

Update scripts/verify_device.sh to remove any Motorola-only wording/assumptions:

    Print connected device ro.product.manufacturer, ro.product.model, and ro.build.version.sdk.

    Assert ro.build.version.sdk >= 31.

    Verify SET_WALLPAPER install grant, zero crash on cold-start before/after WRITE_SECURE_SETTINGS grant, and preservation of theme_customization_overlay_packages across wallpaper application.

Gate 4: Live Emulator Verification (Sub-Agent C)

If an Android SDK emulator/AVD is available in the environment, boot an emulator (API 36 or 37 preferred), install app-release.apk, and verify end-to-end:

    Cold-start crash check before and after WRITE_SECURE_SETTINGS grant (logcat asserts zero FATAL EXCEPTION, zero ANR).

    Procedural B&W wallpaper apply succeeds with zero crash AND theme_customization_overlay_packages preserves "MONOCHROMATIC" and "preset".

    Photo Picker intent resolution + B&W Icons toggle + OEM fallback shortcut launch without crashing.

    Screen rotation + Monet-triggered Activity recreation preserve wallpaper/icon selections without leaking bitmaps.

    scripts/verify_device.sh exits 0.

    Shut down emulator cleanly and clean up any temporary AVD/files.

7. High-Grade Adversarial Review Rubric & Self-Healing Loop (Sub-Agent D → E → C)

Do NOT stop at the first passing build. Run an Autonomous Adversarial Review & Self-Healing Loop (up to 4 iterations; exit ONLY when a fresh Sub-Agent D returns VERDICT: PASS with 0 defects across ALL 7 dimensions).
High-Grade Review Rubric (Strict PASS/FAIL — Zero Compromises)

Instruct Sub-Agent D (Hostile Principal Android Systems, Security & Multi-OEM Engineer) to audit every changed/added file, git diff, app/build/reports/lint-results-release.txt, and unzip -l output against:

    Universal Device & API 31–37 Correctness: Zero hardcoded Motorola-only logic, strings, or crashes on Samsung/Xiaomi/OnePlus/Pixel/AOSP; API 31–32 legacy accent_color and API 33 SPRITZ fallback work cleanly; API 31–32 hides unsupported OS Themed Icons and uses ACTION_OPEN_DOCUMENT instead of crashing on ACTION_PICK_IMAGES; API 34+ uses PendingIntent in TileService; large screens/foldables use responsive 600dp max width and non-stretched wallpaper bounds.

    Zero-Bloat & Dependency Purity: Zero newly added runtime dependencies; zero bundled raster wallpaper images; zero android.* imports in ApiCapabilities, OemProfile, WallpaperMath, or IconCommandParser; zero TODO/FIXME/dead code; APK strictly < 200 KB.

    Command Injection & IPC Hardening: Shizuku UserService.setThemedIcons validates launcherPkg via IconCommandParser, NEVER calls sh -c, uses ProcessBuilder(String[]), enforces a 5s timeout with destroyForcibly(), bounds stream reads, and unbinds cleanly in finally.

    False-Positive Immunity & Honesty: IconCommandParser catches exitCode == 0 provider failures and reports OEM_LAUNCHER_BLOCKED accurately; OEM compatibility hints are accurate and non-misleading.

    Graphics, Memory & Thread Safety: Zero bitmap decoding, noise generation, or WallpaperManager.setBitmap() on the main thread; ImageDecoder explicitly sets ALLOCATOR_SOFTWARE and setTargetSampleSize; all temporary full-res Bitmaps recycled in finally; cached preview bitmaps and ExecutorService cleaned up in onDestroy(); UI callbacks check !isFinishing() && !isDestroyed(); double-tap Apply blocked while busy.

    Lifecycle, Rotation & Monet Synergy: onSaveInstanceState preserves wallpaper filter, procedural style, target, and picked URI safely (handling expired URI grants without crashing); applying a wallpaper never overwrites theme_customization_overlay_packages.

    Test Depth & Zero Regressions: Adversarial JVM unit tests cover all 5 suites; every logic defect found during review gets a new regression unit test; all v1.1.0 Shizuku, Monet, Grayscale, and QS tile features remain 100% functional; 0 lint errors, 0 lint warnings.

Loop Protocol (Orchestrator-Driven)

    Spawn fresh Sub-Agent D with changed files, git diff, lint report, and APK listing. Require exact format:

        VERDICT: PASS | FAIL

        Numbered Defect List: [Severity: BLOCKER|MAJOR|MINOR] File:Line — Root Cause — Required Fix

    If VERDICT: FAIL:

        Spawn Sub-Agent E (Fixer Worker) scoped to reported files to apply root-cause fixes + regression unit tests.

        Spawn Sub-Agent C (Build & Gate Verifier) to re-run ALL Gate 2 (and Gate 4 if runtime/UI changed) checks.

        Orchestrator commits: git add . && git commit -m "fix: resolve v1.2.0 review round N defects".

        Loop back to Step 1 with a fresh Sub-Agent D.

    Exit ONLY when Sub-Agent D returns VERDICT: PASS (0 defects) AND Sub-Agent C confirms 100% Gate 2 + Gate 4 pass.

8. Phased Execution Plan & Final Sign-Off Report

    Phase 0 (Baseline Audit & Setup — Orchestrator):

        Inspect v1.1.0 repo files, SDK level, test count, and APK byte size.

        Save this prompt to PROMPT_V1.2.md and commit: docs: add v1.2.0 universal Android 12-17 upgrade prompt.

        Update AndroidManifest.xml (SET_WALLPAPER + universal launcher/OEM <queries>), add res/drawable/ic_launcher_monochrome.xml, update res/mipmap-anydpi-v26/ic_launcher.xml, and update proguard-rules.pro if needed. Commit: chore: add wallpaper permission, universal OEM queries, and monochrome adaptive icon.

    Phase 1 (Core, Compat & Strict TDD — Sub-Agent A → Sub-Agent C):

        Dispatch Sub-Agent A to write ApiCapabilitiesTest, OemProfileTest, extended ThemeJsonMergerTest, WallpaperMathTest, and IconCommandParserTest FIRST (confirm red), then implement ApiCapabilities, OemProfile, updated ThemeJsonMerger/ThemeEngine, WallpaperMath, IconCommandParser, WallpaperEngine, IconThemeEngine, and hardened Shizuku UserService.setThemedIcons (confirm green).

        Dispatch Sub-Agent C to run ./gradlew testDebugUnitTest.

        Orchestrator commits: feat: implement Android 12-17 tiering, OEM compat layer, B&W wallpaper engine, and icon controller.

    Phase 2 (Responsive UI & Device-Agnostic Script — Sub-Agent B → Orchestrator → Sub-Agent C):

        Dispatch Sub-Agent B to build WallpaperSectionView, IconThemeSectionView, upgrade PreviewCard and OnboardingView, and integrate responsive layout + One-Tap Full B&W Setup into MainActivity.

        Orchestrator updates scripts/verify_device.sh.

        Dispatch Sub-Agent C to run ALL Gate 2 checks (and Gate 4 emulator checks). If anything fails, dispatch Sub-Agent E → re-verify with Sub-Agent C.

        Orchestrator commits: feat: add responsive B&W Wallpaper Studio, API/OEM-aware Icon UI, and device-agnostic verification.

    Phase 3 (Autonomous Adversarial Review & Self-Healing — Sub-Agent D → E → C):

        Execute Section 7 loop until a fresh Sub-Agent D returns VERDICT: PASS with 0 defects and Sub-Agent C confirms all Gate 2 + Gate 4 checks pass.

    Phase 4 (Tag & Final Audit Report — Orchestrator):

        Tag git tag v1.2.0.

        Print a concise final sign-off report containing:

            Supported Android version range verified (minSdk 31 / Android 12 through targetSdk Android 16/17)

            v1.1.0 vs v1.2.0 release APK byte comparison (must be < 200,000 bytes)

            Total JVM unit tests passed (broken down by suite + regression tests added)

            lintRelease error / warning counts (must be 0 / 0)

            releaseRuntimeClasspath diff (confirming zero new runtime dependencies)

            Emulator end-to-end verification summary

            Number of autonomous review rounds + bulleted summary of every defect caught and fixed
