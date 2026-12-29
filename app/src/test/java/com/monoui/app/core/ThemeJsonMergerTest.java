package com.monoui.app.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Test;

public class ThemeJsonMergerTest {

    private static final long TS = 1700000000000L;

    private static final String[] MALFORMED_OR_NON_OBJECT_INPUTS = {
        null,
        "",
        "   ",
        "\t\n ",
        "{broken",
        "{\"a\":",
        "[]",
        "[1,2,3]",
        "\"str\"",
        "123",
        "null",
        "true"
    };

    private static final String[] INVALID_HEX_INPUTS = {
        null,
        "",
        "   ",
        "#FFF",
        "FFF",
        "12345",
        "#1234",
        "1234567",
        "#1234567",
        "ZZZZZZ",
        "#12345G",
        "#1234G6",
        "FF 0000",
        "FF00 AA",
        "##FFFFFF",
        "###FFFFFF",
        "FF00AA#",
        "0xFF00AA",
        "12345678",
        "🎨🎨🎨",
        "#🎨🎨🎨",
        "ＦＦＦＦＦＦ",
        "FF00ÄA",
        "FF00AA\n00"
    };

    // ------------------------------------------------------------------
    // Public constants
    // ------------------------------------------------------------------

    @Test
    public void constantsMatchMotorolaThemeKeyNames() {
        assertEquals("android.theme.customization.system_palette", ThemeJsonMerger.KEY_SYSTEM_PALETTE);
        assertEquals("android.theme.customization.theme_style", ThemeJsonMerger.KEY_THEME_STYLE);
        assertEquals("android.theme.customization.color_source", ThemeJsonMerger.KEY_COLOR_SOURCE);
        assertEquals("_applied_timestamp", ThemeJsonMerger.KEY_TIMESTAMP);
    }

    @Test
    public void utilityClassCannotBeInstantiated() throws Exception {
        Constructor<ThemeJsonMerger> constructor = ThemeJsonMerger.class.getDeclaredConstructor();
        assertTrue("ThemeJsonMerger constructor must be private", Modifier.isPrivate(constructor.getModifiers()));
    }

    // ------------------------------------------------------------------
    // mergeForApi
    // ------------------------------------------------------------------

    @Test
    public void mergeForApi31And32WriteLegacyAccentColorWithoutThemeStyle() throws Exception {
        for (int sdk : new int[] {31, 32}) {
            String existing =
                "{"
                    + "\"android.theme.customization.system_palette\":\"00FF00\","
                    + "\"android.theme.customization.theme_style\":\"VIBRANT\","
                    + "\"android.theme.customization.color_source\":\"user\","
                    + "\"android.theme.customization.font\":\"font_moto_serif\","
                    + "\"samsung_color_palette\":\"keep\","
                    + "\"nothing_dot\":true,"
                    + "\"pixel_nested\":{\"a\":[1,2,null]},"
                    + "\"_applied_timestamp\":1"
                    + "}";
            JSONObject out = new JSONObject(
                ThemeJsonMerger.mergeForApi(existing, "#ff00aa", ThemeStyle.MONOCHROMATIC, TS, sdk));
            assertEquals("FF00AA", out.getString(ThemeJsonMerger.KEY_SYSTEM_PALETTE));
            assertEquals("FF00AA", out.getString(ThemeJsonMerger.KEY_ACCENT_COLOR));
            assertEquals("preset", out.getString(ThemeJsonMerger.KEY_COLOR_SOURCE));
            assertFalse("theme_style must be omitted on API " + sdk, out.has(ThemeJsonMerger.KEY_THEME_STYLE));
            assertEquals(TS, out.getLong(ThemeJsonMerger.KEY_TIMESTAMP));
            assertEquals("font_moto_serif", out.getString("android.theme.customization.font"));
            assertEquals("keep", out.getString("samsung_color_palette"));
            assertTrue(out.getBoolean("nothing_dot"));
            assertEquals(3, out.getJSONObject("pixel_nested").getJSONArray("a").length());
        }
    }

    @Test
    public void mergeForApi33MapsMonochromaticToSpritzAndRemovesLegacyAccent() throws Exception {
        String existing =
            "{"
                + "\"android.theme.customization.accent_color\":\"FF112233\","
                + "\"android.theme.customization.font\":\"keep\","
                + "\"oem_extra\":42"
                + "}";
        JSONObject out = new JSONObject(
            ThemeJsonMerger.mergeForApi(existing, " #abcdef ", ThemeStyle.MONOCHROMATIC, TS, 33));
        assertEquals("ABCDEF", out.getString(ThemeJsonMerger.KEY_SYSTEM_PALETTE));
        assertEquals("SPRITZ", out.getString(ThemeJsonMerger.KEY_THEME_STYLE));
        assertEquals("preset", out.getString(ThemeJsonMerger.KEY_COLOR_SOURCE));
        assertFalse(out.has(ThemeJsonMerger.KEY_ACCENT_COLOR));
        assertEquals(TS, out.getLong(ThemeJsonMerger.KEY_TIMESTAMP));
        assertEquals("keep", out.getString("android.theme.customization.font"));
        assertEquals(42, out.getInt("oem_extra"));

        JSONObject nullStyle = new JSONObject(
            ThemeJsonMerger.mergeForApi(existing, "FFFFFF", null, TS, 33));
        assertEquals("SPRITZ", nullStyle.getString(ThemeJsonMerger.KEY_THEME_STYLE));

        JSONObject vibrant = new JSONObject(
            ThemeJsonMerger.mergeForApi(existing, "FFFFFF", ThemeStyle.VIBRANT, TS, 33));
        assertEquals("VIBRANT", vibrant.getString(ThemeJsonMerger.KEY_THEME_STYLE));
        assertFalse(vibrant.has(ThemeJsonMerger.KEY_ACCENT_COLOR));
    }

