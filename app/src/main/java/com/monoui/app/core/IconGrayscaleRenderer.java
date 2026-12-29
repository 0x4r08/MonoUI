package com.monoui.app.core;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

/**
 * Renders installed app icons as uniform grayscale tiles fully off the main
 * thread, backed by a heap-budgeted LruCache. Cached bitmaps are never recycled
 * while attached to ImageViews: callers clear bindings, then evictAll on
 * onTrimMemory/onDestroy.
 */
public final class IconGrayscaleRenderer {

    public interface IconCallback {
        void onIconReady(Bitmap bitmap);
    }

    private static final int PLATE_DARK = 0xFF141414;
    private static final int PLATE_DARK_STROKE = 0xFF2E2E2E;
    private static final int PLATE_LIGHT = 0xFFF0F0F0;
    private static final int PLATE_LIGHT_STROKE = 0xFFD0D0D0;
    private static final int PLATE_NOIR = 0xFF060606;
    private static final int PLATE_NOIR_STROKE = 0xFF3A3A3A;
    private static final float DARK_INSET = 0.18f;
    private static final float LIGHT_INSET = 0.18f;
    private static final float NOIR_INSET = 0.14f;

    private final Context appContext;
    private final PackageManager packageManager;
    private final Handler mainHandler;
    private final LruCache<String, Bitmap> cache;
    private final ExecutorService executor;
    private final Object pendingLock = new Object();
    private final Map<String, List<IconCallback>> pending = new HashMap<>();
    private volatile boolean destroyed;

