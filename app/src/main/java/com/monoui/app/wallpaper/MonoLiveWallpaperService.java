package com.monoui.app.wallpaper;

import android.app.WallpaperColors;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.service.wallpaper.WallpaperService;
import android.view.SurfaceHolder;

import com.monoui.app.core.LiveWallpaperRenderPolicy;
import com.monoui.app.core.MonoPreferences;
import com.monoui.app.core.WallpaperEngine;
import com.monoui.app.core.WallpaperMath;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

/**
 * Battery-safe static B&W live wallpaper. Renders only when the surface is created
 * or resized, when becoming visible while dirty, or when MonoPreferences change.
 * Photo decode / procedural render run on one daemon executor per Engine; the main
 * thread only draws the resulting bitmap, recycles it in finally, and always
 * unlocks and posts the canvas. Exposes custom WallpaperColors from LiveColorSeed.
 */
public class MonoLiveWallpaperService extends WallpaperService {

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private MonoPreferences preferences;
    private SharedPreferences.OnSharedPreferenceChangeListener preferenceListener;
    private volatile Engine activeEngine;
    private volatile boolean destroyed;

    @Override
    public void onCreate() {
        super.onCreate();
        destroyed = false;
        preferences = new MonoPreferences(this);
        preferenceListener = (sharedPreferences, key) -> {
            if (destroyed) {
                return;
            }
            if (key != null && !preferences.isLiveWallpaperPreferenceKey(key)) {
                return;
            }
            mainHandler.post(() -> {
                if (destroyed) {
                    return;
                }
                Engine engine = activeEngine;
                if (engine != null) {
                    engine.onPreferencesChanged();
                }
            });
        };
        preferences.registerListener(preferenceListener);
    }

    @Override
    public Engine onCreateEngine() {
        Engine engine = new Engine();
        activeEngine = engine;
        return engine;
    }

    @Override
    public void onDestroy() {
        destroyed = true;
        mainHandler.removeCallbacksAndMessages(null);
        if (preferences != null && preferenceListener != null) {
            preferences.unregisterListener(preferenceListener);
        }
        Engine engine = activeEngine;
        activeEngine = null;
        if (engine != null) {
            engine.tearDown();
        }
        super.onDestroy();
    }

    /**
     * Static single-surface engine. No animation loops or delayed redraws.
     */
    public class Engine extends WallpaperService.Engine {