    @Test
    public void mergeForApi34Through37WriteNativeMonochromaticAndRemoveLegacyAccent() throws Exception {
        String existing =
            "{"
                + "\"android.theme.customization.accent_color\":\"FF112233\","
                + "\"android.theme.customization.color_source\":\"home\","
                + "\"samsung_key\":\"keep\","
                + "\"pixel_key\":{\"nested\":true},"
                + "\"_applied_timestamp\":1"
                + "}";
        for (int sdk : new int[] {34, 35, 36, 37}) {
            JSONObject out = new JSONObject(
                ThemeJsonMerger.mergeForApi(existing, "#ffffff", ThemeStyle.MONOCHROMATIC, TS, sdk));
            assertEquals("FFFFFF", out.getString(ThemeJsonMerger.KEY_SYSTEM_PALETTE));
            assertEquals("MONOCHROMATIC", out.getString(ThemeJsonMerger.KEY_THEME_STYLE));
            assertEquals("preset", out.getString(ThemeJsonMerger.KEY_COLOR_SOURCE));
            assertFalse("accent_color removed on API " + sdk, out.has(ThemeJsonMerger.KEY_ACCENT_COLOR));
            assertEquals(TS, out.getLong(ThemeJsonMerger.KEY_TIMESTAMP));
            assertEquals("keep", out.getString("samsung_key"));
            assertTrue(out.getJSONObject("pixel_key").getBoolean("nested"));

            JSONObject nullStyle = new JSONObject(
                ThemeJsonMerger.mergeForApi(existing, "ABCDEF", null, TS, sdk));
            assertEquals("MONOCHROMATIC", nullStyle.getString(ThemeJsonMerger.KEY_THEME_STYLE));
        }
        JSONObject slate = new JSONObject(
            ThemeJsonMerger.mergeForApi(existing, "808080", ThemeStyle.SPRITZ, TS, 37));
        assertEquals("SPRITZ", slate.getString(ThemeJsonMerger.KEY_THEME_STYLE));
        assertFalse(slate.has(ThemeJsonMerger.KEY_ACCENT_COLOR));
    }

    @Test
    public void mergeForApiPreservesUnrelatedKeysAndRejectsInvalidHex() throws Exception {
        String existing = "{\"motorola_nested\":{\"x\":[1,true,null]},\"flag\":false}";
        JSONObject out = new JSONObject(
            ThemeJsonMerger.mergeForApi(existing, "123456", ThemeStyle.VIBRANT, TS, 33));
        assertEquals(6, out.length());
        assertEquals(3, out.getJSONObject("motorola_nested").getJSONArray("x").length());
        assertFalse(out.getBoolean("flag"));
        try {
            ThemeJsonMerger.mergeForApi(existing, "ZZZZZZ", ThemeStyle.VIBRANT, TS, 33);
            fail("Expected IllegalArgumentException");
        } catch (IllegalArgumentException expected) {
            // expected
        }
    }

    // ------------------------------------------------------------------
    // Tier-consistent mono detection and Quick Settings tile transitions
    // ------------------------------------------------------------------

    @Test
    public void monoStateDetectionIsTierConsistentOnApi31Through37() throws Exception {
        for (int sdk : new int[] {31, 32}) {
            String mono = ThemeJsonMerger.mergeForApi(
                null, "FFFFFF", ThemeStyle.MONOCHROMATIC, TS, sdk);
            assertTrue("legacy mono sdk=" + sdk,
                ThemeJsonMerger.isMonochromeActiveForApi(mono, sdk, true));
            assertFalse("legacy mono requires explicit mono intent sdk=" + sdk,
                ThemeJsonMerger.isMonochromeActiveForApi(mono, sdk, false));

            String gray = ThemeJsonMerger.mergeForApi(
                null, "808080", ThemeStyle.MONOCHROMATIC, TS, sdk);
            assertTrue("neutral gray legacy mono sdk=" + sdk,
                ThemeJsonMerger.isMonochromeActiveForApi(gray, sdk, true));

            String chromatic = ThemeJsonMerger.mergeForApi(
                null, "FF00AA", ThemeStyle.MONOCHROMATIC, TS, sdk);
            assertFalse("chromatic palette must not report mono active sdk=" + sdk,
                ThemeJsonMerger.isMonochromeActiveForApi(chromatic, sdk, true));

            JSONObject accentMismatch = new JSONObject();
            accentMismatch.put(ThemeJsonMerger.KEY_SYSTEM_PALETTE, "FFFFFF");
            accentMismatch.put(ThemeJsonMerger.KEY_ACCENT_COLOR, "FF0000");
            accentMismatch.put(ThemeJsonMerger.KEY_COLOR_SOURCE, "preset");
            assertFalse("chromatic accent_color must not report mono active sdk=" + sdk,
                ThemeJsonMerger.isMonochromeActiveForApi(
                    accentMismatch.toString(), sdk, true));
        }

        String api33Mono = ThemeJsonMerger.mergeForApi(
            null, "FFFFFF", ThemeStyle.MONOCHROMATIC, TS, 33);
        assertTrue("mapped mono intent on API 33",
            ThemeJsonMerger.isMonochromeActiveForApi(api33Mono, 33, true));
        assertFalse("explicit SPRITZ without mono intent on API 33",
            ThemeJsonMerger.isMonochromeActiveForApi(api33Mono, 33, false));

        String api33ColoredMono = ThemeJsonMerger.mergeForApi(
            null, "FF00AA", ThemeStyle.MONOCHROMATIC, TS, 33);
        assertTrue("mapped mono intent keeps SPRITZ active for colored palette",
            ThemeJsonMerger.isMonochromeActiveForApi(api33ColoredMono, 33, true));

        String api33ExplicitSpritz = ThemeJsonMerger.mergeForApi(
            null, "FFFFFF", ThemeStyle.SPRITZ, TS, 33);
        assertFalse("explicit SPRITZ is inactive",
            ThemeJsonMerger.isMonochromeActiveForApi(api33ExplicitSpritz, 33, false));

        String api33Tonal = ThemeJsonMerger.mergeForApi(
            null, "FFFFFF", ThemeStyle.TONAL_SPOT, TS, 33);
        assertFalse(ThemeJsonMerger.isMonochromeActiveForApi(api33Tonal, 33, true));
        assertFalse(ThemeJsonMerger.isMonochromeActiveForApi(api33Tonal, 33, false));

        JSONObject notPreset = new JSONObject();
        notPreset.put(ThemeJsonMerger.KEY_THEME_STYLE, "SPRITZ");
        notPreset.put(ThemeJsonMerger.KEY_COLOR_SOURCE, "user");
        assertFalse("API 33 mono requires color_source=preset",
            ThemeJsonMerger.isMonochromeActiveForApi(notPreset.toString(), 33, true));

        for (int sdk : new int[] {34, 35, 36, 37}) {
            String mono = ThemeJsonMerger.mergeForApi(
                null, "FFFFFF", ThemeStyle.MONOCHROMATIC, TS, sdk);
            assertTrue("native mono sdk=" + sdk,
                ThemeJsonMerger.isMonochromeActiveForApi(mono, sdk, false));
            String spritz = ThemeJsonMerger.mergeForApi(
                null, "FFFFFF", ThemeStyle.SPRITZ, TS, sdk);
            assertFalse("spritz is not mono sdk=" + sdk,
                ThemeJsonMerger.isMonochromeActiveForApi(spritz, sdk, false));
            assertFalse("mono-intent flag must not override stored style sdk=" + sdk,
                ThemeJsonMerger.isMonochromeActiveForApi(spritz, sdk, true));
        }
        assertFalse(ThemeJsonMerger.isMonochromeActiveForApi(null, 34, true));
        assertFalse(ThemeJsonMerger.isMonochromeActiveForApi("", 34, true));
        assertFalse(ThemeJsonMerger.isMonochromeActiveForApi("{broken", 33, true));
    }

