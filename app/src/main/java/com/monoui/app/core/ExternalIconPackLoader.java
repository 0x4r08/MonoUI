package com.monoui.app.core;

import android.annotation.SuppressLint;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.LauncherApps;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Resources;
import android.content.res.XmlResourceParser;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.UserHandle;
import android.util.DisplayMetrics;

import org.xmlpull.v1.XmlPullParser;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tier 1 external icon-pack loader: discovers installed launcher icon packs via
 * the manifest-declared theme intent queries, parses appfilter.xml through the
 * XXE-hardened bounded AppFilterParser, loads pack drawables through
 * createPackageContext(pkg, 0), and deterministically composes
 * iconback/iconmask/iconupon fallbacks. All cross-package resource access is
 * fail-closed and never happens on the UI thread.
 */
@SuppressLint("DiscouragedApi")
public final class ExternalIconPackLoader {

    /** Standard launcher icon-pack theme actions matching AndroidManifest queries. */
    private static final String[] THEME_ACTIONS = {
        "org.adw.launcher.THEMES",
        "org.adw.launcher.icons.ACTION_PICK_ICON",
        "com.novalauncher.THEME",
        "com.teslacoilsw.launcher.THEME",
        "com.anddoes.launcher.THEME",
        "com.gau.go.launcherex.theme",
        "net.oneplus.launcher.icons.ICONPACK"
    };

    private static final String ICON_PACK_STUDIO_PACKAGE = "ginlemon.iconpackstudio";
    private static final String APPFILTER_ASSET_NAME = "appfilter.xml";
    private static final int MAX_XML_EVENTS = 500000;
    private static final int MAX_COMPOSITE_PX = 1024;
    private static final int DEFAULT_COMPOSITE_PX = 96;
    private static final AppFilterParser.AppFilterData EMPTY_FILTER_DATA =
        new AppFilterParser.AppFilterBuilder().build();

    /** Immutable discovered-pack descriptor. */
    public static final class IconPackInfo {
        public final String packageName;
        public final String label;
        public final String versionName;

        public IconPackInfo(String packageName, String label, String versionName) {
            this.packageName = packageName != null ? packageName : "";
            String safeLabel = label != null ? label.trim() : "";
            this.label = !safeLabel.isEmpty() ? safeLabel : this.packageName;
            this.versionName = versionName != null ? versionName : "";
        }
    }

    private final Context appContext;
    private final PackageManager packageManager;
    private final Handler mainHandler;
    private final LauncherApps launcherApps;
    private final LauncherApps.Callback launcherCallback;
    private final ConcurrentHashMap<String, AppFilterParser.AppFilterData> filterCache =
        new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Context> packContextCache =
        new ConcurrentHashMap<>();
    private volatile Runnable onPackChangedListener;
    private volatile boolean destroyed;

    public ExternalIconPackLoader(Context context) {
        Context application = context != null ? context.getApplicationContext() : null;
        this.appContext = application != null ? application : context;
        this.packageManager = appContext != null ? appContext.getPackageManager() : null;
        this.mainHandler = new Handler(Looper.getMainLooper());
        LauncherApps service = null;
        if (appContext != null) {
            try {
                service = (LauncherApps) appContext.getSystemService(
                    Context.LAUNCHER_APPS_SERVICE);
            } catch (RuntimeException ignored) {
                service = null;
            }
        }
        this.launcherApps = service;
        this.launcherCallback = new LauncherApps.Callback() {
            @Override
            public void onPackageAdded(String packageName, UserHandle user) {
                handlePackageChanged(packageName);
            }

            @Override
            public void onPackageRemoved(String packageName, UserHandle user) {
                handlePackageChanged(packageName);
            }

            @Override
            public void onPackageChanged(String packageName, UserHandle user) {
                handlePackageChanged(packageName);
            }

            @Override
            public void onPackagesAvailable(String[] packageNames, UserHandle user,
                    boolean replacing) {
                handlePackagesChanged(packageNames);
            }

            @Override
            public void onPackagesUnavailable(String[] packageNames, UserHandle user,
                    boolean replacing) {
                handlePackagesChanged(packageNames);
            }

            @Override
            public void onPackagesSuspended(String[] packageNames, UserHandle user) {
                handlePackagesChanged(packageNames);
            }

            @Override
            public void onPackagesUnsuspended(String[] packageNames, UserHandle user) {
                handlePackagesChanged(packageNames);
            }
        };
        if (launcherApps != null) {
            try {
                launcherApps.registerCallback(launcherCallback, mainHandler);
            } catch (RuntimeException ignored) {
                // Discovery/invalidation still works if callbacks are unavailable.
            }
        }
    }

