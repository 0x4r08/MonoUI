package com.monoui.app.core;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;

import com.monoui.app.grant.IPrivilegeService;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import rikka.shizuku.Shizuku;

/**
 * Universal B&W themed-icon controller: detects the active default home launcher on any
 * device, toggles icon_themed through the hardened Shizuku UserService on a background
 * thread, and provides an OEM-aware settings fallback when the launcher blocks writes.
 */
public final class IconThemeEngine {

    public interface ToggleCallback {
        void onResult(IconCommandParser.IconToggleStatus status, String message);
    }

    private static final String SHIZUKU_PACKAGE = "moe.shizuku.privileged.api";
    private static final String SERVICE_CLASS = "com.monoui.app.grant.ShizukuGrantService";
    private static final String TAG = "monoui-icons";
    private static final String PROCESS_SUFFIX = "icons";
    private static final int SERVICE_VERSION = 2;
    private static final String RESOLVER_PACKAGE = "android";
    private static final long BIND_TIMEOUT_SECONDS = 8L;

    private final Context appContext;
    private final Handler mainHandler;
    private final Object lock = new Object();
    private final AtomicBoolean inFlight = new AtomicBoolean(false);
    private ExecutorService executor;
    private boolean shutdown;

    public IconThemeEngine(Context context) {
        Context application = context.getApplicationContext();
        this.appContext = application != null ? application : context;
        this.mainHandler = new Handler(Looper.getMainLooper());
    }

    /**
     * Runs the best-effort themed-icon toggle on a background thread; callbacks post to
     * the main looper. API 31-32 short-circuit with UNSUPPORTED_ANDROID_VERSION.
     */
    public void setThemedIcons(final boolean enable, final ToggleCallback callback) {
        ExecutorService exec = ensureExecutor();
        if (exec == null) {
            postResult(callback, IconCommandParser.IconToggleStatus.SHIZUKU_UNAVAILABLE,
                "Icon controller stopped");
            return;
        }
        if (!inFlight.compareAndSet(false, true)) {
            return;
        }
        try {
            exec.execute(() -> {
                Result result;
                try {
                    result = toggleInternal(enable);
                } catch (Throwable ignored) {
                    result = new Result(IconCommandParser.IconToggleStatus.ERROR,
                        "Could not toggle themed icons - use Open Icon Style");
                } finally {
                    inFlight.set(false);
                }
                postResult(callback, result.status, result.message);
            });
        } catch (RejectedExecutionException e) {
            inFlight.set(false);
            postResult(callback, IconCommandParser.IconToggleStatus.SHIZUKU_UNAVAILABLE,
                "Icon controller stopped");
        }
    }

    public void shutdown() {
        ExecutorService toShutdown;
        synchronized (lock) {
            shutdown = true;
            toShutdown = executor;
            executor = null;
        }
        inFlight.set(false);
        if (toShutdown != null) {
            toShutdown.shutdownNow();
        }
    }