    @Test
    public void monoLegacyToggleWorksReliablyOnApi31And32() {
        for (int sdk : new int[] {31, 32}) {
            String monoJson = ThemeJsonMerger.mergeForApi(
                null, "FFFFFF", ThemeStyle.MONOCHROMATIC, TS, sdk);
            assertTrue("legacy mono on sdk=" + sdk,
                ThemeJsonMerger.isMonochromeActiveForApi(monoJson, sdk, true));
            assertFalse("explicit legacy toggle is required sdk=" + sdk,
                ThemeJsonMerger.isMonochromeActiveForApi(monoJson, sdk, false));

            // Tile OFF on legacy tiers restores default/strips color keys and clears the flag.
            String offJson = ThemeJsonMerger.stripColorKeys(monoJson, TS + 1);
            assertFalse("legacy mono off sdk=" + sdk,
                ThemeJsonMerger.isMonochromeActiveForApi(offJson, sdk, false));
            assertFalse("stripped legacy settings stay inactive even with stale flag sdk=" + sdk,
                ThemeJsonMerger.isMonochromeActiveForApi(offJson, sdk, true));

            // Tile ON reapplies Pure Monochrome white + legacy mono intent.
            String onJson = ThemeJsonMerger.mergeForApi(
                offJson, "FFFFFF", ThemeStyle.MONOCHROMATIC, TS + 2, sdk);
            assertTrue("legacy mono re-enabled sdk=" + sdk,
                ThemeJsonMerger.isMonochromeActiveForApi(onJson, sdk, true));
        }
    }

    @Test
    public void monoTileTargetStylesToggleReliablyOnApi33() throws Exception {
        assertEquals(ThemeStyle.TONAL_SPOT,
            ThemeJsonMerger.resolveMonoTileTargetStyle(true, 33));
        assertEquals(ThemeStyle.MONOCHROMATIC,
            ThemeJsonMerger.resolveMonoTileTargetStyle(false, 33));

        ThemeStyle onTarget = ThemeJsonMerger.resolveMonoTileTargetStyle(false, 33);
        String onJson = ThemeJsonMerger.mergeForApi(
            null, "FFFFFF", onTarget, TS, 33);
        assertTrue("tile ON sets mono intent + stored SPRITZ",
            ThemeJsonMerger.isMonochromeActiveForApi(onJson, 33, true));
        assertFalse("stored SPRITZ alone is explicit non-mono",
            ThemeJsonMerger.isMonochromeActiveForApi(onJson, 33, false));

        ThemeStyle offTarget = ThemeJsonMerger.resolveMonoTileTargetStyle(true, 33);
        String offJson = ThemeJsonMerger.mergeForApi(
            onJson, "FFFFFF", offTarget, TS + 1, 33);
        JSONObject offObject = new JSONObject(offJson);
        assertEquals("TONAL_SPOT", offObject.getString(ThemeJsonMerger.KEY_THEME_STYLE));
        assertFalse(offObject.has(ThemeJsonMerger.KEY_ACCENT_COLOR));
        assertFalse(ThemeJsonMerger.isMonochromeActiveForApi(offJson, 33, false));
        assertFalse("stale intent must not activate TONAL_SPOT",
            ThemeJsonMerger.isMonochromeActiveForApi(offJson, 33, true));

        String reOnJson = ThemeJsonMerger.mergeForApi(
            offJson, "FFFFFF",
            ThemeJsonMerger.resolveMonoTileTargetStyle(false, 33), TS + 2, 33);
        assertTrue(ThemeJsonMerger.isMonochromeActiveForApi(reOnJson, 33, true));
    }

