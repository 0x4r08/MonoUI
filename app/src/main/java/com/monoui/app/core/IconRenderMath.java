package com.monoui.app.core;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Pure-Java icon sizing, cache budgeting, shortcut id, badge contrast, and
 * Unicode-safe fallback initial math. Zero Android imports.
 */
public final class IconRenderMath {

    public static final int MIN_ICON_PX = 48;
    public static final int MAX_ICON_PX = 192;
    private static final int BYTES_PER_ARGB_PIXEL = 4;
    private static final int TRIM_MEMORY_RUNNING_LOW_LEVEL = 10;
    private static final int TRIM_MEMORY_UI_HIDDEN_LEVEL = 20;
    private static final int MIN_CACHE_BYTES = 2 * 1024 * 1024;
    private static final int MAX_CACHE_BYTES = 8 * 1024 * 1024;
    private static final int CACHE_HEAP_DIVISOR = 24;
    private static final int SHORTCUT_ID_MAX_LENGTH = 64;
    private static final String SHORTCUT_ID_PREFIX = "mono_pin_";
    private static final int FNV_OFFSET_BASIS = 0x811C9DC5;
    private static final int FNV_PRIME = 0x01000193;

    public enum IconVisualStyle {
        FRAMELESS_AUTO("Frameless B&W"),
        EXTERNAL_PACK("Icon Pack"),
        NOIR_GLYPH("Noir Glyph"),
        LEGACY_BOXED("Soft Plate"),
        TEXT_ONLY("Text Only");

        public final String label;

        IconVisualStyle(String label) {
            this.label = label;
        }

        /**
         * Null-safe, case-insensitive lookup with FRAMELESS_AUTO as the safe default.
         * Legacy v1.3 style names migrate to FRAMELESS_AUTO or NOIR_GLYPH.
         */
        public static IconVisualStyle fromString(String name) {
            if (name == null) {
                return FRAMELESS_AUTO;
            }
            String normalized = name.trim();
            if (normalized.isEmpty()) {
                return FRAMELESS_AUTO;
            }
            if (normalized.equalsIgnoreCase("MONO_LIGHT")
                    || normalized.equalsIgnoreCase("MONO_DARK")) {
                return FRAMELESS_AUTO;
            }
            if (normalized.equalsIgnoreCase("MONO_NOIR")) {
                return NOIR_GLYPH;
            }
            for (IconVisualStyle style : values()) {
                if (style.name().equalsIgnoreCase(normalized)) {
                    return style;
                }
            }
            return FRAMELESS_AUTO;
        }
    }

    public enum IconShape {
        FRAMELESS("Frameless"),
        CIRCLE("Circle"),
        SQUIRCLE("Squircle"),
        ROUNDED("Rounded");

        public final String label;

        IconShape(String label) {
            this.label = label;
        }

        /** Null-safe, case-insensitive lookup with FRAMELESS as the safe default. */
        public static IconShape fromString(String name) {
            if (name == null) {
                return FRAMELESS;
            }
            String normalized = name.trim();
            for (IconShape shape : values()) {
                if (shape.name().equalsIgnoreCase(normalized)) {
                    return shape;
                }
            }
            return FRAMELESS;
        }
    }

    public static final int MIN_ICON_SIZE_DP = 32;
    public static final int MAX_ICON_SIZE_DP = 64;
    public static final int MIN_ICON_SCALE_PERCENT = 50;
    public static final int MAX_ICON_SCALE_PERCENT = 150;
    private static final float BASE_OPTICAL_FILL_FRACTION = 0.80f;
    private static final float MIN_OPTICAL_FILL_FRACTION = 0.50f;

    private IconRenderMath() {
    }

    /** Clamps the user-selectable icon size in dp to [32, 64]. */
    public static int clampIconSizeDp(int dp) {
        if (dp < MIN_ICON_SIZE_DP) {
            return MIN_ICON_SIZE_DP;
        }
        if (dp > MAX_ICON_SIZE_DP) {
            return MAX_ICON_SIZE_DP;
        }
        return dp;
    }

    /** Clamps the user-selectable optical glyph scale percent to [50, 150]. */
    public static int clampIconScalePercent(int percent) {
        if (percent < MIN_ICON_SCALE_PERCENT) {
            return MIN_ICON_SCALE_PERCENT;
        }
        if (percent > MAX_ICON_SCALE_PERCENT) {
            return MAX_ICON_SCALE_PERCENT;
        }
        return percent;
    }

    /**
     * Returns the optical glyph fill fraction of the icon slot for a user scale
     * multiplier (1.0 = default). Base fill is 0.80 (80% of the slot), clamped to
     * [0.50, 1.00]; non-finite or non-positive multipliers fall back to 1.0.
     */
    public static float computeOpticalFillFraction(float userScale) {
        float scale = (!Float.isFinite(userScale) || userScale <= 0f) ? 1.0f : userScale;
        float fraction = BASE_OPTICAL_FILL_FRACTION * scale;
        if (fraction < MIN_OPTICAL_FILL_FRACTION) {
            return MIN_OPTICAL_FILL_FRACTION;
        }
        if (fraction > 1.0f) {
            return 1.0f;
        }
        return fraction;
    }

