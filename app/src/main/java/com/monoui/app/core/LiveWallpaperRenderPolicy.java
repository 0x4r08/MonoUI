package com.monoui.app.core;

/**
 * Pure-JVM visibility/dirty policy for the battery-safe static live wallpaper.
 * Hiding a completed surface must not mark it dirty; only cancelled pending or
 * in-flight work requires a fresh render when visibility returns.
 */
public final class LiveWallpaperRenderPolicy {

    private LiveWallpaperRenderPolicy() {
    }

    public static boolean shouldMarkDirtyAfterVisibilityLost(boolean hadPendingOrInFlightWork) {
        return hadPendingOrInFlightWork;
    }

    public static boolean shouldRenderOnVisibilityGained(boolean dirty) {
        return dirty;
    }

    public static boolean shouldRequestRender(boolean visible, boolean dirty,
            int surfaceWidth, int surfaceHeight) {
        return visible && dirty && surfaceWidth > 0 && surfaceHeight > 0;
    }
}