    @Test
    public void monoTileTargetStylesToggleReliablyOnApi34Through37() throws Exception {
        for (int sdk : new int[] {34, 35, 36, 37}) {
            assertEquals("on target sdk=" + sdk, ThemeStyle.MONOCHROMATIC,
                ThemeJsonMerger.resolveMonoTileTargetStyle(false, sdk));
            assertEquals("off target sdk=" + sdk, ThemeStyle.SPRITZ,
                ThemeJsonMerger.resolveMonoTileTargetStyle(true, sdk));

            String onJson = ThemeJsonMerger.mergeForApi(
                null, "FFFFFF",
                ThemeJsonMerger.resolveMonoTileTargetStyle(false, sdk), TS, sdk);
            assertEquals("MONOCHROMATIC",
                new JSONObject(onJson).getString(ThemeJsonMerger.KEY_THEME_STYLE));
            assertTrue(ThemeJsonMerger.isMonochromeActiveForApi(onJson, sdk, false));

            String offJson = ThemeJsonMerger.mergeForApi(
                onJson, "FFFFFF",
                ThemeJsonMerger.resolveMonoTileTargetStyle(true, sdk), TS + 1, sdk);
            assertEquals("SPRITZ",
                new JSONObject(offJson).getString(ThemeJsonMerger.KEY_THEME_STYLE));
            assertFalse(ThemeJsonMerger.isMonochromeActiveForApi(offJson, sdk, false));
            assertFalse(ThemeJsonMerger.isMonochromeActiveForApi(offJson, sdk, true));

            String reOnJson = ThemeJsonMerger.mergeForApi(
                offJson, "FFFFFF",
                ThemeJsonMerger.resolveMonoTileTargetStyle(false, sdk), TS + 2, sdk);
            assertTrue(ThemeJsonMerger.isMonochromeActiveForApi(reOnJson, sdk, false));
        }
    }

    @Test
    public void isNeutralGrayHexAcceptsOnlyEqualChannelHex() {
        assertTrue(ThemeJsonMerger.isNeutralGrayHex("FFFFFF"));
        assertTrue(ThemeJsonMerger.isNeutralGrayHex("#ffffff"));
        assertTrue(ThemeJsonMerger.isNeutralGrayHex("000000"));
        assertTrue(ThemeJsonMerger.isNeutralGrayHex("1A1A1A"));
        assertTrue(ThemeJsonMerger.isNeutralGrayHex("808080"));
        assertFalse(ThemeJsonMerger.isNeutralGrayHex("FF00AA"));
        assertFalse(ThemeJsonMerger.isNeutralGrayHex("FFFFFE"));
        assertFalse(ThemeJsonMerger.isNeutralGrayHex("123456"));
        assertFalse(ThemeJsonMerger.isNeutralGrayHex("GGGGGG"));
        assertFalse(ThemeJsonMerger.isNeutralGrayHex(null));
        assertFalse(ThemeJsonMerger.isNeutralGrayHex(""));
    }

    // ------------------------------------------------------------------
    // normalizeHex
    // ------------------------------------------------------------------

    @Test
    public void normalizeHex_acceptsValidInputsAndCanonicalizesThem() {
        assertEquals("FF00AA", ThemeJsonMerger.normalizeHex("#ff00aa"));
        assertEquals("00FF00", ThemeJsonMerger.normalizeHex(" 00ff00 "));
        assertEquals("FFFFFF", ThemeJsonMerger.normalizeHex("FFFFFF"));
        assertEquals("ABCDEF", ThemeJsonMerger.normalizeHex("  #AbCdEf  "));
        assertEquals("000000", ThemeJsonMerger.normalizeHex("000000"));
        assertEquals("A1B2C3", ThemeJsonMerger.normalizeHex("a1b2c3"));
        assertEquals("0F1E2D", ThemeJsonMerger.normalizeHex("#0f1e2d"));
        assertEquals("DEADBE", ThemeJsonMerger.normalizeHex("\tDEADBE\n"));
    }

    @Test
    public void normalizeHex_rejectsEveryMalformedInput() {
        for (String candidate : INVALID_HEX_INPUTS) {
            assertInvalidHex(candidate);
        }
    }

    @Test
    public void normalizeHex_neverAcceptsShortenedOrPaddedForms() {
        assertInvalidHex("#FFFFFFF");
        assertInvalidHex("#FFFFF");
        assertInvalidHex("FFFFFFF");
        assertInvalidHex("FFFFF");
        assertInvalidHex(" # FFFFF ");
        assertInvalidHex("ffffff\u0000");
    }

    // ------------------------------------------------------------------
    // merge
    // ------------------------------------------------------------------

    @Test
    public void merge_preservesUnrelatedMotorolaKeysNestedObjectsNumbersAndBooleans() throws Exception {
        String existing =
            "{"
                + "\"android.theme.customization.system_palette\":\"123456\","
                + "\"android.theme.customization.theme_style\":\"VIBRANT\","
                + "\"android.theme.customization.color_source\":\"home\","
                + "\"android.theme.customization.accent_color\":\"FF112233\","
                + "\"android.theme.customization.font\":\"font_moto_serif\","
                + "\"android.theme.customization.adaptive_icon_shape\":\"1\","
                + "\"motorola_grid\":{"
                + "\"columns\":5,\"rows\":6,\"ratio\":1.5,\"enabled\":true,\"hidden\":false,"
                + "\"nothing\":null,\"labels\":[\"a\",\"b\",null,7,\"с\"]"
                + "},"
                + "\"motorola_nested\":{\"deep\":{\"level\":2,\"flag\":false,\"list\":[1.25,3]}},"
                + "\"_applied_timestamp\":42"
                + "}";
        JSONObject original = new JSONObject(existing);
        int originalKeyCount = original.length();

        String merged = ThemeJsonMerger.merge(existing, "#ff00aa", ThemeStyle.SPRITZ, TS);
        JSONObject out = new JSONObject(merged);

        assertEquals(originalKeyCount, out.length());
        assertEquals("FF00AA", out.getString(ThemeJsonMerger.KEY_SYSTEM_PALETTE));
        assertEquals("SPRITZ", out.getString(ThemeJsonMerger.KEY_THEME_STYLE));
        assertEquals("preset", out.getString(ThemeJsonMerger.KEY_COLOR_SOURCE));
        assertEquals(TS, out.getLong(ThemeJsonMerger.KEY_TIMESTAMP));

        for (String key : keysOf(original)) {
            if (isManagedKey(key)) {
                continue;
            }
            assertTrue("Missing preserved key: " + key, out.has(key));
            assertValuePreserved(key, original.get(key), out);
        }

        JSONObject grid = out.getJSONObject("motorola_grid");
        assertEquals(5, grid.getInt("columns"));
        assertEquals(6, grid.getInt("rows"));
        assertEquals(1.5, grid.getDouble("ratio"), 0.0);
        assertTrue(grid.getBoolean("enabled"));
        assertFalse(grid.getBoolean("hidden"));
        assertTrue(grid.isNull("nothing"));
        JSONArray labels = grid.getJSONArray("labels");
        assertEquals(5, labels.length());
        assertEquals("a", labels.getString(0));
        assertEquals("b", labels.getString(1));
        assertTrue(labels.isNull(2));
        assertEquals(7, labels.getInt(3));
        assertEquals("с", labels.getString(4));

        JSONObject deep = out.getJSONObject("motorola_nested").getJSONObject("deep");
        assertEquals(2, deep.getInt("level"));
        assertFalse(deep.getBoolean("flag"));
        JSONArray list = deep.getJSONArray("list");
        assertEquals(1.25, list.getDouble(0), 0.0);
        assertEquals(3, list.getInt(1));
        assertEquals("font_moto_serif", out.getString("android.theme.customization.font"));
        assertEquals("FF112233", out.getString("android.theme.customization.accent_color"));
        assertEquals("1", out.getString("android.theme.customization.adaptive_icon_shape"));
    }

