package com.monoui.app.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import org.json.JSONObject;
import org.junit.Test;

public class AppCategorizerTest {

    private static final Pattern CUSTOM_ID = Pattern.compile("^custom_[a-z0-9_]+$");

    private static AppCatalogFilter.AppRecord app(String pkg, String cls, String label) {
        return new AppCatalogFilter.AppRecord(pkg, cls, label);
    }

    private static AppCatalogFilter.AppRecord app(String pkg, String cls, String label,
            int categoryInt) {
        return new AppCatalogFilter.AppRecord(pkg, cls, label, categoryInt);
    }

    private static List<String> labels(List<AppCatalogFilter.AppRecord> records) {
        List<String> out = new ArrayList<>();
        for (AppCatalogFilter.AppRecord record : records) {
            out.add(record.label);
        }
        return out;
    }

    @Test
    public void androidCategoriesMapEveryConstantAndUnknownToNull() {
        assertEquals(AppCategorizer.AppCategory.GAMES, AppCategorizer.mapAndroidCategory(0));
        assertEquals(AppCategorizer.AppCategory.MEDIA, AppCategorizer.mapAndroidCategory(1));
        assertEquals(AppCategorizer.AppCategory.MEDIA, AppCategorizer.mapAndroidCategory(2));
        assertEquals(AppCategorizer.AppCategory.MEDIA, AppCategorizer.mapAndroidCategory(3));
        assertEquals(AppCategorizer.AppCategory.COMMUNICATION,
            AppCategorizer.mapAndroidCategory(4));
        assertEquals(AppCategorizer.AppCategory.INTERNET, AppCategorizer.mapAndroidCategory(5));
        assertEquals(AppCategorizer.AppCategory.INTERNET, AppCategorizer.mapAndroidCategory(6));
        assertEquals(AppCategorizer.AppCategory.UTILITIES, AppCategorizer.mapAndroidCategory(7));
        assertNull(AppCategorizer.mapAndroidCategory(-1));
        assertNull(AppCategorizer.mapAndroidCategory(8));
        assertNull(AppCategorizer.mapAndroidCategory(99));
        assertNull(AppCategorizer.mapAndroidCategory(Integer.MIN_VALUE));
    }

    @Test
    public void enumLabelsFromStringAndCategoryIdsAreStable() {
        assertEquals(7, AppCategorizer.AppCategory.values().length);
        assertEquals("Communication", AppCategorizer.AppCategory.COMMUNICATION.label);
        assertEquals("Internet", AppCategorizer.AppCategory.INTERNET.label);
        assertEquals("Games", AppCategorizer.AppCategory.GAMES.label);
        assertEquals("Media", AppCategorizer.AppCategory.MEDIA.label);
        assertEquals("Utilities", AppCategorizer.AppCategory.UTILITIES.label);
        assertEquals("Settings", AppCategorizer.AppCategory.SETTINGS.label);
        assertEquals("Custom", AppCategorizer.AppCategory.CUSTOM.label);

        assertEquals(AppCategorizer.AppCategory.COMMUNICATION,
            AppCategorizer.AppCategory.fromString("communication"));
        assertEquals(AppCategorizer.AppCategory.INTERNET,
            AppCategorizer.AppCategory.fromString(" INTERNET "));
        assertEquals(AppCategorizer.AppCategory.GAMES,
            AppCategorizer.AppCategory.fromString("Games"));
        assertEquals(AppCategorizer.AppCategory.CUSTOM,
            AppCategorizer.AppCategory.fromString("custom"));
        assertEquals(AppCategorizer.AppCategory.UTILITIES,
            AppCategorizer.AppCategory.fromString(null));
        assertEquals(AppCategorizer.AppCategory.UTILITIES,
            AppCategorizer.AppCategory.fromString("bogus"));

        assertEquals("communication",
            AppCategorizer.categoryId(AppCategorizer.AppCategory.COMMUNICATION));
        assertEquals("internet", AppCategorizer.categoryId(AppCategorizer.AppCategory.INTERNET));
        assertEquals("games", AppCategorizer.categoryId(AppCategorizer.AppCategory.GAMES));
        assertEquals("media", AppCategorizer.categoryId(AppCategorizer.AppCategory.MEDIA));
        assertEquals("utilities", AppCategorizer.categoryId(AppCategorizer.AppCategory.UTILITIES));
        assertEquals("settings", AppCategorizer.categoryId(AppCategorizer.AppCategory.SETTINGS));
        assertEquals("custom", AppCategorizer.categoryId(AppCategorizer.AppCategory.CUSTOM));
    }

