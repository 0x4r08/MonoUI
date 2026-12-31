package com.monoui.app.core;

import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.LauncherApps;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.UserHandle;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

/**
 * Discovers every installed launchable activity using the MAIN/LAUNCHER intent
 * query (manifest queries cover visibility without QUERY_ALL_PACKAGES), loads
 * labels on a background executor, and refreshes live on package install/remove
 * events through LauncherApps.Callback.
 */
public final class AppCatalog {

    public interface Listener {
        void onCatalogUpdated(List<AppCatalogFilter.AppRecord> apps);

        /** Called when a refresh fails; callers must retain last snapshot/favorites. */
        default void onCatalogLoadFailed() {
        }
    }

    private static final int MAX_FAILURE_RETRIES = 2;
    private static final long RETRY_DELAY_MS = 3000L;

    private final Context appContext;
    private final PackageManager packageManager;
    private final Handler mainHandler;
    private final ExecutorService executor;
    private final LauncherApps.Callback launcherCallback;
    private final Listener listener;
    private final Object lock = new Object();
    private final Runnable retryRunnable;
    private volatile boolean destroyed;
    private int consecutiveFailures;
    private List<AppCatalogFilter.AppRecord> lastApps = Collections.emptyList();

    public AppCatalog(Context context, Listener listener) {
        Context application = context.getApplicationContext();
        this.appContext = application != null ? application : context;
        this.packageManager = appContext.getPackageManager();
        this.mainHandler = new Handler(Looper.getMainLooper());
        this.listener = listener;
        this.retryRunnable = () -> {
            if (!destroyed) {
                refresh();
            }
        };
        this.executor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "monoui-catalog");
            thread.setDaemon(true);
            return thread;
        });
        this.launcherCallback = new LauncherApps.Callback() {
            @Override
            public void onPackageAdded(String packageName, UserHandle user) {
                refresh();
            }

            @Override
            public void onPackageRemoved(String packageName, UserHandle user) {
                refresh();
            }

            @Override
            public void onPackageChanged(String packageName, UserHandle user) {
                refresh();
            }

            @Override
            public void onPackagesAvailable(String[] packageNames, UserHandle user,
                    boolean replacing) {
                refresh();
            }

            @Override
            public void onPackagesUnavailable(String[] packageNames, UserHandle user,
                    boolean replacing) {
                refresh();
            }

            @Override
            public void onPackagesSuspended(String[] packageNames, UserHandle user) {
                refresh();
            }

            @Override
            public void onPackagesUnsuspended(String[] packageNames, UserHandle user) {
                refresh();
            }
        };
        registerLauncherCallback();
        refresh();
    }

    private void registerLauncherCallback() {
        LauncherApps launcherApps =
            (LauncherApps) appContext.getSystemService(Context.LAUNCHER_APPS_SERVICE);
        if (launcherApps == null) {
            return;
        }
        try {
            launcherApps.registerCallback(launcherCallback, mainHandler);
        } catch (RuntimeException ignored) {
            // Catalog still refreshes manually if the launcher service rejects callbacks.
        }
    }

    /** Reloads all launchable apps on the background executor and posts results to main. */
    public void refresh() {
        if (destroyed) {
            return;
        }
        try {
            executor.execute(() -> {
                if (destroyed) {
                    return;
                }
                final List<AppCatalogFilter.AppRecord> loaded;
                try {
                    loaded = loadLaunchableApps();
                } catch (RuntimeException e) {
                    mainHandler.post(() -> {
                        if (destroyed) {
                            return;
                        }
                        consecutiveFailures++;
                        if (listener != null) {
                            listener.onCatalogLoadFailed();
                        }
                        if (consecutiveFailures <= MAX_FAILURE_RETRIES) {
                            mainHandler.removeCallbacks(retryRunnable);
                            mainHandler.postDelayed(retryRunnable, RETRY_DELAY_MS);
                        }
                    });
                    return;
                }
                synchronized (lock) {
                    if (destroyed) {
                        return;
                    }
                    lastApps = loaded;
                }
                mainHandler.post(() -> {
                    if (destroyed) {
                        return;
                    }
                    consecutiveFailures = 0;
                    mainHandler.removeCallbacks(retryRunnable);
                    if (listener != null) {
                        listener.onCatalogUpdated(loaded);
                    }
                });
            });
        } catch (RejectedExecutionException ignored) {
            // Catalog destroyed concurrently; nothing to deliver.
        }
    }

    /** Returns the most recently loaded catalog snapshot. */
    public List<AppCatalogFilter.AppRecord> getLastApps() {
        synchronized (lock) {
            return lastApps;
        }
    }

    public void destroy() {
        destroyed = true;
        mainHandler.removeCallbacks(retryRunnable);
        mainHandler.removeCallbacksAndMessages(null);
        LauncherApps launcherApps =
            (LauncherApps) appContext.getSystemService(Context.LAUNCHER_APPS_SERVICE);
        if (launcherApps != null) {
            try {
                launcherApps.unregisterCallback(launcherCallback);
            } catch (RuntimeException ignored) {
                // Already unregistered or service gone.
            }
        }
        executor.shutdownNow();
        synchronized (lock) {
            lastApps = Collections.emptyList();
        }
    }

    /** Explicitly launches a catalog record; catches removed/blocked packages safely. */
    public static boolean launchApp(Context context, AppCatalogFilter.AppRecord app) {
        if (context == null || app == null || app.packageName.isEmpty() || app.className.isEmpty()) {
            return false;
        }
        try {
            Intent intent = new Intent(Intent.ACTION_MAIN);
            intent.addCategory(Intent.CATEGORY_LAUNCHER);
            intent.setComponent(new ComponentName(app.packageName, app.className));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            context.startActivity(intent);
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            return false;
        }
    }

    private List<AppCatalogFilter.AppRecord> loadLaunchableApps() {
        int flags = 0;
        Intent intent = new Intent(Intent.ACTION_MAIN);
        intent.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> resolved = queryLauncherActivities(intent, flags);
        if (resolved == null) {
            throw new IllegalStateException("PackageManager returned a null launcher query");
        }
        List<AppCatalogFilter.AppRecord> records = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        boolean categorySupported = ApiCapabilities.supportsAppCategory(Build.VERSION.SDK_INT);
        if (resolved != null) {
            for (ResolveInfo info : resolved) {
                if (info == null || info.activityInfo == null) {
                    continue;
                }
                ActivityInfo activity = info.activityInfo;
                String pkg = activity.packageName;
                String cls = activity.name;
                if (pkg == null || pkg.isEmpty() || cls == null || cls.isEmpty()) {
                    continue;
                }
                String key = pkg + "/" + cls;
                if (!seen.add(key)) {
                    continue;
                }
                CharSequence loadedLabel = null;
                try {
                    loadedLabel = info.loadLabel(packageManager);
                } catch (RuntimeException ignored) {
                    loadedLabel = null;
                }
                String label = loadedLabel != null ? loadedLabel.toString() : cls;
                int category = categorySupported && activity.applicationInfo != null
                    ? activity.applicationInfo.category : -1;
                records.add(new AppCatalogFilter.AppRecord(pkg, cls, label, category));
            }
        }
        records = AppCatalogFilter.excludePackage(records, appContext.getPackageName());
        return AppCatalogFilter.sortAlphabetically(records);
    }

    @SuppressWarnings("deprecation")
    private List<ResolveInfo> queryLauncherActivities(Intent intent, int flags) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return packageManager.queryIntentActivities(
                intent, PackageManager.ResolveInfoFlags.of(flags));
        }
        return packageManager.queryIntentActivities(intent, flags);
    }
}
