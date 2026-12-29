package com.monoui.app.core;

import java.util.Locale;
import java.util.regex.Pattern;

import org.json.JSONException;
import org.json.JSONObject;

/**
 * Pure JVM JSON manipulation for the universal SystemUI theme customization setting
 * (theme_customization_overlay_packages) across Android 12-17 and OEM skins.
 * Preserves every unrelated key while writing only the MonoUI-managed keys.
 */
public final class ThemeJsonMerger {

    public static final String KEY_SYSTEM_PALETTE = "android.theme.customization.system_palette";
    public static final String KEY_ACCENT_COLOR = "android.theme.customization.accent_color";
    public static final String KEY_THEME_STYLE = "android.theme.customization.theme_style";
    public static final String KEY_COLOR_SOURCE = "android.theme.customization.color_source";
    public static final String KEY_TIMESTAMP = "_applied_timestamp";

    private static final String COLOR_SOURCE_PRESET = "preset";
    private static final String DEFAULT_HEX = "FFFFFF";
    private static final Pattern HEX_PATTERN = Pattern.compile("^[0-9A-F]{6}$");

    private ThemeJsonMerger() {
    }

    /**
     * Trims, strips a single leading '#', uppercases, and validates strictly as 6 hex digits.
     *
     * @throws IllegalArgumentException if the input is null or not a valid 6-digit hex color
     */
    public static String normalizeHex(String rawHex) {
        if (rawHex == null) {
            throw new IllegalArgumentException("Hex color must not be null");
        }
        String trimmed = trimWhitespace(rawHex);
        String candidate = trimmed.startsWith("#") ? trimmed.substring(1) : trimmed;
        String normalized = candidate.toUpperCase(Locale.US);
        if (!HEX_PATTERN.matcher(normalized).matches()) {
            throw new IllegalArgumentException("Invalid hex color: " + rawHex);
        }
        return normalized;
    }

    /**
     * Merges the MonoUI palette, style, color source, and timestamp into the existing JSON object,
     * preserving all unrelated keys. Invalid hex is rejected before any JSON is produced.
     */
    public static String merge(String existingJson, String hexColor, ThemeStyle style, long timestampMillis) {
        String normalizedHex = normalizeHex(hexColor);
        ThemeStyle safeStyle = style != null ? style : ThemeStyle.MONOCHROMATIC;
        JSONObject root = parseObject(existingJson);
        try {
            root.put(KEY_SYSTEM_PALETTE, normalizedHex);
            root.put(KEY_THEME_STYLE, safeStyle.name());
            root.put(KEY_COLOR_SOURCE, COLOR_SOURCE_PRESET);
        } catch (JSONException e) {
            throw new IllegalStateException("Failed to write theme color keys", e);
        }
        putTimestamp(root, timestampMillis);
        return root.toString();
    }

    /**
     * API-aware merge for Android 12-17:
     * API 31-32 write legacy accent_color and omit theme_style;
     * API 33 writes theme_style with MONOCHROMATIC mapped to SPRITZ;
     * API 34+ write native MONOCHROMATIC and remove legacy accent_color.
     * Unknown/unrelated OEM keys are always preserved.
     */
    public static String mergeForApi(String existingJson, String hexColor, ThemeStyle style,
            long timestampMillis, int sdkInt) {
        String normalizedHex = normalizeHex(hexColor);
        JSONObject root = parseObject(existingJson);
        try {
            root.put(KEY_SYSTEM_PALETTE, normalizedHex);
            root.put(KEY_COLOR_SOURCE, COLOR_SOURCE_PRESET);
            if (ApiCapabilities.requiresLegacyAccentKey(sdkInt)) {
                root.put(KEY_ACCENT_COLOR, normalizedHex);
                root.remove(KEY_THEME_STYLE);
            } else {
                ThemeStyle effective = ApiCapabilities.resolveEffectiveStyle(style, sdkInt);
                root.put(KEY_THEME_STYLE, effective.name());
                root.remove(KEY_ACCENT_COLOR);
            }
        } catch (JSONException e) {
            throw new IllegalStateException("Failed to write theme color keys", e);
        }
        putTimestamp(root, timestampMillis);
        return root.toString();
    }

    /**
     * Restores every key from a backup verbatim and bumps the timestamp so SystemUI reloads.
     */
    public static String restoreBackup(String backupJson, long timestampMillis) {
        JSONObject root = parseObject(backupJson);
        putTimestamp(root, timestampMillis);
        return root.toString();
    }

    /**
     * Removes the managed color keys (including legacy accent_color) and records a fresh
     * timestamp, leaving every unrelated OEM key intact.
     */
    public static String stripColorKeys(String existingJson, long timestampMillis) {
        JSONObject root = parseObject(existingJson);
        root.remove(KEY_SYSTEM_PALETTE);
        root.remove(KEY_ACCENT_COLOR);
        root.remove(KEY_THEME_STYLE);
        root.remove(KEY_COLOR_SOURCE);
        putTimestamp(root, timestampMillis);
        return root.toString();
    }