    @Test
    public void offlineKeywordsClassifyRepresentativeApps() {
        assertEquals(AppCategorizer.AppCategory.COMMUNICATION,
            AppCategorizer.classify("com.whatsapp", "WhatsApp"));
        assertEquals(AppCategorizer.AppCategory.COMMUNICATION,
            AppCategorizer.classify("com.google.android.gm", "Gmail"));
        assertEquals(AppCategorizer.AppCategory.COMMUNICATION,
            AppCategorizer.classify("com.android.dialer", "Phone"));
        assertEquals(AppCategorizer.AppCategory.COMMUNICATION,
            AppCategorizer.classify("com.google.android.apps.messaging", "Messages"));
        assertEquals(AppCategorizer.AppCategory.COMMUNICATION,
            AppCategorizer.classify("com.telegram.messenger", "Telegram"));

        assertEquals(AppCategorizer.AppCategory.INTERNET,
            AppCategorizer.classify("com.google.android.youtube", "YouTube"));
        assertEquals(AppCategorizer.AppCategory.INTERNET,
            AppCategorizer.classify("com.android.chrome", "Chrome"));
        assertEquals(AppCategorizer.AppCategory.INTERNET,
            AppCategorizer.classify("org.mozilla.firefox", "Firefox"));
        assertEquals(AppCategorizer.AppCategory.INTERNET,
            AppCategorizer.classify("com.google.android.apps.maps", "Maps"));

        assertEquals(AppCategorizer.AppCategory.GAMES,
            AppCategorizer.classify("com.mojang.minecraftpe", "Minecraft"));
        assertEquals(AppCategorizer.AppCategory.GAMES,
            AppCategorizer.classify("com.tencent.ig", "PUBG MOBILE"));

        assertEquals(AppCategorizer.AppCategory.MEDIA,
            AppCategorizer.classify("com.spotify.music", "Spotify"));
        assertEquals(AppCategorizer.AppCategory.MEDIA,
            AppCategorizer.classify("com.google.android.apps.photos", "Photos"));
        assertEquals(AppCategorizer.AppCategory.MEDIA,
            AppCategorizer.classify("com.google.android.camera", "Camera"));
        assertEquals(AppCategorizer.AppCategory.MEDIA,
            AppCategorizer.classify("org.videolan.vlc", "VLC"));

        assertEquals(AppCategorizer.AppCategory.SETTINGS,
            AppCategorizer.classify("com.android.settings", "Settings"));
        assertEquals(AppCategorizer.AppCategory.SETTINGS,
            AppCategorizer.classify("com.android.systemui", "System UI"));

        assertEquals(AppCategorizer.AppCategory.UTILITIES,
            AppCategorizer.classify("com.npci.bhim", "BHIM"));
        assertEquals(AppCategorizer.AppCategory.UTILITIES,
            AppCategorizer.classify("com.android.calculator2", "Calculator"));
        assertEquals(AppCategorizer.AppCategory.UTILITIES,
            AppCategorizer.classify("com.myapp.notes", "Notes"));
        assertEquals(AppCategorizer.AppCategory.UTILITIES,
            AppCategorizer.classify("com.unknown", "Unknown App"));
    }

    @Test
    public void explicitAndroidCategoryWinsOverKeywordHeuristic() {
        assertEquals(AppCategorizer.AppCategory.GAMES,
            AppCategorizer.classify(0, "com.android.chrome", "Chrome"));
        assertEquals(AppCategorizer.AppCategory.MEDIA,
            AppCategorizer.classify(2, "com.whatsapp", "WhatsApp"));
        assertEquals(AppCategorizer.AppCategory.UTILITIES,
            AppCategorizer.classify(7, "com.mojang.minecraftpe", "Minecraft"));
        assertEquals(AppCategorizer.AppCategory.INTERNET,
            AppCategorizer.classify(5, "com.whatsapp", "WhatsApp"));
        assertEquals(AppCategorizer.AppCategory.COMMUNICATION,
            AppCategorizer.classify(4, "com.unknown", "Whatever"));
        assertEquals(AppCategorizer.AppCategory.INTERNET,
            AppCategorizer.classify(-1, "com.android.chrome", "Chrome"));
    }

    @Test
    public void shortKeywordsRequireTokenBoundariesToAvoidFalsePositives() {
        assertEquals(AppCategorizer.AppCategory.UTILITIES,
            AppCategorizer.classify("com.example.app", "Example"));
        assertEquals(AppCategorizer.AppCategory.INTERNET,
            AppCategorizer.classify("com.twitter.android", "X"));
        assertEquals(AppCategorizer.AppCategory.UTILITIES,
            AppCategorizer.classify("com.myapp", "Code Editor"));
        assertEquals(AppCategorizer.AppCategory.MEDIA,
            AppCategorizer.classify("com.myapp", "Android TV"));
        assertEquals(AppCategorizer.AppCategory.UTILITIES,
            AppCategorizer.classify(null, null));
    }

    @Test
    public void classifyPackageLabelOverloadMatchesExplicitMinusOne() {
        String[][] fixtures = {
            {"com.whatsapp", "WhatsApp"},
            {"com.android.chrome", "Chrome"},
            {"com.mojang.minecraftpe", "Minecraft"},
            {"com.android.settings", "Settings"},
            {"com.npci.bhim", "BHIM"},
            {"com.unknown", "Unknown"}
        };
        for (String[] fixture : fixtures) {
            assertEquals(AppCategorizer.classify(-1, fixture[0], fixture[1]),
                AppCategorizer.classify(fixture[0], fixture[1]));
        }
    }

    @Test
    public void resolveCategoryIdHonorsOverridesAndKeepsCustomIds() {
        Map<String, String> overrides = new HashMap<>();
        overrides.put("com.fam/com.fam.Main", "custom_work");
        overrides.put("com.chrome/com.chrome.Main", "media");
        overrides.put("com.blank/com.blank.Main", "   ");

        assertEquals("custom_work", AppCategorizer.resolveCategoryId(-1,
            "com.fam", "FamApp", "com.fam/com.fam.Main", overrides));
        assertEquals("media", AppCategorizer.resolveCategoryId(5,
            "com.chrome", "Chrome", "com.chrome/com.chrome.Main", overrides));
        assertEquals("internet", AppCategorizer.resolveCategoryId(5,
            "com.blank", "Chrome", "com.blank/com.blank.Main", overrides));
        assertEquals("communication", AppCategorizer.resolveCategoryId(-1,
            "com.whatsapp", "WhatsApp", "com.whatsapp/com.whatsapp.Main", overrides));
        assertEquals("games", AppCategorizer.resolveCategoryId(0,
            "com.whatsapp", "WhatsApp", "com.whatsapp/com.whatsapp.Main", null));
        assertEquals("utilities", AppCategorizer.resolveCategoryId(-1,
            null, null, null, null));
        assertEquals("communication", AppCategorizer.resolveCategoryId(-1,
            "com.whatsapp", "WhatsApp", null, overrides));
    }

