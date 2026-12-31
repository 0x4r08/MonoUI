package com.monoui.app.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.Test;

public class AppCatalogFilterTest {

    private static AppCatalogFilter.AppRecord app(String pkg, String cls, String label) {
        return new AppCatalogFilter.AppRecord(pkg, cls, label);
    }

    private static List<String> labels(List<AppCatalogFilter.AppRecord> records) {
        List<String> out = new ArrayList<>();
        for (AppCatalogFilter.AppRecord record : records) {
            out.add(record.label);
        }
        return out;
    }

    private static List<String> keys(List<AppCatalogFilter.AppRecord> records) {
        List<String> out = new ArrayList<>();
        for (AppCatalogFilter.AppRecord record : records) {
            out.add(record.componentKey);
        }
        return out;
    }

    @Test
    public void utilityClassCannotBeInstantiated() throws Exception {
        Constructor<AppCatalogFilter> constructor =
            AppCatalogFilter.class.getDeclaredConstructor();
        assertTrue(Modifier.isPrivate(constructor.getModifiers()));
    }

    @Test
    public void appRecordComponentKeyAlwaysMatchesPackageSlashClass() {
        AppCatalogFilter.AppRecord record = app("com.example.app", "com.example.app.Main", "Example");
        assertEquals("com.example.app/com.example.app.Main", record.componentKey);
        assertEquals("com.example.app", record.packageName);
        assertEquals("com.example.app.Main", record.className);
        assertEquals("Example", record.label);
        assertEquals(record, app("com.example.app", "com.example.app.Main", "Renamed"));
        assertEquals(record.hashCode(), app("com.example.app", "com.example.app.Main", "Other").hashCode());

        AppCatalogFilter.AppRecord nullLabel = app("p", "C", null);
        assertEquals("", nullLabel.label);
        assertEquals("p/C", nullLabel.componentKey);
    }

    @Test
    public void sortAlphabeticallyIsCaseInsensitiveAndUsesComponentKeyTieBreaker() {
        AppCatalogFilter.AppRecord zebra = app("z.pkg", "z.Zebra", "zebra");
        AppCatalogFilter.AppRecord alpha = app("a.pkg", "a.Alpha", "Alpha");
        AppCatalogFilter.AppRecord alphaB = app("b.pkg", "b.Alpha", "alpha");
        AppCatalogFilter.AppRecord beta = app("b.pkg", "b.Beta", "beta ");
        List<AppCatalogFilter.AppRecord> input = new ArrayList<>(Arrays.asList(zebra, alphaB, beta, alpha));
        List<AppCatalogFilter.AppRecord> original = new ArrayList<>(input);

        List<AppCatalogFilter.AppRecord> sorted = AppCatalogFilter.sortAlphabetically(input);

        assertEquals(Arrays.asList("a.pkg/a.Alpha", "b.pkg/b.Alpha", "b.pkg/b.Beta", "z.pkg/z.Zebra"),
            keys(sorted));
        assertEquals("Input list must not be mutated", original, input);
        assertTrue(AppCatalogFilter.sortAlphabetically(null).isEmpty());
        assertTrue(AppCatalogFilter.sortAlphabetically(Collections.emptyList()).isEmpty());
    }

    @Test
    public void excludePackageDropsSelfAndLeavesOtherOrderIntact() {
        List<AppCatalogFilter.AppRecord> input = Arrays.asList(
            app("com.android.settings", "com.android.settings.Settings", "Settings"),
            app("com.monoui.app", "com.monoui.app.MainActivity", "MonoUI"),
            app("com.android.chrome", "com.android.chrome.Main", "Chrome"));
        List<AppCatalogFilter.AppRecord> filtered =
            AppCatalogFilter.excludePackage(input, "com.monoui.app");
        assertEquals(Arrays.asList("com.android.settings/com.android.settings.Settings",
            "com.android.chrome/com.android.chrome.Main"), keys(filtered));
        assertEquals(3, AppCatalogFilter.excludePackage(input, null).size());
        assertEquals(3, AppCatalogFilter.excludePackage(input, "").size());
        assertEquals(3, AppCatalogFilter.excludePackage(input, "com.unknown").size());
        assertTrue(AppCatalogFilter.excludePackage(null, "com.monoui.app").isEmpty());
    }