    /** Returns the installed icon packs sorted by label, then package name. */
    public List<IconPackInfo> discoverPacks() {
        List<IconPackInfo> packs = new ArrayList<>();
        if (destroyed || packageManager == null) {
            return packs;
        }
        String ownPackage = appContext != null ? appContext.getPackageName() : "";
        Map<String, ResolveInfo> found = new LinkedHashMap<>();
        for (String action : THEME_ACTIONS) {
            try {
                Intent intent = new Intent(action);
                List<ResolveInfo> resolved = queryThemeIntent(packageManager, intent);
                if (resolved == null) {
                    continue;
                }
                for (ResolveInfo info : resolved) {
                    if (info == null || info.activityInfo == null) {
                        continue;
                    }
                    String pkg = info.activityInfo.packageName;
                    if (pkg == null || pkg.isEmpty() || pkg.equals(ownPackage)) {
                        continue;
                    }
                    if (!found.containsKey(pkg)) {
                        found.put(pkg, info);
                    }
                }
            } catch (RuntimeException ignored) {
                // Skip an action that the package manager cannot resolve.
            }
        }
        for (Map.Entry<String, ResolveInfo> entry : found.entrySet()) {
            String pkg = entry.getKey();
            PackageInfo packageInfo = getPackageInfoSafe(pkg, packageManager);
            String label = loadPackLabel(pkg, entry.getValue(), packageInfo);
            String version = packageInfo != null && packageInfo.versionName != null
                ? packageInfo.versionName : "";
            packs.add(new IconPackInfo(pkg, label, version));
        }
        Collections.sort(packs, (left, right) -> {
            int labelCompare = left.label.toLowerCase(Locale.ROOT)
                .compareTo(right.label.toLowerCase(Locale.ROOT));
            if (labelCompare != 0) {
                return labelCompare;
            }
            return left.packageName.compareTo(right.packageName);
        });
        return packs;
    }

    private String loadPackLabel(String pkg, ResolveInfo info, PackageInfo packageInfo) {
        if (info != null && packageManager != null) {
            try {
                CharSequence label = info.loadLabel(packageManager);
                if (label != null && !label.toString().trim().isEmpty()) {
                    return label.toString().trim();
                }
            } catch (RuntimeException ignored) {
                // Fall through to package label.
            }
        }
        if (packageInfo != null && packageInfo.applicationInfo != null && packageManager != null) {
            try {
                CharSequence label = packageManager.getApplicationLabel(
                    packageInfo.applicationInfo);
                if (label != null && !label.toString().trim().isEmpty()) {
                    return label.toString().trim();
                }
            } catch (RuntimeException ignored) {
                // Fall through to package name.
            }
        }
        return pkg;
    }

    /** Returns true only when Icon Pack Studio is installed on this device. */
    public static boolean isIconPackStudioInstalled(Context context) {
        if (context == null) {
            return false;
        }
        Context application = context.getApplicationContext();
        Context safe = application != null ? application : context;
        PackageManager pm = safe.getPackageManager();
        if (pm == null) {
            return false;
        }
        return getPackageInfoSafe(ICON_PACK_STUDIO_PACKAGE, pm) != null;
    }

