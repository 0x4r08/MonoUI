package com.monoui.app.grant;

import android.content.ComponentName;
import android.content.Context;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.os.IBinder;
import android.os.RemoteException;

import com.monoui.app.core.ThemeEngine;

import rikka.shizuku.Shizuku;

/**
 * On-device permission grant flow built on Shizuku. It requests Shizuku access,
 * binds a one-shot shell-identity UserService, and grants MonoUI's
 * WRITE_SECURE_SETTINGS permission without ADB or a computer.
 */
public final class ShizukuGranter {

    public static final String SHIZUKU_PACKAGE = "moe.shizuku.privileged.api";
    public static final int REQUEST_CODE = 4301;
    private static final String SERVICE_CLASS = "com.monoui.app.grant.ShizukuGrantService";
    private static final String TAG = "monoui-grant";

    public interface Callback {
        void onShizukuStateChanged();

        void onGrantFinished(boolean success, String message);
    }

    private final Context appContext;
    private final Callback callback;
    private final Shizuku.UserServiceArgs userServiceArgs;
    private final Shizuku.OnBinderReceivedListener binderReceivedListener;
    private final Shizuku.OnBinderDeadListener binderDeadListener;
    private final Shizuku.OnRequestPermissionResultListener permissionResultListener;
    private final ServiceConnection serviceConnection;
    private boolean binding;
    private boolean initialized;

    public ShizukuGranter(Context context, Callback callback) {
        this.appContext = context.getApplicationContext();
        this.callback = callback;
        this.userServiceArgs = new Shizuku.UserServiceArgs(
                new ComponentName(appContext.getPackageName(), SERVICE_CLASS))
            .daemon(false)
            .tag(TAG)
            .processNameSuffix("grant")
            .debuggable(false)
            .version(2);
        this.binderReceivedListener = () -> this.callback.onShizukuStateChanged();
        this.binderDeadListener = () -> this.callback.onShizukuStateChanged();
        this.permissionResultListener = (requestCode, grantResult) -> {
            if (requestCode != REQUEST_CODE) {
                return;
            }
            if (grantResult == PackageManager.PERMISSION_GRANTED) {
                grantViaUserService();
            } else {
                this.callback.onGrantFinished(false, "Shizuku access denied");
            }
        };
        this.serviceConnection = new ServiceConnection() {
            @Override
            public void onServiceConnected(ComponentName name, IBinder binder) {
                boolean granted = false;
                try {
                    IPrivilegeService service = IPrivilegeService.Stub.asInterface(binder);
                    if (service != null) {
                        boolean ok = service.grantSecureSettings();
                        try {
                            service.destroy();
                        } catch (RemoteException ignored) {
                            // The one-shot service may exit while replying; the result is known.
                        }
                        granted = ok && ThemeEngine.hasPermission(appContext);
                    }
                } catch (Throwable ignored) {
                    granted = false;
                } finally {
                    unbindQuietly();
                }
                callback.onGrantFinished(
                    granted,
                    granted ? "Permission granted - MonoUI is ready"
                        : "Could not grant WRITE_SECURE_SETTINGS");
            }

            @Override
            public void onServiceDisconnected(ComponentName name) {
                binding = false;
            }
        };
    }

    public void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        try {
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener);
            Shizuku.addBinderDeadListener(binderDeadListener);
            Shizuku.addRequestPermissionResultListener(permissionResultListener);
        } catch (Throwable ignored) {
            // Shizuku absent/binder dead must never crash onboarding.
        }
    }

    public void destroy() {
        if (!initialized) {
            return;
        }
        initialized = false;
        try {
            Shizuku.removeBinderReceivedListener(binderReceivedListener);
        } catch (Throwable ignored) {
        }
        try {
            Shizuku.removeBinderDeadListener(binderDeadListener);
        } catch (Throwable ignored) {
        }
        try {
            Shizuku.removeRequestPermissionResultListener(permissionResultListener);
        } catch (Throwable ignored) {
        }
        unbindQuietly();
    }

    public boolean isShizukuInstalled() {
        try {
            appContext.getPackageManager().getPackageInfo(SHIZUKU_PACKAGE, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    public boolean isShizukuRunning() {
        try {
            return Shizuku.pingBinder() && !Shizuku.isPreV11();
        } catch (Throwable ignored) {
            return false;
        }
    }

    public boolean hasShizukuPermission() {
        try {
            return isShizukuRunning()
                && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /**
     * Requests Shizuku authorization if needed, then runs the one-shot grant UserService.
     */
    public void requestGrant() {
        if (!isShizukuInstalled() && !isShizukuRunning()) {
            callback.onGrantFinished(false, "Install Shizuku first");
            return;
        }
        if (!isShizukuRunning()) {
            callback.onGrantFinished(false, "Start Shizuku first, then tap Grant again");
            return;
        }
        try {
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                grantViaUserService();
            } else if (Shizuku.shouldShowRequestPermissionRationale()) {
                callback.onGrantFinished(
                    false, "Shizuku access is blocked - allow MonoUI inside the Shizuku app");
            } else {
                Shizuku.requestPermission(REQUEST_CODE);
            }
        } catch (Throwable ignored) {
            callback.onGrantFinished(
                false, "Shizuku is unavailable - open Shizuku and try again");
        }
    }

    private void grantViaUserService() {
        if (binding) {
            return;
        }
        try {
            if (Shizuku.getVersion() < 10) {
                callback.onGrantFinished(false, "Shizuku is too old - update Shizuku");
                return;
            }
            binding = true;
            Shizuku.bindUserService(userServiceArgs, serviceConnection);
        } catch (Throwable ignored) {
            binding = false;
            callback.onGrantFinished(false, "Could not start the Shizuku grant service");
        }
    }

    private void unbindQuietly() {
        if (!binding) {
            return;
        }
        binding = false;
        try {
            Shizuku.unbindUserService(userServiceArgs, serviceConnection, true);
        } catch (Throwable ignored) {
        }
    }
}