    @Test
    public void merge_overwritesAllManagedKeysAndTreatsNullStyleAsMonochromatic() throws Exception {
        String existing =
            "{"
                + "\"android.theme.customization.system_palette\":\"00FF00\","
                + "\"android.theme.customization.theme_style\":\"EXPRESSIVE\","
                + "\"android.theme.customization.color_source\":\"user\","
                + "\"_applied_timestamp\":1,"
                + "\"font\":\"keep\""
                + "}";

        JSONObject out = new JSONObject(ThemeJsonMerger.merge(existing, "  #abcdef ", null, 123L));

        assertEquals("ABCDEF", out.getString(ThemeJsonMerger.KEY_SYSTEM_PALETTE));
        assertEquals("MONOCHROMATIC", out.getString(ThemeJsonMerger.KEY_THEME_STYLE));
        assertEquals("preset", out.getString(ThemeJsonMerger.KEY_COLOR_SOURCE));
        assertEquals(123L, out.getLong(ThemeJsonMerger.KEY_TIMESTAMP));
        assertEquals("keep", out.getString("font"));
        assertEquals(5, out.length());
    }

    @Test
    public void merge_preservesUnrelatedKeysWhenManagedKeysWereJsonNull() throws Exception {
        String existing =
            "{"
                + "\"android.theme.customization.system_palette\":null,"
                + "\"android.theme.customization.theme_style\":null,"
                + "\"android.theme.customization.color_source\":null,"
                + "\"_applied_timestamp\":null,"
                + "\"android.theme.customization.font\":\"font_moto\","
                + "\"nested\":{\"ok\":true}"
                + "}";

        JSONObject out = new JSONObject(ThemeJsonMerger.merge(existing, "FFFFFF", ThemeStyle.TONAL_SPOT, 0L));

        assertEquals("FFFFFF", out.getString(ThemeJsonMerger.KEY_SYSTEM_PALETTE));
        assertEquals("TONAL_SPOT", out.getString(ThemeJsonMerger.KEY_THEME_STYLE));
        assertEquals("preset", out.getString(ThemeJsonMerger.KEY_COLOR_SOURCE));
        assertEquals(0L, out.getLong(ThemeJsonMerger.KEY_TIMESTAMP));
        assertEquals("font_moto", out.getString("android.theme.customization.font"));
        assertTrue(out.getJSONObject("nested").getBoolean("ok"));
        assertEquals(6, out.length());
    }

    @Test
    public void merge_isFaultTolerantOnNullBlankMalformedAndNonObjectJson() throws Exception {
        for (String input : MALFORMED_OR_NON_OBJECT_INPUTS) {
            String merged = ThemeJsonMerger.merge(input, "00ff00", ThemeStyle.VIBRANT, TS);
            JSONObject out = new JSONObject(merged);
            assertEquals("Unexpected key count for input: " + input, 4, out.length());
            assertEquals("00FF00", out.getString(ThemeJsonMerger.KEY_SYSTEM_PALETTE));
            assertEquals("VIBRANT", out.getString(ThemeJsonMerger.KEY_THEME_STYLE));
            assertEquals("preset", out.getString(ThemeJsonMerger.KEY_COLOR_SOURCE));
            assertEquals(TS, out.getLong(ThemeJsonMerger.KEY_TIMESTAMP));
        }
    }

    @Test
    public void merge_handlesEmptyJsonObjectAndLongTimestamps() throws Exception {
        JSONObject out = new JSONObject(ThemeJsonMerger.merge("{}", "#000000", ThemeStyle.EXPRESSIVE, 4102444800000L));
        assertEquals("000000", out.getString(ThemeJsonMerger.KEY_SYSTEM_PALETTE));
        assertEquals("EXPRESSIVE", out.getString(ThemeJsonMerger.KEY_THEME_STYLE));
        assertEquals("preset", out.getString(ThemeJsonMerger.KEY_COLOR_SOURCE));
        assertEquals(4102444800000L, out.getLong(ThemeJsonMerger.KEY_TIMESTAMP));
    }

    @Test
    public void merge_rejectsInvalidHexAndProducesNoResult() {
        String validExisting = "{\"android.theme.customization.font\":\"font_moto\"}";
        for (String candidate : INVALID_HEX_INPUTS) {
            assertMergeRejectsInvalidHex(validExisting, candidate, ThemeStyle.SPRITZ);
            assertMergeRejectsInvalidHex(null, candidate, ThemeStyle.SPRITZ);
            assertMergeRejectsInvalidHex("{broken", candidate, null);
        }
    }