    /**
     * Resolves the active default home launcher package, ignoring Android's resolver
     * activity and MonoUI itself. Returns null when no usable launcher is visible.
     */
    public static String resolveDefaultLauncherPackage(Context context) {
        if (context == null) {
            return null;
        }
        try {
            PackageManager pm = context.getPackageManager();
            Intent home = new Intent(Intent.ACTION_MAIN);
            home.addCategory(Intent.CATEGORY_HOME);
            ResolveInfo resolved = pm.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY);
            String resolvedPackage = packageOf(resolved);
            if (isUsableLauncher(context, resolvedPackage)) {
                return resolvedPackage;
            }
            List<ResolveInfo> candidates =
                pm.queryIntentActivities(home, PackageManager.MATCH_DEFAULT_ONLY);
            if (candidates != null) {
                for (ResolveInfo candidate : candidates) {
                    String candidatePackage = packageOf(candidate);
                    if (isUsableLauncher(context, candidatePackage)) {
                        return candidatePackage;
                    }
                }
            }
        } catch (Throwable ignored) {
            return null;
        }
        return null;
    }

    /**
     * Returns a human-readable label for the detected default home launcher.
     */
    public static String resolveLauncherLabel(Context context) {
        if (context == null) {
            return "Default launcher";
        }
        try {
            PackageManager pm = context.getPackageManager();
            Intent home = new Intent(Intent.ACTION_MAIN);
            home.addCategory(Intent.CATEGORY_HOME);
            ResolveInfo resolved = pm.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY);
            String resolvedPackage = packageOf(resolved);
            if (isUsableLauncher(context, resolvedPackage)) {
                CharSequence label = resolved.loadLabel(pm);
                if (label != null && label.toString().trim().length() > 0) {
                    return label.toString().trim();
                }
                return resolvedPackage;
            }
            String fallbackPackage = resolveDefaultLauncherPackage(context);
            if (fallbackPackage != null) {
                return fallbackPackage;
            }
        } catch (Throwable ignored) {
            return "Default launcher";
        }
        return "Default launcher";
    }

    /**
     * Opens the best OEM-aware Wallpaper & Style / Icon Style surface with guaranteed
     * fallbacks down to display settings and general settings. Never throws.
     */
    public static boolean openThemedIconSettings(Context context, OemProfile.OemFamily family) {
        if (context == null) {
            return false;
        }
        String[] vendorPackages = OemProfile.getStyleShortcutPackages(family);
        for (String vendorPackage : vendorPackages) {
            if (vendorPackage == null || vendorPackage.trim().isEmpty()) {
                continue;
            }
            try {
                Intent launch = context.getPackageManager().getLaunchIntentForPackage(vendorPackage);
                if (launch != null) {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    context.startActivity(launch);
                    return true;
                }
            } catch (ActivityNotFoundException | SecurityException ignored) {
                // Try the explicit set-wallpaper intent for this package next.
            }
            try {
                Intent explicit = new Intent(Intent.ACTION_SET_WALLPAPER);
                explicit.setPackage(vendorPackage);
                explicit.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(explicit);
                return true;
            } catch (ActivityNotFoundException | SecurityException ignored) {
                // Continue down the fallback chain.
            }
        }
        try {
            Intent genericWallpaper = new Intent(Intent.ACTION_SET_WALLPAPER);
            addNewTaskIfNeeded(context, genericWallpaper);
            context.startActivity(genericWallpaper);
            return true;
        } catch (ActivityNotFoundException | SecurityException ignored) {
            // Fall through to display settings.
        }
        try {
            Intent displaySettings = new Intent(Settings.ACTION_DISPLAY_SETTINGS);
            addNewTaskIfNeeded(context, displaySettings);
            context.startActivity(displaySettings);
            return true;
        } catch (ActivityNotFoundException | SecurityException ignored) {
            // Fall through to general settings.
        }
        try {
            Intent settings = new Intent(Settings.ACTION_SETTINGS);
            addNewTaskIfNeeded(context, settings);
            context.startActivity(settings);
            return true;
        } catch (ActivityNotFoundException | SecurityException ignored) {
            return false;
        }
    }

    private static void addNewTaskIfNeeded(Context context, Intent intent) {
        if (!(context instanceof Activity)) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        }
    }

    private Result toggleInternal(boolean enable) {
        if (!ApiCapabilities.supportsThemedIcons(Build.VERSION.SDK_INT)) {
            return new Result(IconCommandParser.IconToggleStatus.UNSUPPORTED_ANDROID_VERSION,
                "Themed icons require Android 13+. Use Hardware Grayscale above to turn all "
                    + "icons B&W.");
        }
        String launcherRaw = resolveDefaultLauncherPackage(appContext);
        if (launcherRaw == null) {
            return new Result(IconCommandParser.IconToggleStatus.INVALID_LAUNCHER,
                "No default home launcher found - use Open Icon Style");
        }
        final String launcherPkg;
        try {
            launcherPkg = IconCommandParser.sanitizeLauncherPackage(launcherRaw);
        } catch (IllegalArgumentException e) {
            return new Result(IconCommandParser.IconToggleStatus.INVALID_LAUNCHER,
                "Unsupported launcher package - use Open Icon Style");
        }
        if (!isShizukuReady()) {
            return new Result(IconCommandParser.IconToggleStatus.SHIZUKU_UNAVAILABLE,
                "Shizuku is unavailable - use Open Icon Style");
        }
        final Shizuku.UserServiceArgs args = new Shizuku.UserServiceArgs(
                new ComponentName(appContext.getPackageName(), SERVICE_CLASS))
            .daemon(false)
            .tag(TAG)
            .processNameSuffix(PROCESS_SUFFIX)
            .debuggable(false)
            .version(SERVICE_VERSION);
        final CountDownLatch latch = new CountDownLatch(1);
        final AtomicReference<IBinder> binderRef = new AtomicReference<>();
        final AtomicBoolean disconnected = new AtomicBoolean(false);
        final ServiceConnection connection = new ServiceConnection() {
            @Override
            public void onServiceConnected(ComponentName name, IBinder service) {
                binderRef.set(service);
                latch.countDown();
            }

            @Override
            public void onServiceDisconnected(ComponentName name) {
                disconnected.set(true);
                latch.countDown();
            }
        };
        try {
            Shizuku.bindUserService(args, connection);
            boolean connected = latch.await(BIND_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            if (!connected) {
                return new Result(IconCommandParser.IconToggleStatus.TIMEOUT,
                    "Timed out binding Shizuku - use Open Icon Style");
            }
            IBinder binder = binderRef.get();
            if (binder == null) {
                return new Result(IconCommandParser.IconToggleStatus.SHIZUKU_UNAVAILABLE,
                    disconnected.get() ? "Shizuku service disconnected - use Open Icon Style"
                        : "Shizuku service unavailable - use Open Icon Style");
            }
            IPrivilegeService service = IPrivilegeService.Stub.asInterface(binder);
            if (service == null) {
                return new Result(IconCommandParser.IconToggleStatus.ERROR,
                    "Shizuku service unavailable - use Open Icon Style");
            }
            String rawStatus = service.setThemedIcons(launcherPkg, enable);
            try {
                service.destroy();
            } catch (Throwable ignored) {
                // The one-shot service may exit while replying.
            }
            IconCommandParser.IconToggleStatus status = parseStatus(rawStatus);
            return new Result(status, messageFor(status, enable));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new Result(IconCommandParser.IconToggleStatus.TIMEOUT,
                "Timed out contacting Shizuku - use Open Icon Style");
        } catch (Throwable ignored) {
            return new Result(IconCommandParser.IconToggleStatus.SHIZUKU_UNAVAILABLE,
                "Shizuku is unavailable - use Open Icon Style");
        } finally {
            try {
                Shizuku.unbindUserService(args, connection, true);
            } catch (Throwable ignored) {
                // Unbind must never mask the result.
            }
        }
    }

    private boolean isShizukuReady() {
        try {
            PackageManager pm = appContext.getPackageManager();
            pm.getPackageInfo(SHIZUKU_PACKAGE, 0);
        } catch (Throwable ignored) {
            return false;
        }
        try {
            if (!Shizuku.pingBinder() || Shizuku.isPreV11()) {
                return false;
            }
            if (Shizuku.getVersion() < 10) {
                return false;
            }
            return Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static IconCommandParser.IconToggleStatus parseStatus(String rawStatus) {
        if (rawStatus == null) {
            return IconCommandParser.IconToggleStatus.ERROR;
        }
        try {
            return IconCommandParser.IconToggleStatus.valueOf(rawStatus.trim());
        } catch (IllegalArgumentException e) {
            return IconCommandParser.IconToggleStatus.ERROR;
        }
    }

    private static String messageFor(IconCommandParser.IconToggleStatus status, boolean enable) {
        switch (status) {
            case APPLIED:
                return enable ? "B&W icons requested - check your launcher"
                    : "Themed icons disable requested - check your launcher";
            case UNSUPPORTED_ANDROID_VERSION:
                return "Themed icons require Android 13+";
            case SHIZUKU_UNAVAILABLE:
                return "Shizuku is unavailable - use Open Icon Style";
            case OEM_LAUNCHER_BLOCKED:
                return "Launcher blocked the change - use Open Icon Style";
            case INVALID_LAUNCHER:
                return "No valid default launcher - use Open Icon Style";
            case TIMEOUT:
                return "Launcher timed out - use Open Icon Style";
            case ERROR:
            default:
                return "Could not toggle themed icons - use Open Icon Style";
        }
    }

    private static String packageOf(ResolveInfo info) {
        if (info == null || info.activityInfo == null) {
            return null;
        }
        return info.activityInfo.packageName;
    }

    private static boolean isUsableLauncher(Context context, String packageName) {
        return packageName != null
            && !packageName.isEmpty()
            && !RESOLVER_PACKAGE.equals(packageName)
            && !context.getPackageName().equals(packageName);
    }

    private void postResult(ToggleCallback callback, IconCommandParser.IconToggleStatus status,
            String message) {
        if (callback == null) {
            return;
        }
        mainHandler.post(() -> callback.onResult(status, message));
    }

    private ExecutorService ensureExecutor() {
        synchronized (lock) {
            if (shutdown) {
                return null;
            }
            if (executor == null) {
                executor = Executors.newSingleThreadExecutor(runnable -> {
                    Thread thread = new Thread(runnable, "monoui-icons");
                    thread.setDaemon(true);
                    return thread;
                });
            }
            return executor;
        }
    }

    private static final class Result {
        final IconCommandParser.IconToggleStatus status;
        final String message;

        Result(IconCommandParser.IconToggleStatus status, String message) {
            this.status = status;
            this.message = message;
        }
    }
}
