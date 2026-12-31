# Master One-Shot Upgrade Prompt: MonoUI v2.0.0
## Frameless 3-Tier Transparent Icon Pipeline (External Icon Pack Support incl. Icon Pack Studio Exports) + Lightweight Smart Launcher 6 Pro Replica (Android 12–17 / API 31–37)

---

## 1. Fixed Goal & Non-Negotiable Constraints

Upgrade **MonoUI v1.3.0** (`com.monoui.app`, `versionCode = 4`) to **MonoUI v2.0.0** (`versionCode = 5`, `versionName = "2.0.0"`), replacing v1.3.0's boxed grayscale icons and minimal single-screen home with:

1. **3-Tier Frameless Transparent Icon Pipeline (Zero Bundled Icon Packs):**
   * **Tier 1 — External Icon Pack Loader:** Dynamically discovers installed launcher icon packs (including **Icon Pack Studio** exported APKs like `Everywhere Transparently`, plus Arcticons, Lawnicons, Whicons, and standard Play Store packs) via `<queries>` theme intents, safely parses `appfilter.xml` (`res/xml/`, `res/raw/`, or `assets/`), applies `scale`/`iconback`/`iconmask`/`iconupon` fallback rules and dynamic calendar day icons, and renders crisp transparent glyphs via `createPackageContext(pkg, 0)` (NEVER `CONTEXT_INCLUDE_CODE`).
   * **Tier 2 — Native Monochrome Layer Extraction (API 33+):** For apps without a Tier 1 override, inspects `AdaptiveIconDrawable` and extracts `getMonochrome()` **only** (completely discarding `getBackground()`), auto-crops transparent margins to optical bounds, and tints the glyph pure `#FFFFFF` (or `#000000` on light wallpaper seeds) with `PorterDuff.Mode.SRC_IN`.
   * **Tier 3 — Smart Foreground Knockout Fallback (All APIs 31–37):** Extracts `AdaptiveIconDrawable.getForeground()` (still discarding `getBackground()`), or for legacy non-adaptive icons samples dominant corner pixels to knock out solid rounded/square background plates into transparency, converts luminance into a crisp alpha-masked white glyph, and optionally offers a user-selectable `LEGACY_BOXED` mode for dense artwork icons (e.g., games).
2. **Smart Launcher 6 Pro Replica (Lightweight, Offline, Zero-Permission-Bloat):**
   * **Modular Horizontal Snap Pages** (custom pure-Java `SnapPageLayout extends ViewGroup`, zero `ViewPager2`/AndroidX): **Widget Page** (optional, swipe right), **Home Page** (default landing), and **Auto-Categorized App Page** (swipe left or up).
   * **Home Page (Default Layout: `LEFT_RAIL`):** Thin large `TextClock`, date line, built-in `AlarmManager.getNextAlarmClock()` readout (updated via `ACTION_NEXT_ALARM_CLOCK_CHANGED`, zero polling), optional top **Weather Widget Slot** (`AppWidgetHost` — zero `INTERNET`), vertical left icon rail + bottom thumb-zone grid, plus selectable presets (`CLASSIC_GRID`, `BOTTOM_CLUSTER`, `FLOWER_ARCH`).
   * **Auto-Categorized App Page:** Automatically sorts apps into Smart Launcher's 6 core categories (`Communication`, `Internet`, `Games`, `Media`, `Utilities`, `Settings`) plus user-created `Custom` categories and PIN-locked `Hidden` apps, with bottom/side category tabs, offline keyword/category heuristics, and drag/dialog reassign overrides.
   * **Real Widgets, Widget Stacks & Double-Tap Popup Widgets:** Full `AppWidgetHost` + `AppWidgetManager` support (bind flow, configure flow, top header widget slot, dedicated Widget Page, swipeable Widget Stacks, and double-tap Popup Widget dialog on Home icons).
   * **Double-Tap Secondary Actions, Custom Folders & PIN-Locked Hidden Apps:** Per-slot secondary app or popup widget on double-tap; clean AMOLED popup folders; Hidden Apps protected by salted SHA-256 PIN (`MessageDigest` + `SecureRandom` + exponential lockout backoff — zero plaintext PIN storage).
   * **Smart Search + Built-In Offline Calculator:** Instant ranked app search + safe recursive-descent arithmetic evaluator (`+`, `-`, `*`, `/`, `%`, parentheses, decimals, unary minus, copy-to-clipboard).
   * **Gestures, Wallpaper Blur & Ultra Immersive Mode:** `GestureDetector` + `ScaleGestureDetector` (swipe up/down/left/right, double-tap empty area, pinch); API 31+ `RenderEffect.createBlurEffect()` wallpaper backdrop blur; `WindowInsetsController` Ultra Immersive toggle; AMOLED `#000000` black surfaces.
3. **Preserve 100% of v1.3.0 Strengths:** B&W Wallpaper Studio (photo `ColorMatrix` filters + 4 procedural AMOLED styles + Home/Lock/Both), `MonoLiveWallpaperService` (`onComputeColors()` + static canvas rendering), `ShortcutPinHelper`, `SystemSettingsNavigator` (`ROLE_HOME`, Color Correction, Wallpaper & Style, App Info), `OemProfile`, and `ApiCapabilities` across **Android 12–17 (API 31–37)** phones, foldables, and tablets (`600dp` max centered column where appropriate).

### Non-Negotiable Hard Constraints
* **Tech Stack:** Pure **Java 17** + **Pure Android Framework SDK** + **Programmatic Code UI**.
  * `app/src/main/res/layout/` is **STRICTLY FORBIDDEN**.
  * XML is strictly limited to `AndroidManifest.xml`, `res/values/themes.xml`, vector drawables in `res/drawable/`, `res/mipmap-anydpi/ic_launcher.xml`, and `res/xml/mono_live_wallpaper.xml`.
* **Zero Runtime Dependencies:** `app/build.gradle.kts` MUST have **zero** `implementation`, `api`, or `compileOnly` dependencies. Only `testImplementation("junit:junit:4.13.2")` and `testImplementation("org.json:json:20240303")` are permitted. Keep `aidl` disabled.
* **Play Store–Safe & BHIM/UPI-Safe Single Permission:**
  * Merged permissions (`aapt2 dump permissions` on APK and AAB) MUST list **ONLY** `android.permission.SET_WALLPAPER`.
  * **FORBIDDEN** everywhere (source, manifest, merged APK/AAB): `INTERNET`, `WRITE_SECURE_SETTINGS`, `QUERY_ALL_PACKAGES`, `BIND_ACCESSIBILITY_SERVICE`, `BIND_NOTIFICATION_LISTENER_SERVICE`, `READ_MEDIA_IMAGES`, `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE`, `REQUEST_DELETE_PACKAGES`, `RECEIVE_BOOT_COMPLETED`, `SCHEDULE_EXACT_ALARM`, `ACCESS_COARSE_LOCATION` / `ACCESS_FINE_LOCATION`, `FOREGROUND_SERVICE*`, and any `shizuku` or `CONTEXT_INCLUDE_CODE` usage.
  * Keep `android:allowBackup="false"` and `android:enableOnBackInvokedCallback="true"`.
* **Zero Bundled Icon Packs & Tight Binary Budget:**
  * NEVER copy or bundle icons from Icon Pack Studio, `Everywhere Transparently`, Arcticons, or Lawnicons (personal-use/GPL/size constraints).
  * Signed release APK (`assembleRelease`): strictly **under 320,000 bytes (320 KB)** (target: `~180–260 KB`). Zero bundled PNG/JPG/WebP assets, zero `kotlin/` metadata.
  * Signed release AAB (`bundleRelease`): builds cleanly with identical permission/hygiene compliance.