    @Test
    public void createCustomCategorySanitizesNamesAndBuildsDeterministicIds() {
        LauncherConfigModels.CustomCategoryData work =
            AppCategorizer.createCustomCategory("Work");
        assertEquals("custom_work", work.id);
        assertEquals("Work", work.name);
        assertEquals(work.id, AppCategorizer.createCustomCategory("Work").id);

        LauncherConfigModels.CustomCategoryData myApps =
            AppCategorizer.createCustomCategory("My Apps");
        assertEquals("custom_my_apps", myApps.id);
        assertEquals("My Apps", myApps.name);

        LauncherConfigModels.CustomCategoryData travel =
            AppCategorizer.createCustomCategory("  Travel  ");
        assertEquals("custom_travel", travel.id);
        assertEquals("Travel", travel.name);

        LauncherConfigModels.CustomCategoryData defaultNull =
            AppCategorizer.createCustomCategory(null);
        assertEquals("Custom", defaultNull.name);
        assertTrue(CUSTOM_ID.matcher(defaultNull.id).matches());
        assertEquals(defaultNull.id, AppCategorizer.createCustomCategory("   ").id);

        LauncherConfigModels.CustomCategoryData punctuation =
            AppCategorizer.createCustomCategory("!!!");
        assertEquals("!!!", punctuation.name);
        assertTrue(CUSTOM_ID.matcher(punctuation.id).matches());
        assertTrue(punctuation.id.startsWith("custom_category"));

        LauncherConfigModels.CustomCategoryData bang =
            AppCategorizer.createCustomCategory("Work!");
        LauncherConfigModels.CustomCategoryData question =
            AppCategorizer.createCustomCategory("Work?");
        assertTrue(CUSTOM_ID.matcher(bang.id).matches());
        assertTrue(CUSTOM_ID.matcher(question.id).matches());
        assertFalse("different punctuation names should not collide",
            bang.id.equals(question.id));

        LauncherConfigModels.CustomCategoryData unicode =
            AppCategorizer.createCustomCategory("Caf\u00e9");
        assertTrue(CUSTOM_ID.matcher(unicode.id).matches());

        String longName = "A very long custom category name that exceeds twenty four chars";
        LauncherConfigModels.CustomCategoryData longCategory =
            AppCategorizer.createCustomCategory(longName);
        assertTrue(CUSTOM_ID.matcher(longCategory.id).matches());
        assertTrue("id should stay bounded: " + longCategory.id, longCategory.id.length() <= 40);
    }

    @Test
    public void visibleAndHiddenAppsPartitionCatalogWithoutMutatingInput() {
        AppCatalogFilter.AppRecord a = app("p.a", "c", "Alpha");
        AppCatalogFilter.AppRecord b = app("p.b", "c", "Beta");
        AppCatalogFilter.AppRecord c = app("p.c", "c", "Gamma");
        List<AppCatalogFilter.AppRecord> input =
            new ArrayList<>(Arrays.asList(a, b, c, null));
        Set<String> hidden = new HashSet<>(Arrays.asList(b.componentKey, "missing/key"));

        assertEquals(Arrays.asList("Alpha", "Gamma"),
            labels(AppCategorizer.visibleApps(input, hidden)));
        assertEquals(Collections.singletonList("Beta"),
            labels(AppCategorizer.hiddenApps(input, hidden)));
        assertEquals(Arrays.asList("Alpha", "Beta", "Gamma"),
            labels(AppCategorizer.visibleApps(input, null)));
        assertTrue(AppCategorizer.hiddenApps(input, null).isEmpty());
        assertTrue(AppCategorizer.visibleApps(null, hidden).isEmpty());
        assertTrue(AppCategorizer.hiddenApps(null, hidden).isEmpty());
        assertEquals(4, input.size());
        assertNull(input.get(3));
    }

    @Test
    public void canonicalizeComponentKeyNormalizesShorthandSafely() {
        assertEquals("com.foo/com.foo.Main",
            AppCategorizer.canonicalizeComponentKey(" com.foo/.Main "));
        assertEquals("com.foo/com.foo.Main",
            AppCategorizer.canonicalizeComponentKey("com.foo/com.foo.Main"));
        assertEquals("com.foo/com.foo.ui.Main",
            AppCategorizer.canonicalizeComponentKey("com.foo/.ui.Main"));
        assertEquals("pkg/cls", AppCategorizer.canonicalizeComponentKey("pkg/cls"));
        assertEquals("", AppCategorizer.canonicalizeComponentKey(null));
        assertEquals("", AppCategorizer.canonicalizeComponentKey("   "));
        assertEquals("/x", AppCategorizer.canonicalizeComponentKey(" /x "));
        assertEquals("pkg/", AppCategorizer.canonicalizeComponentKey("pkg/"));
        assertEquals("a/b/c", AppCategorizer.canonicalizeComponentKey("a/b/c"));
        assertEquals("pkg/.", AppCategorizer.canonicalizeComponentKey("pkg/."));
    }

