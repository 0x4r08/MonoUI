package com.monoui.app.core;

import android.app.Activity;
import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Owns AppWidgetHost/AppWidgetManager lifecycle for the Smart Launcher replica:
 * fixed HOST_ID, balanced start/stop listening, allocate/delete widget IDs,
 * bind/configure flows, header/widget-page/popup host views, and stale provider
 * cleanup. Every framework call is fail-closed against RuntimeException.
 */
public final class WidgetHostController {

    public static final int HOST_ID = 0x4D4F4E4F;

    private final Context appContext;
    private final AppWidgetManager appWidgetManager;
    private final AppWidgetHost host;
    private final Object lifecycleLock = new Object();
    private boolean listening;
    private volatile boolean destroyed;

    public WidgetHostController(Context context) {
        Context application = context.getApplicationContext();
        this.appContext = application != null ? application : context;
        AppWidgetManager manager = null;
        try {
            manager = AppWidgetManager.getInstance(appContext);
        } catch (RuntimeException ignored) {
            manager = null;
        }
        this.appWidgetManager = manager;
        AppWidgetHost createdHost = null;
        try {
            createdHost = new AppWidgetHost(appContext, HOST_ID);
        } catch (RuntimeException ignored) {
            createdHost = null;
        }
        this.host = createdHost;
    }

    public AppWidgetHost getHost() {
        return host;
    }

    public void startListening() {
        if (destroyed || host == null) {
            return;
        }
        synchronized (lifecycleLock) {
            if (listening || destroyed) {
                return;
            }
            try {
                host.startListening();
                listening = true;
            } catch (RuntimeException ignored) {
                // Host service unavailable; stay stopped.
            }
        }
    }

    public void stopListening() {
        if (host == null) {
            return;
        }
        synchronized (lifecycleLock) {
            if (!listening) {
                return;
            }
            try {
                host.stopListening();
            } catch (RuntimeException ignored) {
                // Host service unavailable; still mark stopped for balance.
            } finally {
                listening = false;
            }
        }
    }

    /** Stops listening and prevents further host mutations. Safe to call twice. */
    public void destroy() {
        destroyed = true;
        stopListening();
    }

    /** Allocates a new appWidgetId, or returns -1 on failure. */
    public int allocateWidgetId() {
        if (destroyed || host == null) {
            return -1;
        }
        try {
            int id = host.allocateAppWidgetId();
            return id >= 0 ? id : -1;
        } catch (RuntimeException e) {
            return -1;
        }
    }

    /** Deletes an appWidgetId fail-closed. */
    public void deleteWidgetId(int appWidgetId) {
        if (appWidgetId < 0 || host == null) {
            return;
        }
        try {
            host.deleteAppWidgetId(appWidgetId);
        } catch (RuntimeException ignored) {
            // Invalid/stale ID or host unavailable.
        }
    }

    /**
     * Creates a host view for a bound widget ID on the main thread. Returns null
     * when provider info is missing or creation fails.
     */
    public AppWidgetHostView createHostView(int appWidgetId) {
        if (appWidgetId < 0 || host == null) {
            return null;
        }
        AppWidgetProviderInfo info = getProviderInfo(appWidgetId);
        if (info == null) {
            return null;
        }
        try {
            return host.createView(appContext, appWidgetId, info);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Attempts direct binding; returns false fail-closed when disallowed. */
    public boolean bindAppWidgetIdIfAllowed(int appWidgetId, ComponentName provider) {
        if (appWidgetManager == null || appWidgetId < 0 || provider == null) {
            return false;
        }
        try {
            return appWidgetManager.bindAppWidgetIdIfAllowed(appWidgetId, provider);
        } catch (SecurityException e) {
            return false;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Builds the user-consent ACTION_APPWIDGET_BIND intent for a provider. */
    public Intent createBindIntent(int appWidgetId, ComponentName provider) {
        Intent intent = new Intent(AppWidgetManager.ACTION_APPWIDGET_BIND);
        intent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId);
        if (provider != null) {
            intent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, provider);
        }
        return intent;
    }

    /** Returns provider info for a bound widget, or null on failure. */
    public AppWidgetProviderInfo getProviderInfo(int appWidgetId) {
        if (appWidgetManager == null || appWidgetId < 0) {
            return null;
        }
        try {
            return appWidgetManager.getAppWidgetInfo(appWidgetId);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Returns all installed widget providers, or an empty list on failure. */
    public List<AppWidgetProviderInfo> getInstalledProviders() {
        List<AppWidgetProviderInfo> result = new ArrayList<>();
        if (appWidgetManager == null) {
            return result;
        }
        try {
            List<AppWidgetProviderInfo> providers =
                appWidgetManager.getInstalledProviders();
            if (providers != null) {
                result.addAll(providers);
            }
        } catch (RuntimeException ignored) {
            result.clear();
        }
        return result;
    }

    /**
     * Launches the provider configure activity for a widget ID if one exists.
     */
    public boolean launchConfigure(Activity activity, int appWidgetId, int requestCode) {
        if (activity == null || host == null || appWidgetId < 0) {
            return false;
        }
        AppWidgetProviderInfo info = getProviderInfo(appWidgetId);
        if (info == null || info.configure == null) {
            return false;
        }
        try {
            host.startAppWidgetConfigureActivityForResult(
                activity, appWidgetId, 0, requestCode, null);
            return true;
        } catch (ActivityNotFoundException e) {
            return false;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * Removes stale widget IDs whose provider info is gone or whose provider
     * package is no longer installed; returns the kept IDs in input order.
     */
    public List<Integer> removeStaleWidgetIds(List<Integer> ownedIds,
            Set<String> installedPackages) {
        List<Integer> kept = new ArrayList<>();
        if (ownedIds == null) {
            return kept;
        }
        for (Integer boxedId : ownedIds) {
            if (boxedId == null) {
                continue;
            }
            int widgetId = boxedId.intValue();
            if (widgetId < 0) {
                continue;
            }
            AppWidgetProviderInfo info = getProviderInfo(widgetId);
            boolean stale = info == null || info.provider == null;
            if (!stale && installedPackages != null) {
                String providerPackage = info.provider.getPackageName();
                if (providerPackage == null || !installedPackages.contains(providerPackage)) {
                    stale = true;
                }
            }
            if (stale) {
                deleteWidgetId(widgetId);
            } else {
                kept.add(widgetId);
            }
        }
        return kept;
    }
}
