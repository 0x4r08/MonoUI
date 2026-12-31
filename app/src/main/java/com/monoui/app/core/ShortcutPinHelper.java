package com.monoui.app.core;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.Bitmap;
import android.graphics.drawable.Icon;
import android.os.Handler;
import android.os.Looper;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Optional pinned B&W launcher shortcuts for users staying on their OEM launcher.
 * Renders a fresh grayscale icon off-main and posts requestPinShortcut on main
 * inside a fail-closed catch. No REQUEST_DELETE_PACKAGES or privileged APIs.
 *
 * A single static daemon worker and static single-flight guard cover every pin
 * request: the executor is allocated once for the process lifetime and never
 * shut down per tap, and the guard is released exactly once on every terminal
 * path (success, failure, exception, or rejected submission).
 */
public final class ShortcutPinHelper {

    public interface Callback<T> {
        void onComplete(T value);
    }

    public static final class PinResult {
        public final boolean success;
        public final String message;

        private PinResult(boolean success, String message) {
            this.success = success;
            this.message = message;
        }

        public static PinResult success(String message) {
            return new PinResult(true, message != null ? message : "Shortcut pin requested");
        }

        public static PinResult failure(String message) {
            return new PinResult(false, message != null ? message : "Could not pin shortcut");
        }
    }