    /**
     * Tier-consistent monochrome-active detection for status pill and Quick Settings tile:
     * API 31-32 require the persisted mono-intent flag, color_source=preset, and a neutral
     * grayscale legacy palette/accent; API 33 requires the mono-intent flag, color_source=preset
     * and stored effective SPRITZ; API 34+ require stored MONOCHROMATIC.
     */
    public static boolean isMonochromeActiveForApi(String existingJson, int sdkInt,
            boolean monoIntentFlag) {
        if (existingJson == null || trimWhitespace(existingJson).isEmpty()) {
            return false;
        }
        JSONObject root = parseObject(existingJson);
        try {
            if (ApiCapabilities.requiresLegacyAccentKey(sdkInt)) {
                if (!monoIntentFlag || !isPresetSource(root)) {
                    return false;
                }
                if (!root.has(KEY_SYSTEM_PALETTE) || root.isNull(KEY_SYSTEM_PALETTE)) {
                    return false;
                }
                if (!isNeutralGrayHex(root.getString(KEY_SYSTEM_PALETTE))) {
                    return false;
                }
                if (root.has(KEY_ACCENT_COLOR) && !root.isNull(KEY_ACCENT_COLOR)) {
                    return isNeutralGrayHex(root.getString(KEY_ACCENT_COLOR));
                }
                return true;
            }
            if (sdkInt == 33) {
                if (!monoIntentFlag || !isPresetSource(root)) {
                    return false;
                }
                if (!root.has(KEY_THEME_STYLE) || root.isNull(KEY_THEME_STYLE)) {
                    return false;
                }
                return ThemeStyle.SPRITZ.name().equalsIgnoreCase(
                    root.getString(KEY_THEME_STYLE));
            }
            if (!root.has(KEY_THEME_STYLE) || root.isNull(KEY_THEME_STYLE)) {
                return false;
            }
            return ThemeStyle.MONOCHROMATIC.name().equalsIgnoreCase(
                root.getString(KEY_THEME_STYLE));
        } catch (JSONException e) {
            return false;
        }
    }

    /**
     * Returns true when the normalized hex is valid and has equal R, G and B channels.
     */
    public static boolean isNeutralGrayHex(String rawHex) {
        if (rawHex == null) {
            return false;
        }
        String normalized;
        try {
            normalized = normalizeHex(rawHex);
        } catch (IllegalArgumentException e) {
            return false;
        }
        return normalized.charAt(0) == normalized.charAt(2)
            && normalized.charAt(2) == normalized.charAt(4)
            && normalized.charAt(1) == normalized.charAt(3)
            && normalized.charAt(3) == normalized.charAt(5);
    }

    private static boolean isPresetSource(JSONObject root) throws JSONException {
        if (!root.has(KEY_COLOR_SOURCE) || root.isNull(KEY_COLOR_SOURCE)) {
            return false;
        }
        return COLOR_SOURCE_PRESET.equals(root.getString(KEY_COLOR_SOURCE));
    }

    /**
     * Resolves the theme_style written by the Mono Theme Quick Settings tile for API 33+.
     * Active -> low-chroma off target (SPRITZ on API 34+, TONAL_SPOT on API 33);
     * inactive -> MONOCHROMATIC (API 33 merge maps it to SPRITZ).
     */
    public static ThemeStyle resolveMonoTileTargetStyle(boolean monochromeActive, int sdkInt) {
        if (!monochromeActive) {
            return ThemeStyle.MONOCHROMATIC;
        }
        if (sdkInt >= 34) {
            return ThemeStyle.SPRITZ;
        }
        return ThemeStyle.TONAL_SPOT;
    }

    /**
     * Reads the stored theme style; missing, malformed, or unknown values yield MONOCHROMATIC.
     */
    public static ThemeStyle extractStyle(String existingJson) {
        JSONObject root = parseObject(existingJson);
        if (!root.has(KEY_THEME_STYLE) || root.isNull(KEY_THEME_STYLE)) {
            return ThemeStyle.MONOCHROMATIC;
        }
        try {
            return ThemeStyle.fromString(root.getString(KEY_THEME_STYLE));
        } catch (JSONException e) {
            return ThemeStyle.MONOCHROMATIC;
        }
    }

    /**
     * Reads the stored system palette normalized to 6 uppercase hex digits; defaults to FFFFFF.
     */
    public static String extractPalette(String existingJson) {
        JSONObject root = parseObject(existingJson);
        if (!root.has(KEY_SYSTEM_PALETTE) || root.isNull(KEY_SYSTEM_PALETTE)) {
            return DEFAULT_HEX;
        }
        try {
            return normalizeHex(root.getString(KEY_SYSTEM_PALETTE));
        } catch (JSONException | IllegalArgumentException e) {
            return DEFAULT_HEX;
        }
    }

    private static JSONObject parseObject(String rawJson) {
        if (rawJson == null || trimWhitespace(rawJson).isEmpty()) {
            return new JSONObject();
        }
        try {
            return new JSONObject(rawJson);
        } catch (JSONException e) {
            return new JSONObject();
        }
    }

    /**
     * Trims Unicode whitespace only. Unlike {@link String#trim()}, this does not silently strip
     * control characters such as NUL, so malformed hex payloads stay rejected.
     */
    private static String trimWhitespace(String value) {
        int start = 0;
        int end = value.length();
        while (start < end && Character.isWhitespace(value.charAt(start))) {
            start++;
        }
        while (end > start && Character.isWhitespace(value.charAt(end - 1))) {
            end--;
        }
        return value.substring(start, end);
    }

    private static void putTimestamp(JSONObject root, long timestampMillis) {
        try {
            root.put(KEY_TIMESTAMP, timestampMillis);
        } catch (JSONException e) {
            throw new IllegalStateException("Failed to write applied timestamp", e);
        }
    }
}