* **SDK & Release Signing:**
  * `minSdk = 31`, `compileSdk = 36`, `targetSdk = 36` (meets Google Play's August 31, 2026 Android 16 target requirement), `versionCode = 5`, `versionName = "2.0.0"`.
  * Preserve v1.3.0's external release-signing Gradle wiring (`MONOUI_KEYSTORE_PROPS` / `-PrequireReleaseSigning=true`) unchanged.

---

## 2. Orchestrator + Sub-Agent Execution Architecture

You are the **Lead Orchestrator**. Inspect the live v1.3.0 repository first (`git status`, `app/build.gradle.kts`, `AndroidManifest.xml`, `app/proguard-rules.pro`, `core/`, `ui/`, `MonoHomeActivity.java`, `MainActivity.java`, `MonoLiveWallpaperService.java`, `.agents/skills/`, `scripts/`), then execute with specialized **Sub-Agents** on strictly disjoint file paths. **Only the Orchestrator runs `git` commands.**

| Role | Exclusive File Ownership | Responsibility |
| :--- | :--- | :--- |
| **Orchestrator (You)** | `PROMPT_V2.0.md`, `app/build.gradle.kts`, `app/proguard-rules.pro`, `app/src/main/AndroidManifest.xml`, `app/src/main/res/**`, `AGENTS.md`, `README.md`, `scripts/verify_device.sh`, all `git` operations | Audits v1.3.0 baseline, commits prompt immediately, updates Gradle/Manifest/R8/docs, coordinates sub-agents, runs commits & `v2.0.0` tag. |
| **Sub-Agent A: Pure Logic & TDD Worker** | `app/src/main/java/com/monoui/app/core/AppFilterParser.java`, `IconKnockoutMath.java`, `AppCategorizer.java`, `CalcEvaluator.java`, `PinCrypto.java`, `HomeLayoutMath.java`, `LauncherConfigModels.java`, `IconRenderMath.java`, `AppCatalogFilter.java`, `WallpaperMath.java`, and ALL corresponding JVM tests under `app/src/test/java/com/monoui/app/core/` | Strict TDD (tests red first → production green): zero `android.*` imports inside pure logic classes; adversarial edge, security, XXE, and math tests. |
| **Sub-Agent B: Android Engines Worker** *(Starts after A locks signatures, parallel with F)* | `app/src/main/java/com/monoui/app/core/ExternalIconPackLoader.java`, `IconGrayscaleRenderer.java`, `WidgetHostController.java`, `LauncherConfigStore.java`, `MonoPreferences.java`, `AppCatalog.java`, `WallpaperBlurHelper.java`, `WallpaperEngine.java`, `ShortcutPinHelper.java`, `SystemSettingsNavigator.java` | Implements 3-tier transparent icon rendering, safe cross-package `appfilter.xml` loader, `AppWidgetHost` lifecycle, `RenderEffect` blur, JSON-backed config store, `LauncherApps.Callback` updates. |
| **Sub-Agent C: Home & Studio UI Worker** | `app/src/main/java/com/monoui/app/MonoHomeActivity.java`, `MainActivity.java`, `wallpaper/MonoLiveWallpaperService.java`, `ui/SnapPageLayout.java`, `ui/HomePageView.java`, `ui/CategoryAppPageView.java`, `ui/WidgetPageView.java`, `ui/SearchCalcOverlayView.java`, `ui/FolderPopupDialog.java`, `ui/PinLockDialog.java`, `ui/SlotEditorDialog.java`, `ui/IconPackSectionView.java`, `ui/HomeLayoutSectionView.java`, `ui/PreviewCard.java`, `ui/WallpaperSectionView.java`, `ui/LauncherAndToolsSectionView.java`, `ui/UiFactory.java` | Builds Smart Launcher 6 Pro replica UX, `LEFT_RAIL` default home, snap pager, widget stacks, popup widgets, folders, PIN dialog, live blur, Ultra Immersive, Icon Pack Studio picker card, and state preservation across rotation/recreation. |
| **Sub-Agent D: Build, Security & Emulator Verifier** | Read-only + Shell / Emulator execution | Runs JVM tests, `lintRelease`, dependency purity check, `assembleRelease`, `bundleRelease`, `aapt2 dump permissions`, `zipalign`, `apksigner`, `audit_play_safety.sh` pos+neg fixtures, `validate_skills.py`, `verify_device.sh`, and full API 36 emulator E2E (including synthetic external icon pack APK!) + cleanup. |
| **Sub-Agent E: Fresh Adversarial Reviewer** | Read-only (**Fresh Context Window**) | Spawned with **zero prior authoring history**. Round 1 audits full v2.0 diff + lint + APK listing + permissions; Rounds 2+ audit strictly modified files + direct callers + prior defects so reviews stay fast (< 10 min). |
| **Sub-Agent F: Skills, Guardrails & Fixer Worker** | `.agents/skills/**`, `scripts/validate_skills.py` (during Phase 2); defect-named files only (during Phase 4 fix rounds) | Updates skills/guardrails (`audit_play_safety.sh` checks `CONTEXT_INCLUDE_CODE`, `BIND_NOTIFICATION_LISTENER_SERVICE`, `SCHEDULE_EXACT_ALARM`, location perms, XXE patterns, `< 320 KB` budget), and fixes review defects with failing-first regression tests. |

**Graceful Fallback:** If sub-agents are unavailable in the host tool, run each role sequentially while preserving the exact same file boundaries, TDD order, negative fixtures, and hostile fresh-pass review criteria.

---

## 3. Mandatory Git Discipline (Orchestrator Only)
1. **Commit This Prompt Immediately:** Save this entire prompt verbatim to `PROMPT_V2.0.md` in the repository root and commit it right away (`git add PROMPT_V2.0.md && git commit -m "docs: add v2.0.0 3-tier transparent icons and Smart Launcher replica prompt"`).
2. **Atomic Phase Commits:** Commit each phase ONLY after **Sub-Agent D** confirms all gates for that phase pass.
3. **Separate Fix Commits:** Commit each autonomous review-fix round separately (`fix: resolve v2.0.0 review round N defects`).
4. **Release Tag Safety:** Check `git ls-remote --tags origin` before tagging; tag local `v2.0.0` only after final `VERDICT: PASS` (never force-push a published tag).

---

## 4. Exact Repository Delta (New & Updated Files)

```text
MonoUI/
├── PROMPT_V2.0.md                                              [NEW — committed in Phase 0]
├── AGENTS.md                                                   [UPDATE: v2.0.0 architecture & budgets]
├── README.md                                                   [UPDATE: IPS export guide, 3-tier icons, SL6 replica]
├── scripts/
│   ├── validate_skills.py                                      [UPDATE: v2.0.0 budgets & rules]
│   └── verify_device.sh                                        [UPDATE: v2.0.0 pages, icons, calc, PIN, widgets]
├── .agents/skills/
│   ├── monoui-zero-bloat-java/                                 [UPDATE: <320 KB, 0 deps, AppWidgetHost, SnapPageLayout]
│   ├── play-store-zero-priv-security/                          [UPDATE: CONTEXT_INCLUDE_CODE, NLS, XXE, PIN crypto checks]
│   ├── android-monet-oem-compat/                               [UPDATE: RenderEffect, getMonochrome, AlarmClock, icon packs]
│   ├── android-bitmap-wallpaper/                               [UPDATE: 3-tier knockout, optical crop, icon pack scaling]
│   └── adversarial-android-review/                             [UPDATE: v2.0.0 7-dimension rubric]
└── app/
    ├── build.gradle.kts                                        [UPDATE: versionCode=5, versionName="2.0.0", 0 runtime deps]
    ├── proguard-rules.pro                                      [UPDATE: keep new Activities/callbacks safely]
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml                             [UPDATE: icon-pack theme <queries> intents]
        │   └── java/com/monoui/app/
        │       ├── MainActivity.java                           [UPDATE: Icon Pack Picker + Layout + Studio]
        │       ├── MonoHomeActivity.java                       [UPDATE: Modular Snap Pager + Widgets + Gestures]
        │       ├── wallpaper/MonoLiveWallpaperService.java     [KEEP/UPDATE: static canvas + seed sync]
        │       ├── core/
        │       │   ├── ApiCapabilities.java                    [UPDATE: getMonochrome / blur / widget hints]
        │       │   ├── OemProfile.java                         [UPDATE: keep zero-Shizuku OEM guidance]
        │       │   ├── ColorMath.java                          [KEEP]
        │       │   ├── WallpaperMath.java                      [KEEP/UPDATE: blur radius clamp]
        │       │   ├── AppCatalogFilter.java                   [KEEP/UPDATE: category-filtered search]
        │       │   ├── IconRenderMath.java                     [UPDATE: IconPackMode, shapes, optical crop]
        │       │   ├── AppFilterParser.java                    [NEW: pure Java, XXE-hardened SAX/tag parser]
        │       │   ├── IconKnockoutMath.java                   [NEW: pure Java corner knockout + alpha glyph + crop]
        │       │   ├── AppCategorizer.java                     [NEW: pure Java 6 SL6 categories + overrides]
        │       │   ├── CalcEvaluator.java                      [NEW: pure Java safe arithmetic evaluator]
        │       │   ├── PinCrypto.java                          [NEW: pure Java salted SHA-256 + backoff]
        │       │   ├── HomeLayoutMath.java                      [NEW: pure Java LEFT_RAIL & presets geometry]
        │       │   ├── LauncherConfigModels.java               [NEW: pure Java Slot/Folder/WidgetStack/JSON models]
        │       │   ├── LauncherConfigStore.java                [NEW: JSON-in-SharedPreferences atomic store]
        │       │   ├── MonoPreferences.java                    [UPDATE: icon pack pkg, layout, blur, immersive, gestures]
        │       │   ├── ExternalIconPackLoader.java             [NEW: theme discovery + appfilter + dynamic calendar]
        │       │   ├── IconGrayscaleRenderer.java              [UPDATE: 3-tier transparent pipeline + LruCache]
        │       │   ├── WidgetHostController.java               [NEW: AppWidgetHost bind/config/stack/popup]
        │       │   ├── WallpaperBlurHelper.java                [NEW: API 31+ RenderEffect backdrop blur]
        │       │   ├── AppCatalog.java                         [UPDATE: expose ApplicationInfo.category int]
        │       │   ├── WallpaperEngine.java                    [KEEP]
        │       │   ├── ShortcutPinHelper.java                  [UPDATE: use 3-tier frameless icon renderer]
        │       │   └── SystemSettingsNavigator.java            [UPDATE: open IPS/Play safely via implicit intents]
        │       └── ui/
        │           ├── UiFactory.java                          [UPDATE: additive helpers, pill/blur/tab styles]
        │           ├── SnapPageLayout.java                     [NEW: lightweight horizontal snap ViewGroup]
        │           ├── HomePageView.java                       [NEW: clock/alarm/weather + LEFT_RAIL/presets]
        │           ├── CategoryAppPageView.java                [NEW: 6 SL6 categories + custom + hidden tabs]
        │           ├── WidgetPageView.java                     [NEW: AppWidgetHost cards + swipeable Widget Stacks]
        │           ├── SearchCalcOverlayView.java              [NEW: instant search + live calculator bar]
        │           ├── FolderPopupDialog.java                  [NEW: frameless AMOLED folder grid]
        │           ├── PinLockDialog.java                      [NEW: set/verify/change/reset Hidden Apps PIN]
        │           ├── SlotEditorDialog.java                   [NEW: app/double-tap/popup-widget/folder editor]
        │           ├── IconPackSectionView.java                [NEW: discovered packs, IPS export guide, 3-tier live preview]
        │           ├── HomeLayoutSectionView.java              [NEW: layout presets, pages, blur, scrim, immersive, gestures]
        │           ├── PreviewCard.java                        [UPDATE: live LEFT_RAIL + 3-tier frameless preview]
        │           ├── WallpaperSectionView.java               [KEEP/UPDATE: compact non-clipping chip labels]
        │           └── LauncherAndToolsSectionView.java        [KEEP/UPDATE: ROLE_HOME, Color Correction, Style shortcut]
        └── test/java/com/monoui/app/core/
            ├── ColorMathTest.java                              [KEEP — 18 tests]
            ├── ApiCapabilitiesTest.java                        [UPDATE]
            ├── OemProfileTest.java                             [UPDATE]
            ├── WallpaperMathTest.java                          [UPDATE]
            ├── AppCatalogFilterTest.java                       [UPDATE]
            ├── IconRenderMathTest.java                         [UPDATE]
            ├── AppFilterParserTest.java                        [NEW]
            ├── IconKnockoutMathTest.java                       [NEW]
            ├── AppCategorizerTest.java                         [NEW]
            ├── CalcEvaluatorTest.java                          [NEW]
            ├── PinCryptoTest.java                              [NEW]
            └── HomeLayoutMathTest.java                         [NEW]
```

5. Extremely Detailed Implementation Specifications
A. Manifest, Gradle & ProGuard (Orchestrator)

    app/build.gradle.kts: versionCode = 5, versionName = "2.0.0", minSdk = 31, compileSdk = 36, targetSdk = 36, Java 17, aidl = false, isMinifyEnabled = true, isShrinkResources = true, lint { abortOnError = true; checkReleaseBuilds = true }, zero runtime/compileOnly deps, preserve existing external release-signing block unchanged.

    app/src/main/AndroidManifest.xml:

        Sole <uses-permission>: android.permission.SET_WALLPAPER.

        Inside <queries>, retain existing MAIN/LAUNCHER, MAIN/HOME, SET_WALLPAPER, PICK_IMAGES, and OEM wallpaper <package> queries, AND add standard icon-pack discovery intents (zero QUERY_ALL_PACKAGES!):
        XML

        <intent><action android:name="org.adw.launcher.THEMES" /></intent>
        <intent><action android:name="org.adw.launcher.icons.ACTION_PICK_ICON" /></intent>
        <intent><action android:name="com.novalauncher.THEME" /></intent>
        <intent><action android:name="com.teslacoilsw.launcher.THEME" /></intent>
        <intent><action android:name="com.anddoes.launcher.THEME" /></intent>
        <intent><action android:name="com.gau.go.launcherex.theme" /></intent>
        <intent><action android:name="net.oneplus.launcher.icons.ICONPACK" /></intent>

        (Also add <package android:name="ginlemon.iconpackstudio" /> ONLY if code explicitly checks whether Icon Pack Studio is installed to adjust the setup button label between "Open Icon Pack Studio" vs "How to export".)

        Keep android:allowBackup="false", android:enableOnBackInvokedCallback="true", MonoHomeActivity (HOME + DEFAULT, singleTask, clearTaskOnLaunch, stateNotNeeded, excludeFromRecents), MainActivity (LAUNCHER, singleTop), and MonoLiveWallpaperService (BIND_WALLPAPER).

    app/proguard-rules.pro: Keep MainActivity, MonoHomeActivity, and wallpaper.MonoLiveWallpaperService lifecycle methods (including onActivityResult, onStart, onStop, onTrimMemory, onSaveInstanceState, onRestoreInstanceState, onNewIntent, onDestroy, onConfigurationChanged, onCreateEngine).

B. Pure-JVM Logic Layer — Zero android.* Imports (Sub-Agent A)

    core/AppFilterParser.java:

        Hardened XML Parsing (XXE & Bomb Protection): Implement using JDK/Android built-in javax.xml.parsers.SAXParserFactory with FEATURE_SECURE_PROCESSING = true, http://apache.org/xml/features/disallow-doctype-decl = true, http://xml.org/sax/features/external-general-entities = false, and http://xml.org/sax/features/external-parameter-entities = false (catching unsupported feature exceptions cleanly and falling back to rejecting <!DOCTYPE/<!ENTITY in a bounded pre-scan!). Enforce strict resource limits: max input stream 2 MB, max <item> entries 30,000, max drawable name length 128.

        Strict Drawable & Component Validation: Only accept drawable resource names matching ^[a-zA-Z_][a-zA-Z0-9_]*$ (reject path traversal/spaces/uppercase quirks handled safely via lowercase normalization where appropriate). Parse component strings formatted as ComponentInfo{pkg/cls} (also normalizing pkg/.Cls shorthand to pkg/pkg.Cls!), ignoring malformed entries without throwing.

        Output Model (AppFilterData):

            Map<String, String> componentToDrawable (pkg/cls → drawable name)

            Map<String, String> packageFallbackDrawable (pkg → first drawable name seen, useful when an app changes its launcher activity alias!)

            Map<String, String> calendarPrefixes (<calendar component="ComponentInfo{...}" prefix="calendar_"/> → dynamic day lookup prefix + dayOfMonth)

            List<String> iconBacks (img, img1, img2...), String iconMask, String iconUpon, float scaleFactor (clamped [0.4f, 1.3f], default 1.0f).

        Lookup helper: resolveDrawable(String componentKey, String packageName, int dayOfMonth) (checks dynamic calendar → exact component → package fallback).

        Android XML compatibility helper: Add a tiny factory/adapter method accepting an InputStream (for raw/assets) OR a list of parsed element attributes fed by XmlPullParser in ExternalIconPackLoader (for compiled binary res/xml/appfilter.xml!), so one single pure-Java builder (AppFilterBuilder) handles BOTH binary res/xml and plain-text raw/assets with identical validation, normalization, and caps!

    core/IconKnockoutMath.java:

        All methods operate on int[] pixels, int width, int height (pure ARGB_8888 arrays, zero Bitmap imports):

        sampleCornerPlateColor(int[] pixels, int w, int h): Samples a small corner band (e.g., 4 corners + edge midpoints of Math.max(1, Math.min(w, h) / 14)), finds the dominant opaque color cluster (alpha >= 180), and returns int[]{r, g, b, confidencePercent} (returns confidencePercent = 0 if corners are already transparent — meaning do not knock out an already frameless icon!).

        knockoutBackgroundToAlpha(int[] pixels, int w, int h, int bgR, int bgG, int bgB, int threshold, int featherRange):

            Uses edge-connected flood fill (iterative queue/stack — NEVER recursive DFS, prevents StackOverflowError!) starting from perimeter pixels whose RGB Euclidean distance to (bgR, bgG, bgB) is <= threshold + featherRange, OR removes matching plate pixels while protecting interior enclosed logo details (so a white logo inside a black app icon isn't accidentally erased if the outer plate is dark, and a black ring's white interior stays clean!).

            Smooth alpha feathering between threshold (alpha 0) and threshold + featherRange (keeps original alpha).

        convertToMonochromeGlyph(int[] pixels, int w, int h, int glyphRgb, boolean highContrast):

            For every pixel with alpha > 0: computes Rec.601 luminance (0.299*r + 0.587*g + 0.114*b).

            Preserves crisp edge antialiasing: outputs RGB = glyphRgb (#FFFFFF or #000000), preserving smooth alpha derived from source alpha (and boosting luminance contrast for multi-tone logos so dark details on transparent icons don't disappear — if an icon is predominantly opaque dark silhouette with alpha=255, preserves full alpha with white fill; if high-contrast noir mode, applies S-curve contrast threshold).

        computeOpaqueBoundingBox(int[] pixels, int w, int h, int alphaMin): Returns [left, top, right, bottom] of visible content (alpha >= alphaMin) so every frameless glyph can be optically normalized to uniform height/width (prevents one app icon looking tiny next to another!). Returns full bounds if empty.

        computeOpticalDrawScale(int contentW, int contentH, int targetBoxPx, float userScale): Computes uniform aspect-preserving scale clamped [0.5f, 3.0f] so visible glyph fills ~76%–84% of the icon slot (adjustable by user iconScale).

    core/AppCategorizer.java:

        Enum AppCategory: COMMUNICATION("Communication"), INTERNET("Internet"), GAMES("Games"), MEDIA("Media"), UTILITIES("Utilities"), SETTINGS("Settings"), CUSTOM("Custom").

        Pure integer mapping matching Android ApplicationInfo constants (passed as int, zero Android imports):

            CATEGORY_GAME = 0 → GAMES

            CATEGORY_AUDIO = 1, CATEGORY_VIDEO = 2, CATEGORY_IMAGE = 3 → MEDIA

            CATEGORY_SOCIAL = 4 → COMMUNICATION

            CATEGORY_NEWS = 5, CATEGORY_MAPS = 6 → INTERNET

            CATEGORY_PRODUCTIVITY = 7 → UTILITIES

        Compact offline keyword/package rules (lowercased package + label checks for reliable classification when apps leave category = UNDEFINED (-1)):

            COMMUNICATION: dialer, phone, call, contact, sms, mms, message, whatsapp, telegram, signal, discord, slack, mail, gmail, chat, meet, zoom.

            INTERNET: browser, chrome, firefox, brave, opera, edge, maps, youtube, reddit, twitter, x, instagram, search, news, duckduckgo.

            GAMES: game, minecraft, bgmi, pubg, cod, chess, roblox, militia, clash, arcade, puzzle.

            MEDIA: camera, gallery, photo, music, spotify, vlc, video, podcast, audio, recorder, netflix, prime, hotstar, tv.

            SETTINGS: settings, preference, config, security, device, battery, wellbeing, systemui, personalize, theme.

            Fallback → UTILITIES (files, calculator, clock, calendar, notes, bank, pay, bhim, upi, shopping, ride, food).

        User override map (Map<String, String> componentToCategoryId) ALWAYS wins over auto-classification; supports user-created custom category IDs/names (custom_<slug>).

        Excludes hiddenKeys from visible category tabs and surfaces them exclusively inside the PIN-locked Hidden tab!

    core/CalcEvaluator.java:

        Safe pure-Java recursive-descent parser (ZERO ScriptEngine, ZERO reflection):

        Supports digits, ., +, -, *, ×, /, ÷, % (modulo or percentage-of-number documented consistently: postfix % = / 100.0, e.g., 50% → 0.5, 200*15% → 30), parentheses (...), unary +/-, arbitrary whitespace.

        Limits: reject expressions > 64 chars or nesting depth > 16 (prevents DoS/StackOverflow).

        Returns CalcResult(boolean isExpression, boolean valid, String formattedValue, String error):

            Plain words like "chrome" or "12" (single literal with no operator/parens/%) return isExpression = false so normal app search never shows a noisy calculator card!

            Division by zero / NaN / Infinity returns valid = false, error = "Undefined".

            Strips trailing .0 / -0 cleanly (90.0 → "90", 0.1+0.2 rounded cleanly to max 10 decimal places without 0.30000000000000004).

    core/PinCrypto.java:

        Strict PIN format: 4..8 ASCII digits (^[0-9]{4,8}$). Reject empty/alpha/short/long inputs.

        Salt: 16 random bytes generated via java.security.SecureRandom.

        Hash: iterated salted SHA-256 (10,000 rounds via java.security.MessageDigest.getInstance("SHA-256"), fast < 10 ms on phone CPU yet brute-force-hardened) stored as <iterations>:<saltHex>:<hashHex>.

        Verification: constant-time MessageDigest.isEqual(expectedHash, computedHash).

        Rate limiting (pure state machine): allows 5 consecutive failures; subsequent attempts enforce exponential cooldown (30s, 60s, 120s, capped at 300s); successful verify resets counter to 0. Never logs, stores, or returns plaintext PIN digits.

    core/HomeLayoutMath.java:

        Enum HomeLayoutPreset: LEFT_RAIL("Left Rail") (default — matches target screenshot!), CLASSIC_GRID("Classic Grid"), BOTTOM_CLUSTER("Bottom Reach"), FLOWER_ARCH("Arch Dock").

        Enum PageId: WIDGETS, HOME, APPS.

        Computes deterministic normalized slot bounds (SlotRect in [0..1]), column/row spacing, and responsive width/height clamping for LEFT_RAIL (left vertical rail of up to 7 compact icon slots + bottom thumb grid of 2 rows × 5 columns + upper-center clock/alarm/weather header), CLASSIC_GRID (4×2 / 5×2 bottom grid), BOTTOM_CLUSTER (single-hand lower-third cluster), and FLOWER_ARCH (curved bottom arc inspired by SL6's classic flower layout).

        Safe nextStackIndex(int current, int size, int delta) wrapping [0, size - 1] with size <= 0 guard.

        clampBlurRadius(int percent) → [0f, 32f] px.

    core/LauncherConfigModels.java:

        Pure-Java immutable/serializable models (org.json):

            HomeSlot: slotId, type (APP / FOLDER / EMPTY), primaryComponent, doubleTapComponent, doubleTapWidgetId (-1 if none), folderId.

            FolderData: folderId, name, List<String> componentKeys.

            WidgetStackData: stackId, List<Integer> appWidgetIds, int activeIndex, int heightDp.

            CustomCategoryData: id, name.

            Schema-versioned JSON (schemaVersion = 1) with fault-tolerant parsing (corrupt JSON degrades gracefully to defaults instead of crashing launcher!).

    Updates to IconRenderMath.java, ApiCapabilities.java, OemProfile.java, WallpaperMath.java, AppCatalogFilter.java:

        IconRenderMath.IconVisualStyle: FRAMELESS_AUTO("Frameless B&W") (default), EXTERNAL_PACK("Icon Pack"), NOIR_GLYPH("Noir Glyph"), LEGACY_BOXED("Soft Plate"), TEXT_ONLY("Text Only").

        IconRenderMath.IconShape: FRAMELESS, CIRCLE, SQUIRCLE, ROUNDED.

        ApiCapabilities: add supportsNativeMonochromeLayer(sdkInt) (sdkInt >= 33), supportsRenderEffectBlur(sdkInt) (sdkInt >= 31), supportsAppCategory(sdkInt) (sdkInt >= 26, always true on 31–37).

C. Android Engines (Sub-Agent B)

    core/ExternalIconPackLoader.java:

        Discovers packs across ALL <queries> theme intent actions via PackageManager.queryIntentActivities, deduplicating by package name, reading display label & version, and skipping context.getPackageName().

        Loads appfilter.xml from packContext = context.createPackageContext(pkg, 0) (NEVER CONTEXT_INCLUDE_CODE!):

            Try res/xml/appfilter.xml via res.getIdentifier("appfilter", "xml", pkg) + XmlPullParser feeding AppFilterParser.AppFilterBuilder.

            Fallback: res/raw/appfilter.xml via openRawResource → AppFilterParser.parseXmlStream.

            Fallback: assets/appfilter.xml via getAssets().open("appfilter.xml") → AppFilterParser.parseXmlStream.

        Loads target drawable by name via getIdentifier(name, "drawable", pkg) + Resources.getDrawableForDensity(...) (or getDrawable), wrapping all cross-package calls in try/catch (PackageManager.NameNotFoundException | Resources.NotFoundException | SecurityException | OutOfMemoryError).

        Supports fallback composition when an app isn't listed in appfilter.xml and the pack defines iconback/iconmask/iconupon/scale (deterministically seeded by componentKey.hashCode() so icons never flicker on redraw!).

        Invalidates cached pack data automatically when a pack APK is updated or uninstalled (via LauncherApps.Callback hook). If selected pack is uninstalled, falls back seamlessly to FRAMELESS_AUTO without losing user settings!

    core/IconGrayscaleRenderer.java (3-Tier Transparent Engine):

        Bounded LruCache<String, Bitmap> (computeCacheByteBudget(Runtime.getRuntime().maxMemory())), keyed by componentKey + "|" + style + "|" + packPkg + "|" + tintRgb + "|" + shape + "|" + iconPx + "|" + dayOfMonth.

        Bounded background ExecutorService (2 threads, shut down in onDestroy()); never renders on main thread.

        Tier Execution Order:

            If style == EXTERNAL_PACK (or a pack is active in FRAMELESS_AUTO when user enabled "Prefer selected icon pack"): ask ExternalIconPackLoader for drawable. If found → render cleanly onto iconPx × iconPx transparent canvas (optionally apply grayscale matrix ONLY if user enables "Force B&W on colored packs"; default off for pure monochrome packs like Everywhere Transparently so native crisp white pixels stay untouched!).

            Else if API 33+ and style != LEGACY_BOXED: inspect Drawable — if AdaptiveIconDrawable and getMonochrome() != null → render getMonochrome() ONLY (ignoring getBackground()!), measure opaque bounding box, scale optically into iconPx × iconPx, and tint pure glyphRgb (#FFFFFF or #000000) with PorterDuff.Mode.SRC_IN!

            Else if style != LEGACY_BOXED:

                If AdaptiveIconDrawable and getForeground() != null → render getForeground() ONLY (ignoring getBackground()!) onto software ARGB_8888, run IconKnockoutMath.sampleCornerPlateColor + knockoutBackgroundToAlpha (only if opaque corner plate detected!) + convertToMonochromeGlyph, auto-crop via computeOpaqueBoundingBox, draw optically centered!

                If legacy drawable → render full drawable at iconPx, run IconKnockoutMath.sampleCornerPlateColor → knockoutBackgroundToAlpha → convertToMonochromeGlyph → optical crop!

            If style == LEGACY_BOXED: soft monochrome plate + grayscale composite (preserves v1.3.0 look as an explicit opt-in option for games like Minecraft).

        Applies optional IconShape clip mask (FRAMELESS = unclipped transparent, CIRCLE, SQUIRCLE, ROUNDED).

        Clears ImageView bindings before evictAll() on onTrimMemory(RUNNING_CRITICAL) / onDestroy().

    core/WidgetHostController.java:

        Wraps AppWidgetHost(appContext, HOST_ID) (fixed positive constant HOST_ID = 0x4D4F4E4F) + AppWidgetManager.getInstance(appContext).

        startListening() in MonoHomeActivity.onStart() / stopListening() in onStop() (wrapped in try/catch (RuntimeException)).

        Full add-widget flow: allocateAppWidgetId() → launch AppWidgetManager.ACTION_APPWIDGET_PICK (or built-in lightweight picker listing AppWidgetManager.getInstalledProviders()) → check bindAppWidgetIdIfAllowed(id, provider) → if false, launch ACTION_APPWIDGET_BIND via startActivityForResult → if info.configure != null, call startAppWidgetConfigureActivityForResult(...) → persist appWidgetId ONLY on RESULT_OK (delete leaked ID via deleteAppWidgetId(id) on RESULT_CANCELED or failure!).

        Supports Header Weather Widget Slot (single appWidgetId), Widget Page Stacks (WidgetStackData), and Double-Tap Popup Widget (Dialog hosting createView(...) cleanly detached on dismiss!).

        Cleans up stale/orphaned IDs if provider package is uninstalled.

    core/WallpaperBlurHelper.java:

        On API 31+: applies targetView.setRenderEffect(radiusPx > 0.5f ? RenderEffect.createBlurEffect(radiusPx, radiusPx, Shader.TileMode.CLAMP) : null).

        Note: for real system live wallpaper behind transparent Theme.MonoUI.Home, also uses Window.setBackgroundBlurRadius(Math.round(radiusPx)) guarded by WindowManager.isCrossWindowBlurEnabled() (listening to addCrossWindowBlurEnabledListener in onStart() and removing in onStop() — zero crashes on devices/GPU drivers with cross-window blur disabled!).

    core/LauncherConfigStore.java & core/MonoPreferences.java:

        Persist all v2.0 settings (selected_icon_pack_pkg, force_mono_on_pack, icon_style, icon_shape, icon_scale_percent, home_layout_preset, show_widget_page, show_alarm_line, blur_percent, scrim_percent, ultra_immersive, swipe_down_action, double_tap_empty_action, pin_hash, pin_fail_count, pin_lockout_until_ms, category_overrides, custom_categories, hidden_keys, header_widget_id, widget_stacks, home_slots, folders) in MODE_PRIVATE SharedPreferences, using fault-tolerant schema-versioned JSON parsing.

        Cleanly migrate v1.3.0 favorite_keys into initial LEFT_RAIL home_slots on first v2.0 launch so existing users don't lose their dock!

D. Smart Launcher 6 Pro Replica UI (Sub-Agent C)

    ui/SnapPageLayout.java: Lightweight custom horizontal paging ViewGroup (supports 2 or 3 child pages depending on show_widget_page): smooth velocity-based fling snapping via Scroller + VelocityTracker, proper horizontal-vs-vertical touch interception (touchSlop) so vertical scrolling inside WidgetPageView and CategoryAppPageView works effortlessly without fighting page swipes!

    ui/HomePageView.java:

        Default LEFT_RAIL: top optional Weather Widget slot (tappable "+ Add weather widget" placeholder only in Edit Mode — clean & empty otherwise!), thin large TextClock, date (EEE, d MMM), subtle Alarm • <time> line (AlarmManager.getNextAlarmClock(), hidden if no alarm set — zero polling!), vertical left rail (up to 7 frameless transparent white icons), bottom thumb-zone grid (2×5 frameless transparent white icons), subtle search pill trigger at very bottom.

        Supports switching live to CLASSIC_GRID, BOTTOM_CLUSTER, and FLOWER_ARCH.

        Per-slot GestureDetector: single tap launches app/folder, double tap launches secondary app or popup widget (Dialog), long press opens SlotEditorDialog. Empty-space gestures: swipe up → App Page, swipe down → Search/Calculator overlay, double tap → configured action, pinch → Edit Mode / open Studio.

    ui/CategoryAppPageView.java:

        Top slim search trigger + category tabs (Communication, Internet, Games, Media, Utilities, Settings, user Custom categories, Hidden [PIN-gated!], and All) anchored cleanly in the thumb zone (bottom strip, matching SL6 one-handed ergonomics!) with horizontal scrolling.

        GridView (or ListView in TEXT_ONLY) with ViewHolder reuse rendering frameless transparent glyphs (no chunky white boxes!).

        Long-press dialog: Open, Add to Home, Move to Category, Create Custom Category, Hide / Unhide (requires PIN setup first if unset), Create B&W Shortcut, App Info.

    ui/WidgetPageView.java: Scrollable vertical container of AppWidgetHostView cards + Widget Stacks (compact stacked card with subtle dot indicator; horizontal swipe or tap chevron cycles stacked widgets!) + "+ Add Widget" / "+ Stack" button.

    ui/SearchCalcOverlayView.java: Slide/fade overlay with live EditText search, ranked app results (AppCatalogFilter), and inline live Calculator Card (CalcEvaluator — shows "= 90", tap copies result to clipboard with Toast). IME_ACTION_GO launches top match.

    ui/FolderPopupDialog.java, PinLockDialog.java, SlotEditorDialog.java: Pure AMOLED #0D0D0D rounded cards (1dp #2A2A2A border), >= 48dp targets, non-leaky lifecycle cleanup in onDestroy().

    ui/IconPackSectionView.java (in MainActivity Studio):

        Shows live 4-icon comparison preview (Everywhere Transparently / selected pack vs built-in Frameless B&W across real installed apps like Settings, Camera, Messages, Phone!).

        Lists every discovered installed icon pack with radio/pill selection + "Built-in Frameless B&W" default option.

        "Force B&W on Pack" toggle (off by default for monochrome packs), Icon Style Chips (Frameless B&W, Icon Pack, Noir Glyph, Soft Plate, Text Only), Icon Shape Chips (Frameless, Circle, Squircle, Rounded), and Icon Size Slider (32dp–64dp).

        Concise setup card for Icon Pack Studio (Everywhere Transparently): "Open Icon Pack Studio → Library → select Everywhere Transparently → menu → Export as APK → return here to pick the exported pack." (with "Open Icon Pack Studio" button if installed, or non-network tip).

    ui/HomeLayoutSectionView.java (in MainActivity Studio):

        Layout presets (Left Rail, Classic Grid, Bottom Reach, Arch Dock), toggle Widget Page, Alarm Line, Ultra Immersive (hides system bars with transient swipe reveal), Wallpaper Blur slider (0–32px), Home Scrim slider (0–85%), Gestures (Swipe Down, Double-Tap Empty), and Hidden Apps PIN (Set / Change / Clear).

    Short Non-Clipping Chip Labels: Shorten Soft Matte → Matte and Mono Noise → Noise (or ensure wrapping/fade) so compact 360dp screens show chips cleanly.

    MonoHomeActivity.java Predictive Back (API 33+ OnBackInvokedCallback, API 31–32 onBackPressed()): Closes dialogs → closes Search/Calc overlay → exits Edit Mode → returns from Widget/App page back to Home page → consumes silently on clean Home surface (never calls finish()!).

    MainActivity.java: Clean Studio Hub with IconPackSectionView, HomeLayoutSectionView, LauncherAndToolsSectionView, WallpaperSectionView, and upgraded PreviewCard showing the actual LEFT_RAIL layout with frameless transparent white icons over the B&W wallpaper!

6. Comprehensive Testing Strategy (HOW to Test & WHAT to Test)

Follow Strict TDD: write all 6 new pure-JVM test suites FIRST (confirm red), then implement production code until 100% green.
Gate 1: Adversarial Pure-JVM Unit Tests (./gradlew testDebugUnitTest)

ALL 12 suites MUST pass 100%, 0 skipped/failed/errored:

    Existing 6 suites (79 baseline tests): ColorMathTest, ApiCapabilitiesTest, OemProfileTest, WallpaperMathTest, AppCatalogFilterTest, IconRenderMathTest (extended for new enums/helpers).

    AppFilterParserTest.java (NEW):

        Valid appfilter.xml with <item component="ComponentInfo{com.foo/com.foo.Main}" drawable="foo_icon"/>, shorthand .Main normalization, <scale factor="0.85"/>, <iconback img1="back1" img2="back2"/>, <iconmask>, <iconupon>, <calendar component="..." prefix="cal_"/>.

        Dynamic calendar day lookup (day=15 → "cal_15"), exact component hit, package fallback hit, miss → null.

        Security / XXE / DoS: Rejects <!DOCTYPE foo [<!ENTITY xxe SYSTEM "file:///etc/passwd">]>, rejects path-traversal drawable names (../evil, a/b, a b), rejects oversized XML stream > 2 MB, truncates/rejects > 30,000 entries gracefully, ignores malformed <item> tags without throwing.

        Scale factor clamped [0.4f, 1.3f].

    IconKnockoutMathTest.java (NEW):

        Synthetic white rounded-square plate (255,255,255) with colored logo center → sampleCornerPlateColor detects white plate with high confidence; knockoutBackgroundToAlpha sets outer plate alpha to 0 while keeping inner logo opaque; convertToMonochromeGlyph turns logo pure #FFFFFF (R=G=B=255).

        Synthetic dark plate (18,18,18) with white glyph center → outer plate knocked out transparent, inner white glyph preserved opaque white (NO inversion wipeout!).

        Already-transparent icon → confidencePercent == 0, does NOT knock out glyph interior.

        Edge-connected flood fill handles 192×192 array with zero StackOverflowError.

        computeOpaqueBoundingBox & computeOpticalDrawScale normalize tiny centered glyph vs edge-to-edge glyph to consistent target fill ratio; handles empty transparent array safely.

    AppCategorizerTest.java (NEW):

        Maps all ApplicationInfo.category constants (0..7) cleanly; offline rules classify WhatsApp → COMMUNICATION, Chrome/YouTube → INTERNET, Minecraft → GAMES, Spotify/Photos → MEDIA, Settings → SETTINGS, BHIM/Calculator → UTILITIES.

        User override beats auto-category; custom category preserved; hidden keys excluded from visible categories and isolated in Hidden list.

    CalcEvaluatorTest.java (NEW):

        Non-expressions ("chrome", "whatsapp", "123", "", null) → isExpression == false.

        Arithmetic (2+3*4 → "14", (2+3)*4 → "20", 200*15% → "30", 50% → "0.5", -5+8 → "3", 0.1+0.2 → "0.3", 10/4 → "2.5", 100/2 → "50").

        Safety: 1/0 → Undefined (no crash), > 64 chars rejected, deeply nested ((((...)))) > 16 rejected cleanly (no StackOverflowError).

    PinCryptoTest.java (NEW):

        Valid 4–8 digit PINs accepted; non-digit/short/long/null rejected.

        Same PIN salted twice produces distinct stored hashes; wrong PIN fails; right PIN passes.

        Exponential backoff triggers after 5 failures (30s, 60s, 120s, cap 300s); successful PIN resets counter to 0.

        Stored format never contains plaintext PIN digits.

    HomeLayoutMathTest.java (NEW):

        All 4 presets (LEFT_RAIL, CLASSIC_GRID, BOTTOM_CLUSTER, FLOWER_ARCH) return valid non-overlapping slot coordinates strictly inside [0, 1] on both portrait phone and tablet/foldable dimensions.

        nextStackIndex wraps forward/backward cleanly and handles size <= 0.

        clampBlurRadius clamps [0, 32].

Gate 2: Play-Safety, Zero-Bloat, Binary & Bundle Audit (Sub-Agent D)

ALL checks MUST exit 0:

    ./gradlew clean :app:testDebugUnitTest :app:lintRelease :app:assembleRelease :app:bundleRelease (using release keystore if present) → 100% unit tests pass, lintRelease 0 errors / 0 warnings.

    ./gradlew :app:dependencies --configuration releaseRuntimeClasspath → No dependencies.

    aapt2 dump permissions app/build/outputs/apk/release/app-release.apk → ONLY android.permission.SET_WALLPAPER.

    aapt2 dump badging → versionCode='5', versionName='2.0.0', minSdkVersion:'31', targetSdkVersion:'36'.

    stat -c%s app/build/outputs/apk/release/app-release.apk → strictly < 320,000 bytes (320 KB); app-release.aab built and verified; zipalign -c -v 4 OK; apksigner verify valid.

    unzip -l confirms zero kotlin/, zero .kotlin_module, zero bundled PNG/JPG/WebP icons or wallpapers, zero res/layout/.

    .agents/skills/play-store-zero-priv-security/scripts/audit_play_safety.sh (live repo + --apk + --aab) → RESULT: PASS. Negative fixtures in /tmp/monoui-neg-* (cleaned up afterward) MUST fail nonzero on: INTERNET, QUERY_ALL_PACKAGES, WRITE_SECURE_SETTINGS, BIND_ACCESSIBILITY_SERVICE, BIND_NOTIFICATION_LISTENER_SERVICE, SCHEDULE_EXACT_ALARM, CONTEXT_INCLUDE_CODE, Runtime.getRuntime().exec(, shizuku, allowBackup="true", <!DOCTYPE unhardened XML parsing, empty source dir.

    python3 scripts/validate_skills.py, bash -n scripts/verify_device.sh, and ./scripts/verify_device.sh --self-test → ALL exit 0.

Gate 3: Live API 36 Emulator End-to-End Verification (Sub-Agent D)

Boot headless monoui_v2_api36 (-no-window -no-audio -no-boot-anim -gpu swiftshader_indirect, clean shutdown + AVD removal in trap):

    Run ./scripts/verify_device.sh → exit 0.

    Tier 1 External Icon Pack Proof (Real Synthetic Pack APK!):

        Compile a tiny throwaway external icon pack APK (com.example.mockpack) using aapt2 + apksigner in /tmp/monoui-mockpack/ containing org.adw.launcher.THEMES, res/xml/appfilter.xml mapping com.android.settings, and a pure white transparent drawable.

        Install it → verify MonoUI discovers com.example.mockpack in IconPackSectionView, selects it, and renders Settings with the pack's transparent white glyph on MonoHomeActivity!

        Uninstall com.example.mockpack → verify MonoUI gracefully falls back to FRAMELESS_AUTO with zero crash or lost slots!

    Tier 2 & Tier 3 Frameless Pixel Proof (NO Chunky White Boxes!):

        Switch to built-in FRAMELESS_AUTO → capture launcher screenshot of MonoHomeActivity over dark wallpaper → assert via Python pixel check on icon regions that corner pixels are transparent/dark (matching wallpaper, NOT solid white rounded-square boxes!) and foreground glyph pixels are crisp white!

        Switch to LEGACY_BOXED and back to FRAMELESS_AUTO → verify both render distinctly with zero crash.

    Smart Launcher 6 Replica Flows:

        Verify default LEFT_RAIL layout renders clock, date, left vertical rail, bottom 2×5 grid, and search pill.

        Switch across CLASSIC_GRID, BOTTOM_CLUSTER, and FLOWER_ARCH → zero overlaps/crashes.

        Swipe across Widget Page ↔ Home Page ↔ App Page cleanly without vertical-scroll fighting.

        Verify Auto-Categorized tabs (Communication, Internet, Games, Media, Utilities, Settings), move an app to a custom category, create & open a Folder, configure a double-tap secondary app.

        Calculator Proof: Open Search/Calc overlay, type (24+6)*3 → assert = 90 displays; test 1/0 → Undefined (no crash).

        Hidden Apps PIN Lock Proof: Set a 4-digit PIN, hide an app, assert it disappears from visible categories, verify wrong PIN fails (and triggers lockout notice after 5 tries), verify correct PIN reveals app.

        Widget Host Proof: Add a real system widget (e.g., Clock) to Widget Page and/or top header slot + create a 2-item Widget Stack + bind a double-tap Popup Widget → verify zero RemoteViews/bind crashes and clean ID deletion on remove.

        Wallpaper Blur & Ultra Immersive: Adjust blur slider (0 → 24px) and toggle Ultra Immersive → confirm zero crash and clean transient bar behavior.

    Predictive Back, Memory Trim, Rotation, Tablet (2560x1600 @ 320dpi), Compact (720x1600 @ 320dpi) & Idle CPU/PSS:

        Back closes Dialog → Search/Calc → Edit Mode → App/Widget Page → stays on clean Home without exiting.

        am send-trim-memory com.monoui.app RUNNING_CRITICAL → scroll drawer → zero recycled-bitmap crash.

        Idle 10s screen-on/off CPU ticks near zero & PSS stable (no alarm/animation polling!).

        logcat -b crash → zero FATAL EXCEPTION, zero ANR, zero SecurityException.

        Uninstall com.example.mockpack, delete temp AVD and /tmp/monoui-*.

7. High-Grade Adversarial Review Rubric & Self-Healing Loop (Sub-Agent E → F → D)

Up to 4 rounds until a fresh Sub-Agent E returns VERDICT: PASS with 0 defects across all 7 dimensions:

    Play Store, Zero-Shizuku & UPI/BHIM Purity: SET_WALLPAPER sole merged permission; zero INTERNET, QUERY_ALL_PACKAGES, AccessibilityService, NotificationListenerService, SCHEDULE_EXACT_ALARM, CONTEXT_INCLUDE_CODE; allowBackup="false"; zero runtime deps; APK < 320 KB; zero bundled copyrighted/GPL icons.

    Icon Pack Security & 3-Tier Visual Quality: XXE/entity/DoS-hardened appfilter.xml parser; bounded drawable loads; uninstall fallback; Tier 2 getMonochrome() drops background plate; Tier 3 iterative (non-recursive!) flood-fill knockout preserves interior glyph details; optical bounding-box cropping; zero chunky white boxes in default FRAMELESS_AUTO mode.

    Smart Launcher UX, Paging & Gestures: Smooth horizontal/vertical touch slop separation in SnapPageLayout; accurate LEFT_RAIL default geometry; zero overlapping slots on 360dp compact or 800dp tablet; predictive back never exits Home or triggers double-back; ACTION_NEXT_ALARM_CLOCK_CHANGED registered/unregistered cleanly (zero polling).

    Widget Host, Calculator & PIN Security: No leaked appWidgetIds on cancel/remove; startListening()/stopListening() balanced; popup widget detached on dismiss; CalcEvaluator rejects long/deep expressions; PinCrypto uses iterated salted SHA-256 + MessageDigest.isEqual + exponential backoff (zero plaintext PIN anywhere!).

    Memory, Threading & Lifecycle: Zero bitmap/icon/XML work on main thread; LruCache cleared safely after detaching ImageViews; executors shut down in onDestroy(); Window.setBackgroundBlurRadius guarded by isCrossWindowBlurEnabled(); config/rotation/process-death preserves state safely.

    Skills, Guardrails & Docs Accuracy: Updated .agents/skills/, AGENTS.md, README.md, scripts/validate_skills.py, audit_play_safety.sh, and scripts/verify_device.sh reflect live v2.0.0 with passing negative fixtures and honest Icon Pack Studio personal-use export instructions.

    Test Depth & Zero Regressions: All 12 JVM suites pass 100%; every review-discovered logic bug has a failing-first regression test; full API 36 emulator E2E (including synthetic external icon pack + transparent-icon pixel proof) passes cleanly.

Required output format from Reviewer E:
VERDICT: PASS | FAIL + Defects: N + [BLOCKER|MAJOR|MINOR] File:Line — Root Cause — Required Fix.
8. Phased Execution Plan & Final Sign-Off Report

    Phase 0 (Prompt Commit, Baseline & Manifest — Orchestrator):

        Audit v1.3.0 baseline (git status, APK/AAB bytes, test count).

        Save this prompt verbatim to PROMPT_V2.0.md and commit: docs: add v2.0.0 3-tier transparent icons and Smart Launcher replica prompt.

        Update app/build.gradle.kts (versionCode=5, versionName="2.0.0"), AndroidManifest.xml (icon-pack <queries> intents), and proguard-rules.pro. Commit: chore: bump v2.0.0 and add icon-pack discovery queries.

    Phase 1 (Pure-JVM Core & Strict TDD — Sub-Agent A → Sub-Agent D):

        Write all 6 new test suites + updates FIRST (confirm red), then implement all pure-JVM classes (confirm green via ./gradlew testDebugUnitTest).

        Commit: feat: implement pure XML parser, knockout math, categorizer, calculator, PIN crypto, and layout engine.

    Phase 2 (Android Engines || Skills & Guardrails — Sub-Agent B || Sub-Agent F → Sub-Agent D):

        Dispatch Sub-Agent B (3-tier renderer, external icon pack loader, WidgetHostController, WallpaperBlurHelper, LauncherConfigStore, AppCatalog, ShortcutPinHelper, SystemSettingsNavigator) and Sub-Agent F (updated .agents/skills/, audit_play_safety.sh, validate_skills.py) in parallel.

        Verify compile + unit tests + validate_skills.py + audit_play_safety.sh pos/neg.

        Commit: feat: add external icon pack loader, 3-tier transparent renderer, widget host, and v2.0 guardrails.

    Phase 3 (Smart Launcher 6 Pro Replica UI & Studio — Sub-Agent C → Orchestrator → Sub-Agent D):

        Build SnapPageLayout, HomePageView (LEFT_RAIL default), CategoryAppPageView, WidgetPageView, SearchCalcOverlayView, dialogs, IconPackSectionView, HomeLayoutSectionView, updated PreviewCard, WallpaperSectionView, MonoHomeActivity, and MainActivity.

        Orchestrator updates AGENTS.md, README.md, and scripts/verify_device.sh.

        Run ALL Gates 1–3 (clean build, AAB/APK checks, signing check, full API 36 emulator E2E incl. synthetic mock icon pack + frameless pixel check).

        Commit: feat: build Smart Launcher 6 Pro replica pages, Icon Pack Studio picker, and v2.0 verification.

    Phase 4 (Autonomous Adversarial Review & Self-Healing — Sub-Agent E → F → D):

        Execute Section 7 loop until fresh Sub-Agent E returns VERDICT: PASS (0 defects) and Sub-Agent D confirms all gates pass. Commit each fix round separately.

    Phase 5 (Tag & Final Sign-Off Report — Orchestrator):

        Tag git tag v2.0.0 (only if not already on origin).

        Print final report with:

            v1.3.0 (123,998 B) vs v2.0.0 APK & AAB byte sizes (APK < 320,000 B) + SHA-256 + cert DN/fingerprint

            aapt2 dump permissions exact output (SET_WALLPAPER only) + releaseRuntimeClasspath (No dependencies)

            Total JVM unit tests across all 12 suites (+ regression tests added)

            lintRelease (0/0), audit_play_safety.sh pos/neg proofs, validate_skills.py count, verify_device.sh --self-test

            Live API 36 E2E summary (Tier 1 mock pack, Tier 2/3 frameless pixel ratio proof, SL6 pages/categories/calc/PIN/widgets/blur/immersive, idle CPU/PSS, 360dp + 800dp)

            Autonomous review round count + bulleted summary of defects caught & fixed

            Copy-ready Moto G37 Power manual test steps (Icon Pack Studio → Library → Everywhere Transparently → Export as APK → pick in MonoUI, check FamApp/realme Link/Minecraft, BHIM check, plus API 31–33 untested note)


Note that **Icon Pack Studio** (2.5 build 007 / 3.0 build 000 beta as of Dec 2026) keeps exported packs for personal use only, so loading `Everywhere Transparently` dynamically as an installed external pack via standard `appfilter.xml` launcher intents keeps MonoUI legally clean, offline, and roughly ~180–260 KB compiled rather than shipping tens of megabytes of third-party assets.

[Smart Launcher 6 setup and icon packs walkthrough](https://www.youtube.com/watch?v=4REo3wc5e8U)

This walkthrough illustrates Smart Launcher 6's auto-categorized app drawer, gesture navigation, and third-party icon pack workflow so you can compare MonoUI v2.0's layout and ergonomics side by side during testing.