    @Test
    public void emptyOrWhitespaceQueryReturnsAllAppsSorted() {
        List<AppCatalogFilter.AppRecord> apps = new ArrayList<>(Arrays.asList(
            app("p.z", "z", "Zeta"),
            app("p.a", "a", "alpha"),
            app("p.m", "m", "Beta")));
        List<String> expected = Arrays.asList("alpha", "Beta", "Zeta");
        assertEquals(expected, labels(AppCatalogFilter.filterByQuery(apps, null)));
        assertEquals(expected, labels(AppCatalogFilter.filterByQuery(apps, "")));
        assertEquals(expected, labels(AppCatalogFilter.filterByQuery(apps, "   \t  ")));
    }

    @Test
    public void searchRanksPrefixThenWordBoundaryThenSubstringThenAlphabetical() {
        List<AppCatalogFilter.AppRecord> apps = Arrays.asList(
            app("p.mid", "c", "xalpha"),
            app("p.word", "b", "beta Alpha"),
            app("p.prefix", "c", "Alphabet"),
            app("p.prefix", "a", "Alpha"),
            app("p.other", "z", "Zed"));

        List<AppCatalogFilter.AppRecord> results = AppCatalogFilter.filterByQuery(apps, "alpha");
        assertEquals(Arrays.asList(
            "p.prefix/a", "p.prefix/c", "p.word/b", "p.mid/c"), keys(results));

        List<AppCatalogFilter.AppRecord> caseAndSpace =
            AppCatalogFilter.filterByQuery(apps, "   ALPHA  ");
        assertEquals(keys(results), keys(caseAndSpace));

        List<AppCatalogFilter.AppRecord> mid = AppCatalogFilter.filterByQuery(apps, "pha");
        assertEquals(Arrays.asList(
            "p.prefix/a", "p.prefix/c", "p.word/b", "p.mid/c"), keys(mid));

        List<AppCatalogFilter.AppRecord> none = AppCatalogFilter.filterByQuery(apps, "zzzz");
        assertTrue(none.isEmpty());
    }

    @Test
    public void searchTreatsPunctuationAndDigitsAsWordBoundaries() {
        List<AppCatalogFilter.AppRecord> apps = Arrays.asList(
            app("p.1", "c", "Blogo"),
            app("p.2", "b", "My-Go"),
            app("p.3", "a", "Go"),
            app("p.4", "d", "123Go"));
        List<AppCatalogFilter.AppRecord> results = AppCatalogFilter.filterByQuery(apps, "go");
        assertEquals(Arrays.asList("p.3/a", "p.2/b", "p.4/d", "p.1/c"), keys(results));
    }

    @Test
    public void bucketHeaderForHandlesAsciiLettersDigitsSymbolsEmptyAndNull() {
        assertEquals("A", AppCatalogFilter.bucketHeaderFor("alpha"));
        assertEquals("Y", AppCatalogFilter.bucketHeaderFor("YouTube"));
        assertEquals("Z", AppCatalogFilter.bucketHeaderFor("  zed"));
        assertEquals("#", AppCatalogFilter.bucketHeaderFor("1Password"));
        assertEquals("#", AppCatalogFilter.bucketHeaderFor(""));
        assertEquals("#", AppCatalogFilter.bucketHeaderFor("   "));
        assertEquals("#", AppCatalogFilter.bucketHeaderFor(null));
        assertEquals("#", AppCatalogFilter.bucketHeaderFor("!Bang"));
        assertEquals("#", AppCatalogFilter.bucketHeaderFor("\u00e9clair"));
        assertEquals("#", AppCatalogFilter.bucketHeaderFor("\ud83d\ude00Emoji"));
    }