    @SuppressWarnings("deprecation")
    private static List<ResolveInfo> queryThemeIntent(PackageManager pm, Intent intent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L));
        }
        return pm.queryIntentActivities(intent, 0);
    }

    @SuppressWarnings("deprecation")
    private static PackageInfo getPackageInfoSafe(String pkg, PackageManager pm) {
        if (pkg == null || pkg.isEmpty() || pm == null) {
            return null;
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                return pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0L));
            }
            return pm.getPackageInfo(pkg, 0);
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * Resolves an app drawable from the selected pack, returning null when the
     * pack is unavailable, has no matching entry/fallback, or fails to load.
     * Call only from a background thread.
     */
    public Drawable loadIconDrawable(String packPackage, String componentKey,
            String appPackageName, int dayOfMonth, int iconPx) {
        if (destroyed) {
            return null;
        }
        String pkg = packPackage != null ? packPackage.trim() : "";
        if (pkg.isEmpty()) {
            return null;
        }
        try {
            Context packContext = getPackContext(pkg);
            if (packContext == null) {
                return null;
            }
            AppFilterParser.AppFilterData data = getAppFilterData(pkg, packContext);
            if (data == null) {
                return null;
            }
            String drawableName = data.resolveDrawable(componentKey, appPackageName, dayOfMonth);
            if (drawableName != null) {
                return loadPackDrawable(packContext, pkg, drawableName);
            }
            if (!hasFallbackAssets(data)) {
                return null;
            }
            Drawable appIcon = loadSystemAppIcon(componentKey, appPackageName);
            if (appIcon == null) {
                return null;
            }
            return composeFallbackDrawable(packContext, pkg, data, componentKey, appIcon, iconPx);
        } catch (OutOfMemoryError e) {
            return null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private Context getPackContext(String pkg) {
        Context cached = packContextCache.get(pkg);
        if (cached != null) {
            return cached;
        }
        if (appContext == null) {
            return null;
        }
        try {
            Context created = appContext.createPackageContext(pkg, 0);
            if (created != null) {
                Context previous = packContextCache.putIfAbsent(pkg, created);
                return previous != null ? previous : created;
            }
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        } catch (OutOfMemoryError e) {
            return null;
        } catch (RuntimeException e) {
            return null;
        }
        return null;
    }

    private AppFilterParser.AppFilterData getAppFilterData(String pkg, Context packContext) {
        AppFilterParser.AppFilterData cached = filterCache.get(pkg);
        if (cached != null) {
            return cached;
        }
        AppFilterParser.AppFilterData parsed = loadAppFilter(pkg, packContext);
        if (parsed == null) {
            parsed = EMPTY_FILTER_DATA;
        }
        AppFilterParser.AppFilterData previous = filterCache.putIfAbsent(pkg, parsed);
        return previous != null ? previous : parsed;
    }

    private AppFilterParser.AppFilterData loadAppFilter(String pkg, Context packContext) {
        Resources resources = null;
        try {
            resources = packContext.getResources();
        } catch (RuntimeException ignored) {
            resources = null;
        }
        if (resources != null) {
            AppFilterParser.AppFilterData xmlData = parseXmlResource(pkg, resources);
            if (xmlData != null) {
                return xmlData;
            }
            AppFilterParser.AppFilterData rawData = parseRawResource(pkg, resources);
            if (rawData != null) {
                return rawData;
            }
        }
        return parseAssetFile(packContext);
    }

    private AppFilterParser.AppFilterData parseXmlResource(String pkg, Resources resources) {
        XmlResourceParser parser = null;
        try {
            int id = resources.getIdentifier("appfilter", "xml", pkg);
            if (id == 0) {
                return null;
            }
            parser = resources.getXml(id);
            AppFilterParser.AppFilterBuilder builder = new AppFilterParser.AppFilterBuilder();
            int event = parser.getEventType();
            int events = 0;
            while (event != XmlPullParser.END_DOCUMENT) {
                events++;
                if (events > MAX_XML_EVENTS) {
                    return null;
                }
                if (event == XmlPullParser.START_TAG) {
                    String tag = parser.getName();
                    Map<String, String> attrs = new LinkedHashMap<>();
                    int count = parser.getAttributeCount();
                    for (int i = 0; i < count; i++) {
                        String key = parser.getAttributeName(i);
                        if (key == null) {
                            continue;
                        }
                        int colon = key.lastIndexOf(':');
                        if (colon >= 0) {
                            key = key.substring(colon + 1);
                        }
                        if (key.isEmpty()) {
                            continue;
                        }
                        attrs.put(key, parser.getAttributeValue(i));
                    }
                    builder.onElement(tag, attrs);
                }
                event = parser.next();
            }
            return builder.build();
        } catch (OutOfMemoryError e) {
            return null;
        } catch (Exception e) {
            return null;
        } finally {
            if (parser != null) {
                try {
                    parser.close();
                } catch (Exception ignored) {
                    // Resource parser close is best effort.
                }
            }
        }
    }

    private AppFilterParser.AppFilterData parseRawResource(String pkg, Resources resources) {
        try {
            int id = resources.getIdentifier("appfilter", "raw", pkg);
            if (id == 0) {
                return null;
            }
            try (InputStream in = resources.openRawResource(id)) {
                return AppFilterParser.parseXmlStream(in);
            }
        } catch (OutOfMemoryError e) {
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    private AppFilterParser.AppFilterData parseAssetFile(Context packContext) {
        try (InputStream in = packContext.getAssets().open(APPFILTER_ASSET_NAME)) {
            return AppFilterParser.parseXmlStream(in);
        } catch (OutOfMemoryError e) {
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    private Drawable loadPackDrawable(Context packContext, String pkg, String drawableName) {
        if (drawableName == null || drawableName.isEmpty()) {
            return null;
        }
        try {
            Resources resources = packContext.getResources();
            if (resources == null) {
                return null;
            }
            int id = resources.getIdentifier(drawableName, "drawable", pkg);
            if (id == 0) {
                id = resources.getIdentifier(drawableName, "mipmap", pkg);
            }
            if (id == 0) {
                return null;
            }
            Drawable drawable = null;
            try {
                DisplayMetrics metrics = resources.getDisplayMetrics();
                int density = metrics != null && metrics.densityDpi > 0
                    ? metrics.densityDpi : DisplayMetrics.DENSITY_DEFAULT;
                drawable = resources.getDrawableForDensity(id, density, null);
            } catch (Resources.NotFoundException e) {
                drawable = null;
            }
            if (drawable == null) {
                try {
                    drawable = packContext.getDrawable(id);
                } catch (Resources.NotFoundException e) {
                    drawable = null;
                }
            }
            return drawable != null ? drawable.mutate() : null;
        } catch (OutOfMemoryError e) {
            return null;
        } catch (SecurityException e) {
            return null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static boolean hasFallbackAssets(AppFilterParser.AppFilterData data) {
        if (data == null) {
            return false;
        }
        return !data.iconBacks.isEmpty()
            || data.iconMask != null
            || data.iconUpon != null
            || Math.abs(data.scaleFactor - AppFilterParser.DEFAULT_SCALE_FACTOR) > 0.0001f;
    }

    private Drawable loadSystemAppIcon(String componentKey, String appPackageName) {
        PackageManager pm = packageManager;
        if (pm == null) {
            return null;
        }
        String pkg = null;
        String cls = null;
        if (componentKey != null && !componentKey.trim().isEmpty()) {
            String raw = componentKey.trim();
            int slash = raw.indexOf('/');
            if (slash > 0 && slash == raw.lastIndexOf('/') && slash < raw.length() - 1) {
                String parsedPkg = raw.substring(0, slash);
                String parsedCls = raw.substring(slash + 1);
                if (parsedCls.startsWith(".")) {
                    parsedCls = parsedPkg + parsedCls;
                }
                pkg = parsedPkg;
                cls = parsedCls;
            }
        }
        if (pkg == null && appPackageName != null && !appPackageName.trim().isEmpty()) {
            pkg = appPackageName.trim();
        }
        if (pkg == null || pkg.isEmpty()) {
            return null;
        }
        if (cls != null && !cls.isEmpty()) {
            try {
                Drawable drawable = pm.getActivityIcon(new ComponentName(pkg, cls));
                if (drawable != null) {
                    return drawable;
                }
            } catch (PackageManager.NameNotFoundException e) {
                // Fall through to the application icon.
            } catch (RuntimeException e) {
                // Fall through to the application icon.
            }
        }
        try {
            return pm.getApplicationIcon(pkg);
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private Drawable composeFallbackDrawable(Context packContext, String pkg,
            AppFilterParser.AppFilterData data, String componentKey, Drawable appIcon,
            int iconPx) {
        int px = iconPx > 0 ? Math.min(iconPx, MAX_COMPOSITE_PX) : DEFAULT_COMPOSITE_PX;
        Bitmap content = null;
        Bitmap masked = null;
        try {
            content = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
            Canvas contentCanvas = new Canvas(content);
            Drawable back = selectIconBack(packContext, pkg, data, componentKey);
            if (back != null) {
                drawFullBounds(contentCanvas, back, px);
            }
            Drawable app = appIcon.mutate();
            int appSize = Math.max(1, Math.round(px * data.scaleFactor));
            int left = (px - appSize) / 2;
            int top = (px - appSize) / 2;
            app.setBounds(left, top, left + appSize, top + appSize);
            app.draw(contentCanvas);

            Bitmap result = content;
            boolean contentIsResult = true;
            if (data.iconMask != null) {
                Drawable maskDrawable = loadPackDrawable(packContext, pkg, data.iconMask);
                if (maskDrawable != null) {
                    masked = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
                    Canvas maskCanvas = new Canvas(masked);
                    drawFullBounds(maskCanvas, maskDrawable, px);
                    Paint inPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
                    inPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN));
                    maskCanvas.drawBitmap(content, 0f, 0f, inPaint);
                    result = masked;
                    contentIsResult = false;
                }
            }
            if (data.iconUpon != null) {
                Drawable upon = loadPackDrawable(packContext, pkg, data.iconUpon);
                if (upon != null) {
                    drawFullBounds(new Canvas(result), upon, px);
                }
            }
            Resources hostResources = appContext != null ? appContext.getResources() : null;
            BitmapDrawable output = new BitmapDrawable(hostResources, result);
            if (contentIsResult) {
                content = null;
            } else {
                masked = null;
            }
            return output;
        } finally {
            if (content != null && !content.isRecycled()) {
                content.recycle();
            }
            if (masked != null && !masked.isRecycled()) {
                masked.recycle();
            }
        }
    }

    private Drawable selectIconBack(Context packContext, String pkg,
            AppFilterParser.AppFilterData data, String componentKey) {
        if (data.iconBacks.isEmpty()) {
            return null;
        }
        int hash = componentKey != null ? componentKey.hashCode() : 0;
        int index = Math.floorMod(hash, data.iconBacks.size());
        return loadPackDrawable(packContext, pkg, data.iconBacks.get(index));
    }

    private static void drawFullBounds(Canvas canvas, Drawable drawable, int px) {
        if (drawable == null) {
            return;
        }
        Drawable safe = drawable.mutate();
        safe.setBounds(0, 0, px, px);
        safe.draw(canvas);
    }

    /** Drops cached appfilter data and package context for one pack. */
    public void invalidate(String packageName) {
        String pkg = packageName != null ? packageName.trim() : "";
        if (pkg.isEmpty()) {
            return;
        }
        filterCache.remove(pkg);
        packContextCache.remove(pkg);
    }

    /** Drops all cached pack data and package contexts. */
    public void invalidateAll() {
        filterCache.clear();
        packContextCache.clear();
    }

    /** Optional listener invoked on the main thread after pack changes. */
    public void setOnPackChangedListener(Runnable listener) {
        this.onPackChangedListener = listener;
    }

    private void handlePackageChanged(String packageName) {
        if (destroyed) {
            return;
        }
        invalidate(packageName);
        notifyPackChanged();
    }

    private void handlePackagesChanged(String[] packageNames) {
        if (destroyed) {
            return;
        }
        if (packageNames != null) {
            for (String packageName : packageNames) {
                invalidate(packageName);
            }
            notifyPackChanged();
        }
    }

    private void notifyPackChanged() {
        if (destroyed) {
            return;
        }
        mainHandler.post(() -> {
            if (destroyed) {
                return;
            }
            Runnable listener = onPackChangedListener;
            if (listener != null) {
                try {
                    listener.run();
                } catch (RuntimeException ignored) {
                    // Listener failures must not break package callbacks.
                }
            }
        });
    }

    /** Unregisters package callbacks and releases cached pack data. */
    public void destroy() {
        if (destroyed) {
            return;
        }
        destroyed = true;
        onPackChangedListener = null;
        if (launcherApps != null) {
            try {
                launcherApps.unregisterCallback(launcherCallback);
            } catch (RuntimeException ignored) {
                // Already unregistered or service unavailable.
            }
        }
        invalidateAll();
    }
}
