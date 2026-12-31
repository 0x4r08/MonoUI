package com.monoui.app.core;

import android.annotation.SuppressLint;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

/**
 * 3-tier frameless transparent icon renderer running fully off the main thread
 * on a bounded two-thread executor and backed by a heap-budgeted LruCache.
 * Tier 1 loads external icon packs, Tier 2 extracts the API 33+ native
 * monochrome layer with background discarded, and Tier 3 knocks out legacy or
 * adaptive foreground plates with the pure IconKnockoutMath pixel routines.
 * LEGACY_BOXED remains an explicit opt-in plate mode; TEXT_ONLY renders a
 * transparent monochrome initial glyph. Cached bitmaps are never recycled while
 * attached to ImageViews: callers clear bindings then evict on trim/destroy.
 */
public final class IconGrayscaleRenderer {

    public interface IconCallback {
        void onIconReady(Bitmap bitmap);
    }

    public static final int TINT_WHITE = 0xFFFFFFFF;
    public static final int TINT_BLACK = 0xFF000000;

    private static final int PLATE_DARK = 0xFF141414;
    private static final int PLATE_DARK_STROKE = 0xFF2E2E2E;
    private static final float PLATE_INSET = 0.18f;
    private static final float PLATE_RADIUS_FRACTION = 0.22f;
    private static final float SQUIRCLE_RADIUS_FRACTION = 0.24f;
    private static final float ROUNDED_RADIUS_FRACTION = 0.17f;
    private static final int MONOCHROME_ALPHA_MIN = 24;
    private static final int KNOCKOUT_THRESHOLD = 48;
    private static final int KNOCKOUT_FEATHER = 32;
    private static final int PLATE_CONFIDENCE_THRESHOLD = 45;
    private static final int MIN_WORK_SIZE_PX = 192;
    private static final int MAX_WORK_SIZE_PX = 512;
    private static final float TEXT_ONLY_FRACTION = 0.42f;
    private static final float FALLBACK_INITIAL_FRACTION = 0.48f;
    private static final float PLATE_INITIAL_FRACTION = 0.36f;

    private final PackageManager packageManager;
    private final Handler mainHandler;
    private final LruCache<String, Bitmap> cache;
    private final ExecutorService executor;
    private final ExternalIconPackLoader packLoader;
    private final Object pendingLock = new Object();
    private final Map<String, List<IconCallback>> pending = new HashMap<>();
    private volatile RenderConfig config = new RenderConfig(
        "", false, IconRenderMath.IconShape.FRAMELESS, 100, TINT_WHITE);
    private volatile boolean destroyed;

    public IconGrayscaleRenderer(Context context) {
        Context application = context.getApplicationContext();
        Context safeContext = application != null ? application : context;
        this.packageManager = safeContext.getPackageManager();
        this.mainHandler = new Handler(Looper.getMainLooper());
        int budget = IconRenderMath.computeCacheByteBudget(Runtime.getRuntime().maxMemory());
        this.cache = new LruCache<String, Bitmap>(budget) {
            @Override
            protected int sizeOf(String key, Bitmap value) {
                return IconRenderMath.computeIconByteCount(value.getWidth(), value.getHeight());
            }
        };
        this.executor = Executors.newFixedThreadPool(2, runnable -> {
            Thread thread = new Thread(runnable, "monoui-icons");
            thread.setDaemon(true);
            return thread;
        });
        ExternalIconPackLoader loader = null;
        try {
            loader = new ExternalIconPackLoader(safeContext);
            loader.setOnPackChangedListener(() -> {
                if (!destroyed) {
                    cache.evictAll();
                }
            });
        } catch (RuntimeException | OutOfMemoryError ignored) {
            loader = null;
        }
        this.packLoader = loader;
    }