    @Test
    public void normalizeFavoritesDeduplicatesPreservesOrderDropsUninstalledAndCapsAtSix() {
        Set<String> installed = new HashSet<>(Arrays.asList(
            "a", "b", "c", "d", "e", "f", "g"));
        List<String> raw = Arrays.asList(
            "b", "a", "b", null, "", "missing", "c", "a", "d", "e", "f", "g");
        List<String> normalized =
            AppCatalogFilter.normalizeFavorites(raw, installed, 6);
        assertEquals(Arrays.asList("b", "a", "c", "d", "e", "f"), normalized);

        assertEquals(Arrays.asList("a", "b"),
            AppCatalogFilter.normalizeFavorites(
                Arrays.asList("a", "b", "c"), installed, 2));
        assertTrue(AppCatalogFilter.normalizeFavorites(raw, installed, 0).isEmpty());
        assertTrue(AppCatalogFilter.normalizeFavorites(raw, installed, -1).isEmpty());
        assertTrue(AppCatalogFilter.normalizeFavorites(null, installed, 6).isEmpty());
        assertTrue(AppCatalogFilter.normalizeFavorites(raw, null, 6).isEmpty());
    }

    @Test
    public void normalizeFavoritesOnCatalogResultPreservesFavoritesWhenLoadFails() {
        Set<String> installed = new HashSet<>(Arrays.asList("a", "b"));
        List<String> favorites = Arrays.asList("a", "b", "kept");
        List<String> failed = AppCatalogFilter.normalizeFavoritesOnCatalogResult(
            favorites, Collections.emptySet(), false, 6);
        assertEquals(favorites, failed);
        List<String> failedNull = AppCatalogFilter.normalizeFavoritesOnCatalogResult(
            null, Collections.emptySet(), false, 6);
        assertTrue(failedNull.isEmpty());
        List<String> succeeded = AppCatalogFilter.normalizeFavoritesOnCatalogResult(
            favorites, installed, true, 6);
        assertEquals(Arrays.asList("a", "b"), succeeded);
        List<String> succeededCapped = AppCatalogFilter.normalizeFavoritesOnCatalogResult(
            favorites, new HashSet<>(Arrays.asList("a", "b", "kept")), true, 2);
        assertEquals(Arrays.asList("a", "b"), succeededCapped);
    }

    @Test
    public void toggleFavoriteAddsRemovesAndRefusesSeventhItemCleanly() {
        List<String> current = new ArrayList<>(Arrays.asList("a", "b", "c", "d", "e", "f"));
        List<String> original = new ArrayList<>(current);

        AppCatalogFilter.ToggleResult full =
            AppCatalogFilter.toggleFavorite(current, "g", 6);
        assertFalse(full.changed);
        assertTrue(full.full);
        assertEquals(original, full.favorites);
        assertEquals("Original list must not be mutated", original, current);

        AppCatalogFilter.ToggleResult removed =
            AppCatalogFilter.toggleFavorite(current, "c", 6);
        assertTrue(removed.changed);
        assertFalse(removed.full);
        assertEquals(Arrays.asList("a", "b", "d", "e", "f"), removed.favorites);
        assertEquals("Input list must remain unchanged", original, current);

        AppCatalogFilter.ToggleResult added =
            AppCatalogFilter.toggleFavorite(removed.favorites, "g", 6);
        assertTrue(added.changed);
        assertTrue(added.full);
        assertEquals(Arrays.asList("a", "b", "d", "e", "f", "g"), added.favorites);

        AppCatalogFilter.ToggleResult duplicateInput =
            AppCatalogFilter.toggleFavorite(Arrays.asList("a", "a", "b"), "a", 6);
        assertTrue(duplicateInput.changed);
        assertEquals(Arrays.asList("b"), duplicateInput.favorites);

        AppCatalogFilter.ToggleResult nullKey =
            AppCatalogFilter.toggleFavorite(current, null, 6);
        assertFalse(nullKey.changed);
        assertTrue(nullKey.full);
        assertEquals(original, nullKey.favorites);

        AppCatalogFilter.ToggleResult zeroCap =
            AppCatalogFilter.toggleFavorite(Collections.emptyList(), "a", 0);
        assertFalse(zeroCap.changed);
        assertTrue(zeroCap.full);
    }

