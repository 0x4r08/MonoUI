package com.monoui.app.core;

import android.app.WallpaperManager;
import android.content.ContentResolver;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.ImageDecoder;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Size;
import android.view.WindowManager;

import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

/**
 * Background B&W wallpaper pipeline: ImageDecoder (software + power-of-two sampling),
 * ColorMatrix tinting, center-crop, WallpaperManager apply, and zero-asset procedural
 * AMOLED wallpapers. All bitmap work runs on one single-thread executor; callbacks post
 * to the main looper. This class never writes theme_customization_overlay_packages.
 */
public final class WallpaperEngine {

    public interface ApplyCallback {
        void onComplete(boolean success, String message);
    }

    public interface PreviewCallback {
        void onPreview(Bitmap bitmap);
    }

    private static final int PREVIEW_WIDTH = 480;
    private static final int PREVIEW_HEIGHT = 300;
    private static final int PREVIEW_DECODE_MAX_EDGE = 1024;
    private static final int MAX_DECODE_LONG_EDGE = 3840;
    private static final int NOISE_SEED = 0x4D4F495A;
    private static final int NOISE_MIN_LUM = 6;
    private static final int NOISE_MAX_LUM = 44;
    private static final int DESIRED_MIN_WIDTH = 1080;
    private static final int DESIRED_MIN_HEIGHT = 1920;

    private final Context appContext;
    private final Handler mainHandler;
    private final Object lock = new Object();
    private ExecutorService executor;
    private boolean shutdown;

    public WallpaperEngine(Context context) {
        Context application = context.getApplicationContext();
        this.appContext = application != null ? application : context;
        this.mainHandler = new Handler(Looper.getMainLooper());
    }

    public void applyGallery(Uri uri, WallpaperMath.BwFilterPreset preset,
            WallpaperMath.WallpaperTarget target, ApplyCallback callback) {
        if (uri == null) {
            postApply(callback, false, "No photo selected");
            return;
        }
        final int[] bounds = resolveTargetBounds();
        final WallpaperMath.BwFilterPreset safePreset =
            preset != null ? preset : WallpaperMath.BwFilterPreset.TRUE_GRAYSCALE;
        final WallpaperMath.WallpaperTarget safeTarget =
            target != null ? target : WallpaperMath.WallpaperTarget.BOTH;
        ExecutorService exec = ensureExecutor();
        if (exec == null) {
            postApply(callback, false, "Wallpaper engine stopped");
            return;
        }
        try {
            exec.execute(() -> {
                boolean success = false;
                String message = "Could not apply wallpaper";
                Bitmap source = null;
                Bitmap output = null;
                try {
                    source = decodeSoftwareBitmap(uri, bounds[0], bounds[1], MAX_DECODE_LONG_EDGE);
                    output = renderFilteredWallpaper(source, safePreset, bounds[0], bounds[1]);
                    applyBitmap(output, safeTarget);
                    success = true;
                    message = "B&W wallpaper applied";
                } catch (Throwable ignored) {
                    success = false;
                    message = "Could not apply wallpaper";
                } finally {
                    if (source != null) {
                        source.recycle();
                    }
                    if (output != null) {
                        output.recycle();
                    }
                }
                postApply(callback, success, message);
            });
        } catch (RejectedExecutionException e) {
            postApply(callback, false, "Wallpaper engine stopped");
        }
    }

    public void applyProcedural(WallpaperMath.ProceduralStyle style,
            WallpaperMath.WallpaperTarget target, ApplyCallback callback) {
        final int[] bounds = resolveTargetBounds();
        final WallpaperMath.ProceduralStyle safeStyle =
            style != null ? style : WallpaperMath.ProceduralStyle.PURE_AMOLED;
        final WallpaperMath.WallpaperTarget safeTarget =
            target != null ? target : WallpaperMath.WallpaperTarget.BOTH;
        ExecutorService exec = ensureExecutor();
        if (exec == null) {
            postApply(callback, false, "Wallpaper engine stopped");
            return;
        }
        try {
            exec.execute(() -> {
                boolean success = false;
                String message = "Could not apply wallpaper";
                Bitmap output = null;
                try {
                    output = buildProceduralBitmap(safeStyle, bounds[0], bounds[1]);
                    applyBitmap(output, safeTarget);
                    success = true;
                    message = "Procedural B&W wallpaper applied";
                } catch (Throwable ignored) {
                    success = false;
                    message = "Could not apply wallpaper";
                } finally {
                    if (output != null) {
                        output.recycle();
                    }
                }
                postApply(callback, success, message);
            });
        } catch (RejectedExecutionException e) {
            postApply(callback, false, "Wallpaper engine stopped");
        }
    }