    @Test
    public void merge_resultRoundTripsThroughExtractors() throws Exception {
        String merged = ThemeJsonMerger.merge(null, "#ff00aa", ThemeStyle.TONAL_SPOT, TS);
        assertEquals("FF00AA", ThemeJsonMerger.extractPalette(merged));
        assertEquals(ThemeStyle.TONAL_SPOT, ThemeJsonMerger.extractStyle(merged));

        String second = ThemeJsonMerger.merge(merged, "00ff00", ThemeStyle.SPRITZ, TS + 1);
        assertEquals("00FF00", ThemeJsonMerger.extractPalette(second));
        assertEquals(ThemeStyle.SPRITZ, ThemeJsonMerger.extractStyle(second));
        assertEquals("preset", new JSONObject(second).getString(ThemeJsonMerger.KEY_COLOR_SOURCE));
    }

    // ------------------------------------------------------------------
    // stripColorKeys
    // ------------------------------------------------------------------

    @Test
    public void stripColorKeys_removesAllColorKeysIncludingAccentColorAndUpdatesTimestamp() throws Exception {
        String existing =
            "{"
                + "\"android.theme.customization.system_palette\":\"FF00AA\","
                + "\"android.theme.customization.theme_style\":\"SPRITZ\","
                + "\"android.theme.customization.color_source\":\"preset\","
                + "\"android.theme.customization.accent_color\":\"FF112233\","
                + "\"android.theme.customization.font\":\"font_moto_serif\","
                + "\"android.theme.customization.adaptive_icon_shape\":\"1\","
                + "\"motorola_grid\":{\"columns\":5,\"rows\":6,\"enabled\":true,\"ratio\":1.5,\"none\":null},"
                + "\"_applied_timestamp\":42"
                + "}";
        JSONObject original = new JSONObject(existing);

        String stripped = ThemeJsonMerger.stripColorKeys(existing, TS);
        JSONObject out = new JSONObject(stripped);

        assertFalse(out.has(ThemeJsonMerger.KEY_SYSTEM_PALETTE));
        assertFalse(out.has(ThemeJsonMerger.KEY_THEME_STYLE));
        assertFalse(out.has(ThemeJsonMerger.KEY_COLOR_SOURCE));
        assertFalse(out.has(ThemeJsonMerger.KEY_ACCENT_COLOR));
        assertEquals(original.length() - 4, out.length());
        assertEquals(TS, out.getLong(ThemeJsonMerger.KEY_TIMESTAMP));

        for (String key : keysOf(original)) {
            if (isManagedKey(key)) {
                continue;
            }
            assertTrue("Missing preserved key: " + key, out.has(key));
            assertValuePreserved(key, original.get(key), out);
        }

        JSONObject grid = out.getJSONObject("motorola_grid");
        assertEquals(5, grid.getInt("columns"));
        assertEquals(6, grid.getInt("rows"));
        assertTrue(grid.getBoolean("enabled"));
        assertEquals(1.5, grid.getDouble("ratio"), 0.0);
        assertTrue(grid.isNull("none"));
        assertEquals("font_moto_serif", out.getString("android.theme.customization.font"));
    }

    @Test
    public void stripColorKeys_addsTimestampWhenItWasMissing() throws Exception {
        JSONObject out = new JSONObject(ThemeJsonMerger.stripColorKeys("{\"motorola_font\":\"x\",\"enabled\":false}", 555L));
        assertEquals("x", out.getString("motorola_font"));
        assertFalse(out.getBoolean("enabled"));
        assertEquals(555L, out.getLong(ThemeJsonMerger.KEY_TIMESTAMP));
        assertEquals(3, out.length());
    }

    @Test
    public void stripColorKeys_removesJsonNullColorKeysWithoutTouchingNullUnrelatedKeys() throws Exception {
        String existing =
            "{"
                + "\"android.theme.customization.system_palette\":null,"
                + "\"android.theme.customization.theme_style\":null,"
                + "\"android.theme.customization.color_source\":null,"
                + "\"android.theme.customization.font\":null,"
                + "\"nested\":{\"a\":1},"
                + "\"flag\":true"
                + "}";
        JSONObject out = new JSONObject(ThemeJsonMerger.stripColorKeys(existing, TS));
        assertFalse(out.has(ThemeJsonMerger.KEY_SYSTEM_PALETTE));
        assertFalse(out.has(ThemeJsonMerger.KEY_THEME_STYLE));
        assertFalse(out.has(ThemeJsonMerger.KEY_COLOR_SOURCE));
        assertTrue(out.has("android.theme.customization.font"));
        assertTrue(out.isNull("android.theme.customization.font"));
        assertEquals(1, out.getJSONObject("nested").getInt("a"));
        assertTrue(out.getBoolean("flag"));
        assertEquals(TS, out.getLong(ThemeJsonMerger.KEY_TIMESTAMP));
    }

    @Test
    public void stripColorKeys_isFaultTolerantOnNullBlankMalformedAndNonObjectJson() throws Exception {
        for (String input : MALFORMED_OR_NON_OBJECT_INPUTS) {
            String stripped = ThemeJsonMerger.stripColorKeys(input, TS);
            JSONObject out = new JSONObject(stripped);
            assertEquals("Unexpected key count for input: " + input, 1, out.length());
            assertEquals(TS, out.getLong(ThemeJsonMerger.KEY_TIMESTAMP));
        }
    }

    // ------------------------------------------------------------------
    // restoreBackup
    // ------------------------------------------------------------------

    @Test
    public void restoreBackup_preservesEveryBackupKeyVerbatimAndBumpsTimestamp() throws Exception {
        String backup =
            "{"
                + "\"android.theme.customization.system_palette\":\"0F0F0F\","
                + "\"android.theme.customization.theme_style\":\"tonal_spot\","
                + "\"android.theme.customization.color_source\":\"user\","
                + "\"_applied_timestamp\":7,"
                + "\"android.theme.customization.font\":\"font_moto\","
                + "\"android.theme.customization.adaptive_icon_shape\":\"2\","
                + "\"nested\":{\"x\":[true,1.25,null,\"héllo 🎨\"]},"
                + "\"flag\":false,"
                + "\"ratio\":-2.5"
                + "}";
        JSONObject original = new JSONObject(backup);

        JSONObject out = new JSONObject(ThemeJsonMerger.restoreBackup(backup, TS));

        assertEquals(original.length(), out.length());
        assertEquals(TS, out.getLong(ThemeJsonMerger.KEY_TIMESTAMP));
        for (String key : keysOf(original)) {
            if (ThemeJsonMerger.KEY_TIMESTAMP.equals(key)) {
                continue;
            }
            assertTrue("Missing restored key: " + key, out.has(key));
            assertValuePreserved(key, original.get(key), out);
        }
        assertEquals("tonal_spot", out.getString(ThemeJsonMerger.KEY_THEME_STYLE));
        assertEquals("0F0F0F", out.getString(ThemeJsonMerger.KEY_SYSTEM_PALETTE));
        assertEquals("user", out.getString(ThemeJsonMerger.KEY_COLOR_SOURCE));
        assertEquals("font_moto", out.getString("android.theme.customization.font"));
    }

