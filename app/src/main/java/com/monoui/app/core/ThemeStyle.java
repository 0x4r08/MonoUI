package com.monoui.app.core;

import java.util.Locale;

/**
 * Strict allowlist of theme styles that MonoUI may write to the system palette setting.
 */
public enum ThemeStyle {
    MONOCHROMATIC,
    SPRITZ,
    TONAL_SPOT,
    VIBRANT,
    EXPRESSIVE;

    /**
     * Null-safe, trimmed, case-insensitive lookup that never throws.
     * Blank or unknown names fall back to {@link #MONOCHROMATIC}.
     */
    public static ThemeStyle fromString(String name) {
        if (name == null) {
            return MONOCHROMATIC;
        }
        String trimmed = name.trim();
        if (trimmed.isEmpty()) {
            return MONOCHROMATIC;
        }
        String canonical = trimmed.toUpperCase(Locale.US);
        for (ThemeStyle style : values()) {
            if (style.name().equals(canonical)) {
                return style;
            }
        }
        return MONOCHROMATIC;
    }
}