    public void loadProceduralPreview(WallpaperMath.ProceduralStyle style, PreviewCallback callback) {
        final WallpaperMath.ProceduralStyle safeStyle =
            style != null ? style : WallpaperMath.ProceduralStyle.PURE_AMOLED;
        ExecutorService exec = ensureExecutor();
        if (exec == null) {
            return;
        }
        try {
            exec.execute(() -> {
                Bitmap preview = null;
                try {
                    preview = buildProceduralBitmap(safeStyle, PREVIEW_WIDTH, PREVIEW_HEIGHT);
                } catch (Throwable ignored) {
                    preview = null;
                }
                deliverPreview(callback, preview);
            });
        } catch (RejectedExecutionException ignored) {
            // Engine shut down; no preview is delivered.
        }
    }

    public void loadGalleryPreview(Uri uri, WallpaperMath.BwFilterPreset preset, PreviewCallback callback) {
        if (uri == null) {
            deliverPreview(callback, null);
            return;
        }
        final WallpaperMath.BwFilterPreset safePreset =
            preset != null ? preset : WallpaperMath.BwFilterPreset.TRUE_GRAYSCALE;
        ExecutorService exec = ensureExecutor();
        if (exec == null) {
            return;
        }
        try {
            exec.execute(() -> {
                Bitmap source = null;
                Bitmap preview = null;
                try {
                    source = decodeSoftwareBitmap(
                        uri, PREVIEW_WIDTH, PREVIEW_HEIGHT, PREVIEW_DECODE_MAX_EDGE);
                    preview = renderFilteredWallpaper(
                        source, safePreset, PREVIEW_WIDTH, PREVIEW_HEIGHT);
                } catch (Throwable ignored) {
                    preview = null;
                } finally {
                    if (source != null) {
                        source.recycle();
                    }
                }
                deliverPreview(callback, preview);
            });
        } catch (RejectedExecutionException ignored) {
            // Engine shut down; no preview is delivered.
        }
    }

    /**
     * Stops accepting new work, interrupts the worker and clears the executor reference.
     */
    public void shutdown() {
        ExecutorService toShutdown;
        synchronized (lock) {
            shutdown = true;
            toShutdown = executor;
            executor = null;
        }
        if (toShutdown != null) {
            toShutdown.shutdownNow();
        }
    }

    private void deliverPreview(PreviewCallback callback, Bitmap preview) {
        mainHandler.post(() -> {
            if (callback == null) {
                if (preview != null) {
                    preview.recycle();
                }
                return;
            }
            callback.onPreview(preview);
        });
    }

    private void postApply(ApplyCallback callback, boolean success, String message) {
        if (callback == null) {
            return;
        }
        mainHandler.post(() -> callback.onComplete(success, message));
    }

    private ExecutorService ensureExecutor() {
        synchronized (lock) {
            if (shutdown) {
                return null;
            }
            if (executor == null) {
                executor = Executors.newSingleThreadExecutor(runnable -> {
                    Thread thread = new Thread(runnable, "monoui-wallpaper");
                    thread.setDaemon(true);
                    return thread;
                });
            }
            return executor;
        }
    }

    private int[] resolveTargetBounds() {
        try {
            WindowManager windowManager =
                (WindowManager) appContext.getSystemService(Context.WINDOW_SERVICE);
            if (windowManager != null) {
                Rect bounds = windowManager.getCurrentWindowMetrics().getBounds();
                boolean largeScreen =
                    appContext.getResources().getConfiguration().smallestScreenWidthDp >= 600;
                return WallpaperMath.computeTargetWallpaperBounds(
                    bounds.width(), bounds.height(),
                    DESIRED_MIN_WIDTH, DESIRED_MIN_HEIGHT, largeScreen);
            }
        } catch (Throwable ignored) {
            // Fall through to the deterministic 1080x2400 fallback.
        }
        return WallpaperMath.computeTargetWallpaperBounds(
            0, 0, DESIRED_MIN_WIDTH, DESIRED_MIN_HEIGHT, false);
    }

    private Bitmap decodeSoftwareBitmap(Uri uri, int targetW, int targetH, int maxEdge)
            throws IOException {
        ContentResolver resolver = appContext.getContentResolver();
        ImageDecoder.Source source = ImageDecoder.createSource(resolver, uri);
        Bitmap decoded = ImageDecoder.decodeBitmap(source, (decoder, info, src) -> {
            int sample = 1;
            Size size = info.getSize();
            if (size != null && size.getWidth() > 0 && size.getHeight() > 0) {
                sample = WallpaperMath.computeDownsampleFactor(
                    size.getWidth(), size.getHeight(), targetW, targetH);
                long maxDim = Math.max(size.getWidth(), size.getHeight());
                while (sample <= (Integer.MAX_VALUE >> 1)
                        && ceilDiv(maxDim, sample) > maxEdge) {
                    sample <<= 1;
                }
            }
            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            decoder.setMutableRequired(true);
            decoder.setTargetSampleSize(sample);
        });
        if (decoded == null) {
            throw new IOException("ImageDecoder returned no bitmap");
        }
        boolean software = decoded.getConfig() != null
            && decoded.getConfig() != Bitmap.Config.HARDWARE;
        long decodedLongEdge = Math.max(decoded.getWidth(), decoded.getHeight());
        int allowedLongEdge = Math.max(maxEdge, Math.max(targetW, targetH));
        if (!decoded.isMutable() || !software || decodedLongEdge > allowedLongEdge) {
            decoded.recycle();
            throw new IOException("Decoded bitmap failed software/memory checks");
        }
        return decoded;
    }