        private final ExecutorService executor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "monoui-live-wallpaper");
            thread.setDaemon(true);
            return thread;
        });
        private final Handler engineHandler = new Handler(Looper.getMainLooper());
        private final Object deliveryLock = new Object();
        private final Set<Delivery> pendingDeliveries = new HashSet<>();
        private final Paint bitmapPaint =
            new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Rect srcRect = new Rect();
        private final Rect dstRect = new Rect();

        private volatile boolean destroyed;
        private volatile boolean visible;
        private volatile boolean dirty = true;
        private volatile boolean renderInFlight;
        private volatile int generation;
        private int surfaceWidth;
        private int surfaceHeight;

        @Override
        public void onCreate(SurfaceHolder surfaceHolder) {
            super.onCreate(surfaceHolder);
            updateSurfaceSize(surfaceHolder);
            dirty = true;
        }

        @Override
        public void onSurfaceCreated(SurfaceHolder holder) {
            super.onSurfaceCreated(holder);
            updateSurfaceSize(holder);
            dirty = true;
            if (visible) {
                requestRender();
            }
        }

        @Override
        public void onSurfaceChanged(SurfaceHolder holder, int format, int width, int height) {
            super.onSurfaceChanged(holder, format, width, height);
            surfaceWidth = width;
            surfaceHeight = height;
            dirty = true;
            if (visible) {
                requestRender();
            }
        }

        @Override
        public void onSurfaceDestroyed(SurfaceHolder holder) {
            super.onSurfaceDestroyed(holder);
            dirty = true;
            cancelPendingDeliveries();
        }

        @Override
        public void onVisibilityChanged(boolean visible) {
            super.onVisibilityChanged(visible);
            this.visible = visible;
            if (visible) {
                if (LiveWallpaperRenderPolicy.shouldRenderOnVisibilityGained(dirty)) {
                    requestRender();
                }
            } else {
                boolean hadPendingWork = cancelPendingDeliveries();
                if (LiveWallpaperRenderPolicy.shouldMarkDirtyAfterVisibilityLost(
                        hadPendingWork)) {
                    dirty = true;
                }
            }
        }

        @Override
        public WallpaperColors onComputeColors() {
            MonoPreferences prefs = preferences;
            if (prefs == null) {
                prefs = new MonoPreferences(MonoLiveWallpaperService.this);
            }
            WallpaperMath.LiveColorSeed seed = prefs.getLiveColorSeed();
            return new WallpaperColors(
                Color.valueOf(seed.primaryArgb),
                Color.valueOf(seed.secondaryArgb),
                Color.valueOf(seed.tertiaryArgb),
                WallpaperMath.computeLiveWallpaperHints(seed.darkBackground));
        }

        @Override
        public void onDestroy() {
            tearDown();
            if (activeEngine == this) {
                activeEngine = null;
            }
            super.onDestroy();
        }

        private void onPreferencesChanged() {
            if (destroyed) {
                return;
            }
            try {
                notifyColorsChanged();
            } catch (RuntimeException ignored) {
                // Some OEM hosts refuse color updates; visuals still redraw below.
            }
            dirty = true;
            if (visible) {
                requestRender();
            }
        }

        void tearDown() {
            synchronized (deliveryLock) {
                if (destroyed) {
                    return;
                }
                destroyed = true;
            }
            cancelPendingDeliveries();
            engineHandler.removeCallbacksAndMessages(null);
            executor.shutdownNow();
        }

        private void updateSurfaceSize(SurfaceHolder holder) {
            if (holder == null) {
                return;
            }
            try {
                Rect frame = holder.getSurfaceFrame();
                if (frame != null && frame.width() > 0 && frame.height() > 0) {
                    surfaceWidth = frame.width();
                    surfaceHeight = frame.height();
                }
            } catch (RuntimeException ignored) {
                // Surface frame is supplied by onSurfaceChanged on some devices.
            }
        }

        private void requestRender() {
            if (destroyed || !visible) {
                return;
            }
            int width = surfaceWidth;
            int height = surfaceHeight;
            if (!LiveWallpaperRenderPolicy.shouldRequestRender(
                    true, dirty, width, height)) {
                if (width <= 0 || height <= 0) {
                    dirty = true;
                }
                return;
            }
            dirty = false;
            renderInFlight = true;
            final int requestGeneration = ++generation;
            MonoPreferences prefs = preferences;
            if (prefs == null) {
                prefs = new MonoPreferences(MonoLiveWallpaperService.this);
            }
            final boolean usePhoto = prefs.isLiveWallpaperUsesPhoto();
            final File photoFile = WallpaperEngine.liveWallpaperFile(MonoLiveWallpaperService.this);
            final WallpaperMath.ProceduralStyle style = prefs.getWallpaperStyle();
            final int renderWidth = width;
            final int renderHeight = height;
            try {
                executor.execute(() -> renderBackground(
                    requestGeneration, renderWidth, renderHeight, usePhoto, photoFile, style));
            } catch (RejectedExecutionException e) {
                dirty = true;
            }
        }

        private void renderBackground(int requestGeneration, int width, int height,
                boolean usePhoto, File photoFile, WallpaperMath.ProceduralStyle style) {
            if (destroyed || requestGeneration != generation) {
                return;
            }
            Bitmap result = null;
            try {
                if (usePhoto && photoFile != null && photoFile.isFile()) {
                    try {
                        result = WallpaperEngine.decodeLiveWallpaperFile(
                            photoFile, width, height);
                    } catch (Throwable ignored) {
                        result = null;
                    }
                }
                if (result == null && !destroyed && requestGeneration == generation) {
                    result = WallpaperEngine.renderProceduralBitmap(style, width, height);
                }
            } catch (Throwable ignored) {
                if (result != null && !result.isRecycled()) {
                    result.recycle();
                }
                result = null;
            }
            scheduleDelivery(result, requestGeneration);
        }

        private void scheduleDelivery(Bitmap bitmap, int requestGeneration) {
            Delivery delivery = new Delivery(bitmap, requestGeneration);
            boolean rejected;
            synchronized (deliveryLock) {
                if (destroyed || requestGeneration != generation) {
                    rejected = true;
                } else {
                    pendingDeliveries.add(delivery);
                    rejected = false;
                }
            }
            if (rejected) {
                delivery.recycleBitmap();
                return;
            }
            if (!engineHandler.post(delivery)) {
                synchronized (deliveryLock) {
                    pendingDeliveries.remove(delivery);
                }
                delivery.recycleBitmap();
            }
        }

        private boolean cancelPendingDeliveries() {
            List<Delivery> toRecycle;
            boolean hadPendingWork;
            synchronized (deliveryLock) {
                hadPendingWork = renderInFlight || !pendingDeliveries.isEmpty();
                generation++;
                toRecycle = new ArrayList<>(pendingDeliveries);
                pendingDeliveries.clear();
                renderInFlight = false;
            }
            if (!toRecycle.isEmpty()) {
                engineHandler.removeCallbacksAndMessages(null);
                for (Delivery delivery : toRecycle) {
                    delivery.recycleBitmap();
                }
            }
            return hadPendingWork;
        }

        private void drawResult(Bitmap result) {
            final SurfaceHolder holder = getSurfaceHolder();
            Canvas canvas = null;
            try {
                if (holder != null) {
                    canvas = holder.lockCanvas();
                }
                if (canvas == null) {
                    return;
                }
                if (result == null || result.isRecycled()) {
                    canvas.drawColor(Color.BLACK);
                    return;
                }
                int targetWidth = canvas.getWidth();
                int targetHeight = canvas.getHeight();
                if (targetWidth <= 0 || targetHeight <= 0) {
                    canvas.drawColor(Color.BLACK);
                    return;
                }
                int[] crop;
                try {
                    crop = WallpaperMath.computeCenterCropRect(
                        result.getWidth(), result.getHeight(), targetWidth, targetHeight);
                } catch (IllegalArgumentException e) {
                    canvas.drawColor(Color.BLACK);
                    return;
                }
                srcRect.set(crop[0], crop[1], crop[2], crop[3]);
                dstRect.set(0, 0, targetWidth, targetHeight);
                canvas.drawBitmap(result, srcRect, dstRect, bitmapPaint);
            } catch (RuntimeException ignored) {
                // Surface disappeared between lock and draw; drop this frame safely.
            } finally {
                try {
                    if (result != null && !result.isRecycled()) {
                        result.recycle();
                    }
                } finally {
                    if (canvas != null && holder != null) {
                        try {
                            holder.unlockCanvasAndPost(canvas);
                        } catch (RuntimeException ignored) {
                            // Surface already released.
                        }
                    }
                }
            }
        }

        private final class Delivery implements Runnable {
            private Bitmap bitmap;
            private final int requestGeneration;

            Delivery(Bitmap bitmap, int requestGeneration) {
                this.bitmap = bitmap;
                this.requestGeneration = requestGeneration;
            }

            void recycleBitmap() {
                Bitmap toRecycle = bitmap;
                bitmap = null;
                if (toRecycle != null && !toRecycle.isRecycled()) {
                    toRecycle.recycle();
                }
            }

            @Override
            public void run() {
                synchronized (deliveryLock) {
                    if (!pendingDeliveries.remove(this)) {
                        return;
                    }
                }
                if (destroyed || requestGeneration != generation) {
                    recycleBitmap();
                    return;
                }
                Bitmap toDraw = bitmap;
                bitmap = null;
                try {
                    drawResult(toDraw);
                } finally {
                    if (requestGeneration == generation) {
                        renderInFlight = false;
                    }
                }
            }
        }
    }
}
