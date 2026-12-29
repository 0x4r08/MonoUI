package com.monoui.app.core;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Pure JVM color math shared by the live preview card and the core engines.
 */
public final class ColorMath {

    private static final int OPAQUE = 0xFF000000;
    private static final int LIGHT_LUMINANCE_THRESHOLD = 128;
    private static final int CHANNEL_MIN = 0;
    private static final int CHANNEL_MAX = 255;
    private static final double LUMINANCE_RED_WEIGHT = 0.299;
    private static final double LUMINANCE_GREEN_WEIGHT = 0.587;
    private static final double LUMINANCE_BLUE_WEIGHT = 0.114;
    private static final double SPRITZ_GRAY_WEIGHT = 0.75;
    private static final double SPRITZ_HUE_WEIGHT = 0.25;
    private static final Pattern HEX_PATTERN = Pattern.compile("^[0-9A-F]{6}$");

    private ColorMath() {
    }

    /**
     * Parses a strictly validated hex color into {@code int[]{r, g, b}}.
     *
     * @throws IllegalArgumentException if the hex is not valid
     */
    public static int[] parseHexToRgb(String hex) {
        String normalized = normalizeHex(hex);
        int r = Integer.parseInt(normalized.substring(0, 2), 16);
        int g = Integer.parseInt(normalized.substring(2, 4), 16);
        int b = Integer.parseInt(normalized.substring(4, 6), 16);
        return new int[] {r, g, b};
    }

    /**
     * Trims Unicode whitespace, strips one leading '#', uppercases, and validates
     * strictly as six ASCII hex digits. Unlike String.trim(), control characters
     * such as NUL are not silently stripped.
     */
    private static String normalizeHex(String rawHex) {
        if (rawHex == null) {
            throw new IllegalArgumentException("Hex color must not be null");
        }
        String trimmed = trimUnicodeWhitespace(rawHex);
        String candidate = trimmed.startsWith("#") ? trimmed.substring(1) : trimmed;
        String normalized = candidate.toUpperCase(Locale.US);
        if (!HEX_PATTERN.matcher(normalized).matches()) {
            throw new IllegalArgumentException("Invalid hex color: " + rawHex);
        }
        return normalized;
    }

    private static String trimUnicodeWhitespace(String value) {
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

    /**
     * Computes perceptual luminance gray, clamping the rounded luminance to [0, 255],
     * and packs it as an opaque ARGB color.
     */
    public static int toLuminanceGray(int r, int g, int b) {
        int lum = luminance(r, g, b);
        return OPAQUE | (lum << 16) | (lum << 8) | lum;
    }

    /**
     * Returns true when the perceptual luminance of the RGB channels (alpha ignored) is >= 128.
     */
    public static boolean isLightColor(int argb) {
        int r = (argb >> 16) & 0xFF;
        int g = (argb >> 8) & 0xFF;
        int b = argb & 0xFF;
        return luminance(r, g, b) >= LIGHT_LUMINANCE_THRESHOLD;
    }

    /**
     * Computes the opaque accent color used by the live preview for a hex color and style.
     * Null style is treated as {@link ThemeStyle#MONOCHROMATIC}.
     *
     * @throws IllegalArgumentException if the hex is not valid
     */
    public static int computePreviewAccent(String hex, ThemeStyle style) {
        int[] rgb = parseHexToRgb(hex);
        ThemeStyle safeStyle = style != null ? style : ThemeStyle.MONOCHROMATIC;
        int r = rgb[0];
        int g = rgb[1];
        int b = rgb[2];
        switch (safeStyle) {
            case MONOCHROMATIC:
                return toLuminanceGray(r, g, b);
            case SPRITZ:
                return spritzAccent(r, g, b);
            case TONAL_SPOT:
            case VIBRANT:
            case EXPRESSIVE:
            default:
                return OPAQUE | (r << 16) | (g << 8) | b;
        }
    }

    private static int spritzAccent(int r, int g, int b) {
        int lum = luminance(r, g, b);
        int blendedR = spritzChannel(lum, r);
        int blendedG = spritzChannel(lum, g);
        int blendedB = spritzChannel(lum, b);
        return OPAQUE | (blendedR << 16) | (blendedG << 8) | blendedB;
    }

    private static int luminance(int r, int g, int b) {
        long rounded = Math.round(
            LUMINANCE_RED_WEIGHT * r + LUMINANCE_GREEN_WEIGHT * g + LUMINANCE_BLUE_WEIGHT * b
        );
        return clamp(rounded, CHANNEL_MIN, CHANNEL_MAX);
    }

    private static int spritzChannel(int lum, int channel) {
        long blended = Math.round(SPRITZ_GRAY_WEIGHT * lum + SPRITZ_HUE_WEIGHT * channel);
        return clamp(blended, CHANNEL_MIN, CHANNEL_MAX);
    }

    private static int clamp(long value, int min, int max) {
        if (value < min) {
            return min;
        }
        if (value > max) {
            return max;
        }
        return (int) value;
    }
}