    public IconGrayscaleRenderer(Context context) {
        Context application = context.getApplicationContext();
        this.appContext = application != null ? application : context;
        this.packageManager = appContext.getPackageManager();
        this.mainHandler = new Handler(Looper.getMainLooper());
        int budget = IconRenderMath.computeCacheByteBudget(Runtime.getRuntime().maxMemory());
        this.cache = new LruCache<String, Bitmap>(budget) {
            @Override
            protected int sizeOf(String key, Bitmap value) {
                return IconRenderMath.computeIconByteCount(value.getWidth(), value.getHeight());
            }
        };
        this.executor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "monoui-icons");
            thread.setDaemon(true);
            return thread;
        });
    }

    /**
     * Returns a cached bitmap synchronously when present (no decoding). Safe to
     * call on the main thread for immediate ViewHolder binding before loadIcon.
     */
    public Bitmap getCachedIcon(AppCatalogFilter.AppRecord app,
            IconRenderMath.IconVisualStyle style, int px) {
        if (app == null) {
            return null;
        }
        Bitmap bitmap = cache.get(buildCacheKey(app, safeStyle(style), clampPx(px)));
        return bitmap != null && !bitmap.isRecycled() ? bitmap : null;
    }

    /**
     * Loads/render a grayscale icon off the main thread and delivers the cached
     * bitmap to the main-thread callback.
     */
    public void loadIcon(AppCatalogFilter.AppRecord app,
            IconRenderMath.IconVisualStyle style, int px, IconCallback callback) {
        if (app == null) {
            deliver(callback, null);
            return;
        }
        final IconRenderMath.IconVisualStyle safeStyle = safeStyle(style);
        final int safePx = clampPx(px);
        final String key = buildCacheKey(app, safeStyle, safePx);
        Bitmap cached = cache.get(key);
        if (cached != null && !cached.isRecycled()) {
            deliver(callback, cached);
            return;
        }
        if (destroyed) {
            deliver(callback, null);
            return;
        }
        boolean shouldSubmit = false;
        synchronized (pendingLock) {
            if (destroyed) {
                deliver(callback, null);
                return;
            }
            List<IconCallback> waiting = pending.get(key);
            if (waiting == null) {
                waiting = new ArrayList<>();
                pending.put(key, waiting);
                shouldSubmit = true;
            }
            if (callback != null) {
                waiting.add(callback);
            }
        }
        if (!shouldSubmit) {
            return;
        }
        try {
            executor.execute(() -> renderAndDeliver(app, safeStyle, safePx, key));
        } catch (RejectedExecutionException e) {
            List<IconCallback> dropped;
            synchronized (pendingLock) {
                dropped = pending.remove(key);
            }
            if (dropped != null) {
                for (IconCallback cb : dropped) {
                    deliver(cb, null);
                }
            }
        }
    }

    private void renderAndDeliver(AppCatalogFilter.AppRecord app,
            IconRenderMath.IconVisualStyle style, int px, String key) {
        if (destroyed) {
            synchronized (pendingLock) {
                pending.remove(key);
            }
            return;
        }
        Bitmap rendered = cache.get(key);
        if (rendered == null || rendered.isRecycled()) {
            Bitmap fresh = renderIconInternal(packageManager, app, style, px);
            if (destroyed) {
                if (fresh != null) {
                    fresh.recycle();
                }
                synchronized (pendingLock) {
                    pending.remove(key);
                }
                return;
            }
            if (fresh != null) {
                cache.put(key, fresh);
                rendered = fresh;
            }
        }
        final Bitmap result = rendered;
        List<IconCallback> waiting;
        synchronized (pendingLock) {
            waiting = pending.remove(key);
        }
        if (waiting == null || waiting.isEmpty()) {
            return;
        }
        mainHandler.post(() -> {
            if (destroyed) {
                return;
            }
            for (IconCallback cb : waiting) {
                if (cb != null) {
                    cb.onIconReady(result);
                }
            }
        });
    }

    private void deliver(IconCallback callback, Bitmap bitmap) {
        if (callback == null) {
            return;
        }
        mainHandler.post(() -> {
            if (!destroyed) {
                callback.onIconReady(bitmap);
            }
        });
    }

    /**
     * Evicts cached entries without recycling bitmaps still bound to visible views.
     * Call after clearing ImageView bindings on UI hidden/critical trim or destroy.
     */
    public void evictCache() {
        cache.evictAll();
    }

    /**
     * Clears listener-trim thresholds, evicts the cache, and shuts down the worker.
     * Call only after visible ImageView bindings have been cleared.
     */
    public void shutdown() {
        destroyed = true;
        executor.shutdownNow();
        synchronized (pendingLock) {
            pending.clear();
        }
        cache.evictAll();
    }

    /**
     * Evicts the cache on UI-hidden/critical/low-memory trim signals. Levels at or
     * above 10 cover RUNNING_LOW(10)/RUNNING_CRITICAL(15)/UI_HIDDEN(20)/BACKGROUND(40)
     * /MODERATE(60)/COMPLETE(80) without referencing deprecated SDK 36 constants.
     */
    public void onTrimMemory(int level) {
        if (level == android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN
                || level >= 10) {
            cache.evictAll();
        }
    }

    /**
     * Synchronous fresh-render helper for ShortcutPinHelper; must be called from a
     * background thread. Returns a caller-owned bitmap (never stored in the cache).
     */
    public static Bitmap renderForShortcut(Context appContext, AppCatalogFilter.AppRecord app,
            IconRenderMath.IconVisualStyle style, int px) {
        Looper looper = Looper.myLooper();
        if (looper != null && looper == Looper.getMainLooper()) {
            throw new IllegalStateException("renderForShortcut must run off the main thread");
        }
        if (appContext == null || app == null) {
            return null;
        }
        Context safeContext = appContext.getApplicationContext() != null
            ? appContext.getApplicationContext() : appContext;
        return renderIconInternal(
            safeContext.getPackageManager(), app, safeStyle(style), clampPx(px));
    }

    private static IconRenderMath.IconVisualStyle safeStyle(
            IconRenderMath.IconVisualStyle style) {
        return style != null ? style : IconRenderMath.IconVisualStyle.MONO_LIGHT;
    }

    private static int clampPx(int px) {
        if (px <= 0) {
            return IconRenderMath.MIN_ICON_PX;
        }
        return Math.max(IconRenderMath.MIN_ICON_PX, Math.min(IconRenderMath.MAX_ICON_PX, px));
    }

    private static String buildCacheKey(AppCatalogFilter.AppRecord app,
            IconRenderMath.IconVisualStyle style, int px) {
        return app.componentKey + "|" + style.name() + "|" + px;
    }

    private static Bitmap renderIconInternal(PackageManager packageManager,
            AppCatalogFilter.AppRecord app, IconRenderMath.IconVisualStyle style, int px) {
        Bitmap bitmap = null;
        try {
            bitmap = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bitmap);
            RectF plateRect = new RectF(0f, 0f, px, px);
            float radius = px * 0.22f;
            if (style == IconRenderMath.IconVisualStyle.TEXT_ONLY) {
                drawPlate(canvas, plateRect, radius, PLATE_LIGHT, PLATE_LIGHT_STROKE, px);
                drawInitial(canvas, px, app.label, PLATE_LIGHT, true);
                return bitmap;
            }
            int plateColor;
            int strokeColor;
            float insetFraction;
            WallpaperMath.BwFilterPreset preset;
            switch (style) {
                case MONO_DARK:
                    plateColor = PLATE_DARK;
                    strokeColor = PLATE_DARK_STROKE;
                    insetFraction = DARK_INSET;
                    preset = WallpaperMath.BwFilterPreset.TRUE_GRAYSCALE;
                    break;
                case MONO_NOIR:
                    plateColor = PLATE_NOIR;
                    strokeColor = PLATE_NOIR_STROKE;
                    insetFraction = NOIR_INSET;
                    preset = WallpaperMath.BwFilterPreset.NOIR_HIGH_CONTRAST;
                    break;
                case MONO_LIGHT:
                case TEXT_ONLY:
                default:
                    plateColor = PLATE_LIGHT;
                    strokeColor = PLATE_LIGHT_STROKE;
                    insetFraction = LIGHT_INSET;
                    preset = WallpaperMath.BwFilterPreset.TRUE_GRAYSCALE;
                    break;
            }
            drawPlate(canvas, plateRect, radius, plateColor, strokeColor, px);
            Drawable icon = loadActivityIcon(packageManager, app);
            if (icon != null) {
                int pad = Math.round(px * insetFraction);
                icon = icon.mutate();
                icon.setColorFilter(new ColorMatrixColorFilter(
                    new ColorMatrix(WallpaperMath.buildGrayscaleColorMatrix(preset))));
                icon.setBounds(pad, pad, px - pad, px - pad);
                Path clip = new Path();
                clip.addRoundRect(plateRect, radius, radius, Path.Direction.CW);
                canvas.save();
                canvas.clipPath(clip);
                icon.draw(canvas);
                canvas.restore();
            } else {
                drawInitial(canvas, px, app.label, plateColor, false);
            }
            return bitmap;
        } catch (Throwable t) {
            if (bitmap != null && !bitmap.isRecycled()) {
                bitmap.recycle();
            }
            return null;
        }
    }

    private static void drawPlate(Canvas canvas, RectF rect, float radius, int plateColor,
            int strokeColor, int px) {
        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setColor(plateColor);
        canvas.drawRoundRect(rect, radius, radius, fill);

        Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(Math.max(1f, px * 0.025f));
        stroke.setColor(strokeColor);
        float inset = stroke.getStrokeWidth() / 2f;
        canvas.drawRoundRect(
            new RectF(inset, inset, px - inset, px - inset), radius, radius, stroke);
    }

    private static void drawInitial(Canvas canvas, int px, String label, int plateColor,
            boolean textOnly) {
        String initial = IconRenderMath.buildFallbackInitial(label);
        Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        textPaint.setColor(IconRenderMath.selectBadgeForeground(plateColor));
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        textPaint.setTextSize(px * (textOnly ? 0.42f : 0.36f));
        Paint.FontMetrics metrics = textPaint.getFontMetrics();
        float baseline = px / 2f - (metrics.ascent + metrics.descent) / 2f;
        canvas.drawText(initial, px / 2f, baseline, textPaint);
    }

    private static Drawable loadActivityIcon(PackageManager packageManager,
            AppCatalogFilter.AppRecord app) {
        if (packageManager == null || app == null
                || app.packageName.isEmpty() || app.className.isEmpty()) {
            return null;
        }
        try {
            return packageManager.getActivityIcon(
                new ComponentName(app.packageName, app.className));
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        } catch (RuntimeException e) {
            return null;
        }
    }
}