    @Test
    public void widgetIdOwnershipCountsHeaderStackOccurrencesAndSlots() {
        LauncherConfigModels.WidgetStackData sharedStack =
            new LauncherConfigModels.WidgetStackData(
                "shared", Collections.singletonList(5), 0, 120);
        LauncherConfigModels.WidgetStackData multiStack =
            new LauncherConfigModels.WidgetStackData(
                "multi", Arrays.asList(5, 9, 5), 0, 120);
        LauncherConfigModels.HomeSlot slotWithWidget =
            new LauncherConfigModels.HomeSlot(0, LauncherConfigModels.SlotType.APP,
                "a/a.Main", "", 5, "");
        LauncherConfigModels.HomeSlot slotWithoutWidget =
            new LauncherConfigModels.HomeSlot(1, LauncherConfigModels.SlotType.APP,
                "b/b.Main", "", -1, "");

        assertEquals(3, LauncherConfigModels.countWidgetIdOwners(
            5, 5, Collections.singletonList(sharedStack),
            Collections.singletonList(slotWithWidget)));
        assertTrue(LauncherConfigModels.isWidgetIdReferencedElsewhere(
            5, 5, Collections.singletonList(sharedStack),
            Collections.singletonList(slotWithWidget)));

        assertEquals(1, LauncherConfigModels.countWidgetIdOwners(
            9, -1, Collections.singletonList(multiStack), null));
        assertTrue(LauncherConfigModels.isWidgetIdReferencedElsewhere(
            9, -1, Collections.singletonList(multiStack), null));
        assertEquals(2, LauncherConfigModels.countWidgetIdOwners(
            5, -1, Collections.singletonList(multiStack), null));

        assertEquals(0, LauncherConfigModels.countWidgetIdOwners(
            99, 5, Collections.singletonList(sharedStack),
            Arrays.asList(slotWithWidget, slotWithoutWidget)));
        assertFalse(LauncherConfigModels.isWidgetIdReferencedElsewhere(
            99, 5, Collections.singletonList(sharedStack),
            Arrays.asList(slotWithWidget, slotWithoutWidget)));

        assertEquals(0, LauncherConfigModels.countWidgetIdOwners(
            -1, -1, Collections.singletonList(sharedStack),
            Collections.singletonList(slotWithWidget)));
        assertFalse(LauncherConfigModels.isWidgetIdReferencedElsewhere(
            -5, 5, Collections.singletonList(sharedStack),
            Collections.singletonList(slotWithWidget)));

        assertEquals(1, LauncherConfigModels.countWidgetIdOwners(5, 5, null, null));
        assertEquals(0, LauncherConfigModels.countWidgetIdOwners(5, -1, null, null));
        assertTrue(LauncherConfigModels.isWidgetIdReferencedElsewhere(5, 5, null, null));
        assertFalse(LauncherConfigModels.isWidgetIdReferencedElsewhere(5, -1, null, null));

        List<LauncherConfigModels.WidgetStackData> stacksWithNulls =
            Arrays.asList(null, sharedStack, null);
        List<LauncherConfigModels.HomeSlot> slotsWithNulls =
            Arrays.asList(null, slotWithWidget, slotWithoutWidget);
        assertEquals(3, LauncherConfigModels.countWidgetIdOwners(
            5, 5, stacksWithNulls, slotsWithNulls));
        assertEquals(1, LauncherConfigModels.countWidgetIdOwners(
            5, 5, Collections.emptyList(), Collections.emptyList()));
        assertEquals(1, LauncherConfigModels.countWidgetIdOwners(
            5, -1, Collections.emptyList(),
            Collections.singletonList(slotWithWidget)));
    }

    @Test
    public void hiddenKeysCanonicalizeShorthandForFilteringAndLists() {
        Set<String> shorthand = new HashSet<>(Collections.singletonList("com.foo/.Main"));
        assertTrue(AppCategorizer.isHiddenComponent("com.foo/com.foo.Main", shorthand));
        assertTrue(AppCategorizer.isHiddenComponent(" com.foo/.Main ", shorthand));
        assertFalse(AppCategorizer.isHiddenComponent("com.foo/.Other", shorthand));

        Set<String> canonical = Collections.singleton("com.foo/com.foo.Main");
        assertTrue(AppCategorizer.isHiddenComponent("com.foo/.Main", canonical));
        assertEquals(Collections.singletonList("com.bar/.Main"),
            AppCategorizer.filterHiddenComponents(
                Arrays.asList("com.foo/.Main", "com.bar/.Main"), canonical));

        AppCatalogFilter.AppRecord fooCanonical = app("com.foo", "com.foo.Main", "Foo");
        AppCatalogFilter.AppRecord fooShorthand = app("com.foo", ".Main", "Foo");
        assertTrue(AppCategorizer.visibleApps(
            Collections.singletonList(fooCanonical), shorthand).isEmpty());
        assertEquals(Collections.singletonList("Foo"),
            labels(AppCategorizer.hiddenApps(
                Collections.singletonList(fooCanonical), shorthand)));
        assertTrue(AppCategorizer.visibleApps(
            Collections.singletonList(fooShorthand), canonical).isEmpty());
        assertEquals(Collections.singletonList("Foo"),
            labels(AppCategorizer.hiddenApps(
                Collections.singletonList(fooShorthand), canonical)));
        assertTrue(AppCategorizer.groupByCategory(
            Collections.singletonList(fooCanonical), null, shorthand, null).isEmpty());
    }