    @Test
    public void restoreBackup_addsTimestampWhenAbsent() throws Exception {
        JSONObject out = new JSONObject(ThemeJsonMerger.restoreBackup("{\"android.theme.customization.font\":\"f\"}", 999L));
        assertEquals("f", out.getString("android.theme.customization.font"));
        assertEquals(999L, out.getLong(ThemeJsonMerger.KEY_TIMESTAMP));
        assertEquals(2, out.length());
    }

    @Test
    public void restoreBackup_isFaultTolerantOnNullBlankMalformedAndNonObjectJson() throws Exception {
        for (String input : MALFORMED_OR_NON_OBJECT_INPUTS) {
            String restored = ThemeJsonMerger.restoreBackup(input, TS);
            JSONObject out = new JSONObject(restored);
            assertEquals("Unexpected key count for input: " + input, 1, out.length());
            assertEquals(TS, out.getLong(ThemeJsonMerger.KEY_TIMESTAMP));
        }
    }

    // ------------------------------------------------------------------
    // extractStyle
    // ------------------------------------------------------------------

    @Test
    public void extractStyle_readsKnownStylesCaseInsensitivelyAndTrimmed() throws Exception {
        assertEquals(ThemeStyle.MONOCHROMATIC, extractStyleWithValue("MONOCHROMATIC"));
        assertEquals(ThemeStyle.SPRITZ, extractStyleWithValue("SPRITZ"));
        assertEquals(ThemeStyle.TONAL_SPOT, extractStyleWithValue("TONAL_SPOT"));
        assertEquals(ThemeStyle.VIBRANT, extractStyleWithValue("VIBRANT"));
        assertEquals(ThemeStyle.EXPRESSIVE, extractStyleWithValue("EXPRESSIVE"));
        assertEquals(ThemeStyle.TONAL_SPOT, extractStyleWithValue("tonal_spot"));
        assertEquals(ThemeStyle.SPRITZ, extractStyleWithValue("  spritz  "));
        assertEquals(ThemeStyle.VIBRANT, extractStyleWithValue("vibrant"));
        assertEquals(ThemeStyle.EXPRESSIVE, extractStyleWithValue("ExPrEsSiVe"));
        assertEquals(ThemeStyle.MONOCHROMATIC, extractStyleWithValue("  monochromatic "));
    }

    @Test
    public void extractStyle_defaultsToMonochromaticOnMissingUnknownNullAndOddValues() {
        String[] inputs = {
            null,
            "",
            "   ",
            "{broken",
            "{\"theme_style\":",
            "[]",
            "[1,2]",
            "\"MONOCHROMATIC\"",
            "123",
            "null",
            "{}",
            "{\"android.theme.customization.font\":\"font_moto\"}",
            "{\"theme_style\":\"NEON\"}",
            "{\"theme_style\":\"MONOCHROMATIC_EXTRA\"}",
            "{\"theme_style\":\"MONO\"}",
            "{\"theme_style\":null}",
            "{\"theme_style\":5}",
            "{\"theme_style\":true}",
            "{\"theme_style\":{\"nested\":\"VIBRANT\"}}",
            "{\"theme_style\":[\"SPRITZ\"]}",
            "{\"other_theme_style\":\"VIBRANT\"}"
        };
        for (String input : inputs) {
            assertEquals("Unexpected style for input: " + input, ThemeStyle.MONOCHROMATIC, ThemeJsonMerger.extractStyle(input));
        }
    }

    // ------------------------------------------------------------------
    // extractPalette
    // ------------------------------------------------------------------

    @Test
    public void extractPalette_normalizesValidHexValues() throws Exception {
        assertEquals("AABBCC", extractPaletteWithValue("aabbcc"));
        assertEquals("DDEEFF", extractPaletteWithValue("#ddeeff"));
        assertEquals("112233", extractPaletteWithValue("  112233 "));
        assertEquals("000000", extractPaletteWithValue("#000000"));
        assertEquals("FFFFFF", extractPaletteWithValue("ffffff"));
        assertEquals("0F1E2D", extractPaletteWithValue("  #0f1e2d  "));
    }

    @Test
    public void extractPalette_defaultsToWhiteOnMissingInvalidNullAndMalformedInputs() {
        String[] inputs = {
            null,
            "",
            "   ",
            "{broken",
            "{\"system_palette\":",
            "[]",
            "[1,2]",
            "\"FFFFFF\"",
            "123",
            "null",
            "{}",
            "{\"android.theme.customization.font\":\"font_moto\"}",
            "{\"android.theme.customization.system_palette\":null}",
            "{\"android.theme.customization.system_palette\":\"GGGGGG\"}",
            "{\"android.theme.customization.system_palette\":\"#FFF\"}",
            "{\"android.theme.customization.system_palette\":\"##FFFFFF\"}",
            "{\"android.theme.customization.system_palette\":\"\"}",
            "{\"android.theme.customization.system_palette\":123456}",
            "{\"android.theme.customization.system_palette\":{\"r\":1}}",
            "{\"android.theme.customization.system_palette\":[\"FFFFFF\"]}",
            "{\"other_palette\":\"123456\"}"
        };
        for (String input : inputs) {
            assertEquals("Unexpected palette for input: " + input, "FFFFFF", ThemeJsonMerger.extractPalette(input));
        }
    }