    @Test
    public void appRecordRejectsMissingIdentityFieldsSafely() {
        AppCatalogFilter.AppRecord record = app(null, null, null);
        assertNotNull(record);
        assertEquals("", record.packageName);
        assertEquals("", record.className);
        assertEquals("", record.label);
        assertEquals("/", record.componentKey);
    }

    @Test
    public void appRecordCarriesCategoryIntWithLegacyDefaultMinusOne() {
        assertEquals(-1, app("p", "c", "Label").categoryInt);
        assertEquals(-1, new AppCatalogFilter.AppRecord("p", "c", "Label", "p/c").categoryInt);
        AppCatalogFilter.AppRecord categorized =
            new AppCatalogFilter.AppRecord("p", "c", "Label", 4);
        assertEquals(4, categorized.categoryInt);
        assertEquals("p/c", categorized.componentKey);
        AppCatalogFilter.AppRecord negative =
            new AppCatalogFilter.AppRecord("p", "c", "Label", -1);
        assertEquals(-1, negative.categoryInt);
        assertEquals(app("p", "c", "Label"), categorized);
    }

    @Test
    public void filterByQueryWithHiddenKeysExcludesHiddenThenRanks() {
        AppCatalogFilter.AppRecord alpha = app("p.hidden", "h", "Alpha");
        AppCatalogFilter.AppRecord alphabet = app("p.visible", "a", "Alphabet");
        AppCatalogFilter.AppRecord beta = app("p.visible", "b", "Beta");
        List<AppCatalogFilter.AppRecord> apps = Arrays.asList(alpha, alphabet, beta);
        Set<String> hidden = new HashSet<>(Collections.singletonList(alpha.componentKey));

        List<AppCatalogFilter.AppRecord> ranked =
            AppCatalogFilter.filterByQuery(apps, "alpha", hidden);
        assertEquals(Collections.singletonList("Alphabet"), labels(ranked));
        assertEquals(Collections.singletonList("p.visible/a"), keys(ranked));

        List<AppCatalogFilter.AppRecord> emptyQuery =
            AppCatalogFilter.filterByQuery(apps, "   ", hidden);
        assertEquals(Arrays.asList("Alphabet", "Beta"), labels(emptyQuery));

        assertEquals(labels(AppCatalogFilter.filterByQuery(apps, "alpha")),
            labels(AppCatalogFilter.filterByQuery(apps, "alpha", null)));
        assertTrue(AppCatalogFilter.filterByQuery(null, "alpha", hidden).isEmpty());
        assertTrue(AppCatalogFilter.filterByQuery(apps, null,
            new HashSet<>(Arrays.asList(alpha.componentKey, alphabet.componentKey,
                beta.componentKey))).isEmpty());
    }