    @Test
    public void isHiddenComponentTrimsKeysAndToleratesNulls() {
        Set<String> hidden = new HashSet<>(Arrays.asList(
            "com.b/com.b.Main", " com.c/com.c.Main "));
        assertTrue(AppCategorizer.isHiddenComponent("com.b/com.b.Main", hidden));
        assertTrue(AppCategorizer.isHiddenComponent("  com.b/com.b.Main  ", hidden));
        assertTrue(AppCategorizer.isHiddenComponent("com.c/com.c.Main", hidden));
        assertFalse(AppCategorizer.isHiddenComponent("com.a/com.a.Main", hidden));
        assertFalse(AppCategorizer.isHiddenComponent(null, hidden));
        assertFalse(AppCategorizer.isHiddenComponent("   ", hidden));
        assertFalse(AppCategorizer.isHiddenComponent("com.b/com.b.Main", null));
        Set<String> withNulls = new HashSet<>();
        withNulls.add(null);
        withNulls.add("  ");
        assertFalse(AppCategorizer.isHiddenComponent("com.a/com.a.Main", withNulls));
        assertFalse(AppCategorizer.isHiddenComponent(" ", withNulls));

        AppCatalogFilter.AppRecord alpha = app("p.a", "c", "Alpha");
        AppCatalogFilter.AppRecord beta = app("p.b", "c", "Beta");
        Set<String> spaced = Collections.singleton(" p.b/c ");
        assertEquals(Collections.singletonList("Alpha"),
            labels(AppCategorizer.visibleApps(Arrays.asList(alpha, beta), spaced)));
        assertEquals(Collections.singletonList("Beta"),
            labels(AppCategorizer.hiddenApps(Arrays.asList(alpha, beta), spaced)));
    }

    @Test
    public void filterHiddenComponentsPreservesOrderDropsBlanksAndHidden() {
        Set<String> hidden = new HashSet<>(Arrays.asList("b/b.B", " c/c.C "));
        List<String> input = Arrays.asList(
            "a/a.A", " b/b.B ", "", null, "  ", "c/c.C", "d/d.D", "a/a.A");
        List<String> filtered = AppCategorizer.filterHiddenComponents(input, hidden);
        assertEquals(Arrays.asList("a/a.A", "d/d.D", "a/a.A"), filtered);
        assertTrue(AppCategorizer.filterHiddenComponents(null, null).isEmpty());
        assertTrue(AppCategorizer.filterHiddenComponents(null, hidden).isEmpty());
        assertEquals(Arrays.asList("x/x.X", "y/y.Y"),
            AppCategorizer.filterHiddenComponents(
                Arrays.asList(" x/x.X ", null, "", "y/y.Y"), null));
    }

    @Test
    public void groupByCategoryIsOrderedAlphabeticalAndExcludesHiddenAndEmpty() {
        AppCatalogFilter.AppRecord settings = app("com.android.settings", "M", "Settings");
        AppCatalogFilter.AppRecord whatsapp = app("com.whatsapp", "M", "WhatsApp");
        AppCatalogFilter.AppRecord zoom = app("com.zoom", "M", "Zoom");
        AppCatalogFilter.AppRecord chrome = app("com.android.chrome", "M", "Chrome");
        AppCatalogFilter.AppRecord minecraft = app("com.mojang.minecraftpe", "M", "Minecraft");
        AppCatalogFilter.AppRecord spotify = app("com.spotify.music", "M", "Spotify");
        AppCatalogFilter.AppRecord calculator = app("com.android.calculator2", "M", "Calculator");
        AppCatalogFilter.AppRecord bhim = app("com.npci.bhim", "M", "BHIM");
        AppCatalogFilter.AppRecord famApp = app("com.fam", "M", "FamApp");
        AppCatalogFilter.AppRecord hiddenPhone = app("com.hidden", "M", "Hidden Phone");

        List<AppCatalogFilter.AppRecord> apps = Arrays.asList(
            settings, whatsapp, zoom, chrome, minecraft, spotify, calculator, bhim,
            famApp, hiddenPhone);
        Map<String, String> overrides = new HashMap<>();
        overrides.put(famApp.componentKey, "custom_home");
        Set<String> hidden = new HashSet<>(Collections.singletonList(hiddenPhone.componentKey));
        List<LauncherConfigModels.CustomCategoryData> customCategories = Arrays.asList(
            new LauncherConfigModels.CustomCategoryData("custom_home", "Home"),
            new LauncherConfigModels.CustomCategoryData("custom_empty", "Empty"));

        Map<String, List<AppCatalogFilter.AppRecord>> grouped =
            AppCategorizer.groupByCategory(apps, overrides, hidden, customCategories);

        assertEquals(Arrays.asList("communication", "internet", "games", "media",
            "utilities", "settings", "custom_home"),
            new ArrayList<>(grouped.keySet()));
        assertEquals(Arrays.asList("WhatsApp", "Zoom"), labels(grouped.get("communication")));
        assertEquals(Collections.singletonList("Chrome"), labels(grouped.get("internet")));
        assertEquals(Collections.singletonList("Minecraft"), labels(grouped.get("games")));
        assertEquals(Collections.singletonList("Spotify"), labels(grouped.get("media")));
        assertEquals(Arrays.asList("BHIM", "Calculator"), labels(grouped.get("utilities")));
        assertEquals(Collections.singletonList("Settings"), labels(grouped.get("settings")));
        assertEquals(Collections.singletonList("FamApp"), labels(grouped.get("custom_home")));
        assertFalse(grouped.containsKey("custom_empty"));
        for (List<AppCatalogFilter.AppRecord> bucket : grouped.values()) {
            assertFalse(bucket.isEmpty());
        }
        int total = 0;
        for (List<AppCatalogFilter.AppRecord> bucket : grouped.values()) {
            total += bucket.size();
        }
        assertEquals(9, total);
        // The second call works on a fresh combined check with null customCategories.
        Map<String, List<AppCatalogFilter.AppRecord>> withExtras =
            AppCategorizer.groupByCategory(Arrays.asList(famApp), overrides, null, null);
        assertEquals(Collections.singletonList("FamApp"),
            labels(withExtras.get("custom_home")));
        assertTrue(AppCategorizer.groupByCategory(null, null, null, null).isEmpty());
    }