    private static long ceilDiv(long value, long divisor) {
        return (value + divisor - 1L) / divisor;
    }

    private Bitmap renderFilteredWallpaper(Bitmap source, WallpaperMath.BwFilterPreset preset,
            int targetW, int targetH) {
        Bitmap output = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888);
        try {
            Canvas canvas = new Canvas(output);
            canvas.drawColor(Color.BLACK);
            float[] matrix = WallpaperMath.buildGrayscaleColorMatrix(preset);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            paint.setColorFilter(new ColorMatrixColorFilter(new ColorMatrix(matrix)));
            int[] crop = WallpaperMath.computeCenterCropRect(
                source.getWidth(), source.getHeight(), targetW, targetH);
            Rect srcRect = new Rect(crop[0], crop[1], crop[2], crop[3]);
            Rect dstRect = new Rect(0, 0, targetW, targetH);
            canvas.drawBitmap(source, srcRect, dstRect, paint);
            return output;
        } catch (Throwable t) {
            output.recycle();
            throw t instanceof RuntimeException ? (RuntimeException) t
                : new IllegalStateException("Failed to render wallpaper", t);
        }
    }

    private void applyBitmap(Bitmap bitmap, WallpaperMath.WallpaperTarget target) throws IOException {
        int flags;
        switch (target) {
            case HOME:
                flags = WallpaperManager.FLAG_SYSTEM;
                break;
            case LOCK:
                flags = WallpaperManager.FLAG_LOCK;
                break;
            case BOTH:
            default:
                flags = WallpaperManager.FLAG_SYSTEM | WallpaperManager.FLAG_LOCK;
                break;
        }
        WallpaperManager manager = WallpaperManager.getInstance(appContext);
        manager.setBitmap(bitmap, null, true, flags);
    }

    private Bitmap buildProceduralBitmap(WallpaperMath.ProceduralStyle style, int width, int height) {
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        try {
            Canvas canvas = new Canvas(bitmap);
            switch (style) {
                case MINIMAL_GRID:
                    drawMinimalGrid(canvas, width, height, bitmap);
                    break;
                case MONO_NOISE:
                    drawMonoNoise(bitmap, width, height);
                    break;
                case VIGNETTE_SLATE:
                    drawVignetteSlate(canvas, width, height);
                    break;
                case PURE_AMOLED:
                default:
                    canvas.drawColor(Color.BLACK);
                    break;
            }
            return bitmap;
        } catch (Throwable t) {
            bitmap.recycle();
            throw t instanceof RuntimeException ? (RuntimeException) t
                : new IllegalStateException("Failed to generate procedural wallpaper", t);
        }
    }

    private static void drawMinimalGrid(Canvas canvas, int width, int height, Bitmap bitmap) {
        canvas.drawColor(0xFF030303);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(0xFF1F1F1F);
        paint.setStrokeWidth(Math.max(1f, Math.min(width, height) / 360f));
        float spacing = Math.max(24f, Math.min(width, height) / 8f);
        for (float x = spacing; x < width; x += spacing) {
            canvas.drawLine(x, 0f, x, height, paint);
        }
        for (float y = spacing; y < height; y += spacing) {
            canvas.drawLine(0f, y, width, y, paint);
        }
        Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        dotPaint.setColor(0xFF8A8A8A);
        float radius = Math.max(2f, Math.min(width, height) / 120f);
        canvas.drawCircle(width * 0.5f, height * 0.42f, radius, dotPaint);
    }

    private static void drawMonoNoise(Bitmap bitmap, int width, int height) {
        int[] pixels = WallpaperMath.generateNoisePixels(
            width, height, NOISE_SEED, NOISE_MIN_LUM, NOISE_MAX_LUM);
        bitmap.setPixels(pixels, 0, width, 0, 0, width, height);
    }

    private static void drawVignetteSlate(Canvas canvas, int width, int height) {
        RadialGradient gradient = new RadialGradient(
            width * 0.5f,
            height * 0.42f,
            Math.max(width, height) * 0.75f,
            new int[] {0xFF3C3C3C, 0xFF161616, 0xFF020202},
            new float[] {0f, 0.55f, 1f},
            Shader.TileMode.CLAMP);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setShader(gradient);
        canvas.drawRect(0f, 0f, width, height, paint);
    }

}