    @Test
    public void filterByCategoryUsesAutoCategorizationOverridesAndExcludesHidden() {
        AppCatalogFilter.AppRecord whatsapp =
            new AppCatalogFilter.AppRecord("com.whatsapp", "com.whatsapp.Main", "WhatsApp");
        AppCatalogFilter.AppRecord zoom =
            new AppCatalogFilter.AppRecord("com.zoom", "com.zoom.Main", "Zoom");
        AppCatalogFilter.AppRecord chrome =
            new AppCatalogFilter.AppRecord("com.android.chrome", "com.android.chrome.Main", "Chrome");
        AppCatalogFilter.AppRecord settings =
            new AppCatalogFilter.AppRecord("com.android.settings", "com.android.settings.Main", "Settings");
        AppCatalogFilter.AppRecord minecraft =
            new AppCatalogFilter.AppRecord("com.mojang.minecraftpe", "com.mojang.minecraftpe.Main",
                "Minecraft", 0);
        AppCatalogFilter.AppRecord custom =
            new AppCatalogFilter.AppRecord("com.fam", "com.fam.Main", "FamApp");
        AppCatalogFilter.AppRecord hiddenComms =
            new AppCatalogFilter.AppRecord("com.hidden", "com.hidden.Main", "Hidden Phone");
        List<AppCatalogFilter.AppRecord> apps = Arrays.asList(
            whatsapp, zoom, chrome, settings, minecraft, custom, hiddenComms);

        Map<String, String> overrides = new HashMap<>();
        overrides.put(custom.componentKey, "custom_work");
        overrides.put(zoom.componentKey, "media");
        Set<String> hidden = new HashSet<>(Collections.singletonList(hiddenComms.componentKey));

        assertEquals(Collections.singletonList("WhatsApp"),
            labels(AppCatalogFilter.filterByCategory(apps, overrides, "communication", hidden)));
        assertEquals(Collections.singletonList("Chrome"),
            labels(AppCatalogFilter.filterByCategory(apps, overrides, "internet", hidden)));
        assertEquals(Collections.singletonList("Minecraft"),
            labels(AppCatalogFilter.filterByCategory(apps, overrides, "games", hidden)));
        assertEquals(Collections.singletonList("Zoom"),
            labels(AppCatalogFilter.filterByCategory(apps, overrides, "media", hidden)));
        assertEquals(Collections.singletonList("Settings"),
            labels(AppCatalogFilter.filterByCategory(apps, overrides, "settings", hidden)));
        assertEquals(Collections.singletonList("FamApp"),
            labels(AppCatalogFilter.filterByCategory(apps, overrides, "custom_work", hidden)));
        assertTrue(AppCatalogFilter.filterByCategory(apps, overrides, "communication", null)
            .contains(hiddenComms));
        assertTrue(AppCatalogFilter.filterByCategory(apps, overrides, "unknown", hidden).isEmpty());
        assertTrue(AppCatalogFilter.filterByCategory(apps, overrides, null, hidden).isEmpty());
        assertTrue(AppCatalogFilter.filterByCategory(apps, overrides, "  ", hidden).isEmpty());
        assertTrue(AppCatalogFilter.filterByCategory(null, overrides, "games", hidden).isEmpty());
    }

    @Test
    public void hiddenFiltersMatchCanonicalAndShorthandComponentKeys() {
        AppCatalogFilter.AppRecord fooCanonical =
            new AppCatalogFilter.AppRecord("com.foo", "com.foo.Main", "Chrome");
        AppCatalogFilter.AppRecord barShorthand =
            new AppCatalogFilter.AppRecord("com.bar", ".Main", "Firefox");
        AppCatalogFilter.AppRecord other =
            new AppCatalogFilter.AppRecord("com.other", "com.other.Main", "Chrome");
        List<AppCatalogFilter.AppRecord> apps = Arrays.asList(fooCanonical, barShorthand, other);

        Set<String> hiddenShorthand = Collections.singleton("com.foo/.Main");
        assertEquals(Arrays.asList("com.other/com.other.Main", "com.bar/.Main"),
            keys(AppCatalogFilter.filterByQuery(apps, "", hiddenShorthand)));
        assertEquals(Arrays.asList("com.other/com.other.Main", "com.bar/.Main"),
            keys(AppCatalogFilter.filterByCategory(apps, null, "internet", hiddenShorthand)));

        Set<String> hiddenCanonical = Collections.singleton("com.bar/com.bar.Main");
        assertEquals(Arrays.asList("com.foo/com.foo.Main", "com.other/com.other.Main"),
            keys(AppCatalogFilter.filterByQuery(apps, "", hiddenCanonical)));
        assertEquals(Arrays.asList("com.foo/com.foo.Main", "com.other/com.other.Main"),
            keys(AppCatalogFilter.filterByCategory(apps, null, "internet", hiddenCanonical)));
    }

    @Test
    public void categoryFilterWorksWithNullOverridesAndAlphabeticalOrder() {
        AppCatalogFilter.AppRecord portal =
            new AppCatalogFilter.AppRecord("com.example.app", "com.example.app.Main", "Example");
        AppCatalogFilter.AppRecord calculator =
            new AppCatalogFilter.AppRecord("com.android.calculator2", "com.android.calculator2.Main",
                "Calculator");
        List<AppCatalogFilter.AppRecord> apps = Arrays.asList(portal, calculator);
        assertEquals(Arrays.asList("Calculator", "Example"),
            labels(AppCatalogFilter.filterByCategory(apps, null, "utilities", null)));
    }
}