    @Test
    public void groupByCategoryHonorsExplicitAppCategoryIntOverOverrides() {
        AppCatalogFilter.AppRecord explicit = app("com.example", "M", "Example", 0);
        Map<String, String> overrides = new LinkedHashMap<>();
        overrides.put(explicit.componentKey, "settings");
        Map<String, List<AppCatalogFilter.AppRecord>> grouped =
            AppCategorizer.groupByCategory(Collections.singletonList(explicit), overrides,
                Collections.emptySet(), Collections.emptyList());
        assertEquals(Collections.singletonList("settings"), new ArrayList<>(grouped.keySet()));
        assertEquals(Collections.singletonList("Example"), labels(grouped.get("settings")));
    }

    // ------------------------------------------------------------------
    // LauncherConfigModels
    // ------------------------------------------------------------------

    @Test
    public void homeSlotJsonRoundTripAndSanitization() throws Exception {
        assertEquals(1, LauncherConfigModels.SCHEMA_VERSION);
        LauncherConfigModels.HomeSlot slot = new LauncherConfigModels.HomeSlot(
            3, LauncherConfigModels.SlotType.FOLDER, "com.a/com.a.Main",
            "com.b/com.b.Main", 42, "folder_1");
        assertEquals(3, slot.slotId);
        assertEquals(LauncherConfigModels.SlotType.FOLDER, slot.type);
        assertEquals("com.a/com.a.Main", slot.primaryComponent);
        assertEquals("com.b/com.b.Main", slot.doubleTapComponent);
        assertEquals(42, slot.doubleTapWidgetId);
        assertEquals("folder_1", slot.folderId);

        JSONObject json = slot.toJson();
        assertEquals(3, json.optInt("slotId"));
        assertEquals("FOLDER", json.optString("type"));
        assertEquals(42, json.optInt("doubleTapWidgetId"));

        LauncherConfigModels.HomeSlot parsed = LauncherConfigModels.HomeSlot.fromJson(json);
        assertEquals(slot.slotId, parsed.slotId);
        assertEquals(slot.type, parsed.type);
        assertEquals(slot.primaryComponent, parsed.primaryComponent);
        assertEquals(slot.doubleTapComponent, parsed.doubleTapComponent);
        assertEquals(slot.doubleTapWidgetId, parsed.doubleTapWidgetId);
        assertEquals(slot.folderId, parsed.folderId);

        LauncherConfigModels.HomeSlot fromString =
            LauncherConfigModels.HomeSlot.fromJson(slot.toJson().toString());
        assertEquals(slot.type, fromString.type);
        assertEquals(slot.primaryComponent, fromString.primaryComponent);

        LauncherConfigModels.HomeSlot corrupt =
            LauncherConfigModels.HomeSlot.fromJson("{not json");
        assertNotNull(corrupt);
        assertTrue(corrupt.slotId >= 0);
        assertEquals(LauncherConfigModels.SlotType.EMPTY, corrupt.type);
        assertEquals("", corrupt.primaryComponent);
        assertEquals("", corrupt.doubleTapComponent);
        assertEquals(-1, corrupt.doubleTapWidgetId);
        assertEquals("", corrupt.folderId);

        assertEquals(corrupt.slotId,
            LauncherConfigModels.HomeSlot.fromJson((String) null).slotId);
        assertEquals(corrupt.type,
            LauncherConfigModels.HomeSlot.fromJson((JSONObject) null).type);

        JSONObject dirty = new JSONObject();
        dirty.put("slotId", -5);
        dirty.put("type", "NOT_A_TYPE");
        dirty.put("primaryComponent", "p/c");
        dirty.put("doubleTapComponent", JSONObject.NULL);
        dirty.put("doubleTapWidgetId", -9);
        dirty.put("folderId", 123);
        LauncherConfigModels.HomeSlot sanitized =
            LauncherConfigModels.HomeSlot.fromJson(dirty);
        assertEquals(0, sanitized.slotId);
        assertEquals(LauncherConfigModels.SlotType.EMPTY, sanitized.type);
        assertEquals("p/c", sanitized.primaryComponent);
        assertEquals("", sanitized.doubleTapComponent);
        assertEquals(-1, sanitized.doubleTapWidgetId);
        assertEquals("", sanitized.folderId);

        LauncherConfigModels.HomeSlot nullArgs =
            new LauncherConfigModels.HomeSlot(-1, null, null, null, -2, null);
        assertEquals(0, nullArgs.slotId);
        assertEquals(LauncherConfigModels.SlotType.EMPTY, nullArgs.type);
        assertEquals("", nullArgs.primaryComponent);
        assertEquals(-1, nullArgs.doubleTapWidgetId);
    }