    private static final int MAX_SHORTCUT_LABEL_CODE_POINTS = 24;
    private static final float SHORTCUT_ICON_DP = 64f;
    private static final ExecutorService SHARED_EXECUTOR =
        Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "monoui-shortcut-pin");
            thread.setDaemon(true);
            return thread;
        });
    private static final AtomicBoolean PIN_IN_FLIGHT = new AtomicBoolean(false);

    private ShortcutPinHelper() {
    }

    public static boolean isSupported(Context context) {
        if (context == null) {
            return false;
        }
        ShortcutManager manager = context.getSystemService(ShortcutManager.class);
        if (manager == null) {
            return false;
        }
        try {
            return manager.isRequestPinShortcutSupported();
        } catch (RuntimeException e) {
            return false;
        }
    }

    public static void pinBlackAndWhiteShortcutAsync(Context appContext,
            AppCatalogFilter.AppRecord app, IconRenderMath.IconVisualStyle style,
            Callback<PinResult> callback) {
        final Handler mainHandler = new Handler(Looper.getMainLooper());
        Context safeContext = appContext != null ? appContext.getApplicationContext() : null;
        if (safeContext == null) {
            safeContext = appContext;
        }
        if (safeContext == null || app == null
                || app.packageName.isEmpty() || app.className.isEmpty()) {
            deliver(mainHandler, callback, PinResult.failure("App unavailable"));
            return;
        }
        if (!isSupported(safeContext)) {
            deliver(mainHandler, callback, PinResult.failure("Pinned shortcuts not supported"));
            return;
        }
        if (!PIN_IN_FLIGHT.compareAndSet(false, true)) {
            deliver(mainHandler, callback, PinResult.failure("Shortcut pin already in progress"));
            return;
        }
        final Context context = safeContext;
        final IconRenderMath.IconVisualStyle safeStyle =
            style != null ? style : IconRenderMath.IconVisualStyle.FRAMELESS_AUTO;
        final AtomicBoolean releaseToken = new AtomicBoolean(false);
        boolean submitted = false;
        try {
            SHARED_EXECUTOR.execute(() -> runPinJob(
                mainHandler, context, app, safeStyle, callback, releaseToken));
            submitted = true;
        } catch (RejectedExecutionException e) {
            // Shared executor is never shut down; fail closed if submission is rejected.
        } catch (RuntimeException e) {
            // Fail closed on any submission failure.
        } finally {
            if (!submitted) {
                releaseInFlightOnce(releaseToken);
                deliver(mainHandler, callback, PinResult.failure("Could not pin shortcut"));
            }
        }
    }

    private static void runPinJob(Handler mainHandler, Context context,
            AppCatalogFilter.AppRecord app, IconRenderMath.IconVisualStyle safeStyle,
            Callback<PinResult> callback, AtomicBoolean releaseToken) {
        Bitmap bitmap = null;
        PinResult earlyResult = null;
        ShortcutInfo shortcutInfo = null;
        boolean handedOffToMain = false;
        try {
            try {
                float density = context.getResources().getDisplayMetrics().density;
                int iconPx = IconRenderMath.computeIconPixelSize(density, SHORTCUT_ICON_DP);
                MonoPreferences preferences = new MonoPreferences(context);
                bitmap = IconGrayscaleRenderer.renderForShortcut(
                    context, app, safeStyle,
                    preferences.getIconShape(),
                    preferences.getSelectedIconPackPackage(),
                    preferences.getForceMonoOnPack(),
                    preferences.getIconScalePercent(),
                    IconGrayscaleRenderer.TINT_WHITE,
                    iconPx);
                if (bitmap == null) {
                    earlyResult = PinResult.failure("Could not render shortcut icon");
                } else {
                    String label = truncateCodePoints(
                        app.label != null && !app.label.trim().isEmpty()
                            ? app.label.trim() : app.className,
                        MAX_SHORTCUT_LABEL_CODE_POINTS);
                    if (label.isEmpty()) {
                        label = "App";
                    }
                    Intent launch = new Intent(Intent.ACTION_MAIN);
                    launch.addCategory(Intent.CATEGORY_LAUNCHER);
                    launch.setComponent(new ComponentName(app.packageName, app.className));
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
                    shortcutInfo = new ShortcutInfo.Builder(
                        context, IconRenderMath.buildShortcutId(app.componentKey))
                        .setShortLabel(label)
                        .setLongLabel(label)
                        .setIcon(Icon.createWithBitmap(bitmap))
                        .setIntent(launch)
                        .build();
                }
            } catch (Throwable t) {
                earlyResult = PinResult.failure("Could not pin shortcut");
            }
            if (earlyResult != null) {
                recycleBitmap(bitmap);
                bitmap = null;
                deliver(mainHandler, callback, earlyResult);
                return;
            }
            final Bitmap pinnedBitmap = bitmap;
            final ShortcutInfo info = shortcutInfo;
            bitmap = null;
            boolean posted = false;
            try {
                posted = mainHandler.post(() -> {
                    PinResult result;
                    try {
                        ShortcutManager manager = context.getSystemService(ShortcutManager.class);
                        if (manager == null) {
                            throw new IllegalStateException("ShortcutManager unavailable");
                        }
                        boolean requested = manager.requestPinShortcut(info, null);
                        result = requested
                            ? PinResult.success("B&W shortcut pin requested")
                            : PinResult.failure("Pinned shortcuts not supported");
                    } catch (IllegalArgumentException | IllegalStateException
                            | SecurityException e) {
                        result = PinResult.failure("Could not pin shortcut");
                    } catch (RuntimeException e) {
                        result = PinResult.failure("Could not pin shortcut");
                    } finally {
                        recycleBitmap(pinnedBitmap);
                    }
                    try {
                        if (callback != null) {
                            callback.onComplete(result);
                        }
                    } finally {
                        releaseInFlightOnce(releaseToken);
                    }
                });
            } catch (RuntimeException e) {
                posted = false;
            }
            if (posted) {
                handedOffToMain = true;
            } else {
                // mainHandler.post(false): recycle the bitmap and release the guard fail-closed.
                recycleBitmap(pinnedBitmap);
                deliver(mainHandler, callback, PinResult.failure("Could not pin shortcut"));
                releaseInFlightOnce(releaseToken);
            }
        } catch (Throwable t) {
            recycleBitmap(bitmap);
            deliver(mainHandler, callback, PinResult.failure("Could not pin shortcut"));
        } finally {
            if (!handedOffToMain) {
                releaseInFlightOnce(releaseToken);
            }
        }
    }

    private static void releaseInFlightOnce(AtomicBoolean releaseToken) {
        if (releaseToken != null && releaseToken.compareAndSet(false, true)) {
            PIN_IN_FLIGHT.set(false);
        }
    }

    private static void recycleBitmap(Bitmap bitmap) {
        if (bitmap != null && !bitmap.isRecycled()) {
            bitmap.recycle();
        }
    }

    private static void deliver(Handler mainHandler, Callback<PinResult> callback,
            PinResult result) {
        if (callback == null) {
            return;
        }
        mainHandler.post(() -> callback.onComplete(result));
    }

    private static String truncateCodePoints(String value, int maxCodePoints) {
        if (value == null || maxCodePoints <= 0) {
            return "";
        }
        if (value.codePointCount(0, value.length()) <= maxCodePoints) {
            return value;
        }
        int end = value.offsetByCodePoints(0, maxCodePoints);
        return value.substring(0, end);
    }
}
