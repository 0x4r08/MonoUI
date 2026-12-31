package com.monoui.app.core;

import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.os.Build;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;

import java.util.function.Consumer;

/**
 * API 31+ backdrop blur helper: RenderEffect view blur and cross-window
 * wallpaper blur guarded by ApiCapabilities.supportsRenderEffectBlur and
 * WindowManager.isCrossWindowBlurEnabled(). All calls are clamped and fail
 * closed for devices or GPU drivers without blur support.
 */
public final class WallpaperBlurHelper {

    private static final float MIN_RADIUS_PX = 0f;
    private static final float MAX_RADIUS_PX = 32f;
    private static final float ACTIVE_THRESHOLD_PX = 0.5f;

    private WallpaperBlurHelper() {
    }

    private static boolean isBlurSupported() {
        return ApiCapabilities.supportsRenderEffectBlur(Build.VERSION.SDK_INT);
    }

    /** Applies or clears a RenderEffect blur on a view, clamping the radius to [0, 32]. */
    public static void applyViewBlur(View view, float radiusPx) {
        if (view == null || !isBlurSupported()) {
            return;
        }
        float radius = clampRadius(radiusPx);
        try {
            view.setRenderEffect(radius > ACTIVE_THRESHOLD_PX
                ? RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP)
                : null);
        } catch (RuntimeException ignored) {
            // Fail closed on devices without RenderEffect support.
        }
    }

    /** Removes any RenderEffect blur from the view. */
    public static void clearViewBlur(View view) {
        if (view == null || !isBlurSupported()) {
            return;
        }
        try {
            view.setRenderEffect(null);
        } catch (RuntimeException ignored) {
            // Fail closed.
        }
    }

    /** Returns whether cross-window (live wallpaper) blur is enabled by the system. */
    public static boolean isCrossWindowBlurEnabled(WindowManager windowManager) {
        if (windowManager == null || !isBlurSupported()) {
            return false;
        }
        try {
            return windowManager.isCrossWindowBlurEnabled();
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * Applies a real cross-window blur radius to the window when blur is enabled,
     * otherwise resets it to zero. Radius is clamped to [0, 32] px.
     */
    public static void applyWindowBlur(Window window, WindowManager windowManager,
            float radiusPx) {
        if (window == null || !isBlurSupported()) {
            return;
        }
        float radius = clampRadius(radiusPx);
        if (radius > ACTIVE_THRESHOLD_PX && isCrossWindowBlurEnabled(windowManager)) {
            try {
                window.setBackgroundBlurRadius(Math.round(radius));
            } catch (RuntimeException ignored) {
                // Fail closed for drivers that reject background blur.
            }
        } else {
            try {
                window.setBackgroundBlurRadius(0);
            } catch (RuntimeException ignored) {
                // Fail closed.
            }
        }
    }

    /**
     * Registers a cross-window blur enabled listener that invokes onChanged on
     * every callback, returning the registered consumer or null on failure.
     */
    public static Consumer<Boolean> addCrossWindowBlurListener(WindowManager windowManager,
            Runnable onChanged) {
        if (windowManager == null || onChanged == null || !isBlurSupported()) {
            return null;
        }
        Consumer<Boolean> listener = enabled -> {
            try {
                onChanged.run();
            } catch (RuntimeException ignored) {
                // Listener failures must not propagate to the window manager.
            }
        };
        try {
            windowManager.addCrossWindowBlurEnabledListener(listener);
            return listener;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Removes a previously registered cross-window blur listener fail-closed. */
    public static void removeCrossWindowBlurListener(WindowManager windowManager,
            Consumer<Boolean> listener) {
        if (windowManager == null || listener == null || !isBlurSupported()) {
            return;
        }
        try {
            windowManager.removeCrossWindowBlurEnabledListener(listener);
        } catch (RuntimeException ignored) {
            // Already removed or service unavailable.
        }
    }

    private static float clampRadius(float radiusPx) {
        if (!Float.isFinite(radiusPx)) {
            return MIN_RADIUS_PX;
        }
        if (radiusPx < MIN_RADIUS_PX) {
            return MIN_RADIUS_PX;
        }
        if (radiusPx > MAX_RADIUS_PX) {
            return MAX_RADIUS_PX;
        }
        return radiusPx;
    }
}