    @Test
    public void folderDataRoundTripCopiesAndSanitizesComponentKeys() throws Exception {
        List<String> keys = new ArrayList<>(Arrays.asList("com.a/com.a.Main", " com.b/com.b.Main "));
        LauncherConfigModels.FolderData folder =
            new LauncherConfigModels.FolderData("f1", "Work", keys);
        keys.add("mutated");
        assertEquals("f1", folder.folderId);
        assertEquals("Work", folder.name);
        assertEquals(Arrays.asList("com.a/com.a.Main", "com.b/com.b.Main"), folder.componentKeys);
        try {
            folder.componentKeys.add("nope");
            org.junit.Assert.fail("componentKeys must be unmodifiable");
        } catch (UnsupportedOperationException expected) {
            // expected
        }

        JSONObject json = folder.toJson();
        assertEquals("f1", json.optString("folderId"));
        assertEquals("Work", json.optString("name"));
        LauncherConfigModels.FolderData parsed =
            LauncherConfigModels.FolderData.fromJson(json);
        assertEquals(folder.folderId, parsed.folderId);
        assertEquals(folder.name, parsed.name);
        assertEquals(folder.componentKeys, parsed.componentKeys);
        assertEquals(folder.componentKeys,
            LauncherConfigModels.FolderData.fromJson(json.toString()).componentKeys);

        JSONObject dirty = new JSONObject();
        dirty.put("folderId", JSONObject.NULL);
        dirty.put("name", 77);
        org.json.JSONArray weird = new org.json.JSONArray();
        weird.put(JSONObject.NULL);
        weird.put("com.ok/com.ok.Main");
        weird.put(42);
        weird.put("");
        weird.put("com.two/com.two.Main");
        dirty.put("componentKeys", weird);
        LauncherConfigModels.FolderData sanitized =
            LauncherConfigModels.FolderData.fromJson(dirty);
        assertEquals("", sanitized.folderId);
        assertEquals("", sanitized.name);
        assertEquals(Arrays.asList("com.ok/com.ok.Main", "com.two/com.two.Main"),
            sanitized.componentKeys);
        assertTrue(LauncherConfigModels.FolderData.fromJson("{corrupt").componentKeys.isEmpty());
        assertTrue(LauncherConfigModels.FolderData.fromJson((String) null).componentKeys.isEmpty());
        assertTrue(new LauncherConfigModels.FolderData("f", "n", null)
            .componentKeys.isEmpty());
    }

    @Test
    public void widgetStackDataRoundTripSanitizesIdsAndActiveIndexBounds() throws Exception {
        List<Integer> ids = new ArrayList<>(Arrays.asList(10, 20, 30));
        LauncherConfigModels.WidgetStackData stack =
            new LauncherConfigModels.WidgetStackData("s1", ids, 1, 180);
        ids.add(99);
        assertEquals("s1", stack.stackId);
        assertEquals(Arrays.asList(10, 20, 30), stack.appWidgetIds);
        assertEquals(1, stack.activeIndex);
        assertEquals(180, stack.heightDp);

        assertEquals(2, new LauncherConfigModels.WidgetStackData("s", Arrays.asList(1, 2, 3),
            99, 100).activeIndex);
        assertEquals(0, new LauncherConfigModels.WidgetStackData("s", Arrays.asList(1, 2, 3),
            -5, 100).activeIndex);
        assertEquals(0, new LauncherConfigModels.WidgetStackData("s", null, 4, 100).activeIndex);
        LauncherConfigModels.WidgetStackData filtered =
            new LauncherConfigModels.WidgetStackData("s",
                Arrays.asList(1, null, -3, 4), 9, 0);
        assertEquals(Arrays.asList(1, 4), filtered.appWidgetIds);
        assertEquals(1, filtered.activeIndex);
        assertTrue(filtered.heightDp > 0);

        JSONObject json = stack.toJson();
        LauncherConfigModels.WidgetStackData parsed =
            LauncherConfigModels.WidgetStackData.fromJson(json);
        assertEquals(stack.stackId, parsed.stackId);
        assertEquals(stack.appWidgetIds, parsed.appWidgetIds);
        assertEquals(stack.activeIndex, parsed.activeIndex);
        assertEquals(stack.heightDp, parsed.heightDp);
        assertEquals(stack.appWidgetIds,
            LauncherConfigModels.WidgetStackData.fromJson(json.toString()).appWidgetIds);

        JSONObject dirty = new JSONObject();
        dirty.put("stackId", JSONObject.NULL);
        dirty.put("appWidgetIds", new org.json.JSONArray().put(-7).put(5).put(JSONObject.NULL));
        dirty.put("activeIndex", 50);
        dirty.put("heightDp", -4);
        LauncherConfigModels.WidgetStackData sanitized =
            LauncherConfigModels.WidgetStackData.fromJson(dirty);
        assertEquals("", sanitized.stackId);
        assertEquals(Collections.singletonList(5), sanitized.appWidgetIds);
        assertEquals(0, sanitized.activeIndex);
        assertTrue(sanitized.heightDp > 0);

        LauncherConfigModels.WidgetStackData corrupt =
            LauncherConfigModels.WidgetStackData.fromJson("not json");
        assertNotNull(corrupt);
        assertEquals("", corrupt.stackId);
        assertTrue(corrupt.appWidgetIds.isEmpty());
        assertEquals(0, corrupt.activeIndex);
        assertTrue(corrupt.heightDp > 0);
        assertTrue(LauncherConfigModels.WidgetStackData.fromJson((JSONObject) null)
            .appWidgetIds.isEmpty());
    }

    @Test
    public void customCategoryDataRoundTripAndDefaults() {
        LauncherConfigModels.CustomCategoryData category =
            new LauncherConfigModels.CustomCategoryData("custom_work", "Work");
        JSONObject json = category.toJson();
        assertEquals("custom_work", json.optString("id"));
        assertEquals("Work", json.optString("name"));
        LauncherConfigModels.CustomCategoryData parsed =
            LauncherConfigModels.CustomCategoryData.fromJson(json);
        assertEquals("custom_work", parsed.id);
        assertEquals("Work", parsed.name);
        assertEquals("custom_work",
            LauncherConfigModels.CustomCategoryData.fromJson(json.toString()).id);
        assertEquals("", LauncherConfigModels.CustomCategoryData.fromJson("{bad").id);
        assertEquals("", LauncherConfigModels.CustomCategoryData.fromJson((JSONObject) null)
            .name);
        LauncherConfigModels.CustomCategoryData nulls =
            new LauncherConfigModels.CustomCategoryData(null, null);
        assertEquals("", nulls.id);
        assertEquals("", nulls.name);
    }

