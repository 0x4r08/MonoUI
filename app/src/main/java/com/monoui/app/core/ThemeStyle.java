package com.monoui.app.core;

import java.util.Locale;

/**
 * Preview accent style enum retained for ColorMath.computePreviewAccent math.
 * v1.3.0 never writes these values to system settings; MonoUI is zero-privilege.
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