    /**
     * Returns aspect-preserving destination dimensions {dstW, dstH} fitting within
     * a targetBoxPx square. At least one dimension equals targetBoxPx (clamped to
     * targetBoxPx), each valid dimension is >=1, and non-positive content/target
     * inputs degrade safely to {0,0}.
     */
    public static int[] computeOpticalDestinationSize(int contentW, int contentH,
            int targetBoxPx) {
        if (contentW <= 0 || contentH <= 0 || targetBoxPx <= 0) {
            return new int[] {0, 0};
        }
        int maxContent = Math.max(contentW, contentH);
        double scale = (double) targetBoxPx / (double) maxContent;
        int dstW = clampDestinationDimension(
            (int) Math.round(contentW * scale), targetBoxPx);
        int dstH = clampDestinationDimension(
            (int) Math.round(contentH * scale), targetBoxPx);
        return new int[] {dstW, dstH};
    }

    private static int clampDestinationDimension(int value, int targetBoxPx) {
        if (value < 1) {
            return 1;
        }
        if (value > targetBoxPx) {
            return targetBoxPx;
        }
        return value;
    }

    /**
     * Returns the icon bitmap edge in pixels for a density, clamped to [48, 192].
     * Non-positive or non-finite inputs are rejected fail-closed.
     */
    public static int computeIconPixelSize(float density, float targetDp) {
        if (!Float.isFinite(density) || !Float.isFinite(targetDp)
                || density <= 0f || targetDp <= 0f) {
            throw new IllegalArgumentException("density and targetDp must be positive finite values");
        }
        float raw = targetDp * density;
        if (raw <= MIN_ICON_PX) {
            return MIN_ICON_PX;
        }
        if (raw >= MAX_ICON_PX) {
            return MAX_ICON_PX;
        }
        return Math.max(MIN_ICON_PX, Math.min(MAX_ICON_PX, Math.round(raw)));
    }

    /**
     * Returns a safe LruCache byte budget in [2 MB, 8 MB], roughly maxHeap / 24.
     */
    public static int computeCacheByteBudget(long maxHeapBytes) {
        if (maxHeapBytes <= 0L) {
            return MIN_CACHE_BYTES;
        }
        long budget = maxHeapBytes / CACHE_HEAP_DIVISOR;
        if (budget < MIN_CACHE_BYTES) {
            return MIN_CACHE_BYTES;
        }
        if (budget > MAX_CACHE_BYTES) {
            return MAX_CACHE_BYTES;
        }
        return (int) budget;
    }

    /** Returns positive ARGB_8888 byte accounting for a bitmap edge, overflow-safe. */
    public static int computeIconByteCount(int width, int height) {
        if (width <= 0 || height <= 0) {
            return 1;
        }
        long bytes = (long) width * (long) height * BYTES_PER_ARGB_PIXEL;
        if (bytes <= 0L) {
            return 1;
        }
        return (int) Math.min(bytes, Integer.MAX_VALUE);
    }

    /**
     * Returns true for UI-hidden (20) and running-low/critical/background/moderate/
     * complete trim levels (10, 15, 20, 40, 60, 80) that evict the icon cache.
     */
    public static boolean shouldEvictIconCacheOnTrim(int level) {
        return level == TRIM_MEMORY_UI_HIDDEN_LEVEL
            || level >= TRIM_MEMORY_RUNNING_LOW_LEVEL;
    }

    /**
     * Builds a deterministic ShortcutInfo id of the form mono_pin_<sanitized>_<fnv1a>.
     * The 32-bit FNV-1a hash of the full componentKey separates keys sharing long
     * prefixes while keeping every character alphanumeric/underscore and length <= 64.
     */
    public static String buildShortcutId(String componentKey) {
        String original = componentKey != null ? componentKey : "";
        String sanitized = sanitizeForShortcutId(original.trim());
        if (sanitized.isEmpty()) {
            sanitized = "app";
        }
        // Hash the full original componentKey so keys that sanitize/trim alike still diverge.
        String hashSuffix = String.format(Locale.ROOT, "%08x", fnv1a32(original));
        int available = SHORTCUT_ID_MAX_LENGTH - SHORTCUT_ID_PREFIX.length()
            - 1 - hashSuffix.length();
        if (sanitized.length() > available) {
            sanitized = sanitized.substring(0, Math.max(1, available));
        }
        return SHORTCUT_ID_PREFIX + sanitized + "_" + hashSuffix;
    }

    private static String sanitizeForShortcutId(String value) {
        StringBuilder builder = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            boolean allowed = (ch >= 'a' && ch <= 'z')
                || (ch >= 'A' && ch <= 'Z')
                || (ch >= '0' && ch <= '9')
                || ch == '_';
            builder.append(allowed ? ch : '_');
        }
        return builder.toString();
    }

    private static int fnv1a32(String value) {
        int hash = FNV_OFFSET_BASIS;
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        for (byte b : bytes) {
            hash ^= (b & 0xFF);
            hash *= FNV_PRIME;
        }
        return hash;
    }

    /** Returns crisp black on light plates and white on dark plates. */
    public static int selectBadgeForeground(int plateArgb) {
        return ColorMath.isLightColor(plateArgb) ? 0xFF000000 : 0xFFFFFFFF;
    }

    /**
     * Returns a safe single printable initial. Skips leading whitespace/control code
     * points, uppercases letters, and returns full surrogate pairs for emoji without
     * splitting UTF-16 halves. Empty/null labels fall back to "?".
     */
    public static String buildFallbackInitial(String label) {
        if (label == null) {
            return "?";
        }
        int index = 0;
        while (index < label.length()) {
            int codePoint = label.codePointAt(index);
            if (Character.isWhitespace(codePoint) || Character.isISOControl(codePoint)) {
                index += Character.charCount(codePoint);
                continue;
            }
            int upper = Character.toUpperCase(codePoint);
            StringBuilder builder = new StringBuilder();
            builder.appendCodePoint(upper);
            return builder.toString();
        }
        return "?";
    }
}