    @Test
    public void listJsonHelpersRoundTripWithSchemaVersionAndDegradeOnCorruption() {
        List<LauncherConfigModels.HomeSlot> slots = Arrays.asList(
            new LauncherConfigModels.HomeSlot(0, LauncherConfigModels.SlotType.APP,
                "com.a/com.a.Main", "", -1, ""),
            new LauncherConfigModels.HomeSlot(1, LauncherConfigModels.SlotType.FOLDER,
                "", "com.b/com.b.Main", 7, "f1"));
        String slotsJson = LauncherConfigModels.toHomeSlotsJson(slots);
        assertTrue(slotsJson.contains("\"schemaVersion\":1"));
        List<LauncherConfigModels.HomeSlot> parsedSlots =
            LauncherConfigModels.parseHomeSlots(slotsJson);
        assertEquals(2, parsedSlots.size());
        assertEquals(slots.get(0).primaryComponent, parsedSlots.get(0).primaryComponent);
        assertEquals(LauncherConfigModels.SlotType.FOLDER, parsedSlots.get(1).type);
        assertEquals(7, parsedSlots.get(1).doubleTapWidgetId);
        assertTrue(LauncherConfigModels.parseHomeSlots(null).isEmpty());
        assertTrue(LauncherConfigModels.parseHomeSlots("").isEmpty());
        assertTrue(LauncherConfigModels.parseHomeSlots("not json").isEmpty());
        assertTrue(LauncherConfigModels.parseHomeSlots("[1,2,3]").isEmpty());
        assertTrue(LauncherConfigModels.parseHomeSlots("{\"slots\":\"bad\"}").isEmpty());
        assertTrue(LauncherConfigModels.parseHomeSlots(
            "{\"schemaVersion\":1,\"slots\":[null,5,{\"slotId\":2,\"type\":\"APP\"}]}")
            .get(0).slotId == 2);
        assertTrue(LauncherConfigModels.parseHomeSlots(LauncherConfigModels.toHomeSlotsJson(null))
            .isEmpty());

        List<LauncherConfigModels.FolderData> folders = Collections.singletonList(
            new LauncherConfigModels.FolderData("f1", "Work", Arrays.asList("a/b")));
        String foldersJson = LauncherConfigModels.toFoldersJson(folders);
        assertTrue(foldersJson.contains("\"schemaVersion\":1"));
        List<LauncherConfigModels.FolderData> parsedFolders =
            LauncherConfigModels.parseFolders(foldersJson);
        assertEquals(1, parsedFolders.size());
        assertEquals("Work", parsedFolders.get(0).name);
        assertEquals(Arrays.asList("a/b"), parsedFolders.get(0).componentKeys);
        assertTrue(LauncherConfigModels.parseFolders("{bad").isEmpty());
        assertTrue(LauncherConfigModels.parseFolders(null).isEmpty());
        assertTrue(LauncherConfigModels.parseFolders(
            "{\"folders\":[null,{\"folderId\":\"f\",\"name\":\"N\",\"componentKeys\":[\"x/y\"]}]}")
            .size() == 1);

        List<LauncherConfigModels.WidgetStackData> stacks = Collections.singletonList(
            new LauncherConfigModels.WidgetStackData("s1", Arrays.asList(1, 2), 1, 140));
        String stacksJson = LauncherConfigModels.toWidgetStacksJson(stacks);
        assertTrue(stacksJson.contains("\"schemaVersion\":1"));
        List<LauncherConfigModels.WidgetStackData> parsedStacks =
            LauncherConfigModels.parseWidgetStacks(stacksJson);
        assertEquals(1, parsedStacks.size());
        assertEquals(Arrays.asList(1, 2), parsedStacks.get(0).appWidgetIds);
        assertEquals(1, parsedStacks.get(0).activeIndex);
        assertEquals(140, parsedStacks.get(0).heightDp);
        assertTrue(LauncherConfigModels.parseWidgetStacks("[]").isEmpty());
        assertTrue(LauncherConfigModels.parseWidgetStacks("{bad").isEmpty());
        assertTrue(LauncherConfigModels.parseWidgetStacks(null).isEmpty());

        List<LauncherConfigModels.CustomCategoryData> categories = Arrays.asList(
            new LauncherConfigModels.CustomCategoryData("custom_work", "Work"));
        String categoriesJson = LauncherConfigModels.toCustomCategoriesJson(categories);
        assertTrue(categoriesJson.contains("\"schemaVersion\":1"));
        List<LauncherConfigModels.CustomCategoryData> parsedCategories =
            LauncherConfigModels.parseCustomCategories(categoriesJson);
        assertEquals(1, parsedCategories.size());
        assertEquals("custom_work", parsedCategories.get(0).id);
        assertEquals("Work", parsedCategories.get(0).name);
        assertTrue(LauncherConfigModels.parseCustomCategories("{bad").isEmpty());
        assertTrue(LauncherConfigModels.parseCustomCategories(null).isEmpty());
        assertTrue(LauncherConfigModels.toCustomCategoriesJson(null).contains("schemaVersion"));
    }
}