    /**
     * Updates the volatile rendering configuration and evicts cached bitmaps
     * whenever a cache-affecting field changes. Safe to call from the UI thread.
     */
    public void configure(String selectedPackPackage, boolean forceMonoOnPack,
            IconRenderMath.IconShape shape, int iconScalePercent, int iconTintRgb) {
        RenderConfig next = new RenderConfig(selectedPackPackage, forceMonoOnPack, shape,
            iconScalePercent, iconTintRgb);
        RenderConfig current = config;
        config = next;
        if (current == null || !current.cacheEquals(next)) {
            cache.evictAll();
        }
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
        IconRenderMath.IconVisualStyle safeStyle = normalizeStyle(style);
        int safePx = clampPx(px);
        RenderConfig snapshot = config;
        String key = buildCacheKey(app, safeStyle, snapshot, safePx, currentDayOfMonth());
        Bitmap bitmap = cache.get(key);
        return bitmap != null && !bitmap.isRecycled() ? bitmap : null;
    }

    /**
     * Renders or returns a frameless/configured icon off the main thread and
     * delivers the bitmap through a main-thread callback guarded by the
     * destroyed flag. Pending requests for the same cache key are coalesced.
     */
    public void loadIcon(AppCatalogFilter.AppRecord app,
            IconRenderMath.IconVisualStyle style, int px, IconCallback callback) {
        if (app == null) {
            deliver(callback, null);
            return;
        }
        IconRenderMath.IconVisualStyle safeStyle = normalizeStyle(style);
        int safePx = clampPx(px);
        RenderConfig snapshot = config;
        String cacheKey = buildCacheKey(app, safeStyle, snapshot, safePx, currentDayOfMonth());
        Bitmap cached = cache.get(cacheKey);
        if (cached != null && !cached.isRecycled()) {
            deliver(callback, cached);
            return;
        }
        if (destroyed) {
            deliver(callback, null);
            return;
        }
        String pendingKey = buildPendingKey(app, safeStyle, snapshot, safePx);
        boolean shouldSubmit = false;
        synchronized (pendingLock) {
            if (destroyed) {
                deliver(callback, null);
                return;
            }
            List<IconCallback> waiting = pending.get(pendingKey);
            if (waiting == null) {
                waiting = new ArrayList<>();
                pending.put(pendingKey, waiting);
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
            executor.execute(() -> renderAndDeliver(
                app, safeStyle, snapshot, safePx, pendingKey));
        } catch (RejectedExecutionException e) {
            List<IconCallback> dropped;
            synchronized (pendingLock) {
                dropped = pending.remove(pendingKey);
            }
            if (dropped != null) {
                for (IconCallback cb : dropped) {
                    deliver(cb, null);
                }
            }
        }
    }

    private void renderAndDeliver(AppCatalogFilter.AppRecord app,
            IconRenderMath.IconVisualStyle style, RenderConfig snapshot, int px,
            String pendingKey) {
        if (destroyed) {
            synchronized (pendingLock) {
                pending.remove(pendingKey);
            }
            return;
        }
        int dayOfMonth = currentDayOfMonth();
        String cacheKey = buildCacheKey(app, style, snapshot, px, dayOfMonth);
        Bitmap rendered = cache.get(cacheKey);
        if (rendered == null || rendered.isRecycled()) {
            Bitmap fresh = renderIconInternal(packageManager, packLoader, app, style, snapshot,
                px, dayOfMonth);
            if (destroyed) {
                if (fresh != null && !fresh.isRecycled()) {
                    fresh.recycle();
                }
                synchronized (pendingLock) {
                    pending.remove(pendingKey);
                }
                return;
            }
            if (fresh != null) {
                cache.put(cacheKey, fresh);
                rendered = fresh;
            }
        }
        final Bitmap result = rendered;
        List<IconCallback> waiting;
        synchronized (pendingLock) {
            waiting = pending.remove(pendingKey);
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
     * Marks the renderer destroyed, drops pending work, shuts down the worker
     * pool, unregisters the pack callback, and evicts the cache.
     */
    public void shutdown() {
        destroyed = true;
        executor.shutdownNow();
        synchronized (pendingLock) {
            pending.clear();
        }
        if (packLoader != null) {
            packLoader.destroy();
        }
        cache.evictAll();
    }

    /**
     * Evicts the cache on UI-hidden/critical/low-memory trim signals. Levels at or
     * above 10 cover the running-low/critical/ui-hidden/background/moderate/complete
     * trim constants without referencing deprecated API-36 constants.
     */
    public void onTrimMemory(int level) {
        if (IconRenderMath.shouldEvictIconCacheOnTrim(level)) {
            cache.evictAll();
        }
    }

    /**
     * Synchronous fresh-render helper for legacy callers; reads current shape,
     * pack, force-mono, scale, and white tint from MonoPreferences. Must be called
     * from a background thread. Returns a caller-owned bitmap (never cached).
     */
    public static Bitmap renderForShortcut(Context appContext, AppCatalogFilter.AppRecord app,
            IconRenderMath.IconVisualStyle style, int px) {
        enforceOffMainThread();
        if (appContext == null) {
            return null;
        }
        MonoPreferences preferences = new MonoPreferences(appContext);
        return renderForShortcut(appContext, app, style, preferences.getIconShape(),
            preferences.getSelectedIconPackPackage(), preferences.getForceMonoOnPack(),
            preferences.getIconScalePercent(), TINT_WHITE, px);
    }

    /**
     * Three-tier fresh-render helper for pinned shortcuts and one-shot actions.
     * Throws if called on the main thread; returns a caller-owned bitmap.
     */
    public static Bitmap renderForShortcut(Context appContext, AppCatalogFilter.AppRecord app,
            IconRenderMath.IconVisualStyle style, IconRenderMath.IconShape shape,
            String packPackage, boolean forceMonoOnPack, int iconScalePercent,
            int iconTintRgb, int px) {
        enforceOffMainThread();
        if (appContext == null || app == null) {
            return null;
        }
        Context application = appContext.getApplicationContext();
        Context safeContext = application != null ? application : appContext;
        IconRenderMath.IconVisualStyle safeStyle = normalizeStyle(style);
        int safePx = clampPx(px);
        RenderConfig snapshot = new RenderConfig(packPackage, forceMonoOnPack, shape,
            iconScalePercent, iconTintRgb);
        ExternalIconPackLoader temporaryLoader = null;
        if (needsPackLoader(safeStyle, snapshot)) {
            try {
                temporaryLoader = new ExternalIconPackLoader(safeContext);
            } catch (RuntimeException | OutOfMemoryError ignored) {
                temporaryLoader = null;
            }
        }
        try {
            int dayOfMonth = currentDayOfMonth();
            return renderIconInternal(safeContext.getPackageManager(), temporaryLoader, app,
                safeStyle, snapshot, safePx, dayOfMonth);
        } catch (RuntimeException | OutOfMemoryError e) {
            return null;
        } finally {
            if (temporaryLoader != null) {
                temporaryLoader.destroy();
            }
        }
    }

    private static void enforceOffMainThread() {
        Looper mainLooper = Looper.getMainLooper();
        if (mainLooper != null && Looper.myLooper() == mainLooper) {
            throw new IllegalStateException("Icon rendering must run off the main thread");
        }
    }

    private static IconRenderMath.IconVisualStyle normalizeStyle(
            IconRenderMath.IconVisualStyle style) {
        if (style == null) {
            return IconRenderMath.IconVisualStyle.FRAMELESS_AUTO;
        }
        IconRenderMath.IconVisualStyle normalized =
            IconRenderMath.IconVisualStyle.fromString(style.name());
        return normalized != null ? normalized : IconRenderMath.IconVisualStyle.FRAMELESS_AUTO;
    }

    private static int clampPx(int px) {
        if (px <= 0) {
            return IconRenderMath.MIN_ICON_PX;
        }
        return Math.max(IconRenderMath.MIN_ICON_PX, Math.min(IconRenderMath.MAX_ICON_PX, px));
    }

    private static int currentDayOfMonth() {
        return Calendar.getInstance().get(Calendar.DAY_OF_MONTH);
    }

    private static String buildCacheKey(AppCatalogFilter.AppRecord app,
            IconRenderMath.IconVisualStyle style, RenderConfig snapshot, int px, int dayOfMonth) {
        return app.componentKey + "|" + style.name() + "|" + snapshot.packPackage + "|"
            + snapshot.tintRgb + "|" + snapshot.shape.name() + "|" + px + "|" + dayOfMonth
            + "|" + (snapshot.forceMonoOnPack ? 1 : 0) + "|" + snapshot.iconScalePercent;
    }

    private static String buildPendingKey(AppCatalogFilter.AppRecord app,
            IconRenderMath.IconVisualStyle style, RenderConfig snapshot, int px) {
        return app.componentKey + "|" + style.name() + "|" + snapshot.packPackage + "|"
            + snapshot.tintRgb + "|" + snapshot.shape.name() + "|" + px + "|"
            + (snapshot.forceMonoOnPack ? 1 : 0) + "|" + snapshot.iconScalePercent;
    }

    private static boolean usesTier1(IconRenderMath.IconVisualStyle style, RenderConfig snapshot) {
        return style == IconRenderMath.IconVisualStyle.EXTERNAL_PACK
            || (style == IconRenderMath.IconVisualStyle.FRAMELESS_AUTO
                && !snapshot.packPackage.isEmpty());
    }

    private static boolean needsPackLoader(IconRenderMath.IconVisualStyle style,
            RenderConfig snapshot) {
        return usesTier1(style, snapshot) && !snapshot.packPackage.isEmpty();
    }

    private static Bitmap renderIconInternal(PackageManager packageManager,
            ExternalIconPackLoader packLoader, AppCatalogFilter.AppRecord app,
            IconRenderMath.IconVisualStyle style, RenderConfig snapshot, int px,
            int dayOfMonth) {
        if (packageManager == null || app == null) {
            return null;
        }
        try {
            if (style == IconRenderMath.IconVisualStyle.TEXT_ONLY) {
                return renderTextOnly(app, px, snapshot);
            }
            if (style == IconRenderMath.IconVisualStyle.LEGACY_BOXED) {
                return renderLegacyBoxed(packageManager, app, px, snapshot);
            }
            if (usesTier1(style, snapshot)) {
                Bitmap tier1 = renderTier1Drawable(packLoader, app, px, snapshot, dayOfMonth);
                if (tier1 != null) {
                    return tier1;
                }
            }
            Drawable drawable = loadAppDrawable(packageManager, app);
            if (drawable == null) {
                return renderFallbackInitial(app, px, snapshot);
            }
            if (ApiCapabilities.supportsNativeMonochromeLayer(Build.VERSION.SDK_INT)
                    && drawable instanceof AdaptiveIconDrawable) {
                Bitmap tier2 = renderTier2Monochrome(drawable, px, snapshot);
                if (tier2 != null) {
                    return tier2;
                }
            }
            Bitmap tier3 = renderTier3Knockout(drawable, px, snapshot, style);
            if (tier3 != null) {
                return tier3;
            }
            return renderFallbackInitial(app, px, snapshot);
        } catch (OutOfMemoryError e) {
            return null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static Bitmap renderTier1Drawable(ExternalIconPackLoader packLoader,
            AppCatalogFilter.AppRecord app, int px, RenderConfig snapshot, int dayOfMonth) {
        if (packLoader == null || snapshot.packPackage.isEmpty()) {
            return null;
        }
        Drawable drawable;
        try {
            drawable = packLoader.loadIconDrawable(snapshot.packPackage, app.componentKey,
                app.packageName, dayOfMonth, px);
        } catch (RuntimeException | OutOfMemoryError e) {
            return null;
        }
        if (drawable == null) {
            return null;
        }
        Bitmap output = null;
        try {
            output = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(output);
            int saveCount = clipToShape(canvas, px, snapshot.shape);
            Drawable safe = drawable.mutate();
            if (snapshot.forceMonoOnPack) {
                safe.setColorFilter(new ColorMatrixColorFilter(new ColorMatrix(
                    WallpaperMath.buildGrayscaleColorMatrix(
                        WallpaperMath.BwFilterPreset.TRUE_GRAYSCALE))));
            }
            safe.setBounds(0, 0, px, px);
            safe.draw(canvas);
            canvas.restoreToCount(saveCount);
            Bitmap result = output;
            output = null;
            return result;
        } catch (RuntimeException | OutOfMemoryError e) {
            return null;
        } finally {
            if (output != null && !output.isRecycled()) {
                output.recycle();
            }
        }
    }

    @SuppressLint("NewApi")
    private static Drawable getNativeMonochromeLayer(Drawable drawable) {
        // ApiCapabilities.supportsNativeMonochromeLayer proves getMonochrome() exists (API 33+).
        if (!ApiCapabilities.supportsNativeMonochromeLayer(Build.VERSION.SDK_INT)
                || !(drawable instanceof AdaptiveIconDrawable)) {
            return null;
        }
        try {
            return ((AdaptiveIconDrawable) drawable).getMonochrome();
        } catch (RuntimeException | OutOfMemoryError e) {
            return null;
        }
    }

    private static Bitmap renderTier2Monochrome(Drawable drawable, int px, RenderConfig snapshot) {
        Drawable monochrome = getNativeMonochromeLayer(drawable);
        if (monochrome == null) {
            return null;
        }
        Bitmap source = null;
        Bitmap output = null;
        try {
            int workSize = computeWorkSize(px);
            source = Bitmap.createBitmap(workSize, workSize, Bitmap.Config.ARGB_8888);
            Canvas sourceCanvas = new Canvas(source);
            Drawable mono = monochrome.mutate();
            mono.setBounds(0, 0, workSize, workSize);
            mono.draw(sourceCanvas);
            int[] pixels = new int[workSize * workSize];
            source.getPixels(pixels, 0, workSize, 0, 0, workSize, workSize);
            if (!hasVisiblePixels(pixels, 1)) {
                return null;
            }
            int[] box = IconKnockoutMath.computeOpaqueBoundingBox(
                pixels, workSize, workSize, MONOCHROME_ALPHA_MIN);
            int contentW = Math.max(1, box[2] - box[0]);
            int contentH = Math.max(1, box[3] - box[1]);
            int[] dstSize = computeOpticalDestination(px, snapshot, contentW, contentH);
            int destW = dstSize[0];
            int destH = dstSize[1];
            float left = (px - destW) / 2f;
            float top = (px - destH) / 2f;
            output = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
            Canvas outCanvas = new Canvas(output);
            int saveCount = clipToShape(outCanvas, px, snapshot.shape);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            paint.setColorFilter(new PorterDuffColorFilter(
                snapshot.tintRgb, PorterDuff.Mode.SRC_IN));
            Rect srcRect = new Rect(box[0], box[1], box[2], box[3]);
            RectF dstRect = new RectF(left, top, left + destW, top + destH);
            outCanvas.drawBitmap(source, srcRect, dstRect, paint);
            outCanvas.restoreToCount(saveCount);
            Bitmap result = output;
            output = null;
            return result;
        } catch (RuntimeException | OutOfMemoryError e) {
            return null;
        } finally {
            if (source != null && !source.isRecycled()) {
                source.recycle();
            }
            if (output != null && !output.isRecycled()) {
                output.recycle();
            }
        }
    }

    private static Bitmap renderTier3Knockout(Drawable drawable, int px, RenderConfig snapshot,
            IconRenderMath.IconVisualStyle style) {
        Drawable sourceDrawable;
        if (drawable instanceof AdaptiveIconDrawable) {
            try {
                sourceDrawable = ((AdaptiveIconDrawable) drawable).getForeground();
            } catch (RuntimeException | OutOfMemoryError e) {
                return null;
            }
            if (sourceDrawable == null) {
                return null;
            }
        } else {
            sourceDrawable = drawable;
        }
        Bitmap source = null;
        Bitmap output = null;
        try {
            int workSize = computeWorkSize(px);
            source = Bitmap.createBitmap(workSize, workSize, Bitmap.Config.ARGB_8888);
            Canvas sourceCanvas = new Canvas(source);
            Drawable glyphSource = sourceDrawable.mutate();
            glyphSource.setBounds(0, 0, workSize, workSize);
            glyphSource.draw(sourceCanvas);
            int[] pixels = new int[workSize * workSize];
            source.getPixels(pixels, 0, workSize, 0, 0, workSize, workSize);
            int[] plate = IconKnockoutMath.sampleCornerPlateColor(pixels, workSize, workSize);
            if (plate != null && plate.length >= 4
                    && plate[3] >= PLATE_CONFIDENCE_THRESHOLD) {
                // Snapshot the original glyph pixels before knockout so a false-positive
                // plate removal can be rolled back to the frameless original.
                int[] originalPixels = pixels.clone();
                IconKnockoutMath.knockoutBackgroundToAlpha(pixels, workSize, workSize,
                    plate[0], plate[1], plate[2], KNOCKOUT_THRESHOLD, KNOCKOUT_FEATHER);
                int beforeOpaque = countVisiblePixels(
                    originalPixels, MONOCHROME_ALPHA_MIN);
                int afterOpaque = countVisiblePixels(pixels, MONOCHROME_ALPHA_MIN);
                if (afterOpaque == 0 || (long) afterOpaque * 100L < beforeOpaque) {
                    // Knockout erased all or >99% of visible pixels (ring/circle/plus/bar
                    // false positive): restore the snapshot and render it frameless.
                    pixels = originalPixels;
                }
            }
            boolean highContrast = style == IconRenderMath.IconVisualStyle.NOIR_GLYPH;
            IconKnockoutMath.convertToMonochromeGlyph(
                pixels, workSize, workSize, snapshot.tintRgb, highContrast);
            if (!hasVisiblePixels(pixels, 1)) {
                return null;
            }
            source.setPixels(pixels, 0, workSize, 0, 0, workSize, workSize);
            int[] box = IconKnockoutMath.computeOpaqueBoundingBox(
                pixels, workSize, workSize, MONOCHROME_ALPHA_MIN);
            int contentW = Math.max(1, box[2] - box[0]);
            int contentH = Math.max(1, box[3] - box[1]);
            int[] dstSize = computeOpticalDestination(px, snapshot, contentW, contentH);
            int destW = dstSize[0];
            int destH = dstSize[1];
            float left = (px - destW) / 2f;
            float top = (px - destH) / 2f;
            output = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
            Canvas outCanvas = new Canvas(output);
            int saveCount = clipToShape(outCanvas, px, snapshot.shape);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            Rect srcRect = new Rect(box[0], box[1], box[2], box[3]);
            RectF dstRect = new RectF(left, top, left + destW, top + destH);
            outCanvas.drawBitmap(source, srcRect, dstRect, paint);
            outCanvas.restoreToCount(saveCount);
            Bitmap result = output;
            output = null;
            return result;
        } catch (RuntimeException | OutOfMemoryError e) {
            return null;
        } finally {
            if (source != null && !source.isRecycled()) {
                source.recycle();
            }
            if (output != null && !output.isRecycled()) {
                output.recycle();
            }
        }
    }

    private static Bitmap renderTextOnly(AppCatalogFilter.AppRecord app, int px,
            RenderConfig snapshot) {
        Bitmap output = null;
        try {
            output = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(output);
            int saveCount = clipToShape(canvas, px, snapshot.shape);
            drawInitialGlyph(canvas, px, app != null ? app.label : "",
                snapshot.tintRgb, TEXT_ONLY_FRACTION);
            canvas.restoreToCount(saveCount);
            Bitmap result = output;
            output = null;
            return result;
        } catch (RuntimeException | OutOfMemoryError e) {
            return null;
        } finally {
            if (output != null && !output.isRecycled()) {
                output.recycle();
            }
        }
    }

    private static Bitmap renderFallbackInitial(AppCatalogFilter.AppRecord app, int px,
            RenderConfig snapshot) {
        Bitmap output = null;
        try {
            output = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(output);
            int saveCount = clipToShape(canvas, px, snapshot.shape);
            drawInitialGlyph(canvas, px, app != null ? app.label : "",
                snapshot.tintRgb, FALLBACK_INITIAL_FRACTION);
            canvas.restoreToCount(saveCount);
            Bitmap result = output;
            output = null;
            return result;
        } catch (RuntimeException | OutOfMemoryError e) {
            return null;
        } finally {
            if (output != null && !output.isRecycled()) {
                output.recycle();
            }
        }
    }

    private static Bitmap renderLegacyBoxed(PackageManager packageManager,
            AppCatalogFilter.AppRecord app, int px, RenderConfig snapshot) {
        Bitmap output = null;
        try {
            output = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(output);
            int saveCount = clipToShape(canvas, px, snapshot.shape);
            RectF plateRect = new RectF(0f, 0f, px, px);
            float radius = px * PLATE_RADIUS_FRACTION;
            drawPlate(canvas, plateRect, radius, PLATE_DARK, PLATE_DARK_STROKE, px);
            Drawable icon = loadAppDrawable(packageManager, app);
            if (icon != null) {
                int pad = Math.round(px * PLATE_INSET);
                Drawable safeIcon = icon.mutate();
                safeIcon.setColorFilter(new ColorMatrixColorFilter(new ColorMatrix(
                    WallpaperMath.buildGrayscaleColorMatrix(
                        WallpaperMath.BwFilterPreset.TRUE_GRAYSCALE))));
                safeIcon.setBounds(pad, pad, px - pad, px - pad);
                Path clip = new Path();
                clip.addRoundRect(plateRect, radius, radius, Path.Direction.CW);
                canvas.save();
                canvas.clipPath(clip);
                safeIcon.draw(canvas);
                canvas.restore();
            } else {
                drawInitialGlyph(canvas, px, app != null ? app.label : "",
                    IconRenderMath.selectBadgeForeground(PLATE_DARK), PLATE_INITIAL_FRACTION);
            }
            canvas.restoreToCount(saveCount);
            Bitmap result = output;
            output = null;
            return result;
        } catch (RuntimeException | OutOfMemoryError e) {
            return null;
        } finally {
            if (output != null && !output.isRecycled()) {
                output.recycle();
            }
        }
    }

    private static Drawable loadAppDrawable(PackageManager packageManager,
            AppCatalogFilter.AppRecord app) {
        if (packageManager == null || app == null || app.packageName.isEmpty()) {
            return null;
        }
        Drawable drawable = null;
        if (!app.className.isEmpty()) {
            try {
                drawable = packageManager.getActivityIcon(
                    new ComponentName(app.packageName, app.className));
            } catch (PackageManager.NameNotFoundException e) {
                drawable = null;
            } catch (OutOfMemoryError e) {
                drawable = null;
            } catch (RuntimeException e) {
                drawable = null;
            }
        }
        if (drawable == null) {
            try {
                drawable = packageManager.getApplicationIcon(app.packageName);
            } catch (PackageManager.NameNotFoundException e) {
                drawable = null;
            } catch (OutOfMemoryError e) {
                drawable = null;
            } catch (RuntimeException e) {
                drawable = null;
            }
        }
        return drawable;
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

    private static void drawInitialGlyph(Canvas canvas, int px, String label, int color,
            float textSizeFraction) {
        String initial = IconRenderMath.buildFallbackInitial(label);
        Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        textPaint.setColor(color);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        textPaint.setTextSize(px * textSizeFraction);
        Paint.FontMetrics metrics = textPaint.getFontMetrics();
        float baseline = px / 2f - (metrics.ascent + metrics.descent) / 2f;
        canvas.drawText(initial, px / 2f, baseline, textPaint);
    }

    private static int clipToShape(Canvas canvas, int px, IconRenderMath.IconShape shape) {
        int saveCount = canvas.save();
        if (shape == null || shape == IconRenderMath.IconShape.FRAMELESS) {
            return saveCount;
        }
        Path path = new Path();
        RectF bounds = new RectF(0f, 0f, px, px);
        switch (shape) {
            case CIRCLE:
                path.addCircle(px / 2f, px / 2f, px / 2f, Path.Direction.CW);
                break;
            case SQUIRCLE: {
                float radius = px * SQUIRCLE_RADIUS_FRACTION;
                path.addRoundRect(bounds, radius, radius, Path.Direction.CW);
                break;
            }
            case ROUNDED: {
                float radius = px * ROUNDED_RADIUS_FRACTION;
                path.addRoundRect(bounds, radius, radius, Path.Direction.CW);
                break;
            }
            case FRAMELESS:
            default:
                return saveCount;
        }
        canvas.clipPath(path);
        return saveCount;
    }

    private static int[] computeOpticalDestination(int px, RenderConfig snapshot,
            int contentW, int contentH) {
        float userScale = snapshot.iconScalePercent / 100f;
        int targetBoxPx = Math.round(px * IconRenderMath.computeOpticalFillFraction(userScale));
        targetBoxPx = Math.max(1, Math.min(px, targetBoxPx));
        int[] dstSize = IconRenderMath.computeOpticalDestinationSize(
            contentW, contentH, targetBoxPx);
        int dstW = dstSize != null && dstSize.length >= 2 ? dstSize[0] : 1;
        int dstH = dstSize != null && dstSize.length >= 2 ? dstSize[1] : 1;
        if (dstW < 1) {
            dstW = 1;
        }
        if (dstH < 1) {
            dstH = 1;
        }
        if (dstW > px) {
            dstW = px;
        }
        if (dstH > px) {
            dstH = px;
        }
        return new int[] {dstW, dstH};
    }

    private static int computeWorkSize(int px) {
        int doubled = px * 2;
        int bounded = Math.max(MIN_WORK_SIZE_PX, doubled);
        return Math.min(MAX_WORK_SIZE_PX, bounded);
    }

    private static int countVisiblePixels(int[] pixels, int alphaMin) {
        if (pixels == null) {
            return 0;
        }
        int count = 0;
        for (int pixel : pixels) {
            if (((pixel >>> 24) & 0xFF) >= alphaMin) {
                count++;
            }
        }
        return count;
    }

    private static boolean hasVisiblePixels(int[] pixels, int alphaMin) {
        if (pixels == null) {
            return false;
        }
        for (int pixel : pixels) {
            if (((pixel >>> 24) & 0xFF) >= alphaMin) {
                return true;
            }
        }
        return false;
    }

    private static final class RenderConfig {
        final String packPackage;
        final boolean forceMonoOnPack;
        final IconRenderMath.IconShape shape;
        final int iconScalePercent;
        final int tintRgb;

        RenderConfig(String packPackage, boolean forceMonoOnPack,
                IconRenderMath.IconShape shape, int iconScalePercent, int tintRgb) {
            this.packPackage = packPackage != null ? packPackage.trim() : "";
            this.forceMonoOnPack = forceMonoOnPack;
            this.shape = shape != null ? shape : IconRenderMath.IconShape.FRAMELESS;
            this.iconScalePercent = IconRenderMath.clampIconScalePercent(iconScalePercent);
            this.tintRgb = 0xFF000000 | (tintRgb & 0x00FFFFFF);
        }

        boolean cacheEquals(RenderConfig other) {
            if (other == null) {
                return false;
            }
            return forceMonoOnPack == other.forceMonoOnPack
                && iconScalePercent == other.iconScalePercent
                && tintRgb == other.tintRgb
                && shape == other.shape
                && packPackage.equals(other.packPackage);
        }
    }
}