    // ------------------------------------------------------------------
    // ThemeStyle.fromString
    // ------------------------------------------------------------------

    @Test
    public void themeStyle_fromStringIsNullSafeTrimmedCaseInsensitiveAndAllowlisted() {
        assertEquals(ThemeStyle.MONOCHROMATIC, ThemeStyle.fromString(null));
        assertEquals(ThemeStyle.MONOCHROMATIC, ThemeStyle.fromString(""));
        assertEquals(ThemeStyle.MONOCHROMATIC, ThemeStyle.fromString("   "));
        assertEquals(ThemeStyle.MONOCHROMATIC, ThemeStyle.fromString("NEON"));
        assertEquals(ThemeStyle.MONOCHROMATIC, ThemeStyle.fromString("mono"));
        assertEquals(ThemeStyle.MONOCHROMATIC, ThemeStyle.fromString("🎨"));
        assertEquals(ThemeStyle.MONOCHROMATIC, ThemeStyle.fromString("MONOCHROMATIC_EXTRA"));

        for (ThemeStyle style : ThemeStyle.values()) {
            assertEquals(style, ThemeStyle.fromString(style.name()));
            assertEquals(style, ThemeStyle.fromString(style.name().toLowerCase(Locale.US)));
            assertEquals(style, ThemeStyle.fromString("  " + style.name() + "  "));
        }
    }

    @Test
    public void themeStyleAndNormalizeHex_areIndependentOfDefaultLocale() {
        Locale original = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            assertEquals(ThemeStyle.SPRITZ, ThemeStyle.fromString("spritz"));
            assertEquals(ThemeStyle.VIBRANT, ThemeStyle.fromString("vibrant"));
            assertEquals(ThemeStyle.MONOCHROMATIC, ThemeStyle.fromString("monochromatic"));
            assertEquals("FF00AA", ThemeJsonMerger.normalizeHex("ff00aa"));
            assertEquals("ABCDEF", ThemeJsonMerger.normalizeHex("#abcdef"));
        } finally {
            Locale.setDefault(original);
        }
    }

    @Test
    public void themeStyle_allowlistContainsExactlyTheFiveSupportedStyles() {
        ThemeStyle[] values = ThemeStyle.values();
        assertEquals(5, values.length);
        assertEquals("MONOCHROMATIC", values[0].name());
        assertEquals("SPRITZ", values[1].name());
        assertEquals("TONAL_SPOT", values[2].name());
        assertEquals("VIBRANT", values[3].name());
        assertEquals("EXPRESSIVE", values[4].name());
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private static boolean isManagedKey(String key) {
        return ThemeJsonMerger.KEY_SYSTEM_PALETTE.equals(key)
            || ThemeJsonMerger.KEY_THEME_STYLE.equals(key)
            || ThemeJsonMerger.KEY_COLOR_SOURCE.equals(key)
            || ThemeJsonMerger.KEY_ACCENT_COLOR.equals(key)
            || ThemeJsonMerger.KEY_TIMESTAMP.equals(key);
    }

    private static void assertValuePreserved(String key, Object expected, JSONObject actual) throws JSONException {
        if (expected == JSONObject.NULL) {
            assertTrue("Expected JSON null for key: " + key, actual.isNull(key));
            return;
        }
        assertTrue("Value changed for key: " + key, jsonEquals(expected, actual.get(key)));
    }

    private static List<String> keysOf(JSONObject object) {
        List<String> keys = new ArrayList<>();
        Iterator<String> iterator = object.keys();
        while (iterator.hasNext()) {
            keys.add(iterator.next());
        }
        return keys;
    }

    private static boolean jsonEquals(Object expected, Object actual) {
        if (expected == JSONObject.NULL || actual == JSONObject.NULL) {
            return expected == JSONObject.NULL && actual == JSONObject.NULL;
        }
        if (expected instanceof JSONObject && actual instanceof JSONObject) {
            JSONObject expectedObject = (JSONObject) expected;
            JSONObject actualObject = (JSONObject) actual;
            if (expectedObject.length() != actualObject.length()) {
                return false;
            }
            for (String key : keysOf(expectedObject)) {
                if (!actualObject.has(key)) {
                    return false;
                }
                try {
                    if (!jsonEquals(expectedObject.get(key), actualObject.get(key))) {
                        return false;
                    }
                } catch (JSONException e) {
                    return false;
                }
            }
            return true;
        }
        if (expected instanceof JSONArray && actual instanceof JSONArray) {
            JSONArray expectedArray = (JSONArray) expected;
            JSONArray actualArray = (JSONArray) actual;
            if (expectedArray.length() != actualArray.length()) {
                return false;
            }
            for (int i = 0; i < expectedArray.length(); i++) {
                try {
                    if (!jsonEquals(expectedArray.get(i), actualArray.get(i))) {
                        return false;
                    }
                } catch (JSONException e) {
                    return false;
                }
            }
            return true;
        }
        return expected == null ? actual == null : expected.equals(actual);
    }

    private static ThemeStyle extractStyleWithValue(String value) throws JSONException {
        return ThemeJsonMerger.extractStyle(new JSONObject().put(ThemeJsonMerger.KEY_THEME_STYLE, value).toString());
    }

    private static String extractPaletteWithValue(String value) throws JSONException {
        return ThemeJsonMerger.extractPalette(new JSONObject().put(ThemeJsonMerger.KEY_SYSTEM_PALETTE, value).toString());
    }

    private static void assertInvalidHex(String candidate) {
        try {
            String result = ThemeJsonMerger.normalizeHex(candidate);
            fail("Expected IllegalArgumentException for hex [" + candidate + "] but got [" + result + "]");
        } catch (IllegalArgumentException expected) {
            // expected
        }
    }

    private static void assertMergeRejectsInvalidHex(String existingJson, String candidate, ThemeStyle style) {
        try {
            String result = ThemeJsonMerger.merge(existingJson, candidate, style, TS);
            fail("Expected IllegalArgumentException for hex [" + candidate + "] but merge returned [" + result + "]");
        } catch (IllegalArgumentException expected) {
            // expected
        }
    }
}
